package app.pocket.launcher

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Le vrai Pocket Mail publié, sur un vrai Android : lui seul passe. */
@RunWith(AndroidJUnit4::class)
class VerifyTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val mail = CATALOG.first { it.id == "app.pocket.mail" }

    @Test fun onlyTheGenuineApkPasses() {
        val apk = File(context.cacheDir, "vrai.apk")
        val r = Source().run { latest(mail.repo)!!.also { download(it, apk) { _, _ -> } } }
        context.verify(apk, mail.id, mail.cert!!, r.version)

        // Une autre version annoncée, une autre application, un autre auteur : tout est refusé.
        assertThrows(Refused::class.java) { context.verify(apk, mail.id, mail.cert!!, "99.0.0") }
        assertThrows(Refused::class.java) { context.verify(apk, "app.pocket.torrent", mail.cert!!, r.version) }
        assertThrows(Refused::class.java) { context.verify(apk, mail.id, context.ownCert(), r.version) }

        // Un octet changé, un fichier coupé, un fichier quelconque.
        val good = apk.readBytes()
        for (at in listOf(good.size / 3, good.size / 2, good.size * 2 / 3)) {
            apk.writeBytes(good.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() })
            assertThrows("octet $at", Refused::class.java) { context.verify(apk, mail.id, mail.cert!!, r.version) }
        }
        apk.writeBytes(good.copyOf(good.size / 2))
        assertThrows(Refused::class.java) { context.verify(apk, mail.id, mail.cert!!, r.version) }
        apk.writeBytes(ByteArray(5000) { 7 })
        assertThrows(Refused::class.java) { context.verify(apk, mail.id, mail.cert!!, r.version) }
        // Le vrai launcher de test, signé par quelqu'un d'autre, qui se ferait passer pour Pocket Mail.
        val own = File(context.applicationInfo.sourceDir)
        assertThrows(Refused::class.java) { context.verify(own, mail.id, mail.cert!!, BuildConfig.VERSION_NAME) }
        assertTrue(apk.delete())
    }
}
