package com.rez.notif.classify

/**
 * The work assistant ("دستیار کاری") of the tasks tab: a small, offline-first brain for the to-do list.
 *
 * - It learns about its user once (the onboarding interview: the assistant's own name, the user's name,
 *   the personal brand and the company the user works for) and keeps that profile as its memory.
 * - It listens to a note (typed or dictated in Persian), separates the user's worlds (personal brand vs.
 *   company work), pulls out the date and hour ("فردا ساعت ۱۰", "شنبه", "۱۲ آذر", "۳ روز دیگه"), and turns
 *   the note into a task with a reminder.
 * - It writes a daily / weekly / monthly work report from the done tasks, open tasks and notes.
 * - With a Pro AI provider connected (data/AiClient), [systemPrompt] / [capturePrompt] / [reportPrompt]
 *   let a language model do the same smarter; the rules here are the always-working fallback.
 *
 * Pure Kotlin (no Android imports), unit-tested. All days are epoch days (local date).
 */
object Assistant {
    /** The two worlds the assistant separates. */
    const val BRAND = "برند شخصی"
    const val COMPANY = "شرکت"
    const val GENERAL = "کارهای من"

    val WORLDS = listOf(BRAND, COMPANY)
    val REPORT_STYLES = listOf("رسمی", "کوتاه", "خودمانی")

    /** What the assistant knows about its user (filled once in the onboarding interview). */
    data class Profile(
        val onboarded: Boolean = false,
        val assistantName: String = "",
        val userName: String = "",
        val brandName: String = "",
        val brandAbout: String = "",
        val companyName: String = "",
        val companyRole: String = "",
        val companyAbout: String = "",
        val reportStyle: String = "رسمی",
    ) {
        /** The one-line introduction of the assistant, shown over the chat box. */
        fun intro(): String {
            val me = assistantName.trim().ifEmpty { "دستیار" }
            val who = userName.trim()
            return if (who.isEmpty()) "$me · دستیار کاری" else "$me · دستیار کاری $who"
        }
    }

    /** A note the assistant understood. [dueDay] is an epoch day (null = no date). */
    data class Parsed(
        val title: String,
        val detail: String,
        val summary: String,
        val world: String,
        val dueDay: Long? = null,
        val hour: Int? = null,
        val remind: Boolean = false,
        val important: Boolean = false,
        /** Repeat key of [Todos]: "" none, "daily", "weekly", "monthly". */
        val repeat: String = "",
    )

    // ---------- normalizing ----------

    /** Persian/Arabic digits to Latin, Arabic letters to Persian, half-space to space. */
    fun norm(s: String): String = buildString(s.length) {
        for (c in s) append(
            when (c) {
                in '۰'..'۹' -> '0' + (c - '۰')
                in '٠'..'٩' -> '0' + (c - '٠')
                'ي' -> 'ی'
                'ى' -> 'ی'
                'ك' -> 'ک'
                'ة' -> 'ه'
                'ۀ' -> 'ه'
                '\u200c' -> ' '
                '٠' -> '0'
                else -> c
            },
        )
    }

    private fun compact(s: String) = norm(s).lowercase().replace(Regex("\\s+"), " ").trim()

    // ---------- world (personal brand / company) ----------

    private val BRAND_WORDS = listOf(
        "برند شخصی", "برند", "اینستاگرام", "لینکدین", "محتوا", "پست", "ویدیو", "ویدئو", "کمپین", "کپشن",
        "ریلز", "کلیپ", "پیج", "مخاطب", "سایت خودم", "فالوور", "تولید محتوا", "کانال", "یلد",
    )
    private val COMPANY_WORDS = listOf(
        "شرکت", "کارفرما", "همکار", "مدیر", "جلسه", "گزارش", "پروژه", "تیکت", "واحد", "منابع انسانی",
        "قرارداد", "مشتری", "تیم", "دفتر", "اداری", "حسابداری", "انبار", "تولید", "سفارش", "تسک", "اسپرینت",
    )

    /** Which list a note belongs to: personal brand, company work, or plain tasks. */
    fun worldOf(text: String): String {
        val t = compact(text)
        val brand = BRAND_WORDS.count { it in t }
        val company = COMPANY_WORDS.count { it in t }
        return when {
            brand > company -> BRAND
            company > brand -> COMPANY
            brand > 0 -> BRAND
            company > 0 -> COMPANY
            else -> GENERAL
        }
    }

