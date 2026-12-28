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
| Variables | `POCKETTOOLS_UPDATE_PUBKEY` | clé publique (`.pub`) |

Le numéro de version est signé avec l'installateur, et le launcher le vérifie : pour signer à la main, ajoutez `--app-version` à `tauri signer sign`.

## Ajouter un logiciel

Ajoutez-le dans `src-tauri/src/catalog.rs`, avec sa clé publique, et son dessin dans `ui/src/Mark.svelte`. Il doit être publié comme Pocket Mail : installateur NSIS de Tauri pour l'utilisateur courant, `latest.json` et signature dans les versions GitHub.

La liste est dans le programme, donc protégée par sa signature. Le nouveau logiciel apparaît avec la mise à jour du launcher.
