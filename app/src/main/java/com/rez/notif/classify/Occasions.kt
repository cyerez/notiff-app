package com.rez.notif.classify

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * Occasions of the day for the calendar, the widget and the home screen, each with a cheeky one-liner ("تیکه")
 * about money, in the spirit of the app. Mourning days get no quip (and the home shows no joke on them).
 * Pure Kotlin, tested.
 *
 * The lunar (Hijri) dates follow Iran's official calendar, not the Saudi Umm al-Qura one that java.time's
 * HijrahDate uses: the start of each month (taken from time.ir) is kept in [LUNAR_STARTS], so the
 * occasions land on the right day (Umm al-Qura can be a day later). Outside the table HijrahDate is used.
 */
object Occasions {
    data class Occasion(
        val name: String,
        val en: String,
        /** Official day off in Iran. */
        val holiday: Boolean = false,
        /** A sad religious day: no jokes. */
        val mourning: Boolean = false,
        val quip: String? = null,
    )

    private fun o(name: String, en: String, quip: String? = null, holiday: Boolean = false, mourning: Boolean = false) =
        Occasion(name, en, holiday, mourning, if (mourning) null else quip)

    /** Persian (solar) calendar: month to day to occasion. */
    private val SOLAR: Map<Pair<Int, Int>, Occasion> = mapOf(
        (1 to 1) to o("نوروز", "Nowruz", "عیدی گرفتی؟ قبل از خرج کردن یه بار بشمارش.", holiday = true),
        (1 to 2) to o("عید نوروز", "Nowruz", "عید دیدنی رایگانه؛ شیرینی‌ش نه.", holiday = true),
        (1 to 3) to o("عید نوروز", "Nowruz", "آجیل رو مشتی برندار، شمرده بردار!", holiday = true),
        (1 to 4) to o("عید نوروز", "Nowruz", "تعطیلات تموم میشه، قسط‌ها نه.", holiday = true),
        (1 to 12) to o("روز جمهوری اسلامی", "Islamic Republic Day", holiday = true),
        (1 to 13) to o("سیزده‌بدر", "Nature Day", "سبزه رو گره بزن، در کیف پولت رو هم.", holiday = true),
        (2 to 25) to o("روز بزرگداشت فردوسی", "Ferdowsi Day", "فردوسی سی سال رنج برد؛ تو هم سی روز برای این قسط."),
        (3 to 14) to o("رحلت امام خمینی", "Death of Khomeini", holiday = true, mourning = true),
        (3 to 15) to o("قیام ۱۵ خرداد", "15 Khordad uprising", holiday = true),
        (4 to 13) to o("جشن تیرگان", "Tirgan", "تیرگان یعنی آب‌بازی؛ قبض آب رو هم یادت باشه!"),
        (7 to 10) to o("جشن مهرگان", "Mehregan", "مهرگان مبارک؛ مهربونی رایگانه، از اون زیاد خرج کن."),
        (8 to 1) to o("روز آمار و برنامه‌ریزی", "Statistics Day", "روز آماره؛ گاوه همه‌ی خرج‌هات رو شمرده!"),
        (9 to 30) to o("شب یلدا", "Yalda Night", "یلدا بلندترین شب ساله؛ ولی تا آخر ماه بلندتره. انار رو دونه‌دونه بخور!"),
        (10 to 1) to o("روز اول زمستان", "First day of winter", "زمستون اومد؛ قبض گاز داره میاد. بخاری رو یه درجه کم کن."),
        (11 to 10) to o("جشن سده", "Sadeh", "جشن سده؛ آتیش روشن کن، نه آتیش به مالت."),
        (11 to 22) to o("پیروزی انقلاب اسلامی", "Revolution Day", holiday = true),
        (12 to 15) to o("روز درختکاری", "Arbor Day", "یه درخت بکار؛ پول که روی درخت نمی‌رویه، ولی سایه‌ش مجانیه."),
        (12 to 29) to o("ملی شدن صنعت نفت", "Oil Nationalization Day", "نفت ملی شد؛ بنزین موتور هنوز با کارت سوخته.", holiday = true),
    )

