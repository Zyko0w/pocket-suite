package app.pocket.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Une vérification par jour, quand le téléphone est connecté. Rien ne s'installe sans l'utilisateur. */
class CheckUpdates : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartJob(params: JobParameters): Boolean {
        val state = (application as App).state
        state.reload()
        scope.launch {
            val late = state.find().mapNotNull { (p, r) ->
                r.getOrNull()?.takeIf { r -> state.installed[p.id]?.let { it.genuine && newer(r.version, it.version) } == true }?.let { "${p.name} ${it.version}" }
            }
            val seen = prefs(this@CheckUpdates)
            val text = late.joinToString("\n")
            // Une même version n'est annoncée qu'une fois.
            if (late.isNotEmpty() && seen.getString("annonce", "") != text) { announce(text, late.size); seen.edit().putString("annonce", text).apply() }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = false.also { scope.cancel() }

    private fun announce(text: String, n: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("versions", "Mises à jour", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(this, "versions").setSmallIcon(R.drawable.ic_notify).setColor(getColor(R.color.brand))
            .setContentTitle(if (n > 1) "$n mises à jour disponibles" else "Mise à jour disponible").setContentText(text.replace("\n", ", "))
            .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build())
    }

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("reglages", Context.MODE_PRIVATE)
        private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java)

        fun on(c: Context) = jobs(c).getPendingJob(1) != null

        fun set(c: Context, on: Boolean) {
            if (!on) return jobs(c).cancel(1)
            jobs(c).schedule(JobInfo.Builder(1, ComponentName(c, CheckUpdates::class.java)).setPeriodic(24 * 3600_000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).setPersisted(true).build())
        }
    }
}
