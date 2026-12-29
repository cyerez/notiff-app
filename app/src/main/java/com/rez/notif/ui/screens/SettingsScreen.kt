package com.rez.notif.ui.screens

import androidx.compose.material.icons.rounded.Key
import com.rez.notif.i18n.t
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rez.notif.NotifApp
import com.rez.notif.classify.Category
import com.rez.notif.data.Accent
import com.rez.notif.data.AppStyle
import com.rez.notif.data.Season
import com.rez.notif.data.RelockMode
import com.rez.notif.data.ThemeMode
import com.rez.notif.i18n.Lang
import com.rez.notif.security.AppLock
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.Screen
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.components.SwitchRow
import com.rez.notif.ui.components.SettingsRow
import com.rez.notif.ui.components.RowDivider
import com.rez.notif.ui.components.InsetGroup
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassChip
import com.rez.notif.ui.components.GlassTopBar
import com.rez.notif.ui.components.SectionTitle
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.components.icon
import com.rez.notif.ui.components.pressable
import com.rez.notif.ui.components.softShadow
import com.rez.notif.ui.components.tint
import com.rez.notif.ui.theme.LocalGlass
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.rez.notif.sms.DefaultSms
import kotlinx.coroutines.launch

/** One entry of the settings list: a colored icon, a title, a short summary of the current value. */
private class SettingsGroup(
    val id: String,
    val title: String,
    val summary: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color,
    val content: @Composable () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: Navigator, embedded: Boolean = false) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val repo = remember { NotifApp.repo(context) }
    val s by repo.prefs.state.collectAsState()
    val scope = rememberCoroutineScope()
    var syncMsg by remember { mutableStateOf<String?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }
    // Which group page is open (null = the list). Back closes the page first.
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = page != null) { page = null }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }

    val appearance: @Composable () -> Unit = {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Text("زبان / Language", style = MaterialTheme.typography.titleSmall, color = g.text)
                    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Lang.entries.forEach { l -> GlassChip(l.label, s.language == l, { repo.prefs.update { it.copy(language = l) } }) }
                    }
                    Text(t("سبک"), style = MaterialTheme.typography.titleSmall, color = g.text)
                    FlowRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppStyle.entries.forEach { st ->
                            // Pro styles: a lock until Pro is open; tapping one shows what Pro gives.
                            val locked = st.pro && !com.rez.notif.data.ProStore.isPro
                            GlassChip(t(st.label) + if (locked) " 🔒" else "", s.style == st && !locked, {
                                if (locked) nav.go(Screen.Pro) else repo.prefs.update { it.copy(style = st) }
                            })
                        }
                    }
                    if (s.style == AppStyle.SEASONS) {
                        Text(t("فصل"), style = MaterialTheme.typography.titleSmall, color = g.text)
                        FlowRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Season.entries.forEach { se ->
                                GlassChip(t(se.label), s.season == se, { repo.prefs.update { it.copy(season = se) } })
                            }
                        }
                    }
                    Text(t("حالت"), style = MaterialTheme.typography.titleSmall, color = g.text)
                    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChip(t("خودکار"), s.themeMode == ThemeMode.SYSTEM, { repo.prefs.update { it.copy(themeMode = ThemeMode.SYSTEM) } })
                        GlassChip(t("روشن"), s.themeMode == ThemeMode.LIGHT, { repo.prefs.update { it.copy(themeMode = ThemeMode.LIGHT) } })
                        GlassChip(t("تیره"), s.themeMode == ThemeMode.DARK, { repo.prefs.update { it.copy(themeMode = ThemeMode.DARK) } })
                    }
                    if (s.style == AppStyle.GLASS) {
                        Text(t("رنگ نئون"), style = MaterialTheme.typography.titleSmall, color = g.text)
                        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Accent.entries.forEach { a -> AccentDot(a, a == s.accent) { repo.prefs.update { it.copy(accent = a) } } }
                        }
                        Text(t(s.accent.label), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                    }
                    ToggleRow(t("انیمیشن‌ها"), t("پس‌زمینه متحرک و حرکت‌های کوچک"), s.animations) { v ->
                        repo.prefs.update { it.copy(animations = v) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(t("تصویر پس‌زمینه"), style = MaterialTheme.typography.titleSmall, color = g.text)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to t("کامل"), 1 to t("کم‌رنگ"), 2 to t("خیلی کم‌رنگ")).forEach { (d, label) ->
                            GlassChip(label, s.backdropDim == d, { repo.prefs.update { it.copy(backdropDim = d) } })
                        }
                    }
                }
    }
    val background: @Composable () -> Unit = {
        BatteryCard(showWhenFine = true)
    }
    val security: @Composable () -> Unit = {
        GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        ToggleRow(t("قفل با اثر انگشت"), t("موقع باز کردن اپ یه بار اثر انگشت یا رمز گوشی می‌خواد."), s.appLock) { v ->
                            // Ask for the finger first, so nobody can turn the lock on or off without it.
                            (context as? Activity)?.let { a ->
                                AppLock.authenticate(a, if (v) t("روشن کردن قفل") else t("خاموش کردن قفل")) { ok ->
                                    if (ok) repo.prefs.update { it.copy(appLock = v) }
                                }
                            }
                        }
                        if (s.appLock) {
                            Spacer(Modifier.height(10.dp))
                            Text(t("دوباره قفل بشه"), style = MaterialTheme.typography.titleSmall, color = g.text)
                            FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                RelockMode.entries.forEach { m ->
                                    GlassChip(t(m.label), s.relock == m, { repo.prefs.update { it.copy(relock = m) } })
                                }
                            }
                        }
        }
    }
    val backup: @Composable () -> Unit = {
        GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Text(t("پشتیبان رمزدار از همه چیز، بردن داده‌ها به گوشی دیگه، و چیزهایی که اپ یاد گرفته."), style = MaterialTheme.typography.bodySmall, color = g.textDim)
            Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(t("پشتیبان رمزدار"), onClick = { nav.go(Screen.Backup) }, primary = false)
                            GlassButton(t("کیف پسورد"), onClick = { nav.go(Screen.Wallet) }, primary = false)
                        }
        }
    }
    val data: @Composable () -> Unit = {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Text(
                        t("همه چیز فقط روی همین گوشی ذخیره میشه. اینترنت فقط برای گرفتن قیمت طلا و دلار استفاده میشه و هیچ اطلاعاتی از گوشی بیرون نمیره."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.textDim,
                    )
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(t("همگام‌سازی پیامک‌ها"), onClick = {
                            scope.launch {
                                val n = runCatching { repo.syncSms() }.getOrNull()
                                syncMsg = if (n == null) t("خطا در خوندن پیامک‌ها") else fa(n) + t(" پیامک جدید اضافه شد")
                            }
                        }, primary = false)
                        GlassButton(t("اسکن و دسته‌بندی دوباره"), onClick = {
                            repo.prefs.update { it.copy(firstScanDone = false) }
                            nav.reset(Screen.Scan)
                        }, primary = false)
                        GlassButton(t("مرتب کردن «سایر» با مدل هوشمند"), onClick = {
                            scope.launch {
                                val n = repo.relabelOthersNow()
                                syncMsg = fa(n) + t(" پیامک از «سایر» به دسته درست رفت")
                            }
                        }, primary = false)
                        GlassButton(t("دسترسی‌ها"), onClick = { nav.go(Screen.Onboarding) }, primary = false)
                        GlassButton(t("پاک کردن همه"), onClick = { confirmWipe = true }, primary = false)
                    }
                    syncMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = g.accent, modifier = Modifier.padding(top = 8.dp)) }
                }
    }
    val license: @Composable () -> Unit = {
        var key by remember { mutableStateOf("") }
        var licMsg by remember { mutableStateOf<String?>(null) }
        GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            if (com.rez.notif.data.ProStore.isPro) {
                Text(t("شاخ گاو حرفه‌ای فعاله ✓"), style = MaterialTheme.typography.titleSmall, color = g.moneyIn)
                val id = com.rez.notif.classify.Pro.licenseId(com.rez.notif.data.ProStore.license)
                val secretId = com.rez.notif.classify.Pro.secretId(com.rez.notif.data.ProStore.secret)
                Text(
                    when {
                        id != null -> t("لایسنس: ") + id
                        secretId != null -> t("کد ویژه: ") + secretId
                        else -> t("با ایمیل گوگل: ") + com.rez.notif.data.ProStore.email
                    },
                    style = MaterialTheme.typography.bodySmall, color = g.textDim,
                )
            } else {
                Text(t("اگه لایسنس داری اینجا بچسبونش تا بخش حرفه‌ای باز بشه."), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    key, { key = it; licMsg = null }, label = { Text(t("لایسنس (با SGPRO- شروع میشه)")) }, minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("فعال کردن"), onClick = {
                        licMsg = if (com.rez.notif.data.ProStore.enterLicense(context, key)) t("فعال شد! ممنون از حمایتت 🎉") else t("این لایسنس درست نیست.")
                    })
                    GlassButton(t("گرفتن لایسنس"), primary = false, onClick = { nav.go(Screen.Pro) })
                }
                licMsg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (com.rez.notif.data.ProStore.isPro) g.moneyIn else g.moneyOut, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
    }
    val cards: @Composable () -> Unit = { AccountOrderCard() }
    val about: @Composable () -> Unit = {
        GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Text(t("شاخ گاو · نسخه ") + fa(version), style = MaterialTheme.typography.titleSmall, color = g.text)
            Spacer(Modifier.height(6.dp))
            Text(
                t("حساب و کتاب از روی پیامک بانک‌ها، شخصی و آفلاین. همه چیز فقط روی همین گوشی ذخیره میشه؛ اینترنت فقط برای قیمت طلا و دلار استفاده میشه."),
                style = MaterialTheme.typography.bodySmall, color = g.textDim,
            )
        }
    }

    val modeLabel = when (s.themeMode) { ThemeMode.SYSTEM -> t("خودکار"); ThemeMode.LIGHT -> t("روشن"); ThemeMode.DARK -> t("تیره") }
    val groups = listOf(
        SettingsGroup("look", t("ظاهر"), t(s.style.label) + "  ·  " + modeLabel, Icons.Rounded.Palette, Color(0xFFE57BB8), appearance),
        SettingsGroup("bg", t("پس‌زمینه و پیامک"), t("بیدار ماندن اپ، اپ پیامک گوشی"), Icons.Rounded.BatteryChargingFull, Color(0xFF3FB27F), background),
        SettingsGroup("lock", t("قفل و امنیت"), if (s.appLock) t("قفل اثر انگشت روشنه") else t("قفل خاموشه"), Icons.Rounded.Fingerprint, Color(0xFFF2A93B), security),
        SettingsGroup("backup", t("پشتیبان و انتقال"), t("پشتیبان رمزدار، گوشی دیگه، کیف پسورد"), Icons.Rounded.Backup, Color(0xFF8E6CEF), backup),
        SettingsGroup("data", t("داده‌ها"), t("همگام‌سازی، اسکن دوباره، پاک کردن"), Icons.Rounded.Storage, Color(0xFF26A6B5), data),
        SettingsGroup("cards", t("کارت‌ها و حساب‌ها"), t("ترتیب کارت‌های بانکی"), Icons.Rounded.CreditCard, Color(0xFF5B8CFF), cards),
        SettingsGroup("license", t("لایسنس حرفه‌ای"), if (com.rez.notif.data.ProStore.isPro) t("فعاله ✓") else t("وارد کردن لایسنس"), Icons.Rounded.Key, Color(0xFFF2A93B), license),
        SettingsGroup("about", t("درباره‌ی شاخ گاو"), t("نسخه ") + fa(version), Icons.Rounded.Info, Color(0xFF9AA0A6), about),
    )

    Column {
        val open = groups.firstOrNull { it.id == page }
        if (open == null) {
            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = if (embedded) 120.dp else 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    if (embedded) com.rez.notif.ui.components.PageTitle(t("تنظیمات")) {
                        com.rez.notif.ui.components.HelpButton(t("تنظیمات"))
                    } else {
                        GlassTopBar(title = t("تنظیمات"), onBack = nav::back)
                    }
                }
                // Pro: the first card, like the Apple ID row at the top of iOS Settings.
                item {
                    InsetGroup {
                        SettingsRow(
                            t("شاخ گاو حرفه‌ای"),
                            icon = Icons.Rounded.Star,
                            tint = Color(0xFFF2A93B),
                            subtitle = if (com.rez.notif.data.ProStore.isPro) t("فعاله، ممنون از حمایتت!") else t("تم‌های ویژه، پشتیبان خودکار، اشتراک با پارتنر"),
                            onClick = { nav.go(Screen.Pro) },
                        )
                    }
                }
                item { GroupList(groups.subList(0, 3)) { page = it } }
                item { GroupList(groups.subList(3, 6)) { page = it } }
                item { GroupList(groups.subList(6, groups.size)) { page = it } }
                item {
                    Text(
                        t("شاخ گاو · نسخه ") + fa(version),
                        style = MaterialTheme.typography.bodySmall, color = g.textDim,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        } else {
            GlassTopBar(title = open.title, subtitle = open.summary, onBack = { page = null })
            LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = if (embedded) 120.dp else 40.dp)) {
                item { open.content() }
            }
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text(t("پاک کردن همه داده‌ها؟")) },
            text = { Text(t("همه پیامک‌ها و نوتیف‌های ذخیره‌شده در این اپ پاک میشن. پیامک‌های خود گوشی دست نمی‌خورن.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    scope.launch { repo.deleteAll() }
                }) { Text(t("پاک کن"), color = Category.ADS.tint) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text(t("نه")) } },
        )
    }
}

