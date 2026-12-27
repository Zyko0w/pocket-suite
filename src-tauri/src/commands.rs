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
use url::Url;

use crate::{
    Error, Result,
    catalog::{APPS, App, find},
    local, release,
};

const PAGE: &str = "https://github.com/Zyko0w/pocket-tools";
/// Clé publique du launcher, fixée à la compilation. Absente : pas de mise à jour.
const KEY: Option<&str> = option_env!("POCKETTOOLS_UPDATE_PUBKEY");

pub struct Tools {
    http: reqwest::Client,
    /// Compteurs déjà demandés pendant cette session.
    counts: tokio::sync::Mutex<HashMap<&'static str, u64>>,
    /// Une installation à la fois.
    busy: tokio::sync::Mutex<()>,
    stop: tokio::sync::Notify,
}

pub fn client() -> Result<reqwest::Client> {
    Ok(reqwest::Client::builder()
        .https_only(true)
        .user_agent("PocketTools")
        .connect_timeout(Duration::from_secs(15))
        .read_timeout(Duration::from_secs(60))
        .build()?)
}

impl Tools {
    pub fn new() -> Result<Self> {
        Ok(Self {
            http: client()?,
            counts: tokio::sync::Mutex::default(),
            busy: tokio::sync::Mutex::new(()),
            stop: tokio::sync::Notify::new(),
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
pub async fn latest(tools: State<'_, Tools>, id: String) -> Result<release::Release> {
    release::latest(&tools.http, known(&id)?).await
}

#[tauri::command]
pub async fn downloads(tools: State<'_, Tools>, id: String) -> Result<u64> {
    let app = known(&id)?;
    let mut counts = tools.counts.lock().await;
    if let Some(n) = counts.get(app.id) {
        return Ok(*n);
    }
    let n = release::downloads(&tools.http, app).await?;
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
pub fn cancel(tools: State<'_, Tools>) {
    tools.stop.notify_waiters();
}

/// Installe ou met à jour. Renvoie la version en place. Message d'erreur vide : annulé.
#[tauri::command]
pub async fn install(handle: AppHandle, tools: State<'_, Tools>, id: String) -> Result<String> {
    let app = known(&id)?;
    let _one = tools.busy.lock().await;
    let before = local::installed(app);
    let release = release::latest(&tools.http, app).await?;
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
    let download = release::download(&tools.http, app, &release, |done, total| {
        if done == total || last.elapsed() > Duration::from_millis(100) {
            last = Instant::now();
            tell(done, total, false);
        }
    });
    let data = tokio::select! {
        data = download => data?,
        () = tools.stop.notified() => return Err(Error::new("")),
    };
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

#[tauri::command]
pub async fn self_update(handle: AppHandle) -> Result<Option<String>> {
    Ok(find_update(&handle).await?.map(|u| u.version))
}

#[tauri::command]
pub async fn install_self(handle: AppHandle, tools: State<'_, Tools>) -> Result<()> {
    let _one = tools.busy.lock().await;
    if let Some(u) = find_update(&handle).await? {
        u.download_and_install(|_, _| {}, || {})
            .await
            .map_err(|e| Error::new(format!("Mise à jour impossible : {e}")))?;
        handle.restart();
    }
    Ok(())
}
