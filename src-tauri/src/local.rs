//! Ce qui est installé sur ce PC, d'après le registre de Windows.

use std::path::{Path, PathBuf};

use crate::{Error, Result, catalog::App};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Installed {
    pub version: String,
    pub dir: PathBuf,
    pub exe: PathBuf,
}

/// Valeurs écrites par l'installateur, pour ce compte Windows uniquement.
#[cfg(windows)]
fn registry(app: &App, value: &str) -> Option<String> {
    let path = format!(
        r"Software\Microsoft\Windows\CurrentVersion\Uninstall\{}",
        app.name
    );
    windows_registry::CURRENT_USER
        .open(path)
        .ok()?
        .get_string(value)
        .ok()
}

/// Hors Windows, une variable d'environnement sert aux essais.
#[cfg(not(windows))]
fn registry(app: &App, value: &str) -> Option<String> {
    std::env::var(format!("FAUX_{}_{value}", app.id)).ok()
}

fn read(get: impl Fn(&str) -> Option<String>) -> Option<Installed> {
    let version = get("DisplayVersion")?;
    let dir = PathBuf::from(get("InstallLocation")?.trim_matches('"'));
    let name = get("MainBinaryName")?;
    // Un simple nom de fichier : jamais un chemin qui sortirait du dossier du logiciel.
    let plain = Path::new(&name).file_name()? == name.as_str() && !name.contains(['/', '\\', ':']);
    let exe = dir.join(&name);
    (plain && dir.is_absolute() && exe.is_file()).then_some(Installed { version, dir, exe })
}

pub fn installed(app: &App) -> Option<Installed> {
    read(|v| registry(app, v))
}

impl Installed {
    /// Windows interdit d'écrire dans un programme en cours d'exécution. L'accès doit être complet :
    /// un simple ajout en fin de fichier (`append`) lui échappe. Rien n'est écrit.
    pub fn running(&self) -> bool {
        std::fs::OpenOptions::new()
            .write(true)
            .open(&self.exe)
            .is_err()
    }

    pub fn open(&self) -> Result<()> {
        std::process::Command::new(&self.exe)
            .current_dir(&self.dir)
            .spawn()
            .map(drop)
            .map_err(|e| Error::new(format!("Ouverture impossible : {e}")))
    }

    /// L'assistant du logiciel s'affiche : c'est lui qui propose d'effacer aussi les données.
    pub fn uninstall(&self) -> Result<()> {
        std::process::Command::new(self.dir.join("uninstall.exe"))
            .spawn()
            .map(drop)
            .map_err(|e| Error::new(format!("Désinstallation impossible : {e}")))
    }
}

/// Attend la fin du programme ; bloqué au-delà de `wait`, il est arrêté (`None`). Laissé en vie, il
/// gênerait l'essai suivant.
async fn finish(
    mut child: tokio::process::Child,
    wait: std::time::Duration,
) -> std::io::Result<Option<std::process::ExitStatus>> {
    match tokio::time::timeout(wait, child.wait()).await {
        Ok(status) => status.map(Some),
        Err(_) => {
            child.kill().await?;
            Ok(None)
        }
    }
}

/// Lance l'installateur sans fenêtre et attend sa fin.
pub async fn install(app: &App, data: &[u8], update: bool) -> Result<()> {
    let failed = |e: std::io::Error| Error::new(format!("Installation impossible : {e}"));
    // Dossier neuf : aucune bibliothèque piégée ne peut attendre à côté de l'installateur.
    let nonce = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map_or(0, |d| d.as_nanos());
    let dir = std::env::temp_dir().join(format!("PocketLauncher-{}-{nonce}", std::process::id()));
    tokio::fs::create_dir(&dir).await.map_err(failed)?;
    let setup = dir.join(format!("{}-setup.exe", app.id));
    let done = async {
        tokio::fs::write(&setup, data).await.map_err(failed)?;
        let mut c = tokio::process::Command::new(&setup);
        c.arg("/S");
        if update {
            c.arg("/UPDATE");
        }
        let child = c.spawn().map_err(failed)?;
        let status = finish(child, std::time::Duration::from_secs(600))
            .await
            .map_err(failed)?
            .ok_or_else(|| Error::new("L'installation ne répondait plus : elle a été arrêtée."))?;
        status
            .success()
            .then_some(())
            .ok_or_else(|| Error::new(format!("L'installation de {} a échoué.", app.name)))
    }
    .await;
    let _ = tokio::fs::remove_dir_all(&dir).await;
    done
}

