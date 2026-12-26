package com.paisapulse.app.data.utils

data class ParsedTransaction(
    val amount: Double,
    val merchant: String,
    val category: String,
    val isExpense: Boolean,
    val date: Long = System.currentTimeMillis(),
    val confidence: Double = 0.70
)

object SmsParser {

    private val transactionKeywords = listOf(
        "debited",
        "credited",
        "spent",
        "paid",
        "payment",
        "received",
        "withdrawn",
        "transferred"
    )

    private val amountRegex =
        Regex("""(?i)(rs\.?|inr|₹)\s*[0-9]""")

    private val extractAmountRegex =
        Regex("""(?i)(?:rs\.?|inr|₹|amt|amount)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""")

    private val excludedKeywords = listOf(
        "otp",
        "verification code",
        "one time password",
        "transaction failed",
        "payment failed"
    )

    private val debitKeywords = listOf(
        "debited",
        "spent",
        "paid",
        "withdrawn",
        "sent",
        "transferred to",
        "purchase",
        "used at"
    )

    private val creditKeywords = listOf(
        "credited",
        "received",
        "refund",
        "added to",
        "deposited"
    )

    private val merchantPatterns = listOf(
        Regex("""(?i)(?:at|to|vpa|info|towards|paid to|spent on)\s+([A-Za-z0-9\s&.\-]+?)\s+(?:on|ref|via|upi|bal|available|a/c|card|link|dated|\.|\$)"""),
        Regex("""(?i)vpa\s+([A-Za-z0-9.\-_@]+)"""),
        Regex("""(?i)spent\s+(?:rs\.?|inr|₹)?\s*[\d,.]+\s+at\s+([A-Za-z0-9\s&.\-]+?)(?:\s+on|\.|\s*$)""")
    )

    fun isLikelyTransaction(message: String): Boolean {
        val normalized = message.lowercase()

        if (excludedKeywords.any { normalized.contains(it) }) {
            return false
        }

        val hasTransactionKeyword =
            transactionKeywords.any { normalized.contains(it) }

        val hasAmount = amountRegex.containsMatchIn(message)

        return hasTransactionKeyword && hasAmount
    }

    fun parseTransaction(message: String): ParsedTransaction? {
        val match = extractAmountRegex.find(message) ?: return null
        val rawAmountStr = match.groupValues[1].replace(",", "")
        val amount = rawAmountStr.toDoubleOrNull() ?: return null

        if (amount <= 0 || !amount.isFinite()) return null

        val normalized = message.lowercase()

        val isExpense = when {
            creditKeywords.any { normalized.contains(it) } && debitKeywords.none { normalized.contains(it) } -> false
            else -> true
        }

        val merchant = extractMerchant(message)
        val category = determineCategory(merchant, normalized)

        return ParsedTransaction(
            amount = amount,
            merchant = merchant,
            category = category,
            isExpense = isExpense,
            date = System.currentTimeMillis(),
            confidence = 0.70
        )
    }

    private fun extractMerchant(message: String): String {
        for (pattern in merchantPatterns) {
            val match = pattern.find(message)
            if (match != null) {
                val candidate = match.groupValues[1].trim()
                if (candidate.length in 2..40 && !candidate.lowercase().startsWith("rs")) {
                    return candidate
                }
            }
        }

        val commonMerchants = listOf(
            "Zomato", "Swiggy", "Amazon", "Flipkart", "Uber", "Ola",
            "Myntra", "Ajio", "Paytm", "PhonePe", "Google Pay", "Blinkit",
            "Zepto", "Instamart", "Netflix", "Spotify", "BookMyShow", "IRCTC"
        )
        for (name in commonMerchants) {
            if (message.contains(name, ignoreCase = true)) {
                return name
            }
        }

        return "Unknown Merchant"
    }

    private fun determineCategory(merchant: String, normalizedText: String): String {
        val combined = "$merchant $normalizedText".lowercase()

        return when {
            listOf("zomato", "swiggy", "dining", "restaurant", "food", "dominos", "kfc", "mcdonald", "cafe", "starbucks", "blinkit", "zepto", "instamart").any { combined.contains(it) } -> "Food & Dining"
            listOf("uber", "ola", "rapido", "metro", "irctc", "fuel", "petrol", "diesel", "hpcl", "bpcl", "iocl", "shell", "cab", "transportation").any { combined.contains(it) } -> "Transportation"
            listOf("amazon", "flipkart", "myntra", "ajio", "retail", "store", "mall", "decathlon", "shopping").any { combined.contains(it) } -> "Shopping"
            listOf("electricity", "water", "gas", "recharge", "airtel", "jio", "vi", "vodafone", "bill", "bbps", "broadband", "wifi", "utility").any { combined.contains(it) } -> "Bills & Utilities"
            listOf("netflix", "spotify", "prime", "hotstar", "bookmyshow", "cinema", "movie", "youtube", "entertainment").any { combined.contains(it) } -> "Entertainment"
            listOf("salary", "dividend", "interest", "deposit", "cashback").any { combined.contains(it) } -> "Income"
            else -> "Other"
        }
    }
}
