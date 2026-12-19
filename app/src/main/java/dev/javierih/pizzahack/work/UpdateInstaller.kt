package dev.javierih.pizzahack.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.javierih.pizzahack.BuildConfig
import dev.javierih.pizzahack.MainActivity
import dev.javierih.pizzahack.R
import dev.javierih.pizzahack.data.Release
import java.io.File

/** Installs a downloaded APK over the running app with PackageInstaller. */
object UpdateInstaller {
    const val CHANNEL = "updates"
    const val EXTRA_UPDATE = "dev.javierih.pizzahack.START_UPDATE"
    private const val NOTIF_ID = 2

    fun install(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            // Android 12+: an app updating itself can skip the confirmation dialog.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val cb = PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallResultReceiver::class.java), flags)
            s.commit(cb.intentSender)
        }
    }

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Actualizaciones", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /** "New version" notification; tapping it opens the app and starts the update. */
    fun notifyAvailable(ctx: Context, r: Release) {
        val intent = Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_UPDATE, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        post(ctx, "> NUEVA VERSIÓN v${r.version}", "Toca para actualizar desde v${BuildConfig.VERSION_NAME}",
            PendingIntent.getActivity(ctx, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    fun notifyUpdated(ctx: Context) {
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        post(ctx, "> ACTUALIZADO A v${BuildConfig.VERSION_NAME}", "PIZZA//HACK está al día.", pi)
    }

    private fun post(ctx: Context, title: String, text: String, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pizza)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(0xFF2BF5FF.toInt())
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n)
    }
}

/** Receives the install result; shows the system dialog if Android still wants a confirmation. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // the process is replaced; UpdatedReceiver reports it
            else -> Toast.makeText(
                ctx, "> UPDATE FALLIDO: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "?"}", Toast.LENGTH_LONG
            ).show()
        }
    }
}

/** Fires after the app has been replaced by a newer version. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) UpdateInstaller.notifyUpdated(ctx)
    }
}