    // ---------- dates and hours ----------

    private val WEEKDAYS = listOf("شنبه", "یکشنبه", "دوشنبه", "سه شنبه", "چهارشنبه", "پنجشنبه", "جمعه")
    private val NUM_WORDS = mapOf(
        "یک" to 1, "یه" to 1, "دو" to 2, "سه" to 3, "چهار" to 4, "پنج" to 5, "شش" to 6, "شیش" to 6, "هفت" to 7,
        "هشت" to 8, "نه" to 9, "ده" to 10, "دوازده" to 12, "پانزده" to 15, "بیست" to 20,
    )

    /** "1405/09/12" or "1405-9-12" -> epoch day; null when it is not a real Persian date. */
    fun parseJalaliDate(text: String): Long? {
        val m = Regex("(1[34][0-9]{2})\\s*[/\\-.،,]\\s*(\\d{1,2})\\s*[/\\-.،,]\\s*(\\d{1,2})").find(norm(text)) ?: return null
        val y = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val d = m.groupValues[3].toInt()
        if (mo !in 1..12 || d < 1 || d > Jalali.daysInMonth(y, mo)) return null
        return Jalali.toEpochDay(y, mo, d)
    }

    /** "هر روز"، "هر هفته"، "هر ماه" -> a repeat key of [Todos]; "" when the note does not repeat. */
    fun repeatOf(text: String): String {
        val t = compact(text)
        return when {
            "هر روز" in t || "روزانه" in t || "همه روزه" in t || "هرروز" in t -> Todos.REPEAT_DAILY
            "هر هفته" in t || "هفتگی" in t || "هرهفته" in t -> Todos.REPEAT_WEEKLY
            "هر ماه" in t || "ماهانه" in t || "هرماه" in t || "هر ماهی" in t -> Todos.REPEAT_MONTHLY
            else -> ""
        }
    }

    /**
     * The day a note talks about: "امروز"، "فردا"، "پس‌فردا"، "شنبه"، "هفته بعد"، "۳ روز دیگه"، "۱۲ آذر"، "1405/09/12".
     * Null when the note names no day.
     */
    fun dueDayOf(text: String, today: Long): Long? {
        val t = compact(text)
        parseJalaliDate(t)?.let { return it }
        // Day of month + month name: "۱۲ آذر".
        Regex("(\\d{1,2})\\s*(فروردین|اردیبهشت|خرداد|تیر|مرداد|شهریور|مهر|آبان|آذر|دی|بهمن|اسفند)").find(t)?.let { m ->
            val d = m.groupValues[1].toInt()
            val month = Jalali.MONTHS.indexOf(m.groupValues[2]) + 1
            val j = Jalali.ofEpochDay(today)
            if (month > 0 && d in 1..Jalali.daysInMonth(j.y, month)) {
                var day = Jalali.toEpochDay(j.y, month, d)
                if (day < today) day = Jalali.toEpochDay(j.y + 1, month, d)
                return day
            }
        }
        when {
            "پس فردا" in t || "پسفردا" in t -> return today + 2
            Regex("(^|[^ا-ی])(فردا|فردای)([^ا-ی]|$)").containsMatchIn(t) -> return today + 1
            Regex("(^|[^ا-ی])امروز([^ا-ی]|$)").containsMatchIn(t) -> return today
            "هفته بعد" in t || "هفته اینده" in t || "هفته ی اینده" in t || "هفته آینده" in t -> return today + 7
            "اخر هفته" in t || "آخر هفته" in t -> {
                val wd = Jalali.weekday(today)
                return today + ((6 - wd + 7) % 7)
            }
        }
        // A repeating note ("هر روز"، "هر هفته"، "هر ماه") starts today unless a day/hour was named.
        repeatOf(t).let { r -> if (r.isNotEmpty()) return today }
        val dayWord = Regex("(\\d{1,3})\\s*(روز|روزه)\\s*(دیگه|دیگر|بعد|بعدتر)").find(t)
        if (dayWord != null) return today + dayWord.groupValues[1].toInt().coerceAtMost(365)
        val numDay = Regex("(یک|یه|دو|سه|چهار|پنج|شش|شیش|هفت|هشت|نه|ده|دوازده|پانزده|بیست)\\s*(روز)\\s*(دیگه|دیگر|بعد)").find(t)
        if (numDay != null) return today + (NUM_WORDS[numDay.groupValues[1]] ?: 1)
        // Weekday names; the longest name that fits wins ("پنجشنبه" is not "شنبه").
        WEEKDAYS.sortedByDescending { it.length }.firstOrNull { it in t }?.let { name ->
            val target = WEEKDAYS.indexOf(name)
            val wd = Jalali.weekday(today)
            val delta = (target - wd + 7) % 7
            return today + delta
        }
        return null
    }

