package app.pocket.launcher

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/** Message déjà rédigé pour l'utilisateur. */
class Refused(message: String) : Exception(message)

class Release(val version: String, val notes: String, val url: String, val sha256: String)

private const val MAX_INFO = 1 shl 20
private const val MAX_APK = 200L shl 20
private val VERSION = Regex("\\d{1,6}\\.\\d{1,6}\\.\\d{1,6}")
private val FILE = Regex("[A-Za-z0-9._-]{1,100}\\.apk")
private val HASH = Regex("[0-9a-f]{64}")

/** `1.2.3`, seul format publié. Un numéro d'une autre forme n'est jamais « plus récent ». */
fun newer(candidate: String, current: String): Boolean {
    if (!VERSION.matches(candidate) || !VERSION.matches(current)) return false
    val (a, b) = listOf(candidate, current).map { v -> v.split('.').map(String::toInt) }
    return a.indices.firstOrNull { a[it] != b[it] }?.let { a[it] > b[it] } ?: false
}

/** Versions publiées sur GitHub. L'adresse ne change que pour les tests. */
class Source(private val base: String = "https://github.com") {
    /** Nul si la version publiée n'a pas d'application Android. */
    fun latest(repo: String): Release? {
        val raw = open("$base/$repo/releases/latest/download/latest.json").reading { read(it, MAX_INFO) }
        return parse(raw, repo)
    }

    fun parse(raw: ByteArray, repo: String): Release? {
        val o = try { JSONObject(raw.decodeToString()) } catch (_: JSONException) { throw unreadable() } catch (_: StackOverflowError) { throw unreadable() }
        val apk = o.optJSONObject("android") ?: return null
        val version = o.optString("version")
        val url = apk.optString("url")
        val hash = apk.optString("sha256").lowercase()
        // L'adresse ne peut désigner que cette version, dans le dépôt de cette application.
        val prefix = "$base/$repo/releases/download/v$version/"
        if (!VERSION.matches(version) || !HASH.matches(hash) || !url.startsWith(prefix) || !FILE.matches(url.removePrefix(prefix))) throw unreadable()
        return Release(version, o.optString("notes").take(4000), url, hash)
    }

    /** Télécharge l'APK et contrôle son empreinte. `on` reçoit les octets reçus et le total ; il peut lever une exception pour annuler. */
    fun download(r: Release, to: File, on: (Long, Long) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        val link = open(r.url)
        link.reading { input ->
            val total = link.contentLengthLong
            if (total > MAX_APK) throw Refused("Fichier trop volumineux.")
            to.outputStream().use { out ->
                val buffer = ByteArray(1 shl 16)
                var done = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    done += n
                    if (done > MAX_APK) throw Refused("Fichier trop volumineux.")
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                    on(done, total)
                }
            }
        }
        if (digest.digest().hex() != r.sha256) throw Refused("Le fichier reçu est abîmé ou modifié. Rien n'a été installé.")
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        useCaches = false
        setRequestProperty("User-Agent", "PocketLauncher")
    }

    private fun <T> HttpURLConnection.reading(f: (InputStream) -> T): T = try {
        if (responseCode == 404) throw Refused("Aucune version publiée pour l'instant.")
        if (responseCode != 200) throw Refused("GitHub a répondu une erreur ($responseCode). Réessayez plus tard.")
        inputStream.use(f)
    } catch (e: IOException) {
        throw Refused(if (e is java.net.SocketTimeoutException) "GitHub ne répond pas. Réessayez." else "Connexion impossible. Vérifiez votre accès à Internet.")
    } finally { disconnect() }

    private fun read(input: InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(1 shl 14)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) throw unreadable()
            out.write(buffer, 0, n)
        }
    }

    private fun unreadable() = Refused("Description de version illisible.")
}

fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
