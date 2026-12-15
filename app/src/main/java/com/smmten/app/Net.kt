package com.smmten.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Minimal HTTP layer (HttpURLConnection, no extra dependency).
 * Keeps a persistent cookie jar for the smmten.com Laravel session
 * (cookies stored encrypted via [SecureStore]) and sends a normal
 * Android browser UA — the panel is behind Cloudflare and rejects
 * non-browser agents.
 */
object Net {
    const val PANEL = "https://smmten.com"
    const val MANAGER = "https://app.smmten.com"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val pool = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())

    fun ui(block: () -> Unit) = main.post(block)

    /** Run [work] on a background thread, deliver result on main. */
    fun <T> run(work: () -> T, done: (T) -> Unit) {
        pool.execute {
            val result = try {
                work()
            } catch (e: Exception) {
                // Panel/Manager calls handle their own errors; this is
                // a last-resort guard so the UI callback always fires.
                @Suppress("UNCHECKED_CAST")
                (e as? T) ?: (null as T)
            }
            main.post { done(result) }
        }
    }

    fun bg(work: () -> Unit) = pool.execute { try { work() } catch (_: Exception) {} }

    class Resp(
        val code: Int,
        val body: String,
        val finalUrl: String,
        val headers: Map<String, List<String>>
    ) {
        val ok: Boolean get() = code in 200..299
        fun json(): JSONObject? = try { JSONObject(body) } catch (_: Exception) { null }
        /** True when the panel bounced us to the login page. */
        val isLoginRedirect: Boolean
            get() = finalUrl.contains("/login") && !finalUrl.contains("/login?")
    }

    // ---- cookie jar (smmten.com session) ----
    private var cookies: MutableMap<String, String>? = null

    @Synchronized
    private fun jar(ctx: Context): MutableMap<String, String> {
        cookies?.let { return it }
        val map = mutableMapOf<String, String>()
        val raw = SecureStore.get(ctx, "cookies")
        if (raw.isNotBlank()) {
            try {
                val o = JSONObject(raw)
                o.keys().forEach { k -> map[k] = o.optString(k) }
            } catch (_: Exception) {}
        }
        cookies = map
        return map
    }

    @Synchronized
    private fun saveJar(ctx: Context) {
        val map = cookies ?: return
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        SecureStore.put(ctx, "cookies", o.toString())
    }

    fun clearCookies(ctx: Context) {
        synchronized(this) { cookies = mutableMapOf() }
        SecureStore.remove(ctx, "cookies")
    }

    fun hasSession(ctx: Context): Boolean =
        jar(ctx).keys.any { it == "rentalpanelbd" || it.contains("session", true) }

    /** Cookie header for seeding the in-app browser tab. */
    fun cookieHeaderForWebView(ctx: Context): String = cookieHeader(ctx)

    /**
     * Import a "name=value; name2=value2" cookie header (from the
     * in-app browser tab after captcha/Google/payment steps) into
     * the persistent jar. Returns true when a session cookie landed.
     */
    fun importCookies(ctx: Context, header: String): Boolean {
        val map = jar(ctx)
        var changed = false
        header.split(";").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val name = pair.substring(0, eq).trim()
                val value = pair.substring(eq + 1).trim()
                if (name.isNotBlank() && value.isNotBlank() && map[name] != value) {
                    map[name] = value
                    changed = true
                }
            }
        }
        if (changed) saveJar(ctx)
        return hasSession(ctx)
    }

    private fun absorbCookies(ctx: Context, conn: HttpURLConnection) {
        val setCookies = conn.headerFields["Set-Cookie"] ?: return
        val map = jar(ctx)
        var changed = false
        for (sc in setCookies) {
            val first = sc.substringBefore(';')
            val eq = first.indexOf('=')
            if (eq <= 0) continue
            val name = first.substring(0, eq).trim()
            val value = first.substring(eq + 1).trim()
            if (value.isEmpty() || value == "deleted") {
                if (map.remove(name) != null) changed = true
            } else if (map[name] != value) {
                map[name] = value
                changed = true
            }
        }
        if (changed) saveJar(ctx)
    }

    private fun cookieHeader(ctx: Context): String =
        jar(ctx).entries.joinToString("; ") { "${it.key}=${it.value}" }

    /**
     * One request. Redirects are followed manually (max 5) so
     * Set-Cookie headers on every hop are absorbed and the final
     * URL is known (login/2FA detection depends on it).
     */
    fun request(
        ctx: Context,
        method: String,
        url: String,
        form: Map<String, String>? = null,
        json: JSONObject? = null,
        headers: Map<String, String> = emptyMap(),
        sendCookies: Boolean = true,
        timeoutMs: Int = 20000
    ): Resp {
        var currentUrl = url
        var currentMethod = method
        var bodyBytes: ByteArray? = null
        var contentType: String? = null
        when {
            json != null -> {
                bodyBytes = json.toString().toByteArray(Charsets.UTF_8)
                contentType = "application/json"
            }
            form != null -> {
                bodyBytes = form.entries.joinToString("&") {
                    URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
                }.toByteArray(Charsets.UTF_8)
                contentType = "application/x-www-form-urlencoded"
            }
        }
        var lastHeaders: Map<String, List<String>> = emptyMap()
        repeat(6) { hop ->
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = currentMethod
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/html,application/json,*/*")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
                if (sendCookies) {
                    val ch = cookieHeader(ctx)
                    if (ch.isNotBlank()) setRequestProperty("Cookie", ch)
                }
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (bodyBytes != null && hop == 0) {
                    doOutput = true
                    contentType?.let { setRequestProperty("Content-Type", it) }
                }
            }
            if (bodyBytes != null && hop == 0) {
                conn.outputStream.use { it.write(bodyBytes) }
            }
            val code = conn.responseCode
            lastHeaders = conn.headerFields.filterKeys { it != null }
            if (sendCookies) absorbCookies(ctx, conn)
            if (code in 301..303 || code == 307 || code == 308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (!loc.isNullOrBlank()) {
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    if (code != 307 && code != 308) {
                        currentMethod = "GET"
                        bodyBytes = null
                    }
                    return@repeat
                }
            }
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            conn.disconnect()
            return Resp(code, text, currentUrl, lastHeaders)
        }
        return Resp(0, "", currentUrl, lastHeaders)
    }

    fun get(ctx: Context, url: String, headers: Map<String, String> = emptyMap()): Resp =
        request(ctx, "GET", url, headers = headers)

    fun postForm(
        ctx: Context, url: String, form: Map<String, String>,
        headers: Map<String, String> = emptyMap()
    ): Resp = request(ctx, "POST", url, form = form, headers = headers)

    /** Multipart POST for ticket attachments. */
    fun postMultipart(
        ctx: Context,
        url: String,
        fields: Map<String, String>,
        fileField: String?,
        file: File?,
        mime: String = "image/jpeg"
    ): Resp {
        val boundary = "----SmmTen" + System.currentTimeMillis()
        val out = ByteArrayOutputStream()
        fun w(s: String) = out.write(s.toByteArray(Charsets.UTF_8))
        fields.forEach { (k, v) ->
            w("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
        }
        if (fileField != null && file != null && file.exists()) {
            w("--$boundary\r\nContent-Disposition: form-data; name=\"$fileField\"; " +
                "filename=\"${file.name}\"\r\nContent-Type: $mime\r\n\r\n")
            out.write(file.readBytes())
            w("\r\n")
        }
        w("--$boundary--\r\n")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30000
            readTimeout = 30000
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val ch = cookieHeader(ctx)
            if (ch.isNotBlank()) setRequestProperty("Cookie", ch)
        }
        conn.outputStream.use { it.write(out.toByteArray()) }
        val code = conn.responseCode
        absorbCookies(ctx, conn)
        val loc = conn.getHeaderField("Location")
        val stream = if (code in 200..399) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return if (code in 301..303 && !loc.isNullOrBlank()) {
            get(ctx, URL(URL(url), loc).toString())
        } else Resp(code, text, url, emptyMap())
    }

    /** Download bytes (images, APK update). Returns null on failure. */
    fun download(url: String, dest: File, onProgress: ((Int) -> Unit)? = null): Boolean {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                setRequestProperty("User-Agent", UA)
            }
            if (conn.responseCode !in 200..299) return false
            val total = conn.contentLength.toLong()
            dest.parentFile?.mkdirs()
            conn.inputStream.use { input ->
                dest.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress?.invoke((done * 100 / total).toInt())
                    }
                }
            }
            conn.disconnect()
            dest.length() > 0
        } catch (_: Exception) {
            false
        }
    }

    fun downloadBytes(url: String): ByteArray? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("User-Agent", UA)
        }
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.use { it.readBytes() }.also { conn.disconnect() }
    } catch (_: Exception) {
        null
    }
}
