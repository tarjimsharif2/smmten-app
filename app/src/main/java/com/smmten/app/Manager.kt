package com.smmten.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * App Manager integration (app.smmten.com):
 * device registration with reinstall dedupe, config popup/banner,
 * maintenance, update check + in-app APK install, notification
 * inbox feed. All calls blocking; use Net.bg / Net.run.
 */
object Manager {
    private const val API = Net.MANAGER + "/api/app"

    /**
     * Stable device fingerprint: SHA-256 of the Android ID, salted.
     * Reinstalling the app on the same phone yields the same
     * fingerprint, so App Manager never counts it as a new device.
     * Raw Android ID never leaves the phone. Falls back to a stored
     * random UUID only when Android ID is unavailable.
     */
    fun fingerprint(ctx: Context): String {
        return try {
            val androidId = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ANDROID_ID
            )
            if (!androidId.isNullOrBlank()) {
                val digest = MessageDigest.getInstance("SHA-256")
                digest.digest("smmten-device:$androidId".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
            } else {
                storedUuid(ctx)
            }
        } catch (_: Exception) {
            storedUuid(ctx)
        }
    }

    private fun storedUuid(ctx: Context): String {
        var id = Store.get(ctx, "device_uuid")
        if (id.isBlank()) {
            id = UUID.randomUUID().toString()
            Store.put(ctx, "device_uuid", id)
        }
        return id
    }

    /**
     * Register this device. [firstLaunch] sends event=install only
     * on the first launch after an install/reinstall (tracked by
     * install time + version), heartbeat otherwise.
     */
    fun registerDevice(ctx: Context, fcmToken: String? = null) {
        try {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val installMark = "${info.firstInstallTime}:${info.versionCode}"
            val isInstall = Store.get(ctx, "install_mark") != installMark
            val body = JSONObject().apply {
                put("fingerprint", fingerprint(ctx))
                put("event", if (isInstall) "install" else "heartbeat")
                val linkedUser = Store.get(ctx, "username")
                if (linkedUser.isNotBlank()) put("username", linkedUser)
                val linkedEmail = Store.get(ctx, "email")
                if (linkedEmail.isNotBlank()) put("email", linkedEmail)
                put("brand", Build.BRAND)
                put("model", Build.MODEL)
                put("manufacturer", Build.MANUFACTURER)
                put("android_version", Build.VERSION.RELEASE)
                put("sdk_int", Build.VERSION.SDK_INT)
                put("app_version", info.versionName)
                put("app_version_code", info.versionCode)
                val token = fcmToken ?: Store.get(ctx, "fcm_token")
                if (token.isNotBlank()) put("fcm_token", token)
                put("locale", Locale.getDefault().toLanguageTag())
                put("timezone", TimeZone.getDefault().id)
            }
            val resp = Net.request(
                ctx, "POST", "$API/register-device.php",
                json = body, sendCookies = false
            )
            if (resp.ok && isInstall) Store.put(ctx, "install_mark", installMark)
        } catch (_: Exception) {}
    }

    data class Popup(
        val id: String, val title: String, val body: String,
        val imageUrl: String, val buttonText: String, val buttonLink: String
    )

    data class AppConfig(
        val appName: String = "SMM TEN",
        val shareText: String = "",
        val shareLink: String = "https://smmten.com",
        val telegram: String = "",
        val whatsapp: String = "",
        val supportEmail: String = "",
        val copyright: String = "SMM TEN",
        val maintenance: Boolean = false,
        val maintenanceMessage: String = "",
        val popup: Popup? = null,
        val banner: Popup? = null
    )

    @Volatile var config: AppConfig = AppConfig()

    private fun parsePopup(o: JSONObject?): Popup? {
        o ?: return null
        return Popup(
            id = o.optString("id"),
            title = o.optString("title"),
            body = o.optString("body"),
            imageUrl = o.optString("image_url"),
            buttonText = o.optString("button_text"),
            buttonLink = o.optString("button_link")
        )
    }

    fun fetchConfig(ctx: Context): AppConfig {
        return try {
            val resp = Net.request(ctx, "GET", "$API/config.php", sendCookies = false)
            val json = resp.json() ?: return config
            val info = json.optJSONObject("app_info")
            val maint = json.optJSONObject("maintenance")
            config = AppConfig(
                appName = info?.optString("app_name")?.ifBlank { "SMM TEN" } ?: "SMM TEN",
                shareText = info?.optString("share_text") ?: "",
                shareLink = info?.optString("share_link")?.ifBlank { "https://smmten.com" }
                    ?: "https://smmten.com",
                telegram = info?.optString("telegram_link") ?: "",
                whatsapp = info?.optString("whatsapp_link") ?: "",
                supportEmail = info?.optString("support_email") ?: "",
                copyright = info?.optString("copyright") ?: "SMM TEN",
                maintenance = maint?.optBoolean("enabled") ?: false,
                maintenanceMessage = maint?.optString("message") ?: "",
                popup = parsePopup(json.optJSONObject("popup")),
                banner = parsePopup(json.optJSONObject("banner"))
            )
            config
        } catch (_: Exception) {
            config
        }
    }

    data class Update(
        val available: Boolean,
        val force: Boolean,
        val version: String,
        val versionCode: Int,
        val apkUrl: String,
        val apkSize: Long,
        val changelog: String,
        val maintenance: Boolean,
        val maintenanceMessage: String
    )

    fun checkUpdate(ctx: Context): Update? {
        return try {
            val code = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode
            val resp = Net.request(
                ctx, "GET", "$API/check-update.php?version_code=$code",
                sendCookies = false
            )
            val json = resp.json() ?: return null
            val maint = json.optJSONObject("maintenance")
            Update(
                available = json.optBoolean("update_available"),
                force = json.optBoolean("force_update"),
                version = json.optString("latest_version"),
                versionCode = json.optInt("latest_version_code"),
                apkUrl = json.optString("apk_url"),
                apkSize = json.optLong("apk_size_bytes"),
                changelog = json.optString("changelog"),
                maintenance = maint?.optBoolean("enabled") ?: false,
                maintenanceMessage = maint?.optString("message") ?: ""
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Download the APK and hand it to the system installer. */
    fun downloadAndInstall(
        ctx: Context, apkUrl: String,
        onProgress: (Int) -> Unit, onDone: (Boolean) -> Unit
    ) {
        Net.bg {
            val dir = File(ctx.cacheDir, "updates")
            val file = File(dir, "smmten-update.apk")
            val ok = Net.download(apkUrl, file) { p -> Net.ui { onProgress(p) } }
            Net.ui {
                if (ok) {
                    try {
                        val uri: Uri = FileProvider.getUriForFile(
                            ctx, "com.smmten.app.fileprovider", file
                        )
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                            )
                        }
                        ctx.startActivity(intent)
                        onDone(true)
                    } catch (_: Exception) {
                        onDone(false)
                    }
                } else onDone(false)
            }
        }
    }

    data class InboxItem(
        val id: String, val title: String, val body: String,
        val imageUrl: String, val linkUrl: String, val sentAt: String
    )

    fun fetchInbox(ctx: Context): List<InboxItem> {
        return try {
            val resp = Net.request(
                ctx, "GET", "$API/notifications.php?limit=50", sendCookies = false
            )
            val arr = resp.json()?.optJSONArray("notifications") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                InboxItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    body = o.optString("body"),
                    imageUrl = o.optString("image_url"),
                    linkUrl = o.optString("link_url"),
                    sentAt = o.optString("sent_at")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