    /** Hijri (lunar) calendar: month to day to occasion. Month 2 day 30 is handled as "last day of Safar". */
    private val HIJRI: Map<Pair<Int, Int>, Occasion> = mapOf(
        (1 to 9) to o("تاسوعای حسینی", "Tasua", holiday = true, mourning = true),
        (1 to 10) to o("عاشورای حسینی", "Ashura", holiday = true, mourning = true),
        (2 to 20) to o("اربعین حسینی", "Arbaeen", holiday = true, mourning = true),
        (2 to 28) to o("رحلت پیامبر و شهادت امام حسن", "Death of the Prophet", holiday = true, mourning = true),
        (3 to 8) to o("شهادت امام حسن عسکری", "Martyrdom of Imam Askari", holiday = true, mourning = true),
        (3 to 17) to o("میلاد پیامبر و امام صادق", "Birth of the Prophet", "عید مبارک؛ شیرینی بخر، ولی یه جعبه نه سه تا!", holiday = true),
        (6 to 3) to o("شهادت حضرت فاطمه", "Martyrdom of Fatima", holiday = true, mourning = true),
        (6 to 20) to o("ولادت حضرت فاطمه، روز مادر", "Mother's Day", "روز مادر مبارک؛ یه زنگ بزن، رایگانه. یه گل هم بخر، می‌ارزه."),
        (7 to 13) to o("ولادت امام علی، روز پدر", "Father's Day", "روز پدر مبارک؛ هدیه از دل بخر، نه از کارت اعتباری.", holiday = true),
        (7 to 27) to o("مبعث", "Mab'ath", "مبعث مبارک؛ یه روز تعطیل، یه روز کم‌خرج.", holiday = true),
        (8 to 15) to o("نیمه شعبان", "Mid-Sha'ban", "نیمه شعبان مبارک؛ شربت نذری رایگانه، صف‌ش نه!", holiday = true),
        (9 to 21) to o("شهادت امام علی", "Martyrdom of Imam Ali", holiday = true, mourning = true),
        (10 to 1) to o("عید فطر", "Eid al-Fitr", "عید فطر مبارک؛ بعد یه ماه، شکم هم حساب و کتاب داره!", holiday = true),
        (10 to 2) to o("تعطیل به مناسبت عید فطر", "Eid al-Fitr", "دومین روز عید؛ رستوران‌ها پرن، آشپزخونه‌ی خودت خالی.", holiday = true),
        (10 to 25) to o("شهادت امام صادق", "Martyrdom of Imam Sadiq", holiday = true, mourning = true),
        (12 to 10) to o("عید قربان", "Eid al-Adha", "عید قربان مبارک؛ فقط بودجه‌ی ماه رو قربونی نکن.", holiday = true),
        (12 to 18) to o("عید غدیر", "Eid al-Ghadir", "غدیر مبارک؛ عیدی سیدها یادت نره!", holiday = true),
    )

    private val SAFAR_END = o("شهادت امام رضا", "Martyrdom of Imam Reza", holiday = true, mourning = true)

    /** First lunar month of the table in [LUNAR_STARTS]. */
    private const val LUNAR_FIRST_YEAR = 1445
    private const val LUNAR_FIRST_MONTH = 9

    /**
     * Epoch day of the 1st of every Iranian lunar month, one after another, starting at Rajab 1445
     * (1403/4/30) and ending at Muharram 1453 (~1410/6/10). Taken from Iran's official calendar
     * (time.ir). Month lengths are 29 or 30 days here and match the official one-day holidays.
     */
    private val LUNAR_STARTS: LongArray = longArrayOf(
    19794L, 19823L, 19853L, 19882L, 19911L, 19941L, 19971L, 20001L, 20030L, 20060L, 20090L, 20119L,
    20149L, 20178L, 20207L, 20236L, 20266L, 20295L, 20325L, 20355L, 20384L, 20414L, 20444L, 20474L,
    20503L, 20533L, 20562L, 20591L, 20620L, 20650L, 20679L, 20709L, 20738L, 20768L, 20798L, 20828L,
    20857L, 20887L, 20916L, 20946L, 20975L, 21005L, 21034L, 21063L, 21093L, 21122L, 21152L, 21182L,
    21211L, 21241L, 21271L, 21301L, 21330L, 21360L, 21389L, 21419L, 21448L, 21477L, 21507L, 21536L,
    21566L, 21595L, 21625L, 21655L, 21684L, 21714L, 21744L, 21773L, 21803L, 21832L, 21861L, 21891L,
    21920L, 21950L, 21979L, 22009L, 22038L, 22068L, 22098L, 22128L, 22157L, 22187L, 22216L, 22245L,
    22275L, 22304L, 22334L, 22363L, 22393L, 22422L, 22452L, 22482L, 22512L, 22541L,
    )

