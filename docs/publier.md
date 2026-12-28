# Publier une version

Une nouvelle version sort **toute seule** quand le numéro change sur `main`.

1. Changez `version` en haut de `src-tauri/Cargo.toml`.
2. Ajoutez une section du même numéro dans `NOUVEAUTES.md`.
3. Envoyez sur `main`. GitHub teste, construit, signe et publie.

## Une seule fois : la clé

Elle prouve qu'une mise à jour vient de vous. **Perdue, elle empêche toute mise à jour** : gardez-en une copie. Ne la mettez jamais dans le dépôt.

`scripts/cle.ps1` la crée sur votre PC et la donne à GitHub. À la main, dans *Settings → Secrets and variables → Actions* :

| Onglet | Nom | Valeur |
| --- | --- | --- |
| Secrets | `TAURI_SIGNING_PRIVATE_KEY` | clé privée créée par `npx tauri signer generate` |
| Secrets | `TAURI_SIGNING_PRIVATE_KEY_PASSWORD` | son mot de passe |
| Variables | `POCKETLAUNCHER_UPDATE_PUBKEY` | clé publique (`.pub`) |

Le numéro de version est signé avec l'installateur, et le launcher le vérifie : pour signer à la main, ajoutez `--app-version` à `tauri signer sign`.

## Android

L'APK sort avec la version Windows, dès que sa clé existe. `scripts/cles-android.ps1` crée les clés de Pocket Launcher, Pocket Torrent et Pocket Calendar, les donne à GitHub (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, variable `ANDROID_CERT`) et affiche leurs empreintes.

Recopiez l'empreinte de Torrent et de Calendar dans `android/app/src/main/java/app/pocket/launcher/Catalog.kt` (`cert`) : tant qu'elle manque, le launcher affiche « Pas encore publié sur Android ». **Une clé perdue empêche toute mise à jour** : gardez-en une copie.

## L'ancien nom

Pocket Launcher s'appelait Pocket Tools jusqu'à la 0.1.0. L'ancien nom ne reste que là où il sert à retrouver l'existant : `src-tauri/installateur.nsh`, qui retire l'ancien logiciel à la mise à jour, l'essai de ce passage dans `build.yml`, et le dossier de la clé (`.tauri/pocket-tools`), que `scripts/cle.ps1` continue d'utiliser s'il existe.

## Ajouter un logiciel

Ajoutez-le dans `src-tauri/src/catalog.rs`, avec sa clé publique, et son dessin dans `ui/src/Mark.svelte`. Il doit être publié comme Pocket Mail : installateur NSIS de Tauri pour l'utilisateur courant, `latest.json` et signature dans les versions GitHub.

La liste est dans le programme, donc protégée par sa signature. Le nouveau logiciel apparaît avec la mise à jour du launcher.

Sur Android : `Catalog.kt` et la liste `queries` du manifeste, avec un APK et une entrée `android` (`url`, `sha256`) dans `latest.json`.
