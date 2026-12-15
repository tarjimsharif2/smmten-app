package com.smmten.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * smmten.com data layer (hybrid route from panel-spec.md):
 *  - Web-session login (Laravel cookie + CSRF), session persisted
 *    encrypted. API key read from the Account page after login.
 *  - API v2 (key) for services / order add / status / balance /
 *    refill / cancel — clean JSON.
 *  - Web AJAX + form posts for categories, charge, search,
 *    favorites, orders list, tickets, add funds, account, etc.
 * All functions are blocking; call via Net.run / Net.bg.
 */
object Panel {
    private const val B = Net.PANEL

    data class User(
        var username: String = "",
        var email: String = "",
        var balance: String = "",
        var currency: String = "BDT",
        var spent: String = "",
        var myOrders: String = "",
        var totalOrders: String = "",
        var level: String = "",
        var levelNote: String = "",
        var announcement: String = "",
        var unreadTickets: Int = 0,
        var twoFactorOn: Boolean = false,
        var apiKey: String = ""
    )

    val user = User()
    @Volatile var loggedIn: Boolean = false
    @Volatile private var csrf: String = ""

    fun restore(ctx: Context) {
        user.username = Store.get(ctx, "username")
        user.email = Store.get(ctx, "email")
        user.currency = Store.get(ctx, "currency", "BDT").ifBlank { "BDT" }
        user.balance = Store.get(ctx, "balance")
        user.apiKey = SecureStore.get(ctx, "api_key")
        loggedIn = Net.hasSession(ctx) && user.username.isNotBlank()
    }

    private fun persist(ctx: Context) {
        Store.put(ctx, "username", user.username)
        Store.put(ctx, "email", user.email)
        Store.put(ctx, "currency", user.currency)
        Store.put(ctx, "balance", user.balance)
        if (user.apiKey.isNotBlank()) SecureStore.put(ctx, "api_key", user.apiKey)
    }

    private fun xhrHeaders(): Map<String, String> = mapOf(
        "X-Requested-With" to "XMLHttpRequest",
        "X-CSRF-TOKEN" to csrf
    )

    private fun noteCsrf(html: String) {
        val t = Html.csrf(html)
        if (t.isNotBlank()) csrf = t
    }

    // ---------------- auth ----------------

    enum class LoginResult { SUCCESS, NEED_2FA, CAPTCHA, FAILED, NETWORK }

    fun login(ctx: Context, username: String, password: String): Pair<LoginResult, String> {
        return try {
            val page = Net.get(ctx, "$B/login")
            noteCsrf(page.body)
            if (page.body.contains("g-recaptcha") && csrf.isBlank()) {
                return LoginResult.CAPTCHA to "Captcha required"
            }
            val resp = Net.postForm(
                ctx, "$B/login",
                mapOf(
                    "_token" to csrf,
                    "username" to username,
                    "password" to password,
                    "remember" to "1"
                )
            )
            noteCsrf(resp.body)
            when {
                resp.finalUrl.contains("2fa") || resp.body.contains("user.2fa") ||
                    resp.finalUrl.contains("/two-factor") ->
                    LoginResult.NEED_2FA to ""
                resp.isLoginRedirect || resp.finalUrl.endsWith("/login") -> {
                    if (resp.body.contains("g-recaptcha")) {
                        LoginResult.CAPTCHA to "Captcha required"
                    } else {
                        LoginResult.FAILED to Html.flash(resp.body)
                            .ifBlank { "Invalid username or password" }
                    }
                }
                resp.ok -> {
                    loggedIn = true
                    user.username = username.substringBefore('@')
                    fetchHome(ctx)
                    fetchAccount(ctx)
                    persist(ctx)
                    LoginResult.SUCCESS to ""
                }
                else -> LoginResult.FAILED to "HTTP ${resp.code}"
            }
        } catch (e: Exception) {
            LoginResult.NETWORK to "Network error. Check your connection."
        }
    }

