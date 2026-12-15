package com.smmten.app

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * In-app browser tab for steps that cannot be native: signup
 * reCAPTCHA, Google login, captcha-challenged login, payment
 * gateway pages on smmten.com. Unlike a Custom Tab, this WebView
 * lets the app import the resulting smmten.com session cookies
 * into its own cookie jar, so native screens work right after.
 */
class WebAuthActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var imported = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.initTheme(this)
        val url = intent.getStringExtra("url") ?: Net.PANEL
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.bg)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.card)
            setPadding(Ui.dp(this@WebAuthActivity, 12), Ui.dp(this@WebAuthActivity, 10),
                Ui.dp(this@WebAuthActivity, 12), Ui.dp(this@WebAuthActivity, 10))
        }
        bar.addView(Ui.iconButton(this, R.drawable.ic_close, Ui.ink, Ui.chipBg) { finish() })
        bar.addView(Ui.hSpacer(this, 10))
        bar.addView(
            Ui.text(this, "SMM TEN", 16f, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        val done = Ui.text(this, "Done", 15f, true, Ui.pink).apply {
            setPadding(Ui.dp(this@WebAuthActivity, 14), Ui.dp(this@WebAuthActivity, 8),
                Ui.dp(this@WebAuthActivity, 14), Ui.dp(this@WebAuthActivity, 8))
            background = Ui.rounded(Ui.chipBg, 20f, Ui.line)
            isClickable = true
            setOnClickListener {
                importCookies()
                finish()
            }
        }
        bar.addView(done)
        root.addView(bar)
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Ui.pink)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@WebAuthActivity, 3)
            )
        }
        root.addView(progress)
        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString =
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress.progress = newProgress
                    progress.visibility =
                        if (newProgress >= 100) android.view.View.GONE
                        else android.view.View.VISIBLE
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    CookieManager.getInstance().flush()
                    val u = finishedUrl ?: return
                    // Landed on a logged-in panel page: import session.
                    if (u.startsWith(Net.PANEL) &&
                        !u.contains("/login") && !u.contains("/signup") &&
                        !u.contains("/auth/") && !u.contains("resetpassword")
                    ) {
                        if (importCookies()) {
                            Toast.makeText(
                                this@WebAuthActivity,
                                "Signed in. Tap Done to continue in the app.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        }
        root.addView(webView)
        setContentView(root)
        // Seed WebView with any existing app session cookies.
        val existing = Net.cookieHeaderForWebView(this)
        if (existing.isNotBlank()) {
            existing.split(";").forEach { pair ->
                CookieManager.getInstance().setCookie(Net.PANEL, pair.trim())
            }
            CookieManager.getInstance().flush()
        }
        webView.loadUrl(url)
    }

    /** Copy smmten.com cookies from WebView into the app cookie jar. */
    private fun importCookies(): Boolean {
        val header = CookieManager.getInstance().getCookie(Net.PANEL) ?: return false
        val ok = Net.importCookies(this, header)
        if (ok && !imported) {
            imported = true
            Net.bg {
                if (Panel.checkSession(this)) {
                    Panel.fetchAccount(this)
                    Manager.registerDevice(this)
                }
            }
        }
        return ok
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack()
        else {
            importCookies()
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        importCookies()
        webView.destroy()
        super.onDestroy()
    }
}
