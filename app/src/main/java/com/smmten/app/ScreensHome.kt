package com.smmten.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

/**
 * Home / New Order screen, same-to-same with the website mobile view
 * (v2 design screens 1–2): dark purple hero with greeting, balance and
 * offer banner, 4 equal stat cards, secure-account card, platform
 * grid, New Order form with dynamic per-service fields, CHARGE bar,
 * Submit, then Status Guide / Terms & Rules tabs (English/বাংলা).
 */
object ScreensHome {
    fun home(host: MainActivity, preselectServiceId: String?): View =
        HomeBuilder(host, preselectServiceId).build()
}

private class HomeBuilder(
    private val host: MainActivity,
    private val preselectServiceId: String?
) {
    private val ctx: Context get() = host
    private val handler = Handler(Looper.getMainLooper())
    private val heroLight: Int = Color.parseColor("#D8CCF5")

    // hero / stats references (refreshed after fetchHome)
    private lateinit var greetingText: TextView
    private lateinit var usernameText: TextView
    private lateinit var avatarText: TextView
    private lateinit var levelText: TextView
    private lateinit var levelNoteText: TextView
    private lateinit var balanceText: TextView
    private lateinit var currencyPill: TextView
    private lateinit var bannerBox: LinearLayout
    private lateinit var spentValue: TextView
    private lateinit var myOrdersValue: TextView
    private lateinit var totalOrdersValue: TextView
    private lateinit var secureCard: LinearLayout

    // order form state
    private var allCategories: List<Panel.Category> = emptyList()
    private var filteredCategories: List<Panel.Category> = emptyList()
    private var services: List<Panel.Service> = emptyList()
    private var currentCategoryId: String? = null
    private var currentService: Panel.Service? = null
    private var builtForServiceId: String? = null
    private var selectedPlatform: String = "All"
    private val platformCells = mutableListOf<Triple<String, LinearLayout, Pair<TextView, TextView>>>()

    private lateinit var categorySpinner: Spinner
    private lateinit var serviceSpinner: Spinner
    private lateinit var searchInput: EditText
    private lateinit var fieldsBox: LinearLayout
    private lateinit var descriptionText: TextView
    private lateinit var chargeText: TextView
    private var chargeToken: Int = 0

    // dynamic field references (rebuilt per service type)
    private var linkInput: EditText? = null
    private var quantityInput: EditText? = null
    private var commentsInput: EditText? = null
    private var usernamesInput: EditText? = null
    private var usernameInput: EditText? = null
    private var hashtagInput: EditText? = null
    private var mediaInput: EditText? = null
    private var answerInput: EditText? = null
    private var groupsInput: EditText? = null
    private var minInput: EditText? = null
    private var maxInput: EditText? = null
    private var postsInput: EditText? = null
    private var delaySpinner: Spinner? = null
    private var dripCheck: CheckBox? = null
    private var runsInput: EditText? = null
    private var intervalInput: EditText? = null

    // tabs state
    private var activeTab: String = "status"
    private var bangla: Boolean = false
    private lateinit var statusTabBtn: TextView
    private lateinit var termsTabBtn: TextView
    private lateinit var enChip: TextView
    private lateinit var bnChip: TextView
    private lateinit var tabContent: LinearLayout

    private val platforms = listOf(
        "All", "Facebook", "Instagram", "Telegram",
        "TikTok", "Youtube", "Twitch", "Linkedin",
        "Twitter", "Whatsapp", "Spotify", "Other"
    )

    fun build(): View {
        val root = Ui.column(ctx).apply { setBackgroundColor(Ui.bg) }
        root.addView(buildHero())

        val body = Ui.column(ctx, 14)
        body.addView(buildStats())
        body.addView(buildSecureCard())
        body.addView(buildPlatformGrid())
        body.addView(buildOrderForm())
        body.addView(buildTabs())
        body.addView(Ui.spacer(ctx, 72)) // room for floating buttons
        root.addView(body)

        updateHero()
        loadInitial()
        return ScrollView(ctx).apply {
            setBackgroundColor(Ui.bg)
            isFillViewport = true
            addView(root)
        }
    }

    // ---------------- hero ----------------

    private fun buildHero(): View {
        val hero = Ui.column(ctx).apply {
            background = Ui.heroGradient()
            setPadding(Ui.dp(ctx, 18), Ui.dp(ctx, 18), Ui.dp(ctx, 18), Ui.dp(ctx, 18))
        }
        val top = Ui.row(ctx)
        avatarText = Ui.avatar(ctx, Panel.user.username.ifBlank { "S" }, 52)
        top.addView(avatarText)
        val texts = Ui.column(ctx).apply {
            setPadding(Ui.dp(ctx, 12), 0, Ui.dp(ctx, 8), 0)
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        greetingText = Ui.text(ctx, greeting(), 13f, false, heroLight)
        usernameText = Ui.text(ctx, Panel.user.username, 19f, true, Color.WHITE)
        texts.addView(greetingText)
        texts.addView(usernameText)
        texts.addView(
            Ui.text(ctx, "Hope your day is going great", 11.5f, false, heroLight)
        )
        top.addView(texts)
        top.addView(buildLevelPill())
        hero.addView(top)

        hero.addView(Ui.spacer(ctx, 16))
        hero.addView(
            Ui.text(
                ctx, "Available balance · tap currency to change",
                12f, false, heroLight
            )
        )
        hero.addView(Ui.spacer(ctx, 4))
        val balanceRow = Ui.row(ctx)
        balanceText = Ui.text(ctx, "—", 30f, true, Color.WHITE)
        balanceRow.addView(balanceText)
        balanceRow.addView(Ui.hSpacer(ctx, 12))
        currencyPill = Ui.text(ctx, "", 13f, true, Color.WHITE).apply {
            background = Ui.rounded(Color.argb(46, 255, 255, 255), 20f, heroLight)
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 8), Ui.dp(ctx, 14), Ui.dp(ctx, 8))
            isClickable = true
            setOnClickListener { currencyDialog() }
        }
        balanceRow.addView(currencyPill)
        hero.addView(balanceRow)

        bannerBox = Ui.column(ctx)
        hero.addView(bannerBox)
        return hero
    }

    private fun buildLevelPill(): View {
        val pill = Ui.row(ctx).apply {
            background = Ui.rounded(Color.argb(40, 255, 255, 255), 22f, heroLight)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 7), Ui.dp(ctx, 12), Ui.dp(ctx, 7))
        }
        val circle = Ui.text(ctx, "N", 13f, true, Ui.orange, Gravity.CENTER).apply {
            background = Ui.circle(Color.argb(52, 255, 106, 0))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 30), Ui.dp(ctx, 30))
        }
        pill.addView(circle)
        val col = Ui.column(ctx).apply { setPadding(Ui.dp(ctx, 8), 0, 0, 0) }
        levelText = Ui.text(ctx, "New", 13.5f, true, Color.WHITE)
        levelNoteText = Ui.text(ctx, "", 10.5f, false, heroLight)
        col.addView(levelText)
        col.addView(levelNoteText)
        pill.addView(col)
        return pill
    }

    private fun greeting(): String =
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good Morning"
            in 12..13 -> "Good Noon"
            in 14..17 -> "Good Afternoon"
            else -> "Good Evening"
        }

    private fun currencyDialog() {
        val currencies = listOf("BDT", "USD", "EUR", "GBP", "INR", "PKR")
        AlertDialog.Builder(host)
            .setTitle("Currency")
            .setItems(
                currencies.map { "${host.currencySymbol(it)}  $it" }.toTypedArray()
            ) { _, which ->
                val code = currencies[which]
                host.setLoading(true)
                Net.run({ Panel.setCurrency(ctx, code) }) {
                    host.setLoading(false)
                    host.refreshShell()
                    host.navigate("home", replace = true)
                }
            }
            .show()
    }

    /** Refresh hero + stats + secure card + banner from Panel.user. */
    private fun updateHero() {
        val u = Panel.user
        greetingText.text = greeting()
        usernameText.text = u.username.ifBlank { "Welcome" }
        avatarText.text = u.username.trim().firstOrNull()?.uppercase() ?: "S"
        levelText.text = u.level.ifBlank { "New" }
        levelNoteText.text = u.levelNote
        levelNoteText.visibility = if (u.levelNote.isBlank()) View.GONE else View.VISIBLE
        val balance = u.balance.ifBlank { "0.00" }
        balanceText.text = "$balance ${host.currencySymbol(u.currency)}"
        currencyPill.text = "(${u.currency} ${host.currencySymbol(u.currency)}) ▾"
        spentValue.text = u.spent.ifBlank { "—" }
        myOrdersValue.text = u.myOrders.ifBlank { "—" }
        totalOrdersValue.text = u.totalOrders.ifBlank { "—" }
        val dismissedToday =
            Store.get(ctx, "secure_dismissed_day") == todayKey()
        secureCard.visibility =
            if (!u.twoFactorOn && !dismissedToday) View.VISIBLE else View.GONE
        rebuildBanner()
    }

    private fun todayKey(): String {
        val c = Calendar.getInstance()
        return "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun rebuildBanner() {
        bannerBox.removeAllViews()
        val announcement = Panel.user.announcement
        val banner = Manager.config.banner
        when {
            announcement.isNotBlank() -> {
                bannerBox.addView(Ui.spacer(ctx, 14))
                val card = Ui.row(ctx).apply {
                    background = Ui.rounded(Color.argb(64, 0, 0, 0), 16f)
                    setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
                }
                val tile = Ui.column(ctx).apply {
                    background = Ui.gradient(14f)
                    gravity = Gravity.CENTER
                    setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
                    layoutParams = LinearLayout.LayoutParams(
                        Ui.dp(ctx, 72), ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                tile.addView(Ui.text(ctx, "OFFER", 10f, true, Color.WHITE, Gravity.CENTER))
                tile.addView(Ui.text(ctx, "NEW", 19f, true, Color.WHITE, Gravity.CENTER))
                card.addView(tile)
                val col = Ui.column(ctx).apply {
                    setPadding(Ui.dp(ctx, 12), 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    )
                }
                col.addView(Ui.text(ctx, "ANNOUNCEMENT", 10.5f, true, Ui.orange))
                col.addView(Ui.spacer(ctx, 3))
                col.addView(Ui.text(ctx, announcement, 13.5f, true, Color.WHITE))
                card.addView(col)
                bannerBox.addView(card)
            }
            banner != null && (banner.title.isNotBlank() || banner.body.isNotBlank() ||
                banner.imageUrl.startsWith("https://")) -> {
                bannerBox.addView(Ui.spacer(ctx, 14))
                val card = Ui.column(ctx).apply {
                    background = Ui.rounded(Color.argb(64, 0, 0, 0), 16f)
                    setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
                }
                if (banner.imageUrl.startsWith("https://")) {
                    val img = ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 130)
                        )
                    }
                    Ui.loadImage(ctx, banner.imageUrl, img)
                    card.addView(img)
                    card.addView(Ui.spacer(ctx, 10))
                }
                if (banner.title.isNotBlank()) {
                    card.addView(Ui.text(ctx, banner.title, 15f, true, Color.WHITE))
                }
                if (banner.body.isNotBlank()) {
                    card.addView(Ui.spacer(ctx, 4))
                    card.addView(Ui.text(ctx, banner.body, 13f, false, heroLight))
                }
                if (banner.buttonText.isNotBlank() &&
                    banner.buttonLink.startsWith("https://")
                ) {
                    card.addView(Ui.spacer(ctx, 10))
                    card.addView(Ui.gradientButton(ctx, banner.buttonText) {
                        host.openTab(banner.buttonLink)
                    })
                }
                bannerBox.addView(card)
            }
        }
    }

    // ---------------- stat cards ----------------

    private fun buildStats(): View {
        val row = Ui.row(ctx, Gravity.TOP).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 12) }
        }
        spentValue = statValue()
        myOrdersValue = statValue()
        totalOrdersValue = statValue()
        row.addView(statCard("$", Ui.green, "Total Spent", spentValue, null))
        row.addView(statCard("#", Ui.blue, "My Orders", myOrdersValue, null))
        row.addView(statCard("#", Ui.orange, "Total Orders", totalOrdersValue, null))
        val join = statValue().apply {
            text = "Join Now"
            setTextColor(Ui.orange)
        }
        row.addView(statCard("!", Ui.pink, "Announcement", join) {
            val link = Manager.config.telegram
            if (link.startsWith("https://")) host.openTab(link)
            else host.toast("Telegram link is not available yet")
        })
        return row
    }

    private fun statValue(): TextView =
        Ui.text(ctx, "—", 13f, true, Ui.ink, Gravity.CENTER)

    /** One of 4 EQUAL stat cards (weight 1 each). */
    private fun statCard(
        glyph: String, color: Int, label: String,
        value: TextView, onClick: (() -> Unit)?
    ): View {
        val card = Ui.column(ctx).apply {
            background = Ui.rounded(Ui.card, 16f, Ui.line)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 6), Ui.dp(ctx, 12), Ui.dp(ctx, 6), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ).apply {
                leftMargin = Ui.dp(ctx, 4); rightMargin = Ui.dp(ctx, 4)
            }
            elevation = Ui.dp(ctx, 1).toFloat()
            if (onClick != null) {
                isClickable = true
                setOnClickListener { onClick() }
            }
        }
        val pastel = Color.argb(36, Color.red(color), Color.green(color), Color.blue(color))
        card.addView(Ui.text(ctx, glyph, 16f, true, color, Gravity.CENTER).apply {
            background = Ui.rounded(pastel, 10f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 36), Ui.dp(ctx, 36))
            gravity = Gravity.CENTER
        })
        card.addView(Ui.spacer(ctx, 8))
        card.addView(Ui.text(ctx, label, 10.5f, false, Ui.muted, Gravity.CENTER))
        card.addView(Ui.spacer(ctx, 2))
        card.addView(value)
        return card
    }

    // ---------------- secure account card ----------------

    private fun buildSecureCard(): View {
        secureCard = Ui.card(ctx, 0)
        val row = Ui.row(ctx)
        row.addView(View(ctx).apply {
            background = Ui.gradient(0f)
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(ctx, 5), ViewGroup.LayoutParams.MATCH_PARENT
            )
        })
        val inner = Ui.row(ctx).apply {
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 14), Ui.dp(ctx, 14), Ui.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        inner.addView(Ui.icon(ctx, R.drawable.ic_shield, Ui.pink, 30))
        inner.addView(Ui.hSpacer(ctx, 12))
        val col = Ui.column(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        col.addView(Ui.text(ctx, "Secure your account", 15f, true))
        col.addView(
            Ui.muted(ctx, "Enable Two-Factor Authentication (2FA)", 12.5f)
        )
        inner.addView(col)
        val actions = Ui.column(ctx).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val enable = Ui.gradientButton(ctx, "Enable") { host.navigate("account") }
        enable.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        enable.setPadding(Ui.dp(ctx, 18), Ui.dp(ctx, 10), Ui.dp(ctx, 18), Ui.dp(ctx, 10))
        actions.addView(enable)
        actions.addView(Ui.text(ctx, "Later", 12.5f, true, Ui.muted, Gravity.CENTER).apply {
            setPadding(0, Ui.dp(ctx, 8), 0, 0)
            isClickable = true
            setOnClickListener {
                Store.put(ctx, "secure_dismissed_day", todayKey())
                secureCard.visibility = View.GONE
            }
        })
        inner.addView(actions)
        row.addView(inner)
        secureCard.addView(row)
        return secureCard
    }

    // ---------------- platform grid ----------------

    private fun platformColor(platform: String): Int = when (platform) {
        "Facebook", "Telegram", "Linkedin", "Twitter" -> Ui.blue
        "Instagram" -> Ui.pink
        "Youtube" -> Ui.red
        "Twitch" -> Ui.purple2
        "Whatsapp", "Spotify" -> Ui.whatsapp
        else -> Ui.orange
    }

    private fun buildPlatformGrid(): View {
        val wrap = Ui.column(ctx)
        val heading = Ui.row(ctx).apply {
            setPadding(0, Ui.dp(ctx, 2), 0, Ui.dp(ctx, 10))
        }
        heading.addView(View(ctx).apply {
            background = Ui.gradient(3f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 5), Ui.dp(ctx, 20))
        })
        heading.addView(Ui.hSpacer(ctx, 8))
        heading.addView(Ui.text(ctx, "Choose platform", 16f, true))
        wrap.addView(heading)

        platforms.chunked(4).forEach { chunk ->
            val row = Ui.row(ctx, Gravity.TOP)
            chunk.forEach { platform ->
                row.addView(platformCell(platform))
            }
            wrap.addView(row)
        }
        wrap.addView(Ui.spacer(ctx, 12))
        refreshPlatformCells()
        return wrap
    }

    private fun platformCell(platform: String): View {
        val letter = Ui.text(
            ctx, platform.first().toString(), 16f, true,
            platformColor(platform), Gravity.CENTER
        )
        val name = Ui.text(ctx, platform, 11.5f, true, Ui.ink, Gravity.CENTER).apply {
            setSingleLine(true)
        }
        val cell = Ui.column(ctx).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 12), Ui.dp(ctx, 4), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ).apply {
                leftMargin = Ui.dp(ctx, 4); rightMargin = Ui.dp(ctx, 4)
                bottomMargin = Ui.dp(ctx, 8)
            }
            isClickable = true
            setOnClickListener {
                if (selectedPlatform != platform) {
                    selectedPlatform = platform
                    refreshPlatformCells()
                    applyCategoryFilter()
                }
            }
        }
        cell.addView(letter)
        cell.addView(Ui.spacer(ctx, 3))
        cell.addView(name)
        platformCells.add(Triple(platform, cell, letter to name))
        return cell
    }

    private fun refreshPlatformCells() {
        platformCells.forEach { (platform, cell, texts) ->
            val selected = platform == selectedPlatform
            cell.background = if (selected) Ui.gradient(14f)
            else Ui.rounded(Ui.card, 14f, Ui.line)
            texts.first.setTextColor(if (selected) Color.WHITE else platformColor(platform))
            texts.second.setTextColor(if (selected) Color.WHITE else Ui.ink)
        }
    }

    private fun matchesPlatform(categoryName: String, platform: String): Boolean {
        val n = categoryName.lowercase(Locale.US)
        fun has(vararg keys: String) = keys.any { n.contains(it) }
        return when (platform) {
            "All" -> true
            "Facebook" -> has("facebook", "fb ")
            "Instagram" -> has("instagram", "insta")
            "Telegram" -> has("telegram")
            "TikTok" -> has("tiktok", "tik tok")
            "Youtube" -> has("youtube", "you tube")
            "Twitch" -> has("twitch")
            "Linkedin" -> has("linkedin", "linked in")
            "Twitter" -> has("twitter")
            "Whatsapp" -> has("whatsapp", "whats app")
            "Spotify" -> has("spotify")
            "Other" -> platforms.drop(1).dropLast(1)
                .none { matchesPlatform(categoryName, it) }
            else -> true
        }
    }

    // ---------------- new order form ----------------

    private fun buildOrderForm(): View {
        val card = Ui.card(ctx, 18)
        card.addView(Ui.text(ctx, "New Order", 17f, true))

        // Category + refresh
        val catHead = Ui.row(ctx)
        catHead.addView(Ui.label(ctx, "Category").apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        catHead.addView(Ui.iconButton(ctx, R.drawable.ic_refresh, Ui.pink, Ui.chipBg, 36) {
            loadCategories(reloadOnly = true)
        })
        card.addView(catHead)
        categorySpinner = Ui.spinner(ctx, listOf("Loading categories…"))
        categorySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) {
                val category = filteredCategories.getOrNull(position) ?: return
                if (category.id == currentCategoryId) return
                loadServices(category)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        card.addView(categorySpinner)

        // Service search
        card.addView(Ui.label(ctx, "Search Service"))
        val searchRow = Ui.row(ctx)
        searchInput = Ui.input(ctx, "Search by service name or ID")
        searchInput.layoutParams = LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        )
        searchRow.addView(searchInput)
        val searchBtn = Ui.gradientButton(ctx, "Search") { searchServices() }
        searchBtn.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = Ui.dp(ctx, 8) }
        searchRow.addView(searchBtn)
        card.addView(searchRow)

        card.addView(Ui.label(ctx, "Service"))
        serviceSpinner = Ui.spinner(ctx, listOf("Loading services…"))
        serviceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) {
                val service = services.getOrNull(position) ?: return
                if (service.id == builtForServiceId) {
                    currentService = service
                    return
                }
                selectService(service, replaceList = false)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        card.addView(serviceSpinner)

        // Dynamic per-service fields
        fieldsBox = Ui.column(ctx)
        card.addView(fieldsBox)

        // Service description card
        card.addView(Ui.spacer(ctx, 14))
        val descCard = Ui.column(ctx).apply {
            background = Ui.rounded(Ui.chipBg, 14f, Ui.line)
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 12), Ui.dp(ctx, 14), Ui.dp(ctx, 12))
        }
        descriptionText = Ui.text(ctx, "Select a service to see its details.", 13f)
        descCard.addView(descriptionText)
        card.addView(descCard)

        // CHARGE cream bar
        card.addView(Ui.spacer(ctx, 12))
        val chargeBar = Ui.row(ctx).apply {
            background = Ui.rounded(Ui.cream, 14f, Ui.line)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 14), Ui.dp(ctx, 16), Ui.dp(ctx, 14))
        }
        chargeBar.addView(Ui.text(ctx, "CHARGE", 13f, true, Ui.orange).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        chargeText = Ui.text(ctx, "—", 17f, true)
        chargeBar.addView(chargeText)
        card.addView(chargeBar)

        card.addView(Ui.spacer(ctx, 14))
        card.addView(Ui.gradientButton(ctx, "Submit") { submitOrder() })
        return card
    }

    // ---------------- data loading ----------------

    private fun loadInitial() {
        host.setLoading(true)
        Net.run({
            Panel.fetchHome(ctx)
            val categories = Panel.fetchCategories(ctx)
            val preselected = preselectServiceId?.takeIf { it.isNotBlank() }?.let { id ->
                Panel.apiServices(ctx).firstOrNull { it.id == id }
            }
            categories to preselected
        }) { (categories, preselected) ->
            host.setLoading(false)
            host.refreshShell()
            updateHero()
            allCategories = categories
            if (preselected != null) {
                // Preselect from Services "Buy": All platforms, service
                // pinned in the service spinner with its details.
                selectedPlatform = "All"
                refreshPlatformCells()
                filteredCategories = allCategories
                val matchIndex = allCategories.indexOfFirst { cat ->
                    preselected.category.isNotBlank() &&
                        (cat.name.contains(preselected.category, true) ||
                            preselected.category.contains(cat.name, true))
                }
                currentCategoryId =
                    allCategories.getOrNull(matchIndex.coerceAtLeast(0))?.id
                setCategoryAdapter()
                if (matchIndex > 0) categorySpinner.setSelection(matchIndex)
                selectService(preselected, replaceList = true)
            } else {
                if (preselectServiceId != null && preselectServiceId.isNotBlank()) {
                    host.toast("Service #${preselectServiceId} could not be loaded")
                }
                applyCategoryFilter()
            }
        }
    }

    private fun loadCategories(reloadOnly: Boolean) {
        host.setLoading(true)
        Net.run({
            Panel.fetchHome(ctx)
            Panel.fetchCategories(ctx)
        }) { categories ->
            host.setLoading(false)
            updateHero()
            if (categories.isEmpty()) {
                host.toast("Could not load categories. Check your connection.")
            } else {
                allCategories = categories
                currentCategoryId = null
                applyCategoryFilter()
            }
            if (!reloadOnly) host.refreshShell()
        }
    }

    private fun setCategoryAdapter() {
        val labels = if (filteredCategories.isEmpty()) {
            listOf("No categories for $selectedPlatform")
        } else {
            filteredCategories.map { it.name }
        }
        categorySpinner.adapter = ArrayAdapter(
            ctx, android.R.layout.simple_spinner_dropdown_item, labels
        )
    }

    /** Platform filter -> category spinner -> first category's services. */
    private fun applyCategoryFilter() {
        filteredCategories = allCategories.filter {
            matchesPlatform(it.name, selectedPlatform)
        }
        currentCategoryId = null
        setCategoryAdapter()
        val first = filteredCategories.firstOrNull()
        if (first == null) {
            services = emptyList()
            currentService = null
            builtForServiceId = null
            serviceSpinner.adapter = ArrayAdapter(
                ctx, android.R.layout.simple_spinner_dropdown_item,
                listOf("No services available")
            )
            fieldsBox.removeAllViews()
            descriptionText.text = "No categories found for $selectedPlatform."
            chargeText.text = "—"
        } else {
            loadServices(first)
        }
    }

    private fun loadServices(category: Panel.Category) {
        currentCategoryId = category.id
        host.setLoading(true)
        Net.run({ Panel.servicesByCategory(ctx, category.id) }) { list ->
            host.setLoading(false)
            if (currentCategoryId != category.id) return@run // stale
            if (list.isEmpty()) {
                services = emptyList()
                currentService = null
                builtForServiceId = null
                serviceSpinner.adapter = ArrayAdapter(
                    ctx, android.R.layout.simple_spinner_dropdown_item,
                    listOf("No services in this category")
                )
                fieldsBox.removeAllViews()
                descriptionText.text = "No services found in this category."
                chargeText.text = "—"
            } else {
                services = list
                setServiceAdapter()
                selectService(list.first(), replaceList = false)
            }
        }
    }

    private fun setServiceAdapter() {
        serviceSpinner.adapter = ArrayAdapter(
            ctx, android.R.layout.simple_spinner_dropdown_item,
            services.map { "#${it.id}  ${it.name}" }
        )
    }

    private fun searchServices() {
        val query = searchInput.text.toString().trim()
        if (query.isBlank()) {
            host.toast("Type a service name or ID to search")
            return
        }
        host.setLoading(true)
        Net.run({ Panel.searchServices(ctx, query) }) { results ->
            host.setLoading(false)
            if (results.isEmpty()) {
                host.toast("No services found for \"$query\"")
                return@run
            }
            val labels = results.map { s ->
                buildString {
                    append("#${s.id}  ${s.name}")
                    val meta = listOf(
                        s.rate.takeIf { it.isNotBlank() }?.let { "Rate $it /1K" },
                        s.min.takeIf { it.isNotBlank() }?.let { "Min $it" },
                        s.max.takeIf { it.isNotBlank() }?.let { "Max $it" }
                    ).filterNotNull().joinToString(" · ")
                    if (meta.isNotBlank()) append("\n").append(meta)
                }
            }.toTypedArray()
            AlertDialog.Builder(host)
                .setTitle("Search Results")
                .setItems(labels) { _, which ->
                    selectSearched(results[which])
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    /** Search results lack type/description; enrich from API v2 list. */
    private fun selectSearched(found: Panel.Service) {
        host.setLoading(true)
        Net.run({
            Panel.apiServices(ctx).firstOrNull { it.id == found.id }
        }) { full ->
            host.setLoading(false)
            val service = if (full != null) {
                full.copy(
                    description = full.description.ifBlank { found.description },
                    avgTime = full.avgTime.ifBlank { found.avgTime }
                )
            } else found
            selectService(service, replaceList = true)
            host.toast("Service #${service.id} selected")
        }
    }

    private fun selectService(service: Panel.Service, replaceList: Boolean) {
        currentService = service
        if (replaceList) {
            services = listOf(service)
            setServiceAdapter()
        } else {
            val index = services.indexOfFirst { it.id == service.id }
            if (index >= 0 && serviceSpinner.selectedItemPosition != index) {
                serviceSpinner.setSelection(index)
            }
        }
        rebuildFields(service)
        updateDescription(service)
        scheduleCharge()
    }

    private fun updateDescription(service: Panel.Service) {
        val lines = mutableListOf<String>()
        if (service.description.isNotBlank()) lines.add(service.description.trim())
        val meta = mutableListOf<String>()
        if (service.rate.isNotBlank()) meta.add("Rate: ${service.rate} / 1K")
        if (service.min.isNotBlank() || service.max.isNotBlank()) {
            meta.add("Min: ${service.min.ifBlank { "—" }} · Max: ${service.max.ifBlank { "—" }}")
        }
        if (service.avgTime.isNotBlank()) meta.add("Average time: ${service.avgTime}")
        meta.add("Refill: ${if (service.refill) "Yes" else "No"}")
        meta.add("Cancel: ${if (service.cancel) "Yes" else "No"}")
        lines.add(meta.joinToString("\n"))
        descriptionText.text = lines.joinToString("\n\n")
    }

    // ---------------- dynamic fields ----------------

    private fun fieldLabel(text: String, rightNote: String = "") {
        val row = Ui.row(ctx)
        row.addView(Ui.label(ctx, text).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        if (rightNote.isNotBlank()) {
            row.addView(Ui.muted(ctx, rightNote, 11.5f))
        }
        fieldsBox.addView(row)
    }

    private fun addInput(
        hint: String, number: Boolean = false, multiline: Boolean = false
    ): EditText {
        val input = Ui.input(ctx, hint, number = number, multiline = multiline)
        fieldsBox.addView(input)
        return input
    }

    private fun watchCharge(input: EditText) {
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = scheduleCharge()
        })
        input.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) scheduleCharge()
        }
    }

    private fun addLinkField() {
        fieldLabel("Link")
        linkInput = addInput("https://…")
    }

    private fun addQuantityField(service: Panel.Service) {
        val note = if (service.min.isNotBlank() || service.max.isNotBlank()) {
            "Min ${service.min.ifBlank { "—" }} · Max ${service.max.ifBlank { "—" }}"
        } else ""
        fieldLabel("Quantity", note)
        quantityInput = addInput("Quantity", number = true).also { watchCharge(it) }
    }

    private fun addCommentsField(label: String = "Comments") {
        fieldLabel(label, "One per line")
        commentsInput = addInput("$label (one per line)", multiline = true)
            .also { watchCharge(it) }
    }

    private fun rebuildFields(service: Panel.Service) {
        builtForServiceId = service.id
        fieldsBox.removeAllViews()
        linkInput = null; quantityInput = null; commentsInput = null
        usernamesInput = null; usernameInput = null; hashtagInput = null
        mediaInput = null; answerInput = null; groupsInput = null
        minInput = null; maxInput = null; postsInput = null
        delaySpinner = null; dripCheck = null; runsInput = null; intervalInput = null

        val type = service.type.lowercase(Locale.US)
        when {
            type.contains("comment replies") -> {
                addLinkField()
                fieldLabel("Username")
                usernameInput = addInput("Username")
                addCommentsField("Comments")
            }
            type.contains("comment likes") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Username")
                usernameInput = addInput("Username")
            }
            type.contains("custom comments") -> {
                addLinkField()
                addCommentsField()
            }
            type.contains("mentions custom list") -> {
                addLinkField()
                fieldLabel("Usernames", "One per line")
                usernamesInput = addInput("Usernames (one per line)", multiline = true)
                    .also { watchCharge(it) }
            }
            type.contains("mentions hashtag") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Hashtag")
                hashtagInput = addInput("Hashtag (without #)")
            }
            type.contains("mentions user followers") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Username")
                usernameInput = addInput("Username")
            }
            type.contains("mentions media likers") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Media Link")
                mediaInput = addInput("Media link")
            }
            type.contains("poll") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Answer Number")
                answerInput = addInput("Answer number", number = true)
            }
            type.contains("subscriptions") -> {
                fieldLabel("Username")
                usernameInput = addInput("Username")
                fieldLabel("Min")
                minInput = addInput("Minimum quantity per post", number = true)
                fieldLabel("Max")
                maxInput = addInput("Maximum quantity per post", number = true)
                    .also { watchCharge(it) }
                fieldLabel("Posts")
                postsInput = addInput("Number of future posts", number = true)
                fieldLabel("Delay")
                delaySpinner = Ui.spinner(
                    ctx,
                    listOf(
                        "0 minutes", "5 minutes", "10 minutes", "15 minutes",
                        "30 minutes", "60 minutes", "90 minutes", "120 minutes",
                        "180 minutes", "240 minutes", "300 minutes", "360 minutes",
                        "480 minutes", "600 minutes", "720 minutes", "1440 minutes"
                    )
                )
                fieldsBox.addView(delaySpinner)
            }
            type.contains("invites") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Groups", "One per line")
                groupsInput = addInput("Groups (one per line)", multiline = true)
            }
            type.contains("mentions") -> {
                addLinkField()
                addQuantityField(service)
                fieldLabel("Username")
                usernameInput = addInput("Username")
            }
            type.contains("package") -> {
                addLinkField()
            }
            else -> {
                // Default type, with optional drip-feed.
                addLinkField()
                addQuantityField(service)
                val dripBox = Ui.column(ctx)
                dripBox.visibility = View.GONE
                val check = CheckBox(ctx).apply {
                    text = "Drip-feed"
                    setTextColor(Ui.ink)
                    textSize = 14f
                    buttonTintList =
                        android.content.res.ColorStateList.valueOf(Ui.pink)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = Ui.dp(ctx, 12) }
                    setOnCheckedChangeListener { _, checked ->
                        dripBox.visibility = if (checked) View.VISIBLE else View.GONE
                    }
                }
                dripCheck = check
                fieldsBox.addView(check)
                val runsRow = Ui.row(ctx, Gravity.TOP)
                val runsCol = Ui.column(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { rightMargin = Ui.dp(ctx, 8) }
                }
                runsCol.addView(Ui.label(ctx, "Runs"))
                runsInput = Ui.input(ctx, "Runs", number = true)
                runsCol.addView(runsInput)
                val intervalCol = Ui.column(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    )
                }
                intervalCol.addView(Ui.label(ctx, "Interval (minutes)"))
                intervalInput = Ui.input(ctx, "Interval", number = true)
                intervalCol.addView(intervalInput)
                runsRow.addView(runsCol)
                runsRow.addView(intervalCol)
                dripBox.addView(runsRow)
                fieldsBox.addView(dripBox)
            }
        }
    }

    // ---------------- charge ----------------

    private fun lineCount(input: EditText?): Int =
        input?.text?.toString()?.lines()?.count { it.isNotBlank() } ?: 0

    /** Quantity used for the charge quote, per service type. */
    private fun chargeQuantity(service: Panel.Service): String {
        val type = service.type.lowercase(Locale.US)
        return when {
            quantityInput != null ->
                quantityInput!!.text.toString().trim().replace(",", "")
            type.contains("custom comments") || type.contains("comment replies") ->
                lineCount(commentsInput).takeIf { it > 0 }?.toString() ?: ""
            type.contains("mentions custom list") ->
                lineCount(usernamesInput).takeIf { it > 0 }?.toString() ?: ""
            type.contains("subscriptions") ->
                maxInput?.text?.toString()?.trim()?.ifBlank { null }
                    ?: service.max
            type.contains("package") -> "1"
            else -> ""
        }
    }

    private fun fallbackCharge(service: Panel.Service, quantity: String): String {
        val rate = service.rate.replace(",", "").toDoubleOrNull() ?: return "—"
        val type = service.type.lowercase(Locale.US)
        val amount = if (type.contains("package") &&
            !type.contains("custom comments")
        ) {
            rate
        } else {
            val qty = quantity.toDoubleOrNull() ?: return "—"
            rate * qty / 1000.0
        }
        return String.format(Locale.US, "%.4f %s", amount, Panel.user.currency)
    }

    private fun scheduleCharge() {
        val token = ++chargeToken
        handler.postDelayed({
            if (token == chargeToken) refreshCharge()
        }, 650)
    }

    private fun refreshCharge() {
        val service = currentService ?: run {
            chargeText.text = "—"
            return
        }
        val quantity = chargeQuantity(service)
        if (quantity.isBlank() || quantity == "0") {
            chargeText.text = "—"
            return
        }
        Net.run({ Panel.calculateCharge(ctx, service.id, quantity) }) { formatted ->
            // Ignore stale answers after the form changed.
            if (currentService?.id != service.id) return@run
            if (chargeQuantity(service) != quantity) return@run
            chargeText.text = formatted.ifBlank { fallbackCharge(service, quantity) }
        }
    }

    // ---------------- submit ----------------

    private fun textOf(input: EditText?): String =
        input?.text?.toString()?.trim() ?: ""

    private fun submitOrder() {
        val service = currentService
        if (service == null) {
            host.toast("Select a service first")
            return
        }
        val type = service.type.lowercase(Locale.US)
        val params = mutableMapOf("service" to service.id)
        var displayLink = ""
        var displayQuantity = ""

        fun require(value: String, message: String): Boolean {
            if (value.isBlank()) host.toast(message)
            return value.isNotBlank()
        }

        // Link (every type except Subscriptions)
        if (!type.contains("subscriptions")) {
            val link = textOf(linkInput)
            if (!require(link, "Enter the link")) return
            params["link"] = link
            displayLink = link
        }

        // Quantity + min/max validation where a quantity field exists
        if (quantityInput != null) {
            val qtyText = textOf(quantityInput).replace(",", "")
            val qty = qtyText.toLongOrNull()
            if (qty == null || qty <= 0) {
                host.toast("Enter a valid quantity")
                return
            }
            val min = service.min.replace(",", "").toLongOrNull()
            val max = service.max.replace(",", "").toLongOrNull()
            if (min != null && qty < min) {
                host.toast("Minimum quantity is ${service.min}")
                return
            }
            if (max != null && qty > max) {
                host.toast("Maximum quantity is ${service.max}")
                return
            }
            params["quantity"] = qtyText
            displayQuantity = qtyText
        }

        when {
            type.contains("comment replies") -> {
                val username = textOf(usernameInput)
                val comments = textOf(commentsInput)
                if (!require(username, "Enter the username")) return
                if (!require(comments, "Enter at least one comment")) return
                params["username"] = username
                params["comments"] = comments
                displayQuantity = lineCount(commentsInput).toString()
            }
            type.contains("comment likes") -> {
                val username = textOf(usernameInput)
                if (!require(username, "Enter the username")) return
                params["username"] = username
            }
            type.contains("custom comments") -> {
                val comments = textOf(commentsInput)
                if (!require(comments, "Enter at least one comment")) return
                params["comments"] = comments
                displayQuantity = lineCount(commentsInput).toString()
            }
            type.contains("mentions custom list") -> {
                val usernames = textOf(usernamesInput)
                if (!require(usernames, "Enter at least one username")) return
                params["usernames"] = usernames
                displayQuantity = lineCount(usernamesInput).toString()
            }
            type.contains("mentions hashtag") -> {
                val hashtag = textOf(hashtagInput).removePrefix("#")
                if (!require(hashtag, "Enter the hashtag")) return
                params["hashtag"] = hashtag
            }
            type.contains("mentions user followers") -> {
                val username = textOf(usernameInput)
                if (!require(username, "Enter the username")) return
                params["username"] = username
            }
            type.contains("mentions media likers") -> {
                val media = textOf(mediaInput)
                if (!require(media, "Enter the media link")) return
                params["media"] = media
            }
            type.contains("poll") -> {
                val answer = textOf(answerInput)
                if (!require(answer, "Enter the answer number")) return
                params["answer_number"] = answer
            }
            type.contains("subscriptions") -> {
                val username = textOf(usernameInput)
                val min = textOf(minInput)
                val max = textOf(maxInput)
                val posts = textOf(postsInput)
                if (!require(username, "Enter the username")) return
                if (!require(min, "Enter the minimum quantity")) return
                if (!require(max, "Enter the maximum quantity")) return
                if (!require(posts, "Enter the number of posts")) return
                val delay = delaySpinner?.selectedItem?.toString()
                    ?.substringBefore(' ') ?: "0"
                params["username"] = username
                params["min"] = min
                params["max"] = max
                params["posts"] = posts
                params["delay"] = delay
                displayLink = username
                displayQuantity = "$min–$max × $posts posts"
            }
            type.contains("invites") -> {
                val groups = textOf(groupsInput)
                if (!require(groups, "Enter at least one group")) return
                params["groups"] = groups
            }
            type.contains("mentions") -> {
                val username = textOf(usernameInput)
                if (!require(username, "Enter the username")) return
                params["username"] = username
            }
            type.contains("package") -> {
                displayQuantity = "Package"
            }
            else -> {
                // Default: optional drip-feed runs/interval.
                if (dripCheck?.isChecked == true) {
                    val runs = textOf(runsInput)
                    val interval = textOf(intervalInput)
                    if (!require(runs, "Enter drip-feed runs")) return
                    if (!require(interval, "Enter drip-feed interval")) return
                    params["runs"] = runs
                    params["interval"] = interval
                }
            }
        }

        val chargeShown = chargeText.text.toString()
        host.setLoading(true)
        Net.run({
            val result = Panel.placeOrder(ctx, params)
            val remaining = if (result.first) {
                Panel.fetchHome(ctx)
                Panel.apiBalance(ctx)?.let { "${it.first} ${it.second}" }
                    ?: "${Panel.user.balance} ${Panel.user.currency}"
            } else ""
            Triple(result.first, result.second, remaining)
        }) { (ok, message, remaining) ->
            host.setLoading(false)
            if (ok) {
                host.refreshShell()
                updateHero()
                showOrderSuccess(
                    orderId = message,
                    service = service,
                    link = displayLink,
                    quantity = displayQuantity,
                    charge = chargeShown,
                    remaining = remaining
                )
            } else {
                host.toast(message.ifBlank { "Order failed. Try again." })
            }
        }
    }

    private fun showOrderSuccess(
        orderId: String, service: Panel.Service, link: String,
        quantity: String, charge: String, remaining: String
    ) {
        val body = Ui.column(ctx)
        fun detail(label: String, value: String) {
            if (value.isBlank()) return
            val row = Ui.row(ctx, Gravity.TOP).apply {
                setPadding(0, Ui.dp(ctx, 5), 0, Ui.dp(ctx, 5))
            }
            row.addView(Ui.muted(ctx, label, 13f).apply {
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(ctx, 130), ViewGroup.LayoutParams.WRAP_CONTENT
                )
            })
            row.addView(Ui.text(ctx, value, 13.5f, true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                )
            })
            body.addView(row)
        }
        detail("Order ID", "#$orderId")
        detail("Service", "#${service.id}  ${service.name}")
        detail("Link", link)
        detail("Quantity", quantity)
        detail("Charge", charge)
        detail("Remaining balance", remaining)

        val dialog = AlertDialog.Builder(host)
            .setTitle("Order Placed Successfully")
            .setView(ScrollView(ctx).apply {
                setPadding(
                    Ui.dp(ctx, 20), Ui.dp(ctx, 8),
                    Ui.dp(ctx, 20), Ui.dp(ctx, 8)
                )
                addView(body)
            })
            .create()
        body.addView(Ui.spacer(ctx, 14))
        body.addView(Ui.gradientButton(ctx, "My Orders") {
            dialog.dismiss()
            host.navigate("orders")
        })
        body.addView(Ui.spacer(ctx, 10))
        body.addView(Ui.outlineButton(ctx, "New Order", Ui.purple2) {
            dialog.dismiss()
            host.navigate("home", replace = true)
        })
        dialog.show()
    }

    // ---------------- Status Guide / Terms & Rules tabs ----------------

    private fun buildTabs(): View {
        val wrap = Ui.column(ctx)

        val tabRow = Ui.row(ctx)
        statusTabBtn = tabButton("Status Guide") {
            activeTab = "status"
            refreshTabs()
        }
        termsTabBtn = tabButton("Terms & Rules") {
            activeTab = "terms"
            refreshTabs()
        }
        (statusTabBtn.layoutParams as LinearLayout.LayoutParams).rightMargin =
            Ui.dp(ctx, 8)
        tabRow.addView(statusTabBtn)
        tabRow.addView(termsTabBtn)
        wrap.addView(tabRow)

        // English / বাংলা toggle
        val langRow = Ui.row(ctx).apply {
            setPadding(0, Ui.dp(ctx, 12), 0, Ui.dp(ctx, 12))
        }
        langRow.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        enChip = Ui.chip(ctx, "English", true) {
            bangla = false
            refreshTabs()
        }
        bnChip = Ui.chip(ctx, "বাংলা", false) {
            bangla = true
            refreshTabs()
        }
        langRow.addView(enChip)
        langRow.addView(bnChip)
        wrap.addView(langRow)

        tabContent = Ui.column(ctx)
        wrap.addView(tabContent)
        refreshTabs()
        return wrap
    }

    private fun tabButton(label: String, onClick: () -> Unit): TextView =
        Ui.text(ctx, label, 14f, true, Ui.ink, Gravity.CENTER).apply {
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 13), Ui.dp(ctx, 14), Ui.dp(ctx, 13))
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            setOnClickListener { onClick() }
        }

    private fun refreshTabs() {
        fun styleTab(btn: TextView, selected: Boolean) {
            if (selected) {
                btn.background = Ui.gradient(14f)
                btn.setTextColor(Color.WHITE)
            } else {
                btn.background = Ui.rounded(Ui.card, 14f, Ui.line)
                btn.setTextColor(Ui.ink)
            }
        }
        styleTab(statusTabBtn, activeTab == "status")
        styleTab(termsTabBtn, activeTab == "terms")

        fun styleChip(chip: TextView, selected: Boolean) {
            if (selected) {
                chip.background = Ui.gradient(20f)
                chip.setTextColor(Color.WHITE)
            } else {
                chip.background = Ui.rounded(Ui.chipBg, 20f, Ui.line)
                chip.setTextColor(Ui.ink)
            }
        }
        styleChip(enChip, !bangla)
        styleChip(bnChip, bangla)

        tabContent.removeAllViews()
        val entries = if (activeTab == "status") statusEntries else termsEntries
        entries.forEach { (title, english, bengali) ->
            tabContent.addView(infoCard(title, if (bangla) bengali else english))
        }
    }

    private fun infoCard(title: String, body: String): View {
        val card = Ui.card(ctx, 16)
        val color = Ui.statusColor(title)
        val head = Ui.row(ctx)
        head.addView(Ui.text(ctx, title.first().toString(), 13f, true, color, Gravity.CENTER).apply {
            background = Ui.circle(
                Color.argb(36, Color.red(color), Color.green(color), Color.blue(color))
            )
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 32), Ui.dp(ctx, 32))
            gravity = Gravity.CENTER
        })
        head.addView(Ui.hSpacer(ctx, 10))
        head.addView(Ui.text(ctx, title, 15f, true, color))
        card.addView(head)
        card.addView(Ui.spacer(ctx, 8))
        card.addView(Ui.text(ctx, body, 13.5f, false, Ui.ink))
        return card
    }

    // title, English, বাংলা — all cards expanded by default, like the site.
    private val statusEntries: List<Triple<String, String, String>> = listOf(
        Triple(
            "Processing",
            "Your order has been received and is waiting to start. Please wait — " +
                "it will begin automatically.",
            "আপনার অর্ডারটি গ্রহণ করা হয়েছে এবং শুরু হওয়ার অপেক্ষায় আছে। " +
                "অনুগ্রহ করে অপেক্ষা করুন — এটি নিজে থেকেই শুরু হবে।"
        ),
        Triple(
            "In Progress",
            "Your order is currently running and delivery is in progress.",
            "আপনার অর্ডারটি এখন চলছে এবং ডেলিভারি হচ্ছে।"
        ),
        Triple(
            "Completed",
            "Your order has been delivered in full.",
            "আপনার অর্ডারটি সম্পূর্ণ ডেলিভারি হয়ে গেছে।"
        ),
        Triple(
            "Partial",
            "Part of your order was delivered. The undelivered part has been " +
                "refunded to your balance.",
            "আপনার অর্ডারের একাংশ ডেলিভারি হয়েছে। বাকি অংশের টাকা আপনার " +
                "ব্যালেন্সে ফেরত দেওয়া হয়েছে।"
        ),
        Triple(
            "Canceled",
            "Your order was not delivered and the charge has been refunded to " +
                "your balance.",
            "আপনার অর্ডারটি ডেলিভারি হয়নি এবং চার্জের টাকা আপনার ব্যালেন্সে " +
                "ফেরত দেওয়া হয়েছে।"
        ),
        Triple(
            "Refill",
            "This service includes a refill guarantee. If the count drops within " +
                "the guarantee period, you can request a refill.",
            "এই সার্ভিসে রিফিল গ্যারান্টি আছে। গ্যারান্টির সময়ের মধ্যে সংখ্যা " +
                "কমে গেলে রিফিলের অনুরোধ করতে পারবেন।"
        ),
        Triple(
            "No Refill",
            "This service has no refill guarantee. The count may drop during the " +
                "order or shortly after completion, and no refill will be provided.",
            "এই সার্ভিসে কোনো রিফিল গ্যারান্টি নেই। অর্ডার চলাকালীন বা শেষ " +
                "হওয়ার কিছুক্ষণ পরেই সংখ্যা কমে যেতে পারে, এবং রিফিল দেওয়া হবে না।"
        )
    )

    private val termsEntries: List<Triple<String, String, String>> = listOf(
        Triple(
            "Balance & Withdrawal",
            "Deposited balance normally cannot be withdrawn. In exceptional " +
                "cases, a withdrawal may be allowed with a 20% service charge.",
            "জমা দেওয়া ব্যালেন্স সাধারণত তোলা যায় না। বিশেষ ক্ষেত্রে ২০% সার্ভিস " +
                "চার্জ দিয়ে ব্যালেন্স তোলা যেতে পারে।"
        ),
        Triple(
            "No Refill Services",
            "No Refill services have no guarantee. The count may drop during the " +
                "order or shortly after completion, and no refill will be provided.",
            "No Refill সার্ভিসে কোনো গ্যারান্টি নেই। অর্ডার চলাকালীন বা শেষ " +
                "হওয়ার কিছুক্ষণ পরেই সংখ্যা কমে যেতে পারে, এবং রিফিল দেওয়া হবে না।"
        ),
        Triple(
            "Public Link",
            "Your link or profile must be public while the order is running. " +
                "Private links cannot be delivered.",
            "অর্ডার চলাকালীন আপনার লিংক বা প্রোফাইল পাবলিক থাকতে হবে। প্রাইভেট " +
                "লিংকে ডেলিভারি করা যায় না।"
        ),
        Triple(
            "Same Link on Multiple Panels",
            "Do not order the same link from multiple panels or servers at the " +
                "same time. Counts may conflict and orders can be marked " +
                "completed incorrectly.",
            "একই লিংকে একই সময়ে একাধিক প্যানেল বা সার্ভার থেকে অর্ডার করবেন না। " +
                "এতে সংখ্যা মিলতে সমস্যা হতে পারে এবং অর্ডার ভুলভাবে Completed " +
                "দেখাতে পারে।"
        ),
        Triple(
            "Wrong or Private Link",
            "If you enter a wrong or private link, the order may be marked " +
                "completed without a refund. Please check your link carefully " +
                "before submitting.",
            "ভুল বা প্রাইভেট লিংক দিলে অর্ডারটি রিফান্ড ছাড়াই Completed হয়ে " +
                "যেতে পারে। সাবমিট করার আগে লিংকটি ভালোভাবে যাচাই করুন।"
        )
    )
}
