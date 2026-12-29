package com.rez.notif.data

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.rez.notif.backup.BackupCrypto
import com.rez.notif.classify.Analyzer
import com.rez.notif.security.WalletVault
import com.rez.notif.wallet.WalletCodec
import com.rez.notif.wallet.WalletEntry
import com.rez.notif.wallet.WalletKind
import com.rez.notif.classify.Category
import com.rez.notif.classify.Classifier
import com.rez.notif.classify.Learner
import com.rez.notif.classify.Priority
import com.rez.notif.classify.Ledger
import com.rez.notif.classify.Planner
import com.rez.notif.classify.Jalali
import com.rez.notif.classify.Money
import com.rez.notif.classify.Bills
import com.rez.notif.classify.Installments
import com.rez.notif.classify.Rule
import com.rez.notif.classify.RuleAction
import com.rez.notif.classify.Rules
import com.rez.notif.classify.VipMatcher
import com.rez.notif.classify.VipPerson
import com.rez.notif.sms.ContactNames
import com.rez.notif.sms.DefaultSms
import com.rez.notif.sms.RawSms
import com.rez.notif.sms.SmsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/** A notification as the listener hands it over. */
data class NotificationIn(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?,
    val isSmsApp: Boolean,
    val reply: android.app.Notification.Action? = null,
)

/** Everything the screens and the background parts need, in one place. */
class Repository(private val context: Context, private val db: Db, val prefs: Prefs) {
    companion object {
        /** Blu bank sends app notifications instead of SMS. */
        fun isBluApp(pkg: String, appName: String): Boolean {
            val n = appName.lowercase().trim()
            return pkg.startsWith("com.samanpr") || n == "blu" || n == "بلو" || "blu bank" in n || "بلو بانک" in n
        }
    }


    /** For the background helpers (reminders) that talk to the database directly. */
    val database: Db get() = db

    /** Goes up by one on every change, so screens know when to reload. */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()
    /** Asks every screen to reload (e.g. after contacts were loaded). */
    fun bump() = changed()

    private fun changed() {
        _version.update { it + 1 }
        com.rez.notif.widget.CalendarWidget.refreshSoon(context)
    }

    data class WidgetData(val unread: Int, val today: Int, val counts: List<CategoryCount>)

    /** Numbers for the home-screen widget (called on a background thread). */
    fun widgetData(): WidgetData {
        val counts = db.categoryCounts()
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return WidgetData(
            unread = counts.filter { it.category != Category.ADS.id }.sumOf { it.unread },
            today = db.count(ItemQuery(sinceMillis = dayStart)),
            counts = counts,
        )
    }

    /** Tap actions of live notifications, to open the exact chat/email. Lost when the app process dies. */
    private val contentIntents = ConcurrentHashMap<String, PendingIntent>()
    /** Reply buttons of live notifications (kept in memory only, like the content intents). */
    private val replyActions = ConcurrentHashMap<String, android.app.Notification.Action>()

    @Volatile private var overrides: Map<String, String>? = null
    private fun overrides(): Map<String, String> = overrides ?: db.overrides().also { overrides = it }

    @Volatile private var vipCache: List<VipPerson>? = null
    private fun vipPeople(): List<VipPerson> = vipCache ?: db.vips().also { vipCache = it }

    // ---------- incoming ----------

    private fun smsKey(address: String, body: String, date: Long): String =
        "sms:" + Classifier.normalize(address).replace(" ", "") + ":" + body.hashCode() + ":" + date / 600_000L

    private fun smsToItem(raw: RawSms): Item = applyRule(smsToItemPlain(raw)).first

    private fun smsToItemPlain(raw: RawSms): Item {
        ContactNames.ensure(context)
        val vip = VipMatcher.match(vipPeople(), true, raw.address, "", raw.body)
        var r = vipSafe(Classifier.classify(Classifier.Input(isSms = true, sender = raw.address, title = "", body = raw.body), overrides()), vip)
        if (r.category == Category.OTHER && vip == null) learner?.guess(raw.body)?.let { r = r.copy(category = it.category) }
        // A saved contact is a person: never an ad, and "personal" when nothing better fits.
        if (ContactNames.nameOf(raw.address) != null && (r.category == Category.ADS || r.category == Category.OTHER)) {
            r = r.copy(category = Category.PERSONAL)
        }
        return Item(
            source = Source.SMS,
            sourceKey = smsKey(raw.address, raw.body, raw.date),
            packageName = "",
            appName = "پیامک",
            sender = raw.address,
            title = raw.address,
            body = raw.body,
            timestamp = raw.date,
            simSlot = SmsReader.slotOf(context, raw.subId),
            category = r.category.id,
            isAd = r.category == Category.ADS,
            isValuable = r.isValuable,
            vipId = vip?.id ?: 0,
        )
    }

    // ---------- small offline model ----------

    @Volatile private var learner: Learner? = null
    @Volatile private var learnerStale = true

    /** (Re)trains the model from what is already sorted, including the user's own changes. Cheap; runs on resume. */
    fun ensureLearner() {
        if (!learnerStale && learner != null) return
        learner = Learner.train(db.trainingSamples().map { (text, cat) -> text to Category.of(cat) })
        learnerStale = false
    }

    /** Lets the model sort what the rules left in "Other". Returns how many moved. */
    fun relabelOthers(): Int {
        ensureLearner()
        val m = learner ?: return 0
        var moved = 0
        for ((id, text) in db.uncategorizedSms()) {
            val g = m.guess(text) ?: continue
            db.updateCategory(id, g.category.id, g.category == Category.ADS)
            moved++
        }
        if (moved > 0) changed()
        return moved
    }

    suspend fun relabelOthersNow(): Int = withContext(Dispatchers.IO) { relabelOthers() }

    /** Midnight (local time) of today, in millis. */
    fun dayStart(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** A chosen person's message is never an ad. */
    private fun vipSafe(r: Classifier.Result, vip: VipPerson?): Classifier.Result =
        if (vip != null && r.category == Category.ADS) r.copy(category = Category.PERSONAL) else r

    /**
     * The app is a money manager: only bank messages (money movements, balances) and installment/bill messages
     * are kept. Every other SMS (ads, personal messages, one-time passwords...) is ignored: not stored, not shown.
     */
    private fun keepSms(item: Item): Boolean =
        !item.isAd && (item.category == Category.BANK.id || Installments.isBillOrInstallment(item.body))

    fun addSms(raw: RawSms) {
        val (item, rule) = applyRule(smsToItemPlain(raw))
        if (!keepSms(item)) return
        if (db.insert(item)) {
            changed()
            if (rule?.action == RuleAction.REMIND) remindNow(item.sourceKey)
            afterNew(item)
        }
    }

    /** What to do with a new SMS while Notif is the default SMS app. */
    data class SmsDecision(val isAd: Boolean, val block: Boolean)

    /** Stores a new SMS (default SMS app mode). Only ad SMS can be kept out of the phone's inbox. */
    fun receiveSms(raw: RawSms): SmsDecision {
        val (item, rule) = applyRule(smsToItemPlain(raw))
        if (keepSms(item) && db.insert(item)) {
            changed()
            if (rule?.action == RuleAction.REMIND) remindNow(item.sourceKey)
            afterNew(item)
        }
        return SmsDecision(
            isAd = item.isAd,
            block = item.isAd && prefs.current.blockAdSms,
        )
    }

    /**
     * Stores a notification from the bank (Blu). The bank sends account balance and spending as
     * notifications instead of SMS; this keeps the ledger and the account balances up to date.
     * Nothing is ever hidden, changed or canceled in the status bar.
     */
    fun addNotification(n: NotificationIn) {
        val vip = VipMatcher.match(vipPeople(), false, n.title, n.title, n.text)
        val r = vipSafe(
            Classifier.classify(
                Classifier.Input(isSms = false, sender = n.title, title = n.title, body = n.text, packageName = n.packageName),
                overrides(),
            ),
            vip,
        )
        val key = "n:" + n.packageName + ":" + (n.title + "|" + n.text).hashCode() + ":" + n.postTime / 600_000L
        n.contentIntent?.let { contentIntents[key] = it }
        n.reply?.let { replyActions[key] = it }
        val (stored, rule) = applyRule(
            Item(
                source = Source.NOTIFICATION,
                sourceKey = key,
                packageName = n.packageName,
                appName = n.appName,
                sender = n.title,
                title = n.title,
                body = n.text,
                timestamp = n.postTime,
                category = r.category.id,
                isAd = r.category == Category.ADS,
                isValuable = r.isValuable,
                vipId = vip?.id ?: 0,
            ),
        )
        if (db.insert(stored)) {
            changed()
            if (rule?.action == RuleAction.REMIND) remindNow(stored.sourceKey)
            afterNew(stored)
        }
    }

    private fun hourOf(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)

    // ---------- the user's rules ----------

    @Volatile private var rulesCache: List<Rule>? = null
    private fun rules(): List<Rule> = rulesCache ?: db.rules().also { rulesCache = it }

    private fun ruleInput(i: Item) = Rules.Input(
        isSms = i.source == Source.SMS,
        packageName = i.packageName,
        sender = i.sender,
        text = i.title + "\n" + i.body,
        category = i.category,
        hour = hourOf(i.timestamp),
    )

    /** Applies "move" and "delete" rules before an item is stored; also returns the rule that matched. */
    private fun applyRule(item: Item, list: List<Rule> = rules()): Pair<Item, Rule?> {
        val r = Rules.first(list, ruleInput(item)) ?: return item to null
        val out = when (r.action) {
            RuleAction.MOVE -> Category.of(r.target).let { item.copy(category = it.id, isAd = it == Category.ADS) }
            RuleAction.DELETE -> item.copy(category = Category.ADS.id, isAd = true)
            else -> item
        }
        return out to r
    }

    private fun remindNow(sourceKey: String) {
        val id = db.idOf(sourceKey) ?: return
        com.rez.notif.notif.Reminders.schedule(context, id, System.currentTimeMillis(), repeats = 3)
    }

    suspend fun userRules(): List<Rule> = withContext(Dispatchers.IO) { rules() }

    suspend fun saveRule(r: Rule): Long = withContext(Dispatchers.IO) {
        db.saveRule(r).also { rulesCache = null; changed() }
    }

    suspend fun deleteRule(id: Long) = withContext(Dispatchers.IO) {
        db.deleteRule(id); rulesCache = null; changed()
    }

    suspend fun moveRule(id: Long, up: Boolean) = withContext(Dispatchers.IO) {
        val ids = rules().map { it.id }.toMutableList()
        val i = ids.indexOf(id)
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in ids.indices) return@withContext
        ids[i] = ids[j].also { ids[j] = ids[i] }
        db.reorderRules(ids); rulesCache = null; changed()
    }

    /** What a rule would have caught in the last 7 days: the count and a few examples. Nothing is changed. */
    data class RulePreview(val count: Int, val examples: List<Item>)

