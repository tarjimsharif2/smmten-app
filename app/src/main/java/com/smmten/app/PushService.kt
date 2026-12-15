package com.smmten.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONArray
import org.json.JSONObject

/**
 * FCM push from App Manager. Pushes are data-only with keys
 * title/body/url/image_url/push_id, so the app always records the
 * inbox entry and shows big-picture notifications itself.
 * Without google-services.json Firebase never initializes and this
 * service simply never fires — the rest of the app is unaffected.
 */
class PushService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Store.put(this, "fcm_token", token)
        Net.bg { Manager.registerDevice(this, token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val title = data["title"] ?: message.notification?.title ?: "SMM TEN"
        val body = data["body"] ?: message.notification?.body ?: ""
        val url = data["url"] ?: ""
        val imageUrl = data["image_url"] ?: ""
        val pushId = data["push_id"] ?: System.currentTimeMillis().toString()
        saveToInbox(this, pushId, title, body, url, imageUrl)
        showNotification(this, pushId, title, body, url, imageUrl)
    }

    companion object {
        const val CHANNEL_ID = "smmten_push"

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "SMM TEN updates",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Offers, announcements and app updates" }
            )
        }

        /** Fetch + store the FCM token; safe when Firebase is absent. */
        fun refreshToken(ctx: Context) {
            try {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        val token = task.result
                        if (!token.isNullOrBlank()) {
                            Store.put(ctx, "fcm_token", token)
                            Net.bg { Manager.registerDevice(ctx, token) }
                        }
                    }
                }
            } catch (_: Exception) {
                // No google-services.json yet: push stays inactive.
            }
        }

        data class SavedPush(
            val id: String, val title: String, val body: String,
            val url: String, val imageUrl: String, val time: Long
        )

        fun loadInbox(ctx: Context): List<SavedPush> {
            val raw = Store.get(ctx, "push_inbox", "[]")
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    SavedPush(
                        o.optString("id"), o.optString("t"), o.optString("b"),
                        o.optString("u"), o.optString("img"), o.optLong("ts")
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun saveToInbox(
            ctx: Context, id: String, title: String, body: String,
            url: String, imageUrl: String
        ) {
            val list = loadInbox(ctx).toMutableList()
            if (list.any { it.id == id && id.isNotBlank() }) return
            list.add(0, SavedPush(id, title, body, url, imageUrl, System.currentTimeMillis()))
            val arr = JSONArray()
            list.take(50).forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id); put("t", p.title); put("b", p.body)
                    put("u", p.url); put("img", p.imageUrl); put("ts", p.time)
                })
            }
            Store.put(ctx, "push_inbox", arr.toString())
            Store.putInt(ctx, "push_unread", Store.getInt(ctx, "push_unread") + 1)
        }

        fun unread(ctx: Context): Int = Store.getInt(ctx, "push_unread")

        fun markAllRead(ctx: Context) = Store.putInt(ctx, "push_unread", 0)

        fun clearInbox(ctx: Context) {
            Store.remove(ctx, "push_inbox")
            Store.putInt(ctx, "push_unread", 0)
        }

        fun showNotification(
            ctx: Context, id: String, title: String, body: String,
            url: String, imageUrl: String
        ) {
            ensureChannel(ctx)
            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("route", "notifications")
                if (url.isNotBlank()) putExtra("push_url", url)
            }
            val pending = PendingIntent.getActivity(
                ctx, id.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
            if (imageUrl.startsWith("https://")) {
                try {
                    val bytes = Net.downloadBytes(imageUrl)
                    if (bytes != null) {
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            builder.setLargeIcon(bmp)
                                .setStyle(
                                    NotificationCompat.BigPictureStyle()
                                        .bigPicture(bmp)
                                        .bigLargeIcon(null as android.graphics.Bitmap?)
                                        .setSummaryText(body)
                                )
                        }
                    }
                } catch (_: Exception) {}
            }
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.notify(id.hashCode(), builder.build())
        }
    }
}
