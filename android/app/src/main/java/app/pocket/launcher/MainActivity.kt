package app.pocket.launcher

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    Row(Modifier.fillMaxWidth().background(c.surface).statusBarsPadding().height(64.dp).padding(start = 18.dp, end = 8.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Logo(LAUNCHER, s.self.color, 32.dp)
        Text(buildAnnotatedString { append("POCKET"); withStyle(SpanStyle(c.accentText)) { append(".") }; append("LAUNCHER") }, Modifier.weight(1f).semantics { heading() }, fontFamily = Display, fontSize = 16.sp)
        Tap(Icons.refresh, "Chercher des mises à jour", enabled = !s.checking && s.busy == null) { s.check(asked = true) }
    }
    HorizontalDivider(color = c.border)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 16.dp, 16.dp, 24.dp + bottom), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val wide = Modifier.widthIn(max = 640.dp)
        if (s.status(s.self) == Status.Late) item("self") {
            Box(wide) { Note(Icons.download, "Pocket Launcher ${s.latest[s.self.id]?.version} est disponible. Il se ferme pour se mettre à jour.") { Progress(s, s.self); Error(s, s.self); Btn("Mettre à jour", Modifier.padding(top = 8.dp), Kind.Ghost, enabled = s.busy == null) { s.install(s.self) } } }
        }
        if (s.offline.isNotEmpty()) item("offline") {
            Box(wide.semantics { liveRegion = LiveRegionMode.Polite }) { Note(Icons.warning, s.offline, bad = true) { Btn("Réessayer", Modifier.padding(top = 8.dp), Kind.Ghost, enabled = !s.checking) { s.check(asked = true) } } }
        }
        val late = s.late
        if (late.size > 1) item("all") { Btn("Tout mettre à jour (${late.size})", wide.fillMaxWidth(), icon = Icons.download, enabled = s.busy == null) { s.install(*late.toTypedArray()) } }
        items(CATALOG, { it.id }) { Card(s, it, wide) }
        item("daily") {
            Column(wide.fillMaxWidth().clip(radiusLarge).border(1.dp, c.border, radiusLarge)) {
                Toggle("Prévenir des mises à jour", daily, "Une vérification par jour auprès de GitHub.", onDaily)
            }
        }
        item("foot") { Text("Version ${BuildConfig.VERSION_NAME}, page du projet", Modifier.clip(radius).clickable(role = Role.Button) { s.page(s.self.repo) }.padding(12.dp, 14.dp), color = c.dim, fontSize = 13.sp) }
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
private fun Card(s: State, p: Program, modifier: Modifier) = Column(modifier.fillMaxWidth().clip(radiusLarge).background(c.surface).border(1.dp, c.border, radiusLarge).animateContentSize().padding(16.dp)) {
    val status = s.status(p)
    val here = s.installed[p.id]
    val new = s.latest[p.id]
    val working = s.busy?.first == p.id
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Logo(p.mark, p.color, 52.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Title(p.name, Modifier.semantics { heading() }, 17)
            Help(p.tagline)
            val line = when {
                status == Status.Late -> "${here?.version} → ${new?.version}"
                here != null -> here.version + if (new != null && status == Status.Ready) " · à jour" else ""
                new != null -> "Version ${new.version}"
                p.cert == null -> "Pas encore publié sur Android"
                else -> ""
            }
            if (line.isNotEmpty()) Text(line, Modifier.padding(top = 3.dp), color = if (status == Status.Late) c.text else c.dim, fontFamily = Mono, fontSize = 12.sp)
        }
    }
    if (status == Status.Foreign) Help("Cette installation ne vient pas des versions officielles : elle ne peut pas être mise à jour. Exportez vos données, puis désinstallez-la.", Modifier.padding(top = 12.dp))
    Progress(s, p)
    Error(s, p)
    if (!working && (here != null || new != null)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
            val install = status == Status.Absent || status == Status.Late
            if (here != null) Btn("Ouvrir", Modifier.weight(1f), if (install) Kind.Ghost else Kind.Primary) { s.open(p) }
            if (install) Btn(if (here != null) "Mettre à jour" else "Installer", Modifier.weight(if (here != null) 1.4f else 1f), icon = Icons.download, enabled = s.busy == null && new != null) { s.install(p) }
        }
    }
    More(s, p, new, here != null, open = status == Status.Late)
}

@Composable
private fun ColumnScope.More(s: State, p: Program, new: Release?, installed: Boolean, open: Boolean) {
    var shown by rememberSaveable(open) { mutableStateOf(open) }
    val news = remember(new) { new?.notes.orEmpty().lines().map { it.trim().trimStart('-', '*', ' ').replace("**", "").replace("`", "") }.filter { it.isNotEmpty() && !it.startsWith("#") }.take(12) }
    HorizontalDivider(Modifier.padding(top = 14.dp), color = c.line)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (news.isNotEmpty()) Link(if (shown) "Masquer les nouveautés" else "Nouveautés") { shown = !shown }
        Box(Modifier.weight(1f))
        Link("GitHub") { s.page(p.repo) }
        if (installed) Link("Désinstaller", s.busy == null) { s.remove(p) }
    }
    if (shown) for (n in news) Row(Modifier.padding(bottom = 7.dp), Arrangement.spacedBy(8.dp)) { Text("•", color = c.accentText, fontSize = 13.sp); Help(n) }
}

@Composable
private fun Link(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Text(text, Modifier.clip(radius).clickable(enabled, role = Role.Button, onClick = onClick).padding(8.dp, 14.dp), color = if (enabled) c.muted else c.dim.copy(alpha = .5f), fontSize = 13.sp)

@Composable
private fun Progress(s: State, p: Program) {
    val w = s.busy?.takeIf { it.first == p.id }?.second ?: return
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val mb = { n: Long -> "%.1f".format(n / 1e6) }
            Text(if (w.installing) "Installation par Android…" else if (w.total > 0) "${mb(w.done)} sur ${mb(w.total)} Mo" else "Connexion…", Modifier.weight(1f), color = c.muted, fontFamily = Mono, fontSize = 12.sp)
            if (!w.installing) Link("Annuler") { s.cancel() }
        }
        val bar = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp))
        if (w.installing || w.total <= 0) LinearProgressIndicator(bar, p.color, c.high) else LinearProgressIndicator({ w.done.toFloat() / w.total }, bar, p.color, c.high, drawStopIndicator = {})
    }
}

@Composable
private fun Error(s: State, p: Program) {
    val e = s.errors[p.id] ?: return
    Box(Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) { Note(Icons.warning, e, bad = true) }
}

/** La même poche pour toutes les applications ; seul le dessin du milieu change. */
@Composable
fun Logo(m: Mark, color: Color, size: Dp) {
    val paths = remember(m) { listOf(POCKET, m.stroke, m.fill, m.seam).map { PathParser().parsePathString(it).toPath() } }
    Canvas(Modifier.size(size)) {
        drawRoundRect(color, cornerRadius = CornerRadius(this.size.width * .2266f))
        scale(this.size.width / 1024f, Offset.Zero) {
            drawPath(paths[0], Color.White)
            drawPath(paths[3], color, .55f, Stroke(18f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(34f, 30f))))
            drawPath(paths[1], color, style = Stroke(68f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(paths[2], color)
        }
    }
}
