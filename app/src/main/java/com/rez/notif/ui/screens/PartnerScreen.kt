package com.rez.notif.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.rez.notif.NotifApp
import com.rez.notif.backup.BackupCrypto
import com.rez.notif.classify.Jalali
import com.rez.notif.classify.PartnerShare
import com.rez.notif.classify.Planner
import com.rez.notif.data.PartnerStore
import com.rez.notif.data.ProStore
import com.rez.notif.i18n.t
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.Screen
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassTopBar
import com.rez.notif.ui.components.SectionTitle
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.components.fullTime
import com.rez.notif.ui.components.toman
import com.rez.notif.ui.theme.LocalGlass
import kotlinx.coroutines.launch

/**
 * Pro: share a money summary with a partner, and see theirs. A file locked with a password you both know goes
 * through Google Drive or any messenger; no server. Only a summary is in it (no SMS, no card numbers).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartnerScreen(nav: Navigator) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val repo = remember { NotifApp.repo(context) }
    val scope = rememberCoroutineScope()
    var myName by remember { mutableStateOf(PartnerStore.myName(context)) }
    var partner by remember { mutableStateOf(PartnerStore.partner(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    // Which password dialog is open: "share", "save" (with its target), or "open" (with the file).
    var ask by remember { mutableStateOf<Pair<String, Uri?>?>(null) }
    val myTotal = remember { mutableStateOf<Long?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { myTotal.value = runCatching { repo.home().total }.getOrNull() }

    val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.data?.takeIf { r.resultCode == Activity.RESULT_OK }?.let { ask = "save" to it }
    }
    val openFrom = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.data?.takeIf { r.resultCode == Activity.RESULT_OK }?.let { ask = "open" to it }
    }

    Column(Modifier.imePadding()) {
        GlassTopBar(title = t("اشتراک با پارتنر"), subtitle = t("خلاصه‌ی پول و برنامه‌ها، رمزدار"), onBack = nav::back)
        LazyColumn(contentPadding = PaddingValues(bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!ProStore.isPro) {
                item {
                    GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        Text(t("اشتراک با پارتنر بخشی از «شاخ گاو حرفه‌ای»ه."), style = MaterialTheme.typography.titleSmall, color = g.text)
                        Spacer(Modifier.height(10.dp))
                        GlassButton(t("شاخ گاو حرفه‌ای"), onClick = { nav.go(Screen.Pro) })
                    }
                }
                return@LazyColumn
            }
            item {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Text(
                        t("یه فایل رمزدار از خلاصه‌ی پولت می‌سازی (موجودی کل، خرج این ماه به تفکیک دسته، قسط و قبض‌های این ماه با وضعیت پرداخت، برنامه‌های پیش رو، قلک‌ها) و برای پارتنرت می‌فرستی؛ اون با همین اپ و همون رمز بازش می‌کنه. متن پیامک‌ها، شماره کارت و حساب توش نیست."),
                        style = MaterialTheme.typography.bodySmall, color = g.textDim,
                    )
                }
            }
            item { SectionTitle(t("فرستادن خلاصه‌ی من")) }
            item {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    OutlinedTextField(
                        myName, { myName = it.take(30); PartnerStore.setMyName(context, myName) },
                        label = { Text(t("اسم من (برای پارتنر)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(t("فرستادن با پیام‌رسان"), onClick = { ask = "share" to null })
                        GlassButton(t("ذخیره در گوگل درایو"), primary = false, onClick = {
                            saveTo.launch(
                                Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "shakhegav-partner.shpartner"),
                            )
                        })
                    }
                }
            }
            item { SectionTitle(t("خلاصه‌ی پارتنر")) }
            item {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    val p = partner
                    if (p == null) {
                        Text(t("هنوز فایلی از پارتنرت باز نکردی."), style = MaterialTheme.typography.bodyMedium, color = g.textDim)
                    } else {
                        Text(p.name.ifBlank { t("پارتنر") }, style = MaterialTheme.typography.titleMedium, color = g.text, fontWeight = FontWeight.Bold)
                        Text(t("به‌روز شده: ") + fullTime(p.made), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Column(Modifier.weight(1f)) {
                                Text(t("موجودی"), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                                Text(toman(p.totalRial), style = MaterialTheme.typography.titleSmall, color = g.text)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(t("خرج این ماه"), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                                Text(toman(p.spentRial), style = MaterialTheme.typography.titleSmall, color = g.moneyOut)
                            }
                        }
                        myTotal.value?.let { mine ->
                            Spacer(Modifier.height(8.dp))
                            Text(t("جمع موجودی دوتایی: ") + toman(mine + p.totalRial), style = MaterialTheme.typography.titleSmall, color = g.accent, fontWeight = FontWeight.Bold)
                        }
                        if (p.categories.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(t("خرج‌ها به تفکیک دسته"), style = MaterialTheme.typography.labelLarge, color = g.text)
                            p.categories.take(6).forEach { (c, r) ->
                                Row(Modifier.padding(top = 3.dp)) {
                                    Text(t(c), style = MaterialTheme.typography.bodySmall, color = g.text, modifier = Modifier.weight(1f))
                                    Text(toman(r), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                                }
                            }
                        }
                        if (p.bills.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(t("قسط و قبض این ماه"), style = MaterialTheme.typography.labelLarge, color = g.text)
                            Text(
                                t("پرداخت‌شده: ") + toman(p.paidToman * 10) + "  ·  " + t("مونده: ") + toman(p.unpaidToman * 10),
                                style = MaterialTheme.typography.labelSmall, color = g.textDim,
                            )
                            p.bills.take(10).forEach { b ->
                                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        (if (b.paid) "✓ " else "○ ") + b.title + "  ·  " + t("روز ") + fa(b.day.toString()),
                                        style = MaterialTheme.typography.bodySmall, color = if (b.paid) g.textDim else g.text,
                                        modifier = Modifier.weight(1f), maxLines = 1,
                                    )
                                    Text(toman(b.toman * 10), style = MaterialTheme.typography.bodySmall, color = if (b.paid) g.moneyIn else g.moneyOut)
                                }
                            }
                        }
                        if (p.plans.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(t("پیش رو"), style = MaterialTheme.typography.labelLarge, color = g.text)
                            p.plans.take(6).forEach { pl ->
                                val kind = runCatching { Planner.MarkKind.valueOf(pl.kind) }.getOrNull()
                                Row(Modifier.padding(top = 3.dp)) {
                                    Text(fa(Jalali.dayMonth(pl.day)) + "  ·  " + pl.title + (kind?.let { "  ·  " + markLabel(it) } ?: ""), style = MaterialTheme.typography.bodySmall, color = g.text, modifier = Modifier.weight(1f))
                                    if (pl.toman > 0) Text(toman(pl.toman * 10), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                                }
                            }
                        }
                        if (p.savings.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(t("قلک‌ها"), style = MaterialTheme.typography.labelLarge, color = g.text)
                            p.savings.forEach { s ->
                                Text(s.title + "  ·  " + toman(s.saved * 10) + t(" از ") + toman(s.target * 10), style = MaterialTheme.typography.bodySmall, color = g.text, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(if (partner == null) t("باز کردن فایل پارتنر") else t("فایل تازه"), onClick = {
                            openFrom.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"))
                        })
                        if (partner != null) GlassButton(t("پاک کردن"), primary = false, onClick = {
                            PartnerStore.forget(context); partner = null
                        })
                    }
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = g.accent, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
        }
    }

    ask?.let { (what, uri) ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(if (what == "open") t("رمز فایل پارتنر") else t("یه رمز بذار")) },
            text = {
                Column {
                    if (what != "open") Text(t("همین رمز رو جدا (مثلاً حضوری) به پارتنرت بگو."), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        pass, { pass = it }, label = { Text(t("رمز")) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = pass.length >= 4, onClick = {
                    ask = null
                    val chars = pass.toCharArray()
                    scope.launch {
                        message = try {
                            when (what) {
                                "open" -> {
                                    val s = repo.readPartnerFile(uri!!, chars)
                                    if (s == null) t("این فایل پارتنر شاخ گاو نیست.") else {
                                        PartnerStore.savePartner(context, s); partner = s; t("خلاصه‌ی پارتنر باز شد.")
                                    }
                                }
                                "save" -> {
                                    val bytes = repo.partnerFile(myName, chars)
                                    context.contentResolver.openOutputStream(uri!!, "wt")?.use { it.write(bytes) } ?: error("cannot write")
                                    t("فایل ذخیره شد؛ لینکش رو برای پارتنرت بفرست.")
                                }
                                else -> {
                                    val bytes = repo.partnerFile(myName, chars)
                                    val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
                                    val file = java.io.File(dir, "shakhegav-partner.shpartner").apply { writeBytes(bytes) }
                                    val shared = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
                                    context.startActivity(
                                        Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, shared)
                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                            t("فرستادن برای پارتنر"),
                                        ),
                                    )
                                    null
                                }
                            }
                        } catch (e: BackupCrypto.WrongPassword) {
                            t("رمز اشتباهه.")
                        } catch (e: Exception) {
                            t("خطا: ") + (e.message ?: t("نامشخص"))
                        }
                    }
                }) { Text(t("باشه")) }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(t("لغو")) } },
        )
    }
}