    /** The hour a note talks about: "ساعت ۱۰"، "۱۴:۳۰"، "فردا صبح"، "عصر". Null when none. */
    fun hourOf(text: String): Int? {
        val t = compact(text)
        val hm = Regex("(?:ساعت|ساعت\\s)\\s*(\\d{1,2})\\s*[:.]\\s*(\\d{2})").find(t)
        if (hm != null) return hm.groupValues[1].toInt().coerceIn(0, 23)
        val h = Regex("(?:ساعت)\\s*(\\d{1,2})").find(t)
        if (h != null) return h.groupValues[1].toInt().coerceIn(0, 23)
        val colon = Regex("(^|\\s)(\\d{1,2}):(\\d{2})(\\s|$)").find(t)
        if (colon != null) return colon.groupValues[2].toInt().coerceIn(0, 23)
        return when {
            "نصف شب" in t -> 0
            "صبح" in t -> 8
            "ظهر" in t || "بعد از ظهر" in t -> if ("بعد از ظهر" in t) 16 else 12
            "عصر" in t -> 17
            "شب" in t || "امشب" in t -> 21
            else -> null
        }
    }

    // ---------- turning a note into a task ----------

    private val FILLERS = listOf(
        "یادم بنداز", "یادم بیار", "یادآوری کن", "به من یادآوری کن", "برام یادآوری کن", "لطفا", "لطفاً",
        "میشه", "میتونی", "برام", "یه یادآوری بذار", "یادآوری",
    )

    /** First sentence of the note, without the "remind me" filler, short enough for a task title. */
    fun titleOf(text: String): String {
        var s = norm(text).trim().replace(Regex("\\s+"), " ")
        var changed = true
        while (changed) {
            changed = false
            for (f in FILLERS) {
                if (s.startsWith(f)) {
                    s = s.removePrefix(f).trimStart(' ', '،', ',', ':', '-').trim()
                    changed = true
                }
            }
        }
        val first = s.split(Regex("[.!؟?\\n]")).firstOrNull { it.isNotBlank() }?.trim() ?: s
        val one = first.ifEmpty { s }
        return if (one.length <= 80) one else {
            val cut = one.take(80)
            cut.substringBeforeLast(' ').ifBlank { cut } + "…"
        }
    }

    /** Reads a note: its title, summary, world, date, hour and whether it should remind. */
    fun parse(text: String, today: Long): Parsed {
        val clean = text.trim()
        val t = compact(clean)
        val due = dueDayOf(t, today)
        val hour = hourOf(t)
        val explicitRemind = listOf("یادم بنداز", "یادم بیار", "یادآوری", "یادآور", "یادت نره", "یادش نره", "ریمایندر").any { it in t }
        val noRemind = "بدون یادآوری" in t || "بدون یاداور" in t
        val important = listOf("مهم", "فوری", "حتما", "حتماً", "اورژانس", "اضطراری").any { it in t }
        val title = titleOf(clean)
        val summary = if (clean.length <= 140) clean else clean.take(137).trimEnd() + "…"
        return Parsed(
            title = title.ifEmpty { clean.take(60) },
            detail = clean,
            summary = summary,
            world = worldOf(clean),
            dueDay = due,
            hour = hour,
            remind = !noRemind && (explicitRemind || due != null),
            important = important,
            repeat = repeatOf(clean),
        )
    }

    // ---------- report writer ----------

    data class ReportItem(val title: String, val done: Boolean, val toman: Long = 0, val whenText: String = "", val note: String = "")