    fun verify2fa(ctx: Context, otp: String): Pair<Boolean, String> {
        return try {
            // OTP form posts to the 2FA verify route; path mirrors the
            // page URL the login redirect landed on.
            val page = Net.get(ctx, "$B/2fa")
            noteCsrf(page.body)
            val action = Regex("""(?is)<form[^>]+action="([^"]+)"[^>]*>""")
                .findAll(page.body).map { Html.decode(it.groupValues[1]) }
                .firstOrNull { it.contains("2fa") } ?: "$B/2fa/verify"
            val resp = Net.postForm(
                ctx, abs(action),
                mapOf("_token" to csrf, "otp" to otp)
            )
            noteCsrf(resp.body)
            if (!resp.isLoginRedirect && !resp.finalUrl.contains("2fa")) {
                loggedIn = true
                fetchHome(ctx); fetchAccount(ctx); persist(ctx)
                true to ""
            } else {
                false to Html.flash(resp.body).ifBlank { "Invalid or expired code" }
            }
        } catch (_: Exception) {
            false to "Network error"
        }
    }

    fun resend2fa(ctx: Context): String {
        return try {
            val resp = Net.postForm(ctx, "$B/2fa/resend", mapOf("_token" to csrf), xhrHeaders())
            resp.json()?.optString("message") ?: Html.flash(resp.body)
                .ifBlank { "Code sent again. Check your email." }
        } catch (_: Exception) {
            "Network error"
        }
    }

    fun forgotPassword(ctx: Context, email: String): Pair<Boolean, String> {
        return try {
            val page = Net.get(ctx, "$B/resetpassword")
            noteCsrf(page.body)
            val resp = Net.postForm(
                ctx, "$B/resetpassword",
                mapOf("_token" to csrf, "email" to email)
            )
            noteCsrf(resp.body)
            val msg = Html.flash(resp.body)
            (resp.ok && !msg.contains("not found", true)) to
                msg.ifBlank { "If the email exists, a reset link has been sent." }
        } catch (_: Exception) {
            false to "Network error"
        }
    }

    fun logout(ctx: Context) {
        try {
            Net.postForm(ctx, "$B/logout", mapOf("_token" to csrf))
        } catch (_: Exception) {}
        loggedIn = false
        Net.clearCookies(ctx)
        SecureStore.remove(ctx, "api_key")
        Store.remove(ctx, "username", "email", "balance")
        user.username = ""; user.email = ""; user.balance = ""; user.apiKey = ""
        csrf = ""
    }

    /** Session still valid? Also refreshes home stats. */
    fun checkSession(ctx: Context): Boolean {
        if (!Net.hasSession(ctx)) { loggedIn = false; return false }
        val ok = fetchHome(ctx)
        loggedIn = ok
        if (ok) persist(ctx)
        return ok
    }

    // ---------------- home / account parsing ----------------