    suspend fun previewRule(r: Rule): RulePreview = withContext(Dispatchers.IO) {
        val since = System.currentTimeMillis() - 7 * 86_400_000L
        val hits = db.query(ItemQuery(sinceMillis = since, includeAds = true, limit = 5000))
            .filter { Rules.matches(r.copy(enabled = true), ruleInput(it)) }
        RulePreview(hits.size, hits.take(4))
    }

    /** Runs "move" and "delete" rules over what is already stored (after the user saves a rule). */
    suspend fun applyRulesToPast(r: Rule): Int = withContext(Dispatchers.IO) {
        if (r.action != RuleAction.MOVE && r.action != RuleAction.DELETE) return@withContext 0
        val since = System.currentTimeMillis() - 30 * 86_400_000L
        var n = 0
        db.query(ItemQuery(sinceMillis = since, includeAds = true, limit = 20000)).forEach { i ->
            if (i.vipId > 0 || i.isStarred) return@forEach
            val (out, hit) = applyRule(i, listOf(r.copy(enabled = true)))
            if (hit != null && out.category != i.category) { db.updateCategory(i.id, out.category, out.isAd); n++ }
        }
        if (n > 0) changed()
        n
    }

    /** Apps that notified in the last 30 days, busiest first (for the rule editor). */
    suspend fun knownApps(): List<AppCount> = withContext(Dispatchers.IO) {
        db.query(ItemQuery(source = Source.NOTIFICATION, sinceMillis = System.currentTimeMillis() - 30 * 86_400_000L, includeAds = true, limit = 8000))
            .groupBy { it.packageName }
            .map { (pkg, l) -> AppCount(l.first().appName, pkg, l.size) }
            .sortedByDescending { it.total }
            .take(16)
    }

    // ---------- remind me later ----------

    suspend fun remind(item: Item, at: Long) = withContext(Dispatchers.IO) {
        com.rez.notif.notif.Reminders.schedule(context, item.id, at, repeats = 0)
        changed()
    }

    suspend fun cancelReminder(item: Item) = withContext(Dispatchers.IO) {
        com.rez.notif.notif.Reminders.cancel(context, item.id)
        changed()
    }

    suspend fun reminderAt(itemId: Long): Long? = withContext(Dispatchers.IO) {
        db.reminders().firstOrNull { it.first == itemId }?.second
    }

    // ---------- bank alerts and bill reminders ----------

    /** A new SMS or notification just arrived: bank alerts and bill reminders. */
    private fun afterNew(item: Item) {
        if (item.isAd) return
        val s = prefs.current
        try {
            if (item.category == Category.BANK.id && (s.lowBalanceOn || s.bigSpendOn)) {
                Money.parse(item.body)?.let { tx ->
                    val id = db.idOf(item.sourceKey)
                    val who = if (item.source == Source.SMS) ContactNames.label(item.sender) else item.appName
                    val bal = tx.balance
                    when {
                        s.bigSpendOn && tx.out / 10 >= s.bigSpend ->
                            com.rez.notif.notif.BankAlerts.show(context, id, com.rez.notif.i18n.t("خرج بزرگ: ") + com.rez.notif.ui.components.toman(tx.out), who + (if (bal != null) com.rez.notif.i18n.t("  ·  مانده ") + com.rez.notif.ui.components.toman(bal) else ""))
                        s.lowBalanceOn && bal != null && bal / 10 < s.lowBalance ->
                            com.rez.notif.notif.BankAlerts.show(context, id, com.rez.notif.i18n.t("مانده کم: ") + com.rez.notif.ui.components.toman(bal), who)
                    }
                }
            }
            if (s.billReminders) scheduleBill(item)
            if (s.ledgerAsk) askLedger(item)
            // A bank SMS for an installment (or a bill that matches one of the user's installments): tick it as paid.
            matchInstallmentsNow()
        } catch (_: Exception) { }
    }

    /** Sets a reminder before a bill's due date. Returns true when one was set. */
    private fun mayBeBill(i: Item) =
        !i.isAd && i.category != Category.ADS.id && i.category != Category.OPERATOR.id && i.id.toString() !in prefs.current.ignoredBills

    private fun scheduleBill(item: Item, existing: Set<Long> = emptySet()): Boolean {
        if (!mayBeBill(item)) return false
        val b = Bills.parse(item.title + "\n" + item.body) ?: return false
        val now = System.currentTimeMillis()
        if (b.due < now - 3_600_000L) return false
        val id = (if (item.id > 0) item.id else db.idOf(item.sourceKey)) ?: return false
        if (id in existing) return false
        val at = b.due - prefs.current.billDaysBefore * 86_400_000L
        com.rez.notif.notif.Reminders.schedule(context, id, maxOf(at, now + 60_000L), repeats = 0)
        return true
    }

    /** Looks for bills in the last 60 days and sets reminders for the ones still ahead. */
    suspend fun scanBills(): Int = withContext(Dispatchers.IO) {
        val existing = db.reminders().map { it.first }.toSet()
        db.query(ItemQuery(sinceMillis = System.currentTimeMillis() - 60 * 86_400_000L, limit = 5000))
            .count { scheduleBill(it, existing) }
    }

    /** Bills and installments that are not yet due (from the last 90 days of messages), soonest first. */
    suspend fun upcomingBills(): List<Pair<Item, Bills.Bill>> = withContext(Dispatchers.IO) {
        val from = dayStart()
        db.query(ItemQuery(sinceMillis = System.currentTimeMillis() - 90 * 86_400_000L, limit = 5000))
            .filter { mayBeBill(it) }
            .mapNotNull { i -> Bills.parse(i.title + "\n" + i.body)?.takeIf { it.due >= from }?.let { i to it } }
            .distinctBy { it.second.due to it.first.sender }
            .sortedBy { it.second.due }
    }

    /** "This is not a bill": hide it from the list and drop its reminder. */
    suspend fun ignoreBill(item: Item) = withContext(Dispatchers.IO) {
        prefs.update { it.copy(ignoredBills = it.ignoredBills + item.id.toString()) }
        com.rez.notif.notif.Reminders.cancel(context, item.id)
        changed()
    }

    suspend fun myBills(): List<Db.MyBill> = withContext(Dispatchers.IO) { db.myBills() }

    suspend fun saveMyBill(b: Db.MyBill) = withContext(Dispatchers.IO) {
        val id = db.saveMyBill(b)
        com.rez.notif.notif.Reminders.scheduleBill(context, b.copy(id = id))
        changed()
        // The bill may already have been paid this month (e.g. the SMS came before the user added it).
        matchInstallmentsNow()
    }

    suspend fun deleteMyBill(id: Long) = withContext(Dispatchers.IO) {
        db.deleteMyBill(id)
        com.rez.notif.notif.Reminders.cancelBill(context, id)
        changed()
    }

    // ---------- monthly budget ----------

    /** This Persian month as yyyymm. */
    fun thisMonth(): Int {
        val c = Calendar.getInstance()
        val (jy, jm, _) = Bills.gregorianToJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return com.rez.notif.classify.Budget.of(jy, jm)
    }

    /** One month: the user's lines, their installments (Money screen), and what bank SMS say really went out/in (toman). */
    data class BudgetView(
        val month: com.rez.notif.classify.Budget.Month,
        /** From bank SMS this month, own transfers left out (toman). */
        val bankOut: Long,
        val bankIn: Long,
        val bankInternal: Long,
        val byKind: List<Pair<com.rez.notif.classify.Spending.Kind, Long>>,
        val bills: List<Db.MyBill>,
        /** Bills ticked as paid this month. */
        val paid: Set<Long>,
    )

    suspend fun budget(month: Int): BudgetView = withContext(Dispatchers.IO) {
        val bills = db.myBills().filter { it.amount > 0 }
        val m = com.rez.notif.classify.Budget.month(db.budgetLines(), month, bills.sumOf { it.amount })
        val start = (Bills.toMillis(month / 100, month % 100, 1) ?: 0L) - 9 * 3_600_000L
        val next = com.rez.notif.classify.Budget.next(month)
        val end = (Bills.toMillis(next / 100, next % 100, 1) ?: Long.MAX_VALUE) - 9 * 3_600_000L
        val s = if (start > 0) com.rez.notif.classify.Spending.summarize(bankTagged(start, end).second) else null
        val paid = bills.filter { isPaid(it.id, month) }.map { it.id }.toSet()
        BudgetView(
            m, (s?.out ?: 0) / 10, (s?.inn ?: 0) / 10, (s?.internal ?: 0) / 10,
            s?.byKind.orEmpty().map { it.first to it.second / 10 }, bills, paid,
        )
    }

    fun isPaid(billId: Long, month: Int) = "$billId:$month" in prefs.current.paidBills

    /** Ticks (or unticks) a hand-entered installment as paid for [month]; its reminders for that month stay quiet. */
    suspend fun setPaid(billId: Long, month: Int, paid: Boolean) = withContext(Dispatchers.IO) {
        val key = "$billId:$month"
        prefs.update {
            it.copy(
                paidBills = if (paid) it.paidBills + key else it.paidBills - key,
                // Unticked by hand: the automatic bank-payment match must not tick it again.
                unpaidBills = if (paid) it.unpaidBills - key else it.unpaidBills + key,
            )
        }
        changed()
    }

    suspend fun saveBudgetLine(b: com.rez.notif.classify.BudgetLine) = withContext(Dispatchers.IO) { db.saveBudgetLine(b); changed() }

    /** A one-off line is deleted. A monthly line stops from [month] on, so earlier months keep their numbers. */
    suspend fun removeBudgetLine(b: com.rez.notif.classify.BudgetLine, month: Int) = withContext(Dispatchers.IO) {
        if (!b.monthly || month <= b.month) db.deleteBudgetLine(b.id)
        else db.saveBudgetLine(b.copy(until = com.rez.notif.classify.Budget.prev(month)))
        changed()
    }

    // ---------- installments paid from the bank ----------

    private fun epochDayOf(time: Long): Long =
        java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()

    /**
     * Ticks the user's installments/bills ("قسط و قبض‌های من") as paid when a bank payment matches one:
     * the amount is the same or close (fee, insurance...) and the day is near the bill's day of the month.
     * A transfer to the user's own other account is not a payment (it is OWN and left out); the deduction on
     * that account is, so "transfer to my other bank account -> the installment is taken there" still matches.
     * Returns the keys ("billId:yyyymm") newly ticked.
     */
    private fun autoMatchInstallments(entries: List<Ledger.Entry>): List<String> {
        val bills = db.myBills().filter { it.amount > 0 }
        if (bills.isEmpty()) return emptyList()
        val refs = bills.map { Installments.BillRef(it.id, it.amount, it.day, it.startYm, it.remaining) }
        val pays = entries.filter {
            it.out > 0 && !it.manual && it.counted && !it.isOwn &&
                (it.kind == com.rez.notif.classify.Spending.Kind.BILL || Installments.isPayment(it.text) ||
                    it.category == Installments.CAT_INSTALLMENT || it.category == Installments.CAT_BILL)
        }.map { Installments.Pay(it.id, epochDayOf(it.time), it.out / 10) }
        if (pays.isEmpty()) return emptyList()
        val found = Installments.matchPaid(refs, pays)
        val s = prefs.current
        val fresh = found.entries.map { "${it.key}:${it.value}" }.filter { it !in s.paidBills && it !in s.unpaidBills }
        if (fresh.isNotEmpty()) {
            prefs.update { it.copy(paidBills = it.paidBills + fresh) }
            changed()
        }
        return fresh
    }

