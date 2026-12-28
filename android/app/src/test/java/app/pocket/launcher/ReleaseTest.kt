package app.pocket.launcher

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ReleaseTest {
    private val repo = "Zyko0w/pocketmail"
    private val base = "https://github.com/$repo/releases/download/v1.2.3/"
    private val hash = "ab".repeat(32)
    private fun info(url: String, version: String = "1.2.3", sha: String = hash) =
        """{"version":"$version","notes":"n","android":{"url":"$url","sha256":"$sha"}}""".encodeToByteArray()

    @Test fun versionsCompareAsNumbers() {
        assertTrue(newer("0.10.0", "0.9.9") && newer("1.0.0", "0.99.99"))
        for ((a, b) in listOf("0.3.1" to "0.3.1", "0.3.0" to "0.3.1", "1.0" to "0.1.0", "9.0.0-b" to "0.1.0", "9.0.0" to "", "99999999999.0.0" to "1.0.0")) assertFalse("$a > $b", newer(a, b))
    }

    @Test fun apksOnlyComeFromTheRightRepository() {
        val s = Source()
        assertEquals("1.2.3", s.parse(info("${base}PocketMail_1.2.3.apk"), repo)?.version)
        assertNull(s.parse("""{"version":"1.2.3","platforms":{}}""".encodeToByteArray(), repo))
        for ((url, version) in listOf(
            "https://github.com/pirate/pocketmail/releases/download/v1.2.3/a.apk" to "1.2.3",
            "https://github.com/Zyko0w/pocket-torrent/releases/download/v1.2.3/a.apk" to "1.2.3",
            "http://github.com/Zyko0w/pocketmail/releases/download/v1.2.3/a.apk" to "1.2.3",
            "https://github.com@pirate.example/Zyko0w/pocketmail/releases/download/v1.2.3/a.apk" to "1.2.3",
            "https://github.com.pirate.example/Zyko0w/pocketmail/releases/download/v1.2.3/a.apk" to "1.2.3",
            "file:///sdcard/a.apk" to "1.2.3", "${base}a.apk" to "1.2.4", "${base}../../a.apk" to "1.2.3", "${base}%2e%2e/a.apk" to "1.2.3",
            "${base}a.apk?x=.apk" to "1.2.3", "${base}a.apk#.apk" to "1.2.3", "${base}a.exe" to "1.2.3", "${base}a.apk" to "../1.2.3", "${base}a.apk" to "1.2.3-b",
        )) assertThrows(url, Refused::class.java) { s.parse(info(url, version), repo) }
        assertThrows(Refused::class.java) { s.parse(info("${base}a.apk", sha = "court"), repo) }
    }

    @Test fun hostileDescriptionsAreHarmless() {
        val s = Source()
        assertThrows(Refused::class.java) { s.parse("[".repeat(900_000).encodeToByteArray(), repo) }
        assertThrows(Refused::class.java) { s.parse("{\"a\":".repeat(200_000).encodeToByteArray(), repo) }
        val good = info("${base}PocketMail_1.2.3.apk")
        val rnd = Random(7)
        repeat(20_000) {
            val raw = good.toMutableList()
            repeat(1 + rnd.nextInt(4)) {
                val at = rnd.nextInt(raw.size)
                when (rnd.nextInt(3)) { 0 -> raw[at] = rnd.nextInt().toByte(); 1 -> raw.removeAt(at); else -> raw.add(at, "\"\\/.:{}[],".random(rnd).code.toByte()) }
            }
            try { s.parse(raw.toByteArray(), repo)?.let { assertTrue(it.url.startsWith("https://github.com/$repo/releases/download/v")) } } catch (_: Refused) { }
        }
    }

    @Test fun downloadsAreCheckedAndBounded() {
        val apk = Random(1).nextBytes(300_000)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/bon") { it.sendResponseHeaders(200, apk.size.toLong()); it.responseBody.use { o -> o.write(apk) } }
        server.createContext("/coupe") { it.sendResponseHeaders(200, apk.size.toLong()); runCatching { it.responseBody.write(apk, 0, 1000); it.close() } }
        server.createContext("/enorme") { it.sendResponseHeaders(200, 900L shl 20); it.close() }
        server.createContext("/panne") { it.sendResponseHeaders(503, -1); it.close() }
        server.createContext("/x/releases/latest/download/latest.json") { it.sendResponseHeaders(200, 0); runCatching { it.responseBody.use { o -> repeat(200) { o.write(ByteArray(1 shl 16) { 32 }) } } } }
        server.start()
        try {
            val at = "http://127.0.0.1:${server.address.port}"
            val sha = MessageDigest.getInstance("SHA-256").digest(apk).hex()
            val to = File.createTempFile("essai", ".apk")
            var seen = 0L
            Source(at).download(Release("1.0.0", "", "$at/bon", sha), to) { n, _ -> seen = n }
            assertEquals(apk.size.toLong(), seen)
            assertTrue(to.readBytes().contentEquals(apk))
            for ((path, h) in listOf("bon" to hash, "coupe" to sha, "enorme" to sha, "panne" to sha, "absent" to sha)) {
                assertThrows(path, Refused::class.java) { Source(at).download(Release("1.0.0", "", "$at/$path", h), to) { _, _ -> } }
            }
            // Description sans fin : arrêtée à 1 Mo.
            assertThrows(Refused::class.java) { Source(at).latest("x") }
        } finally { server.stop(0) }
    }

    @Test fun catalogueIsCoherent() {
        for (p in CATALOG) {
            assertEquals(1, CATALOG.count { it.id == p.id || p.cert != null && it.cert == p.cert })
            assertTrue(p.name, p.cert == null || Regex("[0-9a-f]{64}").matches(p.cert))
        }
    }
}