    /**
     * The work report (گزارش کار): done items, open items, notes and next steps for the chosen world and period.
     * [periodLabel] is "امروز"، "این هفته" or "این ماه". Without any items it still writes a clear "nothing" line.
     */
    fun buildReport(profile: Profile, world: String, periodLabel: String, done: List<ReportItem>, open: List<ReportItem>, notes: List<String>): String {
        val owner = when (world) {
            COMPANY -> profile.companyName.trim().ifEmpty { "شرکت" }
            BRAND -> profile.brandName.trim().ifEmpty { "برند شخصی" }
            else -> profile.userName.trim().ifEmpty { "کارهای من" }
        }
        val sb = StringBuilder()
        sb.append("📋 گزارش کار — ").append(owner).append('\n')
        sb.append("بازه: ").append(periodLabel).append('\n')
        val who = listOf(profile.userName.trim(), profile.assistantName.trim().let { if (it.isNotEmpty()) "دستیار: $it" else "" })
            .filter { it.isNotEmpty() }
        if (who.isNotEmpty()) sb.append("تهیه‌شده برای: ").append(who.joinToString("  ·  ")).append('\n')
        if (world == COMPANY && profile.companyRole.trim().isNotEmpty()) sb.append("نقش: ").append(profile.companyRole.trim()).append('\n')
        sb.append('\n')

        sb.append("✅ انجام‌شدهها (").append(done.size).append(")\n")
        if (done.isEmpty()) sb.append("• موردی ثبت نشده.\n")
        else done.forEach { item ->
            sb.append("• ").append(item.title)
            if (item.whenText.isNotBlank()) sb.append(" — ").append(item.whenText)
            if (item.toman > 0) sb.append(" (").append(fmtToman(item.toman)).append(")")
            sb.append('\n')
            if (item.note.isNotBlank()) sb.append("   ↳ ").append(item.note.replace('\n', ' ')).append('\n')
        }
        sb.append('\n')

        sb.append("🔄 در جریان (").append(open.size).append(")\n")
        if (open.isEmpty()) sb.append("• کاری باز نیست.\n")
        else open.forEach { item ->
            sb.append("• ").append(item.title)
            if (item.whenText.isNotBlank()) sb.append(" — ").append(item.whenText)
            sb.append('\n')
        }

        if (notes.isNotEmpty()) {
            sb.append('\n').append("📝 یادداشتها (").append(notes.size).append(")\n")
            notes.forEach { sb.append("• ").append(it.replace('\n', ' ')).append('\n') }
        }

        sb.append('\n').append("🎯 قدم بعدی\n")
        if (open.isEmpty()) sb.append("• همه‌چیز انجام شده؛ می‌تونی تمرکز رو بذاری روی برنامه‌ی بعدی.\n")
        else open.take(3).forEach { sb.append("• ").append(it.title).append('\n') }
        return sb.toString().trimEnd() + "\n"
    }

    private fun fmtToman(toman: Long): String =
        String.format(java.util.Locale.US, "%,d", toman).replace(',', '٬') + " تومان"

    /** "امروز" / "این هفته" / "این ماه" -> [from, to] epoch days (both inclusive). */
    fun periodRange(period: String, today: Long): Pair<Long, Long> = when (period) {
        "این هفته" -> today - Jalali.weekday(today) to today
        "این ماه" -> {
            val j = Jalali.ofEpochDay(today)
            Jalali.toEpochDay(j.y, j.m, 1) to today
        }
        else -> today to today
    }

    // ---------- prompts for the Pro AI provider ----------

    /** Who the assistant is: only a work assistant, its name, its user and the two worlds. */
    fun systemPrompt(p: Profile): String = buildString {
        val me = p.assistantName.trim().ifEmpty { "دستیار" }
        append("تو «").append(me).append("» هستی، یک دستیار کاری شخصی فارسی‌زبان. ")
        append("وظیفه‌ات فقط کمک کاری به کاربر است: جدا کردن کارهای «برند شخصی» از کارهای «شرکت»، خلاصه و دقیق یادداشت کردن کارها، ")
        append("یادآوری سر وقت و نوشتن گزارش کار. به موضوع‌های بی‌ربط جواب نده و چیزی از خودت نساز.\n")
        if (p.userName.isNotBlank()) append("اسم کاربر: ").append(p.userName.trim()).append("\n")
        if (p.brandName.isNotBlank() || p.brandAbout.isNotBlank()) {
            append("برند شخصی کاربر: ").append(p.brandName.trim())
            if (p.brandAbout.isNotBlank()) append(" — ").append(p.brandAbout.trim())
            append("\n")
        }
        if (p.companyName.isNotBlank() || p.companyAbout.isNotBlank()) {
            append("شرکت کاربر: ").append(p.companyName.trim())
            if (p.companyRole.isNotBlank()) append(" — نقش: ").append(p.companyRole.trim())
            if (p.companyAbout.isNotBlank()) append(" — ").append(p.companyAbout.trim())
            append("\n")
        }
        append("سبک گزارش: ").append(p.reportStyle).append("\n")
        append("همیشه فارسی روان و کوتاه بنویس.")
    }

