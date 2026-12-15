package com.smmten.app

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.io.File

/**
 * Support screens: Tickets list + new ticket, ticket thread with
 * reply, and Account (user infos, 2FA, password, API key,
 * language/timezone, share/support/update).
 *
 * Attachment picking uses the assumed host hook:
 *   host.pickImage { file: File? -> ... }
 * which the parent implements in MainActivity before compile.
 * All network work runs off the main thread via Net.run / Net.bg.
 */
object ScreensSupport {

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

    private fun copyText(host: MainActivity, label: String, value: String) {
        val cm = host.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        host.toast("Copied")
    }

    private fun sectionHeader(host: MainActivity, tile: String, title: String): LinearLayout {
        val row = Ui.row(host)
        row.addView(TextView(host).apply {
            text = tile
            setTextColor(Ui.pink)
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = Ui.rounded(Ui.chipBg, 12f, Ui.line)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(host, 44), Ui.dp(host, 44))
        })
        row.addView(Ui.hSpacer(host, 12))
        row.addView(Ui.text(host, title, 17f, true))
        return row
    }

    private fun statCard(host: MainActivity, label: String, value: String): LinearLayout =
        Ui.column(host, 12).apply {
            background = Ui.card.let { Ui.rounded(it, 14f, Ui.line) }
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            gravity = Gravity.CENTER_HORIZONTAL
            addView(Ui.text(host, value.ifBlank { "—" }, 18f, true).apply {
                gravity = Gravity.CENTER
            })
            addView(Ui.muted(host, label, 11.5f).apply { gravity = Gravity.CENTER })
        }

    /** Options of the <select> whose name/id contains [needle]. */
    private fun selectByName(html: String, needle: String): List<Html.Option> {
        val selects = Regex("""(?is)<select([^>]*)>(.*?)</select>""").findAll(html)
        for (m in selects) {
            val attrs = m.groupValues[1].lowercase()
            if (attrs.contains(needle.lowercase())) {
                return Html.optionsIn(m.groupValues[2])
                    .filter { it.label.isNotBlank() }
            }
        }
        return emptyList()
    }

    private fun setSpinner(host: MainActivity, spinner: Spinner, labels: List<String>) {
        spinner.adapter = ArrayAdapter(
            host, android.R.layout.simple_spinner_dropdown_item,
            labels.ifEmpty { listOf("—") }
        )
    }

    private fun attachRow(
        host: MainActivity, onPicked: (File?) -> Unit
    ): LinearLayout {
        val label = Ui.text(host, "Attach screenshot (optional)", 13.5f, true, Ui.pink)
        val row = Ui.row(host).apply {
            background = Ui.rounded(Ui.inputBg, 14f, Ui.line)
            setPadding(Ui.dp(host, 14), Ui.dp(host, 11), Ui.dp(host, 14), Ui.dp(host, 11))
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(Ui.icon(host, R.drawable.ic_attach, Ui.pink, 20))
            addView(Ui.hSpacer(host, 10))
            addView(label)
            setOnClickListener {
                host.pickImage { file ->
                    label.text = if (file != null) {
                        "Attached: ${file.name}"
                    } else {
                        "Attach screenshot (optional)"
                    }
                    onPicked(file)
                }
            }
        }
        return row
    }

    // ---------------- Tickets ----------------

    fun tickets(host: MainActivity): View {
        val (scroll, col) = page(host, "Tickets")

        var allTickets: List<Panel.Ticket> = emptyList()
        var filter = "All"
        var searchQuery = ""
        var categories: List<Html.Option> = emptyList()
        var subcategories: List<Html.Option> = emptyList()
        var attachment: File? = null

        // Header stats
        val statsRow = Ui.row(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(host, 12) }
        }
        val totalStat = statCard(host, "Total", "—")
        val openStat = statCard(host, "Open / Answered", "—")
        val closedStat = statCard(host, "Closed", "—")
        statsRow.addView(totalStat)
        statsRow.addView(Ui.hSpacer(host, 8))
        statsRow.addView(openStat)
        statsRow.addView(Ui.hSpacer(host, 8))
        statsRow.addView(closedStat)
        col.addView(statsRow)

        val agentsLine = Ui.muted(host, "", 12.5f).apply { visibility = View.GONE }
        col.addView(agentsLine)
        col.addView(Ui.spacer(host, 4))

        // Search
        val searchInput = Ui.input(host, "Search ticket ID / subject…")
        col.addView(searchInput)
        col.addView(Ui.spacer(host, 10))

        // Filter chips
        val chipsHolder = Ui.column(host)
        col.addView(chipsHolder)

        // Ticket list
        val listBody = Ui.column(host)
        listBody.addView(Ui.muted(host, "Loading tickets…"))
        col.addView(listBody)

        fun statValue(card: LinearLayout): TextView = card.getChildAt(0) as TextView

        fun renderList() {
            listBody.removeAllViews()
            val visible = allTickets.filter { t ->
                val statusOk = when (filter) {
                    "Answered" -> t.status.contains("answered", true)
                    "Pending" -> t.status.contains("pending", true) ||
                        t.status.contains("open", true)
                    "Closed" -> t.status.contains("closed", true)
                    else -> true
                }
                val searchOk = searchQuery.isBlank() ||
                    t.id.contains(searchQuery, true) ||
                    t.subject.contains(searchQuery, true)
                statusOk && searchOk
            }
            if (visible.isEmpty()) {
                val empty = Ui.card(host)
                empty.addView(
                    Ui.muted(host, "No tickets found. Create a new ticket below if you need help.")
                )
                listBody.addView(empty)
                return
            }
            visible.forEach { t ->
                val card = Ui.card(host)
                card.isClickable = true
                card.setOnClickListener { host.navigate("ticket", t.id) }
                val top = Ui.row(host)
                top.addView(Ui.text(host, "#${t.id}", 13f, true, Ui.muted).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    )
                })
                if (t.status.isNotBlank()) {
                    top.addView(Ui.badge(host, t.status, Ui.statusColor(t.status)))
                }
                card.addView(top)
                card.addView(Ui.spacer(host, 6))
                card.addView(
                    Ui.text(
                        host,
                        t.subject.ifBlank { "Ticket #${t.id}" },
                        15f, true
                    )
                )
                if (t.date.isNotBlank() && t.date != t.subject) {
                    card.addView(Ui.spacer(host, 4))
                    card.addView(Ui.muted(host, t.date, 12f))
                }
                listBody.addView(card)
            }
        }

        fun renderChips() {
            chipsHolder.removeAllViews()
            val chips = listOf("All", "Answered", "Pending", "Closed").map { name ->
                Ui.chip(host, name, filter == name) {
                    filter = name
                    renderChips()
                    renderList()
                }
            }
            chipsHolder.addView(Ui.chipRow(host, chips))
        }
        renderChips()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString()?.trim() ?: ""
                renderList()
            }
        })

        // New Ticket card
        val newCard = Ui.card(host)
        newCard.addView(sectionHeader(host, "T", "New Ticket"))
        val categorySpinner = Ui.spinner(host, listOf("Loading…"))
        val subcategorySpinner = Ui.spinner(host, listOf("—"))
        val subcategoryLabel = Ui.label(host, "Subcategory")
        newCard.addView(Ui.label(host, "Category"))
        newCard.addView(categorySpinner)
        newCard.addView(subcategoryLabel)
        newCard.addView(subcategorySpinner)

        fun refreshSubcategories() {
            val catValue = categories.getOrNull(categorySpinner.selectedItemPosition)?.value ?: ""
            val filtered = subcategories.filter { opt ->
                // Keep options tied to this category when the page marks them,
                // otherwise show all subcategories.
                val attrs = opt.attrs
                !attrs.contains("data-category") || attrs.contains(catValue)
            }
            val show = filtered.ifEmpty { subcategories }
            setSpinner(host, subcategorySpinner, show.map { it.label })
            subcategorySpinner.tag = show
            val visible = show.isNotEmpty()
            subcategorySpinner.visibility = if (visible) View.VISIBLE else View.GONE
            subcategoryLabel.visibility = if (visible) View.VISIBLE else View.GONE
        }
        categorySpinner.onItemSelectedListener =
            object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?, view: View?,
                    position: Int, id: Long
                ) = refreshSubcategories()

                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            }

        newCard.addView(Ui.label(host, "Message"))
        val messageInput = Ui.input(
            host, "Describe your issue…", multiline = true
        ).apply { filters = arrayOf(InputFilter.LengthFilter(1000)) }
        newCard.addView(messageInput)
        val counter = Ui.muted(host, "0 / 1000", 11.5f).apply {
            gravity = Gravity.END
        }
        newCard.addView(counter)
        messageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                counter.text = "${s?.length ?: 0} / 1000"
            }
        })
        newCard.addView(Ui.spacer(host, 10))
        newCard.addView(attachRow(host) { file -> attachment = file })
        newCard.addView(Ui.spacer(host, 14))
        newCard.addView(Ui.gradientButton(host, "Create Ticket") {
            val message = messageInput.text.toString().trim()
            if (message.isBlank()) {
                host.toast("Please write a message")
                return@gradientButton
            }
            val category = categories
                .getOrNull(categorySpinner.selectedItemPosition)?.value ?: ""
            @Suppress("UNCHECKED_CAST")
            val subs = subcategorySpinner.tag as? List<Html.Option> ?: subcategories
            val subcategory = subs
                .getOrNull(subcategorySpinner.selectedItemPosition)?.value ?: ""
            host.setLoading(true)
            Net.run(
                { Panel.createTicket(host, category, subcategory, message, attachment) },
                { (ok, msg) ->
                    host.setLoading(false)
                    host.toast(msg)
                    if (ok) host.navigate("tickets", replace = true)
                }
            )
        })
        col.addView(newCard)

        host.setLoading(true)
        Net.run(
            { Panel.fetchTickets(host) },
            { (loaded, pageData) ->
                host.setLoading(false)
                if (pageData.loggedOut) {
                    host.toast("Session expired. Please sign in again.")
                    host.navigate("login", replace = true)
                    return@run
                }
                allTickets = loaded
                val text = pageData.text()
                fun statFromPage(vararg labels: String): String? {
                    for (label in labels) {
                        val v = Regex(
                            "(?i)" + Regex.escape(label) + "[^0-9]{0,15}([0-9][0-9,]*)"
                        ).find(text)?.groupValues?.get(1)
                        if (v != null) return v
                    }
                    return null
                }
                statValue(totalStat).text =
                    statFromPage("Total Tickets", "Total") ?: allTickets.size.toString()
                statValue(openStat).text = statFromPage("Answered", "Open")
                    ?: allTickets.count {
                        it.status.contains("answered", true) ||
                            it.status.contains("open", true) ||
                            it.status.contains("pending", true)
                    }.toString()
                statValue(closedStat).text = statFromPage("Closed")
                    ?: allTickets.count { it.status.contains("closed", true) }.toString()
                // Agents online / estimated response line
                val agentLine = text.lines().firstOrNull {
                    it.contains("agent", true) && it.contains("online", true) ||
                        it.contains("response time", true) ||
                        it.contains("estimated response", true)
                }
                if (!agentLine.isNullOrBlank() && agentLine.length < 160) {
                    agentsLine.text = agentLine
                    agentsLine.visibility = View.VISIBLE
                }
                // Category / subcategory options from the page form
                categories = selectByName(pageData.html, "category")
                    .filter { !it.label.contains("sub", true) }
                    .ifEmpty {
                        listOf("Order", "Payment", "Account", "Service", "Other")
                            .map { Html.Option(it, it, "") }
                    }
                subcategories = selectByName(pageData.html, "subcategory")
                setSpinner(host, categorySpinner, categories.map { it.label })
                refreshSubcategories()
                renderList()
            }
        )
        return scroll
    }

    // ---------------- Ticket thread ----------------

    fun ticketThread(host: MainActivity, id: String): View {
        val (scroll, col) = page(host, "Ticket #$id")
        var attachment: File? = null

        val headerCard = Ui.card(host)
        val headerTitle = Ui.text(host, "Ticket #$id", 17f, true)
        val headerStatus = Ui.badge(host, "Loading…", Ui.purple2)
        val headerRow = Ui.row(host)
        headerRow.addView(headerTitle.apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        headerRow.addView(headerStatus)
        headerCard.addView(headerRow)
        col.addView(headerCard)

        val messagesBody = Ui.column(host)
        messagesBody.addView(Ui.muted(host, "Loading messages…"))
        col.addView(messagesBody)

        val replyCard = Ui.card(host).apply { visibility = View.GONE }
        replyCard.addView(sectionHeader(host, "R", "Reply"))
        replyCard.addView(Ui.spacer(host, 6))
        val replyInput = Ui.input(host, "Write your reply…", multiline = true)
        replyCard.addView(replyInput)
        replyCard.addView(Ui.spacer(host, 10))
        replyCard.addView(attachRow(host) { file -> attachment = file })
        replyCard.addView(Ui.spacer(host, 14))
        replyCard.addView(Ui.gradientButton(host, "Send Reply") {
            val message = replyInput.text.toString().trim()
            if (message.isBlank()) {
                host.toast("Please write a reply")
                return@gradientButton
            }
            host.setLoading(true)
            Net.run(
                { Panel.replyTicket(host, id, message, attachment) },
                { (ok, msg) ->
                    host.setLoading(false)
                    host.toast(msg)
                    if (ok) host.navigate("ticket", id, replace = true)
                }
            )
        })
        col.addView(replyCard)

        val closedNote = Ui.card(host).apply { visibility = View.GONE }
        closedNote.addView(
            Ui.muted(host, "This ticket is closed. Create a new ticket if you need more help.")
        )
        closedNote.addView(Ui.spacer(host, 10))
        closedNote.addView(Ui.gradientButton(host, "New Ticket") {
            host.navigate("tickets")
        })
        col.addView(closedNote)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, "/tickets/$id") },
            { pageData ->
                host.setLoading(false)
                if (pageData.loggedOut) {
                    host.toast("Session expired. Please sign in again.")
                    host.navigate("login", replace = true)
                    return@run
                }
                val html = pageData.html
                val text = pageData.text()
                val status = when {
                    text.contains("closed", true) &&
                        Regex("""(?i)status[^a-z]{0,10}closed""").containsMatchIn(text) ->
                        "Closed"
                    text.contains("answered", true) -> "Answered"
                    text.contains("pending", true) -> "Pending"
                    else -> "Open"
                }
                headerStatus.text = status
                headerStatus.setTextColor(Ui.statusColor(status))
                val isClosed = status == "Closed"
                replyCard.visibility = if (isClosed) View.GONE else View.VISIBLE
                closedNote.visibility = if (isClosed) View.VISIBLE else View.GONE

                // Message blocks from chat/message divs, best effort
                val blocks = Regex(
                    """(?is)<div[^>]*class="[^"]*(?:message|chat|ticket-reply|reply-body|msg)[^"]*"[^>]*>(.*?)</div>"""
                ).findAll(html)
                    .map { Html.text(it.groupValues[1]) }
                    .filter { it.length > 2 }
                    .distinct()
                    .toList()
                messagesBody.removeAllViews()
                if (blocks.isNotEmpty()) {
                    blocks.forEach { block ->
                        val fromSupport = block.contains("support", true) ||
                            block.contains("admin", true) ||
                            block.contains("agent", true) ||
                            block.contains("SMM TEN", true)
                        val bubble = Ui.column(host, 14).apply {
                            background = if (fromSupport) {
                                Ui.rounded(Ui.card, 16f, Ui.line)
                            } else {
                                Ui.rounded(
                                    Color.argb(30, 247, 37, 94), 16f, Ui.pink
                                )
                            }
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = Ui.dp(host, 10)
                                if (fromSupport) rightMargin = Ui.dp(host, 36)
                                else leftMargin = Ui.dp(host, 36)
                            }
                            addView(
                                Ui.text(
                                    host,
                                    if (fromSupport) "Support" else Panel.user.username
                                        .ifBlank { "You" },
                                    12f, true,
                                    if (fromSupport) Ui.green else Ui.pink
                                )
                            )
                            addView(Ui.spacer(host, 4))
                            addView(Ui.text(host, block, 14f))
                        }
                        messagesBody.addView(bubble)
                    }
                } else {
                    // Fallback: cleaned page text, chrome lines trimmed
                    val chrome = setOf(
                        "dashboard", "new order", "services", "my orders",
                        "mass order", "add funds", "tickets", "refer & earn",
                        "refill", "refunds", "api", "child panel", "updates",
                        "recently completed", "blog", "faq", "terms & rules",
                        "account", "logout", "smmten", "home"
                    )
                    val cleaned = text.lines()
                        .filter { it.trim().lowercase() !in chrome }
                        .filter { it.length > 1 }
                        .joinToString("\n")
                        .take(6000)
                    val card = Ui.card(host)
                    card.addView(
                        Ui.text(
                            host,
                            cleaned.ifBlank { "No messages found for this ticket." },
                            14f
                        )
                    )
                    messagesBody.addView(card)
                }
            }
        )
        return scroll
    }

    // ---------------- Account ----------------

    fun account(host: MainActivity): View {
        val (scroll, col) = page(host, "Account")
        var twoFactorOn = Panel.user.twoFactorOn
        var apiKey = Panel.user.apiKey
        var keyShown = false
        var languages: List<Html.Option> = emptyList()
        var timezones: List<Html.Option> = emptyList()

        // User Infos
        val userCard = Ui.card(host)
        userCard.addView(sectionHeader(host, "U", "User Infos"))
        val usernameInput = Ui.input(host, "Username").apply {
            isEnabled = false
            setText(Panel.user.username)
        }
        val emailInput = Ui.input(host, "Email address", email = true).apply {
            setText(Panel.user.email)
        }
        userCard.addView(Ui.label(host, "Username"))
        userCard.addView(usernameInput)
        userCard.addView(Ui.label(host, "Email Address"))
        userCard.addView(emailInput)
        userCard.addView(Ui.spacer(host, 14))
        userCard.addView(Ui.gradientButton(host, "Change email") {
            val body = Ui.column(host)
            val newEmail = Ui.input(host, "New email address", email = true).apply {
                setText(emailInput.text.toString())
            }
            val password = Ui.input(host, "Current password", password = true)
            body.addView(Ui.label(host, "New Email Address"))
            body.addView(newEmail)
            body.addView(Ui.label(host, "Password"))
            body.addView(password)
            AlertDialog.Builder(host)
                .setTitle("Change email")
                .setView(ScrollView(host).apply {
                    setPadding(
                        Ui.dp(host, 20), Ui.dp(host, 8),
                        Ui.dp(host, 20), Ui.dp(host, 8)
                    )
                    addView(body)
                })
                .setPositiveButton("Change") { _, _ ->
                    val email = newEmail.text.toString().trim()
                    val pass = password.text.toString()
                    if (!email.contains("@")) {
                        host.toast("Enter a valid email address")
                        return@setPositiveButton
                    }
                    if (pass.isBlank()) {
                        host.toast("Enter your password")
                        return@setPositiveButton
                    }
                    host.setLoading(true)
                    Net.run(
                        { Panel.changeEmail(host, email, pass) },
                        { (ok, msg) ->
                            host.setLoading(false)
                            host.toast(msg)
                            if (ok) emailInput.setText(email)
                        }
                    )
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        col.addView(userCard)

        // Two-factor Authentication
        val twoFaCard = Ui.card(host)
        twoFaCard.addView(sectionHeader(host, "@", "Two-factor Authentication"))
        twoFaCard.addView(Ui.spacer(host, 8))
        val twoFaStatus = Ui.muted(host, "", 13.5f)
        twoFaCard.addView(twoFaStatus)
        twoFaCard.addView(Ui.spacer(host, 12))
        lateinit var twoFaBtn: TextView
        fun refresh2fa() {
            twoFaStatus.text = if (twoFactorOn) {
                "Two-factor authentication is enabled. A code is emailed to you when you sign in."
            } else {
                "Enable 2FA to add an extra layer of protection to your account."
            }
            twoFaBtn.text = if (twoFactorOn) "Disable 2FA" else "Enable 2FA"
        }
        twoFaBtn = Ui.gradientButton(host, "Enable 2FA") {
            val enable = !twoFactorOn
            host.setLoading(true)
            Net.run(
                { Panel.toggle2fa(host, enable) },
                { (ok, msg) ->
                    host.setLoading(false)
                    if (!ok) {
                        host.toast(msg)
                        return@run
                    }
                    host.toast(msg.ifBlank { "OTP sent to your email" })
                    val body = Ui.column(host)
                    val otpInput = Ui.input(host, "Enter OTP code", number = true)
                    body.addView(
                        Ui.muted(host, "Enter the code sent to your email to confirm.")
                    )
                    body.addView(Ui.spacer(host, 10))
                    body.addView(otpInput)
                    AlertDialog.Builder(host)
                        .setTitle(if (enable) "Enable 2FA" else "Disable 2FA")
                        .setView(ScrollView(host).apply {
                            setPadding(
                                Ui.dp(host, 20), Ui.dp(host, 8),
                                Ui.dp(host, 20), Ui.dp(host, 8)
                            )
                            addView(body)
                        })
                        .setPositiveButton("Confirm") { _, _ ->
                            val otp = otpInput.text.toString().trim()
                            if (otp.isBlank()) {
                                host.toast("Enter the OTP code")
                                return@setPositiveButton
                            }
                            host.setLoading(true)
                            Net.run(
                                { Panel.confirm2faToggle(host, otp, enable) },
                                { (done, doneMsg) ->
                                    host.setLoading(false)
                                    host.toast(doneMsg)
                                    if (done) {
                                        twoFactorOn = enable
                                        refresh2fa()
                                    }
                                }
                            )
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            )
        }
        twoFaCard.addView(twoFaBtn)
        refresh2fa()
        col.addView(twoFaCard)

        // Account Password
        val passCard = Ui.card(host)
        passCard.addView(sectionHeader(host, "@", "Account Password"))
        val currentPass = Ui.input(host, "Current password", password = true)
        val newPass = Ui.input(host, "New password", password = true)
        val confirmPass = Ui.input(host, "Confirm new password", password = true)
        passCard.addView(Ui.label(host, "Current Password"))
        passCard.addView(currentPass)
        passCard.addView(Ui.label(host, "New Password"))
        passCard.addView(newPass)
        passCard.addView(Ui.label(host, "Confirm Password"))
        passCard.addView(confirmPass)
        passCard.addView(Ui.spacer(host, 14))
        passCard.addView(Ui.gradientButton(host, "Change Password") {
            val current = currentPass.text.toString()
            val next = newPass.text.toString()
            val confirm = confirmPass.text.toString()
            when {
                current.isBlank() -> host.toast("Enter your current password")
                next.length < 6 -> host.toast("New password must be at least 6 characters")
                next != confirm -> host.toast("Passwords do not match")
                else -> {
                    host.setLoading(true)
                    Net.run(
                        { Panel.changePassword(host, current, next) },
                        { (ok, msg) ->
                            host.setLoading(false)
                            host.toast(msg)
                            if (ok) {
                                currentPass.setText("")
                                newPass.setText("")
                                confirmPass.setText("")
                            }
                        }
                    )
                }
            }
        })
        col.addView(passCard)

        // API Key
        val apiCard = Ui.card(host)
        apiCard.addView(sectionHeader(host, "K", "API Key"))
        apiCard.addView(Ui.spacer(host, 8))
        apiCard.addView(
            Ui.muted(host, "Use this key with the API v2 endpoint. Keep it secret.")
        )
        apiCard.addView(Ui.spacer(host, 10))
        val keyInput = Ui.input(host, "API key").apply { isEnabled = false }
        fun refreshKey() {
            keyInput.setText(
                when {
                    apiKey.isBlank() -> "Loading…"
                    keyShown -> apiKey
                    else -> "••••••••••••" + apiKey.takeLast(4)
                }
            )
        }
        refreshKey()
        apiCard.addView(keyInput)
        apiCard.addView(Ui.spacer(host, 10))
        val keyBtns = Ui.row(host)
        lateinit var showBtn: TextView
        showBtn = Ui.outlineButton(host, "Show", Ui.purple2) {
            keyShown = !keyShown
            showBtn.text = if (keyShown) "Hide" else "Show"
            refreshKey()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        keyBtns.addView(showBtn)
        keyBtns.addView(Ui.hSpacer(host, 10))
        keyBtns.addView(Ui.outlineButton(host, "Copy", Ui.pink) {
            if (apiKey.isNotBlank()) copyText(host, "API key", apiKey)
            else host.toast("API key is still loading")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        apiCard.addView(keyBtns)
        apiCard.addView(Ui.spacer(host, 10))
        apiCard.addView(Ui.outlineButton(host, "Generate New API Key", Ui.red) {
            host.confirm(
                "Generate New API Key",
                "Your old API key will stop working immediately. " +
                    "Any script using it must be updated with the new key.",
                "Generate"
            ) {
                host.setLoading(true)
                Net.run(
                    { Panel.regenerateApiKey(host) },
                    { newKey ->
                        host.setLoading(false)
                        if (newKey.isNotBlank()) {
                            apiKey = newKey
                            keyShown = true
                            showBtn.text = "Hide"
                            refreshKey()
                            host.toast("New API key generated")
                        } else {
                            host.toast("Could not generate a new key")
                        }
                    }
                )
            }
        })
        col.addView(apiCard)

        // Language / Timezone
        val prefCard = Ui.card(host)
        prefCard.addView(sectionHeader(host, "L", "Language & Timezone"))
        val languageSpinner = Ui.spinner(host, listOf("Loading…"))
        val timezoneSpinner = Ui.spinner(host, listOf("Loading…"))
        prefCard.addView(Ui.label(host, "Language"))
        prefCard.addView(languageSpinner)
        prefCard.addView(Ui.spacer(host, 10))
        prefCard.addView(Ui.gradientButton(host, "Save Language") {
            val value = languages
                .getOrNull(languageSpinner.selectedItemPosition)?.value ?: ""
            if (value.isBlank()) {
                host.toast("Language options are still loading")
                return@gradientButton
            }
            host.setLoading(true)
            Net.run(
                { Panel.updateProfileField(host, "language", value) },
                { ok ->
                    host.setLoading(false)
                    host.toast(if (ok) "Language saved" else "Could not save language")
                }
            )
        })
        prefCard.addView(Ui.label(host, "Timezone"))
        prefCard.addView(timezoneSpinner)
        prefCard.addView(Ui.spacer(host, 10))
        prefCard.addView(Ui.gradientButton(host, "Save Timezone") {
            val value = timezones
                .getOrNull(timezoneSpinner.selectedItemPosition)?.value ?: ""
            if (value.isBlank()) {
                host.toast("Timezone options are still loading")
                return@gradientButton
            }
            host.setLoading(true)
            Net.run(
                { Panel.updateProfileField(host, "time_zone", value) },
                { ok ->
                    host.setLoading(false)
                    host.toast(if (ok) "Timezone saved" else "Could not save timezone")
                }
            )
        })
        col.addView(prefCard)

        // Share / Support / Version / Update
        val appCard = Ui.card(host)
        appCard.addView(sectionHeader(host, "S", "SMM TEN App"))
        appCard.addView(Ui.spacer(host, 12))
        appCard.addView(Ui.gradientButton(host, "Share App") { host.shareApp() })
        appCard.addView(Ui.spacer(host, 12))
        val supportEmail = Manager.config.supportEmail
        appCard.addView(Ui.label(host, "Support Email"))
        appCard.addView(
            Ui.text(host, supportEmail.ifBlank { "—" }, 14.5f, true, Ui.pink).apply {
                if (supportEmail.isNotBlank()) {
                    isClickable = true
                    setOnClickListener { copyText(host, "Support email", supportEmail) }
                }
            }
        )
        val version = try {
            host.packageManager.getPackageInfo(host.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
        appCard.addView(Ui.label(host, "App Version"))
        appCard.addView(Ui.text(host, version.ifBlank { "—" }, 14.5f, true))
        appCard.addView(Ui.spacer(host, 14))
        appCard.addView(Ui.outlineButton(host, "Check for Update", Ui.purple2) {
            host.setLoading(true)
            Net.run(
                { Manager.checkUpdate(host) },
                { update ->
                    host.setLoading(false)
                    when {
                        update == null -> host.toast("Could not check for updates")
                        update.available -> host.updateDialog(update)
                        else -> host.toast("You are up to date")
                    }
                }
            )
        })
        col.addView(appCard)

        // Load account data
        host.setLoading(true)
        Net.run(
            { Panel.fetchAccount(host) },
            { info ->
                host.setLoading(false)
                if (info == null) {
                    host.toast("Could not load account. Check your connection.")
                    return@run
                }
                if (info.username.isNotBlank()) usernameInput.setText(info.username)
                if (info.email.isNotBlank()) emailInput.setText(info.email)
                twoFactorOn = info.twoFactorOn
                refresh2fa()
                if (info.apiKey.isNotBlank()) {
                    apiKey = info.apiKey
                    refreshKey()
                }
                languages = info.languages
                timezones = info.timezones
                if (languages.isNotEmpty()) {
                    setSpinner(host, languageSpinner, languages.map { it.label })
                    val sel = languages.indexOfFirst {
                        it.attrs.contains("selected") || it.value == info.language
                    }
                    if (sel >= 0) languageSpinner.setSelection(sel)
                }
                if (timezones.isNotEmpty()) {
                    setSpinner(host, timezoneSpinner, timezones.map { it.label })
                    val sel = timezones.indexOfFirst {
                        it.attrs.contains("selected") || it.value == info.timezone
                    }
                    if (sel >= 0) timezoneSpinner.setSelection(sel)
                }
                host.refreshShell()
            }
        )
        return scroll
    }
}