    /** After a new bank message (or a new bill): tick any installment this payment paid. */
    private fun matchInstallmentsNow() {
        val now = System.currentTimeMillis()
        autoMatchInstallments(ledgerEntries(now - 40 * 86_400_000L, now + 60_000L))
    }

    /**
     * One-time cleanup after the update: SMS stored before the app became a money manager and are not about money
     * are hidden (soft delete: the phone's inbox is not touched). Installment/bill payments stored earlier
     * under another category are made bank messages, so they count in the ledger too.
     */
    suspend fun pruneNonMoneySms(): Int = withContext(Dispatchers.IO) {
        val all = db.query(ItemQuery(source = Source.SMS, includeAds = true, limit = 100_000))
        all.filter { keepSms(it) && it.category != Category.BANK.id && Installments.isPayment(it.body) }
            .forEach { db.updateCategory(it.id, Category.BANK.id, false) }
        val ids = all.filter { !keepSms(it) }.map { it.id }
        if (ids.isEmpty()) return@withContext 0
        db.delete(ids)
        changed()
        ids.size
    }

    // ---------- ledger (دفتر حساب) ----------

    /** Persian month [month] (yyyymm) as [start, end) in millis, the same way as the budget screen. */
    fun monthRange(month: Int): Pair<Long, Long> {
        val start = (Bills.toMillis(month / 100, month % 100, 1) ?: 0L) - 9 * 3_600_000L
        val next = com.rez.notif.classify.Budget.next(month)
        val end = (Bills.toMillis(next / 100, next % 100, 1) ?: Long.MAX_VALUE) - 9 * 3_600_000L
        return start to end
    }

    /** Blu bank sends app notifications instead of SMS. */
    private fun isBlu(i: Item): Boolean = isBluApp(i.packageName, i.appName)

    private fun ledgerText(i: Item) = if (i.source == Source.SMS) i.body else i.title + "\n" + i.body

    private fun ledgerRaw(i: Item): Ledger.Raw? {
        val text = ledgerText(i)
        val base = if (i.source == Source.SMS) i.sender else "Blu"
        // Blu keeps money (deposit) and a credit line apart: credit messages go to their own account,
        // so credit spending does not change the deposit balance and credit never counts as money.
        val bluish = i.source != Source.SMS || com.rez.notif.classify.Banks.of(i.sender)?.id == "blu"
        val credit = bluish && com.rez.notif.classify.Banks.isCreditText(text)
        // "اعتبار بلو ... شارژ شد": the credit line was refilled after a repayment; no money moved.
        if (credit && "شارژ شد" in com.rez.notif.classify.Banks.normFa(text)) return null
        val m = Money.parse(text) ?: return null
        val sender = if (credit) "Blu" + com.rez.notif.classify.Banks.CREDIT else base
        return Ledger.Raw(i.id, i.timestamp, sender, text, m.out, m.inn, m.balance)
    }

    /** Every ledger entry between [since] and [until]: bank SMS, Blu notifications and hand-entered ones. */
    private fun ledgerEntries(since: Long, until: Long): List<Ledger.Entry> {
        val sms = db.query(ItemQuery(category = Category.BANK.id, source = Source.SMS, sinceMillis = since, limit = 10000)).filter { it.timestamp < until }
        val blu = db.query(ItemQuery(source = Source.NOTIFICATION, sinceMillis = since, includeAds = true, limit = 10000))
            .filter { it.timestamp < until && isBlu(it) }
            .distinctBy { ledgerText(it) + "|" + it.timestamp / 120_000L }
        val raws = (sms + blu).mapNotNull(::ledgerRaw)
        val built = Ledger.build(raws, db.ledgerTags(), db.ledgerLearned(), emptySet())
        val manual = db.manualTxs(since, until).map {
            Ledger.Entry(-it.id, it.time, it.account, it.outRial, it.inRial, null, com.rez.notif.classify.Spending.Kind.OTHER_OUT, "", it.category, it.note, manual = true)
        }
        return built + manual
    }

    data class LedgerView(
        val month: Int,
        /** This month's entries, newest first. */
        val entries: List<Ledger.Entry>,
        /** Missing SMS this month (amount in rial). */
        val gaps: List<Ledger.Gap>,
        val summary: Ledger.Summary,
        /** Last-4 digits of cards the user marked as theirs. */
        val myCards: List<String>,
        /** Accounts seen (for hand entries), most used first. */
        val accounts: List<String>,
        /** Categories in the order to offer them: most used first. */
        val categories: List<String>,
        /** Bank SMS about money whose amount could not be read (not yet handled). */
        val unreadable: List<Item> = emptyList(),
        /** Monthly limit per category (toman). */
        val limits: Map<String, Long> = emptyMap(),
        /** Free to spend until the end of the month (toman). */
        val left: Ledger.Left? = null,
        val daysLeft: Int = 0,
        /** True when the income figure comes from "دخل و خرج" lines, false when from this month's deposits. */
        val plannedIncome: Boolean = false,
        val chequesSoon: List<com.rez.notif.classify.Cheque> = emptyList(),
        val goals: List<com.rez.notif.classify.Goal> = emptyList(),
        val commitments: com.rez.notif.classify.Commitments.Totals? = null,
        /** Tags (categories) the user made themselves. */
        val customCats: List<String> = emptyList(),
        /** Places that repeat with no tag: the app suggests making one. */
        val suggestions: List<com.rez.notif.classify.Ledger.Suggestion> = emptyList(),
    )

    suspend fun ledger(month: Int): LedgerView = withContext(Dispatchers.IO) {
        val (start, end) = monthRange(month)
        // Read 40 days more, so the first SMS of the month has a balance before it.
        val all = ledgerEntries(start - 40 * 86_400_000L, end)
        // Installments paid from the bank: tick the matching one in "قسط و قبض‌های من" (also catches payments made before).
        autoMatchInstallments(all)
        val inMonth = all.filter { it.time in start until end }.sortedByDescending { it.time }
        val gaps = Ledger.gaps(all).filter { it.to in start until end }
        val learned = db.ledgerLearned()
        val myCards = learned.filter { it.key.startsWith("card:") && it.value == Ledger.OWN }.keys.map { it.removePrefix("card:") }.sorted()
        val summary = Ledger.summarize(inMonth)
        val tags = db.ledgerTags()
        val unreadable = db.query(ItemQuery(category = Category.BANK.id, source = Source.SMS, sinceMillis = start, limit = 3000))
            .filter { it.timestamp < end && tags[it.id] == null && Ledger.unreadable(it.body, Money.parse(it.body)) }
        // What is left: planned income (or this month's deposits) minus fixed costs, savings and the rest of the spending.
        val bills = db.myBills().filter { it.amount > 0 }
        val plan = com.rez.notif.classify.Budget.month(db.budgetLines(), month, bills.sumOf { it.amount })
        val goals = db.goals()
        val planned = plan.income > 0
        val income = if (planned) plan.income else summary.inn / 10
        val fixedPlanned = plan.spending + plan.installments
        val fixedActual = summary.byCategory.filter { it.first in Ledger.FIXED_CATS }.sumOf { it.second } / 10
        val daysLeft = when {
            month < thisMonth() -> 0
            month > thisMonth() -> Ledger.monthDays(month)
            else -> {
                val c = Calendar.getInstance()
                val (_, _, jd) = Bills.gregorianToJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                (Ledger.monthDays(month) - jd + 1).coerceAtLeast(1)
            }
        }
        val left = Ledger.leftToSpend(
            income, maxOf(fixedPlanned, fixedActual), Ledger.variableSpent(summary) / 10,
            goals.filter { !it.done }.sumOf { it.monthly }, daysLeft,
        )
        val cheques = db.cheques()
        val custom = db.customCats()
        LedgerView(
            month, inMonth, gaps, summary, myCards,
            all.groupingBy { it.account }.eachCount().entries.sortedByDescending { it.value }.map { it.key },
            categoryOrder(),
            unreadable, db.limits(), left.takeIf { income > 0 }, daysLeft, planned,
            com.rez.notif.classify.Commitments.dueSoon(cheques, System.currentTimeMillis()), goals,
            com.rez.notif.classify.Commitments.totals(db.debts(), cheques),
            custom,
            Ledger.suggestCategories(inMonth, learned, tags),
        )
    }

    // ---------- home of "شاخ گاو" ----------

    /** Something due in the next days: a cheque, an installment or a bill. [toman] 0 = amount not known. */
    data class Upcoming(val title: String, val toman: Long, val due: Long, val kind: String)

    data class HomeView(
        val balances: List<Ledger.Balance>,
        /** Sum of the balances at most a week old (rial); older cards are shown dimmed. */
        val total: Long,
        val left: Ledger.Left?,
        val daysLeft: Int,
        /** Spending that still needs a category, newest first. */
        val unsorted: List<Ledger.Entry>,
        val categories: List<String>,
        val next7: List<Upcoming>,
        /** Today's entries, newest first. */
        val today: List<Ledger.Entry>,
        /** The newest money movement of each account (for the bank cards). */
        val lastTx: Map<String, Ledger.Entry> = emptyMap(),
        /** Today's biggest spending (rial), for the "big spend" joke. */
        val bigToday: Long,
        /** Card/account numbers each account's own SMS show (filled into the card when the user typed nothing). */
        val guess: Map<String, com.rez.notif.classify.AccountInfo> = emptyMap(),
    )

