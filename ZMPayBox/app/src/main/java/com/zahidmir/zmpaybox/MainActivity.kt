package com.zahidmir.zmpaybox

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val apiUrl = "https://mijtttzxhguxyjaulekd.supabase.co"
    private val apiKey = "sb_publishable_gPbrRyq7UkIXxqV_jYXK4g_XiXqMpyQ"
    private val prefs by lazy { getSharedPreferences("paybox_session", Context.MODE_PRIVATE) }
    private val io = Executors.newSingleThreadExecutor()
    private var accessToken: String? = null
    private var userId: String? = null
    private var merchantId: String? = null
    private var merchantName = ""
    private var merchantUpi = ""
    private var merchantStatus = "submitted"
    private var tts: TextToSpeech? = null
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private var isSignup = false

    private val ink = Color.rgb(19, 39, 34)
    private val green = Color.rgb(15, 139, 91)
    private val muted = Color.rgb(105, 119, 113)
    private val paper = Color.rgb(246, 248, 247)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        accessToken = prefs.getString("access_token", null)
        userId = prefs.getString("user_id", null)
        merchantId = prefs.getString("merchant_id", null)
        merchantName = prefs.getString("merchant_name", "") ?: ""
        if (!accessToken.isNullOrBlank() && !userId.isNullOrBlank()) {
            loadMerchant()
        } else {
            showAuth()
        }
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
            tts?.setSpeechRate(0.92f)
        }
    }

    private fun baseScreen(title: String, subtitle: String) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
            setPadding(dp(22), dp(18), dp(22), dp(16))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        header.addView(label("ZM PAYBOX", 13, green, true))
        header.addView(label(title, 27, ink, true))
        header.addView(label(subtitle, 14, muted, false))
        root.addView(header)
        root.addView(space(14))
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        status = label("Secure connection • Supabase", 12, muted, false)
        root.addView(status)
        setContentView(root)
    }

    private fun showAuth() {
        baseScreen("Your business, in control.", "Sign in with the account issued by ZM PayBox support.")
        val panel = card()
        panel.addView(label("Shopkeeper sign in", 18, ink, true))
        val email = field("Email / login ID", false)
        val password = field("Password", true)
        panel.addView(email)
        panel.addView(password)
        val submit = actionButton("Sign in")
        panel.addView(submit)
        val reset = textButton("Forgot password? Request a secure reset")
        panel.addView(reset)
        content.addView(panel)
        content.addView(space(12))
        content.addView(note("Shopkeeper accounts are issued by the platform administrator. Public self-registration is disabled. Never share your password or OTP."))
        reset.setOnClickListener {
            val e = email.text.toString().trim()
            if (!e.contains("@")) {
                toast("Enter your registered email first.")
                return@setOnClickListener
            }
            val payload = JSONObject().put("email", e)
            request("/auth/v1/recover", "POST", payload, null) { code, _ ->
                toast(if (code in 200..299) "If this email is registered, a password reset email has been sent." else "Could not request reset. Contact platform support.")
            }
        }
        submit.setOnClickListener {
            val e = email.text.toString().trim()
            val p = password.text.toString()
            if (!e.contains("@") || p.isBlank()) {
                toast("Enter your registered login ID and password.")
                return@setOnClickListener
            }
            setBusy(submit, true)
            val payload = JSONObject().put("email", e).put("password", p)
            request("/auth/v1/token?grant_type=password", "POST", payload, null) { code, body ->
                setBusy(submit, false)
                if (code in 200..299) {
                    val obj = JSONObject(body)
                    val token = obj.optString("access_token")
                    val uid = obj.optJSONObject("user")?.optString("id").orEmpty()
                    if (token.isNotBlank() && uid.isNotBlank()) {
                        accessToken = token
                        userId = uid
                        prefs.edit()
                            .putString("access_token", token)
                            .putString("refresh_token", obj.optString("refresh_token"))
                            .putString("user_id", uid)
                            .putString("pending_email", e)
                            .apply()
                        val appMeta = obj.optJSONObject("user")?.optJSONObject("app_metadata")
                        val accountState = appMeta?.optString("account_status", "active") ?: "active"
                        if (accountState != "active") {
                            signOut()
                            toast("This shopkeeper account is suspended or closed. Contact platform support.")
                        } else if (appMeta?.optBoolean("must_change_password", false) == true) {
                            showForcedPasswordChange()
                        } else {
                            loadMerchant()
                        }
                    } else {
                        toast("Sign in response was incomplete. Please try again.")
                    }
                } else {
                    toast(errorMessage(body, "Sign in failed. Check your login details."))
                }
            }
        }
    }

    private fun showForcedPasswordChange() {
        baseScreen("Secure your account", "Set a new password before using your shop dashboard.")
        val panel = card()
        panel.addView(label("Change temporary password", 18, ink, true))
        val first = field("New password (at least 10 characters)", true)
        val second = field("Confirm new password", true)
        panel.addView(first)
        panel.addView(second)
        panel.addView(note("Choose a password only you know. Do not share it with the platform administrator or anyone else."))
        val save = actionButton("Save new password")
        panel.addView(save)
        content.addView(panel)
        save.setOnClickListener {
            val p1 = first.text.toString()
            val p2 = second.text.toString()
            if (p1.length < 10 || p1 != p2) {
                toast("Use at least 10 characters and make both passwords match.")
                return@setOnClickListener
            }
            setBusy(save, true)
            request("/auth/v1/user", "PUT", JSONObject().put("password", p1), accessToken) { code, body ->
                if (code !in 200..299) {
                    setBusy(save, false)
                    toast(errorMessage(body, "Could not update password."))
                    return@request
                }
                request("/functions/v1/platform-accounts", "POST",
                    JSONObject().put("action", "clear_first_login_flag").put("new_password", p1), accessToken) { flagCode, _ ->
                    setBusy(save, false)
                    if (flagCode in 200..299) {
                        toast("Password changed successfully.")
                        loadMerchant()
                    } else {
                        toast("Password changed. Please sign out and contact platform support to finish account activation.")
                    }
                }
            }
        }
    }

    private fun createMerchant(name: String, phone: String, email: String) {
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val businessType = field("Business type (e.g. Retail, Restaurant)", false)
        val address = field("Shop address", false)
        val city = field("City", false)
        val state = field("State", false)
        val pincode = field("PIN code", false)
        val upi = field("Merchant UPI ID (optional)", false)
        form.addView(businessType); form.addView(address); form.addView(city)
        form.addView(state); form.addView(pincode); form.addView(upi)
        // Collect onboarding details on a dedicated screen.
        baseScreen("Set up your shop", "These details help create your merchant profile.")
        val panel = card()
        panel.addView(label("Business details", 18, ink, true))
        panel.addView(form)
        val save = actionButton("Save business profile")
        panel.addView(save)
        content.addView(panel)
        save.setOnClickListener {
            if (address.text.isNotBlank() && city.text.isBlank()) {
                toast("Please enter your city.")
                return@setOnClickListener
            }
            setBusy(save, true)
            val data = JSONObject()
                .put("p_business_name", name)
                .put("p_business_type", businessType.text.toString().ifBlank { "other" })
                .put("p_contact_name", name)
                .put("p_phone", phone)
                .put("p_email", email)
                .put("p_address", address.text.toString())
                .put("p_city", city.text.toString())
                .put("p_state", state.text.toString())
                .put("p_pincode", pincode.text.toString())
                .put("p_upi_id", upi.text.toString())
            request("/rest/v1/rpc/create_merchant_account", "POST", data, accessToken) { code, body ->
                setBusy(save, false)
                if (code in 200..299) {
                    val id = body.trim().trim('"')
                    merchantId = id
                    merchantName = name
                    merchantUpi = upi.text.toString().trim()
                    prefs.edit().putString("merchant_id", id).putString("merchant_name", name).apply()
                    showDashboard()
                } else {
                    toast(errorMessage(body, "Could not save business profile"))
                }
            }
        }
    }

    private fun refreshSession(done: (Boolean) -> Unit) {
        val refreshToken = prefs.getString("refresh_token", null)
        if (refreshToken.isNullOrBlank()) {
            done(false)
            return
        }
        val payload = JSONObject().put("refresh_token", refreshToken)
        request("/auth/v1/token?grant_type=refresh_token", "POST", payload, null) { code, body ->
            if (code in 200..299) {
                try {
                    val obj = JSONObject(body)
                    val newAccess = obj.optString("access_token")
                    val newRefresh = obj.optString("refresh_token", refreshToken)
                    val newUserId = obj.optJSONObject("user")?.optString("id").orEmpty()
                    if (newAccess.isNotBlank()) {
                        accessToken = newAccess
                        if (newUserId.isNotBlank()) userId = newUserId
                        prefs.edit()
                            .putString("access_token", newAccess)
                            .putString("refresh_token", newRefresh)
                            .apply()
                        done(true)
                    } else done(false)
                } catch (_: Exception) {
                    done(false)
                }
            } else done(false)
        }
    }

    private fun loadMerchant(retriedAfterRefresh: Boolean = false) {
        val uid = userId ?: run { showAuth(); return }
        request("/rest/v1/merchants?select=id,business_name,city,upi_id,onboarding_status,account_status,phone,address,state,pincode,business_type&owner_user_id=eq.$uid&limit=1",
            "GET", null, accessToken) { code, body ->
            if (code in 200..299) {
                val arr = JSONArray(body)
                if (arr.length() > 0) {
                    val m = arr.getJSONObject(0)
                    merchantId = m.optString("id")
                    merchantUpi = m.optString("upi_id", "")
                    merchantStatus = m.optString("onboarding_status", "submitted")
                    merchantName = m.optString("business_name", "My business")
                    prefs.edit().putString("merchant_id", merchantId).putString("merchant_name", merchantName).apply()
                    showDashboard()
                } else {
                    val pendingName = prefs.getString("pending_business_name", "My Business") ?: "My Business"
                    val pendingPhone = prefs.getString("pending_phone", "") ?: ""
                    val pendingEmail = prefs.getString("pending_email", "") ?: ""
                    createMerchant(pendingName.ifBlank { "My Business" }, pendingPhone, pendingEmail)
                }
            } else {
                if (code == 401 && !retriedAfterRefresh) {
                    refreshSession { refreshed ->
                        if (refreshed) loadMerchant(retriedAfterRefresh = true)
                        else {
                            toast("Session expired. Please sign in again.")
                            signOut()
                        }
                    }
                } else if (code == 401) {
                    toast("Session expired. Please sign in again.")
                    signOut()
                } else {
                    toast(errorMessage(body, "Unable to load merchant profile"))
                }
            }
        }
    }

    private fun showEditProfile() {
        val mid = merchantId ?: return
        request("/rest/v1/merchants?select=business_name,business_type,phone,address,city,state,pincode,upi_id&id=eq.$mid", "GET", null, accessToken) { code, body ->
            if (code !in 200..299) {
                toast("Could not open business profile.")
                return@request
            }
            val arr = JSONArray(body)
            if (arr.length() == 0) {
                toast("Merchant profile not found.")
                return@request
            }
            val current = arr.getJSONObject(0)
            baseScreen("Business profile", "Keep your shop details and QR destination up to date.")
            val panel = card()
            val name = field("Business name", false).apply { setText(current.optString("business_name")) }
            val type = field("Business type", false).apply { setText(current.optString("business_type")) }
            val phone = field("Mobile number", false).apply { setText(current.optString("phone")) }
            val address = field("Shop address", false).apply { setText(current.optString("address")) }
            val city = field("City", false).apply { setText(current.optString("city")) }
            val state = field("State", false).apply { setText(current.optString("state")) }
            val pin = field("PIN code", false).apply { setText(current.optString("pincode")) }
            val upi = field("Merchant UPI ID", false).apply { setText(current.optString("upi_id")) }
            panel.addView(label("Edit details", 18, ink, true))
            listOf(name, type, phone, address, city, state, pin, upi).forEach { panel.addView(it) }
            val save = actionButton("Save changes")
            panel.addView(save)
            content.addView(panel)
            save.setOnClickListener {
                if (name.text.toString().trim().length < 2) {
                    toast("Business name must contain at least 2 characters.")
                    return@setOnClickListener
                }
                val data = JSONObject()
                    .put("business_name", name.text.toString().trim())
                    .put("business_type", type.text.toString().trim().ifBlank { "other" })
                    .put("phone", phone.text.toString().trim())
                    .put("address", address.text.toString().trim())
                    .put("city", city.text.toString().trim())
                    .put("state", state.text.toString().trim())
                    .put("pincode", pin.text.toString().trim())
                    .put("upi_id", upi.text.toString().trim())
                setBusy(save, true)
                request("/rest/v1/merchants?id=eq.$mid", "PATCH", data, accessToken) { updateCode, _ ->
                    setBusy(save, false)
                    if (updateCode in 200..299) {
                        merchantName = name.text.toString().trim()
                        merchantUpi = upi.text.toString().trim()
                        prefs.edit().putString("merchant_name", merchantName).apply()
                        toast("Business profile updated.")
                        loadMerchant()
                    } else {
                        toast("Profile update failed. Please retry.")
                    }
                }
            }
        }
    }

    private fun saveSoundboxPreference(field: String, value: Any) {
        val mid = merchantId ?: return
        val payload = JSONObject().put(field, value)
        request("/rest/v1/soundbox_preferences?merchant_id=eq.$mid", "PATCH", payload, accessToken) { code, _ ->
            if (code !in 200..299) toast("Could not save soundbox setting.")
        }
    }

    private fun loadSoundboxPreferences(
        enabled: CheckBox,
        amount: CheckBox,
        payer: CheckBox,
        repeat: CheckBox,
        language: TextView
    ) {
        val mid = merchantId ?: return
        request("/rest/v1/soundbox_preferences?select=enabled,voice_language,announce_amount,announce_payer,repeat_announcement&merchant_id=eq.$mid&limit=1", "GET", null, accessToken) { code, body ->
            if (code !in 200..299) return@request
            val rows = JSONArray(body)
            if (rows.length() == 0) return@request
            val row = rows.getJSONObject(0)
            val voice = row.optString("voice_language", "hi-IN")
            enabled.isChecked = row.optBoolean("enabled", true)
            amount.isChecked = row.optBoolean("announce_amount", true)
            payer.isChecked = row.optBoolean("announce_payer", false)
            repeat.isChecked = row.optBoolean("repeat_announcement", false)
            language.text = if (voice == "en-IN") "Voice language: English" else "Voice language: Hindi"
            enabled.setOnCheckedChangeListener { _, checked -> saveSoundboxPreference("enabled", checked) }
            amount.setOnCheckedChangeListener { _, checked -> saveSoundboxPreference("announce_amount", checked) }
            payer.setOnCheckedChangeListener { _, checked -> saveSoundboxPreference("announce_payer", checked) }
            repeat.setOnCheckedChangeListener { _, checked -> saveSoundboxPreference("repeat_announcement", checked) }
            language.setOnClickListener {
                val next = if (language.text.toString().contains("Hindi")) "en-IN" else "hi-IN"
                saveSoundboxPreference("voice_language", next)
                language.text = if (next == "en-IN") "Voice language: English" else "Voice language: Hindi"
                tts?.language = Locale(if (next == "en-IN") "en" else "hi", "IN")
            }
        }
    }

    private fun showDashboard() {
        baseScreen("Good to see you.", merchantName.ifBlank { "Merchant dashboard" })
        val hero = card()
        hero.addView(label("PAYMENT SOUND BOX", 12, green, true))
        hero.addView(label("Your counter. Your control.", 23, ink, true))
        hero.addView(label("Live payment verification is not connected yet.", 14, muted, false))
        hero.addView(space(8))
        hero.addView(pill("PROVIDER NOT CONNECTED", Color.rgb(255, 244, 220), Color.rgb(137, 91, 15)))
        content.addView(hero)
        content.addView(space(12))
        val profile = card()
        profile.addView(label("Merchant profile", 18, ink, true))
        profile.addView(label(merchantName, 16, ink, true))
        profile.addView(label("Merchant ID: ${merchantId ?: "—"}", 11, muted, false))
        profile.addView(label("Account status: ${merchantStatus.replace('_', ' ').uppercase(Locale.getDefault())}", 13, muted, false))
        val editProfile = textButton("Edit business profile")
        profile.addView(editProfile)
        editProfile.setOnClickListener { showEditProfile() }
        content.addView(profile)
        content.addView(space(12))

        val verification = card()
        verification.addView(label("Shop verification", 18, ink, true))
        val verificationStatus = label("Checking verification status…", 14, muted, false)
        verification.addView(verificationStatus)
        val verifyButton = actionButton("Submit shop for verification")
        verification.addView(verifyButton)
        verifyButton.setOnClickListener { showVerificationForm() }
        content.addView(verification)
        loadVerificationStatus(verificationStatus, verifyButton)
        content.addView(space(12))

        val providerCard = card()
        providerCard.addView(label("Payment provider setup", 18, ink, true))
        providerCard.addView(note("Each shop connects its own authorised provider account. Never enter provider passwords, API secrets or UPI PINs in this app."))
        val providerStatus = label("No provider connection request yet.", 13, muted, false)
        providerCard.addView(providerStatus)
        val connectProvider = actionButton("Request provider connection")
        providerCard.addView(connectProvider)
        connectProvider.setOnClickListener { requestProviderConnection() }
        content.addView(providerCard)
        loadProviderConnection(providerStatus)
        content.addView(space(12))

        val qrCard = card()
        qrCard.addView(label("Your shop QR", 18, ink, true))
        if (merchantUpi.isNotBlank() && merchantUpi.contains("@")) {
            qrCard.addView(label("Customers can scan this static UPI QR in their UPI app.", 13, muted, false))
            try {
                val payload = "upi://pay?pa=" + URLEncoder.encode(merchantUpi, "UTF-8") +
                    "&pn=" + URLEncoder.encode(merchantName, "UTF-8") + "&cu=INR"
                val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
                val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 640, 640, hints)
                val pixels = IntArray(640 * 640)
                for (y in 0 until 640) for (x in 0 until 640) {
                    pixels[y * 640 + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
                val bitmap = android.graphics.Bitmap.createBitmap(640, 640, android.graphics.Bitmap.Config.ARGB_8888)
                bitmap.setPixels(pixels, 0, 640, 0, 0, 640, 640)
                qrCard.addView(ImageView(this).apply {
                    setImageBitmap(bitmap)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    layoutParams = LinearLayout.LayoutParams(-1, dp(250))
                })
                qrCard.addView(label("UPI ID: $merchantUpi", 13, ink, true))
            } catch (_: Exception) {
                qrCard.addView(label("QR could not be generated. Check your UPI ID.", 13, muted, false))
            }
        } else {
            qrCard.addView(label("Add a valid merchant UPI ID during onboarding to display your static QR.", 13, muted, false))
        }
        qrCard.addView(note("Static QR only. A successful scan or payment is not verified by ZM PayBox."))
        content.addView(qrCard)
        content.addView(space(12))
        val sound = card()
        sound.addView(label("Soundbox settings", 18, ink, true))
        sound.addView(label("Announcement will only play for payments verified by an authorised payment provider.", 13, muted, false))
        val test = actionButton("Test speaker")
        sound.addView(test)
        test.setOnClickListener { tts?.speak("ZM PayBox speaker test. This is not a payment confirmation.", TextToSpeech.QUEUE_FLUSH, null, "paybox-test") }
        val announceEnabled = CheckBox(this).apply { text = "Enable soundbox announcements"; setTextColor(ink) }
        val announceAmount = CheckBox(this).apply { text = "Speak payment amount"; setTextColor(ink) }
        val announcePayer = CheckBox(this).apply { text = "Speak payer name when available"; setTextColor(ink) }
        val repeatAnnouncement = CheckBox(this).apply { text = "Repeat announcement"; setTextColor(ink) }
        val language = textButton("Voice language: Hindi")
        sound.addView(announceEnabled)
        sound.addView(announceAmount)
        sound.addView(announcePayer)
        sound.addView(repeatAnnouncement)
        sound.addView(language)
        loadSoundboxPreferences(announceEnabled, announceAmount, announcePayer, repeatAnnouncement, language)
        val settings = textButton("Open Android app settings")
        sound.addView(settings)
        settings.setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        content.addView(sound)
        content.addView(space(12))
        val activity = card()
        activity.addView(label("Recent payments", 18, ink, true))
        activity.addView(label("Verified transactions from your payment provider will appear here.", 13, muted, false))
        val refresh = textButton("Refresh transactions")
        activity.addView(refresh)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        activity.addView(rows)
        content.addView(activity)
        refresh.setOnClickListener { loadTransactions(rows) }
        loadTransactions(rows)
        content.addView(space(12))
        val logout = textButton("Sign out")
        content.addView(logout)
        logout.setOnClickListener { signOut() }
        content.addView(space(12))
        content.addView(note("No demo payments are added. Customer payments are not confirmed from SMS or screenshots. Connect an authorised payment provider before using this as a live payment soundbox."))
    }

    private fun loadVerificationStatus(target: TextView, button: Button) {
        val mid = merchantId ?: return
        request("/rest/v1/merchant_verification_requests?select=status,review_note,submitted_at&merchant_id=eq.$mid&order=submitted_at.desc&limit=1", "GET", null, accessToken) { code, body ->
            if (code !in 200..299) {
                target.text = "Verification status unavailable. Please refresh."
                return@request
            }
            val rows = JSONArray(body)
            if (rows.length() == 0) {
                target.text = "Not submitted. Submit your shop details for review."
                button.isEnabled = true
            } else {
                val row = rows.getJSONObject(0)
                val state = row.optString("status", "pending")
                target.text = "Status: ${state.replace('_', ' ').uppercase(Locale.getDefault())}" +
                    row.optString("review_note").takeIf { it.isNotBlank() }?.let { "\\nAdmin note: $it" }.orEmpty()
                button.isEnabled = state != "pending"
                button.text = if (state == "pending") "Verification under review" else "Submit / update verification"
            }
        }
    }

    private fun showVerificationForm() {
        val mid = merchantId ?: return
        request("/rest/v1/merchants?select=business_name,contact_name,phone,address,city,state,pincode,business_type,email&id=eq.$mid", "GET", null, accessToken) { code, body ->
            if (code !in 200..299 || JSONArray(body).length() == 0) {
                toast("Could not load shop details.")
                return@request
            }
            val shop = JSONArray(body).getJSONObject(0)
            baseScreen("Verify your shop", "Submit accurate business details for platform review.")
            val panel = card()
            val legalName = field("Legal / shop name", false).apply { setText(shop.optString("business_name")) }
            val contact = field("Owner / contact person", false).apply { setText(shop.optString("contact_name")) }
            val phone = field("Contact mobile number", false).apply { setText(shop.optString("phone")) }
            val category = field("Business category", false).apply { setText(shop.optString("business_type")) }
            val address = field("Full shop address", false).apply { setText(shop.optString("address")) }
            val city = field("City / town", false).apply { setText(shop.optString("city")) }
            val state = field("State", false).apply { setText(shop.optString("state")) }
            val pin = field("PIN code", false).apply { setText(shop.optString("pincode")) }
            val registration = Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                    listOf("No registration document", "GSTIN", "Udyam", "Shop licence", "Other business registration"))
            }
            val registrationRef = field("Registration number (optional)", false)
            panel.addView(label("Shop details", 18, ink, true))
            listOf(legalName, contact, phone, category, address, city, state, pin).forEach { panel.addView(it) }
            panel.addView(label("Business registration type", 13, muted, true))
            panel.addView(registration)
            panel.addView(registrationRef)
            panel.addView(note("Do not submit Aadhaar numbers, bank passwords, UPI PINs or payment-provider secrets here. Only provide business details you are authorised to share."))
            val submit = actionButton("Submit for verification")
            panel.addView(submit)
            content.addView(panel)
            submit.setOnClickListener {
                val required = listOf(legalName, contact, phone, category, address, city, state, pin)
                if (required.any { it.text.toString().trim().isBlank() }) {
                    toast("Please complete all required shop details.")
                    return@setOnClickListener
                }
                val registrationType = when (registration.selectedItemPosition) {
                    1 -> "gstin"
                    2 -> "udyam"
                    3 -> "shop_license"
                    4 -> "other"
                    else -> "none"
                }
                val payload = JSONObject()
                    .put("merchant_id", mid)
                    .put("submitted_by", userId)
                    .put("legal_business_name", legalName.text.toString().trim())
                    .put("contact_name", contact.text.toString().trim())
                    .put("contact_phone", phone.text.toString().trim())
                    .put("business_category", category.text.toString().trim())
                    .put("address", address.text.toString().trim())
                    .put("city", city.text.toString().trim())
                    .put("state", state.text.toString().trim())
                    .put("pincode", pin.text.toString().trim())
                    .put("registration_type", registrationType)
                    .put("registration_reference", registrationRef.text.toString().trim().ifBlank { JSONObject.NULL })
                    .put("status", "pending")
                setBusy(submit, true)
                request("/rest/v1/merchant_verification_requests", "POST", payload, accessToken) { saveCode, saveBody ->
                    setBusy(submit, false)
                    if (saveCode in 200..299) {
                        toast("Shop verification submitted. Our team will review it.")
                        showDashboard()
                    } else {
                        toast(errorMessage(saveBody, "Could not submit verification. Check if a request is already pending."))
                    }
                }
            }
        }
    }

    private fun loadProviderConnection(target: TextView) {
        val mid = merchantId ?: return
        request("/rest/v1/merchant_provider_connections?select=provider_code,connection_status&merchant_id=eq.$mid&order=created_at.desc&limit=1", "GET", null, accessToken) { code, body ->
            if (code !in 200..299) return@request
            val rows = JSONArray(body)
            if (rows.length() > 0) {
                val row = rows.getJSONObject(0)
                target.text = "${row.optString("provider_code").uppercase(Locale.getDefault())}: ${row.optString("connection_status").replace('_', ' ')}"
            }
        }
    }

    private fun requestProviderConnection() {
        val mid = merchantId ?: return
        val providers = arrayOf("Razorpay", "Cashfree", "PhonePe", "Paytm")
        android.app.AlertDialog.Builder(this)
            .setTitle("Choose payment provider")
            .setItems(providers) { _, which ->
                val code = providers[which].lowercase(Locale.getDefault())
                val payload = JSONObject()
                    .put("merchant_id", mid)
                    .put("provider_code", code)
                    .put("connection_status", "pending")
                request("/rest/v1/merchant_provider_connections", "POST", payload, accessToken) { saveCode, saveBody ->
                    if (saveCode in 200..299) {
                        toast("Connection request saved. Provider authorisation is not active yet.")
                        showDashboard()
                    } else {
                        toast(errorMessage(saveBody, "Could not save provider request."))
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadTransactions(target: LinearLayout) {
        val mid = merchantId ?: return
        request("/rest/v1/payment_transactions?select=id,amount_paise,status,payer_name,upi_reference,created_at&merchant_id=eq.$mid&order=created_at.desc&limit=20",
            "GET", null, accessToken) { code, body ->
            target.removeAllViews()
            if (code in 200..299) {
                val rows = JSONArray(body)
                if (rows.length() == 0) {
                    target.addView(label("No verified payments yet.", 14, muted, false))
                } else {
                    for (i in 0 until rows.length()) {
                        val row = rows.getJSONObject(i)
                        val amount = row.optLong("amount_paise") / 100.0
                        val state = row.optString("status").uppercase(Locale.getDefault())
                        target.addView(label("₹%.2f  •  %s".format(Locale.US, amount, state), 15, ink, true))
                        target.addView(space(5))
                    }
                }
            } else {
                target.addView(label("Could not load payments right now.", 13, muted, false))
            }
        }
    }

    private fun request(path: String, method: String, body: JSONObject?, token: String?, done: (Int, String) -> Unit) {
        io.execute {
            var code = 0
            var response = ""
            try {
                val conn = (URL(apiUrl + path).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 15000
                    readTimeout = 15000
                    setRequestProperty("apikey", apiKey)
                    setRequestProperty("Accept", "application/json")
                    if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
                    if (body != null) {
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                    }
                }
                code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                response = stream?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
            } catch (e: Exception) {
                response = e.message ?: "Network error"
            }
            runOnUiThread { done(code, response) }
        }
    }

    private fun signOut() {
        prefs.edit().clear().apply()
        accessToken = null; userId = null; merchantId = null; merchantName = ""; merchantUpi = ""
        isSignup = false
        showAuth()
    }

    private fun errorMessage(body: String, fallback: String): String = try {
        val obj = JSONObject(body)
        obj.optString("msg").ifBlank { obj.optString("message").ifBlank { obj.optString("error_description").ifBlank { fallback } } }
    } catch (_: Exception) { fallback }

    private fun setBusy(button: Button, busy: Boolean) {
        button.isEnabled = !busy
        button.alpha = if (busy) 0.65f else 1f
        if (busy) status.text = "Please wait…"
        else status.text = "Secure connection • Supabase"
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = rounded(Color.WHITE, dp(18), Color.rgb(232, 237, 234))
    }

    private fun field(hintText: String, password: Boolean): EditText = EditText(this).apply {
        hint = hintText
        textSize = 15f
        setTextColor(ink)
        setHintTextColor(muted)
        setSingleLine(true)
        inputType = if (password) 129 else if (hintText.contains("Email")) 33 else 1
        background = rounded(Color.rgb(247, 249, 248), dp(12), Color.rgb(226, 233, 229))
        setPadding(dp(13), dp(10), dp(13), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(9) }
    }

    private fun actionButton(text: String): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 15f
        setTextColor(Color.WHITE)
        background = rounded(green, dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, dp(52))
    }

    private fun textButton(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(green)
        gravity = Gravity.CENTER
        setPadding(0, dp(14), 0, dp(8))
    }

    private fun note(text: String): TextView = label(text, 12, muted, false).apply {
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun pill(text: String, bg: Int, fg: Int): TextView = label(text, 11, fg, true).apply {
        background = rounded(bg, dp(20))
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }

    private fun space(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(h))
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        io.shutdown()
        super.onDestroy()
    }
}
