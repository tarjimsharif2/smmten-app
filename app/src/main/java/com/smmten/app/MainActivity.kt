package com.smmten.app

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.drawerlayout.widget.DrawerLayout

/**
 * Shell: website top bar (hamburger, SMMTEN logo, bell, currency
 * pill, theme toggle, avatar) + hamburger drawer + Telegram /
 * WhatsApp floating buttons. NO bottom bar — same-to-same website
 * mobile view, per the approved v2 design.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var drawer: DrawerLayout
    private lateinit var content: FrameLayout
    private lateinit var drawerPanel: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var loadingBar: ProgressBar
    private var bellBadge: TextView? = null
    private var currencyPill: TextView? = null
    private var avatarView: TextView? = null

    var currentRoute: String = "home"
        private set

    private var imagePickCallback: ((java.io.File?) -> Unit)? = null
    private val imagePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        val cb = imagePickCallback
        imagePickCallback = null
        if (uri == null) {
            cb?.invoke(null)
            return@registerForActivityResult
        }
        Net.bg {
            val file = try {
                val ext = when (contentResolver.getType(uri)) {
                    "image/png" -> "png"
                    "image/gif" -> "gif"
                    else -> "jpg"
                }
                val dest = java.io.File(cacheDir, "ticket-attachment.$ext")
                contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { input.copyTo(it) }
                }
                if (dest.length() in 1..(5 * 1024 * 1024)) dest else null
            } catch (_: Exception) {
                null
            }
            Net.ui { cb?.invoke(file) }
        }
    }

    /** Pick an image (ticket attachment); callback gets a cache file ≤5MB or null. */
    fun pickImage(callback: (java.io.File?) -> Unit) {
        imagePickCallback = callback
        try {
            imagePicker.launch("image/*")
        } catch (_: Exception) {
            imagePickCallback = null
            callback(null)
        }
    }
    private val backStack = mutableListOf<Pair<String, String?>>()
    private var popupShownFor: String = ""
    private var updateChecked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.initTheme(this)
        Panel.restore(this)
        buildShell()
        handleIntent(intent)
        if (currentRoute == "home" && !Panel.loggedIn) currentRoute = "login"
        navigate(currentRoute, replace = true)
        startup()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
        navigate(currentRoute, replace = true)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val route = intent.getStringExtra("route")
        if (!route.isNullOrBlank()) currentRoute = route
        val data = intent.data
        if (data != null && data.host == "smmten.com") {
            val path = data.path ?: ""
            currentRoute = when {
                path.contains("reset") || path.contains("password") -> "setpassword"
                path.contains("services") -> "services"
                path.contains("orders") -> "orders"
                path.contains("addfunds") -> "addfunds"
                path.contains("tickets") -> "tickets"
                else -> if (Panel.loggedIn) "home" else "login"
            }
            intent.putExtra("deep_link", data.toString())
        }
        val pushUrl = intent.getStringExtra("push_url")
        if (!pushUrl.isNullOrBlank() && pushUrl.startsWith("https://")) {
            openTab(pushUrl)
        }
    }

    // ---------------- shell ----------------

    private fun buildShell() {
        drawer = DrawerLayout(this).apply {
            setBackgroundColor(Ui.bg)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.bg)
        }
        topBar = buildTopBar()
        main.addView(topBar)
        loadingBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Ui.pink)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 3)
            )
        }
        main.addView(loadingBar)
        val bodyFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        content = FrameLayout(this)
        bodyFrame.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        bodyFrame.addView(floatingButton(telegram = true))
        bodyFrame.addView(floatingButton(telegram = false))
        main.addView(bodyFrame)
        drawer.addView(
            main,
            DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        drawerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.card)
        }
        drawer.addView(
            drawerPanel,
            DrawerLayout.LayoutParams(
                Ui.dp(this, 300), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START
            )
        )
        setContentView(drawer)
        rebuildDrawer()
    }

    private fun buildTopBar(): LinearLayout {
        val ctx = this
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.card)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 10), Ui.dp(ctx, 8))
        }
        bar.addView(Ui.iconButton(ctx, R.drawable.ic_menu, Ui.ink, Ui.chipBg) {
            rebuildDrawer()
            drawer.openDrawer(Gravity.START)
        })
        // Logo: S + SMMTEN
        val logo = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 10), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            isClickable = true
            setOnClickListener { navigate(if (Panel.loggedIn) "home" else "login") }
        }
        val logoRow = Ui.row(ctx)
        logoRow.addView(Ui.text(ctx, "S ", 19f, true, Ui.blue))
        logoRow.addView(Ui.text(ctx, "SMM", 19f, true, Ui.ink))
        logoRow.addView(Ui.text(ctx, "TEN", 19f, true, Ui.orange))
        logo.addView(logoRow)
        logo.addView(Ui.text(ctx, "SOCIAL MEDIA MARKETING", 7.5f, true, Ui.muted))
        bar.addView(logo)
        // Bell with badge
        val bellFrame = FrameLayout(ctx)
        bellFrame.addView(
            Ui.iconButton(ctx, R.drawable.ic_bell, Ui.pink, Ui.chipBg) {
                navigate("notifications")
            }
        )
        bellBadge = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            textSize = 10f
            gravity = Gravity.CENTER
            background = Ui.circle(Ui.red)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                Ui.dp(ctx, 18), Ui.dp(ctx, 18), Gravity.TOP or Gravity.END
            )
        }
        bellFrame.addView(bellBadge)
        bar.addView(bellFrame)
        bar.addView(Ui.hSpacer(ctx, 6))
        // Currency pill
        currencyPill = TextView(ctx).apply {
            setTextColor(Ui.ink)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = Ui.rounded(Ui.chipBg, 20f, Ui.line)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 9), Ui.dp(ctx, 12), Ui.dp(ctx, 9))
            isClickable = true
            setOnClickListener { currencyDialog() }
        }
        bar.addView(currencyPill)
        bar.addView(Ui.hSpacer(ctx, 6))
        // Theme toggle
        bar.addView(
            Ui.iconButton(
                ctx,
                if (Ui.dark) R.drawable.ic_sun else R.drawable.ic_moon,
                Ui.pink, Ui.chipBg
            ) {
                Ui.toggleTheme(ctx)
                recreate()
            }
        )
        bar.addView(Ui.hSpacer(ctx, 6))
        avatarView = Ui.avatar(ctx, Panel.user.username.ifBlank { "S" }, 40)
        avatarView?.isClickable = true
        avatarView?.setOnClickListener {
            navigate(if (Panel.loggedIn) "account" else "login")
        }
        bar.addView(avatarView)
        // gradient underline like the website
        val wrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(bar)
        wrap.addView(View(ctx).apply {
            background = Ui.gradient(0f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 3)
            )
        })
        return wrap
    }

    private fun floatingButton(telegram: Boolean): FrameLayout {
        val ctx = this
        val frame = FrameLayout(ctx)
        val btn = Ui.iconButton(
            ctx,
            if (telegram) R.drawable.ic_telegram else R.drawable.ic_whatsapp,
            Color.WHITE,
            if (telegram) Ui.blue else Ui.whatsapp,
            52
        ) {
            val link = if (telegram) Manager.config.telegram else Manager.config.whatsapp
            openTab(
                link.ifBlank {
                    if (telegram) "https://t.me/smmten" else "https://wa.me/"
                }
            )
        }
        // round the background
        btn.background = Ui.circle(if (telegram) Ui.blue else Ui.whatsapp)
        frame.addView(btn)
        val dot = View(ctx).apply {
            background = Ui.circle(Ui.red)
            layoutParams = FrameLayout.LayoutParams(
                Ui.dp(ctx, 12), Ui.dp(ctx, 12), Gravity.TOP or Gravity.END
            )
        }
        frame.addView(dot)
        frame.layoutParams = FrameLayout.LayoutParams(
            Ui.dp(ctx, 56), Ui.dp(ctx, 56),
            Gravity.BOTTOM or if (telegram) Gravity.START else Gravity.END
        ).apply {
            leftMargin = Ui.dp(ctx, 14); rightMargin = Ui.dp(ctx, 14)
            bottomMargin = Ui.dp(ctx, 16)
        }
        frame.elevation = Ui.dp(ctx, 6).toFloat()
        return frame
    }

    // ---------------- drawer ----------------

    data class DrawerItem(val route: String, val label: String, val icon: Int)

    private val drawerItems = listOf(
        DrawerItem("dashboard", "Dashboard", R.drawable.ic_dashboard),
        DrawerItem("home", "New Order", R.drawable.ic_order),
        DrawerItem("services", "Services", R.drawable.ic_list),
        DrawerItem("orders", "My Orders", R.drawable.ic_order),
        DrawerItem("massorder", "Mass Order", R.drawable.ic_list),
        DrawerItem("addfunds", "Add Funds", R.drawable.ic_wallet),
        DrawerItem("tickets", "Tickets", R.drawable.ic_ticket),
        DrawerItem("refer", "Refer & Earn", R.drawable.ic_person),
        DrawerItem("refill", "Refill", R.drawable.ic_refresh),
        DrawerItem("refunds", "Refunds", R.drawable.ic_wallet),
        DrawerItem("api", "API", R.drawable.ic_info),
        DrawerItem("childpanel", "Child Panel", R.drawable.ic_dashboard),
        DrawerItem("updates", "Updates", R.drawable.ic_bell),
        DrawerItem("recent", "Recently Completed", R.drawable.ic_order),
        DrawerItem("blog", "Blog", R.drawable.ic_list),
        DrawerItem("faq", "FAQ", R.drawable.ic_info),
        DrawerItem("terms", "Terms & Rules", R.drawable.ic_shield),
        DrawerItem("account", "Account", R.drawable.ic_person)
    )

    private fun rebuildDrawer() {
        val ctx = this
        drawerPanel.removeAllViews()
        // Header: dark purple, avatar + username + balance (website drawer)
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.heroGradient()
            setPadding(Ui.dp(ctx, 18), Ui.dp(ctx, 22), Ui.dp(ctx, 18), Ui.dp(ctx, 18))
        }
        val headRow = Ui.row(ctx)
        headRow.addView(Ui.avatar(ctx, Panel.user.username.ifBlank { "S" }, 52))
        val headTexts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12), 0, 0, 0)
        }
        headTexts.addView(
            Ui.text(
                ctx,
                if (Panel.loggedIn) Panel.user.username else "Welcome",
                18f, true, Color.WHITE
            )
        )
        headTexts.addView(
            Ui.text(
                ctx,
                if (Panel.loggedIn) {
                    listOf(Panel.user.level, Panel.user.levelNote)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                        .ifBlank { Panel.user.email }
                } else "Sign in to your account",
                12f, false, Color.parseColor("#D8CCF5")
            )
        )
        headRow.addView(headTexts)
        header.addView(headRow)
        header.addView(Ui.spacer(ctx, 14))
        header.addView(Ui.text(ctx, "Available balance", 12f, false, Color.parseColor("#D8CCF5")))
        header.addView(
            Ui.text(
                ctx,
                if (Panel.loggedIn) "${Panel.user.balance} ${Panel.user.currency}" else "—",
                24f, true, Color.WHITE
            )
        )
        drawerPanel.addView(header)
        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val list = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
        }
        val items = if (Panel.loggedIn) drawerItems else listOf(
            DrawerItem("login", "Sign In", R.drawable.ic_person),
            DrawerItem("services", "Services", R.drawable.ic_list),
            DrawerItem("api", "API", R.drawable.ic_info),
            DrawerItem("blog", "Blog", R.drawable.ic_list),
            DrawerItem("faq", "FAQ", R.drawable.ic_info),
            DrawerItem("terms", "Terms & Rules", R.drawable.ic_shield)
        )
        items.forEach { item ->
            list.addView(drawerRow(item))
        }
        // footer links (About / Contact / Privacy)
        list.addView(Ui.divider(ctx))
        listOf(
            "about" to "About Us",
            "contact" to "Contact Us",
            "privacy" to "Privacy Policy"
        ).forEach { (route, label) ->
            list.addView(drawerRow(DrawerItem(route, label, R.drawable.ic_info), small = true))
        }
        list.addView(Ui.spacer(ctx, 10))
        list.addView(
            Ui.muted(ctx, Manager.config.copyright.ifBlank { "SMM TEN" }, 11f)
                .apply { gravity = Gravity.CENTER }
        )
        scroll.addView(list)
        drawerPanel.addView(scroll)
        if (Panel.loggedIn) {
            val logout = Ui.outlineButton(ctx, "Logout", Ui.red) {
                drawer.closeDrawers()
                confirm("Logout", "Sign out of SMM TEN?", "Logout") {
                    Net.bg { Panel.logout(ctx) }
                    backStack.clear()
                    navigate("login", replace = true)
                    refreshShell()
                }
            }
            val wrap = LinearLayout(ctx).apply {
                setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 8), Ui.dp(ctx, 14), Ui.dp(ctx, 16))
                addView(logout)
            }
            drawerPanel.addView(wrap)
        }
    }

    private fun drawerRow(item: DrawerItem, small: Boolean = false): View {
        val ctx = this
        val selected = currentRoute == item.route
        val row = Ui.row(ctx).apply {
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 11), Ui.dp(ctx, 12), Ui.dp(ctx, 11))
            if (selected) background = Ui.rounded(
                Color.argb(26, 247, 37, 94), 12f
            )
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 2) }
            setOnClickListener {
                drawer.closeDrawers()
                navigate(item.route)
            }
        }
        row.addView(
            Ui.icon(
                ctx, item.icon,
                if (selected) Ui.pink else Ui.muted, if (small) 20 else 22
            )
        )
        row.addView(Ui.hSpacer(ctx, 14))
        row.addView(
            Ui.text(
                ctx, item.label, if (small) 13.5f else 15f, selected,
                if (selected) Ui.pink else Ui.ink
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        if (item.route == "tickets" && Panel.user.unreadTickets > 0) {
            row.addView(Ui.badge(ctx, Panel.user.unreadTickets.toString(), Ui.red))
        }
        return row
    }

    // ---------------- navigation ----------------

    fun navigate(route: String, arg: String? = null, replace: Boolean = false) {
        if (!replace && route != currentRoute) {
            backStack.add(currentRoute to null)
            if (backStack.size > 30) backStack.removeAt(0)
        }
        currentRoute = route
        content.removeAllViews()
        val view: View = when (route) {
            "login" -> ScreensAuth.login(this)
            "signup" -> ScreensAuth.signup(this)
            "forgot" -> ScreensAuth.forgot(this)
            "setpassword" -> ScreensAuth.setPassword(this, intent?.getStringExtra("deep_link"))
            "twofa" -> ScreensAuth.twoFactor(this)
            "home" -> ScreensHome.home(this, arg)
            "dashboard" -> ScreensInfo.dashboard(this)
            "services" -> ScreensLists.services(this)
            "orders" -> ScreensLists.orders(this)
            "massorder" -> ScreensLists.massOrder(this)
            "addfunds" -> ScreensMoney.addFunds(this)
            "tickets" -> ScreensSupport.tickets(this)
            "ticket" -> ScreensSupport.ticketThread(this, arg ?: "")
            "refer" -> ScreensMoney.refer(this)
            "refill" -> ScreensLists.refill(this)
            "refunds" -> ScreensLists.refunds(this)
            "api" -> ScreensInfo.apiDocs(this)
            "childpanel" -> ScreensMoney.childPanel(this)
            "updates" -> ScreensLists.updates(this)
            "recent" -> ScreensLists.recentlyCompleted(this)
            "blog" -> ScreensInfo.blog(this)
            "blogpost" -> ScreensInfo.blogPost(this, arg ?: "")
            "faq" -> ScreensInfo.faq(this)
            "terms" -> ScreensInfo.terms(this)
            "account" -> ScreensSupport.account(this)
            "notifications" -> ScreensInfo.notifications(this)
            "about" -> ScreensInfo.staticPage(this, "/about-us", "About Us")
            "contact" -> ScreensInfo.staticPage(this, "/contact-us", "Contact Us")
            "privacy" -> ScreensInfo.staticPage(this, "/privacy-policy", "Privacy Policy")
            else -> ScreensHome.home(this, arg)
        }
        content.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        topBar.visibility = if (route in listOf("login", "signup", "forgot", "twofa", "setpassword")) {
            View.GONE
        } else View.VISIBLE
        refreshShell()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.isDrawerOpen(Gravity.START)) {
            drawer.closeDrawers()
            return
        }
        if (backStack.isNotEmpty()) {
            val (route, arg) = backStack.removeAt(backStack.size - 1)
            navigate(route, arg, replace = true)
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    fun refreshShell() {
        val unread = PushService.unread(this) + Panel.user.unreadTickets
        bellBadge?.apply {
            text = unread.toString()
            visibility = if (unread > 0) View.VISIBLE else View.GONE
        }
        currencyPill?.text = currencySymbol(Panel.user.currency) + " " + Panel.user.currency
        avatarView?.text = Panel.user.username.trim().firstOrNull()?.uppercase() ?: "S"
    }

    fun currencySymbol(code: String): String = when (code.uppercase()) {
        "USD" -> "$"
        "BDT" -> "Tk"
        "EUR" -> "€"
        "GBP" -> "£"
        "INR" -> "₹"
        "PKR" -> "Rs"
        else -> code
    }

    private fun currencyDialog() {
        val currencies = listOf("BDT", "USD", "EUR", "GBP", "INR", "PKR")
        AlertDialog.Builder(this)
            .setTitle("Currency")
            .setItems(currencies.map { "${currencySymbol(it)}  $it" }.toTypedArray()) { _, which ->
                val code = currencies[which]
                Net.bg { Panel.setCurrency(this, code) }
                Panel.user.currency = code
                refreshShell()
                navigate(currentRoute, replace = true)
            }
            .show()
    }

    // ---------------- helpers for screens ----------------

    fun toast(msg: String) {
        if (msg.isNotBlank()) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    fun setLoading(show: Boolean) {
        loadingBar.visibility = if (show) View.VISIBLE else View.GONE
    }

    fun confirm(title: String, msg: String, yesLabel: String = "Yes", onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton(yesLabel) { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun showDialog(title: String, body: View, buttonLabel: String = "Close") {
        val scroll = ScrollView(this).apply {
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8),
                Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8))
            addView(body)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton(buttonLabel, null)
            .show()
    }

    fun openTab(url: String) {
        // smmten.com pages (captcha, Google login, signup, gateway)
        // open in the in-app browser tab so the session cookies can
        // be imported back into the app. Everything else: Custom Tab.
        if (url.startsWith(Net.PANEL)) {
            try {
                startActivity(
                    Intent(this, WebAuthActivity::class.java).putExtra("url", url)
                )
                return
            } catch (_: Exception) {}
        }
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(this, Uri.parse(url))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                toast("Could not open link")
            }
        }
    }

    fun shareApp() {
        val text = Manager.config.shareText.ifBlank { "Download the SMM TEN app" } +
            "\n" + Manager.config.shareLink
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }, "Share SMM TEN"
            )
        )
    }

    // ---------------- startup: manager, session, update, popup ----------------

    private fun startup() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001
            )
        }
        PushService.refreshToken(this)
        Net.bg {
            Manager.registerDevice(this)
            val cfg = Manager.fetchConfig(this)
            val update = Manager.checkUpdate(this)
            if (Panel.loggedIn) {
                val ok = Panel.checkSession(this)
                if (!ok) {
                    Net.ui {
                        toast("Session expired. Please sign in again.")
                        navigate("login", replace = true)
                    }
                }
            }
            Net.ui {
                refreshShell()
                rebuildDrawer()
                if (cfg.maintenance || update?.maintenance == true) {
                    maintenanceDialog(
                        cfg.maintenanceMessage.ifBlank {
                            update?.maintenanceMessage ?: "Under maintenance"
                        }
                    )
                } else {
                    cfg.popup?.let { showManagerPopup(it) }
                    if (update != null && update.available && !updateChecked) {
                        updateChecked = true
                        updateDialog(update)
                    }
                    if (Panel.loggedIn) checkBroadcast()
                }
            }
        }
    }

    private fun checkBroadcast() {
        Net.bg {
            val b = ManagerBroadcast.get(this) ?: return@bg
            Net.ui {
                val body = Ui.column(this).apply {
                    addView(Ui.text(this@MainActivity, b.body, 15f))
                }
                AlertDialog.Builder(this)
                    .setTitle(b.title.ifBlank { "Announcement" })
                    .setView(ScrollView(this).apply {
                        setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 10),
                            Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 10))
                        addView(body)
                    })
                    .setPositiveButton("OK") { _, _ ->
                        Net.bg { Panel.markBroadcastSeen(this, b.id) }
                    }
                    .show()
            }
        }
    }

    private fun showManagerPopup(popup: Manager.Popup) {
        if (popup.id.isNotBlank() && popupShownFor == popup.id) return
        if (popup.id.isNotBlank() &&
            Store.get(this, "popup_seen") == popup.id
        ) return
        popupShownFor = popup.id
        val body = Ui.column(this)
        if (popup.imageUrl.startsWith("https://")) {
            val img = android.widget.ImageView(this).apply {
                adjustViewBounds = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 180)
                )
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            }
            Ui.loadImage(this, popup.imageUrl, img)
            body.addView(img)
            body.addView(Ui.spacer(this, 12))
        }
        if (popup.body.isNotBlank()) body.addView(Ui.text(this, popup.body, 15f))
        val dialog = AlertDialog.Builder(this)
            .setTitle(popup.title.ifBlank { "SMM TEN" })
            .setView(ScrollView(this).apply {
                setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 10),
                    Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 10))
                addView(body)
            })
            .setNegativeButton("Close") { _, _ ->
                if (popup.id.isNotBlank()) Store.put(this, "popup_seen", popup.id)
            }
        if (popup.buttonText.isNotBlank() && popup.buttonLink.startsWith("https://")) {
            dialog.setPositiveButton(popup.buttonText) { _, _ ->
                if (popup.id.isNotBlank()) Store.put(this, "popup_seen", popup.id)
                openTab(popup.buttonLink)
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

    fun updateDialog(update: Manager.Update) {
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
            toast("Update link not available yet")
            return
        }
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            setPadding(Ui.dp(this@MainActivity, 24), Ui.dp(this@MainActivity, 16),
                Ui.dp(this@MainActivity, 24), Ui.dp(this@MainActivity, 16))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Downloading update…")
            .setView(progress)
            .setCancelable(false)
            .show()
        Manager.downloadAndInstall(
            this, update.apkUrl,
            onProgress = { p -> progress.progress = p },
            onDone = { ok ->
                dialog.dismiss()
                if (!ok) toast("Download failed. Try again.")
            }
        )
    }
}

/** Panel broadcast popup, kept apart so MainActivity stays readable. */
object ManagerBroadcast {
    fun get(ctx: android.content.Context): Panel.Broadcast? = Panel.activeBroadcast(ctx)
}
