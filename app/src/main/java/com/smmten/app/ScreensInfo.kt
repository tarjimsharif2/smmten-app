package com.smmten.app

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Info screens: Dashboard, API docs, Blog list/post, FAQ, Terms,
 * notification inbox, and static pages (About / Contact / Privacy).
 * All network work runs off the main thread via Net.run / Net.bg.
 */
object ScreensInfo {

    // ---------------- shared small helpers ----------------

    private fun page(host: MainActivity, title: String): Pair<ScrollView, LinearLayout> {
        val col = Ui.column(host).apply {
            setPadding(Ui.dp(host, 16), Ui.dp(host, 16), Ui.dp(host, 16), Ui.dp(host, 96))
        }
        if (title.isNotBlank()) {
            col.addView(Ui.title(host, title))
            col.addView(Ui.spacer(host, 12))
        }
        val scroll = ScrollView(host).apply {
            setBackgroundColor(Ui.bg)
            addView(
                col,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        return scroll to col
    }

    private val chromeLines = setOf(
        "dashboard", "new order", "services", "my orders", "mass order",
        "add funds", "tickets", "refer & earn", "refill", "refunds", "api",
        "child panel", "updates", "recently completed", "blog", "faq",
        "terms & rules", "account", "logout", "smmten", "home", "sign in",
        "sign up", "login", "register", "social media marketing"
    )

    /** Page text with header/footer/drawer chrome lines trimmed. */
    private fun cleanedText(html: String, maxChars: Int = 12000): String {
        val lines = Html.text(Html.body(html)).lines()
            .map { it.trim() }
            .filter { it.length > 1 }
            .filter { it.lowercase() !in chromeLines }
            .filterNot { it.startsWith("http://") || it.startsWith("https://") }
        val deduped = mutableListOf<String>()
        for (line in lines) {
            if (deduped.lastOrNull() != line) deduped.add(line)
        }
        return deduped.joinToString("\n").take(maxChars).trim()
    }

    private fun statCard(host: MainActivity, label: String, value: String): LinearLayout =
        Ui.column(host, 14).apply {
            background = Ui.rounded(Ui.card, 16f, Ui.line)
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            addView(Ui.muted(host, label, 11.5f))
            addView(Ui.spacer(host, 4))
            addView(Ui.text(host, value.ifBlank { "—" }, 17f, true))
        }

    private fun statRow(
        host: MainActivity, a: Pair<String, String>, b: Pair<String, String>
    ): LinearLayout {
        val row = Ui.row(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(host, 10) }
        }
        row.addView(statCard(host, a.first, a.second))
        row.addView(Ui.hSpacer(host, 10))
        row.addView(statCard(host, b.first, b.second))
        return row
    }

    /** Expandable card: tap header to toggle body. */
    private fun expandable(
        host: MainActivity, title: String, body: String, startOpen: Boolean = false
    ): LinearLayout {
        val card = Ui.card(host)
        val bodyView = Ui.muted(host, body, 13.5f).apply {
            visibility = if (startOpen) View.VISIBLE else View.GONE
            setPadding(0, Ui.dp(host, 10), 0, 0)
        }
        val chevron = Ui.icon(host, R.drawable.ic_chevron, Ui.muted, 20).apply {
            rotation = if (startOpen) -90f else 90f
        }
        val header = Ui.row(host).apply {
            isClickable = true
            addView(Ui.text(host, title, 15f, true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                )
            })
            addView(chevron)
            setOnClickListener {
                val open = bodyView.visibility != View.VISIBLE
                bodyView.visibility = if (open) View.VISIBLE else View.GONE
                chevron.rotation = if (open) -90f else 90f
            }
        }
        card.addView(header)
        card.addView(bodyView)
        return card
    }