    suspend fun home(): HomeView {
        val month = thisMonth()
        val v = ledger(month)
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val all = ledgerEntries(now - 120L * 86_400_000L, Long.MAX_VALUE)
            // Latest printed balance of each account, moved by the movements after it that had no balance of their
            // own (e.g. a Blu purchase notification), so the home never shows an old balance the ledger already knows is lower.
            val balances = Ledger.currentBalances(all, now)
            // Banks the app can tell from the messages themselves (name in the first line, account/card/Sheba formats).
            BankNames.updateAuto(
                all.filter { !it.manual }.groupBy { com.rez.notif.classify.Banks.split(it.account).first.removeSuffix(com.rez.notif.classify.Banks.CREDIT) }
                    .mapNotNull { (sender, l) -> com.rez.notif.classify.Banks.detect(l.take(40).map { it.text })?.let { sender to it.id } }
                    .toMap(),
            )
            val weekEnd = now + 7 * 86_400_000L
            val next = ArrayList<Upcoming>()
            com.rez.notif.classify.Commitments.dueSoon(db.cheques(), now).forEach { q ->
                next += Upcoming(q.person, q.toman, q.due, if (q.incoming) "cheque_in" else "cheque_out")
            }
            // Hand-entered installments/bills: day of the Persian month.
            val c = Calendar.getInstance()
            val (_, _, jd) = Bills.gregorianToJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            val days = Ledger.monthDays(month)
            db.myBills().filter { !isPaid(it.id, month) }.forEach { b ->
                val ahead = if (b.day >= jd) b.day - jd else b.day + days - jd
                val dueYm = if (b.day >= jd) month else Jalali.plusMonths(month, 1)
                if (ahead in 0..7 && b.startYm <= dueYm) next += Upcoming(b.title, b.amount, dayStart() + ahead * 86_400_000L, "bill")
            }
            // The calendar: events, planned expenses and trips starting this week.
            val tday = todayEpoch()
            Planner.upcoming(tday, 8, Jalali.ofEpochDay(tday).ym, db.events(), emptyList(), emptyList()).forEach { mk ->
                next += Upcoming(mk.title, mk.toman, dayStart() + (mk.day - tday) * 86_400_000L, "event")
            }
            next += db.query(ItemQuery(sinceMillis = now - 90 * 86_400_000L, limit = 5000))
                .filter { mayBeBill(it) }
                .mapNotNull { i -> Bills.parse(i.title + "\n" + i.body)?.takeIf { it.due in dayStart()..weekEnd }?.let { i to it } }
                .distinctBy { it.second.due to it.first.sender }
                .map { (i, b) -> Upcoming(i.sender.ifBlank { i.title }, (b.amount ?: 0) / 10, b.due, "sms") }
            val today = v.entries.filter { it.time >= dayStart() }
            HomeView(
                // Fresh first, then the user's own card order (Settings → کارت‌ها و حساب‌ها); new accounts come last.
                Ledger.ordered(balances.sortedByDescending { Ledger.isFresh(it, now) }, prefs.current.accountOrder),
                Ledger.freshTotal(balances, now), v.left, v.daysLeft,
                v.entries.filter { it.needsCategory }, v.categories,
                next.sortedBy { it.due }, today,
                all.filter { !it.manual && (it.out > 0 || it.inn > 0) }.groupBy { it.account }.mapValues { (_, l) -> l.maxBy { it.time } },
                today.filter { it.counted }.maxOfOrNull { it.out } ?: 0,
                guess = balances.associate { b ->
                    b.account to com.rez.notif.classify.AccountInfo.guess(
                        all.filter { it.account == b.account && !it.manual }.sortedByDescending { it.time }.take(60).map { it.text },
                        com.rez.notif.classify.Banks.split(b.account).second,
                    )
                },
            )
        }
    }

    /** A bank SMS the app could not read: the user types the amount (or skips it). Either way it leaves the queue. */
    suspend fun handleUnreadable(item: Item, toman: Long, income: Boolean, category: String) = withContext(Dispatchers.IO) {
        if (toman > 0) {
            val account = Ledger.accountOf(item.sender, item.body, income)
            db.saveManualTx(Db.ManualTx(0, item.timestamp, account, if (income) 0 else toman * 10, if (income) toman * 10 else 0, category, "پیامک ناخوانا"))
        }
        db.setLedgerTag(item.id, Ledger.IGNORE)
        changed()
    }

    suspend fun setLimit(category: String, toman: Long) = withContext(Dispatchers.IO) { db.setLimit(category, toman); changed() }

    // ---------- commitments: debts, cheques, goals ----------

    data class CommitmentsView(
        val debts: List<com.rez.notif.classify.Debt>,
        val cheques: List<com.rez.notif.classify.Cheque>,
        val goals: List<com.rez.notif.classify.Goal>,
        val bills: List<Db.MyBill>,
        val totals: com.rez.notif.classify.Commitments.Totals,
        val people: List<Pair<String, Long>>,
    )

    suspend fun commitments(): CommitmentsView = withContext(Dispatchers.IO) {
        val d = db.debts(); val c = db.cheques()
        CommitmentsView(d, c, db.goals(), db.myBills(), com.rez.notif.classify.Commitments.totals(d, c), com.rez.notif.classify.Commitments.byPerson(d))
    }

    suspend fun saveDebt(d: com.rez.notif.classify.Debt) = withContext(Dispatchers.IO) { db.saveDebt(d); changed() }
    suspend fun deleteDebt(id: Long) = withContext(Dispatchers.IO) { db.deleteDebt(id); changed() }

    suspend fun saveCheque(q: com.rez.notif.classify.Cheque) = withContext(Dispatchers.IO) {
        val id = db.saveCheque(q)
        com.rez.notif.notif.Reminders.scheduleCheque(context, q.copy(id = id))
        changed()
    }
    suspend fun deleteCheque(id: Long) = withContext(Dispatchers.IO) {
        db.deleteCheque(id)
        com.rez.notif.notif.Reminders.cancelCheque(context, id)
        changed()
    }

    suspend fun saveGoal(g: com.rez.notif.classify.Goal) = withContext(Dispatchers.IO) { db.saveGoal(g); changed() }
    suspend fun deleteGoal(id: Long) = withContext(Dispatchers.IO) { db.deleteGoal(id); changed() }

    /** For the cheque reminder: the cheque itself. */
    fun cheque(id: Long): com.rez.notif.classify.Cheque? = db.cheques().firstOrNull { it.id == id }

    // ---------- export ----------

    private fun jalaliDate(ms: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        val (y, m, d) = Bills.gregorianToJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return String.format(java.util.Locale.US, "%04d/%02d/%02d", y, m, d)
    }

    /** The ledger of [month] (0 = everything) as a CSV file Excel opens, written to [uri]. Returns the row count. */
    suspend fun exportLedgerCsv(uri: Uri, month: Int): Int = withContext(Dispatchers.IO) {
        val (start, end) = if (month == 0) 0L to Long.MAX_VALUE else monthRange(month)
        val entries = ledgerEntries(start, end).filter { it.time in start until end && (it.out > 0 || it.inn > 0) }.sortedBy { it.time }
        val hhmm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        val rows = entries.map { e ->
            val kind = when {
                e.isOwn -> "به خودم"
                e.category == Ledger.IGNORE -> "نادیده"
                e.inn > 0 -> "واریز"
                else -> "خرج"
            }
            listOf(
                jalaliDate(e.time), hhmm.format(java.util.Date(e.time)), e.account, kind, ((e.out + e.inn) / 10).toString(),
                e.category?.takeIf { it != Ledger.OWN && it != Ledger.IGNORE } ?: "", e.party.substringAfter(':'), e.text.replace('\n', ' '),
            )
        }
        val text = com.rez.notif.classify.Commitments.csv(listOf("تاریخ", "ساعت", "حساب", "نوع", "مبلغ (تومان)", "دسته", "طرف", "متن"), rows)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("cannot write file")
        rows.size
    }

    /** Spending categories: the user's own tags and the built-in ones, the most used first. */
    private fun categoryOrder(): List<String> {
        val custom = db.customCats()
        val all = Ledger.SPEND_CATS + custom
        val used = (db.ledgerTags().values + db.ledgerLearned().values + db.manualTxs().map { it.category })
            .filter { it in all }.groupingBy { it }.eachCount()
        return (Ledger.SPEND_CATS + custom).distinct().sortedByDescending { used[it] ?: 0 }
    }

    /**
     * Makes a tag (category) of the user's own. If the same name is built in, nothing new is stored.
     * Returns the cleaned name, or null when it is empty.
     */
    suspend fun addCategory(name: String): String? = withContext(Dispatchers.IO) {
        val n = name.trim().replace(Regex("\\s+"), " ").take(24)
        if (n.isEmpty()) return@withContext null
        if (n !in Ledger.SPEND_CATS && n !in Ledger.INCOME_CATS) db.addCustomCat(n)
        changed()
        n
    }

    /** Removes a tag the user made. Transactions that already have it keep it; it is just no longer offered. */
    suspend fun removeCategory(name: String) = withContext(Dispatchers.IO) {
        db.removeCustomCat(name)
        changed()
    }

    /**
     * Makes the tag [name] and puts every entry of [suggestion] in it (with learning, so the same shop/card gets it
     * next time). Returns the tag name, or null when it was empty.
     */
    suspend fun applySuggestion(s: Ledger.Suggestion, name: String, learn: Boolean = true): String? = withContext(Dispatchers.IO) {
        val n = addCategory(name) ?: return@withContext null
        s.ids.forEach { db.setLedgerTag(it, n) }
        if (learn && s.party.isNotEmpty()) db.setLearned(s.party, n)
        changed()
        n
    }

    /** The user names an entry's category. With [learn], the same card/shop gets it from now on. */
    suspend fun setLedgerCategory(e: Ledger.Entry, category: String, learn: Boolean = true) = withContext(Dispatchers.IO) {
        if (e.manual) {
            db.manualTxs().firstOrNull { it.id == -e.id }?.let { db.saveManualTx(it.copy(category = category)) }
        } else {
            db.setLedgerTag(e.id, category)
            if (learn && e.party.isNotEmpty()) db.setLearned(e.party, category)
        }
        changed()
    }

    /** From the "what was this?" notification buttons. */
    suspend fun categorizeItem(itemId: Long, category: String) = withContext(Dispatchers.IO) {
        val item = db.get(itemId) ?: return@withContext
        db.setLedgerTag(itemId, category)
        val party = Ledger.partyOf(ledgerText(item), ledgerRaw(item)?.let { it.inn > 0 && it.out == 0L } ?: false)
        if (party.isNotEmpty()) db.setLearned(party, category)
        changed()
    }

    /** Names a missing SMS: a hand entry on that account, just before the SMS that showed the difference. */
    suspend fun nameGap(g: Ledger.Gap, category: String) = withContext(Dispatchers.IO) {
        db.saveManualTx(Db.ManualTx(0, g.to - 1, g.account, maxOf(g.amount, 0), maxOf(-g.amount, 0), category, "پیامک نیومده"))
        changed()
    }

    /** Hand-entered spending or income (toman). Cash unless an account is given. */
    suspend fun addManual(toman: Long, income: Boolean, category: String, note: String, account: String = "نقد", time: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            db.saveManualTx(Db.ManualTx(0, time, account, if (income) 0 else toman * 10, if (income) toman * 10 else 0, category, note))
            changed()
        }

    suspend fun deleteManual(e: Ledger.Entry) = withContext(Dispatchers.IO) {
        if (e.manual) db.deleteManualTx(-e.id)
        changed()
    }

    suspend fun setMyCard(last4: String, mine: Boolean) = withContext(Dispatchers.IO) {
        db.setLearned("card:$last4", if (mine) Ledger.OWN else null)
        changed()
    }

    /** After a new bank message: if it is spending the app cannot sort, ask with one notification. */
    private fun askLedger(item: Item) {
        val isBank = (item.source == Source.SMS && item.category == Category.BANK.id) || (item.source == Source.NOTIFICATION && isBlu(item))
        if (!isBank) return
        val id = (if (item.id > 0) item.id else db.idOf(item.sourceKey)) ?: return
        val now = System.currentTimeMillis()
        // The last hour too, so a transfer to my own other card (its deposit SMS) is recognized.
        val recent = ledgerEntries(now - 3_600_000L, now + 60_000L)
        val e = recent.firstOrNull { it.id == id } ?: return
        if (!e.needsCategory) return
        com.rez.notif.notif.LedgerAsk.show(context, id, e.out / 10, categoryOrder().take(2))
    }

    // ---------- dong ----------

    // ---------- calendar ----------

    data class CalendarMonth(val y: Int, val m: Int, val firstDay: Long, val days: Int, val today: Long, val marks: List<Planner.Mark>)

    private fun planInputs(): Triple<List<Planner.PlanEvent>, List<Planner.Installment>, List<Planner.ChequeDue>> {
        val zone = java.time.ZoneId.systemDefault()
        val inst = db.myBills().map { Planner.Installment(it.id, it.title, it.amount, it.day, it.remaining, it.startYm) }
        val cheques = db.cheques().filter { it.status == com.rez.notif.classify.Cheque.Status.PENDING }.map {
            Planner.ChequeDue(it.id, it.person, it.toman, java.time.Instant.ofEpochMilli(it.due).atZone(zone).toLocalDate().toEpochDay(), it.incoming)
        }
        return Triple(db.events(), inst, cheques)
    }

    /** Open to-dos with a date, as calendar marks. */
    private fun todoDues(): List<Planner.TodoDue> {
        val zone = java.time.ZoneId.systemDefault()
        return db.todos().filter { !it.done && !it.deleted && it.due > 0 }.map {
            Planner.TodoDue(it.id, it.title, it.toman, java.time.Instant.ofEpochMilli(it.due).atZone(zone).toLocalDate().toEpochDay())
        }
    }

    private fun todayEpoch() = java.time.LocalDate.now().toEpochDay()

    suspend fun calendar(y: Int, m: Int): CalendarMonth = withContext(Dispatchers.IO) {
        val first = Jalali.toEpochDay(y, m, 1)
        val days = Jalali.daysInMonth(y, m)
        val today = todayEpoch()
        val (e, i, c) = planInputs()
        CalendarMonth(y, m, first, days, today, Planner.marks(first, first + days - 1, Jalali.ofEpochDay(today).ym, e, i, c, todoDues()))
    }

    /** The next [days] days of the calendar (home screen, widget). */
    fun upcomingPlanNow(days: Int): List<Planner.Mark> {
        val today = todayEpoch()
        val (e, i, c) = planInputs()
        return Planner.upcoming(today, days, Jalali.ofEpochDay(today).ym, e, i, c, todoDues())
    }

    /** Every mark of the next [days] days (trip days included), for the widget day circles. */
    fun marksNow(days: Int): List<Planner.Mark> {
        val today = todayEpoch()
        val (e, i, c) = planInputs()
        return Planner.marks(today, today + days - 1, Jalali.ofEpochDay(today).ym, e, i, c, todoDues())
    }

    suspend fun upcomingPlan(days: Int): List<Planner.Mark> = withContext(Dispatchers.IO) { upcomingPlanNow(days) }

    suspend fun event(id: Long): Planner.PlanEvent? = withContext(Dispatchers.IO) { db.event(id) }

    /** Saves an event and its reminder. A trip gets (or keeps in step) its own dong with the same name, days and start. */
    suspend fun saveEvent(e0: Planner.PlanEvent): Long = withContext(Dispatchers.IO) {
        var e = e0
        if (e.kind == Planner.Kind.TRIP) {
            val old = if (e.tripId > 0) db.trips().firstOrNull { it.id == e.tripId } else null
            val trip = (old ?: com.rez.notif.classify.DongTrip(name = e.title)).copy(name = e.title, days = maxOf(e.days, old?.days ?: 1), start = e.start)
            e = e.copy(tripId = db.saveTrip(trip).let { if (trip.id > 0) trip.id else it })
        }
        val id = db.saveEvent(e)
        com.rez.notif.notif.Reminders.scheduleEvent(context, e.copy(id = id))
        changed()
        id
    }

    /** Removes the event and its reminder; a trip keeps its dong (its expenses are the user data). */
    suspend fun deleteEvent(id: Long) = withContext(Dispatchers.IO) {
        db.deleteEvent(id)
        com.rez.notif.notif.Reminders.cancelEvent(context, id)
        changed()
    }

    // ---------- to-dos ----------

    data class TodoView(val lists: List<com.rez.notif.classify.Todos.TodoList>, val todos: List<com.rez.notif.classify.Todos.Todo>)

    /** Lists and live (not deleted) tasks. The first time, a "کارهای من" list is made. */
    suspend fun todoView(): TodoView = withContext(Dispatchers.IO) {
        if (db.todoLists().isEmpty()) db.saveTodoList(com.rez.notif.classify.Todos.TodoList(uid = com.rez.notif.classify.Todos.newUid(), name = "کارهای من", updated = System.currentTimeMillis()))
        TodoView(db.todoLists(), db.todos().filter { !it.deleted })
    }

    suspend fun saveTodoList(l: com.rez.notif.classify.Todos.TodoList) = withContext(Dispatchers.IO) {
        db.saveTodoList(l.copy(updated = System.currentTimeMillis())); changed()
    }

    suspend fun deleteTodoList(uid: String) = withContext(Dispatchers.IO) {
        db.todos().filter { it.listUid == uid }.forEach { com.rez.notif.notif.Reminders.cancelTodo(context, it.id) }
        db.deleteTodoList(uid); changed()
    }

    suspend fun saveTodo(t: com.rez.notif.classify.Todos.Todo): Long = withContext(Dispatchers.IO) {
        val id = db.saveTodo(t.copy(updated = System.currentTimeMillis()))
        com.rez.notif.notif.Reminders.scheduleTodo(context, t.copy(id = id))
        changed(); id
    }

    /**
     * Ticks a task. [toLedger]: its amount goes to the ledger as a hand-entered spending (category "کارها").
     * A repeating task (daily / weekly / monthly) gets its next copy when ticked done.
     */
    suspend fun setTodoDone(t: com.rez.notif.classify.Todos.Todo, done: Boolean, toLedger: Boolean = false) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db.saveTodo(t.copy(done = done, updated = now))
        if (done) com.rez.notif.notif.Reminders.cancelTodo(context, t.id) else com.rez.notif.notif.Reminders.scheduleTodo(context, t)
        if (done && t.repeat.isNotEmpty() && t.due > 0) {
            val zone = java.time.ZoneId.systemDefault()
            val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
            val dueDay: (Long) -> Long = { ms -> java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay() }
            com.rez.notif.classify.Todos.nextOccurrence(t, today, dueDay, now)?.let { next ->
                val id = db.saveTodo(next)
                com.rez.notif.notif.Reminders.scheduleTodo(context, next.copy(id = id))
            }
        }
        if (done && toLedger && t.toman > 0) {
            db.saveManualTx(Db.ManualTx(0, now, "دستی", t.toman * 10, 0, "کارها", t.title))
        }
        changed()
    }

    /** Soft delete (kept as a tombstone for sharing). */
    suspend fun deleteTodo(t: com.rez.notif.classify.Todos.Todo) = withContext(Dispatchers.IO) {
        db.saveTodo(t.copy(deleted = true, updated = System.currentTimeMillis()))
        com.rez.notif.notif.Reminders.cancelTodo(context, t.id)
        changed()
    }

    /** One list (with its tasks, deleted ones too) locked with [password], for a team or friends. */
    suspend fun todoFile(listUid: String, from: String, password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val lists = db.todoLists().filter { it.uid == listUid }
        val text = com.rez.notif.classify.Todos.encode(lists, db.todos().filter { it.listUid == listUid }, from)
        com.rez.notif.backup.BackupCrypto.encrypt(text.toByteArray(Charsets.UTF_8), password)
    }

    /** Opens a shared list file and merges it in. Returns (list name, added, changed); null when it is not a to-do file. */
    suspend fun mergeTodoFile(uri: Uri, password: CharArray): Triple<String, Int, Int>? = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("cannot read file")
        val shared = com.rez.notif.classify.Todos.decode(String(com.rez.notif.backup.BackupCrypto.decrypt(bytes, password), Charsets.UTF_8))
            ?: return@withContext null
        val m = com.rez.notif.classify.Todos.merge(db.todoLists(), db.todos(), shared.lists, shared.todos)
        m.lists.forEach { db.saveTodoList(it) }
        m.todos.forEach { t ->
            val id = db.saveTodo(t)
            com.rez.notif.notif.Reminders.scheduleTodo(context, t.copy(id = id))
        }
        changed()
        Triple(shared.lists.firstOrNull()?.name.orEmpty(), m.added, m.changed)
    }

    /** Open tasks due today or earlier, for the home screen. */
    suspend fun todayTodos(): List<com.rez.notif.classify.Todos.Todo> = withContext(Dispatchers.IO) {
        val zone = java.time.ZoneId.systemDefault()
        com.rez.notif.classify.Todos.openUntil(db.todos(), { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }, todayEpoch())
    }

    // ---------- the work assistant (کارها) ----------

    suspend fun assistantProfile(): com.rez.notif.classify.Assistant.Profile = withContext(Dispatchers.IO) { AssistantStore.load(db) }

    suspend fun saveAssistantProfile(p: com.rez.notif.classify.Assistant.Profile) = withContext(Dispatchers.IO) {
        AssistantStore.save(db, p)
        changed()
    }

    /** The assistant's memory: notes and reports it kept on the phone (newest first). */
    suspend fun assistantNotes(limit: Int = 300): List<Db.AssistantNote> = withContext(Dispatchers.IO) { db.assistantNotes(limit) }

    /** Saves a note/report in the assistant's memory. The same text twice in one day is kept once. Returns its id (0 when duplicate). */
    suspend fun addAssistantNote(kind: String, world: String, body: String, time: Long = System.currentTimeMillis()): Long = withContext(Dispatchers.IO) {
        val hash = com.rez.notif.classify.Assistant.norm(body).replace(Regex("\\s+"), " ").trim().hashCode().toString() + ":" + time / 86_400_000L
        val id = db.addAssistantNote(time, kind, world, body, hash)
        if (id > 0) changed()
        id.coerceAtLeast(0)
    }

    suspend fun deleteAssistantNote(id: Long) = withContext(Dispatchers.IO) { db.deleteAssistantNote(id); changed() }

    /** Turns the daily morning briefing on/off (a notification with today's tasks every morning). */
    fun setBriefing(on: Boolean, hour: Int = prefs.current.briefingHour) {
        prefs.update { it.copy(briefingOn = on, briefingHour = hour.coerceIn(0, 23)) }
        com.rez.notif.notif.Reminders.scheduleBriefing(context, on, hour)
    }

    /** True when the AI provider is connected (Pro + turned on + key and URL set). */
    fun aiReady(): Boolean {
        val s = prefs.current
        return s.aiOn && ProStore.isPro && s.aiKey.isNotBlank() && s.aiBaseUrl.isNotBlank()
    }

    /** The "test connection" button of the AI dialog: tries the typed address/key/model with one tiny message. */
    suspend fun testAi(baseUrl: String, apiKey: String, model: String): AiClient.CheckResult = withContext(Dispatchers.IO) {
        AiClient.check(baseUrl, apiKey, model)
    }

    /** One AI chat call; null on any failure (the app then falls back to its offline rules). */
    suspend fun aiAsk(system: String, msgs: List<AiClient.Msg>, maxTokens: Int = 400): String? = withContext(Dispatchers.IO) {
        if (!aiReady()) return@withContext null
        val s = prefs.current
        runCatching {
            AiClient.chat(s.aiBaseUrl, s.aiKey, s.aiModel, listOf(AiClient.Msg("system", system)) + msgs, maxTokens)
        }.getOrNull()
    }

    /**
     * Reads a spoken/typed note into a task: the offline rules always work; with the AI provider on, the model
     * refines the title, world, date and reminder (and falls back to the rules on any error).
     */
    suspend fun assistantCapture(text: String): com.rez.notif.classify.Assistant.Parsed = withContext(Dispatchers.IO) {
        val today = todayEpoch()
        val local = com.rez.notif.classify.Assistant.parse(text, today)
        if (!aiReady()) return@withContext local
        val p = AssistantStore.load(db)
        val j = Jalali.ofEpochDay(today)
        val todayText = String.format(java.util.Locale.US, "%04d/%02d/%02d", j.y, j.m, j.d)
        val answer = aiAsk(
            com.rez.notif.classify.Assistant.systemPrompt(p),
            listOf(AiClient.Msg("user", com.rez.notif.classify.Assistant.capturePrompt(p, text, todayText))),
            maxTokens = 350,
        ) ?: return@withContext local
        runCatching { com.rez.notif.classify.Assistant.applyAiJson(local, answer, today) }.getOrDefault(local)
    }

    /** The next question of the onboarding interview; the AI may reword it when connected. */
    suspend fun assistantOnboardingQuestion(p: com.rez.notif.classify.Assistant.Profile, step: Int, answered: String): String {
        val fallback = com.rez.notif.classify.Assistant.STEPS.getOrNull(step.coerceIn(0, com.rez.notif.classify.Assistant.STEPS.lastIndex))?.question.orEmpty()
        val answer = aiAsk(com.rez.notif.classify.Assistant.systemPrompt(p), listOf(AiClient.Msg("user", com.rez.notif.classify.Assistant.onboardingPrompt(p, step, answered))), 120)
            ?: return fallback
        return answer.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(220) ?: fallback
    }

    /** Polishes a draft report with the AI provider; null when it is off or failed. */
    suspend fun assistantPolishReport(p: com.rez.notif.classify.Assistant.Profile, world: String, period: String, draft: String): String? =
        aiAsk(
            com.rez.notif.classify.Assistant.systemPrompt(p),
            listOf(AiClient.Msg("user", com.rez.notif.classify.Assistant.reportPrompt(p, world, period, draft))),
            maxTokens = 800,
        )?.takeIf { it.isNotBlank() }

    /** The list of a world ("برند شخصی"، "شرکت"، "کارهای من"), made the first time. Returns its uid. */
    suspend fun worldListUid(world: String): String = withContext(Dispatchers.IO) {
        val name = world.ifBlank { com.rez.notif.classify.Assistant.GENERAL }
        db.todoLists().firstOrNull { it.name == name }?.uid ?: run {
            val uid = com.rez.notif.classify.Todos.newUid()
            db.saveTodoList(com.rez.notif.classify.Todos.TodoList(uid = uid, name = name, color = colorForWorld(name), updated = System.currentTimeMillis()))
            changed()
            uid
        }
    }

    private fun colorForWorld(world: String): Long = when (world) {
        com.rez.notif.classify.Assistant.BRAND -> 0xFFE57BB8
        com.rez.notif.classify.Assistant.COMPANY -> 0xFF5B8CFF
        else -> 0xFF3FB27F
    }

    /**
     * Writes the work report of [world] for [period] ("امروز"، "این هفته"، "این ماه") from the tasks and the notes.
     * [polish] true and the AI on: the report is made nicer by the model. Returns the report text.
     */
    suspend fun buildWorkReport(world: String, period: String, polish: Boolean = false): String = withContext(Dispatchers.IO) {
        val profile = AssistantStore.load(db)
        val today = todayEpoch()
        val (from, to) = com.rez.notif.classify.Assistant.periodRange(period, today)
        val zone = java.time.ZoneId.systemDefault()
        fun dayOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
        val hhmm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        // "برند شخصی"/"شرکت": their own list. "همه": every list that is not a world list.
        val worldLists = db.todoLists()
        val ids = when (world) {
            com.rez.notif.classify.Assistant.BRAND, com.rez.notif.classify.Assistant.COMPANY -> worldLists.filter { it.name == world }.map { it.uid }.toSet()
            else -> worldLists.filter { it.name !in com.rez.notif.classify.Assistant.WORLDS }.map { it.uid }.toSet()
        }
        val all = db.todos().filter { !it.deleted && it.listUid in ids }
        // Done in the period: a done task's `updated` is when it was ticked.
        val done = all.filter { it.done && dayOf(it.updated) in from..to }.sortedBy { it.updated }
        // Open: due in the period, or without a date and not done (carried over).
        val open = all.filter { !it.done && ((it.due > 0 && dayOf(it.due) in from..to) || (it.due == 0L && period == "امروز")) }.sortedBy { it.due }
        val notes = db.assistantNotes(100).filter { it.kind == "note" && dayOf(it.time) in from..to && (world == com.rez.notif.classify.Assistant.GENERAL || it.world == world) }.map { it.body }
        val draft = com.rez.notif.classify.Assistant.buildReport(
            profile, world, period,
            done.map { com.rez.notif.classify.Assistant.ReportItem(it.title, true, it.toman, if (it.due > 0) hhmm.format(java.util.Date(it.due)) else "", it.note) },
            open.map { com.rez.notif.classify.Assistant.ReportItem(it.title, false, it.toman, if (it.due > 0) com.rez.notif.ui.components.fa(com.rez.notif.classify.Jalali.dayMonth(dayOf(it.due))) + " " + hhmm.format(java.util.Date(it.due)) else "", it.note) },
            notes,
        )
        if (polish && aiReady()) assistantPolishReport(profile, world, period, draft) ?: draft else draft
    }

    // ---------- partner (Pro) ----------

    /** My summary for the partner: no SMS text, no card or account numbers. */
    suspend fun partnerSnapshot(name: String): com.rez.notif.classify.PartnerShare.Snapshot {
        val month = thisMonth()
        val v = ledger(month)
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val all = ledgerEntries(now - 120L * 86_400_000L, Long.MAX_VALUE)
            val spent = v.entries.filter { it.counted && it.out > 0 }
            com.rez.notif.classify.PartnerShare.Snapshot(
                name = name, made = now,
                totalRial = Ledger.freshTotal(Ledger.currentBalances(all, now), now),
                month = month,
                spentRial = spent.sumOf { it.out },
                incomeRial = v.entries.filter { it.counted && it.inn > 0 }.sumOf { it.inn },
                categories = spent.groupBy { it.category ?: "بی‌دسته" }.map { (c, l) -> c to l.sumOf { it.out } }.sortedByDescending { it.second },
                plans = upcomingPlanNow(45).map { com.rez.notif.classify.PartnerShare.Plan(it.title, it.day, it.toman, it.kind.name) },
                savings = db.goals().map { com.rez.notif.classify.PartnerShare.Saving(it.title, it.target, it.saved) },
                // The month's installments and bills ("قسط و قبض‌های من") with this month's paid state.
                bills = db.myBills().sortedBy { it.day }.map {
                    com.rez.notif.classify.PartnerShare.Bill(it.title, it.amount, it.day, it.remaining, isPaid(it.id, month))
                },
            )
        }
    }

    /** The partner file: [partnerSnapshot] locked with [password]. */
    suspend fun partnerFile(name: String, password: CharArray): ByteArray {
        val s = partnerSnapshot(name)
        return withContext(Dispatchers.IO) {
            com.rez.notif.backup.BackupCrypto.encrypt(com.rez.notif.classify.PartnerShare.encode(s).toByteArray(Charsets.UTF_8), password)
        }
    }

    /** Opens a partner file. Throws BackupCrypto errors on a wrong password; null when it is not a partner file. */
    suspend fun readPartnerFile(uri: Uri, password: CharArray): com.rez.notif.classify.PartnerShare.Snapshot? = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("cannot read file")
        com.rez.notif.classify.PartnerShare.decode(String(com.rez.notif.backup.BackupCrypto.decrypt(bytes, password), Charsets.UTF_8))
    }

    suspend fun trips(): List<com.rez.notif.classify.DongTrip> = withContext(Dispatchers.IO) { db.trips() }

    suspend fun trip(id: Long): com.rez.notif.classify.DongTrip? = withContext(Dispatchers.IO) { db.trips().firstOrNull { it.id == id } }

    suspend fun saveTrip(t: com.rez.notif.classify.DongTrip): Long = withContext(Dispatchers.IO) { db.saveTrip(t).also { changed() } }

    suspend fun deleteTrip(id: Long) = withContext(Dispatchers.IO) { db.deleteTrip(id); changed() }

    /** After "days before" changes: move every hand-entered bill's reminder. */
    suspend fun rescheduleMyBills() = withContext(Dispatchers.IO) {
        db.myBills().forEach { com.rez.notif.notif.Reminders.scheduleBill(context, it) }
    }

    /** The newest login code from the last 30 minutes: (code, from). For the quick-settings tile. */
    fun latestCode(): Pair<String, String>? {
        val now = System.currentTimeMillis()
        return db.query(ItemQuery(category = Category.OTP.id, sinceMillis = now - 30 * 60_000L, limit = 5)).firstNotNullOfOrNull { i ->
            Classifier.extractCode(i.title + "\n" + i.body)?.let { it to (if (i.source == Source.SMS) ContactNames.label(i.sender) else i.appName) }
        }
    }

    // ---------- bank summary ----------

    data class BankAccount(val sender: String, val balance: Long, val time: Long)
    data class MoneySummary(
        val out: Long, val inn: Long, val count: Int, val accounts: List<BankAccount>, val since: Long,
        /** Moved between the user's own accounts (rial); not in [out] or [inn]. */
        val internal: Long = 0,
        /** Money per kind of transaction (rial), biggest first. */
        val byKind: List<Pair<com.rez.notif.classify.Spending.Kind, Long>> = emptyList(),
    )

    /** Bank SMS between [since] and [until], read and tagged (own transfers, card transfer, online, store...). */
    private fun bankTagged(since: Long, until: Long = Long.MAX_VALUE): Pair<List<Item>, List<com.rez.notif.classify.Spending.Tagged>> {
        val items = db.query(ItemQuery(category = Category.BANK.id, source = Source.SMS, sinceMillis = since, limit = 5000)).filter { it.timestamp < until }
        val txs = items.mapNotNull { i ->
            val tx = Money.parse(i.body) ?: return@mapNotNull null
            if (tx.out == 0L && tx.inn == 0L) null else com.rez.notif.classify.Spending.Tx(i.id, i.timestamp, i.sender, i.body, tx.out, tx.inn)
        }
        return items to com.rez.notif.classify.Spending.tag(txs)
    }

    /** Spending and income of the last 30 days from bank SMS, and the latest balance of each bank. Rial. */
    suspend fun moneySummary(): MoneySummary? = withContext(Dispatchers.IO) {
        val since = System.currentTimeMillis() - 30 * 86_400_000L
        val (items, tagged) = bankTagged(since)
        val accounts = LinkedHashMap<String, BankAccount>()
        for (i in items) { // newest first
            val b = Money.parse(i.body)?.balance ?: continue
            if (i.sender !in accounts) accounts[i.sender] = BankAccount(i.sender, b, i.timestamp)
        }
        val s = com.rez.notif.classify.Spending.summarize(tagged)
        if (tagged.isEmpty() && accounts.isEmpty()) null
        else MoneySummary(s.out, s.inn, s.count, accounts.values.toList(), since, s.internal, s.byKind)
    }

    // ---------- first scan (the "first brain") ----------

    /** Reads every SMS, classifies, fixes gaps by sender, stores, and returns category suggestions. */
    suspend fun firstScan(onProgress: (done: Int, total: Int) -> Unit): List<Analyzer.Suggestion> =
        withContext(Dispatchers.IO) {
            val raws = SmsReader.readInbox(context, 0L, onProgress)
            val items = raws.map { smsToItem(it) }.filter(::keepSms)
            val msgs = items.map { Analyzer.Msg(it.sourceKey, it.sender, it.body, Category.of(it.category)) }
            Analyzer.smoothBySender(msgs)
            val dayAgo = System.currentTimeMillis() - 86_400_000L
            val smoothed = items.zip(msgs) { item, m ->
                val cat = if (item.vipId > 0 && m.category == Category.ADS) Category.PERSONAL else m.category
                item.copy(
                    category = cat.id,
                    isAd = cat == Category.ADS,
                    isValuable = item.isValuable && cat != Category.ADS,
                    // Old messages count as already read; only the last day shows as new.
                    isRead = item.timestamp < dayAgo,
                )
            }
            db.insertAll(smoothed)
            // The small model learns from what the rules sorted and tries the leftovers in "Other".
            runCatching { relabelOthers() }
            // Notifications caught so far also count toward the suggestions.
            val notifMsgs = db.query(ItemQuery(source = Source.NOTIFICATION, includeAds = true, limit = 5000))
                .map { Analyzer.Msg(it.sourceKey, it.appName, it.title + " " + it.body, Category.of(it.category)) }
            changed()
            Analyzer.suggest(msgs + notifMsgs)
        }

    /** Import SMS that arrived while the app could not listen (e.g. after a reboot). */
    suspend fun syncSms(): Int = withContext(Dispatchers.IO) {
        // Look one day back from the newest stored SMS, so nothing at the edge is missed.
        val since = (db.latestSmsTime() - 86_400_000L).coerceAtLeast(0L)
        val n = db.insertAll(SmsReader.readInbox(context, since).map { smsToItem(it) }.filter(::keepSms))
        if (n > 0) changed()
        n
    }

    // ---------- reads ----------

    suspend fun items(q: ItemQuery): List<Item> = withContext(Dispatchers.IO) { db.query(withContactSearch(q)) }

    /** Searching a contact's name also finds their SMS (which are stored under the number). */
    private fun withContactSearch(q: ItemQuery): ItemQuery {
        val text = q.text?.trim().orEmpty()
        if (text.length < 2) return q
        val tails = ContactNames.names.value.filterValues { it.contains(text, ignoreCase = true) }.keys.toList()
        return if (tails.isEmpty()) q else q.copy(textSenderTails = tails)
    }
    suspend fun item(id: Long): Item? = withContext(Dispatchers.IO) { db.get(id) }
    suspend fun count(q: ItemQuery): Int = withContext(Dispatchers.IO) { db.count(q) }
    suspend fun categoryCounts(): List<CategoryCount> = withContext(Dispatchers.IO) { db.categoryCounts() }

    suspend fun stats(): Stats = withContext(Dispatchers.IO) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        val starts = (0 until 7).map { cal.timeInMillis.also { cal.add(Calendar.DAY_OF_YEAR, 1) } }
        db.stats(starts)
    }

    // ---------- user actions ----------

    /**
     * Moves an item to another category. With [wholeSender] the app also learns:
     * every past and future message from that sender/app goes to the new category.
     */
    suspend fun setCategory(item: Item, category: Category, wholeSender: Boolean) = withContext(Dispatchers.IO) {
        val isAd = category == Category.ADS
        if (wholeSender) {
            val key = Classifier.senderKey(
                Classifier.Input(item.source == Source.SMS, item.sender, item.title, item.body, item.packageName),
            )
            db.putOverride(key, category.id)
            overrides = null
            val who = if (item.source == Source.SMS) item.sender else item.packageName
            db.updateCategoryForSender(who, item.source, category.id, isAd)
        } else {
            db.updateCategory(item.id, category.id, isAd)
        }
        learnerStale = true
        changed()
    }

    suspend fun toggleStar(item: Item) = withContext(Dispatchers.IO) {
        db.setStarred(item.id, !item.isStarred)
        changed()
    }

    suspend fun markRead(items: List<Item>) = withContext(Dispatchers.IO) {
        val unread = items.filter { !it.isRead }
        val ids = unread.map { it.id }
        if (ids.isNotEmpty()) {
            db.markRead(ids)
            unread.filter { it.source == Source.SMS }.map { it.sender }.distinct().forEach { DefaultSms.markRead(context, it) }
            changed()
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        db.deleteAll()
        changed()
    }

    // ---------- delete and cleanup ----------

    /** Hides items from the app (the phone's own SMS inbox is not touched). Returns their ids for undo. */
    suspend fun delete(items: List<Item>): List<Long> = withContext(Dispatchers.IO) {
        val ids = items.map { it.id }
        db.delete(ids)
        removeFromPhone(ids)
        changed()
        ids
    }

    suspend fun undoDelete(ids: List<Long>) = withContext(Dispatchers.IO) {
        db.delete(ids, deleted = false)
        putBackOnPhone(ids)
        changed()
    }

    /** SMS we removed from the phone's inbox, kept for a while so "undo" can put them back. */
    private val removedFromPhone = java.util.concurrent.ConcurrentHashMap<Long, Item>()

    /** Phase 5: when Notif is the default SMS app and the user wants it, deleting also deletes on the phone. */
    private fun removeFromPhone(ids: List<Long>) {
        if (!prefs.current.phoneDelete || ids.isEmpty() || !DefaultSms.isDefault(context)) return
        if (removedFromPhone.size > 5000) removedFromPhone.clear()
        db.smsByIds(ids).forEach { item ->
            if (DefaultSms.deleteFromPhone(context, item.sender, item.body, item.timestamp) > 0) removedFromPhone[item.id] = item
        }
    }

    private fun putBackOnPhone(ids: List<Long>) {
        ids.forEach { id ->
            val item = removedFromPhone.remove(id) ?: return@forEach
            DefaultSms.writeInbox(
                context,
                RawSms(-1, item.sender, item.body, item.timestamp, DefaultSms.subIdForSlot(context, item.simSlot)),
                sentAt = item.timestamp,
                read = true,
            )
        }
    }

    /** Everything from the same SMS sender, or the same app. */
    suspend fun deleteFromSender(item: Item): List<Long> = withContext(Dispatchers.IO) {
        val ids = if (item.source == Source.SMS) {
            db.ids(ItemQuery(source = Source.SMS, sender = item.sender, includeAds = true))
        } else {
            db.ids(ItemQuery(source = Source.NOTIFICATION, packageName = item.packageName, includeAds = true))
        }
        db.delete(ids)
        removeFromPhone(ids)
        changed()
        ids
    }

    // ---------- learned rules ----------

    /** A rule the app learned when the user moved "all from this sender" to a category. */
    data class Learned(val key: String, val who: String, val isSms: Boolean, val category: Category)

    suspend fun learned(): List<Learned> = withContext(Dispatchers.IO) {
        db.overrides().map { (key, cat) ->
            val isSms = key.startsWith("sms:")
            val raw = key.substringAfter(':')
            val who = if (isSms) raw else runCatching {
                context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(raw, 0)).toString()
            }.getOrDefault(raw)
            Learned(key, who, isSms, Category.of(cat))
        }.sortedBy { it.who }
    }

    suspend fun changeLearned(key: String, category: Category) = withContext(Dispatchers.IO) {
        db.putOverride(key, category.id)
        overrides = null
        if (key.startsWith("app:")) {
            db.updateCategoryForSender(key.removePrefix("app:"), Source.NOTIFICATION, category.id, category == Category.ADS)
        }
        changed()
    }

    /** Forgets a rule. Items keep their category; new ones go back to the built-in rules. */
    suspend fun forgetLearned(key: String) = withContext(Dispatchers.IO) {
        db.removeOverride(key)
        overrides = null
        changed()
    }

    // ---------- password wallet ----------

    fun walletCount(): Int = db.walletCount()

    /** All wallet entries, unlocked. Needs [WalletVault] to be open (throws WalletVault.Locked otherwise). */
    suspend fun walletEntries(): List<WalletEntry> = withContext(Dispatchers.IO) {
        db.walletRows().map { (base, data) -> WalletCodec.decode(base, WalletVault.decrypt(data)) }
    }

    suspend fun walletSave(e: WalletEntry): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db.walletPut(e.id, e.title.trim(), e.kind.name, WalletVault.encrypt(WalletCodec.encode(e)), now)
    }

    suspend fun walletDelete(id: Long) = withContext(Dispatchers.IO) { db.walletDelete(id) }

    /**
     * Imports a password export (CSV from Google, Edge, Firefox, Bitwarden...). Skips what is already in the
     * wallet. Returns (added, found). Needs the wallet open; throws WalletVault.Locked otherwise.
     */
    suspend fun walletImport(uri: Uri): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("cannot read file")
        val found = com.rez.notif.wallet.PasswordCsv.parse(text)
        val have = walletEntries().map { Triple(it.title, it.username, it.secret) }.toMutableSet()
        var added = 0
        for (e in found) {
            val k = Triple(e.title, e.username, e.secret)
            if (k in have) continue
            db.walletPut(0, e.title.trim(), e.kind.name, WalletVault.encrypt(WalletCodec.encode(e)), System.currentTimeMillis())
            have += k
            added++
        }
        added to found.size
    }

    // ---------- move messages to another phone ----------

    /** What to take: these categories, plus (optionally) chosen people and starred/valuable ones, since [sinceMillis]. Ads never. */
    data class TransferChoice(val categories: Set<String>, val vip: Boolean, val kept: Boolean, val sinceMillis: Long?)

    private suspend fun transferItems(c: TransferChoice): List<Item> = withContext(Dispatchers.IO) {
        db.query(ItemQuery(sinceMillis = c.sinceMillis, limit = 500_000)).filter { i ->
            !i.isAd && (i.category in c.categories || (c.vip && i.vipId > 0) || (c.kept && (i.isStarred || i.isValuable)))
        }
    }

    suspend fun transferCount(c: TransferChoice): Int = transferItems(c).size

    /** Writes the chosen messages (and the chosen people) to [uri], locked with [password]. Returns how many messages. */
    suspend fun exportTransfer(uri: Uri, password: CharArray, c: TransferChoice): Int = withContext(Dispatchers.IO) {
        val items = transferItems(c)
        val vips = db.vips()
        val vipName = vips.associate { it.id to it.name }
        val rows = ArrayList<List<String>>()
        vips.forEach { v -> rows += listOf("V", v.name, v.numbers.joinToString(",")) }
        items.forEach { i ->
            rows += listOf(
                "I", i.source.name, i.sourceKey, i.packageName, i.appName, i.sender, i.title, i.body, i.timestamp.toString(),
                i.simSlot.toString(), i.category, b(i.isValuable), b(i.isStarred), b(i.isRead), vipName[i.vipId].orEmpty(),
            )
        }
        val locked = BackupCrypto.encrypt(com.rez.notif.classify.Records.encode(rows).toByteArray(Charsets.UTF_8), password)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(locked) } ?: error("cannot write file")
        items.size
    }

    private fun b(v: Boolean) = if (v) "1" else "0"

    data class TransferResult(val added: Int, val total: Int, val inbox: Int)

    /**
     * Adds the messages in a transfer file to this phone; what is already here is skipped. With [toInbox] (and Notif as
     * the phone's SMS app), new SMS are also written into the phone's own messages. Throws BackupCrypto / Records errors.
     */
    suspend fun importTransfer(uri: Uri, password: CharArray, toInbox: Boolean): TransferResult = withContext(Dispatchers.IO) {
        val data = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("cannot read file")
        val rows = com.rez.notif.classify.Records.decode(BackupCrypto.decrypt(data, password).toString(Charsets.UTF_8))
        val vipIds = db.vips().associate { it.name to it.id }.toMutableMap()
        rows.filter { it.firstOrNull() == "V" && it.size >= 3 }.forEach { r ->
            if (r[1] !in vipIds) vipIds[r[1]] = db.addVip(r[1], r[2].split(',').filter { it.isNotBlank() })
        }
        vipCache = null
        val inbox = toInbox && com.rez.notif.sms.DefaultSms.isDefault(context)
        var added = 0; var total = 0; var wrote = 0
        rows.filter { it.firstOrNull() == "I" && it.size >= 15 }.forEach { r ->
            total++
            val item = runCatching {
                Item(
                    source = Source.valueOf(r[1]), sourceKey = r[2], packageName = r[3], appName = r[4], sender = r[5], title = r[6],
                    body = r[7], timestamp = r[8].toLong(), simSlot = r[9].toIntOrNull() ?: 0, category = r[10],
                    isValuable = r[11] == "1", isStarred = r[12] == "1", isRead = r[13] == "1", vipId = vipIds[r[14]] ?: 0,
                )
            }.getOrNull() ?: return@forEach
            if (db.insert(item)) {
                added++
                if (inbox && item.source == Source.SMS) {
                    com.rez.notif.sms.DefaultSms.writeInbox(context, com.rez.notif.sms.RawSms(0, item.sender, item.body, item.timestamp, -1), item.timestamp, read = true)
                    wrote++
                }
            }
        }
        changed()
        TransferResult(added, total, wrote)
    }

    // ---------- backup ----------

    /** Writes a password-locked copy of everything in the app to [uri]. */
    /** [includeWallet] false: the password wallet is left out (the weekly auto backup cannot ask for a fingerprint). */
    suspend fun exportBackup(uri: Uri, password: CharArray, includeWallet: Boolean = true) = withContext(Dispatchers.IO) {
        val tmp = java.io.File(context.cacheDir, "backup.db")
        try {
            // Wallet secrets only open on this phone, so they go into the backup unlocked
            // (the whole backup file is locked with the backup password right after).
            val wallet = if (includeWallet && db.walletCount() > 0) {
                db.walletRows().map { (base, data) -> base to WalletVault.decrypt(data) }
            } else emptyList()
            db.snapshotTo(tmp)
            android.database.sqlite.SQLiteDatabase.openDatabase(tmp.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use { d ->
                runCatching { d.execSQL("DELETE FROM wallet") }
                d.execSQL("CREATE TABLE wallet_export (title TEXT, kind TEXT, data TEXT, updated INTEGER)")
                for ((base, plainData) in wallet) {
                    d.execSQL(
                        "INSERT INTO wallet_export VALUES (?, ?, ?, ?)",
                        arrayOf<Any>(base.title, base.kind.name, plainData, base.updated),
                    )
                }
            }
            val locked = BackupCrypto.encrypt(tmp.readBytes(), password)
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(locked) } ?: error("cannot write file")
        } finally {
            tmp.delete()
        }
    }

    /** Replaces everything in the app with the backup in [uri]. Throws BackupCrypto errors on a bad file/password. */
    suspend fun importBackup(uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val data = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("cannot read file")
        val plain = BackupCrypto.decrypt(data, password)
        if (!plain.copyOfRange(0, 15).contentEquals("SQLite format 3".toByteArray())) throw BackupCrypto.NotABackup()
        val tmp = java.io.File(context.cacheDir, "restore.db")
        tmp.writeBytes(plain)
        try {
            // Make sure it really is our database before touching the current one, and take the wallet out.
            val walletPlain = ArrayList<Pair<WalletEntry, String>>()
            android.database.sqlite.SQLiteDatabase.openDatabase(tmp.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use { d ->
                d.rawQuery("SELECT COUNT(*) FROM items", null).use { it.moveToFirst() }
                runCatching {
                    d.rawQuery("SELECT title, kind, data, updated FROM wallet_export", null).use { c ->
                        while (c.moveToNext()) {
                            val kind = runCatching { WalletKind.valueOf(c.getString(1)) }.getOrDefault(WalletKind.LOGIN)
                            walletPlain += WalletEntry(title = c.getString(0), kind = kind, updated = c.getLong(3)) to c.getString(2)
                        }
                    }
                }
                runCatching { d.execSQL("DROP TABLE IF EXISTS wallet_export") }
                runCatching { d.execSQL("DELETE FROM wallet") }
            }
            // Lock the wallet entries with this phone's key before replacing anything (needs the finger).
            val walletLocked = walletPlain.map { (base, plainData) -> base to WalletVault.encrypt(plainData) }
            db.restoreFrom(tmp)
            for ((base, data) in walletLocked) db.walletPut(0, base.title, base.kind.name, data, base.updated)
        } finally {
            tmp.delete()
        }
        overrides = null
        vipCache = null
        rulesCache = null
        changed()
    }

    // ---------- chosen people ----------

    data class VipSummary(val person: VipPerson, val count: Int, val last: Long)

    suspend fun vipSummaries(): List<VipSummary> = withContext(Dispatchers.IO) {
        tidyVips()
        val counts = db.vipCounts()
        db.vips().map { p -> VipSummary(p, counts[p.id]?.first ?: 0, counts[p.id]?.second ?: 0L) }
            .sortedByDescending { it.last }
    }

    suspend fun addVip(name: String, rawNumbers: List<String>): Long = withContext(Dispatchers.IO) {
        val numbers = rawNumbers.mapNotNull { VipMatcher.key(it) }.distinct()
        val id = db.addVip(name.trim().ifEmpty { rawNumbers.firstOrNull() ?: "?" }, numbers)
        vipCache = null
        tidyVips(force = true)
        id
    }

    /**
     * One person = one entry: a chosen person whose number is in the contacts gets the contact's name and
     * all of the contact's numbers, and entries with the same name are folded together.
     */
    private fun tidyVips(force: Boolean = false) {
        ContactNames.ensure(context)
        val names = ContactNames.names.value
        var changed = false
        if (names.isNotEmpty()) {
            for (v in db.vips()) {
                val contact = v.numbers.firstNotNullOfOrNull { names[it] } ?: continue
                val all = names.filterValues { it == contact }.keys
                val newName = if (v.name.none { it.isLetter() }) contact else v.name
                val newNumbers = (v.numbers + all).distinct()
                if (newName != v.name || newNumbers.size != v.numbers.size) {
                    db.updateVip(v.id, newName, newNumbers)
                    changed = true
                }
            }
        }
        if (db.mergeVipsByName()) changed = true
        if (changed || force) {
            vipCache = null
            retagVips()
        }
    }

    suspend fun removeVip(id: Long) = withContext(Dispatchers.IO) {
        db.removeVip(id)
        vipCache = null
        changed()
    }

    /** Finds old messages of chosen people, also ones deleted before, and files them under that person. */
    private fun retagVips() {
        val people = vipPeople()
        val byVip = HashMap<Long, MutableList<Long>>()
        db.allForVipScan().forEach { row ->
            val isSms = row[1] == Source.SMS.name
            VipMatcher.match(people, isSms, row[2], if (isSms) "" else row[3], row[4])?.let { p ->
                byVip.getOrPut(p.id) { ArrayList() } += row[0].toLong()
            }
        }
        byVip.forEach { (vipId, ids) ->
            db.setVip(ids, vipId)
            db.delete(ids, deleted = false) // a chosen person's messages are never lost
        }
        changed()
    }

    /**
     * Opens where the user can reply: the SMS conversation, or the exact chat/email of a notification
     * (when it is still live), otherwise the app itself.
     */
    fun openSource(activityContext: Context, item: Item): Boolean {
        return try {
            if (item.source == Source.SMS) {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(item.sender)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(intent)
                true
            } else {
                val pi = contentIntents[item.sourceKey]
                if (pi != null && sendPending(pi)) return true
                val launch = activityContext.packageManager.getLaunchIntentForPackage(item.packageName) ?: return false
                activityContext.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    // ---------- quick reply ----------

    /** SMS can always be answered (sent from the same SIM); a notification only while its reply button is known. */
    fun canReply(item: Item): Boolean =
        item.source == Source.SMS && item.sender.any { it.isDigit() } || replyActions.containsKey(item.sourceKey)

    /** Sends [text] as an answer. Returns false if it could not be sent. */
    fun reply(item: Item, text: String): Boolean = try {
        if (item.source == Source.SMS) {
            DefaultSms.send(context, item.sender, text, item.simSlot)
        } else {
            val a = replyActions[item.sourceKey] ?: return false
            val inputs = a.remoteInputs ?: return false
            val results = android.os.Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
            val fill = Intent()
            android.app.RemoteInput.addResultsToIntent(inputs, fill, results)
            a.actionIntent.send(context, 0, fill)
            true
        }
    } catch (e: Exception) {
        false
    }

    private fun sendPending(pi: PendingIntent): Boolean = try {
        if (Build.VERSION.SDK_INT >= 34) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            pi.send(context, 0, null, null, null, null, opts.toBundle())
        } else {
            pi.send()
        }
        true
    } catch (e: PendingIntent.CanceledException) {
        false
    }
}
