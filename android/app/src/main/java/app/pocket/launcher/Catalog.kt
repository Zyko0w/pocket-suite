package app.pocket.launcher

import androidx.compose.ui.graphics.Color

/**
 * Applications proposées. La liste est dans le programme, donc couverte par sa signature : personne ne
 * peut y ajouter une application à distance. Une nouvelle arrive avec une mise à jour du launcher.
 */
class Program(
    val name: String,
    val tagline: String,
    /** Dépôt GitHub qui publie les versions. */
    val repo: String,
    val id: String,
    /** Empreinte SHA-256 du certificat qui signe cette application, et elle seule. Absente : pas encore publiée. */
    val cert: String?,
    val color: Color,
    val mark: Mark,
)

class Mark(val stroke: String = "", val fill: String = "", val seam: String = "M308 352H716", val rings: String = "")

const val POCKET = "M300 268H724Q772 268 772 316V548Q772 626 708 674L560 786Q512 822 464 786L316 674Q252 626 252 548V316Q252 268 300 268Z"

val LAUNCHER = Mark(
    fill = "M418 412H470A26 26 0 0 1 496 438V490A26 26 0 0 1 470 516H418A26 26 0 0 1 392 490V438A26 26 0 0 1 418 412ZM554 412H606A26 26 0 0 1 632 438V490A26 26 0 0 1 606 516H554A26 26 0 0 1 528 490V438A26 26 0 0 1 554 412ZM418 548H470A26 26 0 0 1 496 574V626A26 26 0 0 1 470 652H418A26 26 0 0 1 392 626V574A26 26 0 0 1 418 548ZM580 548A52 52 0 1 1 580 652A52 52 0 1 1 580 548Z",
    seam = "M308 340H716",
)

val CATALOG = listOf(
    Program(
        "Pocket Mail", "Toutes vos boîtes mail au même endroit, léger et privé.", "Zyko0w/pocketmail", "app.pocket.mail",
        "ec5abdbe44eea03c6dc2950eda6891d7f7cea667ddad955a0534404b214c3944", Color(0xFF2F6AF5),
        Mark("M340 392L476 510Q512 540 548 510L684 392", seam = "M308 640L486 776Q512 794 538 776L716 640"),
    ),
    Program(
        "Pocket Torrent", "Torrents et liens magnet, rapide et sans publicité.", "Zyko0w/pocket-torrent", "app.pocket.torrent",
        "930f94493783a87c0f4ec74a528984e86d620c058f40b8b121f2056ea229d206", Color(0xFF8B5CF6), Mark("M512 432V632M420 548L512 640L604 548"),
    ),
    Program(
        "Pocket Calendar", "Agenda et alarmes, synchronisés avec le PC.", "Zyko0w/pocket-calendar", "fr.butmmi.agenda",
        "b6b156295f48092cc4d37c8b3d2c1c06ae58f566c561db9db412736782d52476", Color(0xFF0B8457),
        Mark("M412 564L486 638L616 504", seam = "M308 408H716", rings = "M396 232V312M628 232V312"),
    ),
)
