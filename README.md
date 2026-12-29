<p align="center">
  <img src="docs/images/logo.png" width="120" alt="Logo Pocket Launcher">
</p>

<h1 align="center">Pocket Launcher</h1>

<p align="center">
  Tous les logiciels Pocket au même endroit.<br>
  Installés, ouverts et mis à jour en un clic.
</p>

<p align="center">
  <a href="https://github.com/Zyko0w/pocket-suite/releases"><img src="docs/images/bouton-windows.png" width="250" alt="Télécharger pour Windows"></a>
</p>

<p align="center">
  <a href="https://github.com/Zyko0w/pocket-suite/releases">Toutes les versions</a> · <a href="NOUVEAUTES.md">Nouveautés</a> · <a href="#installer">Installer</a> · <a href="#sécurité">Sécurité</a>
</p>

<p align="center">
  <img src="docs/images/banniere.jpg" alt="Pocket Launcher sur Windows et Android">
</p>

## Les logiciels

| | | |
| --- | --- | --- |
| **[Pocket Mail](https://github.com/Zyko0w/pocketmail)** | Toutes vos boîtes mail au même endroit, léger et privé. | Windows, Android |
| **[Pocket Torrent](https://github.com/Zyko0w/pocket-torrent)** | Torrents et liens directs, avec VPN intégré. | Windows, Android |
| **[Pocket Calendar](https://github.com/Zyko0w/pocket-calendar)** | Agenda et alarmes, sur PC et téléphone. | Windows, Android |

### Un clic, et c'est installé

Choisissez un logiciel, il s'installe sans assistant ni droits d'administrateur. Ceux que vous avez déjà sont reconnus.

### Toujours à jour

Les nouvelles versions s'affichent avec leurs nouveautés. Mettez à jour un logiciel, ou tous d'un coup.

### Facultatif

Chaque logiciel marche et se met à jour sans Pocket Launcher. Le désinstaller ne touche à aucun autre.

## Installer

1. Ouvrez la page des [versions](https://github.com/Zyko0w/pocket-suite/releases) et prenez le fichier `.exe` de la plus récente.
2. Lancez-le. Si SmartScreen s'affiche : *Informations complémentaires*, puis *Exécuter quand même*.

Windows 10 ou 11, 64 bits.

**Android** : prenez le fichier `.apk` sur la même page. Il installe et met à jour les applications Pocket du téléphone. Android 8 ou plus.

## Sécurité

- **Signatures** : chaque logiciel a sa propre clé. Un fichier modifié, ancien ou qui se fait passer pour un autre est refusé, et rien n'est installé.
- **Catalogue** : il est dans le programme. Personne ne peut y ajouter un logiciel à distance.
- **Réseau** : GitHub, et rien d'autre. Ni compte, ni télémétrie. Les compteurs de téléchargements sont ceux de GitHub.

<details>
<summary><b>Développer</b></summary>
<br>

Tauri 2 et Rust, interface en Svelte.

```sh
npm ci
npm run dev           # interface seule, données fictives : http://localhost:1440
npm run tauri dev     # application
npm test && npm run check
cd src-tauri && cargo test
cd android && ./gradlew assembleRelease   # application Android
```

[Publier une version ou ajouter un logiciel](docs/publier.md)

</details>