    private fun codeBlock(host: MainActivity, code: String): TextView =
        TextView(host).apply {
            text = code
            setTextColor(Color.parseColor("#E9E4FF"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            background = Ui.rounded(Color.parseColor("#1B1230"), 12f)
            setPadding(Ui.dp(host, 14), Ui.dp(host, 12), Ui.dp(host, 14), Ui.dp(host, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

    // ---------------- Dashboard ----------------

    fun dashboard(host: MainActivity): View {
        val (scroll, col) = page(host, "Dashboard")

        // Greeting hero
        val hero = Ui.column(host, 18).apply {
            background = Ui.heroGradient().apply { cornerRadius = 54f }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(host, 12) }
        }
        val heroRow = Ui.row(host)
        heroRow.addView(Ui.avatar(host, Panel.user.username.ifBlank { "S" }, 52))
        val heroTexts = Ui.column(host).apply {
            setPadding(Ui.dp(host, 12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        val greeting = Ui.text(host, "Welcome", 13f, false, Color.parseColor("#D8CCF5"))
        val nameView = Ui.text(
            host, Panel.user.username.ifBlank { "SMM TEN" }, 20f, true, Color.WHITE
        )
        val levelView = Ui.text(host, "", 12.5f, false, Color.parseColor("#D8CCF5"))
        heroTexts.addView(greeting)
        heroTexts.addView(nameView)
        heroTexts.addView(levelView)
        heroRow.addView(heroTexts)
        hero.addView(heroRow)
        hero.addView(Ui.spacer(host, 14))
        hero.addView(Ui.text(host, "Available balance", 12f, false, Color.parseColor("#D8CCF5")))
        val balanceView = Ui.text(
            host,
            listOf(Panel.user.balance, Panel.user.currency)
                .filter { it.isNotBlank() }.joinToString(" ").ifBlank { "—" },
            26f, true, Color.WHITE
        )
        hero.addView(balanceView)
        col.addView(hero)

        val statsBody = Ui.column(host)
        statsBody.addView(Ui.muted(host, "Loading…"))
        col.addView(statsBody)

        // Account level tiers
        val tiersCard = Ui.card(host)
        tiersCard.addView(Ui.text(host, "Account Level", 16f, true))
        tiersCard.addView(Ui.spacer(host, 10))
        val tiersBody = Ui.column(host)
        tiersCard.addView(tiersBody)
        col.addView(tiersCard)

        fun renderTiers(current: String) {
            tiersBody.removeAllViews()
            val tiers = listOf(
                "New" to "\$0 – \$249",
                "Junior" to "",
                "Senior" to "",
                "Expert" to "",
                "Master" to "\$50,000+"
            )
            tiers.forEachIndexed { i, (name, range) ->
                if (i > 0) tiersBody.addView(Ui.divider(host))
                val isCurrent = current.equals(name, true)
                val row = Ui.row(host).apply {
                    if (isCurrent) {
                        background = Ui.rounded(Color.argb(28, 247, 37, 94), 12f)
                        setPadding(
                            Ui.dp(host, 10), Ui.dp(host, 8),
                            Ui.dp(host, 10), Ui.dp(host, 8)
                        )
                    }
                }
                row.addView(Ui.avatar(host, name, 34))
                row.addView(Ui.hSpacer(host, 12))
                row.addView(Ui.text(host, name, 15f, isCurrent,
                    if (isCurrent) Ui.pink else Ui.ink).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    )
                })
                if (range.isNotBlank()) {
                    row.addView(Ui.muted(host, range, 12.5f))
                }
                if (isCurrent) {
                    row.addView(Ui.hSpacer(host, 8))
                    row.addView(Ui.badge(host, "Current", Ui.pink))
                }
                tiersBody.addView(row)
            }
            if (Panel.user.levelNote.isNotBlank()) {
                tiersBody.addView(Ui.spacer(host, 10))
                tiersBody.addView(Ui.muted(host, Panel.user.levelNote, 12.5f))
            }
        }
        renderTiers(Panel.user.level)

        // Quick actions
        val actionsCard = Ui.card(host)
        actionsCard.addView(Ui.text(host, "Quick Actions", 16f, true))
        actionsCard.addView(Ui.spacer(host, 12))
        fun actionRow(
            a: Pair<String, String>, b: Pair<String, String>, gradientFirst: Boolean
        ): LinearLayout {
            val row = Ui.row(host).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Ui.dp(host, 10) }
            }
            val first: TextView = if (gradientFirst) {
                Ui.gradientButton(host, a.first) { host.navigate(a.second) }
            } else {
                Ui.outlineButton(host, a.first, Ui.pink) { host.navigate(a.second) }
            }
            first.layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            val second: TextView = if (gradientFirst) {
                Ui.outlineButton(host, b.first, Ui.pink) { host.navigate(b.second) }
            } else {
                Ui.gradientButton(host, b.first) { host.navigate(b.second) }
            }
            second.layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            row.addView(first)
            row.addView(Ui.hSpacer(host, 10))
            row.addView(second)
            return row
        }
        actionsCard.addView(
            actionRow("New Order" to "home", "Add Funds" to "addfunds", true)
        )
        actionsCard.addView(
            actionRow("My Orders" to "orders", "Tickets" to "tickets", false)
        )
        col.addView(actionsCard)

        host.setLoading(true)
        Net.run(
            {
                val pageData = Panel.fetchPage(host, "/dashboard")
                Panel.fetchHome(host)
                pageData
            },
            { pageData ->
                host.setLoading(false)
                if (pageData.loggedOut) {
                    host.toast("Session expired. Please sign in again.")
                    host.navigate("login", replace = true)
                    return@run
                }
                val text = pageData.text()
                fun findValue(vararg labels: String): String {
                    for (label in labels) {
                        val v = Regex(
                            "(?i)" + Regex.escape(label) +
                                "[^0-9A-Za-z@+]{0,15}([0-9][0-9,]*\\.?[0-9]*\\s*(?:\\$|Tk|[A-Z]{3})?)"
                        ).find(text)?.groupValues?.get(1)?.trim()
                        if (!v.isNullOrBlank()) return v
                    }
                    return ""
                }
                val greetMatch = Regex(
                    """(?i)(Good (?:Morning|Noon|Afternoon|Evening)|Welcome)[,\s]+([A-Za-z0-9_.\-]+)"""
                ).find(text)
                if (greetMatch != null) {
                    greeting.text = greetMatch.groupValues[1]
                    nameView.text = greetMatch.groupValues[2]
                } else if (Panel.user.username.isNotBlank()) {
                    nameView.text = Panel.user.username
                }
                val level = Panel.user.level.ifBlank {
                    Regex("""(?i)\b(New|Junior|Senior|Expert|Master)\b""")
                        .find(text)?.groupValues?.get(1) ?: ""
                }
                levelView.text = listOf(level, Panel.user.levelNote)
                    .filter { it.isNotBlank() }.distinct().joinToString(" · ")
                balanceView.text = listOf(Panel.user.balance, Panel.user.currency)
                    .filter { it.isNotBlank() }.joinToString(" ")
                    .ifBlank { findValue("Balance", "Available balance") }
                    .ifBlank { "—" }

                val myOrders = findValue("My Orders", "Total Orders")
                    .ifBlank { Panel.user.myOrders }
                val spend = findValue("Total Spend", "Spend", "Total Spent", "Spent")
                    .ifBlank { Panel.user.spent }
                val clientId = Regex("""(?i)(?:client[_ ]?id|user[_ ]?id|\bID\b)[^0-9]{0,15}([0-9]+)""")
                    .find(text)?.groupValues?.get(1) ?: ""
                val email = Regex("""[\w.+\-]+@[\w\-]+\.[\w.\-]+""")
                    .find(text)?.value ?: Panel.user.email
                val phone = Regex("""(?i)(?:phone|mobile)[^0-9+]{0,15}(\+?[0-9][0-9\s\-]{6,})""")
                    .find(text)?.groupValues?.get(1)?.trim() ?: ""

                statsBody.removeAllViews()
                statsBody.addView(
                    statRow(host, "My Orders" to myOrders, "Total Spend" to spend)
                )
                statsBody.addView(
                    statRow(
                        host,
                        "Balance" to balanceView.text.toString(),
                        "Client ID" to clientId
                    )
                )
                val contactCard = Ui.card(host)
                contactCard.addView(Ui.text(host, "Contact Info", 16f, true))
                contactCard.addView(Ui.spacer(host, 8))
                contactCard.addView(Ui.muted(host, "Email", 11.5f))
                contactCard.addView(Ui.text(host, email.ifBlank { "—" }, 14.5f, true))
                if (phone.isNotBlank()) {
                    contactCard.addView(Ui.spacer(host, 8))
                    contactCard.addView(Ui.muted(host, "Phone", 11.5f))
                    contactCard.addView(Ui.text(host, phone, 14.5f, true))
                }
                statsBody.addView(contactCard)
                renderTiers(level)
                host.refreshShell()
            }
        )
        return scroll
    }

    // ---------------- API docs ----------------

    fun apiDocs(host: MainActivity): View {
        val (scroll, col) = page(host, "API")

        val intro = Ui.card(host)
        intro.addView(Ui.text(host, "API v2", 17f, true))
        intro.addView(Ui.spacer(host, 6))
        intro.addView(
            Ui.muted(
                host,
                "Send POST requests to the endpoint below with your API key " +
                    "and an action. Responses are JSON.",
                13.5f
            )
        )
        intro.addView(Ui.spacer(host, 12))
        intro.addView(Ui.label(host, "Endpoint"))
        intro.addView(codeBlock(host, "POST https://smmten.com/api/v2"))
        intro.addView(Ui.spacer(host, 12))
        intro.addView(
            Ui.muted(
                host,
                "Your API key is on the Account page. Keep it secret — " +
                    "anyone with the key can place orders from your balance.",
                13f
            )
        )
        intro.addView(Ui.spacer(host, 12))
        intro.addView(Ui.gradientButton(host, "Get My API Key") {
            host.navigate("account")
        })
        col.addView(intro)

        val actions = listOf(
            Triple(
                "services — Service list",
                "Parameters: key, action=services\n\n" +
                    "Returns every service with id, name, type, category, " +
                    "rate per 1000, min, max, refill and cancel flags.",
                true
            ),
            Triple(
                "add — Place order",
                "Parameters: key, action=add, service, link, quantity\n\n" +
                    "Extra parameters by service type:\n" +
                    "• Default: link, quantity\n" +
                    "• Drip-feed: runs, interval\n" +
                    "• Custom Comments: comments (one per line)\n" +
                    "• Mentions: usernames / hashtags / media link\n" +
                    "• Poll: answer_number\n" +
                    "• Subscriptions: username, min, max, posts, delay, expiry\n\n" +
                    "Returns the new order id.",
                false
            ),
            Triple(
                "status — Order status",
                "Parameters: key, action=status, order\n" +
                    "(or orders = comma-separated ids for multiple)\n\n" +
                    "Returns charge, start_count, status, remains and currency.",
                false
            ),
            Triple(
                "balance — Account balance",
                "Parameters: key, action=balance\n\n" +
                    "Returns your balance and currency.",
                false
            ),
            Triple(
                "refill — Request refill",
                "Parameters: key, action=refill, order\n" +
                    "(or orders = comma-separated ids)\n\n" +
                    "Returns the refill id for refill-enabled services.",
                false
            ),
            Triple(
                "refill_status — Refill status",
                "Parameters: key, action=refill_status, refill\n" +
                    "(or refills = comma-separated ids)\n\n" +
                    "Returns the status of the refill request.",
                false
            ),
            Triple(
                "cancel — Cancel order",
                "Parameters: key, action=cancel, orders " +
                    "(comma-separated ids)\n\n" +
                    "Cancels orders that support cancellation.",
                false
            )
        )
        actions.forEach { (title, body, open) ->
            col.addView(expandable(host, title, body, open))
        }

        val example = Ui.card(host)
        example.addView(Ui.text(host, "Example", 16f, true))
        example.addView(Ui.spacer(host, 10))
        example.addView(Ui.label(host, "Request"))
        example.addView(
            codeBlock(
                host,
                "POST https://smmten.com/api/v2\n" +
                    "key=YOUR_API_KEY\n" +
                    "action=add\n" +
                    "service=1553\n" +
                    "link=https://facebook.com/yourpage\n" +
                    "quantity=1000"
            )
        )
        example.addView(Ui.label(host, "Response"))
        example.addView(codeBlock(host, "{ \"order\": 90210 }"))
        example.addView(Ui.label(host, "Status response"))
        example.addView(
            codeBlock(
                host,
                "{\n" +
                    "  \"charge\": \"0.12\",\n" +
                    "  \"start_count\": \"12400\",\n" +
                    "  \"status\": \"In progress\",\n" +
                    "  \"remains\": \"320\",\n" +
                    "  \"currency\": \"USD\"\n" +
                    "}"
            )
        )
        col.addView(example)
        return scroll
    }

    // ---------------- Blog ----------------

    fun blog(host: MainActivity): View {
        val (scroll, col) = page(host, "Blog")
        val body = Ui.column(host)
        body.addView(Ui.muted(host, "Loading posts…"))
        col.addView(body)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, "/blog") },
            { pageData ->
                host.setLoading(false)
                body.removeAllViews()
                val posts = Html.links(pageData.html)
                    .filter { (href, title) ->
                        href.contains("/blog/") &&
                            !href.endsWith("/blog/") &&
                            title.length > 3 &&
                            title.lowercase() !in chromeLines
                    }
                    .distinctBy { it.first }
                if (posts.isEmpty()) {
                    val card = Ui.card(host)
                    val excerpt = cleanedText(pageData.html, 3000)
                    card.addView(
                        Ui.text(
                            host,
                            excerpt.ifBlank { "No blog posts yet." },
                            14f
                        )
                    )
                    body.addView(card)
                } else {
                    posts.forEach { (href, title) ->
                        val card = Ui.card(host)
                        card.isClickable = true
                        card.setOnClickListener {
                            host.navigate("blogpost", Panel.abs(href))
                        }
                        val row = Ui.row(host)
                        row.addView(Ui.text(host, title, 15.5f, true).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                            )
                        })
                        row.addView(Ui.icon(host, R.drawable.ic_chevron, Ui.muted, 20))
                        card.addView(row)
                        body.addView(card)
                    }
                }
            }
        )
        return scroll
    }

    fun blogPost(host: MainActivity, url: String): View {
        val (scroll, col) = page(host, "")
        val body = Ui.column(host)
        body.addView(Ui.muted(host, "Loading post…"))
        col.addView(body)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, url) },
            { pageData ->
                host.setLoading(false)
                body.removeAllViews()
                val html = pageData.html
                val title = Regex("""(?is)<h1[^>]*>(.*?)</h1>""")
                    .find(html)?.let { Html.oneLine(it.groupValues[1]) }
                    ?: Regex("""(?is)<title[^>]*>(.*?)</title>""")
                        .find(html)?.let { Html.oneLine(it.groupValues[1]) }
                    ?: "Blog"
                val ogImage = Regex(
                    """(?is)<meta[^>]+property="og:image"[^>]+content="([^"]+)""""
                ).find(html)?.groupValues?.get(1)
                    ?: Regex(
                        """(?is)<meta[^>]+content="([^"]+)"[^>]+property="og:image""""
                    ).find(html)?.groupValues?.get(1)
                val card = Ui.card(host)
                if (!ogImage.isNullOrBlank() && ogImage.startsWith("https://")) {
                    val img = ImageView(host).apply {
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 190)
                        )
                    }
                    Ui.loadImage(host, ogImage, img)
                    card.addView(img)
                    card.addView(Ui.spacer(host, 14))
                }
                card.addView(Ui.text(host, title, 20f, true))
                card.addView(Ui.spacer(host, 12))
                val text = cleanedText(html)
                    .lines()
                    .filter { it != title }
                    .joinToString("\n")
                card.addView(
                    Ui.text(
                        host,
                        text.ifBlank { "Could not load this post." },
                        14.5f
                    )
                )
                body.addView(card)
            }
        )
        return scroll
    }

    // ---------------- FAQ ----------------

    fun faq(host: MainActivity): View {
        val (scroll, col) = page(host, "FAQ")
        val body = Ui.column(host)
        body.addView(Ui.muted(host, "Loading…"))
        col.addView(body)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, "/faq") },
            { pageData ->
                host.setLoading(false)
                body.removeAllViews()
                val html = pageData.html
                // Headings + following text as Q/A pairs, best effort.
                // External site links from the generic panel FAQ are
                // never copied: answers are plain cleaned text only.
                val headingRegex = Regex("""(?is)<h[234][^>]*>(.*?)</h[234]>""")
                val headings = headingRegex.findAll(html).toList()
                val pairs = mutableListOf<Pair<String, String>>()
                headings.forEachIndexed { i, m ->
                    val question = Html.oneLine(m.groupValues[1])
                    if (question.length !in 6..180) return@forEachIndexed
                    if (question.lowercase() in chromeLines) return@forEachIndexed
                    if (question.contains("frequently asked", true)) return@forEachIndexed
                    val from = m.range.last + 1
                    val to = headings.getOrNull(i + 1)?.range?.first ?: html.length
                    val answer = Html.text(html.substring(from, to))
                        .lines()
                        .filter { it.length > 1 }
                        .filterNot { it.startsWith("http") }
                        .joinToString("\n")
                        .take(1500)
                        .trim()
                    if (answer.length > 10) pairs.add(question to answer)
                }
                if (pairs.isNotEmpty()) {
                    pairs.take(40).forEachIndexed { i, (q, a) ->
                        body.addView(expandable(host, q, a, i == 0))
                    }
                } else {
                    val fallback = listOf(
                        "What does Partial mean?" to
                            "The order delivered part of the quantity and the " +
                                "undelivered part was refunded to your balance.",
                        "What is drip-feed?" to
                            "Drip-feed splits one order into smaller runs over time. " +
                                "Set Runs and Interval when ordering a drip-feed service.",
                        "How do I use Mass Order?" to
                            "One order per line in this format:\n" +
                                "service_id|link|quantity\n" +
                                "Example: 1553|https://facebook.com/yourpage|1000",
                        "What are mentions orders?" to
                            "Mentions services deliver to a list of usernames or " +
                                "hashtags you provide, one per line.",
                        "Can I cancel or refill an order?" to
                            "Orders with cancel support can be canceled from My Orders. " +
                                "Refill-enabled services can request a refill there too. " +
                                "No Refill services have no guarantee and may drop during " +
                                "the order or shortly after completion."
                    )
                    fallback.forEachIndexed { i, (q, a) ->
                        body.addView(expandable(host, q, a, i == 0))
                    }
                    val excerpt = cleanedText(html, 3000)
                    if (excerpt.isNotBlank()) {
                        val card = Ui.card(host)
                        card.addView(Ui.text(host, "More from the FAQ page", 15f, true))
                        card.addView(Ui.spacer(host, 8))
                        card.addView(Ui.muted(host, excerpt, 13f))
                        body.addView(card)
                    }
                }
            }
        )
        return scroll
    }

    // ---------------- Terms ----------------

    fun terms(host: MainActivity): View {
        val (scroll, col) = page(host, "Terms & Rules")

        val rules = Ui.card(host)
        rules.addView(Ui.text(host, "SMM TEN Rules", 16f, true))
        rules.addView(Ui.spacer(host, 8))
        rules.addView(
            Ui.text(
                host,
                "• Deposited balance normally cannot be withdrawn. In " +
                    "exceptional cases a withdrawal carries a 20% service charge.\n\n" +
                    "• No Refill services have no guarantee and may drop during " +
                    "the order or shortly after completion.\n\n" +
                    "• Make sure your link is public before ordering. Private " +
                    "or wrong links cannot be refunded once delivery starts.",
                14f
            )
        )
        col.addView(rules)

        val body = Ui.column(host)
        body.addView(Ui.muted(host, "Loading terms…"))
        col.addView(body)

        host.setLoading(true)
        Net.run(
            {
                var pageData = Panel.fetchPage(host, "/terms")
                if (cleanedText(pageData.html, 400).length < 100) {
                    val alt = Panel.fetchPage(host, "/terms-of-service")
                    if (cleanedText(alt.html, 400).length >
                        cleanedText(pageData.html, 400).length
                    ) {
                        pageData = alt
                    }
                }
                pageData
            },
            { pageData ->
                host.setLoading(false)
                body.removeAllViews()
                val card = Ui.card(host)
                val text = cleanedText(pageData.html)
                card.addView(
                    Ui.text(
                        host,
                        text.ifBlank { "Terms could not be loaded. Please check your connection." },
                        14f
                    )
                )
                body.addView(card)
            }
        )
        return scroll
    }

    // ---------------- Notifications ----------------

    fun notifications(host: MainActivity): View {
        val (scroll, col) = page(host, "Notifications")

        PushService.markAllRead(host)
        host.refreshShell()

        val clearBtn = Ui.outlineButton(host, "Clear All", Ui.red) {}
        col.addView(clearBtn)
        col.addView(Ui.spacer(host, 12))

        val body = Ui.column(host)
        body.addView(Ui.muted(host, "Loading…"))
        col.addView(body)

        data class Item(
            val id: String, val title: String, val text: String,
            val imageUrl: String, val linkUrl: String, val time: String
        )

        var cleared = false

        fun render(items: List<Item>) {
            body.removeAllViews()
            if (items.isEmpty()) {
                val card = Ui.card(host)
                card.addView(Ui.muted(host, "No notifications yet."))
                body.addView(card)
                return
            }
            items.forEach { item ->
                val card = Ui.card(host)
                if (item.linkUrl.startsWith("https://")) {
                    card.isClickable = true
                    card.setOnClickListener { host.openTab(item.linkUrl) }
                }
                val row = Ui.row(host)
                if (item.imageUrl.startsWith("https://")) {
                    val img = ImageView(host).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = Ui.rounded(Ui.chipBg, 12f, Ui.line)
                        layoutParams = LinearLayout.LayoutParams(
                            Ui.dp(host, 56), Ui.dp(host, 56)
                        )
                    }
                    Ui.loadImage(host, item.imageUrl, img)
                    row.addView(img)
                    row.addView(Ui.hSpacer(host, 12))
                } else {
                    row.addView(Ui.avatar(host, item.title.ifBlank { "S" }, 44))
                    row.addView(Ui.hSpacer(host, 12))
                }
                val texts = Ui.column(host).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    )
                    addView(Ui.text(host, item.title.ifBlank { "SMM TEN" }, 15f, true))
                    if (item.text.isNotBlank()) {
                        addView(Ui.spacer(host, 3))
                        addView(Ui.muted(host, item.text, 13f))
                    }
                    if (item.time.isNotBlank()) {
                        addView(Ui.spacer(host, 5))
                        addView(Ui.muted(host, item.time, 11.5f))
                    }
                }
                row.addView(texts)
                card.addView(row)
                body.addView(card)
            }
        }

        fun localItems(): List<Item> {
            val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
            return PushService.loadInbox(host).map { p ->
                Item(
                    id = p.id,
                    title = p.title,
                    text = p.body,
                    imageUrl = p.imageUrl,
                    linkUrl = p.url,
                    time = if (p.time > 0) fmt.format(Date(p.time)) else ""
                )
            }
        }

        render(localItems())

        clearBtn.setOnClickListener {
            cleared = true
            PushService.clearInbox(host)
            host.refreshShell()
            render(emptyList())
            host.toast("Notifications cleared")
        }

        host.setLoading(true)
        Net.run(
            { Manager.fetchInbox(host) },
            { remote ->
                host.setLoading(false)
                if (cleared) return@run
                val merged = mutableListOf<Item>()
                val seen = mutableSetOf<String>()
                fun add(item: Item) {
                    val key = item.id.ifBlank { item.title + "|" + item.text }
                    if (seen.add(key)) merged.add(item)
                }
                localItems().forEach { add(it) }
                remote.forEach { r ->
                    add(
                        Item(
                            id = r.id,
                            title = r.title,
                            text = r.body,
                            imageUrl = r.imageUrl,
                            linkUrl = r.linkUrl,
                            time = r.sentAt
                        )
                    )
                }
                render(merged)
            }
        )
        return scroll
    }

    // ---------------- Static pages ----------------

    fun staticPage(host: MainActivity, path: String, title: String): View {
        val (scroll, col) = page(host, title)

        if (path.contains("contact", true)) {
            val contactCard = Ui.card(host)
            contactCard.addView(Ui.text(host, "Contact SMM TEN", 16f, true))
            contactCard.addView(Ui.spacer(host, 10))
            val email = Manager.config.supportEmail
            if (email.isNotBlank()) {
                contactCard.addView(Ui.muted(host, "Support Email", 11.5f))
                contactCard.addView(Ui.text(host, email, 15f, true, Ui.pink))
                contactCard.addView(Ui.spacer(host, 12))
                contactCard.addView(Ui.gradientButton(host, "Email Support") {
                    host.openTab("mailto:$email")
                })
                contactCard.addView(Ui.spacer(host, 10))
            }
            val telegram = Manager.config.telegram
            val whatsapp = Manager.config.whatsapp
            if (telegram.startsWith("https://")) {
                contactCard.addView(Ui.outlineButton(host, "Telegram", Ui.blue) {
                    host.openTab(telegram)
                })
                contactCard.addView(Ui.spacer(host, 10))
            }
            if (whatsapp.startsWith("https://")) {
                contactCard.addView(Ui.outlineButton(host, "WhatsApp", Ui.whatsapp) {
                    host.openTab(whatsapp)
                })
                contactCard.addView(Ui.spacer(host, 10))
            }
            contactCard.addView(Ui.outlineButton(host, "Open a Ticket", Ui.pink) {
                host.navigate("tickets")
            })
            col.addView(contactCard)
        }

        val body = Ui.column(host)
        body.addView(Ui.muted(host, "Loading…"))
        col.addView(body)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, path) },
            { pageData ->
                host.setLoading(false)
                body.removeAllViews()
                val card = Ui.card(host)
                val text = cleanedText(pageData.html)
                card.addView(
                    Ui.text(
                        host,
                        text.ifBlank { "This page could not be loaded. Please check your connection." },
                        14.5f
                    )
                )
                body.addView(card)
            }
        )
        return scroll
    }
}
