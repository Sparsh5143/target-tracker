package com.sparsh.target.capture

import com.sparsh.target.data.EntryType
import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedTxn(val amountPaise: Long, val direction: EntryType, val merchant: String)

/** Pure-Kotlin parser for bank / UPI / merchant notification text. No network, no Android classes. */
object TransactionParser {

    private const val NUM = "([0-9]{1,3}(?:,[0-9]{2,3})+(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)"

    /** "₹1,250.50", "Rs. 500", "INR 2000", "Rs500" */
    private val PREFIXED = Regex("(?i)(?<![A-Za-z])(?:₹|INR|Rs\\.?)\\s*$NUM")

    /** "500 INR", "1,200.00 Rs" */
    private val SUFFIXED = Regex("(?i)(?<![0-9,.])$NUM\\s*(?:INR|Rs\\.?|₹)(?![A-Za-z])")

    private val BALANCE_CONTEXT = Regex("(?i)(bal|balance|limit|available|avl|outstanding|min(imum)?\\s+due|total\\s+due)")

    private val REJECT = Regex(
        "(?i)\\b(otp|one[- ]time|requested|request(s)?\\s+(you|money|payment)|collect\\s+request|" +
            "will\\s+be\\s+debited|to\\s+be\\s+debited|is\\s+due|due\\s+on|due\\s+by|failed|declined|" +
            "unsuccessful|offer|cashback\\s+of|apply\\s+now|pre-approved|loan|emi\\s+due|reminder|" +
            "bill\\s+generated|statement)\\b",
    )

    private val CREDIT = Regex(
        "(?i)\\b(credited|received|deposited|credit\\s+of|added\\s+to\\s+(?:your\\s+)?(?:a/c|account|wallet)|" +
            "payment\\s+from|paid\\s+you|sent\\s+you|refunded|settled|settlement|payout)\\b",
    )

    private val DEBIT = Regex(
        "(?i)\\b(debited|paid|spent|withdrawn|purchase|purchased|sent\\s+to|transferred\\s+to|" +
            "charged|deducted|auto-?debit|payment\\s+to)\\b",
    )

    private const val NAME = "([A-Za-z0-9][A-Za-z0-9@&._'\\- ]{1,38}?)"
    private const val END =
        "(?=\\s+(?:on|via|using|ref|upi|for|from|through|with|a/c|ac|avl|bal|is|has|was|credited|debited)\\b|[.,;(\\n]|\$)"

    private val DEBIT_MERCHANT = Regex(
        "(?i)\\b(?:paid\\s+to|sent\\s+to|transferred\\s+to|payment\\s+to|spent\\s+at|paid\\s+at|towards|to|at)\\s+(?:VPA\\s+)?$NAME$END",
    )
    private val CREDIT_MERCHANT = Regex(
        "(?i)\\b(?:received\\s+from|credited\\s+by|payment\\s+from|from|by)\\s+(?:VPA\\s+)?$NAME$END",
    )

    private val BAD_MERCHANT = Regex("(?i)^(your|a/c|ac|account|bank|upi|x{2,}|rs|inr|the)\\b|^[0-9\\-/ ]+$|x{3,}")

    fun toPaise(raw: String): Long =
        BigDecimal(raw.replace(",", "")).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()

    private fun findAmount(text: String): Long? {
        val hits = (PREFIXED.findAll(text) + SUFFIXED.findAll(text)).sortedBy { it.range.first }
        for (m in hits) {
            // Look only at the few characters just before the amount, and not across a sentence break.
            val raw = text.substring(maxOf(0, m.range.first - 18), m.range.first)
            val ctx = raw.substringAfterLast(". ", raw)
            if (BALANCE_CONTEXT.containsMatchIn(ctx)) continue
            val paise = runCatching { toPaise(m.groupValues[1]) }.getOrNull() ?: continue
            if (paise > 0) return paise
        }
        return null
    }

    private fun findDirection(text: String): EntryType? {
        val credit = CREDIT.find(text)?.range?.first
        val debit = DEBIT.find(text)?.range?.first
        return when {
            credit == null && debit == null -> null
            credit == null -> EntryType.EXPENSE
            debit == null -> EntryType.REVENUE
            credit <= debit -> EntryType.REVENUE
            else -> EntryType.EXPENSE
        }
    }

    private fun findMerchant(text: String, direction: EntryType): String? {
        val re = if (direction == EntryType.REVENUE) CREDIT_MERCHANT else DEBIT_MERCHANT
        for (m in re.findAll(text)) {
            val name = m.groupValues[1].trim().trimEnd('.', '-', ' ')
            if (name.length >= 2 && !BAD_MERCHANT.containsMatchIn(name)) return name
        }
        return null
    }

    /**
     * @param title notification title (used as merchant fallback)
     * @param body notification body text
     * @return null when the text is not a completed money movement
     */
    fun parse(title: String, body: String): ParsedTxn? {
        val full = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        if (full.isBlank()) return null
        if (REJECT.containsMatchIn(full)) return null
        val amount = findAmount(full) ?: return null
        val direction = findDirection(full) ?: return null
        val merchant = findMerchant(full, direction)
            ?: title.trim().takeIf { it.isNotEmpty() && !it.any(Char::isDigit) && it.length <= 40 }
            ?: "Unknown"
        return ParsedTxn(amount, direction, merchant)
    }
}

/** Decides which apps' notifications are worth parsing. */
object SourceFilter {
    private val EXACT = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.oneplus.mms",
        "com.google.android.apps.nbu.paisa.user",
        "net.one97.paytm",
        "com.phonepe.app",
        "in.org.npci.upiapp",
        "com.dreamplug.androidapp",
    )

    private val HINTS = listOf(
        "razorpay", "stripe", "paytm", "phonepe", "paisa", "upi", "bhim", "bank", "sbi", "hdfc", "icici",
        "axis", "kotak", "yesbank", "pnb", "canara", "idfc", "indusind", "federal", "rbl", "mobikwik",
        "freecharge", "payu", "cashfree", "instamojo", "pinelabs", "yono", "cred",
    )

    fun isFinancial(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p in EXACT || HINTS.any { p.contains(it) }
    }
}
