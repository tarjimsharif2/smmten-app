package com.smmten.app

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Auth screens, same-to-same with the website mobile view (v2 design
 * screen 8): dark purple hero with the SMM TEN logo tile, white card
 * below, guest links in the footer. Captcha / Google / signup steps
 * that need a real browser run in a Custom Tab, then the session is
 * re-checked natively.
 */
object ScreensAuth {

    private val heroLight: Int = Color.parseColor("#D8CCF5")

    // ---------------- shared scaffold ----------------

    /** ScrollView: purple hero on top, [card] overlapping it, footer links. */
    private fun scaffold(host: MainActivity, card: LinearLayout): View {
        val ctx = host
        val root = Ui.column(ctx).apply { setBackgroundColor(Ui.bg) }

        // Dark purple hero: logo tile, name, tagline.
        val hero = Ui.column(ctx).apply {
            background = Ui.heroGradient()
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 40), Ui.dp(ctx, 20), Ui.dp(ctx, 44))
        }
        val tile = Ui.column(ctx).apply {
            background = Ui.rounded(Color.WHITE, 18f)
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 18), Ui.dp(ctx, 12), Ui.dp(ctx, 18), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        tile.addView(Ui.text(ctx, "SMM", 22f, true, Ui.ink, Gravity.CENTER))
        tile.addView(Ui.text(ctx, "TEN", 22f, true, Ui.orange, Gravity.CENTER))
        hero.addView(tile)
        hero.addView(Ui.spacer(ctx, 16))
        hero.addView(Ui.text(ctx, "SMM TEN", 26f, true, Color.WHITE, Gravity.CENTER))
        hero.addView(Ui.spacer(ctx, 4))
        hero.addView(
            Ui.text(ctx, "Social Media Marketing", 13f, false, heroLight, Gravity.CENTER)
        )
        root.addView(hero)

        val body = Ui.column(ctx, 16)
        card.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = -Ui.dp(ctx, 24); bottomMargin = Ui.dp(ctx, 12) }
        body.addView(card)
        body.addView(guestLinks(host))
        body.addView(Ui.spacer(ctx, 24))
        root.addView(body)

        return ScrollView(ctx).apply {
            setBackgroundColor(Ui.bg)
            isFillViewport = true
            addView(root)
        }
    }

    /** Footer guest links: Services · API · FAQ · Terms */
    private fun guestLinks(host: MainActivity): View {
        val ctx = host
        val row = Ui.row(ctx, Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 6) }
        }
        val links = listOf(
            "Services" to "services",
            "API" to "api",
            "FAQ" to "faq",
            "Terms" to "terms"
        )
        links.forEachIndexed { i, (label, route) ->
            if (i > 0) row.addView(Ui.muted(ctx, "  ·  ", 13f))
            row.addView(Ui.text(ctx, label, 13f, true, Ui.muted).apply {
                setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 6), Ui.dp(ctx, 4), Ui.dp(ctx, 6))
                isClickable = true
                setOnClickListener { host.navigate(route) }
            })
        }
        return row
    }

    private fun linkText(
        host: MainActivity, label: String, gravity: Int = Gravity.CENTER,
        onClick: () -> Unit
    ): TextView = Ui.text(host, label, 13.5f, true, Ui.pink, gravity).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setPadding(0, Ui.dp(host, 10), 0, Ui.dp(host, 4))
        isClickable = true
        setOnClickListener { onClick() }
    }

    /**
     * "I signed in in browser — continue" button, hidden until a
     * Custom Tab step (captcha / Google / signup) has been opened.
     * Checks the native session and goes Home when it is valid.
     */
    private fun continueButton(host: MainActivity): TextView {
        val btn = Ui.outlineButton(host, "I signed in in browser — continue", Ui.purple2) {
            host.setLoading(true)
            Net.run({ Panel.checkSession(host) }) { ok ->
                host.setLoading(false)
                if (ok) {
                    Net.bg { Manager.registerDevice(host) }
                    host.refreshShell()
                    host.navigate("home", replace = true)
                } else {
                    host.toast(
                        "Not signed in yet. Finish signing in in the browser tab, " +
                            "then tap Continue again."
                    )
                }
            }
        }
        btn.visibility = View.GONE
        return btn
    }

    private fun noteText(host: MainActivity): TextView =
        Ui.muted(host, "", 12.5f).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, Ui.dp(host, 10), 0, 0)
        }

    // ---------------- login ----------------

    fun login(host: MainActivity): View {
        val ctx = host
        val card = Ui.card(ctx, 20)
        card.addView(Ui.title(ctx, "Sign In"))
        card.addView(Ui.spacer(ctx, 6))

        card.addView(Ui.label(ctx, "Username or Email"))
        val userInput = Ui.input(ctx, "Username or Email")
        userInput.setText(Panel.user.username)
        card.addView(userInput)

        card.addView(Ui.label(ctx, "Password"))
        val passInput = Ui.input(ctx, "Password", password = true)
        card.addView(passInput)

        card.addView(
            linkText(host, "Forgot password?", Gravity.END) { host.navigate("forgot") }
        )

        val note = noteText(host)
        val continueBtn = continueButton(host)

        fun showBrowserStep(message: String) {
            note.text = message
            note.visibility = View.VISIBLE
            continueBtn.visibility = View.VISIBLE
        }

        card.addView(Ui.spacer(ctx, 8))
        card.addView(Ui.gradientButton(ctx, "Sign In") {
            val username = userInput.text.toString().trim()
            val password = passInput.text.toString()
            when {
                username.isBlank() -> host.toast("Enter your username or email")
                password.isBlank() -> host.toast("Enter your password")
                else -> {
                    host.setLoading(true)
                    Net.run({ Panel.login(ctx, username, password) }) { (result, message) ->
                        host.setLoading(false)
                        when (result) {
                            Panel.LoginResult.SUCCESS -> {
                                Net.bg { Manager.registerDevice(ctx) }
                                host.refreshShell()
                                host.navigate("home", replace = true)
                            }
                            Panel.LoginResult.NEED_2FA -> host.navigate("twofa")
                            Panel.LoginResult.CAPTCHA -> {
                                host.toast("Captcha verification required")
                                showBrowserStep(
                                    "For security, captcha verification is required. " +
                                        "Sign in in the browser tab that just opened, " +
                                        "then come back and tap Continue below."
                                )
                                host.openTab("https://smmten.com/login")
                            }
                            Panel.LoginResult.FAILED,
                            Panel.LoginResult.NETWORK ->
                                host.toast(message.ifBlank { "Sign in failed. Try again." })
                        }
                    }
                }
            }
        })

        card.addView(Ui.spacer(ctx, 12))
        card.addView(Ui.outlineButton(ctx, "G  Continue with Google", Ui.ink) {
            showBrowserStep(
                "Complete Google sign-in in the browser tab, then come back " +
                    "and tap Continue below."
            )
            host.openTab("https://smmten.com/auth/google")
        })

        card.addView(note)
        card.addView(Ui.spacer(ctx, 12))
        card.addView(continueBtn)

        card.addView(
            linkText(host, "New here?  Create account") { host.navigate("signup") }
        )
        return scaffold(host, card)
    }

    // ---------------- signup ----------------

    fun signup(host: MainActivity): View {
        val ctx = host
        val card = Ui.card(ctx, 20)
        card.addView(Ui.title(ctx, "Create Account"))
        card.addView(Ui.spacer(ctx, 6))

        fun field(label: String, hint: String, password: Boolean = false,
                  email: Boolean = false, number: Boolean = false): EditText {
            card.addView(Ui.label(ctx, label))
            val input = Ui.input(
                ctx, hint, password = password, email = email, number = number
            )
            card.addView(input)
            return input
        }

        val username = field("Username", "Username")
        val email = field("Email", "Email address", email = true)
        field("Full Name", "Full name")
        field("Phone Number", "Phone number", number = true)
        val password = field("Password", "Password", password = true)
        val confirm = field("Confirm Password", "Confirm password", password = true)

        val note = noteText(host).apply {
            text = "For security, reCAPTCHA verification is required to create an " +
                "account. Tap Create Account to finish signup securely in the " +
                "browser tab, then come back and tap Continue."
            visibility = View.VISIBLE
        }
        card.addView(note)

        val continueBtn = continueButton(host)

        card.addView(Ui.spacer(ctx, 14))
        card.addView(Ui.gradientButton(ctx, "Create Account") {
            val mail = email.text.toString().trim()
            when {
                username.text.toString().isBlank() ->
                    host.toast("Enter a username")
                mail.isNotBlank() && !mail.contains("@") ->
                    host.toast("Enter a valid email address")
                password.text.toString().isNotBlank() &&
                    password.text.toString() != confirm.text.toString() ->
                    host.toast("Passwords do not match")
                else -> {
                    continueBtn.visibility = View.VISIBLE
                    host.openTab("https://smmten.com/signup")
                }
            }
        })

        card.addView(Ui.spacer(ctx, 12))
        card.addView(continueBtn)

        card.addView(
            linkText(host, "Already have an account?  Sign In") {
                host.navigate("login", replace = true)
            }
        )
        return scaffold(host, card)
    }

    // ---------------- forgot password ----------------

    fun forgot(host: MainActivity): View {
        val ctx = host
        val card = Ui.card(ctx, 20)
        card.addView(Ui.title(ctx, "Forgot Password"))
        card.addView(Ui.spacer(ctx, 6))
        card.addView(
            Ui.muted(
                ctx,
                "Enter your account email and we will send you a link to " +
                    "reset your password.",
                13.5f
            )
        )

        card.addView(Ui.label(ctx, "Email"))
        val email = Ui.input(ctx, "Email address", email = true)
        email.setText(Panel.user.email)
        card.addView(email)

        card.addView(Ui.spacer(ctx, 16))
        card.addView(Ui.gradientButton(ctx, "Send Reset Link") {
            val mail = email.text.toString().trim()
            if (!mail.contains("@")) {
                host.toast("Enter a valid email address")
            } else {
                host.setLoading(true)
                Net.run({ Panel.forgotPassword(ctx, mail) }) { (_, message) ->
                    host.setLoading(false)
                    host.toast(
                        message.ifBlank {
                            "If the email exists, a reset link has been sent."
                        }
                    )
                }
            }
        })

        card.addView(
            linkText(host, "Back to Sign In") { host.navigate("login", replace = true) }
        )
        return scaffold(host, card)
    }

    // ---------------- set new password (email link) ----------------

    fun setPassword(host: MainActivity, deepLink: String?): View {
        val ctx = host
        val card = Ui.card(ctx, 20)
        card.addView(Ui.title(ctx, "Set New Password"))
        card.addView(Ui.spacer(ctx, 6))
        card.addView(
            Ui.muted(
                ctx,
                "Setting a new password happens from the secure link sent to " +
                    "your email. Open that link below, choose your new password, " +
                    "then sign in with it.",
                13.5f
            )
        )

        card.addView(Ui.spacer(ctx, 16))
        card.addView(Ui.gradientButton(ctx, "Open Password Reset Link") {
            val url = if (!deepLink.isNullOrBlank() && deepLink.startsWith("https://")) {
                deepLink
            } else {
                "https://smmten.com/resetpassword"
            }
            host.openTab(url)
        })

        card.addView(Ui.spacer(ctx, 12))
        card.addView(Ui.outlineButton(ctx, "Go to Sign In", Ui.purple2) {
            host.navigate("login", replace = true)
        })
        return scaffold(host, card)
    }

    // ---------------- two-factor (email OTP) ----------------

    fun twoFactor(host: MainActivity): View {
        val ctx = host
        val card = Ui.card(ctx, 20)
        card.addView(Ui.title(ctx, "Two-Factor Verification"))
        card.addView(Ui.spacer(ctx, 6))
        card.addView(
            Ui.muted(
                ctx,
                "We sent a 6-digit code to your email. Enter it below to " +
                    "finish signing in.",
                13.5f
            )
        )

        card.addView(Ui.label(ctx, "Email Code"))
        val otp = Ui.input(ctx, "6-digit code", number = true)
        card.addView(otp)

        card.addView(Ui.spacer(ctx, 16))
        card.addView(Ui.gradientButton(ctx, "Verify") {
            val code = otp.text.toString().trim()
            if (code.length < 4) {
                host.toast("Enter the code from your email")
            } else {
                host.setLoading(true)
                Net.run({ Panel.verify2fa(ctx, code) }) { (ok, message) ->
                    host.setLoading(false)
                    if (ok) {
                        Net.bg { Manager.registerDevice(ctx) }
                        host.refreshShell()
                        host.navigate("home", replace = true)
                    } else {
                        host.toast(message.ifBlank { "Invalid or expired code" })
                    }
                }
            }
        })

        // Resend with a 60-second cooldown (code was just sent).
        val resend = Ui.outlineButton(ctx, "Resend code", Ui.purple2) {}
        card.addView(Ui.spacer(ctx, 12))
        card.addView(resend)

        val handler = Handler(Looper.getMainLooper())
        var secondsLeft = 0
        fun tick() {
            if (secondsLeft > 0) {
                resend.text = "Resend code in ${secondsLeft}s"
                resend.isEnabled = false
                resend.isClickable = false
                resend.alpha = 0.5f
                secondsLeft--
                handler.postDelayed({ tick() }, 1000)
            } else {
                resend.text = "Resend code"
                resend.isEnabled = true
                resend.isClickable = true
                resend.alpha = 1f
            }
        }
        fun startCooldown() {
            secondsLeft = 60
            tick()
        }
        resend.setOnClickListener {
            if (secondsLeft > 0) return@setOnClickListener
            startCooldown()
            Net.run({ Panel.resend2fa(ctx) }) { message ->
                host.toast(message.ifBlank { "Code sent again. Check your email." })
            }
        }
        startCooldown()

        card.addView(
            linkText(host, "Back to Sign In") { host.navigate("login", replace = true) }
        )
        return scaffold(host, card)
    }
}
