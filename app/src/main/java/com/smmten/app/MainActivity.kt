package com.smmten.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.json.JSONObject

/**
 * SMM TEN WebView app (Sharif's order, 15 Dec 2026: "ওয়েব ভিউই বানান").
 * Main screen is the real https://smmten.com website in a full-screen
 * WebView, so design/options/features are same-to-same by construction.
 * Native layer keeps only App Manager features: device registration
 * with reinstall dedupe, config popup/banner, maintenance, in-app
 * update, FCM push + notification inbox (discreet bell button).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var progress: ProgressBar
    private lateinit var splash: View
    private lateinit var errorBox: View
    private lateinit var bannerBox: LinearLayout
    private var bellBadge: TextView? = null
    private var firstPageLoaded = false
    private var popupShownFor = ""
    private var updateChecked = false
    private var pendingInbox = false
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = fileCallback
        fileCallback = null
        if (cb == null) return@registerForActivityResult
        val uris = if (result.resultCode == RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        } else null
        cb.onReceiveValue(uris)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Float, stroke: Int? = null) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = radius * resources.displayMetrics.density
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun text(s: String, size: Float, bold: Boolean = false,
                     color: Int = Color.WHITE, gravity: Int = Gravity.START) =
        TextView(this).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(color)
            this.gravity = gravity
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this).apply { setBackgroundColor(NAVY) }
        // Proper status-bar / navigation-bar insets: nothing under the
        // phone status bar (the v1.0.0 overlap complaint).
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or
                    WindowInsetsCompat.Type.navigationBars()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(column)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(ORANGE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)
            )
        }
        column.addView(progress)

        bannerBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(bannerBox)

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(NAVY)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                // Normal mobile Chrome UA (no "; wv"): Google login and
                // Cloudflare treat it as a real browser.
                userAgentString =
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                textZoom = 100
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(false)
                safeBrowsingEnabled = true
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = Client()
            webChromeClient = Chrome()
            setDownloadListener { url, userAgent, contentDisposition, mime, _ ->
                downloadFile(url, userAgent, contentDisposition, mime)
            }
        }

        swipe = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            setColorSchemeColors(ORANGE, PINK)
            setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 }
            setOnRefreshListener { webView.reload() }
            addView(webView)
        }
        column.addView(swipe)

        // Splash overlay (website colours) until first page loads.
        splash = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(NAVY)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            val logo = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            logo.addView(text("SMM", 34f, true, Color.WHITE))
            logo.addView(text("TEN", 34f, true, ORANGE))
            addView(logo)
            addView(text("SOCIAL MEDIA MARKETING", 11f, true,
                Color.parseColor("#9AA3C7"), Gravity.CENTER))
            val bar = ProgressBar(this@MainActivity).apply {
                indeterminateTintList =
                    android.content.res.ColorStateList.valueOf(ORANGE)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                    topMargin = dp(28)
                }
            }
            addView(bar)
        }
        root.addView(splash)

        // Offline / error overlay with Retry.
        errorBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(NAVY)
            setPadding(dp(32), dp(32), dp(32), dp(32))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            addView(text("SMM", 28f, true, Color.WHITE, Gravity.CENTER))
            addView(text("No connection", 20f, true, Color.WHITE, Gravity.CENTER).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(18) }
            })
            addView(text(
                "Check your internet connection and try again.",
                14f, false, Color.parseColor("#9AA3C7"), Gravity.CENTER
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })
            addView(text("Retry", 16f, true, Color.WHITE, Gravity.CENTER).apply {
                background = rounded(ORANGE, 14f)
                setPadding(dp(44), dp(14), dp(44), dp(14))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(24) }
                setOnClickListener {
                    errorBox.visibility = View.GONE
                    splash.visibility = View.VISIBLE
                    webView.reload()
                }
            })
        }
        root.addView(errorBox)

        // Discreet native bell (notifications / share / update menu),
        // sitting above the website's own WhatsApp floating button.
        root.addView(bellButton())

        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack()
                else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        val startUrl = intentUrl(intent) ?: HOME
        if (intent?.getStringExtra("route") == "notifications") pendingInbox = true
        webView.loadUrl(startUrl)
        startup()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getStringExtra("route") == "notifications") pendingInbox = true
        intentUrl(intent)?.let { webView.loadUrl(it) }
        if (pendingInbox && firstPageLoaded) {
            pendingInbox = false
            showInbox()
        }
        refreshBell()
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        refreshBell()
    }

    private fun intentUrl(intent: Intent?): String? {
        val push = intent?.getStringExtra("push_url")
        if (!push.isNullOrBlank() && push.startsWith("https://")) return push
        val data = intent?.data
        if (data != null && data.scheme == "https") return data.toString()
        return null
    }

    // ---------------- WebView clients ----------------

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView?, request: WebResourceRequest?
        ): Boolean {
            val url = request?.url?.toString() ?: return false
            return handleUrl(url)
        }

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            return handleUrl(url)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            swipe.isRefreshing = false
            CookieManager.getInstance().flush()
            if (!firstPageLoaded) {
                firstPageLoaded = true
                splash.visibility = View.GONE
                if (pendingInbox) {
                    pendingInbox = false
                    showInbox()
                }
            }
            if (url != null && isPanelUrl(url)) detectUsername()
        }

        override fun onReceivedError(
            view: WebView?, request: WebResourceRequest?, error: WebResourceError?
        ) {
            if (request?.isForMainFrame == true) {
                swipe.isRefreshing = false
                splash.visibility = View.GONE
                errorBox.visibility = View.VISIBLE
            }
        }
    }

    private fun isPanelUrl(url: String): Boolean {
        val host = Uri.parse(url).host ?: return false
        return host == "smmten.com" || host.endsWith(".smmten.com")
    }

    /** Returns true when the URL was handled outside the WebView. */
    private fun handleUrl(url: String): Boolean {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: ""
        when (scheme) {
            "http", "https" -> {
                // Telegram / WhatsApp links open their apps; everything
                // else (panel, Google login, payment gateways) stays in
                // the WebView so sessions and redirects keep working.
                if (host == "t.me" || host == "telegram.me" ||
                    host == "wa.me" || host == "api.whatsapp.com" ||
                    host == "chat.whatsapp.com"
                ) {
                    openExternal(uri)
                    return true
                }
                return false
            }
            "intent" -> {
                try {
                    val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    val fallback = intent.getStringExtra("browser_fallback_url")
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                        if (!fallback.isNullOrBlank()) webView.loadUrl(fallback)
                    }
                } catch (_: Exception) {}
                return true
            }
            else -> {
                // tel:, mailto:, sms:, whatsapp:, tg:, bkash: etc.
                openExternal(uri)
                return true
            }
        }
    }

    private fun openExternal(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            Toast.makeText(this, "No app found to open this link", Toast.LENGTH_SHORT).show()
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            progress.progress = newProgress
            progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
        }

        override fun onShowFileChooser(
            webView: WebView?,
            callback: ValueCallback<Array<Uri>>?,
            params: FileChooserParams?
        ): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = callback
            return try {
                val intent = params?.createIntent()
                    ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        type = "image/*"
                        addCategory(Intent.CATEGORY_OPENABLE)
                    }
                filePicker.launch(intent)
                true
            } catch (_: Exception) {
                fileCallback = null
                false
            }
        }
    }

    private fun downloadFile(
        url: String, userAgent: String?, contentDisposition: String?, mime: String?
    ) {
        try {
            val name = URLUtil.guessFileName(url, contentDisposition, mime)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mime)
                addRequestHeader("User-Agent", userAgent ?: webView.settings.userAgentString)
                CookieManager.getInstance().getCookie(url)?.let {
                    addRequestHeader("Cookie", it)
                }
                setTitle(name)
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            }
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "Downloading $name", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            openExternal(Uri.parse(url))
        }
    }

    /** Link the App Manager device footprint to the panel username. */
    private fun detectUsername() {
        val js = """
            (function(){
              var t = document.body ? document.body.innerText : '';
              var m = t.match(/Good (?:Morning|Afternoon|Evening),?\s+([A-Za-z0-9_.\-]+)/);
              if (m) return m[1];
              var els = document.querySelectorAll('[class*="user-name"],[class*="username"]');
              for (var i = 0; i < els.length; i++) {
                var v = (els[i].innerText || '').trim();
                if (v && v.length < 40 && v.indexOf(' ') < 0) return v;
              }
              return '';
            })()
        """.trimIndent()
        webView.evaluateJavascript(js) { raw ->
            try {
                val name = JSONObject("{\"v\":$raw}").optString("v").trim()
                if (name.isNotBlank() && name != Store.get(this, "username")) {
                    Store.put(this, "username", name)
                    Net.bg { Manager.registerDevice(this) }
                }
            } catch (_: Exception) {}
        }
    }

    // ---------------- native bell + menu + inbox ----------------

    private fun bellButton(): View {
        val frame = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(52), dp(52),
                Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(14)
                bottomMargin = dp(96) // above the site's WhatsApp button
            }
            elevation = dp(6).toFloat()
        }
        val btn = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(235, 27, 18, 48))
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            isClickable = true
            setOnClickListener { showMenu() }
            layoutParams = FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER)
        }
        btn.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_bell)
            setColorFilter(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
        })
        frame.addView(btn)
        bellBadge = text("", 10f, true, Color.WHITE, Gravity.CENTER).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E5484D"))
            }
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(dp(18), dp(18),
                Gravity.TOP or Gravity.END)
        }
        frame.addView(bellBadge)
        return frame
    }

    private fun refreshBell() {
        val unread = PushService.unread(this)
        bellBadge?.apply {
            text = unread.toString()
            visibility = if (unread > 0) View.VISIBLE else View.GONE
        }
    }

    private fun showMenu() {
        val items = arrayOf("Notifications", "Share App", "Check for Update", "Reload")
        AlertDialog.Builder(this)
            .setTitle("SMM TEN")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showInbox()
                    1 -> shareApp()
                    2 -> checkUpdate(manual = true)
                    3 -> webView.reload()
                }
            }
            .show()
    }

    private fun shareApp() {
        val shareText = Manager.config.shareText.ifBlank { "Download the SMM TEN app" } +
            "\n" + Manager.config.shareLink
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }, "Share SMM TEN"
            )
        )
    }

    private data class InboxRow(val title: String, val body: String, val url: String)

    private fun showInbox() {
        PushService.markAllRead(this)
        refreshBell()
        val local = PushService.loadInbox(this).map { InboxRow(it.title, it.body, it.url) }
        val loading = AlertDialog.Builder(this)
            .setTitle("Notifications")
            .setMessage("Loading…")
            .setNegativeButton("Close", null)
            .show()
        Net.run({ Manager.fetchInbox(this) }) { remote ->
            loading.dismiss()
            val rows = (local + remote.map { InboxRow(it.title, it.body, it.linkUrl) })
                .distinctBy { it.title + "|" + it.body }
            if (rows.isEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("Notifications")
                    .setMessage("No notifications yet.")
                    .setPositiveButton("OK", null)
                    .show()
                return@run
            }
            val labels = rows.map {
                if (it.body.isBlank()) it.title else "${it.title}\n${it.body}"
            }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Notifications")
                .setItems(labels) { _, which ->
                    val url = rows[which].url
                    if (url.startsWith("https://")) {
                        if (handleUrl(url).not()) webView.loadUrl(url)
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    // ---------------- App Manager: config / update ----------------

    private fun startup() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001
            )
        }
        PushService.ensureChannel(this)
        PushService.refreshToken(this)
        refreshBell()
        Net.bg {
            Manager.registerDevice(this)
            val cfg = Manager.fetchConfig(this)
            val update = Manager.checkUpdate(this)
            Net.ui {
                if (cfg.maintenance || update?.maintenance == true) {
                    maintenanceDialog(
                        cfg.maintenanceMessage.ifBlank {
                            update?.maintenanceMessage ?: "Under maintenance"
                        }
                    )
                } else {
                    cfg.banner?.let { showBanner(it) }
                    cfg.popup?.let { showPopup(it) }
                    if (update != null && update.available && !updateChecked) {
                        updateChecked = true
                        updateDialog(update)
                    }
                }
            }
        }
    }

    private fun showBanner(banner: Manager.Popup) {
        if (banner.title.isBlank() && banner.body.isBlank()) return
        if (banner.id.isNotBlank() && Store.get(this, "banner_seen") == banner.id) return
        bannerBox.removeAllViews()
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ORANGE, PINK)
            )
            setPadding(dp(14), dp(10), dp(8), dp(10))
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        if (banner.title.isNotBlank()) col.addView(text(banner.title, 14f, true))
        if (banner.body.isNotBlank()) col.addView(text(banner.body, 12.5f))
        bar.addView(col)
        if (banner.buttonText.isNotBlank() && banner.buttonLink.startsWith("https://")) {
            bar.addView(text(banner.buttonText, 13f, true, Color.WHITE).apply {
                background = rounded(Color.argb(60, 0, 0, 0), 12f)
                setPadding(dp(12), dp(7), dp(12), dp(7))
                isClickable = true
                setOnClickListener {
                    if (!handleUrl(banner.buttonLink)) webView.loadUrl(banner.buttonLink)
                }
            })
        }
        bar.addView(text("✕", 15f, true, Color.WHITE, Gravity.CENTER).apply {
            setPadding(dp(10), dp(6), dp(10), dp(6))
            isClickable = true
            setOnClickListener {
                if (banner.id.isNotBlank()) Store.put(this@MainActivity, "banner_seen", banner.id)
                bannerBox.removeAllViews()
            }
        })
        bannerBox.addView(bar)
    }

    private fun showPopup(popup: Manager.Popup) {
        if (popup.id.isNotBlank() && popupShownFor == popup.id) return
        if (popup.id.isNotBlank() && Store.get(this, "popup_seen") == popup.id) return
        popupShownFor = popup.id
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (popup.imageUrl.startsWith("https://")) {
            val img = ImageView(this).apply {
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(180)
                )
            }
            Net.bg {
                val bytes = Net.downloadBytes(popup.imageUrl)
                if (bytes != null) {
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) Net.ui { img.setImageBitmap(bmp) }
                }
            }
            body.addView(img)
        }
        if (popup.body.isNotBlank()) {
            body.addView(text(popup.body, 15f, false, Color.parseColor("#1B1230")).apply {
                setPadding(0, dp(12), 0, 0)
            })
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(popup.title.ifBlank { "SMM TEN" })
            .setView(ScrollView(this).apply {
                setPadding(dp(20), dp(16), dp(20), dp(16))
                addView(body)
            })
            .setNegativeButton("Close") { _, _ ->
                if (popup.id.isNotBlank()) Store.put(this, "popup_seen", popup.id)
            }
        if (popup.buttonText.isNotBlank() && popup.buttonLink.startsWith("https://")) {
            dialog.setPositiveButton(popup.buttonText) { _, _ ->
                if (popup.id.isNotBlank()) Store.put(this, "popup_seen", popup.id)
                if (!handleUrl(popup.buttonLink)) webView.loadUrl(popup.buttonLink)
            }
        }
        dialog.show()
    }

    private fun maintenanceDialog(message: String) {
        AlertDialog.Builder(this)
            .setTitle("Under Maintenance")
            .setMessage(message.ifBlank { "SMM TEN is under maintenance. Please try again later." })
            .setCancelable(false)
            .setPositiveButton("Retry") { _, _ -> startup() }
            .show()
    }

    private fun checkUpdate(manual: Boolean) {
        Net.run({ Manager.checkUpdate(this) }) { update ->
            when {
                update != null && update.available -> updateDialog(update)
                manual -> Toast.makeText(
                    this, "You are on the latest version.", Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun updateDialog(update: Manager.Update) {
        val sizeMb = if (update.apkSize > 0) {
            " (" + String.format("%.1f MB", update.apkSize / 1048576.0) + ")"
        } else ""
        val msg = buildString {
            append("Version ${update.version} is available$sizeMb.")
            if (update.changelog.isNotBlank()) append("\n\n${update.changelog}")
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(if (update.force) "Update Required" else "App Update")
            .setMessage(msg)
            .setCancelable(!update.force)
            .setPositiveButton("Update Now") { _, _ -> startUpdate(update) }
        if (!update.force) builder.setNegativeButton("Later", null)
        builder.show()
    }

    private fun startUpdate(update: Manager.Update) {
        if (update.apkUrl.isBlank()) {
            Toast.makeText(this, "Update link not available yet", Toast.LENGTH_SHORT).show()
            return
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Downloading update…")
            .setView(bar)
            .setCancelable(false)
            .show()
        Manager.downloadAndInstall(
            this, update.apkUrl,
            onProgress = { p -> bar.progress = p },
            onDone = { ok ->
                dialog.dismiss()
                if (!ok) Toast.makeText(
                    this, "Download failed. Try again.", Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    companion object {
        private const val HOME = "https://smmten.com"
        private val NAVY = Color.parseColor("#0B1026")
        private val ORANGE = Color.parseColor("#FF6A00")
        private val PINK = Color.parseColor("#F7255E")
    }
}
