package com.smmten.app

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.AdapterView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.URLEncoder

/**
 * List screens, same-to-same copy of the smmten.com mobile view
 * (approved v2 design, screens 4 Services / 5 My Orders):
 * white rounded cards on the lavender background, orange-pink
 * gradient actions, status pills, no bottom bar, and no sideways
 * scrolling of cards (only the filter chip rows scroll sideways,
 * exactly like the website).
 *
 * Data route (hybrid, see Panel): API v2 for the services list,
 * web-session pages + table parsing for orders / refill / refunds /
 * updates / recently completed, web form post for mass order.
 * All network work runs off the main thread via Net.run / Net.bg.
 */
object ScreensLists {

    // ================================================================
    // shared helpers
    // ================================================================

    /** ScrollView + padded column, the shape every screen returns. */
    private fun scrollScreen(host: MainActivity): Pair<ScrollView, LinearLayout> {
        val ctx: Context = host
        val column = Ui.column(ctx, 16).apply {
            // breathing room above the Telegram / WhatsApp floaters
            setPadding(
                Ui.dp(ctx, 16), Ui.dp(ctx, 16),
                Ui.dp(ctx, 16), Ui.dp(ctx, 84)
            )
        }
        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(Ui.bg)
            isFillViewport = true
            addView(
                column,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        return scroll to column
    }

    private fun weightLp(ctx: Context, endMarginDp: Int = 0, startMarginDp: Int = 0) =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = Ui.dp(ctx, endMarginDp)
            leftMargin = Ui.dp(ctx, startMarginDp)
        }

    private fun flexSpacer(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
    }

    /** Two buttons side by side, exactly equal width (design rule). */
    private fun equalButtons(ctx: Context, left: View, right: View): LinearLayout {
        left.layoutParams = weightLp(ctx, endMarginDp = 6)
        right.layoutParams = weightLp(ctx, startMarginDp = 6)
        return Ui.row(ctx).apply {
            addView(left)
            addView(right)
        }
    }

    private fun disableButton(btn: TextView) {
        btn.isClickable = false
        btn.setOnClickListener(null)
        btn.alpha = 0.45f
        btn.setTextColor(Ui.muted)
    }

    private fun emptyCard(ctx: Context, message: String): LinearLayout =
        Ui.card(ctx).apply {
            addView(
                Ui.muted(ctx, message, 14f).apply { gravity = Gravity.CENTER }
            )
        }

    private fun noteCard(ctx: Context, message: String): LinearLayout =
        Ui.card(ctx, 14).apply {
            background = Ui.rounded(Ui.cream, 18f, Ui.line)
            addView(Ui.text(ctx, message, 13.5f, false, Ui.ink))
        }

    private fun signInCard(host: MainActivity, message: String): LinearLayout {
        val ctx: Context = host
        return Ui.card(ctx).apply {
            addView(Ui.text(ctx, message, 14f))
            addView(Ui.spacer(ctx, 12))
            addView(Ui.gradientButton(ctx, "Sign In") { host.navigate("login") })
        }
    }

