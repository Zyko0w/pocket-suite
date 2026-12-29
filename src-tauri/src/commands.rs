//! Commandes offertes à la page. Elle ne donne que l'identifiant d'un logiciel du catalogue : ni
//! adresse, ni chemin, ni argument.

use std::{
    collections::HashMap,
    time::{Duration, Instant},
};

use serde::Serialize;
use tauri::{AppHandle, Emitter, State};
use tauri_plugin_opener::OpenerExt;
use tauri_plugin_updater::UpdaterExt;
use tokio::sync::watch;
use url::Url;

use crate::{
    Error, Result,
    catalog::{APPS, App, find},
    local, release,
};

const PAGE: &str = "https://github.com/Zyko0w/pocket-suite";
/// Clé publique du launcher, fixée à la compilation. Absente : pas de mise à jour.
const KEY: Option<&str> = option_env!("POCKETLAUNCHER_UPDATE_PUBKEY");

pub struct Launcher {
    http: reqwest::Client,
    /// Compteurs déjà demandés pendant cette session.
    counts: tokio::sync::Mutex<HashMap<&'static str, u64>>,
    /// Une installation à la fois.
    busy: tokio::sync::Mutex<()>,
    /// Change à chaque « Annuler ». Toute installation demandée avant l'entend, même si elle
    /// n'en est pas encore au téléchargement.
    stop: watch::Sender<()>,
}

/// Fait le travail, sauf si « Annuler » est cliqué avant la fin (message d'erreur vide).
async fn unless_cancelled<T>(
    stop: &mut watch::Receiver<()>,
    work: impl Future<Output = Result<T>>,
) -> Result<T> {
    tokio::select! {
        biased;
        _ = stop.changed() => Err(Error::new("")),
        done = work => done,
    }
}

pub fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .https_only(true)
        .user_agent("PocketLauncher")
        .connect_timeout(Duration::from_secs(15))
        .read_timeout(Duration::from_secs(60))
        .build()?)
}

impl Launcher {
    pub fn new() -> Result<Self> {
        Ok(Self {
            http: client()?,
            counts: tokio::sync::Mutex::default(),
            busy: tokio::sync::Mutex::new(()),
            stop: watch::Sender::new(()),
        })
    }
}

#[derive(Serialize)]
pub struct Entry {
    #[serde(flatten)]
    app: App,
    installed: Option<String>,
}

fn known(id: &str) -> Result<&'static App> {
    find(id).ok_or_else(|| Error::new("Logiciel inconnu."))
}

fn present(app: &App) -> Result<local::Installed> {
    local::installed(app).ok_or_else(|| Error::new(format!("{} n'est pas installé.", app.name)))
}

#[tauri::command]
pub fn apps() -> Vec<Entry> {
    APPS.iter()
        .map(|a| Entry {
            app: *a,
            installed: local::installed(a).map(|i| i.version),
        })
        .collect()
}

#[tauri::command]
pub async fn latest(launcher: State<'_, Launcher>, id: String) -> Result<release::Release> {
    release::latest(&launcher.http, known(&id)?).await
}

#[tauri::command]
pub async fn downloads(launcher: State<'_, Launcher>, id: String) -> Result<u64> {
    let app = known(&id)?;
    let mut counts = launcher.counts.lock().await;
    if let Some(n) = counts.get(app.id) {
        return Ok(*n);
    }
    let n = release::downloads(&launcher.http, app).await?;
    counts.insert(app.id, n);
    Ok(n)
}

#[derive(Clone, Serialize)]
struct Progress {
    id: &'static str,
    /// Octets reçus et attendus (0 : taille inconnue).
    done: usize,
    total: usize,
    /// Téléchargement fini et vérifié : l'installateur travaille.
    installing: bool,
}

/// Arrête le téléchargement en cours. Une installation commencée va à son terme.
#[tauri::command]
pub fn cancel(launcher: State<'_, Launcher>) {
    launcher.stop.send_replace(());
}

