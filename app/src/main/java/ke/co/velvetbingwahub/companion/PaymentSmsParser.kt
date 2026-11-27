package ke.co.velvetbingwahub.companion

data class ParsedPayment(
    val receipt: String,
    val amountKes: Int,
    val payerPhone: String
)

object PaymentSmsParser {
    private val receiptRegex = Regex("\\b([A-Z0-9]{6,16})\\b", RegexOption.IGNORE_CASE)
    // Safaricom Till confirmation variants: "Ksh55.00 received from" and
    // "You have received Ksh55.00". Only .00 is accepted because the API
    // currently represents amounts as whole KSh integers.
    private val tillAmountRegex = Regex(
        "(?i)\\b(?:PM)?KSH\\s*([0-9]{1,7})(?:\\.([0-9]{2}))?\\s+received\\s+from\\b"
    )
    private val youReceivedAmountRegex = Regex(
        "(?i)\\byou have received\\s+KSH\\s*([0-9]{1,7})(?:\\.([0-9]{2}))?\\b"
    )
    private val phoneRegex = Regex("(?<!\\d)(?:\\+?254|0)?[17]\\d{8}(?!\\d)")

    fun parse(message: String): ParsedPayment? {
        val clean = message.trim()
        if (clean.isEmpty()) return null
        val lower = clean.lowercase()
        if (!lower.contains("confirmed") || lower.contains(" sent to ")) return null

        val amountMatch = tillAmountRegex.find(clean) ?: youReceivedAmountRegex.find(clean) ?: return null
        val decimals = amountMatch.groupValues[2]
        if (decimals.isNotEmpty() && decimals != "00") return null
        val amount = amountMatch.groupValues[1].toIntOrNull() ?: return null
        if (amount !in 1..1_000_000) return null

        val phoneRaw = phoneRegex.findAll(clean)
            .map { it.value }
            .firstOrNull { normalizePhone(it).isNotEmpty() } ?: return null
        val phone = normalizePhone(phoneRaw)

        val receipt = receiptRegex.findAll(clean)
            .map { it.value.uppercase() }
            .firstOrNull { token ->
                token.length in 6..16 &&
                    token.any(Char::isLetter) &&
                    token.any(Char::isDigit) &&
                    !token.equals("MPESA", true)
            } ?: return null

        return ParsedPayment(receipt, amount, phone)
    }

    private fun normalizePhone(value: String): String {
        var digits = value.filter(Char::isDigit)
        if (digits.startsWith("0") && digits.length == 10) digits = "254" + digits.drop(1)
        if ((digits.startsWith("7") || digits.startsWith("1")) && digits.length == 9) digits = "254$digits"
        return if (digits.length == 12 && digits.startsWith("254")) digits else ""
    }
}