    /** Index in [LUNAR_STARTS] of the month that [day] falls in, or -1 when outside the table. */
    private fun lunarIndex(day: Long): Int {
        if (day < LUNAR_STARTS[0]) return -1
        val last = LUNAR_STARTS.size - 1
        if (day >= LUNAR_STARTS[last] + 30) return -1
        var lo = 0
        var hi = last
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (LUNAR_STARTS[mid] <= day) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** The Iranian lunar date (year, month, day) of epoch [day], or null when outside the table. */
    fun lunarDate(day: Long): Triple<Int, Int, Int>? {
        val li = lunarIndex(day)
        if (li < 0) return null
        val total = LUNAR_FIRST_YEAR * 12 + (LUNAR_FIRST_MONTH - 1) + li
        return Triple(total / 12, total % 12 + 1, (day - LUNAR_STARTS[li]).toInt() + 1)
    }

    /** Epoch day of [hd] [hm] [hy] in the Iranian lunar calendar, or null when outside the table. */
    fun lunarEpochDay(hy: Int, hm: Int, hd: Int): Long? {
        val i = (hy - LUNAR_FIRST_YEAR) * 12 + (hm - LUNAR_FIRST_MONTH)
        if (i !in LUNAR_STARTS.indices) return null
        return LUNAR_STARTS[i] + (hd - 1)
    }

    /** Gregorian calendar: month to day. */
    private val GREGORIAN: Map<Pair<Int, Int>, Occasion> = mapOf(
        (1 to 1) to o("سال نو میلادی", "New Year", "سال نو میلادی مبارک؛ قسط‌ها ولی هنوز شمسی‌ان."),
        (2 to 14) to o("ولنتاین", "Valentine's Day", "عشق رایگانه؛ گل رز نه. یه شاخه کافیه!"),
        (12 to 25) to o("کریسمس", "Christmas", "کریسمس مبارک؛ بابانوئل قسط‌هات رو نمیده."),
    )

    /** Every occasion on [day] (epoch day). */
    fun on(day: Long): List<Occasion> {
        val out = ArrayList<Occasion>(2)
        val j = Jalali.ofEpochDay(day)
        SOLAR[j.m to j.d]?.let { out += it }
        // Chaharshanbe Suri: the evening before the last Wednesday of the year.
        if (j.m == 12 && Jalali.weekday(day) == 3 && Jalali.ofEpochDay(day + 8).m == 1) {
            out += o("چهارشنبه‌سوری", "Chaharshanbe Suri", "از روی آتیش بپر، نه از روی بودجه!")
        }
        val li = lunarIndex(day)
        if (li >= 0) {
            // Iran's official lunar calendar (the table above).
            val hm = (LUNAR_FIRST_YEAR * 12 + LUNAR_FIRST_MONTH - 1 + li) % 12 + 1
            val hd = (day - LUNAR_STARTS[li]).toInt() + 1
            HIJRI[hm to hd]?.let { out += it }
            // Martyrdom of Imam Reza is the last day of Safar (29 or 30 days, depending on the year).
            val safarLength = if (li + 1 < LUNAR_STARTS.size) (LUNAR_STARTS[li + 1] - LUNAR_STARTS[li]).toInt() else 30
            if (hm == 2 && hd == safarLength) out += SAFAR_END
        } else runCatching {
            // Outside the table: java.time's Hijri calendar (Umm al-Qura); can be a day off from Iran.
            val h = HijrahDate.from(LocalDate.ofEpochDay(day))
            val hm = h.get(ChronoField.MONTH_OF_YEAR)
            val hd = h.get(ChronoField.DAY_OF_MONTH)
            HIJRI[hm to hd]?.let { out += it }
            if (hm == 2 && hd == h.lengthOfMonth()) out += SAFAR_END
        }
        val g = LocalDate.ofEpochDay(day)
        GREGORIAN[g.monthValue to g.dayOfMonth]?.let { out += it }
        // Black Friday: the day after the 4th Thursday of November.
        if (g.monthValue == 11 && g.dayOfWeek.value == 5 && g.dayOfMonth in 23..29) {
            out += o("بلک فرایدی", "Black Friday", "بلک فرایدی: تخفیف یعنی کمتر خرج کنی، نه بیشتر بخری!")
        }
        return out
    }

    fun isHoliday(day: Long): Boolean = on(day).any { it.holiday }
    fun isMourning(day: Long): Boolean = on(day).any { it.mourning }

    /** The quip for today's occasion, if any (none on mourning days). */
    fun quip(day: Long): String? = if (isMourning(day)) null else on(day).firstNotNullOfOrNull { it.quip }
}
