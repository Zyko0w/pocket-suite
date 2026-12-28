//! Versions publiées : lecture, téléchargement, vérification.

use base64::{Engine, prelude::BASE64_STANDARD};
use minisign_verify::{PublicKey, Signature};
use serde::{Deserialize, Serialize};

use crate::{Error, Result, catalog::App};

const MAX_INFO: usize = 1 << 20;
const MAX_SETUP: usize = 300 << 20;

#[derive(Debug, Clone, Serialize)]
pub struct Release {
    pub version: String,
    pub notes: String,
    #[serde(skip)]
    pub url: String,
    #[serde(skip)]
    pub signature: String,
}

/// `1.2.3`, seul format publié. Un numéro qui n'est pas de cette forme n'est jamais « plus récent ».
pub fn parts(v: &str) -> Option<[u32; 3]> {
    let mut n = v.trim().split('.').map(|x| x.parse().ok());
    let out = [n.next()??, n.next()??, n.next()??];
    n.next().is_none().then_some(out)
}

pub fn newer(candidate: &str, current: &str) -> bool {
    matches!((parts(candidate), parts(current)), (Some(a), Some(b)) if a > b)
}

fn read(raw: &[u8], app: &App) -> Option<Release> {
    #[derive(Deserialize)]
    struct Latest {
        version: String,
        #[serde(default)]
        notes: String,
        platforms: std::collections::HashMap<String, Platform>,
    }
    #[derive(Deserialize)]
    struct Platform {
        signature: String,
        url: String,
    }
    let mut l: Latest = serde_json::from_slice(raw).ok()?;
    let p = l.platforms.remove("windows-x86_64")?;
    parts(&l.version)?;
    // L'adresse ne peut désigner que cette version, dans le dépôt de ce logiciel.
    let base = format!(
        "https://github.com/{}/releases/download/v{}/",
        app.repo, l.version
    );
    let file = p.url.strip_prefix(&base)?;
    let plain = |c: char| c.is_ascii_alphanumeric() || "._-".contains(c);
    (file.ends_with(".exe") && file.chars().all(plain)).then_some(Release {
        version: l.version,
        notes: l.notes,
        url: p.url,
        signature: p.signature,
    })
}

async fn body(mut r: reqwest::Response, max: usize, mut on: impl FnMut(usize)) -> Result<Vec<u8>> {
    let mut out = vec![];
    while let Some(chunk) = r.chunk().await? {
        out.extend_from_slice(&chunk);
        if out.len() > max {
            return Err(Error::new("Fichier trop volumineux."));
        }
        on(out.len());
    }
    Ok(out)
}

pub async fn latest(http: &reqwest::Client, app: &App) -> Result<Release> {
    let url = format!(
        "https://github.com/{}/releases/latest/download/latest.json",
        app.repo
    );
    let r = http.get(url).send().await?.error_for_status()?;
    read(&body(r, MAX_INFO, |_| {}).await?, app)
        .ok_or_else(|| Error::new("Description de version illisible."))
}

/// Téléchargements des installateurs et des APK, toutes versions confondues, mises à jour comprises.
fn count(raw: &[u8]) -> Option<u64> {
    #[derive(Deserialize)]
    struct Published {
        assets: Vec<Asset>,
    }
    #[derive(Deserialize)]
    struct Asset {
        name: String,
        download_count: u64,
    }
    let all: Vec<Published> = serde_json::from_slice(raw).ok()?;
    Some(
        all.iter()
            .flat_map(|r| &r.assets)
            .filter(|a| [".exe", ".apk"].iter().any(|e| a.name.ends_with(e)))
            .map(|a| a.download_count)
            .sum(),
    )
}

/// GitHub limite ces demandes à 60 par heure et par adresse : le résultat est à garder.
pub async fn downloads(http: &reqwest::Client, app: &App) -> Result<u64> {
    let mut total = 0;
    for repo in [Some(app.repo), app.former].into_iter().flatten() {
        let url = format!("https://api.github.com/repos/{repo}/releases?per_page=100");
        let r = http.get(url).send().await?.error_for_status()?;
        total += count(&body(r, 8 << 20, |_| {}).await?)
            .ok_or_else(|| Error::new("Compteur illisible."))?;
    }
    Ok(total)
}

