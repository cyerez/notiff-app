package com.rez.notif.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rez.notif.i18n.t

/**
 * The "!" guide of each part of the app. Keyed by the page title (Persian); the top bar of any page whose title
 * is here shows the "!" button. Each guide is a few short lines: what the page is for and how to use it.
 */
object Help {
    private val GUIDES: Map<String, List<String>> = mapOf(
        "شاخ گاو" to listOf(
            "کارت بالا جمع موجودی همه‌ی حساب‌هاته؛ فقط مانده‌هایی که از یک هفته‌ی اخیرن حساب میشن.",
            "کارت‌ها رو به چپ و راست بکش تا کارت هر بانک رو ببینی؛ روی کارت بانک بزنی، مشخصاتش (شماره کارت، حساب، شبا) رو می‌بینی، ویرایش یا کپی می‌کنی.",
            "«این‌ها چی بودن؟»: برای خرج‌های بی‌دسته یه دکمه بزن تا دسته بگیرن؛ اپ یاد می‌گیره.",
            "صفحه رو پایین بکش تا پیامک‌ها و قیمت‌ها از نو خونده بشن.",
            "سکه‌ی بالا: حمایت از اپ و نسخه‌ی حرفه‌ای.",
        ),
        "دفتر حساب" to listOf(
            "همه‌ی خرج‌ها و واریزهای ماه از روی پیامک بانک و نوتیف بلو، با دسته.",
            "روی هر تراکنش بزن تا دسته‌ش رو عوض کنی؛ «به خودم» یعنی جابه‌جایی بین حساب‌های خودت (تو خرج حساب نمیشه).",
            "«پیامک‌هایی که نیومده»: جایی که مانده‌ی حساب با تراکنش‌ها نمی‌خونه.",
            "برای هر دسته سقف ماهانه بذار؛ خروجی Excel هم از همینجاست.",
        ),
        "تقویم" to listOf(
            "تقویم شمسی با قسط‌ها، چک‌ها، سفرها، رویدادها و مناسبت‌ها؛ روزهای تعطیل قرمزن.",
            "روی هر روز بزن تا چیزهای اون روز رو ببینی؛ با «+ افزودن» رویداد، خرج، قسط یا سفر و دنگ اضافه کن.",
            "برای هر کدوم می‌تونی یادآوری بذاری (همون روز تا یه هفته قبل).",
            "از دکمه‌ی بالا برو به «کارها».",
        ),
        "کارها" to listOf(
            "لیست کارهات؛ هر لیست رنگ خودش رو داره (خرید، خونه، کار…). روی لیستِ باز دوباره بزن تا اسم و رنگش رو عوض کنی.",
            "برای هر کار روز و ساعت، یادآوری، هزینه و کسی که باید انجامش بده رو بنویس.",
            "کار هزینه‌دار رو که تیک بزنی، می‌پرسه به دفتر حساب اضافه بشه یا نه.",
            "«اشتراک» یه فایل رمزدار از لیست می‌سازه؛ تیم یا دوستات با «دریافت» بازش می‌کنن و تغییرها خودکار یکی میشن.",
        ),
        "برنامه‌ها" to listOf("همه‌ی ابزارهای اپ اینجان؛ روی هر کدوم بزن تا باز بشه."),
        "تنظیمات" to listOf(
            "ظاهر (تم و حالت روز/شب)، قفل اثر انگشت، پشتیبان، داده‌ها و لایسنس حرفه‌ای.",
            "روی هر ردیف بزن تا صفحه‌ی خودش باز بشه.",
        ),
        "قسط و قبض" to listOf(
            "قسط‌ها و پرداخت‌های ماهانه‌ت؛ از چند روز قبل هر روز صبح یادآوری میاد.",
            "«این ماه پرداخت شد» رو بزن تا یادآوری اون ماه ساکت بشه.",
            "قبض‌هایی که اپ از پیامک‌ها پیدا کرده هم پایین صفحه‌ست.",
        ),
        "طلب، بدهی، چک و قلک" to listOf(
            "قلک: برای هدفت پول کنار بذار؛ شیشه‌ی پسته‌ای پر میشه.",
            "طلب و بدهی: پولی که قرض دادی یا گرفتی رو بنویس تا یادت نره.",
            "چک‌ها: چک‌های دادنی و گرفتنی با تاریخشون؛ از چند روز قبل یادآوری میاد.",
        ),
        "دخل و خرج" to listOf(
            "درآمدها و خرج‌های ثابت یا موردی هر ماه؛ آخرش می‌بینی چقدر اضافه میاری.",
            "قسط‌ها خودکار جزو خروجی‌ها حساب میشن.",
        ),
        "حساب دنگ" to listOf(
            "برای سفر یا دورهمی آدم‌ها رو اضافه کن و هر خرج رو با کسی که داده و کسایی که توش بودن ثبت کن.",
            "آخرش میگه کی به کی چقدر بده، با کمترین جابه‌جایی.",
        ),
        "متن از عکس" to listOf(
            "متن عکس رو بدون اینترنت می‌خونه (فارسی و انگلیسی).",
            "با قلم S Pen: «Smart select»، دور متن بکش، «اشتراک» و «متن از عکس شاخ گاو».",
        ),
        "کیف پسورد" to listOf("رمزهات رو قفل‌شده نگه می‌داره؛ برای دیدنشون اثر انگشت می‌خواد. از فایل CSV گوگل و مرورگرها هم وارد میشه."),
        "پشتیبان" to listOf(
            "یه فایل رمزدار از همه چیز می‌سازه؛ برای گوگل درایو، تو صفحه‌ی انتخاب فایل «Drive» رو بزن.",
            "رمزش رو فراموش نکن؛ بدون رمز هیچ‌کس بازش نمی‌کنه.",
            "نسخه‌ی حرفه‌ای: پشتیبان خودکار هر هفته.",
        ),
        "اشتراک با پارتنر" to listOf("خلاصه‌ی پولت (بدون پیامک و شماره کارت) رو رمزدار برای همسر یا هم‌خونه بفرست و خلاصه‌ی اون رو ببین."),
        "شاخ گاو حرفه‌ای" to listOf(
            "امکانات حرفه‌ای با حمایت از اپ باز میشه: یا با کدی که برای ایمیل گوگلت ساخته میشه، یا با لایسنس (تنظیمات › لایسنس).",
        ),
        "آمار" to listOf("گزارش هفتگی و نمودار پیام‌ها و دسته‌ها."),
        "قانون‌ها" to listOf("بگو هر پیام یا نوتیف چی بشه: دسته، مخفی، همیشه نشون بده… اولین قانونی که بخوره اجرا میشه."),
        "افراد منتخب" to listOf("پیام این آدم‌ها هیچ‌وقت مخفی نمیشه و تا نخونی تو خانه می‌مونه."),
        "پاک‌سازی هوشمند" to listOf("پیام‌های قدیمی هر دسته رو بعد از مدتی که خودت می‌گی پاک می‌کنه."),
        "یادگرفته‌ها" to listOf("چیزهایی که اپ از دسته‌بندی‌های تو یاد گرفته؛ اگه اشتباهه پاکش کن."),
        "انتقال به گوشی دیگه" to listOf("پیام‌ها و داده‌ها رو با یه فایل رمزدار به گوشی دیگه ببر."),
        "جستجو" to listOf("تو همه‌ی پیام‌ها و نوتیف‌ها دنبال یه کلمه بگرد."),
    )

    /** The guide for a page title (in the app's language), or null. */
    fun forTitle(title: String): List<String>? =
        GUIDES[title] ?: GUIDES.entries.firstOrNull { t(it.key) == title }?.value

    fun titleKeys(): Set<String> = GUIDES.keys
    fun allLines(): List<String> = GUIDES.values.flatten()
}

/** The round "!" button; tap: the page's guide. */
@Composable
fun HelpButton(title: String) {
    val lines = Help.forTitle(title) ?: return
    var open by remember { mutableStateOf(false) }
    IconBubble(Icons.Rounded.PriorityHigh, { open = true })
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(t("راهنما: ") + title) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                lines.forEach { Text("• " + t(it), style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(t("فهمیدم")) } },
    )
}
