package com.rez.notif.classify

/**
 * What the user keeps on a bank card in the app (like a bank app's "card details"): holder, card number,
 * account number, Sheba, a note. Typed by the user, or guessed from the account's SMS ([guess]).
 * Pure Kotlin, tested.
 */
data class AccountInfo(
    val holder: String = "",
    val card: String = "",
    val accountNo: String = "",
    val sheba: String = "",
    val note: String = "",
) {
    val isEmpty: Boolean get() = holder.isBlank() && card.isBlank() && accountNo.isBlank() && sheba.isBlank() && note.isBlank()

    companion object {
        private const val SEP = '\u0001'

        fun encode(i: AccountInfo): String = listOf(i.holder, i.card, i.accountNo, i.sheba, i.note).joinToString(SEP.toString()) { it.replace(SEP, ' ') }

        fun decode(s: String): AccountInfo {
            val f = s.split(SEP)
            return AccountInfo(f.getOrElse(0) { "" }, f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.getOrElse(3) { "" }, f.getOrElse(4) { "" })
        }

        private fun latin(s: String) = s.map { c -> if (c in '۰'..'۹') '0' + (c - '۰') else if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")

        /** Only the digits (Persian digits turned Latin). */
        fun digits(s: String): String = latin(s).filter { it.isDigit() }

        /** "6037991234567890" -> "6037 9912 3456 7890"; masked parts ("*") kept. */
        fun formatCard(card: String): String = latin(card).filter { it.isDigit() || it == '*' }.chunked(4).joinToString(" ")

        /** Middle 8 digits hidden: "6037 99** **** 7890". */
        fun maskCard(card: String): String {
            val d = latin(card).filter { it.isDigit() || it == '*' }
            if (d.length != 16) return formatCard(d)
            return formatCard(d.take(6) + "******" + d.takeLast(4))
        }

        /** Card number checksum (Luhn), as on every bank card. */
        fun cardValid(card: String): Boolean {
            val d = digits(card)
            if (d.length != 16) return false
            var sum = 0
            d.reversed().forEachIndexed { i, c ->
                var n = c - '0'
                if (i % 2 == 1) { n *= 2; if (n > 9) n -= 9 }
                sum += n
            }
            return sum % 10 == 0
        }

        /** "IR" + 24 digits with a correct check (ISO 13616, mod 97). Spaces and Persian digits are fine. */
        fun shebaValid(sheba: String): Boolean {
            val s = latin(sheba).uppercase().filter { it.isLetterOrDigit() }.let { if (it.startsWith("IR")) it else "IR$it" }
            if (s.length != 26 || !s.drop(2).all { it.isDigit() }) return false
            val moved = s.drop(4) + "1827" + s.substring(2, 4) // I=18, R=27
            return moved.fold(0) { acc, c -> (acc * 10 + (c - '0')) % 97 } == 1
        }

        fun formatSheba(sheba: String): String {
            val s = latin(sheba).uppercase().filter { it.isLetterOrDigit() }.let { if (it.isEmpty() || it.startsWith("IR")) it else "IR$it" }
            return s.chunked(4).joinToString(" ")
        }

        /** The bank of a card number or Sheba (Banks.CARD_PREFIX / SHEBA_CODE), or null. */
        fun bankId(info: AccountInfo): String? {
            val c = digits(info.card)
            if (c.length >= 6) Banks.CARD_PREFIX[c.take(6)]?.let { return it }
            val s = latin(info.sheba).uppercase().filter { it.isLetterOrDigit() }.removePrefix("IR")
            if (s.length >= 5) Banks.SHEBA_CODE[s.substring(2, 5)]?.let { return it }
            return null
        }

        private val ACCOUNT = Regex("حساب\\s*(?:شماره)?\\s*[:：]?\\s*([0-9][0-9.\\-]{6,24}[0-9])")
        private val DOTTED_LINE = Regex("^[0-9]{3}[.][0-9]{3,4}[.][0-9]{6,8}[.][0-9]$")
        private val MASKED_CARD = Regex("(?<![0-9])([0-9]{4})[- ]?([0-9]{2})[*xX]{2}[- ]?[*xX]{4}[- ]?([0-9]{4})(?![0-9])")

        /**
         * What the account's own messages tell: the account number written after "حساب" (the most common one) and
         * the masked card number whose last 4 are [last4]. Empty fields when nothing is sure.
         */
        fun guess(texts: List<String>, last4: String?): AccountInfo {
            val accounts = HashMap<String, Int>()
            val cards = HashMap<String, Int>()
            for (raw in texts) {
                val t = latin(Banks.normFa(raw))
                ACCOUNT.findAll(t).forEach { m -> accounts.merge(m.groupValues[1], 1, Int::plus) }
                // Pasargad writes the account alone on the first line: "205.800.12345678.1".
                DOTTED_LINE.find(t.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim())?.let { accounts.merge(it.value, 1, Int::plus) }
                MASKED_CARD.findAll(t).forEach { m ->
                    if (last4 == null || m.groupValues[3] == last4) cards.merge(m.groupValues[1] + m.groupValues[2] + "******" + m.groupValues[3], 1, Int::plus)
                }
            }
            return AccountInfo(
                card = cards.maxByOrNull { it.value }?.key.orEmpty(),
                accountNo = accounts.entries.filter { it.value >= 2 || accounts.size == 1 }.maxByOrNull { it.value }?.key.orEmpty(),
            )
        }
    }
}
