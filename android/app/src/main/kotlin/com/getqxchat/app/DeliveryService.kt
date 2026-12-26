package com.getqxchat.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.getqxchat.ui.core.Notification as CoreNotification
import com.getqxchat.ui.i18n.AccountStrings
import com.getqxchat.ui.state.shown

private const val SERVICE_CHANNEL = "delivery"
private const val MESSAGES_CHANNEL = "messages"
private const val SERVICE_NOTIFICATION = 1

/**
 * Keeps the process in the foreground while an account is signed in, so
 * Android neither freezes the connection nor ends the process when the
 * task is swiped away: the state holder and its feed live in
 * [QxApplication]. There is no push (no third party learns when we get
 * mail); the app's own connection is the only delivery. Its notification
 * says only that messages are being received.
 */
class DeliveryService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = strings(this)
        channels(this, s)
        val ongoing = Notification.Builder(this, SERVICE_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(s.serviceRunning)
            .setContentIntent(openApp(this))
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(SERVICE_NOTIFICATION, ongoing, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(SERVICE_NOTIFICATION, ongoing)
        }
        // Not restarted by the system after a kill: the vault is locked then, and the user opens the app.
        return START_NOT_STICKY
    }

    companion object {
        fun start(context: Context) {
            context.startForegroundService(Intent(context, DeliveryService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DeliveryService::class.java))
        }
    }
}

private fun strings(context: Context): AccountStrings =
    com.getqxchat.ui.i18n.Strings.forLanguage(context.resources.configuration.locales[0].language).account

private fun channels(context: Context, s: AccountStrings) {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel(SERVICE_CHANNEL, s.serviceChannel, NotificationManager.IMPORTANCE_MIN))
    manager.createNotificationChannel(
        NotificationChannel(MESSAGES_CHANNEL, s.messagesChannel, NotificationManager.IMPORTANCE_HIGH).apply {
            // The lock screen shows the public version only.
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        },
    )
}

private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/**
 * Posts a message notification with what the core left in it: by default
 * "New message" and a count, a name or a text only when the chat's
 * setting allows it. The lock screen gets the bare version in every case.
 * One notification per chat, replaced by the next one; the chat's id is
 * hashed into the notification id, never shown.
 */
fun postMessage(context: Context, n: CoreNotification) {
    val s = strings(context)
    channels(context, s)
    val (title, body) = n.shown(s)
    val public = Notification.Builder(context, MESSAGES_CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_chat)
        .setContentTitle(s.newMessage)
        .build()
    val shown = NotificationCompat.Builder(context, MESSAGES_CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_chat)
        .setContentTitle(title)
        .setContentText(body)
        .setNumber(n.unread)
        .setContentIntent(openApp(context))
        .setAutoCancel(true)
        .setCategory(Notification.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        // android.app.Notification.Builder has no setSilent; a silent notification alerts nothing.
        .apply { if (n.silent) { setSound(null); setVibrate(null); setDefaults(0) } }
        .setPublicVersion(public)
        .build()
    context.getSystemService(NotificationManager::class.java).notify(n.contact.raw.hashCode(), shown)
}
