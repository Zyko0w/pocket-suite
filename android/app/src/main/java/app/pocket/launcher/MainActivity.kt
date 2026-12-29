package app.pocket.launcher

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.util.Date

class MainActivity : ComponentActivity() {
    private val state get() = (application as App).state
    private var daily by mutableStateOf(false)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) daily(true) }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge()
        daily = CheckUpdates.on(this)
        setContent { PocketTheme("system") { Home(state, daily, ::daily) } }
    }

    override fun onResume() { super.onResume(); state.check() }

    private fun daily(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        CheckUpdates.set(this, on)
        daily = CheckUpdates.on(this)
    }
}

@Composable
fun Home(s: State, daily: Boolean, onDaily: (Boolean) -> Unit) = Column(Modifier.fillMaxSize().background(c.bg)) {
    var tab by rememberSaveable { mutableStateOf("all") }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    val one = CATALOG.find { it.id == shown }
    BackHandler(one != null || tab != "all") { if (one != null) shown = null else tab = "all" }
    Row(Modifier.fillMaxWidth().background(c.surface).statusBarsPadding().height(60.dp).padding(start = if (one != null) 6.dp else 18.dp, end = 8.dp), Arrangement.spacedBy(if (one != null) 4.dp else 11.dp), Alignment.CenterVertically) {
        if (one != null) Tap(Icons.back, "Retour") { shown = null } else Logo(LAUNCHER, s.self.color, 32.dp)
        Text(buildAnnotatedString { append("POCKET"); withStyle(SpanStyle(c.accentText)) { append(".") }; append("LAUNCHER") }, Modifier.weight(1f), fontFamily = Display, fontSize = 16.sp, maxLines = 1)
        Tap(Icons.refresh, "Chercher des mises à jour", enabled = !s.checking && s.busy == null) { s.check(asked = true) }
    }
    HorizontalDivider(color = c.border)
    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
        val wide = Modifier.widthIn(max = 640.dp)
        if (one != null) Tinted(one) { Page(s, one, wide) }
        else key(tab) {
            LazyColumn(wide.fillMaxSize(), contentPadding = PaddingValues(16.dp, 20.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("head") { Head(s, tab) }
                if (tab == "settings") { item("settings") { Options(s, daily, onDaily) }; return@LazyColumn }
                if (s.status(s.self) == Status.Late) item("self") {
                    Note(Icons.download, "Pocket Launcher ${s.latest[s.self.id]?.version} est disponible. Il se ferme pour se mettre à jour.") { Progress(s, s.self); Error(s, s.self); Btn("Mettre à jour", Modifier.padding(top = 8.dp), Kind.Ghost, enabled = s.busy == null) { s.install(s.self) } }
                }
                if (s.offline.isNotEmpty()) item("offline") {
                    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Note(Icons.warning, s.offline, bad = true) { Btn("Réessayer", Modifier.padding(top = 8.dp), Kind.Ghost, enabled = !s.checking) { s.check(asked = true) } } }
                }
                val late = s.late
                if (tab == "all") item("figures") {
                    val seen = if (s.checked == 0L) "—" else DateFormat.getTimeFormat(LocalContext.current).format(Date(s.checked))
                    Figures("Installées" to "${CATALOG.count { s.installed[it.id] != null }}/${CATALOG.size}", "À mettre à jour" to "${late.size}", "Vérifié" to if (s.checking) "…" else seen, hot = if (late.isEmpty()) -1 else 1)
                }
                if (late.size > 1) item("all") { Btn("Tout mettre à jour (${late.size})", Modifier.fillMaxWidth(), icon = Icons.download, enabled = s.busy == null) { s.install(*late.toTypedArray()) } }
                items(if (tab == "late") late else CATALOG, { it.id }) { p -> Tinted(p) { Card(s, p, Modifier.animateItem()) { shown = p.id } } }
                if (tab == "late" && late.isEmpty()) item("empty") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        Ic(Icons.check, size = 40.dp, tint = c.ok)
                        Title(if (s.offline.isNotEmpty()) "Impossible de vérifier" else if (s.checking) "Vérification…" else "Tout est à jour")
                        Help("Les nouvelles versions apparaîtront ici.")
                    }
                }
            }
        }
    }
    Dock {
        fun go(to: String) { shown = null; tab = to }
        DockItem(Icons.apps, "Applications", on = tab == "all" && one == null) { go("all") }
        val n = s.late.size
        DockItem(Icons.up, "Mises à jour", on = tab == "late" && one == null, short = if (n > 0) "Mises à jour ($n)" else "Mises à jour") { go("late") }
        DockItem(Icons.gear, "Réglages", on = tab == "settings" && one == null) { go("settings") }
    }
    if (s.needsPermission) AlertDialog(
        { s.needsPermission = false }, containerColor = c.raised, shape = radiusLarge,
        title = { Title("Une autorisation") },
        text = { Text("Android demande votre accord avant de laisser une application en installer d'autres. Activez « Autoriser cette source », puis revenez ici.") },
        confirmButton = { TextButton({ s.allow() }) { Text("Ouvrir les réglages", color = c.accentText) } },
        dismissButton = { TextButton({ s.needsPermission = false }) { Text("Annuler", color = c.muted) } },
    )
}