/// Télécharge l'installateur et ne le rend que si sa signature est bonne.
pub async fn download(
    http: &reqwest::Client,
    app: &App,
    release: &Release,
    mut on: impl FnMut(usize, usize),
) -> Result<Vec<u8>> {
    let r = http
        .get(&release.url)
        .timeout(std::time::Duration::from_secs(1800))
        .send()
        .await?
        .error_for_status()?;
    let total = r
        .content_length()
        .and_then(|n| usize::try_from(n).ok())
        .unwrap_or(0);
    let data = body(r, MAX_SETUP, |n| on(n, total)).await?;
    verify(&data, app, release)?;
    Ok(data)
}

/// La clé prouve l'auteur ; le nom de fichier, signé lui aussi, prouve le logiciel et sa version.
/// Sans ce second contrôle, une ancienne version vulnérable pourrait être présentée comme récente.
pub fn verify(data: &[u8], app: &App, release: &Release) -> Result<()> {
    let bad = || {
        Error::new(format!(
            "La signature de {} est incorrecte. Rien n'a été installé.",
            app.name
        ))
    };
    let text = |b64: &str| {
        BASE64_STANDARD
            .decode(b64.trim())
            .ok()
            .and_then(|b| String::from_utf8(b).ok())
    };
    let key = PublicKey::decode(&text(app.key).ok_or_else(bad)?).map_err(|_| bad())?;
    let signature =
        Signature::decode(&text(&release.signature).ok_or_else(bad)?).map_err(|_| bad())?;
    key.verify(data, &signature, false).map_err(|_| bad())?;
    let signed = signature
        .trusted_comment()
        .split('\t')
        .find_map(|p| p.strip_prefix("file:"))
        .ok_or_else(bad)?
        .replace(' ', "");
    let expected = format!("{}_{}_", app.name.replace(' ', ""), release.version);
    signed.starts_with(&expected).then_some(()).ok_or_else(bad)
}

#[cfg(test)]
#[expect(clippy::unwrap_used, reason = "tests")]
mod tests {
    use super::*;
    use crate::catalog::{APPS, find};

    #[test]
    fn versions_compare_as_numbers() {
        assert!(newer("0.10.0", "0.9.9") && newer("1.0.0", "0.99.99"));
        for (a, b) in [
            ("0.3.1", "0.3.1"),
            ("0.3.0", "0.3.1"),
            ("1.0", "0.1.0"),
            ("9.0.0-b", "0.1.0"),
            ("9.0.0", ""),
        ] {
            assert!(!newer(a, b), "{a} > {b}");
        }
    }

