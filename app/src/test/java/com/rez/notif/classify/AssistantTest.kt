package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTest {
    private val today = Jalali.toEpochDay(1405, 9, 12) // a Thursday? weekday is computed by Jalali
    private val p = Assistant.Profile(
        assistantName = "آرین", userName = "رضا", brandName = "LIYOSA", brandAbout = "طراحی سه‌بعدی",
        companyName = "شرکت الف", companyRole = "کارشناس", companyAbout = "فروش", reportStyle = "رسمی", onboarded = true,
    )

    @Test fun normalizesPersianDigits() {
        assertEquals("ساعت 10 روز 3", Assistant.norm("ساعت ۱۰ روز ۳"))
    }

    @Test fun readsDates() {
        assertEquals(today, Assistant.dueDayOf("امروز برو بانک", today))
        assertEquals(today + 1, Assistant.dueDayOf("فردا ساعت ۱۰ جلسه", today))
        assertEquals(today + 2, Assistant.dueDayOf("پس‌فردا", today))
        assertEquals(today + 3, Assistant.dueDayOf("۳ روز دیگه", today))
        assertEquals(today + 7, Assistant.dueDayOf("هفته بعد", today))
        assertEquals(Jalali.toEpochDay(1405, 9, 20), Assistant.dueDayOf("۲۰ آذر گزارش", today))
        assertEquals(Jalali.toEpochDay(1405, 10, 2), Assistant.dueDayOf("1405/10/02 جلسه", today))
        // 1405/09/12 is a Thursday: the next Saturday is 09/14.
        val sat = Jalali.toEpochDay(1405, 9, 14)
        assertEquals(sat, Assistant.dueDayOf("شنبه با مدیر جلسه دارم", today))
        assertEquals(null, Assistant.dueDayOf("یه کار معمولی", today))
        // "پنجشنبه" must be Thursday, not Saturday; from Saturday 09/14 the next Thursday is 09/19.
        assertEquals(Jalali.toEpochDay(1405, 9, 19), Assistant.dueDayOf("پنجشنبه تماس بگیر", sat))
        // Naming today's weekday gives today.
        assertEquals(today, Assistant.dueDayOf("پنجشنبه تماس بگیر", today))
    }

    @Test fun readsHours() {
        assertEquals(10, Assistant.hourOf("فردا ساعت ۱۰ جلسه"))
        assertEquals(14, Assistant.hourOf("ساعت 14:30 تماس"))
        assertEquals(8, Assistant.hourOf("فردا صبح برو"))
        assertEquals(21, Assistant.hourOf("امشب یادم بنداز"))
        assertEquals(null, Assistant.hourOf("فردا برو بانک"))
    }

    @Test fun separatesBrandCompanyAndGeneral() {
        assertEquals(Assistant.BRAND, Assistant.worldOf("برند شخصی: کپشن پست اینستاگرام این هفته"))
        assertEquals(Assistant.COMPANY, Assistant.worldOf("جلسه با مدیر شرکت فردا ساعت ۱۰"))
        assertEquals(Assistant.GENERAL, Assistant.worldOf("خرید نان"))
    }

    @Test fun turnsANoteIntoATask() {
        val note = "یادم بنداز فردا ساعت ۱۰ با مدیر شرکت جلسه دارم که گزارش فروش رو ببرم"
        val r = Assistant.parse(note, today)
        // The title is normalized (Persian digits become Latin, just like the rest of the app's stored text).
        assertEquals("فردا ساعت 10 با مدیر شرکت جلسه دارم که گزارش فروش رو ببرم", r.title)
        assertEquals(Assistant.COMPANY, r.world)
        assertEquals(today + 1, r.dueDay)
        assertEquals(10, r.hour)
        assertTrue(r.remind)
        assertEquals(note, r.detail) // the whole note stays as the details
        assertEquals(note, r.summary)
    }

    @Test fun noReminderWhenAskedNotTo() {
        val r = Assistant.parse("فردا بدون یادآوری به اداره برو", today)
        assertFalse(r.remind)
        assertEquals(today + 1, r.dueDay)
    }

    @Test fun mergesAiJsonButNeverLosesTheNote() {
        val local = Assistant.parse("فردا با تیم جلسه", today)
        val json = """{"title":"جلسه با تیم","summary":"جلسه‌ی تیمی فردا","world":"شرکت","due":"1405/09/15","hour":"14","remind":true,"important":true}"""
        val r = Assistant.applyAiJson(local, json, today)
        assertEquals("جلسه با تیم", r.title)
        assertEquals("جلسه‌ی تیمی فردا", r.summary)
        assertEquals(Assistant.COMPANY, r.world)
        assertEquals(Jalali.toEpochDay(1405, 9, 15), r.dueDay)
        assertEquals(14, r.hour)
        assertTrue(r.remind)
        assertTrue(r.important)
        assertEquals(local.detail, r.detail)
        // A bad/empty answer keeps the local reading.
        val bad = Assistant.applyAiJson(local, "not json", today)
        assertEquals(local.title, bad.title)
        assertEquals(local.dueDay, bad.dueDay)
        // World names the model might write in other ways.
        assertEquals(Assistant.BRAND, Assistant.applyAiJson(local, """{"world":"brand"}""", today).world)
        assertEquals(Assistant.GENERAL, Assistant.applyAiJson(local, """{"world":"کارهای من"}""", today).world)
    }

    @Test fun writesAWorkReport() {
        val report = Assistant.buildReport(
            p, Assistant.COMPANY, "این هفته",
            done = listOf(Assistant.ReportItem("ارسال گزارش فروش", true, 0, "10:00", "به مدیر")),
            open = listOf(Assistant.ReportItem("جلسه با مشتری", false, 0, "فردا 10:00")),
            notes = listOf("قرارداد جدید امضا شد"),
        )
        assertTrue(report.contains("شرکت الف"))
        assertTrue(report.contains("این هفته"))
        assertTrue(report.contains("✅"))
        assertTrue(report.contains(" (1)"))
        assertTrue(report.contains("ارسال گزارش فروش"))
        assertTrue(report.contains("به مدیر"))
        assertTrue(report.contains("🔄 در جریان (1)"))
        assertTrue(report.contains("جلسه با مشتری"))
        assertTrue(report.contains("قرارداد جدید امضا شد"))
        assertTrue(report.contains("قدم بعدی"))
        // Brand report uses the brand name and says clearly when nothing is done.
        val empty = Assistant.buildReport(p, Assistant.BRAND, "امروز", emptyList(), emptyList(), emptyList())
        assertTrue(empty.contains("LIYOSA"))
        assertTrue(empty.contains("موردی ثبت نشده."))
    }

    @Test fun periodRanges() {
        val mon = Jalali.toEpochDay(1405, 9, 14) // Saturday, start of the week
        assertEquals(mon to mon + 2, Assistant.periodRange("این هفته", mon + 2))
        assertEquals(mon + 2 to mon + 2, Assistant.periodRange("امروز", mon + 2))
        val first = Jalali.toEpochDay(1405, 9, 1)
        assertEquals(first to mon + 2, Assistant.periodRange("این ماه", mon + 2))
    }

    @Test fun onboardingAnswersFillTheProfile() {
        var q = Assistant.Profile()
        Assistant.STEPS.forEachIndexed { i, s ->
            val answer = when (s.key) {
                "assistantName" -> "نوا"
                "userName" -> "رضا"
                "brandName" -> "LIYOSA"
                "brandAbout" -> "چاپ سه‌بعدی"
                "companyName" -> "شرکت الف"
                "companyRole" -> "فروشنده"
                "companyAbout" -> "فروش و گزارش"
                "reportStyle" -> "خودمونی"
                else -> ""
            }
            q = Assistant.answer(q, i, answer)
        }
        assertEquals("نوا", q.assistantName)
        assertEquals("رضا", q.userName)
        assertEquals("LIYOSA", q.brandName)
        assertEquals("شرکت الف", q.companyName)
        assertEquals("خودمانی", q.reportStyle)
        assertEquals("نوا · دستیار کاری رضا", q.intro())
        // An empty assistant name gets the default.
        assertEquals("دستیار", Assistant.answer(Assistant.Profile(), 0, "  ").assistantName)
    }

    @Test fun readsRepeatWords() {
        assertEquals(Todos.REPEAT_DAILY, Assistant.repeatOf("هر روز صبح ورزش کن"))
        assertEquals(Todos.REPEAT_WEEKLY, Assistant.repeatOf("گزارش هفتگی شرکت رو بفرست"))
        assertEquals(Todos.REPEAT_MONTHLY, Assistant.repeatOf("هر ماه قبض اینترنت"))
        assertEquals("", Assistant.repeatOf("فردا جلسه دارم"))
        assertEquals(Todos.REPEAT_DAILY, Assistant.parse("هر روز ساعت ۸ یادم بنداز قرص بخورم", today).repeat)
        // A repeating note with no other day starts today, with a reminder.
        val r = Assistant.parse("هر روز ورزش کن", today)
        assertEquals(today, r.dueDay)
        assertTrue(r.remind)
        val ai = Assistant.applyAiJson(Assistant.parse("x", today), """{"repeat":"weekly"}""", today)
        assertEquals(Todos.REPEAT_WEEKLY, ai.repeat)
    }

    @Test fun promptsCarryTheProfileAndTheNote() {
        val sys = Assistant.systemPrompt(p)
        assertTrue(sys.contains("آرین"))
        assertTrue(sys.contains("رضا"))
        assertTrue(sys.contains("LIYOSA"))
        assertTrue(sys.contains("شرکت الف"))
        val cap = Assistant.capturePrompt(p, "فردا جلسه دارم", "1405/09/12")
        assertTrue(cap.contains("فردا جلسه دارم"))
        assertTrue(cap.contains("1405/09/12"))
        assertNotNull(Assistant.Parsed(title = "x", detail = "x", summary = "x", world = Assistant.GENERAL))
    }
}
