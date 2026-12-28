package app.pocket.launcher

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class App : Application() {
    val state by lazy { State(this) }
}

/** `total` nul : taille inconnue. `installing` : Android a pris la main. */
class Work(val done: Long = 0, val total: Long = 0, val installing: Boolean = false)

enum class Status { Absent, Late, Ready, Foreign }

class State(private val context: Context, private val source: Source = Source(), private val scope: CoroutineScope = MainScope()) {
    /** Le launcher lui-même : même certificat que celui déjà installé. */
    val self = Program("Pocket Launcher", "", "Zyko0w/pocket-tools", context.packageName, context.ownCert(), androidx.compose.ui.graphics.Color(0xFFD9480F), LAUNCHER)

    val installed = mutableStateMapOf<String, Installed>()
    val latest = mutableStateMapOf<String, Release>()
    val errors = mutableStateMapOf<String, String>()
    var busy by mutableStateOf<Pair<String, Work>?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var offline by mutableStateOf("")
        private set
    /** Android demande une autorisation avant la première installation. */
    var needsPermission by mutableStateOf(false)
    private var job: Job? = null
    /** Dernière vérification réussie, en millisecondes. */
    var checked by mutableStateOf(0L)
        private set

    fun status(p: Program): Status {
        val here = installed[p.id] ?: return Status.Absent
        return when {
            p.cert != null && !here.genuine -> Status.Foreign
            latest[p.id]?.let { newer(it.version, here.version) } == true -> Status.Late
            else -> Status.Ready
        }
    }
    val late get() = CATALOG.filter { status(it) == Status.Late }

    /** Relu à chaque retour sur l'écran : une application a pu être retirée entre-temps. */
    fun reload() {
        for (p in CATALOG + self) context.installed(p.id, p.cert).let { if (it == null) installed.remove(p.id) else installed[p.id] = it }
    }

    fun check(asked: Boolean = false) {
        reload()
        if (checking || !asked && System.currentTimeMillis() - checked < 15 * 60_000) return
        checking = true
        offline = ""
        scope.launch {
            try {
                for ((p, r) in find()) r.fold({ if (it == null) latest.remove(p.id) else latest[p.id] = it }, { if (p !== self) offline = it.message.orEmpty() })
                if (offline.isEmpty()) checked = System.currentTimeMillis()
            } finally { checking = false }
        }
    }

    suspend fun find(): List<Pair<Program, Result<Release?>>> = coroutineScope {
        (CATALOG.filter { it.cert != null } + self).map { p -> async(Dispatchers.IO) { p to runCatching { source.latest(p.repo) } } }.awaitAll()
    }

    fun install(vararg programs: Program) {
        if (busy != null) return
        if (!context.packageManager.canRequestPackageInstalls()) { needsPermission = true; return }
        job = scope.launch {
            Installer.clean(context)
            for (p in programs) if (!one(p)) break
            busy = null
            reload()
        }
    }

    /** Faux si l'utilisateur a renoncé : les suivantes ne sont pas proposées. */
    private suspend fun one(p: Program): Boolean {
        val r = latest[p.id] ?: return true
        val cert = p.cert ?: return true
        errors.remove(p.id)
        busy = p.id to Work()
        val apk = File(context.cacheDir, "installation.apk")
        try {
            withContext(Dispatchers.IO) {
                var shown = 0L
                source.download(r, apk) { done, total ->
                    ensureActive()
                    val now = System.nanoTime()
                    if (now - shown > 80_000_000 || done == total) { shown = now; scope.launch { if (busy?.second?.installing == false) busy = p.id to Work(done, total) } }
                }
                context.verify(apk, p.id, cert, r.version)
            }
            busy = p.id to Work(installing = true)
            val problem = withContext(Dispatchers.IO) { Installer.install(context, apk, p.id) }
            reload()
            if (!problem.isNullOrEmpty()) errors[p.id] = problem
            return problem != ""
        } catch (e: CancellationException) { busy = null; throw e
        } catch (e: Exception) { errors[p.id] = (e as? Refused)?.message ?: "Installation impossible. ${e.message.orEmpty()}"
        } finally { apk.delete() }
        return true
    }

    fun cancel() { if (busy?.second?.installing == false) job?.cancel() }

    fun open(p: Program) = go(context.packageManager.getLaunchIntentForPackage(p.id), p)
    fun remove(p: Program) = go(Intent(Intent.ACTION_DELETE, Uri.parse("package:${p.id}")), p)
    fun page(repo: String) = go(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$repo")), null)
    fun allow() { needsPermission = false; go(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")), null) }

    private fun go(intent: Intent?, p: Program?) {
        try { context.startActivity((intent ?: throw android.content.ActivityNotFoundException()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: android.content.ActivityNotFoundException) { if (p != null) errors[p.id] = "Ouverture impossible." else offline = "Aucune application ne peut ouvrir cette page." }
    }
}
