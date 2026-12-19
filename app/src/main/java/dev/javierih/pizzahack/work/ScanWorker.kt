package dev.javierih.pizzahack.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.javierih.pizzahack.BuildConfig
import dev.javierih.pizzahack.MainActivity
import dev.javierih.pizzahack.R
import dev.javierih.pizzahack.data.DealRepository
import dev.javierih.pizzahack.data.Updater
import dev.javierih.pizzahack.data.visible
import java.util.concurrent.TimeUnit

/** Scans every few hours and notifies about new codes that pass the user's filters. */
class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        checkUpdate()
        val repo = DealRepository(applicationContext)
        val res = runCatching { repo.scan() }.getOrElse { return Result.retry() }
        val interesting = res.newDeals.visible(repo.onlyMedium, repo.hideOtherZones, onlyCodes = false, chain = null, onlyDelivery = repo.onlyDelivery, onlyPriced = repo.onlyPriced)
        if (interesting.isNotEmpty()) notify(interesting.size, interesting.take(5).map {
            "${it.chain.short} ${it.code?.let { c -> "[$c] " } ?: ""}${it.title}"
        })
        return Result.success()
    }

    /** Notifies once per new version found on GitHub. */
    private suspend fun checkUpdate() {
        val r = runCatching { Updater.check(BuildConfig.VERSION_NAME) }.getOrNull() ?: return
        val prefs = applicationContext.getSharedPreferences("pizzahack", Context.MODE_PRIVATE)
        if (prefs.getString(KEY_UPDATE_NOTIFIED, null) == r.version) return
        UpdateInstaller.notifyAvailable(applicationContext, r)
        prefs.edit().putString(KEY_UPDATE_NOTIFIED, r.version).apply()
    }

    private fun notify(count: Int, lines: List<String>) {
        val ctx = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pizza)
            .setContentTitle("> $count NUEVO${if (count > 1) "S" else ""} DESCUENTO${if (count > 1) "S" else ""} DETECTADO${if (count > 1) "S" else ""}")
            .setContentText(lines.first())
            .setStyle(style)
            .setColor(0xFFFF2BD6.toInt())
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(1, n)
    }

    companion object {
        const val CHANNEL = "new_deals"
        private const val WORK = "pizza-scan"
        private const val KEY_UPDATE_NOTIFIED = "updateNotified"

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Nuevos descuentos", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<ScanWorker>(4, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