#[cfg(test)]
#[expect(clippy::unwrap_used, reason = "tests")]
mod tests {
    use super::*;

    #[tokio::test]
    async fn a_stuck_installer_is_stopped() {
        use std::time::Duration;
        let run = |seconds: &str| {
            tokio::process::Command::new("ping")
                .args(["-n", seconds, "127.0.0.1"])
                .stdout(std::process::Stdio::null())
                .spawn()
                .unwrap()
        };
        let done = finish(run("1"), Duration::from_secs(20)).await.unwrap();
        assert!(done.unwrap().success());
        let start = std::time::Instant::now();
        let stuck = finish(run("60"), Duration::from_millis(300)).await;
        assert!(stuck.unwrap().is_none());
        // `kill` attend la fin réelle du programme.
        assert!(start.elapsed() < Duration::from_secs(20));
    }

    #[test]
    fn registry_values_are_checked() {
        let tmp = tempfile::tempdir().unwrap();
        std::fs::write(tmp.path().join("app.exe"), "x").unwrap();
        let dir = tmp.path().to_str().unwrap().to_string();
        let with = |name: &str, dir: &str| {
            read(|v| {
                Some(match v {
                    "DisplayVersion" => "0.3.1".into(),
                    "InstallLocation" => format!("\"{dir}\""),
                    _ => name.to_string(),
                })
            })
        };
        let i = with("app.exe", &dir).unwrap();
        assert_eq!(
            (i.version.as_str(), i.exe),
            ("0.3.1", tmp.path().join("app.exe"))
        );
        // Désinstallé à la main, chemin détourné, dossier relatif.
        assert!(with("autre.exe", &dir).is_none());
        assert!(with("../app.exe", &dir).is_none());
        assert!(with("app.exe", "relatif").is_none());
        assert!(read(|_| None).is_none());
    }

    /// Installe pour de vrai les logiciels du catalogue. Réservé à la machine jetable de GitHub.
    #[cfg(windows)]
    #[ignore = "installe des logiciels sur ce PC"]
    #[tokio::test]
    async fn catalogue_installs_on_a_real_windows() {
        let http = crate::commands::client().unwrap();
        for app in crate::catalog::APPS {
            assert!(installed(app).is_none(), "{} déjà présent", app.name);
            let r = crate::release::latest(&http, app).await.unwrap();
            let data = crate::release::download(&http, app, &r, |_, _| {})
                .await
                .unwrap();
            install(app, &data, false).await.unwrap();
            let first = installed(app).unwrap();
            println!("{first:?}");
            assert_eq!(first.version, r.version);
            assert!(first.dir.join("uninstall.exe").is_file());
            // Un programme ouvert est reconnu, puis de nouveau disponible une fois fermé.
            assert!(!first.running());
            let mut child = std::process::Command::new(&first.exe).spawn().unwrap();
            tokio::time::sleep(std::time::Duration::from_secs(2)).await;
            assert!(
                child.try_wait().unwrap().is_none(),
                "{} s'est fermé",
                app.name
            );
            assert!(first.running());
            child.kill().unwrap();
            child.wait().unwrap();
            tokio::time::sleep(std::time::Duration::from_secs(2)).await;
            assert!(!first.running());
            install(app, &data, true).await.unwrap();
            assert_eq!(installed(app).unwrap(), first);
        }
    }

    #[cfg(unix)]
    #[tokio::test]
    async fn installer_runs_silently_and_leaves_nothing() {
        // Sous Unix, le fichier écrit n'est pas exécutable : l'échec doit être propre.
        let app = &crate::catalog::APPS[0];
        let count = || {
            std::fs::read_dir(std::env::temp_dir())
                .unwrap()
                .filter(|e| {
                    e.as_ref()
                        .unwrap()
                        .file_name()
                        .to_string_lossy()
                        .starts_with("PocketLauncher-")
                })
                .count()
        };
        let before = count();
        assert!(install(app, b"#!/bin/sh\nexit 0\n", false).await.is_err());
        assert_eq!(count(), before);
    }
}