    /** GET / (new order home) and scrape user stats. False = logged out. */
    fun fetchHome(ctx: Context): Boolean {
        return try {
            val resp = Net.get(ctx, "$B/")
            noteCsrf(resp.body)
            if (resp.isLoginRedirect || resp.finalUrl.endsWith("/login")) return false
            val html = resp.body
            val text = Html.text(html)
            // Username from header / greeting
            Regex("""(?i)Good (?:Morning|Noon|Afternoon|Evening)[,\s]+([A-Za-z0-9_.\-]+)""")
                .find(text)?.let { user.username = it.groupValues[1] }
            if (user.username.isBlank()) {
                Regex("""(?is)class="[^"]*user-?name[^"]*"[^>]*>(.*?)<""").find(html)
                    ?.let { user.username = Html.oneLine(it.groupValues[1]) }
            }
            Regex("""(?i)Available balance[^0-9\-]*([0-9][0-9,]*\.?[0-9]*)\s*([A-Z]{3}|\$|Tk|৳)?""")
                .find(text)?.let {
                    user.balance = it.groupValues[1]
                    val cur = it.groupValues[2]
                    if (cur.length == 3) user.currency = cur
                }
            Regex("""(?i)Total Spent\s*\n?\s*([0-9][0-9,]*\.?[0-9]*\s*(?:\$|Tk|৳|[A-Z]{3})?)""")
                .find(text)?.let { user.spent = it.groupValues[1].trim() }
            Regex("""(?i)My Orders\s*\n?\s*([0-9][0-9,]*)""")
                .find(text)?.let { user.myOrders = it.groupValues[1] }
            Regex("""(?i)Total Orders\s*\n?\s*([0-9][0-9,]*)""")
                .find(text)?.let { user.totalOrders = it.groupValues[1] }
            Regex("""(?i)\b(New|Junior|Senior|Expert|Master|VIP|Pro)\b[^\n]{0,40}to (?:Junior|Senior|Expert|Master|next)""")
                .find(text)?.let {
                    user.level = it.groupValues[1]
                    user.levelNote = it.value
                }
            Regex("""(?i)(NEW SERVICE[^\n]{0,120})""").find(text)
                ?.let { user.announcement = it.groupValues[1].trim() }
            user.unreadTickets = Regex("""(?is)id="ticketCount"[^>]*>(\d+)""")
                .find(html)?.groupValues?.get(1)?.toIntOrNull() ?: user.unreadTickets
            user.twoFactorOn = !text.contains("Secure your account", true)
            persist(ctx)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Account page: email, API key, 2FA state, language/timezone options. */
    data class AccountInfo(
        val username: String = "",
        val email: String = "",
        val apiKey: String = "",
        val twoFactorOn: Boolean = false,
        val languages: List<Html.Option> = emptyList(),
        val timezones: List<Html.Option> = emptyList(),
        val language: String = "",
        val timezone: String = ""
    )

    fun fetchAccount(ctx: Context): AccountInfo? {
        return try {
            val resp = Net.get(ctx, "$B/account")
            noteCsrf(resp.body)
            if (resp.isLoginRedirect) return null
            val html = resp.body
            val email = Html.inputValue(html, "email")
                .ifBlank {
                    Regex("""[\w.+\-]+@[\w\-]+\.[\w.\-]+""").find(Html.text(html))?.value ?: ""
                }
            var key = Html.inputValue(html, "api_key")
            if (key.isBlank()) {
                key = Regex("""(?is)id="api[_-]?key"[^>]*value="([^"]+)" """.trim())
                    .find(html)?.groupValues?.get(1) ?: ""
            }
            if (key.isBlank()) {
                // Long hex/base64-looking token near "API Key" label
                val idx = html.indexOf("API Key", ignoreCase = true)
                if (idx >= 0) {
                    key = Regex("""[A-Za-z0-9_\-]{24,}""")
                        .find(html.substring(idx, minOf(html.length, idx + 3000)))?.value ?: ""
                }
            }
            if (email.isNotBlank()) user.email = email
            if (key.isNotBlank()) user.apiKey = key
            val twoFa = html.contains("Disable 2FA", true) ||
                html.contains("two_factor_enabled\" value=\"1\"")
            user.twoFactorOn = twoFa
            persist(ctx)
            AccountInfo(
                username = user.username,
                email = email,
                apiKey = key,
                twoFactorOn = twoFa,
                languages = Html.selectOptions(html, "language"),
                timezones = Html.selectOptions(html, "time_zone")
                    .ifEmpty { Html.selectOptions(html, "timezone") }
            )
        } catch (_: Exception) {
            null
        }
    }

    // ---------------- services / order ----------------

    data class Category(val id: String, val name: String)
    data class Service(
        val id: String,
        val name: String,
        val category: String = "",
        val rate: String = "",
        val min: String = "",
        val max: String = "",
        val avgTime: String = "",
        val description: String = "",
        val refill: Boolean = false,
        val cancel: Boolean = false,
        val type: String = "Default",
        var favorited: Boolean = false
    )

    /** Categories from the new-order page select (platform-filtered client-side). */
    fun fetchCategories(ctx: Context): List<Category> {
        return try {
            val resp = Net.get(ctx, "$B/")
            noteCsrf(resp.body)
            Html.selectOptions(resp.body, "neworder_category")
                .ifEmpty { Html.selectOptions(resp.body, "category") }
                .filter { it.value.isNotBlank() && it.value != "0" }
                .map { Category(it.value, it.label) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Services of one category via web AJAX (includes formatted charge data). */
    fun servicesByCategory(ctx: Context, categoryId: String): List<Service> {
        return try {
            val resp = Net.get(
                ctx, "$B/get-services-by-category?category_id=" +
                    URLEncoder.encode(categoryId, "UTF-8"),
                xhrHeaders()
            )
            val json = resp.json() ?: return emptyList()
            val arr = json.optJSONArray("services") ?: JSONArray()
            val options = Html.optionsIn(json.optString("service_options"))
            val byId = options.associateBy { it.value }
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").ifBlank { o.optString("service") }
                if (id.isBlank()) return@mapNotNull null
                Service(
                    id = id,
                    name = o.optString("name").ifBlank { byId[id]?.label ?: "Service $id" },
                    category = o.optString("category"),
                    rate = o.optString("rate").ifBlank { o.optString("price") },
                    min = o.optString("min"),
                    max = o.optString("max"),
                    avgTime = o.optString("average_time").ifBlank { o.optString("avg_time") },
                    description = Html.text(o.optString("description")),
                    refill = o.optBoolean("refill") || o.optString("refill") == "1",
                    cancel = o.optBoolean("cancel") || o.optString("cancel") == "1",
                    type = o.optString("type", "Default")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** All services via API v2 (needs key). Empty when no key yet. */
    fun apiServices(ctx: Context): List<Service> {
        val arr = apiV2Array(ctx, mapOf("action" to "services")) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Service(
                id = o.optString("service"),
                name = o.optString("name"),
                category = o.optString("category"),
                rate = o.optString("rate"),
                min = o.optString("min"),
                max = o.optString("max"),
                refill = o.optBoolean("refill"),
                cancel = o.optBoolean("cancel"),
                type = o.optString("type", "Default")
            )
        }.filter { it.id.isNotBlank() }
    }

    fun calculateCharge(ctx: Context, serviceId: String, quantity: String): String {
        return try {
            val resp = Net.get(
                ctx, "$B/calculate-charge?service_id=" +
                    URLEncoder.encode(serviceId, "UTF-8") +
                    "&quantity=" + URLEncoder.encode(quantity, "UTF-8"),
                xhrHeaders()
            )
            resp.json()?.optString("formatted_charge") ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun searchServices(ctx: Context, query: String): List<Service> {
        return try {
            val resp = Net.postForm(
                ctx, "$B/search-services",
                mapOf("_token" to csrf, "query" to query), xhrHeaders()
            )
            val arr = try { JSONArray(resp.body) } catch (_: Exception) {
                resp.json()?.optJSONArray("services") ?: JSONArray()
            }
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Service(
                    id = o.optString("id").ifBlank { o.optString("service") },
                    name = o.optString("name"),
                    category = o.optString("category"),
                    rate = o.optString("rate"),
                    min = o.optString("min"),
                    max = o.optString("max")
                )
            }.filter { it.id.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun favorite(ctx: Context, serviceId: String, add: Boolean): Boolean {
        return try {
            val resp = Net.request(
                ctx, "POST", "$B/favorites/" + if (add) "add" else "remove",
                json = JSONObject().put("service_id", serviceId.toIntOrNull() ?: serviceId),
                headers = xhrHeaders()
            )
            resp.ok
        } catch (_: Exception) {
            false
        }
    }

    /** Place order via API v2. Returns order id or error message. */
    fun placeOrder(ctx: Context, params: Map<String, String>): Pair<Boolean, String> {
        val o = apiV2(ctx, params + ("action" to "add"))
            ?: return false to "Network error or API key missing. Open Account once to load your key."
        val order = o.optString("order")
        if (order.isNotBlank() && order != "0") return true to order
        return false to o.optString("error").ifBlank { "Order failed" }
    }

    fun orderStatus(ctx: Context, orderId: String): JSONObject? =
        apiV2(ctx, mapOf("action" to "status", "order" to orderId))

    fun apiBalance(ctx: Context): Pair<String, String>? {
        val o = apiV2(ctx, mapOf("action" to "balance")) ?: return null
        val bal = o.optString("balance")
        if (bal.isBlank()) return null
        return bal to o.optString("currency", "USD")
    }

    fun refillOrder(ctx: Context, orderId: String): Pair<Boolean, String> {
        // Web endpoint first (matches site button), API v2 fallback.
        try {
            val resp = Net.request(
                ctx, "PUT", "$B/orders/refill/$orderId",
                form = mapOf("_token" to csrf), headers = xhrHeaders()
            )
            if (resp.ok && !resp.isLoginRedirect) {
                val msg = resp.json()?.optString("message") ?: ""
                if (!msg.contains("error", true)) return true to msg.ifBlank { "Refill requested" }
            }
        } catch (_: Exception) {}
        val o = apiV2(ctx, mapOf("action" to "refill", "order" to orderId))
            ?: return false to "Refill failed"
        return if (o.has("refill")) true to "Refill requested"
        else false to o.optString("error").ifBlank { "Refill failed" }
    }

    fun cancelOrder(ctx: Context, orderId: String): Pair<Boolean, String> {
        try {
            val resp = Net.request(
                ctx, "POST", "$B/orders/cancel/$orderId",
                json = JSONObject().put("reason", "User requested cancellation"),
                headers = xhrHeaders()
            )
            val status = resp.json()?.optString("status") ?: ""
            if (status.equals("success", true)) return true to "Cancel requested"
        } catch (_: Exception) {}
        val arr = apiV2Array(ctx, mapOf("action" to "cancel", "orders" to orderId))
        val first = arr?.optJSONObject(0)
        return if (first != null && first.has("cancel")) true to "Cancel requested"
        else false to (first?.optString("error")?.ifBlank { "Cancel failed" } ?: "Cancel failed")
    }

    private fun apiV2(ctx: Context, params: Map<String, String>): JSONObject? {
        if (user.apiKey.isBlank()) fetchAccount(ctx)
        if (user.apiKey.isBlank()) return null
        return try {
            val resp = Net.postForm(
                ctx, "$B/api/v2",
                params + ("key" to user.apiKey),
                mapOf("Accept" to "application/json")
            )
            resp.json()
        } catch (_: Exception) {
            null
        }
    }

    private fun apiV2Array(ctx: Context, params: Map<String, String>): JSONArray? {
        if (user.apiKey.isBlank()) fetchAccount(ctx)
        if (user.apiKey.isBlank()) return null
        return try {
            val resp = Net.postForm(
                ctx, "$B/api/v2",
                params + ("key" to user.apiKey),
                mapOf("Accept" to "application/json")
            )
            try { JSONArray(resp.body) } catch (_: Exception) { null }
        } catch (_: Exception) {
            null
        }
    }

    // ---------------- generic pages / tables ----------------

    data class PageData(
        val html: String,
        val finalUrl: String,
        val loggedOut: Boolean,
        val flash: String
    ) {
        fun tables(): List<List<List<String>>> = Html.tables(html)
        fun text(): String = Html.text(Html.body(html))
    }

    fun fetchPage(ctx: Context, path: String): PageData {
        return try {
            val resp = Net.get(ctx, abs(path))
            noteCsrf(resp.body)
            PageData(resp.body, resp.finalUrl, resp.isLoginRedirect, Html.flash(resp.body))
        } catch (_: Exception) {
            PageData("", path, false, "Network error")
        }
    }

    fun postPage(
        ctx: Context, path: String, fields: Map<String, String>,
        xhr: Boolean = false
    ): PageData {
        return try {
            val resp = Net.postForm(
                ctx, abs(path),
                fields + ("_token" to csrf),
                if (xhr) xhrHeaders() else emptyMap()
            )
            noteCsrf(resp.body)
            PageData(resp.body, resp.finalUrl, resp.isLoginRedirect, Html.flash(resp.body))
        } catch (_: Exception) {
            PageData("", path, false, "Network error")
        }
    }

    fun abs(path: String): String = when {
        path.startsWith("http") -> path
        path.startsWith("/") -> B + path
        else -> "$B/$path"
    }

    // ---------------- mass order / child / refer ----------------

    fun massOrder(ctx: Context, text: String): PageData =
        postPage(ctx, "/massorder", mapOf("mass" to text))

    fun childPanelOrder(
        ctx: Context, domain: String, adminUser: String, adminPass: String
    ): PageData = postPage(
        ctx, "/child-panels",
        mapOf(
            "panel_domain" to domain,
            "admin_username" to adminUser,
            "admin_password" to adminPass,
            "admin_confirm_password" to adminPass
        )
    )

    fun requestPayout(ctx: Context, refCode: String): PageData =
        postPage(ctx, "/refer", mapOf("ref_code" to refCode))

    // ---------------- add funds ----------------

    data class PayMethod(val id: String, val name: String)

    fun fetchAddFunds(ctx: Context): Pair<List<PayMethod>, PageData> {
        val page = fetchPage(ctx, "/addfunds")
        val methods = Html.selectOptions(page.html, "payment_method")
            .ifEmpty { Html.selectOptions(page.html, "payment_type") }
            .filter { it.value.isNotBlank() }
            .map { PayMethod(it.value, it.label) }
        return methods to page
    }

    /** Fee quote: POST /addfunds {gateway_id, amount} -> fee_calculation. */
    fun feeQuote(ctx: Context, methodId: String, amount: String): Pair<String, String>? {
        return try {
            val resp = Net.postForm(
                ctx, "$B/addfunds",
                mapOf("_token" to csrf, "gateway_id" to methodId, "amount" to amount),
                xhrHeaders()
            )
            val data = resp.json()?.optJSONObject("data")
                ?.optJSONObject("fee_calculation") ?: return null
            data.optString("extra_fee", "0.00") to data.optString("total_amount", amount)
        } catch (_: Exception) {
            null
        }
    }

    sealed class AddFundsResult {
        data class Redirect(val url: String) : AddFundsResult()
        data class Modal(val html: String) : AddFundsResult()
        data class Message(val text: String, val success: Boolean) : AddFundsResult()
    }

    fun submitAddFunds(
        ctx: Context, methodId: String, amount: String,
        extraFields: Map<String, String> = emptyMap()
    ): AddFundsResult {
        return try {
            val resp = Net.postForm(
                ctx, "$B/addfunds",
                mapOf(
                    "_token" to csrf,
                    "payment_type" to methodId,
                    "payment_amount" to amount
                ) + extraFields,
                xhrHeaders()
            )
            noteCsrf(resp.body)
            val json = resp.json()
            when {
                json != null && json.optString("type") == "redirect" ->
                    AddFundsResult.Redirect(abs(json.optString("redirect_url")))
                json != null && json.optString("type") == "modal" ->
                    AddFundsResult.Modal(json.optString("modal"))
                json != null && json.has("redirect_url") ->
                    AddFundsResult.Redirect(abs(json.optString("redirect_url")))
                resp.finalUrl != "$B/addfunds" && !resp.finalUrl.endsWith("/addfunds") ->
                    AddFundsResult.Redirect(resp.finalUrl)
                else -> {
                    val msg = json?.optString("message")?.ifBlank { null }
                        ?: Html.flash(resp.body)
                    AddFundsResult.Message(
                        msg.ifBlank { "Request submitted. Check Fund History." },
                        !msg.contains("error", true) && !msg.contains("invalid", true)
                    )
                }
            }
        } catch (_: Exception) {
            AddFundsResult.Message("Network error", false)
        }
    }

    fun redeemCoupon(ctx: Context, code: String): Pair<Boolean, String> {
        val page = postPage(ctx, "/addfunds/coupon", mapOf("code" to code))
        val msg = page.flash.ifBlank { "Coupon submitted" }
        return (!msg.contains("invalid", true) && !msg.contains("error", true)) to msg
    }

    // ---------------- tickets ----------------

    data class Ticket(
        val id: String,
        val subject: String,
        val status: String,
        val date: String,
        val raw: List<String>
    )

    fun fetchTickets(ctx: Context, search: String = ""): Pair<List<Ticket>, PageData> {
        val path = if (search.isBlank()) "/tickets"
        else "/tickets?search=" + URLEncoder.encode(search, "UTF-8")
        val page = fetchPage(ctx, path)
        val rows = Html.tableWith(page.html, "ticket").ifEmpty {
            page.tables().maxByOrNull { it.size } ?: emptyList()
        }
        val tickets = rows.drop(1).mapNotNull { r ->
            val id = r.firstOrNull { it.matches(Regex("#?\\d+")) }
                ?.removePrefix("#") ?: return@mapNotNull null
            Ticket(
                id = id,
                subject = r.getOrNull(1) ?: "",
                status = r.firstOrNull {
                    it.contains("answered", true) || it.contains("pending", true) ||
                        it.contains("closed", true) || it.contains("open", true)
                } ?: "",
                date = r.lastOrNull() ?: "",
                raw = r
            )
        }
        return tickets to page
    }

    fun createTicket(
        ctx: Context, category: String, subcategory: String,
        message: String, attachment: File?
    ): Pair<Boolean, String> {
        return try {
            val fields = mutableMapOf(
                "_token" to csrf,
                "TicketForm[category]" to category,
                "TicketForm[message]" to message
            )
            if (subcategory.isNotBlank()) fields["TicketForm[subcategory]"] = subcategory
            val resp = Net.postMultipart(ctx, "$B/tickets", fields, "attachment", attachment)
            noteCsrf(resp.body)
            val msg = Html.flash(resp.body)
            val ok = resp.ok && !msg.contains("error", true)
            ok to msg.ifBlank { if (ok) "Ticket created" else "Could not create ticket" }
        } catch (_: Exception) {
            false to "Network error"
        }
    }

    fun replyTicket(
        ctx: Context, ticketId: String, message: String, attachment: File?
    ): Pair<Boolean, String> {
        return try {
            val resp = Net.postMultipart(
                ctx, "$B/tickets/$ticketId",
                mapOf(
                    "_token" to csrf,
                    "reply_ticket" to ticketId,
                    "message" to message
                ),
                "attachment", attachment
            )
            noteCsrf(resp.body)
            val msg = Html.flash(resp.body)
            val ok = resp.ok && !msg.contains("error", true)
            ok to msg.ifBlank { if (ok) "Reply sent" else "Could not send reply" }
        } catch (_: Exception) {
            false to "Network error"
        }
    }

    // ---------------- account actions ----------------

    fun regenerateApiKey(ctx: Context): String {
        postPage(ctx, "/account/generate-api-key", emptyMap())
        val info = fetchAccount(ctx)
        return info?.apiKey ?: user.apiKey
    }

    fun changePassword(
        ctx: Context, current: String, newPass: String
    ): Pair<Boolean, String> {
        val page = postPage(
            ctx, "/account/update-password",
            mapOf(
                "current_password" to current,
                "password" to newPass,
                "password_confirmation" to newPass
            )
        )
        val msg = page.flash.ifBlank { "Password update submitted" }
        return (!msg.contains("incorrect", true) && !msg.contains("error", true)) to msg
    }

    fun changeEmail(ctx: Context, email: String, password: String): Pair<Boolean, String> {
        val page = postPage(
            ctx, "/account/profile",
            mapOf("email" to email, "password" to password)
        )
        val msg = page.flash.ifBlank { "Email update submitted" }
        if (!msg.contains("error", true)) user.email = email
        return (!msg.contains("error", true)) to msg
    }

    fun updateProfileField(ctx: Context, field: String, value: String): Boolean {
        val page = postPage(ctx, "/account/profile", mapOf(field to value))
        return !page.flash.contains("error", true)
    }

    /** Start 2FA enable/disable; panel emails an OTP to confirm. */
    fun toggle2fa(ctx: Context, enable: Boolean): Pair<Boolean, String> {
        val page = postPage(
            ctx, "/account/2fa/toggle",
            mapOf("two_factor_enabled" to if (enable) "1" else "0")
        )
        val msg = page.flash.ifBlank { "OTP sent to your email" }
        return (!msg.contains("error", true)) to msg
    }

    fun confirm2faToggle(ctx: Context, otp: String, enable: Boolean): Pair<Boolean, String> {
        val page = postPage(
            ctx, "/account/2fa/toggle",
            mapOf(
                "two_factor_enabled" to if (enable) "1" else "0",
                "otp" to otp
            )
        )
        val msg = page.flash.ifBlank { if (enable) "2FA enabled" else "2FA disabled" }
        val ok = !msg.contains("invalid", true) && !msg.contains("error", true)
        if (ok) user.twoFactorOn = enable
        return ok to msg
    }

    fun setCurrency(ctx: Context, code: String) {
        user.currency = code
        Store.put(ctx, "currency", code)
        try {
            if (loggedIn) {
                Net.postForm(
                    ctx, "$B/set-currency",
                    mapOf("_token" to csrf, "currency" to code), xhrHeaders()
                )
            } else {
                Net.postForm(
                    ctx, "$B/set-guest-currency",
                    mapOf("_token" to csrf, "currency" to code), xhrHeaders()
                )
            }
        } catch (_: Exception) {}
    }

    // ---------------- broadcasts ----------------

    data class Broadcast(val id: String, val title: String, val body: String)

    fun activeBroadcast(ctx: Context): Broadcast? {
        return try {
            val resp = Net.get(ctx, "$B/broadcasts/active", xhrHeaders())
            val json = resp.json() ?: return null
            val item = json.optJSONObject("broadcast")
                ?: json.optJSONArray("broadcasts")?.optJSONObject(0)
                ?: if (json.has("id")) json else null
            item ?: return null
            Broadcast(
                id = item.optString("id"),
                title = Html.oneLine(item.optString("title")),
                body = Html.text(item.optString("message").ifBlank { item.optString("body") })
            ).takeIf { it.title.isNotBlank() || it.body.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun markBroadcastSeen(ctx: Context, id: String) {
        try {
            Net.request(
                ctx, "POST", "$B/broadcasts/mark-seen",
                json = JSONObject().put("broadcast_id", id.toIntOrNull() ?: id),
                headers = xhrHeaders()
            )
        } catch (_: Exception) {}
    }
}
