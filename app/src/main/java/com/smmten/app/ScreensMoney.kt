package com.smmten.app

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.round

/**
 * Money screens: Add Funds (exact copy of the approved design /
 * website mobile view), Refer & Earn, Child Panel.
 * All network work runs off the main thread via Net.run / Net.bg.
 */
object ScreensMoney {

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

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun fmtTrim(v: Double): String =
        if (v == round(v)) String.format(Locale.US, "%.0f", v) else fmt2(v)

    private fun parseNum(s: String): Double =
        s.replace(",", "").trim().toDoubleOrNull() ?: 0.0

    /** Numbered orange circle + bold heading, as in the design. */
    private fun stepHeader(host: MainActivity, number: String, label: String): LinearLayout {
        val row = Ui.row(host)
        row.addView(TextView(host).apply {
            text = number
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = Ui.circle(Ui.orange)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(host, 30), Ui.dp(host, 30))
        })
        row.addView(Ui.hSpacer(host, 10))
        row.addView(Ui.text(host, label, 17f, true))
        return row
    }

    private fun statCard(host: MainActivity, label: String, value: String): LinearLayout =
        Ui.column(host, 12).apply {
            background = Ui.rounded(Ui.chipBg, 14f, Ui.line)
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            addView(Ui.muted(host, label, 11.5f))
            addView(Ui.spacer(host, 4))
            addView(Ui.text(host, value.ifBlank { "—" }, 16f, true))
        }

    private fun copyText(host: MainActivity, label: String, value: String) {
        val cm = host.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        host.toast("Copied")
    }

    /** Render a parsed HTML table as simple rows inside [into]. */
    private fun renderTable(
        host: MainActivity, into: LinearLayout,
        rows: List<List<String>>, maxRows: Int = 30
    ) {
        if (rows.isEmpty()) {
            into.addView(Ui.muted(host, "No records yet."))
            return
        }
        val header = rows.first()
        rows.drop(1).take(maxRows).forEachIndexed { idx, r ->
            if (idx > 0) into.addView(Ui.divider(host))
            val line = Ui.row(host)
            r.forEachIndexed { i, cell ->
                val cellView = Ui.column(host).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    )
                    if (header.getOrNull(i)?.isNotBlank() == true) {
                        addView(Ui.muted(host, header[i], 10.5f))
                    }
                    addView(Ui.text(host, cell.ifBlank { "—" }, 13f, i == 0))
                }
                line.addView(cellView)
            }
            into.addView(line)
        }
        if (rows.size <= 1) into.addView(Ui.muted(host, "No records yet."))
    }

    // ---------------- Add Funds ----------------

    fun addFunds(host: MainActivity): View {
        val (scroll, col) = page(host, "")

        var methods: List<Panel.PayMethod> = emptyList()
        var selected: Panel.PayMethod? = null
        var rate = 132.65
        var bonusPct: Double? = null
        var videoUrl = "https://www.youtube.com/results?search_query=smmten+deposit"
        var balanceBefore = Panel.user.balance
        var updating = false
        val handler = Handler(Looper.getMainLooper())
        var feeRunnable: Runnable? = null

        val card = Ui.card(host)
        col.addView(card)

        // 1 SELECT METHOD
        card.addView(stepHeader(host, "1", "SELECT METHOD"))
        card.addView(Ui.spacer(host, 12))

        val methodTile = TextView(host).apply {
            text = "b"
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = Ui.rounded(Ui.pink, 10f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(host, 44), Ui.dp(host, 36))
        }
        val methodName = Ui.text(host, "Loading methods…", 16f, true)
        val methodSub = Ui.muted(host, "Instant deposit", 12f)
        val methodTexts = Ui.column(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            setPadding(Ui.dp(host, 12), 0, 0, 0)
            addView(methodName)
            addView(methodSub)
        }
        val methodRow = Ui.row(host).apply {
            background = Ui.rounded(Ui.inputBg, 14f, Ui.pink)
            setPadding(Ui.dp(host, 10), Ui.dp(host, 8), Ui.dp(host, 10), Ui.dp(host, 8))
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(methodTile)
            addView(methodTexts)
            addView(Ui.icon(host, R.drawable.ic_chevron, Ui.muted, 20))
        }
        card.addView(methodRow)

        // 2 QUICK AMOUNT
        card.addView(Ui.spacer(host, 18))
        card.addView(stepHeader(host, "2", "QUICK AMOUNT"))
        card.addView(Ui.spacer(host, 12))

        val bdtInput = Ui.input(host, "0", decimal = true)
        val dollarsInput = Ui.input(host, "0.00", decimal = true)
        val feeBox = Ui.input(host, "0.00", decimal = true).apply {
            isEnabled = false
            setText("0.00")
        }
        val totalBox = Ui.input(host, "0.00", decimal = true).apply {
            isEnabled = false
            setText("0.00")
        }
        val totalYouGet = Ui.text(host, "\$0.00", 24f, true)
        val totalYouGetBdt = Ui.text(host, "0 BDT", 14f, true, Ui.muted)
        val bonusPill = Ui.badge(host, "", Ui.green).apply { visibility = View.GONE }

        fun refreshTotals() {
            val bdt = parseNum(bdtInput.text.toString())
            val dollars = parseNum(dollarsInput.text.toString())
            val bonus = bonusPct ?: 0.0
            val get = dollars * (1.0 + bonus / 100.0)
            totalYouGet.text = "\$" + fmt2(get)
            totalYouGetBdt.text = fmtTrim(bdt) + " BDT"
            if (bonusPct != null) {
                bonusPill.text = "+" + fmtTrim(bonus) + "% bonus"
                bonusPill.visibility = View.VISIBLE
            } else {
                bonusPill.visibility = View.GONE
            }
        }

        fun requestFeeQuote() {
            feeRunnable?.let { handler.removeCallbacks(it) }
            val m = selected ?: run {
                feeBox.setText("0.00")
                totalBox.setText(fmt2(parseNum(bdtInput.text.toString())))
                return
            }
            val amount = fmt2(parseNum(bdtInput.text.toString()))
            val r = Runnable {
                Net.run(
                    { Panel.feeQuote(host, m.id, amount) },
                    { quote ->
                        if (quote != null) {
                            feeBox.setText(quote.first.ifBlank { "0.00" })
                            totalBox.setText(quote.second.ifBlank { amount })
                        } else {
                            feeBox.setText("0.00")
                            totalBox.setText(amount)
                        }
                    }
                )
            }
            feeRunnable = r
            handler.postDelayed(r, 450)
        }

        fun setFromDollars(dollars: Double) {
            updating = true
            dollarsInput.setText(fmt2(dollars))
            bdtInput.setText(fmtTrim(round(dollars * rate * 100) / 100))
            updating = false
            refreshTotals()
            requestFeeQuote()
        }

        fun setFromBdt(bdt: Double) {
            updating = true
            bdtInput.setText(fmtTrim(bdt))
            dollarsInput.setText(fmt2(if (rate > 0) bdt / rate else 0.0))
            updating = false
            refreshTotals()
            requestFeeQuote()
        }

        val quickAmounts = listOf(
            1, 5, 10, 20, 50,
            100, 200, 300, 500, 1000,
            2000, 3000, 5000, 10000, 50000
        )
        quickAmounts.chunked(5).forEach { chunk ->
            val row = Ui.row(host).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Ui.dp(host, 8) }
            }
            chunk.forEachIndexed { i, amt ->
                val chip = TextView(host).apply {
                    text = "\$$amt"
                    setTextColor(Ui.ink)
                    textSize = 13.5f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = Ui.rounded(Ui.chipBg, 12f, Ui.line)
                    setPadding(0, Ui.dp(host, 11), 0, Ui.dp(host, 11))
                    isClickable = true
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { if (i > 0) leftMargin = Ui.dp(host, 8) }
                    setOnClickListener { setFromDollars(amt.toDouble()) }
                }
                row.addView(chip)
            }
            card.addView(row)
        }

        // Amount BDT = Amount Dollars
        val amountRow = Ui.row(host)
        val bdtCol = Ui.column(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            addView(Ui.label(host, "Amount, BDT"))
            addView(bdtInput)
        }
        val dollarsCol = Ui.column(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            addView(Ui.label(host, "Amount, Dollars \$"))
            addView(dollarsInput)
        }
        amountRow.addView(bdtCol)
        amountRow.addView(Ui.text(host, "=", 18f, true, Ui.orange).apply {
            setPadding(Ui.dp(host, 8), Ui.dp(host, 34), Ui.dp(host, 8), 0)
        })
        amountRow.addView(dollarsCol)
        card.addView(amountRow)

        bdtInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (updating) return
                val bdt = parseNum(s?.toString() ?: "")
                updating = true
                dollarsInput.setText(fmt2(if (rate > 0) bdt / rate else 0.0))
                updating = false
                refreshTotals()
                requestFeeQuote()
            }
        })
        dollarsInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (updating) return
                val dollars = parseNum(s?.toString() ?: "")
                updating = true
                bdtInput.setText(fmtTrim(round(dollars * rate * 100) / 100))
                updating = false
                refreshTotals()
                requestFeeQuote()
            }
        })

        // Extra fee / Total Amount
        val feeRow = Ui.row(host)
        feeRow.addView(Ui.column(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            addView(Ui.label(host, "Extra fee"))
            addView(feeBox)
        })
        feeRow.addView(Ui.hSpacer(host, 12))
        feeRow.addView(Ui.column(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            addView(Ui.label(host, "Total Amount"))
            addView(totalBox)
        })
        card.addView(feeRow)

        // TOTAL YOU GET cream bar
        card.addView(Ui.spacer(host, 14))
        val creamBar = Ui.column(host, 14).apply {
            background = Ui.rounded(Ui.cream, 14f, Ui.orange)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(Ui.text(host, "TOTAL YOU GET", 12f, true, Ui.orange))
            val r = Ui.row(host)
            r.addView(totalYouGet.apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                )
            })
            r.addView(bonusPill)
            r.addView(Ui.hSpacer(host, 8))
            r.addView(totalYouGetBdt)
            addView(r)
        }
        card.addView(creamBar)
        card.addView(Ui.spacer(host, 14))

        fun depositSuccessPopup() {
            val body = Ui.column(host).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(TextView(host).apply {
                    text = "✓"
                    setTextColor(Color.WHITE)
                    textSize = 26f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = Ui.circle(Ui.green)
                    layoutParams = LinearLayout.LayoutParams(
                        Ui.dp(host, 56), Ui.dp(host, 56)
                    )
                })
                addView(Ui.spacer(host, 12))
                addView(Ui.text(host, "Deposit Successful", 18f, true).apply {
                    gravity = Gravity.CENTER
                })
                addView(Ui.spacer(host, 6))
                addView(
                    Ui.muted(
                        host,
                        "Your new balance is ${Panel.user.balance} ${Panel.user.currency}",
                        14f
                    ).apply { gravity = Gravity.CENTER }
                )
            }
            host.showDialog("SMM TEN", body, "OK")
        }

        val checkPaymentBtn = Ui.outlineButton(host, "I completed payment", Ui.green) {
            host.setLoading(true)
            Net.run(
                { Panel.fetchHome(host) },
                {
                    host.setLoading(false)
                    host.refreshShell()
                    if (parseNum(Panel.user.balance) != parseNum(balanceBefore) &&
                        Panel.user.balance.isNotBlank()
                    ) {
                        depositSuccessPopup()
                    } else {
                        host.toast("Payment is still pending. Please wait a moment and check again.")
                    }
                }
            )
        }.apply { visibility = View.GONE }

        val addBtn = Ui.gradientButton(host, "Add Funds") {
            val m = selected
            val bdt = parseNum(bdtInput.text.toString())
            when {
                m == null -> host.toast("Please select a payment method")
                bdt <= 0 -> host.toast("Please enter an amount")
                else -> {
                    balanceBefore = Panel.user.balance
                    host.setLoading(true)
                    Net.run(
                        { Panel.submitAddFunds(host, m.id, fmt2(bdt)) },
                        { result ->
                            host.setLoading(false)
                            when (result) {
                                is Panel.AddFundsResult.Redirect -> {
                                    checkPaymentBtn.visibility = View.VISIBLE
                                    host.openTab(result.url)
                                }
                                is Panel.AddFundsResult.Modal -> {
                                    val body = Ui.column(host)
                                    val modalText = Html.text(result.html)
                                    if (modalText.isNotBlank()) {
                                        body.addView(Ui.text(host, modalText, 14f))
                                        body.addView(Ui.spacer(host, 14))
                                    }
                                    body.addView(
                                        Ui.gradientButton(host, "Complete Payment") {
                                            checkPaymentBtn.visibility = View.VISIBLE
                                            host.openTab("https://smmten.com/addfunds")
                                        }
                                    )
                                    host.showDialog("Complete Payment", body, "Close")
                                }
                                is Panel.AddFundsResult.Message -> {
                                    if (result.success) {
                                        Net.run(
                                            { Panel.fetchHome(host) },
                                            {
                                                host.refreshShell()
                                                depositSuccessPopup()
                                            }
                                        )
                                    } else {
                                        host.toast(result.text)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
        card.addView(addBtn)
        card.addView(Ui.spacer(host, 10))
        card.addView(checkPaymentBtn)

        fun applyMethod(m: Panel.PayMethod) {
            selected = m
            methodName.text = m.name
            methodTile.text = m.name.trim().firstOrNull()?.lowercase() ?: "b"
            requestFeeQuote()
        }

        methodRow.setOnClickListener {
            if (methods.isEmpty()) {
                host.toast("Payment methods are still loading")
                return@setOnClickListener
            }
            AlertDialog.Builder(host)
                .setTitle("Select Method")
                .setItems(methods.map { it.name }.toTypedArray()) { _, which ->
                    applyMethod(methods[which])
                }
                .show()
        }

        // Payment instructions (filled after load, hidden when absent)
        val instructionsCard = Ui.card(host).apply { visibility = View.GONE }
        instructionsCard.addView(Ui.text(host, "Payment Instructions", 16f, true))
        instructionsCard.addView(Ui.spacer(host, 8))
        val instructionsText = Ui.muted(host, "", 13.5f)
        instructionsCard.addView(instructionsText)
        col.addView(instructionsCard)

        // How-to video card
        val videoCard = Ui.card(host)
        val videoRow = Ui.row(host)
        val playTile = android.widget.FrameLayout(host).apply {
            background = Ui.gradient(12f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(host, 64), Ui.dp(host, 48))
            addView(
                Ui.icon(host, R.drawable.ic_play, Color.WHITE, 26),
                android.widget.FrameLayout.LayoutParams(
                    Ui.dp(host, 26), Ui.dp(host, 26), Gravity.CENTER
                )
            )
        }
        videoRow.addView(playTile)
        val videoTexts = Ui.column(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
            setPadding(Ui.dp(host, 12), 0, 0, 0)
            addView(
                Ui.text(
                    host,
                    "How to Deposit Through BKASH, Rocket, Nagad on smmten.com",
                    14.5f, true
                )
            )
            addView(Ui.spacer(host, 8))
            addView(Ui.gradientButton(host, "WATCH VIDEO") { host.openTab(videoUrl) })
        }
        videoRow.addView(videoTexts)
        videoCard.addView(videoRow)
        col.addView(videoCard)

        // Coupon Code
        val couponCard = Ui.card(host)
        couponCard.addView(Ui.text(host, "Coupon Code", 16f, true))
        couponCard.addView(Ui.spacer(host, 10))
        val couponInput = Ui.input(host, "Enter coupon code")
        couponCard.addView(couponInput)
        couponCard.addView(Ui.spacer(host, 10))
        couponCard.addView(Ui.gradientButton(host, "Redeem") {
            val code = couponInput.text.toString().trim()
            if (code.isBlank()) {
                host.toast("Enter a coupon code")
                return@gradientButton
            }
            host.setLoading(true)
            Net.run(
                { Panel.redeemCoupon(host, code) },
                { (_, msg) ->
                    host.setLoading(false)
                    host.toast(msg)
                    Net.bg { Panel.fetchHome(host) }
                }
            )
        })
        col.addView(couponCard)

        // Fund History
        val historyCard = Ui.card(host)
        historyCard.addView(Ui.text(host, "Fund History", 16f, true))
        historyCard.addView(Ui.spacer(host, 10))
        val historyBody = Ui.column(host)
        historyBody.addView(Ui.muted(host, "Loading…"))
        historyCard.addView(historyBody)
        col.addView(historyCard)

        // Initial amounts like the design: 130 BDT = $0.98
        setFromBdt(130.0)

        host.setLoading(true)
        Net.run(
            { Panel.fetchAddFunds(host) },
            { (loadedMethods, pageData) ->
                host.setLoading(false)
                if (pageData.loggedOut) {
                    host.toast("Session expired. Please sign in again.")
                    host.navigate("login", replace = true)
                    return@run
                }
                methods = loadedMethods
                val text = pageData.text()
                // Exchange rate, best effort from page text
                val ratePatterns = listOf(
                    Regex("""(?i)1\s*(?:USD|\$|dollar)[^0-9]{0,25}([0-9]{2,3}(?:\.[0-9]+)?)\s*(?:BDT|Tk)"""),
                    Regex("""(?i)([0-9]{2,3}(?:\.[0-9]+)?)\s*(?:BDT|Tk)[^0-9]{0,25}1\s*(?:USD|\$)"""),
                    Regex("""(?i)(?:exchange\s*rate|rate)[^0-9]{0,25}([0-9]{2,3}(?:\.[0-9]+)?)""")
                )
                for (p in ratePatterns) {
                    val v = p.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
                    if (v != null && v in 50.0..300.0) {
                        rate = v
                        break
                    }
                }
                // Bonus percent, only when the page mentions one
                bonusPct = Regex("""(?i)bonus[^0-9%]{0,25}([0-9]+(?:\.[0-9]+)?)\s*%""")
                    .find(text)?.groupValues?.get(1)?.toDoubleOrNull()
                    ?: Regex("""(?i)([0-9]+(?:\.[0-9]+)?)\s*%[^.\n]{0,25}bonus""")
                        .find(text)?.groupValues?.get(1)?.toDoubleOrNull()
                // YouTube how-to link from the page
                Html.links(pageData.html)
                    .firstOrNull { it.first.contains("youtube", true) || it.first.contains("youtu.be", true) }
                    ?.let { videoUrl = it.first }
                // Payment instructions section, best effort
                val lines = text.lines()
                val start = lines.indexOfFirst {
                    it.contains("instruction", true) && it.length < 80
                }
                if (start >= 0) {
                    val section = lines.drop(start + 1).takeWhile {
                        !it.contains("Coupon Code", true) &&
                            !it.contains("Fund History", true) &&
                            !it.contains("How to Deposit", true)
                    }.take(14).joinToString("\n").trim()
                    if (section.length > 10) {
                        instructionsText.text = section
                        instructionsCard.visibility = View.VISIBLE
                    }
                }
                // Fund history table
                historyBody.removeAllViews()
                val table = Html.tableWith(pageData.html, "amount")
                    .ifEmpty { pageData.tables().maxByOrNull { it.size } ?: emptyList() }
                renderTable(host, historyBody, table)
                // Default method: first, preferring a bKash-like name
                if (methods.isNotEmpty()) {
                    applyMethod(
                        methods.firstOrNull { it.name.contains("bkash", true) }
                            ?: methods.first()
                    )
                } else {
                    methodName.text = "No method available"
                }
                // Re-apply conversion with the real rate
                setFromBdt(parseNum(bdtInput.text.toString()).takeIf { it > 0 } ?: 130.0)
            }
        )

        return scroll
    }

    // ---------------- Refer & Earn ----------------

    fun refer(host: MainActivity): View {
        val (scroll, col) = page(host, "Refer & Earn")
        var refLink = ""
        var refCode = ""

        val linkCard = Ui.card(host)
        linkCard.addView(Ui.text(host, "Your Referral Link", 16f, true))
        linkCard.addView(Ui.spacer(host, 6))
        linkCard.addView(
            Ui.muted(host, "Share your link and earn commission on every deposit your referrals make.")
        )
        linkCard.addView(Ui.spacer(host, 10))
        val linkInput = Ui.input(host, "Loading…").apply { isEnabled = false }
        linkCard.addView(linkInput)
        linkCard.addView(Ui.spacer(host, 10))
        val linkBtns = Ui.row(host)
        linkBtns.addView(Ui.gradientButton(host, "Copy Link") {
            if (refLink.isNotBlank()) copyText(host, "Referral link", refLink)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        linkBtns.addView(Ui.hSpacer(host, 10))
        linkBtns.addView(Ui.outlineButton(host, "Share") {
            if (refLink.isNotBlank()) {
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        android.content.Intent.EXTRA_TEXT,
                        "Join SMM TEN with my referral link: $refLink"
                    )
                }
                host.startActivity(
                    android.content.Intent.createChooser(intent, "Share referral link")
                )
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        linkCard.addView(linkBtns)
        col.addView(linkCard)

        val statsCard = Ui.card(host)
        statsCard.addView(Ui.text(host, "Referral Stats", 16f, true))
        statsCard.addView(Ui.spacer(host, 10))
        val statsBody = Ui.column(host)
        statsBody.addView(Ui.muted(host, "Loading…"))
        statsCard.addView(statsBody)
        col.addView(statsCard)

        val payoutCard = Ui.card(host)
        payoutCard.addView(Ui.text(host, "Request Payout", 16f, true))
        payoutCard.addView(Ui.spacer(host, 6))
        payoutCard.addView(
            Ui.muted(host, "Request a payout of your available referral earnings to your balance.")
        )
        payoutCard.addView(Ui.spacer(host, 12))
        payoutCard.addView(Ui.gradientButton(host, "Request Payout") {
            host.confirm(
                "Request Payout",
                "Request payout of your available referral earnings?",
                "Request"
            ) {
                host.setLoading(true)
                Net.run(
                    { Panel.requestPayout(host, refCode) },
                    { result ->
                        host.setLoading(false)
                        host.toast(result.flash.ifBlank { "Payout request submitted" })
                        Net.bg { Panel.fetchHome(host) }
                    }
                )
            }
        })
        col.addView(payoutCard)

        val historyCard = Ui.card(host)
        historyCard.addView(Ui.text(host, "Payout History", 16f, true))
        historyCard.addView(Ui.spacer(host, 10))
        val historyBody = Ui.column(host)
        historyBody.addView(Ui.muted(host, "Loading…"))
        historyCard.addView(historyBody)
        col.addView(historyCard)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, "/refer") },
            { pageData ->
                host.setLoading(false)
                if (pageData.loggedOut) {
                    host.toast("Session expired. Please sign in again.")
                    host.navigate("login", replace = true)
                    return@run
                }
                val html = pageData.html
                val text = pageData.text()
                // Referral link from the page, else built from username
                refLink = Regex("""https?://[^\s"'<]*affiliates\?ref=[^\s"'<]+""")
                    .find(Html.decode(html))?.value
                    ?: listOf("ref_link", "referral_link", "affiliate_link")
                        .firstNotNullOfOrNull { key ->
                            Html.inputValue(html, key).takeIf { it.contains("ref=") }
                        }
                    ?: "https://smmten.com/affiliates?ref=${Panel.user.username}"
                refCode = Regex("""[?&]ref=([^&\s"'<]+)""")
                    .find(refLink)?.groupValues?.get(1) ?: Panel.user.username
                linkInput.setText(refLink)

                // Stats: known key/value pairs from text and tables
                val wanted = listOf(
                    "Commission" to listOf("commission"),
                    "Minimum Payout" to listOf("minimum payout", "min payout", "minimum withdrawal"),
                    "Visits" to listOf("visits", "clicks"),
                    "Signups" to listOf("signups", "sign-ups", "registrations", "registered users"),
                    "Conversion" to listOf("conversion"),
                    "Earned" to listOf("total earned", "earned", "total earnings", "earnings"),
                    "Paid Out" to listOf("paid out", "total paid", "payouts"),
                    "Available" to listOf("available balance", "available", "pending balance"),
                    "Rejected" to listOf("rejected")
                )
                val lines = text.lines()
                val found = mutableListOf<Pair<String, String>>()
                for ((label, keys) in wanted) {
                    var value = ""
                    for ((i, line) in lines.withIndex()) {
                        val lower = line.lowercase()
                        if (keys.any { lower.contains(it) }) {
                            val num = Regex("""[$৳]?\s*[0-9][0-9,]*\.?[0-9]*\s*%?""")
                                .findAll(line.substring(lower.indexOf(keys.first { lower.contains(it) })))
                                .firstOrNull()?.value?.trim()
                            value = num?.takeIf { it.isNotBlank() }
                                ?: lines.getOrNull(i + 1)?.trim()
                                    ?.takeIf { it.matches(Regex(""".*[0-9].*""")) && it.length < 30 }
                                ?: ""
                            if (value.isNotBlank()) break
                        }
                    }
                    if (value.isNotBlank()) found.add(label to value)
                }
                // Key/value table rows as extra stats
                pageData.tables().forEach { table ->
                    table.forEach { r ->
                        if (r.size == 2 && r[0].length in 3..40 &&
                            found.none { it.first.equals(r[0], true) } &&
                            r[1].any { it.isDigit() }
                        ) {
                            found.add(r[0] to r[1])
                        }
                    }
                }
                statsBody.removeAllViews()
                if (found.isEmpty()) {
                    statsBody.addView(
                        Ui.muted(host, text.take(600).ifBlank { "No referral stats yet." })
                    )
                } else {
                    found.chunked(2).forEach { chunk ->
                        val row = Ui.row(host).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = Ui.dp(host, 8) }
                        }
                        chunk.forEachIndexed { i, (label, value) ->
                            if (i > 0) row.addView(Ui.hSpacer(host, 8))
                            row.addView(statCard(host, label, value))
                        }
                        if (chunk.size == 1) {
                            row.addView(Ui.hSpacer(host, 8))
                            row.addView(View(host).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    0, 1, 1f
                                )
                            })
                        }
                        statsBody.addView(row)
                    }
                }
                // Payout history table
                historyBody.removeAllViews()
                val table = Html.tableWith(html, "payout")
                    .ifEmpty {
                        pageData.tables()
                            .filter { it.size > 1 }
                            .maxByOrNull { it.size } ?: emptyList()
                    }
                renderTable(host, historyBody, table)
            }
        )
        return scroll
    }

    // ---------------- Child Panel ----------------

    fun childPanel(host: MainActivity): View {
        val (scroll, col) = page(host, "Child Panel")
        var price = ""

        val infoCard = Ui.card(host)
        infoCard.addView(Ui.text(host, "Start Your Own Panel", 16f, true))
        infoCard.addView(Ui.spacer(host, 6))
        val infoText = Ui.muted(
            host,
            "Get your own SMM panel with your domain, connected to SMM TEN services.",
            13.5f
        )
        infoCard.addView(infoText)
        infoCard.addView(Ui.spacer(host, 10))
        val priceRow = Ui.row(host)
        val priceView = Ui.text(host, "", 20f, true, Ui.pink).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        priceRow.addView(priceView)
        infoCard.addView(priceRow)
        val nsText = Ui.muted(host, "", 13f).apply { visibility = View.GONE }
        infoCard.addView(nsText)
        col.addView(infoCard)

        val formCard = Ui.card(host)
        formCard.addView(Ui.text(host, "Order Child Panel", 16f, true))
        val domainInput = Ui.input(host, "example.com")
        val adminUserInput = Ui.input(host, "Admin username")
        val adminPassInput = Ui.input(host, "Admin password", password = true)
        val confirmPassInput = Ui.input(host, "Confirm password", password = true)
        formCard.addView(Ui.label(host, "Domain"))
        formCard.addView(domainInput)
        formCard.addView(Ui.label(host, "Admin Username"))
        formCard.addView(adminUserInput)
        formCard.addView(Ui.label(host, "Admin Password"))
        formCard.addView(adminPassInput)
        formCard.addView(Ui.label(host, "Confirm Password"))
        formCard.addView(confirmPassInput)
        formCard.addView(Ui.spacer(host, 16))

        val resultText = Ui.muted(host, "", 13.5f).apply { visibility = View.GONE }

        formCard.addView(Ui.gradientButton(host, "Order Child Panel") {
            val domain = domainInput.text.toString().trim()
            val adminUser = adminUserInput.text.toString().trim()
            val adminPass = adminPassInput.text.toString()
            val confirmPass = confirmPassInput.text.toString()
            when {
                !domain.contains(".") -> host.toast("Enter a valid domain, e.g. example.com")
                adminUser.isBlank() -> host.toast("Enter an admin username")
                adminPass.length < 6 -> host.toast("Admin password must be at least 6 characters")
                adminPass != confirmPass -> host.toast("Passwords do not match")
                else -> {
                    val priceNote = if (price.isNotBlank()) " for $price" else ""
                    host.confirm(
                        "Order Child Panel",
                        "Order a child panel for $domain$priceNote? " +
                            "The amount will be taken from your balance.",
                        "Order"
                    ) {
                        host.setLoading(true)
                        Net.run(
                            { Panel.childPanelOrder(host, domain, adminUser, adminPass) },
                            { result ->
                                host.setLoading(false)
                                val msg = result.flash
                                    .ifBlank { "Child panel order submitted" }
                                host.toast(msg)
                                resultText.text = msg
                                resultText.visibility = View.VISIBLE
                                Net.bg { Panel.fetchHome(host) }
                            }
                        )
                    }
                }
            }
        })
        formCard.addView(Ui.spacer(host, 10))
        formCard.addView(resultText)
        col.addView(formCard)

        val faqCard = Ui.card(host).apply { visibility = View.GONE }
        faqCard.addView(Ui.text(host, "Child Panel FAQ", 16f, true))
        faqCard.addView(Ui.spacer(host, 8))
        val faqText = Ui.muted(host, "", 13.5f)
        faqCard.addView(faqText)
        col.addView(faqCard)

        host.setLoading(true)
        Net.run(
            { Panel.fetchPage(host, "/child-panels") },
            { pageData ->
                host.setLoading(false)
                if (pageData.loggedOut) {
                    host.toast("Session expired. Please sign in again.")
                    host.navigate("login", replace = true)
                    return@run
                }
                val text = pageData.text()
                // Price, e.g. $19.99/mo
                val priceMatch = Regex("""\$\s*[0-9]+(?:\.[0-9]{2})?\s*(?:/\s*(?:mo|month))?""")
                    .find(text)
                if (priceMatch != null) {
                    price = priceMatch.value.replace(" ", "")
                    priceView.text = price
                }
                // Nameservers
                val ns = Regex("""[A-Za-z0-9.\-]*ns[12][A-Za-z0-9.\-]*""")
                    .findAll(text).map { it.value.trim('.', ',') }
                    .filter { it.contains(".") }.distinct().take(4).toList()
                if (ns.isNotEmpty()) {
                    nsText.text = "Point your domain nameservers to:\n" +
                        ns.joinToString("\n")
                    nsText.visibility = View.VISIBLE
                }
                // Short intro excerpt from the page
                val intro = text.lines()
                    .filter { it.length in 30..220 }
                    .filterNot {
                        it.contains("Dashboard") || it.contains("Logout") ||
                            it.contains("New Order")
                    }
                    .take(3).joinToString("\n")
                if (intro.isNotBlank()) infoText.text = intro
                // FAQ excerpt
                val faqIdx = text.indexOf("FAQ", ignoreCase = true)
                if (faqIdx >= 0) {
                    val excerpt = text.substring(faqIdx).take(2000).trim()
                    if (excerpt.length > 20) {
                        faqText.text = excerpt
                        faqCard.visibility = View.VISIBLE
                    }
                }
            }
        )
        return scroll
    }
}