@Composable
private fun Tinted(p: Program, content: @Composable () -> Unit) = CompositionLocalProvider(LocalPalette provides c.tinted(p.color), content = content)

@Composable
private fun Crumbs(from: String, to: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Eyebrow("/$from"); Eyebrow("›")
    Text("/$to".uppercase(), color = c.accentText, fontFamily = Mono, fontSize = 11.sp, letterSpacing = .09.em)
}

@Composable
private fun Head(s: State, tab: String) = Column(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
    val name = when (tab) { "late" -> "Mises à jour"; "settings" -> "Réglages"; else -> "Applications" }
    Crumbs("Launcher", name)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Title(name, Modifier.weight(1f, fill = false).semantics { heading() }, 30)
        val n = when (tab) { "late" -> s.late.size; "all" -> CATALOG.size; else -> 0 }
        if (n > 0) Tag("$n", c.accentText, c.accentText.copy(alpha = .45f), 13)
    }
}

@Composable
private fun Tag(text: String, color: Color = c.muted, line: Color = c.strong, size: Int = 10) =
    Text(text.uppercase(), Modifier.border(1.dp, line, RoundedCornerShape(50)).padding(8.dp, 2.dp), color = color, fontFamily = Mono, fontSize = size.sp, lineHeight = (size + 5).sp, letterSpacing = .06.em, maxLines = 1)

/** Bandeau de chiffres, séparés par des filets. */
@Composable
private fun Figures(vararg cells: Pair<String, String>, hot: Int = -1) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(radiusLarge).background(c.surface).border(1.dp, c.border, radiusLarge)) {
    for ((i, cell) in cells.withIndex()) {
        if (i > 0) VerticalDivider(color = c.border)
        Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp, 11.dp), Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
            Text(cell.first.uppercase(), color = c.dim, fontFamily = Mono, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = .04.em)
            Text(cell.second, color = if (i == hot) c.accentText else c.text, fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1)
        }
    }
}

@Composable
private fun Options(s: State, daily: Boolean, onDaily: (Boolean) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Panel("Mises à jour") { Toggle("Prévenir des mises à jour", daily, "Une vérification par jour auprès de GitHub.", onDaily) }
    Panel("Pocket Launcher") {
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Logo(LAUNCHER, s.self.color, 44.dp)
            Column(Modifier.weight(1f)) {
                Text("Version ${BuildConfig.VERSION_NAME}", fontFamily = Mono, fontSize = 13.sp)
                Help("Aucune télémétrie. Chaque application est vérifiée avant d'être installée.")
            }
        }
        Btn("Page GitHub", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Kind.Ghost, Icons.github) { s.page(s.self.repo) }
    }
}