    fn info(url: &str, version: &str) -> Vec<u8> {
        format!(r#"{{"version":"{version}","notes":"n","platforms":{{"windows-x86_64":{{"signature":"s","url":"{url}"}}}}}}"#).into_bytes()
    }

    #[test]
    fn installers_only_come_from_the_right_repository() {
        let mail = find("mail").unwrap();
        let base = "https://github.com/Zyko0w/pocketmail/releases/download/v1.2.3/";
        assert!(
            read(
                &info(&format!("{base}PocketMail_1.2.3_x64-setup.exe"), "1.2.3"),
                mail
            )
            .is_some()
        );
        for (url, version) in [
            (
                "https://github.com/pirate/pocketmail/releases/download/v1.2.3/a.exe",
                "1.2.3",
            ),
            (
                "https://github.com/Zyko0w/pocket-torrent/releases/download/v1.2.3/a.exe",
                "1.2.3",
            ),
            (
                "http://github.com/Zyko0w/pocketmail/releases/download/v1.2.3/a.exe",
                "1.2.3",
            ),
            (&format!("{base}a.exe"), "1.2.4"),
            (&format!("{base}../../a.exe"), "1.2.3"),
            (&format!("{base}a.exe?x=.exe"), "1.2.3"),
            (&format!("{base}a.msi"), "1.2.3"),
            (&format!("{base}a.exe"), "1.2.3-beta"),
        ] {
            assert!(read(&info(url, version), mail).is_none(), "{url}");
        }
    }

    /// Réponses piégées ou abîmées au hasard : jamais de plantage, et rien n'est accepté hors du dépôt.
    #[test]
    fn hostile_descriptions_are_harmless() {
        let mail = find("mail").unwrap();
        let base = "https://github.com/Zyko0w/pocketmail/releases/download/v1.2.3/";
        let good = info(&format!("{base}PocketMail_1.2.3_x64-setup.exe"), "1.2.3");
        for url in [
            format!("{base}%2e%2e/%2e%2e/a.exe"),
            format!("{base}..\\\\a.exe"),
            format!("{base}a.exe#.exe"),
            format!("{base}a\u{202e}exe.exe"),
            "https://github.com@pirate.example/Zyko0w/pocketmail/releases/download/v1.2.3/a.exe"
                .into(),
            "https://github.com.pirate.example/Zyko0w/pocketmail/releases/download/v1.2.3/a.exe"
                .into(),
            "file:///C:/Windows/System32/calc.exe".into(),
        ] {
            assert!(read(&info(&url, "1.2.3"), mail).is_none(), "{url}");
        }
        for version in [
            "../1.2.3",
            "1.2.3/../../v9.9.9",
            "4294967296.0.0",
            "-1.0.0",
            "1.2.3\\u0000",
        ] {
            assert!(
                read(&info(&format!("{base}a.exe"), version), mail).is_none(),
                "{version}"
            );
        }
        assert!(read(&[b"[".repeat(500_000), b"{".repeat(9)].concat(), mail).is_none());
        let mut x = 0x9e37_79b9_7f4a_7c15u64;
        let mut next = move || {
            x ^= x << 13;
            x ^= x >> 7;
            x ^= x << 17;
            x as usize
        };
        for _ in 0..20_000 {
            let mut raw = good.clone();
            for _ in 0..=next() % 4 {
                let at = next() % raw.len();
                match next() % 3 {
                    0 => raw[at] = next() as u8,
                    1 => drop(raw.remove(at)),
                    _ => raw.insert(at, b"\"\\/.:{}[],\0\xff"[next() % 12]),
                }
            }
            if let Some(r) = read(&raw, mail) {
                assert!(
                    r.url
                        .starts_with("https://github.com/Zyko0w/pocketmail/releases/download/v")
                );
                // Rien de ce qui passe ici n'a de signature valable.
                assert!(verify(b"programme", mail, &r).is_err());
            }
            let _ = count(&raw);
        }
    }

    #[test]
    fn only_applications_are_counted() {
        let raw = br#"[{"assets":[{"name":"a.exe","download_count":5},{"name":"a.exe.sig","download_count":9},{"name":"latest.json","download_count":90}]},{"assets":[{"name":"a.apk","download_count":2}]},{"assets":[]}]"#;
        assert_eq!(count(raw), Some(7));
        assert_eq!(count(b"{\"message\":\"limite\"}"), None);
    }

    #[test]
    fn catalogue_is_coherent() {
        for a in APPS {
            assert_eq!(
                APPS.iter()
                    .filter(|b| b.id == a.id || b.key == a.key)
                    .count(),
                1
            );
            let key = String::from_utf8(BASE64_STANDARD.decode(a.key).unwrap()).unwrap();
            assert!(PublicKey::decode(&key).is_ok(), "{}", a.name);
        }
    }

    /// Vrais installateurs publiés. Lancé si `POCKET_LIVE=1`.
    #[tokio::test]
    async fn published_versions_are_genuine() {
        if std::env::var_os("POCKET_LIVE").is_none() {
            return;
        }
        let http = crate::commands::client().unwrap();
        for app in APPS {
            let r = latest(&http, app).await.unwrap();
            let mut seen = 0;
            let mut data = download(&http, app, &r, |n, _| seen = n).await.unwrap();
            assert_eq!(seen, data.len());
            // Un octet changé, une autre version annoncée, un autre logiciel : tout est refusé.
            let old = Release {
                version: "99.0.0".into(),
                ..r.clone()
            };
            assert!(verify(&data, app, &old).is_err());
            for other in APPS.iter().filter(|o| o.id != app.id) {
                assert!(verify(&data, other, &r).is_err());
                let disguised = crate::catalog::App {
                    key: app.key,
                    ..*other
                };
                assert!(verify(&data, &disguised, &r).is_err());
            }
            // Vraie signature, dont le commentaire signé annonce une autre version.
            let text = String::from_utf8(BASE64_STANDARD.decode(&r.signature).unwrap()).unwrap();
            let forged = Release {
                version: "99.0.0".into(),
                signature: BASE64_STANDARD.encode(text.replace(&r.version, "99.0.0")),
                ..r.clone()
            };
            assert_ne!(forged.signature, r.signature);
            assert!(verify(&data, app, &forged).is_err());
            data[1000] ^= 1;
            assert!(verify(&data, app, &r).is_err());
        }
    }
}