    /** Search input + search icon button in one row (mockup screen 4/5). */
    private fun searchRow(
        host: MainActivity,
        hint: String,
        onText: (String) -> Unit,
        onSubmit: (String) -> Unit
    ): Pair<LinearLayout, EditText> {
        val ctx: Context = host
        val input = Ui.input(ctx, hint).apply {
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            isSingleLine = true
            layoutParams = weightLp(ctx, endMarginDp = 8)
        }
        val handler = Handler(Looper.getMainLooper())
        var pending: Runnable? = null
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                pending?.let { handler.removeCallbacks(it) }
                val q = s?.toString()?.trim() ?: ""
                val r = Runnable { onText(q) }
                pending = r
                handler.postDelayed(r, 250)
            }
        })
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE
            ) {
                onSubmit(input.text.toString().trim())
                true
            } else false
        }
        val row = Ui.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 12) }
            addView(input)
            addView(
                Ui.iconButton(ctx, R.drawable.ic_search, Ui.pink, Ui.card, 48) {
                    onSubmit(input.text.toString().trim())
                }
            )
        }
        return row to input
    }

    /** Replaceable horizontal chip row (only sideways scroll allowed). */
    private fun renderChips(
        ctx: Context,
        holder: LinearLayout,
        labels: List<String>,
        selected: String,
        onPick: (String) -> Unit
    ) {
        holder.removeAllViews()
        holder.addView(
            Ui.chipRow(
                ctx,
                labels.map { label ->
                    Ui.chip(ctx, label, label == selected) { onPick(label) }
                }
            )
        )
    }

    private fun copyText(host: MainActivity, label: String, value: String) {
        try {
            val cm = host.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            host.toast("Copied")
        } catch (_: Exception) {
            host.toast("Could not copy")
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    // ================================================================
    // Services (mockup screen 4)
    // ================================================================

    private val platforms = listOf(
        "All", "Facebook", "Instagram", "Telegram", "TikTok", "Youtube",
        "Twitch", "Linkedin", "Twitter", "Whatsapp", "Spotify", "Other"
    )

    private val platformKeywords: Map<String, List<String>> = mapOf(
        "Facebook" to listOf("facebook", " fb ", "fb -", "fb |"),
        "Instagram" to listOf("instagram", " ig ", "ig -", "ig |"),
        "Telegram" to listOf("telegram"),
        "TikTok" to listOf("tiktok", "tik tok"),
        "Youtube" to listOf("youtube", " yt ", "yt -", "yt |"),
        "Twitch" to listOf("twitch"),
        "Linkedin" to listOf("linkedin", "linked in"),
        "Twitter" to listOf("twitter"),
        "Whatsapp" to listOf("whatsapp", "whats app"),
        "Spotify" to listOf("spotify")
    )

    private fun matchesPlatform(service: Panel.Service, platform: String): Boolean {
        if (platform == "All") return true
        val hay = " ${service.category.lowercase()} ${service.name.lowercase()} "
        if (platform == "Other") {
            return platformKeywords.values.none { keys -> keys.any { hay.contains(it) } }
        }
        val keys = platformKeywords[platform] ?: return true
        return keys.any { hay.contains(it) }
    }

    private fun normName(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() }

    private fun matchesCategory(service: Panel.Service, category: String): Boolean {
        if (category == "All categories") return true
        if (service.category.isBlank()) return false
        val a = normName(service.category)
        val b = normName(category)
        return a == b || a.contains(b) || b.contains(a)
    }

    private fun formatRate(host: MainActivity, rate: String): String {
        val r = rate.trim()
        if (r.isBlank()) return "— /1K"
        if (r.contains('$') || r.contains("Tk", true) || r.contains('৳')) {
            return "$r /1K"
        }
        val symbol = host.currencySymbol(Panel.user.currency)
        return if (symbol.length == 1) "$r$symbol /1K" else "$symbol $r /1K"
    }

    fun services(host: MainActivity): View {
        val ctx: Context = host
        val (scroll, root) = scrollScreen(host)

        var allServices: List<Panel.Service> = emptyList()
        var platform = "All"
        var category = "All categories"
        var query = ""
        var shown = 100
        var loaded = false

        root.addView(Ui.title(ctx, "Services"))
        root.addView(Ui.spacer(ctx, 12))

        if (!Panel.loggedIn) {
            root.addView(
                signInCard(
                    host,
                    "You are browsing as a guest. Prices may differ after " +
                        "login — sign in to see your rates and place orders."
                )
            )
        }

        val listHolder = Ui.column(ctx)
        val countText = Ui.muted(ctx, "", 12.5f)

        fun filtered(): List<Panel.Service> = allServices.filter { s ->
            matchesPlatform(s, platform) &&
                matchesCategory(s, category) &&
                (query.isBlank() ||
                    s.name.contains(query, true) ||
                    s.category.contains(query, true) ||
                    s.id == query.removePrefix("#"))
        }

        fun renderList() {
            listHolder.removeAllViews()
            if (!loaded) {
                listHolder.addView(emptyCard(ctx, "Loading services…"))
                countText.text = ""
                return
            }
            val list = filtered()
            countText.text = when {
                list.isEmpty() -> ""
                list.size == 1 -> "1 service"
                else -> "${list.size} services"
            }
            if (list.isEmpty()) {
                listHolder.addView(
                    emptyCard(
                        ctx,
                        if (allServices.isEmpty()) {
                            "No services could be loaded. Check your " +
                                "connection and try again."
                        } else {
                            "No services match your search / filters."
                        }
                    )
                )
                return
            }
            list.take(shown).forEach { service ->
                listHolder.addView(serviceCard(host, service))
            }
            if (list.size > shown) {
                val more = Ui.outlineButton(
                    ctx, "Show more (${list.size - shown} remaining)"
                ) {
                    shown += 100
                    renderList()
                }
                listHolder.addView(more)
                listHolder.addView(Ui.spacer(ctx, 12))
            }
        }

        val (search, _) = searchRow(
            host, "Search",
            onText = { q ->
                query = q
                shown = 100
                renderList()
            },
            onSubmit = { q ->
                query = q
                shown = 100
                renderList()
            }
        )
        root.addView(search)

        val chipHolder = Ui.column(ctx)
        fun renderPlatformChips(): Unit { renderChips(ctx, chipHolder, platforms, platform) { picked ->
            platform = picked
            shown = 100
            renderPlatformChips()
            renderList()
        } }
        renderPlatformChips()
        root.addView(chipHolder)

        // Category filter; items are filled in once data arrives.
        val spinnerHolder = Ui.column(ctx)
        fun renderCategorySpinner(items: List<String>) {
            spinnerHolder.removeAllViews()
            val spinner = Ui.spinner(ctx, items)
            val index = items.indexOf(category).coerceAtLeast(0)
            spinner.setSelection(index)
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?, view: View?, position: Int, id: Long
                ) {
                    // The initial callback reports the current selection,
                    // which the picked != category check below ignores.
                    val picked = items.getOrNull(position) ?: "All categories"
                    if (picked != category) {
                        category = picked
                        shown = 100
                        renderList()
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            spinnerHolder.addView(spinner)
            spinnerHolder.addView(Ui.spacer(ctx, 10))
        }
        renderCategorySpinner(listOf("All categories"))
        root.addView(spinnerHolder)
        root.addView(countText)
        root.addView(Ui.spacer(ctx, 8))
        root.addView(listHolder)
        renderList()

        host.setLoading(true)
        Net.run({
            val api = Panel.apiServices(ctx)
            val cats = Panel.fetchCategories(ctx)
            val services = if (api.isNotEmpty()) api else {
                // Guest / no API key yet: best-effort parse of the
                // public services page table.
                parseServicesPage(Panel.fetchPage(ctx, "/services").html)
            }
            services to cats
        }) { result ->
            host.setLoading(false)
            allServices = result.first
            loaded = true
            val categoryNames = result.second.map { it.name }
                .filter { it.isNotBlank() }
                .ifEmpty {
                    allServices.map { it.category }
                        .filter { it.isNotBlank() }.distinct()
                }
            renderCategorySpinner(listOf("All categories") + categoryNames.distinct())
            renderList()
        }
        return scroll
    }

    private fun serviceCard(host: MainActivity, service: Panel.Service): LinearLayout {
        val ctx: Context = host
        val card = Ui.card(ctx, 14)

        // Top row: #id pink chip · rate /1K · favorite star
        val top = Ui.row(ctx)
        top.addView(Ui.badge(ctx, "#${service.id}", Ui.pink))
        top.addView(flexSpacer(ctx))
        top.addView(
            Ui.text(ctx, formatRate(host, service.rate), 14f, true, Ui.pink)
        )
        top.addView(Ui.hSpacer(ctx, 8))
        val star = Ui.icon(
            ctx,
            if (service.favorited) R.drawable.ic_star else R.drawable.ic_star_outline,
            if (service.favorited) Ui.orange else Ui.muted,
            26
        ).apply {
            isClickable = true
            setPadding(Ui.dp(ctx, 2), Ui.dp(ctx, 2), Ui.dp(ctx, 2), Ui.dp(ctx, 2))
            contentDescription = "Favorite"
        }
        star.setOnClickListener {
            if (!Panel.loggedIn) {
                host.toast("Sign in to use favorites")
                host.navigate("login")
                return@setOnClickListener
            }
            // optimistic toggle, revert if the panel rejects it
            val target = !service.favorited
            service.favorited = target
            star.setImageResource(
                if (target) R.drawable.ic_star else R.drawable.ic_star_outline
            )
            star.setColorFilter(if (target) Ui.orange else Ui.muted)
            Net.run({ Panel.favorite(ctx, service.id, target) }) { ok ->
                if (!ok) {
                    service.favorited = !target
                    star.setImageResource(
                        if (service.favorited) R.drawable.ic_star
                        else R.drawable.ic_star_outline
                    )
                    star.setColorFilter(
                        if (service.favorited) Ui.orange else Ui.muted
                    )
                    host.toast("Could not update favorite")
                } else {
                    host.toast(
                        if (target) "Added to favorites" else "Removed from favorites"
                    )
                }
            }
        }
        top.addView(star)
        card.addView(top)
        card.addView(Ui.spacer(ctx, 8))

        card.addView(Ui.text(ctx, service.name, 15f, true))
        if (service.category.isNotBlank()) {
            card.addView(Ui.spacer(ctx, 2))
            card.addView(Ui.muted(ctx, service.category, 12f))
        }

        val meta = mutableListOf<String>()
        if (service.min.isNotBlank()) meta.add("Min ${service.min}")
        if (service.max.isNotBlank()) meta.add("Max ${service.max}")
        if (service.avgTime.isNotBlank()) meta.add("Avg ${service.avgTime}")
        if (meta.isNotEmpty()) {
            card.addView(Ui.spacer(ctx, 4))
            card.addView(Ui.muted(ctx, meta.joinToString(" · "), 12.5f))
        }
        card.addView(Ui.spacer(ctx, 12))

        // Details + Buy, exactly equal size, no sideways scroll.
        val details = Ui.outlineButton(ctx, "Details", Ui.pink) {
            showServiceDetails(host, service)
        }
        val buy = Ui.gradientButton(ctx, "Buy") {
            host.navigate("home", service.id)
        }
        card.addView(equalButtons(ctx, details, buy))
        return card
    }

    private fun showServiceDetails(host: MainActivity, service: Panel.Service) {
        val ctx: Context = host
        val body = Ui.column(ctx)
        body.addView(Ui.text(ctx, service.name, 16f, true))
        if (service.category.isNotBlank()) {
            body.addView(Ui.spacer(ctx, 2))
            body.addView(Ui.muted(ctx, service.category, 12.5f))
        }
        body.addView(Ui.divider(ctx))

        fun line(label: String, value: String) {
            if (value.isBlank()) return
            val row = Ui.row(ctx)
            row.addView(
                Ui.text(ctx, label, 13.5f, true, Ui.muted)
                    .apply { layoutParams = weightLp(ctx) }
            )
            row.addView(Ui.text(ctx, value, 13.5f, true))
            body.addView(row)
            body.addView(Ui.spacer(ctx, 6))
        }
        line("Service ID", "#${service.id}")
        line("Rate", formatRate(host, service.rate))
        line("Min", service.min)
        line("Max", service.max)
        line("Average time", service.avgTime)
        line("Type", service.type)
        line("Refill", if (service.refill) "Yes" else "No")
        line("Cancel", if (service.cancel) "Yes" else "No")

        body.addView(Ui.divider(ctx))
        body.addView(Ui.label(ctx, "Description"))
        body.addView(
            Ui.text(
                ctx,
                service.description.ifBlank {
                    "No description is available for this service yet. " +
                        "Check start time, speed and refill terms on the " +
                        "order page before placing an order."
                },
                14f
            )
        )
        body.addView(Ui.spacer(ctx, 16))

        val dialog = AlertDialog.Builder(host)
            .setTitle("Service #${service.id}")
            .setView(ScrollView(ctx).apply {
                setPadding(
                    Ui.dp(ctx, 20), Ui.dp(ctx, 8),
                    Ui.dp(ctx, 20), Ui.dp(ctx, 8)
                )
                addView(body)
            })
            .setPositiveButton("Close", null)
            .create()
        body.addView(
            Ui.gradientButton(ctx, "Buy") {
                dialog.dismiss()
                host.navigate("home", service.id)
            }
        )
        dialog.show()
    }

    /** Best-effort services table parse for guests / missing API key. */
    private fun parseServicesPage(html: String): List<Panel.Service> {
        if (html.isBlank()) return emptyList()
        val tables = Html.tables(html)
        if (tables.isEmpty()) return emptyList()
        val table = tables.firstOrNull { rows ->
            rows.firstOrNull()?.any {
                it.contains("rate", true) || it.contains("min", true)
            } == true
        } ?: tables.maxByOrNull { it.size } ?: return emptyList()
        if (table.isEmpty()) return emptyList()

        val header = table.first()
        val isHeader = header.count { cell ->
            listOf("service", "rate", "min", "max", "id", "average")
                .any { cell.contains(it, true) }
        } >= 2 && header.none { it.trim().matches(Regex("#?\\d+")) }
        fun col(vararg keys: String): Int {
            if (!isHeader) return -1
            return header.indexOfFirst { cell ->
                keys.any { cell.contains(it, true) }
            }
        }
        val idCol = col("id", "#").takeIf { it >= 0 } ?: 0
        val nameCol = col("service", "name").takeIf { it >= 0 } ?: 1
        val rateCol = col("rate", "price", "per 1", "per 1000")
        val minCol = col("min")
        val maxCol = col("max")
        val avgCol = col("average", "avg")

        val out = mutableListOf<Panel.Service>()
        var currentCategory = ""
        val rows = if (isHeader) table.drop(1) else table
        for (row in rows) {
            if (row.isEmpty()) continue
            // Category banner row spanning the table.
            if (row.size == 1 && row[0].any { it.isLetter() } &&
                row[0].none { it.isDigit() }
            ) {
                currentCategory = row[0].trim()
                continue
            }
            fun cell(index: Int): String =
                if (index in row.indices) row[index].trim() else ""
            val id = Regex("\\d+").find(cell(idCol))?.value ?: continue
            val name = cell(nameCol)
            if (name.isBlank()) continue
            val joined = row.joinToString(" ")
            out.add(
                Panel.Service(
                    id = id,
                    name = name,
                    category = currentCategory,
                    rate = cell(rateCol),
                    min = cell(minCol),
                    max = cell(maxCol),
                    avgTime = cell(avgCol),
                    refill = joined.contains("refill", true),
                    cancel = joined.contains("cancel", true)
                )
            )
        }
        return out.distinctBy { it.id }
    }

    // ================================================================
    // My Orders (mockup screen 5)
    // ================================================================

    private data class OrderRow(
        val id: String,
        val api: Boolean,
        val date: String,
        val link: String,
        val charge: String,
        val start: String,
        val quantity: String,
        val service: String,
        val remains: String,
        val status: String,
        val raw: List<String>
    )

    private val orderStatuses = listOf(
        "All", "Pending", "In Progress", "Completed",
        "Partial", "Processing", "Canceled"
    )

    fun orders(host: MainActivity): View {
        val ctx: Context = host
        val (scroll, root) = scrollScreen(host)

        var allOrders: List<OrderRow> = emptyList()
        var status = "All"
        var query = ""
        var serverQuery = ""
        var page = 1
        var hasMore = true
        var loaded = false
        var loggedOut = !Panel.loggedIn

        root.addView(Ui.title(ctx, "My Orders"))
        root.addView(Ui.spacer(ctx, 12))

        val listHolder = Ui.column(ctx)

        fun filtered(): List<OrderRow> = allOrders.filter { o ->
            val statusOk = when (status) {
                "All" -> true
                "Canceled" -> o.status.contains("cancel", true)
                else -> o.status.contains(status, true)
            }
            val queryOk = query.isBlank() ||
                o.id.contains(query.removePrefix("#")) ||
                o.link.contains(query, true) ||
                o.service.contains(query, true)
            statusOk && queryOk
        }

        lateinit var reload: () -> Unit

        fun renderList() {
            listHolder.removeAllViews()
            if (!loaded) {
                listHolder.addView(emptyCard(ctx, "Loading orders…"))
                return
            }
            if (loggedOut && allOrders.isEmpty()) {
                listHolder.addView(
                    signInCard(host, "Sign in to see your orders.")
                )
                return
            }
            val list = filtered()
            if (list.isEmpty()) {
                listHolder.addView(
                    emptyCard(
                        ctx,
                        if (allOrders.isEmpty()) "No orders yet."
                        else "No orders match your search / filter."
                    )
                )
            } else {
                list.forEach { order ->
                    listHolder.addView(orderCard(host, order) { reload() })
                }
            }
            if (hasMore && allOrders.isNotEmpty()) {
                listHolder.addView(
                    Ui.outlineButton(ctx, "Load more") {
                        page += 1
                        host.setLoading(true)
                        val path = ordersPath(serverQuery, page)
                        Net.run({ Panel.fetchPage(ctx, path) }) { data ->
                            host.setLoading(false)
                            val fresh = parseOrders(data.html)
                                .filter { n -> allOrders.none { it.id == n.id } }
                            if (fresh.isEmpty()) {
                                hasMore = false
                                host.toast("No more orders")
                            } else {
                                allOrders = allOrders + fresh
                            }
                            renderList()
                        }
                    }
                )
                listHolder.addView(Ui.spacer(ctx, 12))
            }
        }

        fun load(path: String) {
            loaded = false
            renderList()
            host.setLoading(true)
            Net.run({ Panel.fetchPage(ctx, path) }) { data ->
                host.setLoading(false)
                loggedOut = data.loggedOut || !Panel.loggedIn
                allOrders = parseOrders(data.html)
                page = 1
                hasMore = allOrders.isNotEmpty()
                loaded = true
                renderList()
            }
        }
        reload = { load(ordersPath(serverQuery, 1)) }

        val (search, _) = searchRow(
            host, "Search order ID / link…",
            onText = { q ->
                query = q
                if (loaded) renderList()
            },
            onSubmit = { q ->
                // Server search finds orders beyond the loaded pages.
                serverQuery = q
                query = q
                load(ordersPath(serverQuery, 1))
            }
        )
        root.addView(search)

        val chipHolder = Ui.column(ctx)
        fun renderStatusChips(): Unit { renderChips(ctx, chipHolder, orderStatuses, status) { picked ->
            status = picked
            renderStatusChips()
            if (loaded) renderList()
        } }
        renderStatusChips()
        root.addView(chipHolder)
        root.addView(listHolder)

        load(ordersPath("", 1))
        return scroll
    }

    private fun ordersPath(search: String, page: Int): String {
        val params = mutableListOf<String>()
        if (search.isNotBlank()) params.add("search=" + enc(search))
        if (page > 1) params.add("page=$page")
        return if (params.isEmpty()) "/orders"
        else "/orders?" + params.joinToString("&")
    }

    private fun orderCard(
        host: MainActivity,
        order: OrderRow,
        onChanged: () -> Unit
    ): LinearLayout {
        val ctx: Context = host
        val card = Ui.card(ctx, 14)

        // Top row: #id (+ [Api] badge) · status pill
        val top = Ui.row(ctx)
        top.addView(Ui.text(ctx, "#${order.id}", 13.5f, true, Ui.muted))
        if (order.api) {
            top.addView(Ui.hSpacer(ctx, 8))
            top.addView(Ui.badge(ctx, "[Api]", Ui.purple2))
        }
        top.addView(flexSpacer(ctx))
        if (order.status.isNotBlank()) {
            top.addView(
                Ui.badge(ctx, order.status, Ui.statusColor(order.status))
            )
        }
        card.addView(top)
        card.addView(Ui.spacer(ctx, 8))

        val title = if (order.quantity.isNotBlank() &&
            !order.service.contains(order.quantity)
        ) {
            "${order.service} — ${order.quantity}"
        } else order.service
        card.addView(Ui.text(ctx, title.ifBlank { "Order #${order.id}" }, 15f, true))

        val meta = listOf(
            "Date" to order.date,
            "Charge" to order.charge,
            "Start count" to order.start,
            "Quantity" to order.quantity,
            "Remains" to order.remains
        ).filter { it.second.isNotBlank() }
        if (meta.isNotEmpty()) {
            card.addView(Ui.spacer(ctx, 6))
            meta.forEach { (label, value) ->
                val row = Ui.row(ctx)
                row.addView(
                    Ui.muted(ctx, label, 12.5f).apply {
                        layoutParams = weightLp(ctx)
                    }
                )
                row.addView(Ui.text(ctx, value, 12.5f, true))
                card.addView(row)
                card.addView(Ui.spacer(ctx, 3))
            }
        }

        if (order.link.isNotBlank()) {
            card.addView(Ui.spacer(ctx, 4))
            val linkRow = Ui.row(ctx)
            val linkText = Ui.muted(ctx, order.link, 12f).apply {
                layoutParams = weightLp(ctx, endMarginDp = 6)
                maxLines = 2
                isClickable = true
                setOnClickListener {
                    if (order.link.startsWith("https://") ||
                        order.link.startsWith("http://")
                    ) {
                        host.openTab(order.link)
                    } else {
                        copyText(host, "Order link", order.link)
                    }
                }
            }
            linkRow.addView(linkText)
            linkRow.addView(
                Ui.iconButton(ctx, R.drawable.ic_copy, Ui.muted, Ui.chipBg, 34) {
                    copyText(host, "Order link", order.link)
                }
            )
            card.addView(linkRow)
        }
        card.addView(Ui.spacer(ctx, 12))

        val status = order.status
        val running = status.contains("pending", true) ||
            status.contains("process", true) ||
            status.contains("progress", true)
        val canceled = status.contains("cancel", true)
        // Refill makes sense once an order finished (Completed/Partial);
        // Cancel only while it is still running. Equal layout is kept,
        // the unavailable action is shown disabled grey.
        val refillEnabled = !running && !canceled
        val cancelEnabled = running

        val refill = Ui.outlineButton(ctx, "Refill", Ui.muted) {
            host.confirm(
                "Refill order #${order.id}",
                "Request a refill for this order?",
                "Refill"
            ) {
                host.setLoading(true)
                Net.run({ Panel.refillOrder(ctx, order.id) }) { result ->
                    host.setLoading(false)
                    host.toast(result.second)
                    onChanged()
                }
            }
        }
        if (!refillEnabled) disableButton(refill)

        val cancel = Ui.outlineButton(ctx, "Cancel", Ui.pink) {
            host.confirm(
                "Cancel order #${order.id}",
                "Request cancellation of this order? " +
                    "The charge is refunded to your balance if the " +
                    "panel accepts the cancellation.",
                "Cancel order"
            ) {
                host.setLoading(true)
                Net.run({ Panel.cancelOrder(ctx, order.id) }) { result ->
                    host.setLoading(false)
                    host.toast(result.second)
                    onChanged()
                }
            }
        }
        if (!cancelEnabled) disableButton(cancel)

        card.addView(equalButtons(ctx, refill, cancel))
        return card
    }

    private fun parseOrders(html: String): List<OrderRow> {
        if (html.isBlank()) return emptyList()
        var table = Html.tableWith(html, "Order")
        if (table.size <= 1) {
            table = Html.tables(html).maxByOrNull { it.size } ?: emptyList()
        }
        if (table.isEmpty()) return emptyList()

        val header = table.first()
        val isHeader = header.count { cell ->
            val c = cell.lowercase()
            c.contains("status") || c.contains("charge") ||
                c.contains("service") || c.contains("remains") ||
                c == "id" || c.contains("order id") || c.contains("link")
        } >= 2 && header.none { it.trim().matches(Regex("#?\\d+")) }
        // Map columns by header name when possible.
        val cols = mutableMapOf<String, Int>()
        if (isHeader) {
            header.forEachIndexed { index, cell ->
                val c = cell.lowercase()
                val key = when {
                    c.contains("status") -> "status"
                    c.contains("remain") -> "remains"
                    c.contains("start") -> "start"
                    c.contains("quant") || c == "qty" -> "quantity"
                    c.contains("charge") || c.contains("price") ||
                        c.contains("cost") -> "charge"
                    c.contains("link") || c.contains("url") -> "link"
                    c.contains("date") || c.contains("time") -> "date"
                    c.contains("service") -> "service"
                    c.contains("id") || c.contains("#") ||
                        c.contains("order") -> "id"
                    else -> ""
                }
                if (key.isNotEmpty() && key !in cols) cols[key] = index
            }
        }
        // Positional fallback (only when there is no header row to map
        // by): ID, Date, Link, Charge, Start count, Quantity, Service,
        // Remains, Status.
        if (!isHeader) {
            val positional = listOf(
                "id", "date", "link", "charge", "start",
                "quantity", "service", "remains", "status"
            )
            positional.forEachIndexed { index, key -> cols[key] = index }
        }

        val statusWords = listOf(
            "pending", "in progress", "completed", "partial",
            "processing", "canceled", "cancelled"
        )
        val rows = if (isHeader) table.drop(1) else table
        return rows.mapNotNull { row ->
            fun cell(key: String): String {
                val index = cols[key] ?: return ""
                return if (index in row.indices) row[index].trim() else ""
            }
            val idCell = cell("id")
            val id = Regex("\\d+").find(idCell)?.value ?: return@mapNotNull null
            var status = cell("status")
            if (statusWords.none { status.contains(it, true) }) {
                status = row.firstOrNull { cellText ->
                    statusWords.any { cellText.equals(it, true) }
                } ?: status
            }
            OrderRow(
                id = id,
                api = idCell.contains("[api]", true) ||
                    idCell.contains("api", true),
                date = cell("date"),
                link = cell("link"),
                charge = cell("charge"),
                start = cell("start"),
                quantity = cell("quantity"),
                service = cell("service"),
                remains = cell("remains"),
                status = status,
                raw = row
            )
        }.distinctBy { it.id }
    }

    // ================================================================
    // Mass Order
    // ================================================================

    fun massOrder(host: MainActivity): View {
        val ctx: Context = host
        val (scroll, root) = scrollScreen(host)

        root.addView(Ui.title(ctx, "Mass Order"))
        root.addView(Ui.spacer(ctx, 12))

        val explain = Ui.card(ctx)
        explain.addView(Ui.text(ctx, "Place many orders at once", 15f, true))
        explain.addView(Ui.spacer(ctx, 6))
        explain.addView(
            Ui.muted(
                ctx,
                "One order per line, in this format:\n" +
                    "serviceID|link|quantity\n\n" +
                    "Example:\n" +
                    "1553|https://facebook.com/yourpage|1000\n" +
                    "2108|https://instagram.com/username|500\n\n" +
                    "Find service IDs on the Services page. " +
                    "The link must be public.",
                13.5f
            )
        )
        root.addView(explain)

        val input = Ui.input(
            ctx,
            "1553|https://facebook.com/yourpage|1000",
            multiline = true
        ).apply { minLines = 8 }
        root.addView(input)
        root.addView(Ui.spacer(ctx, 12))

        val resultHolder = Ui.column(ctx)

        val clear = Ui.outlineButton(ctx, "Clear", Ui.muted) {
            input.setText("")
            resultHolder.removeAllViews()
        }
        val submit = Ui.gradientButton(ctx, "Submit") {
            val text = input.text.toString().trim()
            if (text.isBlank()) {
                host.toast("Enter at least one order line")
                return@gradientButton
            }
            if (!Panel.loggedIn) {
                host.toast("Sign in to place orders")
                host.navigate("login")
                return@gradientButton
            }
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val invalid = lines.firstOrNull { line ->
                val parts = line.split("|")
                parts.size < 3 || parts[0].trim().toIntOrNull() == null ||
                    parts[1].isBlank() || parts[2].isBlank()
            }
            if (invalid != null) {
                host.toast(
                    "Check this line — format is " +
                        "serviceID|link|quantity:\n$invalid"
                )
                return@gradientButton
            }
            host.setLoading(true)
            resultHolder.removeAllViews()
            resultHolder.addView(emptyCard(ctx, "Submitting ${lines.size} order(s)…"))
            Net.run({ Panel.massOrder(ctx, text) }) { page ->
                host.setLoading(false)
                resultHolder.removeAllViews()
                if (page.loggedOut) {
                    resultHolder.addView(
                        signInCard(host, "Session expired. Sign in again.")
                    )
                    return@run
                }
                val flash = page.flash
                if (flash.isNotBlank()) {
                    host.toast(flash)
                    resultHolder.addView(noteCard(ctx, flash))
                }
                // Summary table rows as cards when the panel returns one.
                val table = Html.tables(page.html)
                    .maxByOrNull { it.size } ?: emptyList()
                val parsed = parseGenericTable(table)
                if (parsed.second.isNotEmpty()) {
                    parsed.second.forEach { row ->
                        resultHolder.addView(genericRowCard(ctx, parsed.first, row))
                    }
                } else {
                    // Fallback: result-looking lines from the page text.
                    val excerpt = page.text().lines()
                        .map { it.trim() }
                        .filter { line ->
                            line.length in 4..200 && listOf(
                                "success", "error", "order", "charge",
                                "balance", "failed", "created", "invalid"
                            ).any { line.contains(it, true) }
                        }
                        .distinct().take(12)
                    if (excerpt.isNotEmpty() && flash.isBlank()) {
                        resultHolder.addView(
                            Ui.card(ctx).apply {
                                addView(Ui.text(ctx, "Result", 15f, true))
                                addView(Ui.spacer(ctx, 6))
                                addView(Ui.muted(ctx, excerpt.joinToString("\n"), 13.5f))
                            }
                        )
                    }
                    if (flash.isBlank() && excerpt.isEmpty()) {
                        host.toast("Mass order submitted")
                        resultHolder.addView(
                            noteCard(
                                ctx,
                                "Mass order submitted. Check My Orders " +
                                    "for the new orders."
                            )
                        )
                    }
                }
                resultHolder.addView(
                    Ui.gradientButton(ctx, "View My Orders") {
                        host.navigate("orders")
                    }
                )
                resultHolder.addView(Ui.spacer(ctx, 12))
            }
        }
        root.addView(equalButtons(ctx, clear, submit))
        root.addView(Ui.spacer(ctx, 14))
        root.addView(resultHolder)
        return scroll
    }

    // ================================================================
    // Generic table screens: Refill / Refunds / Updates / Recent
    // ================================================================

    fun refill(host: MainActivity): View = genericTableScreen(
        host,
        title = "Refill",
        path = "/refill",
        chips = listOf("All", "Pending", "Refilling", "Completed", "Rejected", "Error"),
        note = ""
    )

    fun refunds(host: MainActivity): View = genericTableScreen(
        host,
        title = "Refunds",
        path = "/refunds",
        chips = listOf("All", "Canceled", "Partial"),
        note = "Showing refunds from the last 90 days."
    )

    fun updates(host: MainActivity): View = genericTableScreen(
        host,
        title = "Updates",
        path = "/updates",
        chips = listOf(
            "All", "New Service", "Rate Decreased", "Rate Increased",
            "Service Enabled", "Service Disabled"
        ),
        note = ""
    )

    fun recentlyCompleted(host: MainActivity): View = genericTableScreen(
        host,
        title = "Recently Completed",
        path = "/recently-completed",
        chips = listOf("All"),
        note = "Orders completed in the last 24 hours.",
        fallbackPath = "/recently_completed"
    )

    private fun genericTableScreen(
        host: MainActivity,
        title: String,
        path: String,
        chips: List<String>,
        note: String,
        fallbackPath: String? = null
    ): View {
        val ctx: Context = host
        val (scroll, root) = scrollScreen(host)

        var activePath = path
        var headers: List<String> = emptyList()
        var rows: List<List<String>> = emptyList()
        var chip = "All"
        var query = ""
        var serverQuery = ""
        var page = 1
        var hasMore = true
        var loaded = false
        var loggedOut = !Panel.loggedIn

        root.addView(Ui.title(ctx, title))
        root.addView(Ui.spacer(ctx, 12))
        if (note.isNotBlank()) root.addView(noteCard(ctx, note))

        val listHolder = Ui.column(ctx)

        fun pathFor(search: String, pageNo: Int): String {
            val params = mutableListOf<String>()
            if (search.isNotBlank()) params.add("search=" + enc(search))
            if (pageNo > 1) params.add("page=$pageNo")
            return if (params.isEmpty()) activePath
            else activePath + "?" + params.joinToString("&")
        }

        fun filtered(): List<List<String>> = rows.filter { row ->
            chipMatches(headers, row, chip) &&
                (query.isBlank() ||
                    row.joinToString(" ").contains(query, true))
        }

        fun renderList() {
            listHolder.removeAllViews()
            if (!loaded) {
                listHolder.addView(emptyCard(ctx, "Loading…"))
                return
            }
            if (loggedOut && rows.isEmpty()) {
                listHolder.addView(
                    signInCard(host, "Sign in to see this page.")
                )
                return
            }
            val list = filtered()
            if (list.isEmpty()) {
                listHolder.addView(
                    emptyCard(
                        ctx,
                        if (rows.isEmpty()) "Nothing to show yet."
                        else "Nothing matches your search / filter."
                    )
                )
            } else {
                list.forEach { row ->
                    listHolder.addView(genericRowCard(ctx, headers, row))
                }
            }
            if (hasMore && rows.isNotEmpty()) {
                listHolder.addView(
                    Ui.outlineButton(ctx, "Load more") {
                        page += 1
                        host.setLoading(true)
                        Net.run({ Panel.fetchPage(ctx, pathFor(serverQuery, page)) }) { data ->
                            host.setLoading(false)
                            val parsed = parseGenericTable(
                                largestTable(data.html)
                            )
                            val fresh = parsed.second.filter { n ->
                                rows.none { it == n }
                            }
                            if (fresh.isEmpty()) {
                                hasMore = false
                                host.toast("No more to load")
                            } else {
                                rows = rows + fresh
                            }
                            renderList()
                        }
                    }
                )
                listHolder.addView(Ui.spacer(ctx, 12))
            }
        }

        fun load(search: String) {
            loaded = false
            renderList()
            host.setLoading(true)
            Net.run({
                var data = Panel.fetchPage(ctx, pathFor(search, 1))
                var parsed = parseGenericTable(largestTable(data.html))
                if (parsed.second.isEmpty() && fallbackPath != null &&
                    activePath != fallbackPath
                ) {
                    val fallback = Panel.fetchPage(
                        ctx,
                        fallbackPath + if (search.isBlank()) ""
                        else "?search=" + enc(search)
                    )
                    val fallbackParsed =
                        parseGenericTable(largestTable(fallback.html))
                    if (fallbackParsed.second.isNotEmpty()) {
                        activePath = fallbackPath
                        data = fallback
                        parsed = fallbackParsed
                    }
                }
                data to parsed
            }) { result ->
                host.setLoading(false)
                loggedOut = result.first.loggedOut || !Panel.loggedIn
                headers = result.second.first
                rows = result.second.second
                page = 1
                hasMore = rows.isNotEmpty()
                loaded = true
                renderList()
            }
        }

        val (search, _) = searchRow(
            host, "Search",
            onText = { q ->
                query = q
                if (loaded) renderList()
            },
            onSubmit = { q ->
                serverQuery = q
                query = q
                load(serverQuery)
            }
        )
        root.addView(search)

        if (chips.size > 1) {
            val chipHolder = Ui.column(ctx)
            fun renderFilterChips(): Unit { renderChips(ctx, chipHolder, chips, chip) { picked ->
                chip = picked
                renderFilterChips()
                if (loaded) renderList()
            } }
            renderFilterChips()
            root.addView(chipHolder)
        }
        root.addView(listHolder)

        load("")
        return scroll
    }

    private fun largestTable(html: String): List<List<String>> {
        if (html.isBlank()) return emptyList()
        return Html.tables(html).maxByOrNull { it.size } ?: emptyList()
    }

    /**
     * Split a parsed table into (headers, data rows). The first row
     * counts as a header when it looks like labels, not data.
     */
    private fun parseGenericTable(
        table: List<List<String>>
    ): Pair<List<String>, List<List<String>>> {
        if (table.isEmpty()) return emptyList<String>() to emptyList()
        val first = table.first()
        val headerWords = listOf(
            "id", "date", "time", "service", "status", "order", "link",
            "charge", "amount", "type", "change", "rate", "quantity",
            "remains", "start", "reason", "refund", "name", "action"
        )
        val looksHeader = first.count { cell ->
            cell.length <= 30 &&
                headerWords.any { cell.contains(it, true) }
        } >= 2 && first.none { cell -> cell.trim().matches(Regex("#?\\d+")) }
        return if (looksHeader) {
            first.map { it.trim() } to table.drop(1)
                .filter { row -> row.any { it.isNotBlank() } }
        } else {
            emptyList<String>() to table
                .filter { row -> row.any { it.isNotBlank() } }
        }
    }

    /** Status/type cell of a generic row, for the pill + chip filter. */
    private fun statusCell(headers: List<String>, row: List<String>): String {
        val index = headers.indexOfFirst { h ->
            h.contains("status", true) || h.contains("type", true) ||
                h.contains("change", true) || h.contains("action", true)
        }
        if (index in row.indices) return row[index].trim()
        val words = listOf(
            "pending", "refilling", "completed", "rejected", "error",
            "canceled", "cancelled", "partial", "in progress",
            "processing", "new service", "enabled", "disabled",
            "increased", "decreased"
        )
        return row.firstOrNull { cell ->
            words.any { cell.contains(it, true) } && cell.length <= 40
        }?.trim() ?: ""
    }

    private fun chipMatches(
        headers: List<String>,
        row: List<String>,
        chip: String
    ): Boolean {
        if (chip == "All") return true
        val keywords = when {
            chip.contains("Decreased", true) ->
                listOf("decreas", "lower")
            chip.contains("Increased", true) ->
                listOf("increas", "higher")
            chip.contains("New", true) -> listOf("new")
            chip.contains("Enabled", true) -> listOf("enabl", " active")
            chip.contains("Disabled", true) -> listOf("disabl", "inactive")
            chip.contains("Canceled", true) -> listOf("cancel")
            chip.contains("Rejected", true) -> listOf("reject")
            chip.contains("Error", true) -> listOf("error", "fail")
            chip.contains("Refilling", true) -> listOf("refill")
            else -> listOf(chip.lowercase())
        }
        // Prefer the status/type cell so service names containing a
        // keyword do not leak into the wrong tab.
        val status = statusCell(headers, row)
        val hay = if (status.isNotBlank()) " ${status.lowercase()} "
        else " ${row.joinToString(" ").lowercase()} "
        return keywords.any { hay.contains(it) }
    }

    /** Generic table row as a card: title + status pill + label:value lines. */
    private fun genericRowCard(
        ctx: Context,
        headers: List<String>,
        row: List<String>
    ): LinearLayout {
        val card = Ui.card(ctx, 14)
        val status = statusCell(headers, row)
        val statusIndex = if (status.isBlank()) -1
        else row.indexOfFirst { it.trim() == status }

        // Title: first meaningful cell (id gets a # prefix).
        val titleIndex = row.indexOfFirst { it.isNotBlank() }
        val titleRaw = if (titleIndex >= 0) row[titleIndex].trim() else ""
        val title = when {
            titleRaw.isBlank() -> "—"
            titleRaw.matches(Regex("\\d+")) -> "#$titleRaw"
            else -> titleRaw
        }
        val top = Ui.row(ctx)
        top.addView(
            Ui.text(ctx, title, 14.5f, true).apply {
                layoutParams = weightLp(ctx, endMarginDp = 8)
            }
        )
        if (status.isNotBlank() && statusIndex != titleIndex) {
            top.addView(Ui.badge(ctx, status, Ui.statusColor(status)))
        }
        card.addView(top)

        var lines = 0
        row.forEachIndexed { index, value ->
            val v = value.trim()
            if (v.isBlank() || index == titleIndex || index == statusIndex) {
                return@forEachIndexed
            }
            val label = headers.getOrNull(index)?.trim().orEmpty()
            if (lines == 0) card.addView(Ui.spacer(ctx, 8))
            lines++
            if (label.isNotBlank()) {
                val line = Ui.row(ctx)
                line.addView(
                    Ui.muted(ctx, label, 12.5f).apply {
                        layoutParams = weightLp(ctx, endMarginDp = 10)
                    }
                )
                line.addView(Ui.text(ctx, v, 12.5f, true))
                card.addView(line)
            } else {
                card.addView(Ui.muted(ctx, v, 12.5f))
            }
            card.addView(Ui.spacer(ctx, 3))
        }
        return card
    }
}