@Composable
private fun StatusTag(s: State, p: Program) = when {
    s.status(p) == Status.Late -> Tag("Mise à jour", c.accentText, c.accent.copy(alpha = .5f))
    s.status(p) == Status.Foreign -> Tag("Non officielle", c.warn, c.warn.copy(alpha = .45f))
    s.installed[p.id] != null -> Tag(if (s.latest[p.id] != null) "À jour" else "Installée", c.ok, c.ok.copy(alpha = .4f))
    p.cert == null -> Tag("Bientôt")
    else -> Tag("Non installée")
}

@Composable
private fun Card(s: State, p: Program, modifier: Modifier, onShow: () -> Unit) {
    val here = s.installed[p.id]
    val new = s.latest[p.id]
    val live = s.busy?.first == p.id
    val accent = c.accent
    Column(
        modifier.fillMaxWidth().clip(radiusLarge).background(if (live) c.raised else c.surface).border(1.dp, c.border, radiusLarge)
            .drawWithContent { drawContent(); if (live || s.status(p) == Status.Late) drawRect(accent, size = Size(3.dp.toPx(), size.height)) }
            .clickable(onClickLabel = "Détails", onClick = onShow).animateContentSize().padding(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Logo(p.mark, p.color, 48.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Title(p.name, Modifier.semantics { heading() }, 17)
                Help(p.tagline)
                Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                    StatusTag(s, p)
                    val line = if (s.status(p) == Status.Late) "${here?.version} → ${new?.version}" else (here?.version ?: new?.version)?.let { "v$it" }
                    if (line != null) Text(line, color = c.muted, fontFamily = Mono, fontSize = 12.sp, maxLines = 1)
                }
            }
            Ic(Icons.right, size = 18.dp, tint = c.dim, modifier = Modifier.align(Alignment.CenterVertically))
        }
        Progress(s, p)
        Error(s, p)
        Actions(s, p)
    }
}

@Composable
private fun Actions(s: State, p: Program, full: Boolean = false) {
    val here = s.installed[p.id]
    val new = s.latest[p.id]
    if (s.busy?.first == p.id || here == null && new == null) return
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
        val install = s.status(p) == Status.Absent || s.status(p) == Status.Late
        if (here != null) Btn("Ouvrir", Modifier.weight(1f), if (install || !full) Kind.Ghost else Kind.Primary, Icons.play) { s.open(p) }
        if (install) Btn(if (here != null) "Mettre à jour" else "Installer", Modifier.weight(if (here != null) 1.4f else 1f), icon = Icons.download, enabled = s.busy == null && new != null) { s.install(p) }
    }
}

@Composable
private fun Page(s: State, p: Program, modifier: Modifier) = Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 20.dp, 16.dp, 24.dp), Arrangement.spacedBy(14.dp)) {
    val here = s.installed[p.id]
    val new = s.latest[p.id]
    Crumbs("Applications", p.name.removePrefix("Pocket "))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(p.mark, p.color, 76.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Title(p.name, Modifier.semantics { heading() }, 25); StatusTag(s, p) }
    }
    Text(p.tagline, color = c.muted)
    if (s.status(p) == Status.Foreign) Note(Icons.warning, "Cette installation ne vient pas des versions officielles : elle ne peut pas être mise à jour. Exportez vos données, puis désinstallez-la.")
    if (p.cert == null) Note(Icons.up, "Pas encore publiée sur Android. Elle s'installera d'ici dès sa sortie.")
    Column { Progress(s, p); Error(s, p); Actions(s, p, full = true) }
    Figures("Installée" to (here?.version ?: "—"), "Dernière version" to (new?.version ?: "—"), hot = if (s.status(p) == Status.Late) 1 else -1)
    val news = remember(new) { new?.notes.orEmpty().lines().map { it.trim().trimStart('-', '*', ' ').replace("**", "").replace("`", "") }.filter { it.isNotEmpty() && !it.startsWith("#") }.take(12) }
    if (news.isNotEmpty()) Panel("Nouveautés de la ${new?.version}") {
        Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(9.dp)) { for (n in news) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text("•", color = c.accentText, fontSize = 14.sp); Text(n, color = c.muted, fontSize = 14.sp, lineHeight = 20.sp) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn("GitHub", Modifier.weight(1f), Kind.Ghost, Icons.github) { s.page(p.repo) }
        if (here != null) Btn("Désinstaller", Modifier.weight(1.2f), Kind.Danger, Icons.trash, s.busy == null) { s.remove(p) }
    }
}

