package bg.vhodhub.shared.util

/** Money is always Long minor units (euro cents); formatting/parsing happen only at the UI edge. */
object Money {
    private const val NBSP = "\u00A0"

    /** 123456 -> "1 234,56 €" (Bulgarian grouping/decimal comma, non-breaking spaces). */
    fun format(minor: Long, currency: String = "EUR"): String {
        val neg = minor < 0
        val abs = if (neg) -minor else minor
        val grouped = (abs / 100).toString().reversed().chunked(3).joinToString(NBSP).reversed()
        val cents = (abs % 100).toString().padStart(2, '0')
        val symbol = when (currency) { "EUR" -> "€"; "BGN" -> "лв."; else -> currency }
        return (if (neg) "-" else "") + grouped + "," + cents + NBSP + symbol
    }

    /** "12,5" / "12.50" / "12" -> minor units; null if not a valid positive amount with <= 2 decimals. */
    fun parseToMinor(input: String): Long? {
        val s = input.trim().replace(',', '.')
        if (!Regex("""\d{1,9}(\.\d{1,2})?""").matches(s)) return null
        val parts = s.split('.')
        val cents = parts.getOrNull(1)?.padEnd(2, '0')?.toLong() ?: 0L
        return parts[0].toLong() * 100 + cents
    }
}
