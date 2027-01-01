package ir.mahdi.irannav.nav

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import ir.mahdi.irannav.MainActivity
import ir.mahdi.irannav.R

/**
 * v3.9.0: سرویس پیش‌زمینه (نوع location) فقط در مدت مسیریابی.
 * خودش موقعیت نمی‌گیرد؛ با بودنش اپ «پیش‌زمینه» حساب می‌شود و شنوندهٔ LocationManager و صدای
 * راهنما در MainActivity با صفحهٔ خاموش یا رفتن به اپ دیگر هم ادامه می‌دهند.
 */
class NavService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "مسیریابی", NotificationManager.IMPORTANCE_LOW).apply {
                description = "اعلان ثابت در مدت راهنمای مسیر"
                setShowBadge(false)
            })
        }
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "راهنمای مسیر فعال است"
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("مسیریاب ایران")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(ID, n)
        }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "nav"
        private const val ID = 7301
        const val EXTRA_TEXT = "text"

        fun start(ctx: Context, text: String) {
            val i = Intent(ctx, NavService::class.java).putExtra(EXTRA_TEXT, text)
            runCatching { ctx.startForegroundService(i) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, NavService::class.java)) }
        }
    }
}