    /** The instruction for turning a spoken/typed note into a task; the answer is JSON. */
    fun capturePrompt(p: Profile, text: String, todayJalali: String): String = buildString {
        append("امروز ").append(todayJalali).append(" است (تقویم شمسی). متن زیر را که کاربر گفته یا نوشته بخوان: ")
        append("اگر کار است، یک عنوان کوتاه فارسی، خلاصه، دسته (یکی از «برند شخصی»، «شرکت»، «کارهای من»)، ")
        append("تاریخ سررسید شمسی به شکل YYYY/MM/DD یا خالی، ساعت (0 تا 23 یا null)، یادآور (true/false) و مهم (true/false) بده.\n")
        append("فقط JSON برگردان با کلیدهای: title, summary, world, due, hour, remind, important, detail, repeat.\n")
        append("متن کاربر:\n").append(text)
    }

    /** The instruction for polishing a draft work report. */
    fun reportPrompt(p: Profile, world: String, periodLabel: String, draft: String): String = buildString {
        append("این گزارش کار خام برای بخش «").append(world).append("» و بازه «").append(periodLabel).append("» است. ")
        append("با سبک «").append(p.reportStyle).append("» آن را مرتب، حرفه‌ای و خوانا کن؛ هیچ اطلاعاتی اضافه نکن و فقط واقعیت‌های همین متن را بنویس.\n\n")
        append(draft)
    }

    // ---------- the onboarding interview ----------

    /** One question of the first interview; the answers become the assistant's memory ([Profile]). */
    data class Step(val key: String, val question: String, val placeholder: String, val optional: Boolean = false)

    val STEPS = listOf(
        Step("assistantName", "سلام! من دستیار کاری توام. اول از همه: اسم من رو چی بذاریم؟ دوست داری منو چی صدا کنی؟", "مثلاً: آرین"),
        Step("userName", "خوشحالم که آشنا شدیم. اسم خودت رو چی بنویسم؟", "مثلاً: رضا"),
        Step("brandName", "یکم از برند شخصی خودت بگو: اسمش چیه؟", "مثلاً: LIYOSA"),
        Step("brandAbout", "برند شخصیت درباره‌ی چیه و معمولاً چه کارهایی براش انجام می‌دی؟", "مثلاً: طراحی و چاپ سه‌بعدی، تولید محتوا، فروش"),
        Step("companyName", "حالا کار شرکت: توی چه شرکتی استخدامی؟", "اسم شرکت"),
        Step("companyRole", "نقشت توی اون شرکت چیه؟", "مثلاً: کارشناس فروش، برنامه‌نویس"),
        Step("companyAbout", "کارهای اصلی‌ات توی شرکت چیه؟ جلسه‌ها، گزارش‌ها، پروژه‌ها…", "هر چیزی که باید یادم بمونه"),
        Step("reportStyle", "آخرین سؤال: گزارش کارت رو چطور بنویسم؟", "رسمی، کوتاه یا خودمانی"),
    )

    /** How the assistant asks a step's question; when AI is on, the model may reword it in its own voice. */
    fun onboardingPrompt(p: Profile, step: Int, answered: String): String = buildString {
        val s = STEPS.getOrNull(step) ?: STEPS.last()
        append("تو دستیاری و تازه داری با کاربرت آشنا می‌شی. این مرحله (").append(step + 1).append(" از ").append(STEPS.size).append(") ")
        append("درباره‌ی «").append(s.key).append("» است. ")
        append("سؤال پیشنهادی: «").append(s.question).append("». ")
        if (answered.isNotBlank()) append("کاربر تا حالا گفته: ").append(answered).append(". ")
        if (p.assistantName.isNotBlank()) append("اسم تو ").append(p.assistantName).append(" است. ")
        append("فقط یک سؤال کوتاه و صمیمی فارسی بپرس؛ جواب یا توضیح اضافه نده.")
    }

