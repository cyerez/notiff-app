package com.rez.notif.data

import android.content.Context
import com.rez.notif.i18n.I18n
import com.rez.notif.i18n.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The look of the whole app. Each style has light and dark versions. More styles come in phase 3. */
/** [pro]: part of "شاخ گاو حرفه‌ای" (Pro). */
enum class AppStyle(val label: String, val pro: Boolean = false) {
    /** The default since 3.2: deep blue glass, bank-app look. */
    MIDNIGHT("آبی شب"),
    PISTACHIO("پسته و زعفران"),
    GLASS("شیشه‌ای نئونی"),
    PEACH("کوهستان هلویی"),
    SEASONS("چهار فصل"),
    CYBER("سایبرپانک", pro = true),
    STEAM("استیم‌پانک", pro = true),
    RETRO("رترو پیکسلی", pro = true),
    MEADOW("دشت جیبلی", pro = true),
}

/** Which season the "four seasons" style shows. AUTO follows the Persian calendar (Farvardin = spring). */
enum class Season(val label: String) {
    AUTO("خودکار از تقویم"),
    SPRING("بهار"),
    SUMMER("تابستون"),
    AUTUMN("پاییز"),
    WINTER("زمستون"),
}

/** Accent colors of the glass theme (taken from the sample designs). */
enum class Accent(val label: String, val color: Long, val second: Long) {
    NEON_BLUE("آبی نئونی", 0xFF3D7BFF, 0xFF5CF2FF),
    AQUA("فیروزه‌ای", 0xFF14B8A6, 0xFF5CF2FF),
    PURPLE("بنفش", 0xFF8B5CF6, 0xFFF472B6),
    SUNSET("نارنجی", 0xFFFF8A3D, 0xFFFACC15),
    ROSE("صورتی", 0xFFF472B6, 0xFF8B5CF6),
}

data class Settings(
    val onboardingDone: Boolean = false,
    val firstScanDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.NEON_BLUE,
    val style: AppStyle = AppStyle.MIDNIGHT,
    val season: Season = Season.AUTO,
    /** Asked once for contacts access (to show names instead of numbers). */
    val contactsAsked: Boolean = false,
    /** Phase 5 (Notif is the default SMS app): ad SMS never reach the phone's inbox. */
    val blockAdSms: Boolean = false,
    /** Phase 5: deleting in Notif also deletes the SMS from the phone (undo puts it back). */
    val phoneDelete: Boolean = true,
    val language: Lang = Lang.FA,
    val animations: Boolean = true,
    /** How strong the background picture is: 0 full, 1 soft, 2 very soft. */
    val backdropDim: Int = 1,
    /** Ask for fingerprint / phone PIN when opening the app. */
    val appLock: Boolean = false,
    val relock: RelockMode = RelockMode.APP_CLOSED,
    /** Bank alerts (toman): balance below [lowBalance], or one spend at least [bigSpend]. */
    val lowBalanceOn: Boolean = false,
    val lowBalance: Long = 1_000_000,
    val bigSpendOn: Boolean = false,
    val bigSpend: Long = 5_000_000,
    /** Remind bills and installments found in SMS, [billDaysBefore] days before the due date (0 = that morning). */
    val billReminders: Boolean = true,
    /** Ledger: after an unknown bank spending, ask "what was this?" with category buttons. */
    val ledgerAsk: Boolean = true,
    val billDaysBefore: Int = 3,
    /** Messages the user said are not bills ("این قسط نیست"), by item id. */
    val ignoredBills: Set<String> = emptySet(),
    /** Hand-entered installments ticked as paid: "billId:yyyymm" (Persian month). */
    val paidBills: Set<String> = emptySet(),
    /** Bills the user unticked as not paid this month ("billId:yyyymm"): the automatic match leaves them alone. */
    val unpaidBills: Set<String> = emptySet(),
    /** One-time cleanup ran: SMS stored before the app became a money manager are hidden. */
    val smsPruned: Boolean = false,
    /** Work assistant (Pro): the AI provider used for the onboarding interview and smarter task capture. Off = offline rules only. */
    val aiOn: Boolean = false,
    /** OpenAI-compatible chat completions base URL, e.g. https://api.openai.com/v1 or a proxy. */
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiKey: String = "",
    val aiModel: String = "gpt-4o-mini",
    /** Morning briefing: one notification a day with today's tasks and the overdue ones. */
    val briefingOn: Boolean = false,
    val briefingHour: Int = 8,
    /** The user's own order for the bank cards (account keys, see Ledger.Balance.account); empty = default order. */
    val accountOrder: List<String> = emptyList(),
)

/** When the fingerprint lock comes back after unlocking once. */
enum class RelockMode(val label: String) {
    APP_CLOSED("فقط وقتی اپ رو کامل ببندی"),
    SCREEN_OFF("وقتی صفحه گوشی خاموش بشه"),
    AFTER_30S("۳۰ ثانیه بعد از بیرون رفتن"),
}

