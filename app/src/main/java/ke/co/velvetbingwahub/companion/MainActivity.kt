package ke.co.velvetbingwahub.companion

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var vault: SecretVault
    private lateinit var hubUrl: EditText
    private lateinit var till: EditText
    private lateinit var deviceKey: EditText
    private lateinit var message: EditText
    private lateinit var preview: TextView
    private lateinit var status: TextView
    private var parsed: ParsedPayment? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vault = SecretVault(this)
        buildScreen()
        acceptSharedText(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptSharedText(intent)
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 36, 40, 40)
        }
        scroll.addView(panel)
        setContentView(scroll)

        panel.addView(text("VELVET BINGWA COMPANION", 22, true))
        panel.addView(text("Share an M-Pesa confirmation message into this app, check the details, then submit it to your own Hub account.", 15))
        panel.addView(text("Hub HTTPS address", 14, true))
        hubUrl = edit("https://your-hub-domain.example")
        panel.addView(hubUrl)
        panel.addView(text("Your agent Till number", 14, true))
        till = edit("Enter your Till number")
        panel.addView(till)
        panel.addView(text("Companion device key", 14, true))
        deviceKey = edit("Paste the key created in your agent dashboard")
        deviceKey.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        deviceKey.setText(vault.read())
        panel.addView(deviceKey)
        panel.addView(Button(this).apply {
            text = "Save secure settings"
            setOnClickListener {
                vault.save(deviceKey.text.toString().trim())
                getPreferences(MODE_PRIVATE).edit()
                    .putString("hub_url", hubUrl.text.toString().trim())
                    .putString("till", till.text.toString().trim()).apply()
                status.text = "Settings saved. Device key is encrypted with Android Keystore."
            }
        })
        val saved = getPreferences(MODE_PRIVATE)
        hubUrl.setText(saved.getString("hub_url", ""))
        till.setText(saved.getString("till", ""))

        panel.addView(text("M-Pesa confirmation message", 14, true))
        message = EditText(this).apply {
            hint = "Paste a received-payment confirmation, or share it from your SMS app"
            minLines = 4
            gravity = android.view.Gravity.TOP
        }
        panel.addView(message, ViewGroup.LayoutParams(-1, 300))
        panel.addView(Button(this).apply {
            text = "Read and preview payment"
            setOnClickListener { previewPayment() }
        })
        preview = text("No payment preview yet.", 15)
        panel.addView(preview)
        panel.addView(Button(this).apply {
            text = "Submit payment for agent review"
            setOnClickListener { submitPayment() }
        })
        status = text("Not connected. Configure your Hub URL, Till and device key first.", 14)
        panel.addView(status)
        panel.addView(text(
            "Important: this app does not read your SMS inbox automatically, does not ask for your M-Pesa PIN, does not initiate STK Push, and does not buy or deliver bundles. A shared SMS is an unverified claim until checked by the agent or an authorised payment source.",
            13
        ))
    }

    private fun acceptSharedText(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (shared.isNotBlank() && ::message.isInitialized) {
                message.setText(shared)
                previewPayment()
            }
        }
    }

    private fun previewPayment() {
        val found = PaymentSmsParser.parse(message.text.toString())
        parsed = found
        preview.text = if (found == null) {
            "Could not safely extract receipt, whole-KSh amount and Kenyan payer phone. Check the message or use the dashboard review process."
        } else {
            "Extracted details (please verify):\nReceipt: ${found.receipt}\nAmount: KSh ${found.amountKes}\nPayer phone: ${found.payerPhone}\nTill: ${till.text.toString().trim()}"
        }
    }

    private fun submitPayment() {
        val payment = parsed ?: run {
            status.text = "Preview a valid received-payment message first."
            return
        }
        val base = hubUrl.text.toString().trim().trimEnd('/')
        val tillValue = till.text.toString().trim()
        val key = deviceKey.text.toString().trim()
        if (!base.startsWith("https://") || base.length < 12) {
            status.text = "Enter your real Hub address beginning with https://."
            return
        }
        if (tillValue.isBlank() || key.length < 32) {
            status.text = "Till number and valid device key are required."
            return
        }
        vault.save(key)
        getPreferences(MODE_PRIVATE).edit()
            .putString("hub_url", base).putString("till", tillValue).apply()
        status.text = "Submitting securely…"
        val body = JSONObject().apply {
            put("mpesa_receipt", payment.receipt)
            put("amount_kes", payment.amountKes)
            put("payer_phone", payment.payerPhone)
            put("till_number", tillValue)
        }.toString()

        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$base/api/companion/payment-events").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("X-VBH-Device-Key", key)
                }
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = try { JSONObject(response) } catch (_: Exception) { JSONObject() }
                runOnUiThread {
                    status.text = if (code in 200..299) {
                        if (json.optBoolean("duplicate", false)) {
                            "This receipt was already recorded. No duplicate payment event was created."
                        } else {
                            "Submitted. Hub status: ${json.optString("status", "recorded")}. This is not proof of payment and does not mean a bundle was purchased."
                        }
                    } else {
                        "Hub rejected the submission (HTTP $code): ${json.optString("detail", response.take(240))}"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Connection failed: ${e.message ?: "check internet and Hub URL"}" }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun text(value: String, size: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(0xFF17231F.toInt())
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 16, 0, 12)
        }

    private fun edit(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setSingleLine(true)
        textSize = 16f
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
