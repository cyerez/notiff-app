package com.rez.notif.classify

/**
 * Pro: sharing with a partner (spouse, flatmate). One side makes a summary file locked with a password they both
 * know; the other opens it in their own app. Only a summary goes in: total balance, this month's spending by
 * category, the month's installments and bills (with paid / not paid), upcoming plans and savings goals.
 * No SMS text, card numbers or account numbers.
 * The text format is [Records]; the lock is BackupCrypto. Pure Kotlin, tested.
 */
object PartnerShare {
    data class Plan(val title: String, val day: Long, val toman: Long, val kind: String)
    data class Saving(val title: String, val target: Long, val saved: Long)

    /** One of the user's monthly installments/bills ("قسط و قبض‌های من") as sent to the partner. [day] is the Persian day of month. */
    data class Bill(val title: String, val toman: Long, val day: Int, val remaining: Int = 0, val paid: Boolean = false)

    data class Snapshot(
        val name: String,
        val made: Long,
        /** Fresh balance of all accounts (rial). */
        val totalRial: Long,
        /** Persian yyyymm of the month below. */
        val month: Int,
        val spentRial: Long,
        val incomeRial: Long,
        /** Spending by category this month (rial), biggest first. */
        val categories: List<Pair<String, Long>>,
        /** The next weeks: calendar events, installments, cheques (epoch days). */
        val plans: List<Plan>,
        val savings: List<Saving>,
        /** The month's installments and bills, with whether this month is paid. Empty in files from older versions. */
        val bills: List<Bill> = emptyList(),
    ) {
        /** Sum of this month's unpaid installments/bills (toman). */
        val unpaidToman: Long get() = bills.filter { !it.paid }.sumOf { it.toman }
        val paidToman: Long get() = bills.filter { it.paid }.sumOf { it.toman }
    }

    private const val MAGIC = "shakhegav-partner"

    fun encode(s: Snapshot): String = Records.encode(buildList {
        add(listOf(MAGIC, "2"))
        add(listOf("me", s.name, s.made.toString(), s.totalRial.toString(), s.month.toString(), s.spentRial.toString(), s.incomeRial.toString()))
        s.categories.forEach { (c, r) -> add(listOf("cat", c, r.toString())) }
        s.plans.forEach { add(listOf("plan", it.title, it.day.toString(), it.toman.toString(), it.kind)) }
        s.savings.forEach { add(listOf("goal", it.title, it.target.toString(), it.saved.toString())) }
        s.bills.forEach { add(listOf("bill", it.title, it.toman.toString(), it.day.toString(), it.remaining.toString(), if (it.paid) "1" else "0")) }
    })

    /** Null when the text is not a partner file. Version 1 files (no bills) still open. */
    fun decode(text: String): Snapshot? = runCatching {
        val rows = Records.decode(text)
        if (rows.firstOrNull()?.firstOrNull() != MAGIC) return null
        val me = rows.first { it[0] == "me" }
        Snapshot(
            name = me[1], made = me[2].toLong(), totalRial = me[3].toLong(), month = me[4].toInt(),
            spentRial = me[5].toLong(), incomeRial = me[6].toLong(),
            categories = rows.filter { it[0] == "cat" }.map { it[1] to it[2].toLong() },
            plans = rows.filter { it[0] == "plan" }.map { Plan(it[1], it[2].toLong(), it[3].toLong(), it[4]) },
            savings = rows.filter { it[0] == "goal" }.map { Saving(it[1], it[2].toLong(), it[3].toLong()) },
            bills = rows.filter { it[0] == "bill" && it.size >= 5 }.map {
                Bill(it[1], it[2].toLong(), it[3].toInt(), it.getOrNull(4)?.toIntOrNull() ?: 0, it.getOrNull(5) == "1")
            },
        )
    }.getOrNull()
}