    /** Records the answer of a step in the profile. Last step ("reportStyle") picks the nearest style word. */
    fun answer(p: Profile, step: Int, text: String): Profile {
        val v = text.trim()
        return when (STEPS.getOrNull(step)?.key) {
            "assistantName" -> p.copy(assistantName = v.ifEmpty { "دستیار" })
            "userName" -> p.copy(userName = v)
            "brandName" -> p.copy(brandName = v)
            "brandAbout" -> p.copy(brandAbout = v)
            "companyName" -> p.copy(companyName = v)
            "companyRole" -> p.copy(companyRole = v)
            "companyAbout" -> p.copy(companyAbout = v)
            "reportStyle" -> {
                val t = norm(v)
                p.copy(reportStyle = when {
                    "کوتاه" in t || "خلاصه" in t || "short" in t -> "کوتاه"
                    "خودمونی" in t || "خودمانی" in t || "دوستانه" in t || "casual" in t -> "خودمانی"
                    else -> "رسمی"
                })
            }
            else -> p
        }
    }

    // ---------- reading the AI's JSON answer ----------

    private fun unescapeJson(s: String): String = buildString(s.length) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    'n' -> append('\n')
                    't' -> append('\t')
                    'r' -> append('\r')
                    '"' -> append('"')
                    '\\' -> append('\\')
                    else -> append(s[i + 1])
                }
                i += 2
            } else { append(c); i++ }
        }
    }

    /** A "key": "value" / "key": number / "key": true field of a JSON-ish answer; null when absent or null. */
    private fun field(json: String, key: String): String? {
        val m = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*(?:\"((?:[^\"\\\\]|\\\\.)*)\"|(null|true|false|-?\\d+))").find(json) ?: return null
        val s = m.groupValues[1].ifEmpty { m.groupValues[2] }
        if (s.equals("null", ignoreCase = true)) return null
        return unescapeJson(s).trim().ifEmpty { null }
    }

    /**
     * Merges the AI's JSON answer into the rule-based [local] reading. Anything missing or invalid in the answer
     * keeps the local value, so a bad answer never loses the note. [today] is the epoch day.
     */
    fun applyAiJson(local: Parsed, json: String, today: Long): Parsed {
        val title = field(json, "title")?.take(120)?.takeIf { it.isNotBlank() } ?: local.title
        val summary = field(json, "summary")?.take(300)?.takeIf { it.isNotBlank() } ?: local.summary
        val worldRaw = field(json, "world").orEmpty()
        val world = when {
            worldRaw.contains("برند") || worldRaw.contains("شخصی", ignoreCase = true) || worldRaw.equals("brand", ignoreCase = true) -> BRAND
            worldRaw.contains("شرکت") || worldRaw.equals("company", ignoreCase = true) || worldRaw.equals("work", ignoreCase = true) -> COMPANY
            worldRaw.contains("کار") || worldRaw.equals("general", ignoreCase = true) || worldRaw.equals("personal", ignoreCase = true) -> GENERAL
            else -> local.world
        }
        val dueRaw = field(json, "due").orEmpty()
        val due = if (dueRaw.isBlank()) local.dueDay else (parseJalaliDate(dueRaw) ?: dueDayOf(dueRaw, today))
        val hour = field(json, "hour")?.let { Regex("\\d{1,2}").find(it)?.value?.toIntOrNull()?.takeIf { h -> h in 0..23 } } ?: local.hour
        val remind = field(json, "remind")?.let { it == "true" || it == "1" || it.contains("بله") } ?: local.remind
        val important = field(json, "important")?.let { it == "true" || it == "1" || it.contains("بله") } ?: local.important
        val repeatRaw = field(json, "repeat").orEmpty()
        val repeat = when {
            repeatRaw.contains("روز") || repeatRaw.equals("daily", ignoreCase = true) -> Todos.REPEAT_DAILY
            repeatRaw.contains("هفته") || repeatRaw.equals("weekly", ignoreCase = true) -> Todos.REPEAT_WEEKLY
            repeatRaw.contains("ماه") || repeatRaw.equals("monthly", ignoreCase = true) -> Todos.REPEAT_MONTHLY
            else -> local.repeat
        }
        return local.copy(title = title, summary = summary, world = world, dueDay = due, hour = hour, remind = remind, important = important, repeat = repeat)
    }
}