/** A group of settings rows in one inset card, separated by hairlines (iOS grouped list). */
@Composable
private fun GroupList(items: List<SettingsGroup>, onPick: (String) -> Unit) {
    InsetGroup {
        items.forEachIndexed { i, gr ->
            SettingsRow(gr.title, icon = gr.icon, tint = gr.color, value = gr.summary, onClick = { onPick(gr.id) })
            if (i < items.lastIndex) RowDivider()
        }
    }
}

@Composable
private fun ToggleRow(title: String, hint: String, value: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(title, hint, value, onChange)
}

@Composable
private fun AccentDot(a: Accent, selected: Boolean, onClick: () -> Unit) {
    val c = Color(a.color)
    Box(
        Modifier
            .size(36.dp)
            .softShadow(CircleShape, c.copy(alpha = if (selected) 0.6f else 0.25f), if (selected) 12.dp else 4.dp)
            .background(Brush.linearGradient(listOf(c, Color(a.second))), CircleShape)
            .border(if (selected) 3.dp else 1.dp, Color.White.copy(alpha = if (selected) 0.9f else 0.4f), CircleShape)
            .pressable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * Samsung puts apps to sleep, and then notifications stop being saved.
 * Shows a warning with a one-tap fix only while the app is not exempt.
 */
@Composable
private fun BatteryCard(showWhenFine: Boolean = false) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val pm = context.getSystemService(android.os.PowerManager::class.java)
    var exempt by remember { mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) == true) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exempt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    if (exempt) {
        if (showWhenFine) GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(t("شاخ گاو در پس‌زمینه بیدار می‌مونه و پیامک‌ها رو از دست نمیده."), style = MaterialTheme.typography.titleSmall, color = g.text)
        }
        return
    }
    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), glow = Category.ADS.tint) {
        Text(t("گوشی ممکنه شاخ گاو رو بخوابونه و بعضی پیامک‌ها و نوتیف‌ها ذخیره نشن."), style = MaterialTheme.typography.titleSmall, color = g.text)
        Text(
            t("دکمه زیر رو بزن و «اجازه» بده. توی سامسونگ اینم بزن: تنظیمات > مراقبت از دستگاه > باتری > محدودیت‌های پس‌زمینه > «برنامه‌های هرگز در حالت خواب» و شاخ گاو رو اضافه کن."),
            style = MaterialTheme.typography.bodySmall,
            color = g.textDim,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        GlassButton(t("بیدار نگه داشتن شاخ گاو"), onClick = {
            runCatching {
                ask.launch(
                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(android.net.Uri.parse("package:" + context.packageName)),
                )
            }
        }, modifier = Modifier.fillMaxWidth())
    }
}
