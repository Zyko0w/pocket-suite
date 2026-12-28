package app.pocket.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred

@Suppress("DEPRECATION")
private const val SIGNERS = PackageManager.GET_SIGNATURES or 0x08000000 // GET_SIGNING_CERTIFICATES, dès Android 9.

/** Empreintes des certificats qui signent ce paquet. */
@Suppress("DEPRECATION")
private fun PackageInfo.signers(): Set<String> {
    val all: Array<Signature>? = (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else null) ?: signatures
    return all.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }.toSet()
}

/** Application présente sur le téléphone. `genuine` : elle porte la signature attendue. */
class Installed(val version: String, val genuine: Boolean)

fun Context.installed(id: String, cert: String?): Installed? = try {
    val p = packageManager.getPackageInfo(id, SIGNERS)
    Installed(p.versionName.orEmpty(), cert != null && p.signers() == setOf(cert))
} catch (_: PackageManager.NameNotFoundException) { null }

fun Context.ownCert(): String = packageManager.getPackageInfo(packageName, SIGNERS).signers().single()

/**
 * Le certificat prouve l'auteur ; le nom du paquet et sa version, signés avec lui, prouvent l'application.
 * Sans ce second contrôle, une ancienne version vulnérable pourrait être présentée comme récente.
 */
fun Context.verify(apk: File, id: String, cert: String, version: String) {
    val p = packageManager.getPackageArchiveInfo(apk.path, SIGNERS)
    if (p == null || p.packageName != id || p.versionName != version || p.signers() != setOf(cert)) {
        throw Refused("La signature de ce fichier est incorrecte. Rien n'a été installé.")
    }
}

object Installer {
    /** Installations confiées à Android, en attente de sa réponse : nul si tout va bien, sinon un message. */
    internal val waiting = ConcurrentHashMap<Int, CompletableDeferred<String?>>()

    /** Confie l'APK à Android, qui revérifie sa signature et demande confirmation si besoin. */
    suspend fun install(context: Context, apk: File, id: String): String? {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(id)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val session = installer.createSession(params)
        val answer = CompletableDeferred<String?>().also { waiting[session] = it }
        try {
            installer.openSession(session).use { s ->
                s.openWrite("apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out, 1 shl 16) }; s.fsync(out) }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                s.commit(PendingIntent.getBroadcast(context, session, Intent(context, InstallStatus::class.java), flags).intentSender)
            }
            return answer.await()
        } catch (e: Throwable) {
            runCatching { installer.abandonSession(session) }
            throw e
        } finally { waiting.remove(session) }
    }

    /** Sessions laissées par un arrêt brutal : elles garderaient une copie de l'APK. */
    fun clean(context: Context) = context.packageManager.packageInstaller.run {
        mySessions.filter { !waiting.containsKey(it.sessionId) }.forEach { runCatching { abandonSession(it.sessionId) } }
    }
}

/** Réponse d'Android. Récepteur interne, fermé aux autres applications. */
class InstallStatus : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val answer = Installer.waiting[intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)] ?: return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm == null) answer.complete("Android n'a pas pu demander votre accord.")
                else context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> answer.complete(null)
            // Refus de l'utilisateur : rien à signaler.
            PackageInstaller.STATUS_FAILURE_ABORTED -> answer.complete("")
            PackageInstaller.STATUS_FAILURE_STORAGE -> answer.complete("Il n'y a plus assez de place sur le téléphone.")
            PackageInstaller.STATUS_FAILURE_BLOCKED -> answer.complete("Une protection du téléphone a bloqué l'installation.")
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                answer.complete("Le téléphone refuse cette version : elle n'est pas compatible, ou l'application installée porte une autre signature.")
            else -> answer.complete("Installation impossible. ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}".trim())
        }
    }
}
