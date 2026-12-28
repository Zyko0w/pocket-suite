//! Logiciels proposés. La liste est dans le programme, donc couverte par sa signature : personne ne
//! peut y ajouter un logiciel à distance. Un nouveau venu arrive avec une mise à jour du launcher.

use serde::Serialize;

#[derive(Debug, Clone, Copy, Serialize)]
pub struct App {
    pub id: &'static str,
    /// Nom inscrit par l'installateur dans Windows (`productName` de Tauri).
    pub name: &'static str,
    pub tagline: &'static str,
    /// Dépôt GitHub qui publie les versions.
    pub repo: &'static str,
    /// Ancien dépôt, dont les téléchargements comptent aussi.
    #[serde(skip)]
    pub former: Option<&'static str>,
    /// Clé publique qui signe ce logiciel, et lui seul.
    #[serde(skip)]
    pub key: &'static str,
}

pub const APPS: &[App] = &[
    App {
        id: "mail",
        name: "Pocket Mail",
        tagline: "Toutes vos boîtes mail au même endroit, léger et privé.",
        repo: "Zyko0w/pocketmail",
        former: None,
        key: "dW50cnVzdGVkIGNvbW1lbnQ6IG1pbmlzaWduIHB1YmxpYyBrZXk6IEVBNDAwMDgzREVCM0UxQkEKUldTNjRiUGVnd0JBNnBtY2ttTmE5czJUYzNrRmF2M1hJcFVKaURrZU0yZms4MGdBblpvakZhbkMK",
    },
    App {
        id: "torrent",
        name: "Pocket Torrent",
        tagline: "Torrents et liens directs, avec VPN intégré.",
        repo: "Zyko0w/pocket-torrent",
        former: Some("Zyko0w/pocket-torrent-releases"),
        key: "dW50cnVzdGVkIGNvbW1lbnQ6IG1pbmlzaWduIHB1YmxpYyBrZXk6IEZDQjVEMTVGMjU5ODczNUQKUldSZGM1Z2xYOUcxL0owaFpQM1BBcE4ydTM3MUxiaGdpOGtQTTJ3RFovNmNhaW5TbUhtYUtzaloK",
    },
    App {
        id: "calendar",
        name: "Pocket Calendar",
        tagline: "Agenda et alarmes, sur PC et téléphone.",
        repo: "Zyko0w/pocket-calendar",
        former: None,
        key: "dW50cnVzdGVkIGNvbW1lbnQ6IG1pbmlzaWduIHB1YmxpYyBrZXk6IDQ3NkM0N0FFMzBFNTA5NDUKUldSRkNlVXdya2RzUjZnbThZclpLTXBtTDFTNnB5Mk1WWUhDMWViS3NEZU42R2F1dC9CdFhzWkcK",
    },
];

pub fn find(id: &str) -> Option<&'static App> {
    APPS.iter().find(|a| a.id == id)
}