/// Installe ou met à jour. Renvoie la version en place. Message d'erreur vide : annulé.
#[tauri::command]
pub async fn install(
    handle: AppHandle,
    launcher: State<'_, Launcher>,
    id: String,
) -> Result<String> {
    let app = known(&id)?;
    let mut stop = launcher.stop.subscribe();
    let _one = launcher.busy.lock().await;
    let before = local::installed(app);
    let release = unless_cancelled(&mut stop, release::latest(&launcher.http, app)).await?;
    if let Some(i) = &before {
        if !release::newer(&release.version, &i.version) {
            return Ok(i.version.clone());
        }
        // L'installateur fermerait le logiciel d'office, avec un message peut-être en cours.
        if i.running() {
            return Err(Error::new(format!(
                "{0} est ouvert. Fermez-le d'abord : clic droit sur son icône près de l'horloge, puis Quitter.",
                app.name
            )));
        }
    }
    let tell = |done, total, installing| {
        let p = Progress {
            id: app.id,
            done,
            total,
            installing,
        };
        let _ = handle.emit("progress", p);
    };
    // Dix nouvelles par seconde suffisent à une barre fluide.
    let mut last = Instant::now();
    let download = release::download(&launcher.http, app, &release, |done, total| {
        if done == total || last.elapsed() > Duration::from_millis(100) {
            last = Instant::now();
            tell(done, total, false);
        }
    });
    let data = unless_cancelled(&mut stop, download).await?;
    tell(data.len(), data.len(), true);
    local::install(app, &data, before.is_some()).await?;
    let now = present(app)
        .map_err(|_| Error::new(format!("{} ne s'est pas installé correctement.", app.name)))?;
    Ok(now.version)
}

#[tauri::command]
pub fn launch(id: String) -> Result<()> {
    present(known(&id)?)?.open()
}

#[tauri::command]
pub fn uninstall(id: String) -> Result<()> {
    present(known(&id)?)?.uninstall()
}

/// Page GitHub d'un logiciel, ou celle du launcher.
#[tauri::command]
pub fn page(handle: AppHandle, id: Option<String>) -> Result<()> {
    let url = match id {
        Some(id) => format!("https://github.com/{}", known(&id)?.repo),
        None => PAGE.into(),
    };
    handle
        .opener()
        .open_url(url, None::<&str>)
        .map_err(|e| Error::new(e.to_string()))
}

// ---- Mise à jour du launcher lui-même ----

async fn find_update(handle: &AppHandle) -> Result<Option<tauri_plugin_updater::Update>> {
    let failed =
        |e: tauri_plugin_updater::Error| Error::new(format!("Mise à jour impossible : {e}"));
    let Some(key) = KEY.filter(|k| !k.is_empty()) else {
        return Ok(None);
    };
    let latest = format!("{PAGE}/releases/latest/download/latest.json");
    let url = Url::parse(&latest).map_err(|e| Error::new(e.to_string()))?;
    handle
        .updater_builder()
        .pubkey(key)
        .endpoints(vec![url])
        .map_err(failed)?
        .build()
        .map_err(failed)?
        .check()
        .await
        .map_err(failed)
}

/// Version du launcher en cours d'exécution.
#[tauri::command]
pub fn version() -> &'static str {
    env!("CARGO_PKG_VERSION")
}

#[tauri::command]
pub async fn self_update(handle: AppHandle) -> Result<Option<String>> {
    Ok(find_update(&handle).await?.map(|u| u.version))
}

#[tauri::command]
pub async fn install_self(handle: AppHandle, launcher: State<'_, Launcher>) -> Result<()> {
    let _one = launcher.busy.lock().await;
    if let Some(u) = find_update(&handle).await? {
        u.download_and_install(|_, _| {}, || {})
            .await
            .map_err(|e| Error::new(format!("Mise à jour impossible : {e}")))?;
        handle.restart();
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn cancel_is_heard_at_any_moment() {
        let cancel = watch::Sender::new(());
        let mut stop = cancel.subscribe();
        // Rien d'annulé : le travail se fait.
        let done = unless_cancelled(&mut stop, async { Ok(1) }).await;
        assert!(matches!(done, Ok(1)));
        // Cliqué entre deux étapes, quand personne n'écoute : la suivante ne commence pas.
        cancel.send_replace(());
        let next = unless_cancelled(&mut stop, async { Ok(2) }).await;
        assert!(next.is_err());
        // Une installation demandée ensuite n'est pas concernée.
        let later = unless_cancelled(&mut cancel.subscribe(), async { Ok(3) }).await;
        assert!(matches!(later, Ok(3)));
    }
}