@Composable
private fun Progress(s: State, p: Program) {
    val w = s.busy?.takeIf { it.first == p.id }?.second ?: return
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(4.dp)) {
        val part = if (w.installing || w.total <= 0) null else w.done.toFloat() / w.total
        Bar(part)
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            val mb = { n: Long -> "%.1f".format(n / 1e6) }
            Text(if (w.installing) "Installation par Android…" else if (w.total > 0) "${mb(w.done)} sur ${mb(w.total)} Mo" else "Connexion…", Modifier.weight(1f), color = c.muted, fontFamily = Mono, fontSize = 12.sp)
            if (part != null) Text("${(part * 100).toInt()} %", fontFamily = Mono, fontSize = 12.sp)
            if (!w.installing) Text("Annuler", Modifier.clip(radius).clickable(role = Role.Button) { s.cancel() }.padding(start = 14.dp, top = 12.dp, end = 4.dp, bottom = 12.dp), color = c.accentText, fontSize = 13.sp)
        }
    }
}

/** Vingt segments, comme dans Pocket Torrent. `part` nul : durée inconnue, un trait passe. */
@Composable
private fun Bar(part: Float?) {
    val sweep = if (part == null) rememberInfiniteTransition(label = "bar").animateFloat(-.35f, 1f, infiniteRepeatable(tween(1300)), label = "bar") else null
    val on = c.accent
    val off = c.high
    Canvas(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).progressSemantics(part)) {
        val step = size.width / 20
        val from = sweep?.value ?: 0f
        val to = part ?: (from + .35f)
        for (i in 0 until 20) {
            val x = i * step
            val w = step - 2.dp.toPx()
            drawRect(off, Offset(x, 0f), Size(w, size.height))
            val a = maxOf(x, from * size.width)
            val b = minOf(x + w, to * size.width)
            if (b > a) drawRect(on, Offset(a, 0f), Size(b - a, size.height))
        }
    }
}
private fun Modifier.progressSemantics(part: Float?) = semantics { progressBarRangeInfo = if (part == null) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(part, 0f..1f) }

@Composable
private fun Error(s: State, p: Program) {
    val e = s.errors[p.id] ?: return
    Box(Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) { Note(Icons.warning, e, bad = true) }
}

/** La même poche pour toutes les applications ; seul le dessin du milieu change. */
@Composable
fun Logo(m: Mark, color: Color, size: Dp) {
    val paths = remember(m) { listOf(POCKET, m.stroke, m.fill, m.seam, m.rings).map { PathParser().parsePathString(it).toPath() } }
    Canvas(Modifier.size(size)) {
        drawRoundRect(color, cornerRadius = CornerRadius(this.size.width * .2266f))
        scale(this.size.width / 1024f, Offset.Zero) {
            drawPath(paths[0], Color.White)
            drawPath(paths[4], color, style = Stroke(92f, cap = StrokeCap.Round))
            drawPath(paths[4], Color.White, style = Stroke(44f, cap = StrokeCap.Round))
            drawPath(paths[3], color, .55f, Stroke(18f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(34f, 30f))))
            drawPath(paths[1], color, style = Stroke(68f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(paths[2], color)
        }
    }
}
