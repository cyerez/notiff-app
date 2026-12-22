package com.rez.notif.classify

/**
 * Installments and bills in bank SMS. Pure Kotlin, tested.
 *
 * - [isPayment]: an SMS that says an installment or bill was paid / deducted ("بابت قسط شماره ۳ از حساب ... برداشت شد",
 *   "قبض برق ... پرداخت شد"). Reminders ("مهلت پرداخت قسط تا ...") are not payments.
 * - [categoryFor]: the ledger category of such a payment ("قسط و وام" or "قبض آب و برق و گاز"), so the app sorts it
 *   by itself instead of asking.
 * - [matchPaid]: links a bank payment to one of the user's own installments ("قسط و قبض‌های من") and says which month
 *   it paid: the amount is the same or close (fee, insurance...) and the day is near the bill's day of the month.
 *   A transfer to the user's own other account is not a payment; the deduction on that account is, so the flow
 *   "transfer to my other bank account -> the installment is deducted there" still ticks the installment.
 */
object Installments {
    /** Installment / loan words (after [Banks.normFa]: ZWNJ becomes a space, Arabic letters become Persian). */
    private val INSTALLMENT_WORDS = listOf("قسط", "اقساط", "اقساطی", "وام", "تسهیلات", "بدهی")

    /** Utility bill words. */
    private val BILL_WORDS = listOf("قبض", "عوارض", "شارژ گاز", "شارژ برق", "شارژ آب", "تلفن ثابت")

    /** Money left the account. */
    private val DEBIT_WORDS = listOf("برداشت", "کسر", "پرداخت", "تسویه", "بابت")

    /** Clear past tense: the payment really happened. */
    private val HAPPENED_WORDS = listOf(
        "برداشت شد", "برداشت گردید", "کسر شد", "کسر گردید", "پرداخت شد", "پرداخت گردید", "تسویه شد",
        "انجام شد", "از حساب شما", "از کارت شما",
    )

    /** Reminders and notices about a bill that is not paid yet (or a "how it works" ad). */
    private val REMINDER_WORDS = listOf(
        "سررسید", "مهلت", "یادآوری", "پرداخت نشده", "معوق", "تا تاریخ", "روز مانده", "روز مونده", "روز دیگر", "روز دیگه",
        "خوش حساب", "خوشحساب", "قسط بندی شد",
    )

    /** Category names of [Ledger.SPEND_CATS]. */
    const val CAT_INSTALLMENT = "قسط و وام"
    const val CAT_BILL = "قبض آب و برق و گاز"

    private fun norm(text: String) = Banks.normFa(text).lowercase()

    /**
     * An SMS that says an installment, loan or bill was paid or deducted. A reminder ("مهلت پرداخت ...", "سررسید ...")
     * or a one-time password is not a payment.
     */
    fun isPayment(text: String): Boolean {
        if (Classifier.isOtp(text)) return false
        val t = norm(text)
        val installment = INSTALLMENT_WORDS.any { it in t }
        val bill = BILL_WORDS.any { it in t }
        if (!installment && !bill) return false
        val happened = HAPPENED_WORDS.any { it in t }
        if (!happened && REMINDER_WORDS.any { it in t }) return false
        return happened || DEBIT_WORDS.any { it in t }
    }

    /** An installment/bill message: a payment or a reminder (these are kept and read by the money manager). */
    fun isBillOrInstallment(text: String): Boolean = isPayment(text) || Bills.isBill(text)

    /** The ledger category of a paid installment or bill, from its text; null when it is neither (e.g. insurance). */
    fun categoryFor(text: String): String? {
        val t = norm(text)
        if (BILL_WORDS.any { it in t }) return CAT_BILL
        if (INSTALLMENT_WORDS.any { it in t }) return CAT_INSTALLMENT
        return null
    }

    // ---------- matching a payment to the user's own installments ----------

    /** One of the user's own monthly payments ("قسط و قبض‌های من"): [amount] in toman, due on Persian [day] each month. */
    data class BillRef(val id: Long, val amount: Long, val day: Int, val startYm: Int = 0, val remaining: Int = 0)

    /** A money movement out: [day] epoch day, [toman] amount. */
    data class Pay(val id: Long, val day: Long, val toman: Long)

    /** Payment days around the due day that still count as paying that month's installment. */
    const val WINDOW_DAYS = 6

    /** Two amounts are "the same" for an installment: equal, or within 2% / 20,000 toman (fee, insurance...). */
    fun amountClose(billToman: Long, paidToman: Long): Boolean {
        if (billToman <= 0 || paidToman <= 0) return false
        return kotlin.math.abs(billToman - paidToman) <= maxOf(20_000L, billToman / 50)
    }

    /**
     * The due month (Persian yyyymm) of a bill on [day] each month that is nearest to [epochDay],
     * and how many days away its due day is.
     */
    fun nearestDueMonth(epochDay: Long, day: Int): Pair<Int, Int> {
        val j = Jalali.ofEpochDay(epochDay)
        var bestYm = j.ym
        var bestDist = Int.MAX_VALUE
        for (shift in intArrayOf(-1, 0, 1)) {
            val (y, m) = Jalali.plusMonths(j.y, j.m, shift)
            val d = day.coerceIn(1, Jalali.daysInMonth(y, m))
            val due = Jalali.toEpochDay(y, m, d)
            val dist = kotlin.math.abs(due - epochDay).toInt()
            if (dist < bestDist) { bestDist = dist; bestYm = y * 100 + m }
        }
        return bestYm to bestDist
    }

    /** True when the bill still applies in [ym]: not before its start month, and within its number of installments. */
    fun active(b: BillRef, ym: Int): Boolean {
        if (b.startYm > 0 && ym < b.startYm) return false
        if (b.remaining > 0) {
            val first = if (b.startYm > 0) b.startYm else ym
            if (Jalali.monthsBetween(first, ym) >= b.remaining) return false
        }
        return true
    }

    /**
     * Finds which bills have a matching payment: the amount is the same or close, the payment day is within
     * [windowDays] of the bill's day of the month, and the bill still has that month. One payment pays at most one bill.
     * Returns bill id -> the month (Persian yyyymm) it was paid for.
     */
    fun matchPaid(bills: List<BillRef>, payments: List<Pay>, windowDays: Int = WINDOW_DAYS): Map<Long, Int> {
        val out = LinkedHashMap<Long, Int>()
        val used = HashSet<Long>()
        for (b in bills.sortedByDescending { it.amount }) {
            if (b.amount <= 0) continue
            var best: Pay? = null
            var bestYm = 0
            var bestDist = Int.MAX_VALUE
            for (p in payments) {
                if (p.id in used || !amountClose(b.amount, p.toman)) continue
                val (ym, dist) = nearestDueMonth(p.day, b.day)
                if (dist > windowDays || dist >= bestDist || !active(b, ym)) continue
                best = p
                bestYm = ym
                bestDist = dist
            }
            if (best != null) {
                out[b.id] = bestYm
                used += best.id
            }
        }
        return out
    }
}