/** Small settings store on top of SharedPreferences, exposed as a flow for the UI. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load().also { I18n.lang = it.language })
    val state: StateFlow<Settings> = _state.asStateFlow()
    val current: Settings get() = _state.value

    private fun load() = Settings(
        onboardingDone = sp.getBoolean("onboardingDone", false),
        firstScanDone = sp.getBoolean("firstScanDone", false),
        themeMode = runCatching { ThemeMode.valueOf(sp.getString("themeMode", null)!!) }.getOrDefault(ThemeMode.SYSTEM),
        accent = runCatching { Accent.valueOf(sp.getString("accent", null)!!) }.getOrDefault(Accent.NEON_BLUE),
        // v3 "شاخ گاو": everyone moves once to the calm default; the old themes stay in Settings.
        // v3.2: everyone moves once to night blue (the new default); other styles stay in Settings.
        style = if (!sp.getBoolean("style4", false)) AppStyle.MIDNIGHT
            else runCatching { AppStyle.valueOf(sp.getString("style", null)!!) }.getOrDefault(AppStyle.MIDNIGHT),
        blockAdSms = sp.getBoolean("blockAdSms", false),
        phoneDelete = sp.getBoolean("phoneDelete", true),
        contactsAsked = sp.getBoolean("contactsAsked", false),
        season = runCatching { Season.valueOf(sp.getString("season", null)!!) }.getOrDefault(Season.AUTO),
        language = runCatching { Lang.valueOf(sp.getString("language", null)!!) }.getOrDefault(Lang.FA),
        animations = sp.getBoolean("animations", true),
        backdropDim = sp.getInt("backdropDim", 1),
        appLock = sp.getBoolean("appLock", false),
        relock = runCatching { RelockMode.valueOf(sp.getString("relock", null)!!) }.getOrDefault(RelockMode.APP_CLOSED),
        lowBalanceOn = sp.getBoolean("lowBalanceOn", false),
        lowBalance = sp.getLong("lowBalance", 1_000_000),
        bigSpendOn = sp.getBoolean("bigSpendOn", false),
        bigSpend = sp.getLong("bigSpend", 5_000_000),
        billReminders = sp.getBoolean("billReminders", true),
        ledgerAsk = sp.getBoolean("ledgerAsk", true),
        billDaysBefore = sp.getInt("billDaysBefore2", 3),
        ignoredBills = sp.getStringSet("ignoredBills", emptySet())?.toSet() ?: emptySet(),
        paidBills = sp.getStringSet("paidBills", emptySet())?.toSet() ?: emptySet(),
        unpaidBills = sp.getStringSet("unpaidBills", emptySet())?.toSet() ?: emptySet(),
        smsPruned = sp.getBoolean("smsPruned", false),
        aiOn = sp.getBoolean("aiOn", false),
        aiBaseUrl = sp.getString("aiBaseUrl", "https://api.openai.com/v1").orEmpty(),
        aiKey = sp.getString("aiKey", "").orEmpty(),
        aiModel = sp.getString("aiModel", "gpt-4o-mini").orEmpty(),
        briefingOn = sp.getBoolean("briefingOn", false),
        briefingHour = sp.getInt("briefingHour", 8).coerceIn(0, 23),
        accountOrder = sp.getString("accountOrder", "").orEmpty().split('\u0001').filter { it.isNotBlank() },
    )

    fun update(change: (Settings) -> Settings) {
        val s = change(_state.value)
        sp.edit()
            .putBoolean("onboardingDone", s.onboardingDone)
            .putBoolean("firstScanDone", s.firstScanDone)
            .putString("themeMode", s.themeMode.name)
            .putString("accent", s.accent.name)
            .putString("style", s.style.name)
            .putBoolean("style3", true)
            .putBoolean("style4", true)
            .putString("season", s.season.name)
            .putBoolean("contactsAsked", s.contactsAsked)
            .putBoolean("blockAdSms", s.blockAdSms)
            .putBoolean("phoneDelete", s.phoneDelete)
            .putString("language", s.language.name)
            .putBoolean("animations", s.animations)
            .putInt("backdropDim", s.backdropDim)
            .putBoolean("appLock", s.appLock)
            .putString("relock", s.relock.name)
            .putBoolean("lowBalanceOn", s.lowBalanceOn)
            .putLong("lowBalance", s.lowBalance)
            .putBoolean("bigSpendOn", s.bigSpendOn)
            .putLong("bigSpend", s.bigSpend)
            .putBoolean("billReminders", s.billReminders)
            .putBoolean("ledgerAsk", s.ledgerAsk)
            .putInt("billDaysBefore2", s.billDaysBefore)
            .putStringSet("ignoredBills", s.ignoredBills)
            .putStringSet("paidBills", s.paidBills)
            .putStringSet("unpaidBills", s.unpaidBills)
            .putBoolean("smsPruned", s.smsPruned)
            .putBoolean("aiOn", s.aiOn)
            .putString("aiBaseUrl", s.aiBaseUrl)
            .putString("aiKey", s.aiKey)
            .putString("aiModel", s.aiModel)
            .putBoolean("briefingOn", s.briefingOn)
            .putInt("briefingHour", s.briefingHour)
            .putString("accountOrder", s.accountOrder.joinToString("\u0001"))
            .apply()
        I18n.lang = s.language
        _state.value = s
    }
}
