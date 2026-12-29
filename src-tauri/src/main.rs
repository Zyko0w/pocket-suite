#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod catalog;
mod commands;
mod local;
mod release;

use tauri::Manager;

/// Erreur déjà rédigée pour l'utilisateur.
#[derive(Debug, thiserror::Error)]
#[error("{0}")]
pub struct Error(String);

pub type Result<T, E = Error> = std::result::Result<T, E>;

impl Error {
    pub fn new(text: impl Into<String>) -> Self {
        Self(text.into())
    }
}

impl From<reqwest::Error> for Error {
    fn from(e: reqwest::Error) -> Self {
        Self(if e.is_status() {
            "Cette version n'est pas disponible pour l'instant.".into()
        } else {
            "Connexion à GitHub impossible. Vérifiez votre accès à Internet.".into()
        })
    }
}

impl serde::Serialize for Error {
    fn serialize<S: serde::Serializer>(&self, s: S) -> std::result::Result<S::Ok, S::Error> {
        s.serialize_str(&self.0)
    }
}

fn main() {
    let app = tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _, _| {
            if let Some(w) = app.get_webview_window("main") {
                let _ = w.unminimize();
                let _ = w.set_focus();
            }
        }))
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .setup(|app| {
            app.manage(commands::Launcher::new()?);
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            commands::apps,
            commands::latest,
            commands::downloads,
            commands::install,
            commands::cancel,
            commands::launch,
            commands::uninstall,
            commands::page,
            commands::version,
            commands::self_update,
            commands::install_self,
        ])
        .run(tauri::generate_context!());
    if let Err(e) = app {
        eprintln!("Pocket Launcher n'a pas pu démarrer : {e}");
        std::process::exit(1);
    }
}
