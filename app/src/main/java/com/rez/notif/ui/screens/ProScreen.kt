package com.rez.notif.ui.screens

import android.accounts.AccountManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rez.notif.R
import com.rez.notif.classify.Pro
import com.rez.notif.data.ProStore
import com.rez.notif.i18n.t
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassTopBar
import com.rez.notif.ui.components.SectionTitle
import com.rez.notif.ui.theme.Lalezar
import com.rez.notif.ui.theme.LocalGlass

/** Where to send the Google email and the payment receipt (an email address or a Telegram id). Empty: not shown. */
const val PRO_CONTACT = "info@liyosa.com"

/**
 * "شاخ گاو حرفه‌ای": what Pro gives, and the three steps to unlock it:
 * 1) support (card number), 2) pick your Google account, 3) paste the code sent to that email.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProScreen(nav: Navigator) {
    val g = LocalGlass.current
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    val pickAccount = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.let { ProStore.setEmail(context, it) }
    }

    Column(Modifier.imePadding()) {
        GlassTopBar(title = t("شاخ گاو حرفه‌ای"), subtitle = if (ProStore.isPro) t("فعاله، ممنون از حمایتت!") else t("با حمایت از اپ باز میشه"), onBack = nav::back)
        LazyColumn(contentPadding = PaddingValues(bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFFF2A93B), Color(0xFFE0604E))), RoundedCornerShape(26.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(painterResource(R.drawable.cow_cut), null, Modifier.size(72.dp))
                    Text(t("شاخ گاو حرفه‌ای"), fontFamily = Lalezar, fontSize = 28.sp, color = Color.White)
                    Text(
                        if (ProStore.isPro) t("همه‌ی امکانات حرفه‌ای برات بازه 🎉") else t("از ۱,۰۰۰ تومن تا چند میلیون؛ هر چقدر دلت خواست."),
                        style = MaterialTheme.typography.bodyMedium, color = Color.White,
                    )
                }
            }
            item { SectionTitle(t("چی بهت میده؟")) }
            item {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), contentPadding = 12.dp) {
                    Pro.Feature.entries.forEach { f ->
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(30.dp).background(if (f.ready) g.accent else g.textDim.copy(alpha = 0.3f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text(if (ProStore.isPro && f.ready) "✓" else if (f.ready) "★" else "…", color = Color.White, fontWeight = FontWeight.Bold) }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t(f.title), style = MaterialTheme.typography.titleSmall, color = g.text)
                                Text(t(f.hint) + if (f.ready) "" else t("  ·  به‌زودی"), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                            }
                        }
                    }
                }
            }
            if (!ProStore.isPro) {
                item { SectionTitle(t("چطور باز میشه؟")) }
                item {
                    GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), contentPadding = 14.dp) {
                        Step(1, t("حمایت کن"), t("هر مبلغی از ۱,۰۰۰ تومن به این کارت (سامان):"))
                        Text(
                            com.rez.notif.ui.components.fa(DONATE_CARD.chunked(4).joinToString("-")),
                            style = MaterialTheme.typography.titleMedium, color = g.text, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 40.dp, top = 4.dp),
                        )
                        FlowRow(Modifier.padding(start = 40.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(t("کپی شماره کارت"), primary = false, onClick = {
                                context.getSystemService(android.content.ClipboardManager::class.java)
                                    ?.setPrimaryClip(android.content.ClipData.newPlainText("card", DONATE_CARD))
                                android.widget.Toast.makeText(context, t("شماره کارت کپی شد"), android.widget.Toast.LENGTH_SHORT).show()
                            })
                        }
                        Spacer(Modifier.height(14.dp))
                        Step(2, t("حساب گوگلت رو انتخاب کن"), t("کد برای همین ایمیل ساخته میشه. رمز گوگل لازم نیست."))
                        Row(Modifier.padding(start = 40.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (ProStore.email.isNotBlank()) {
                                Text(ProStore.email, style = MaterialTheme.typography.bodyMedium, color = g.accent, modifier = Modifier.weight(1f))
                            }
                            GlassButton(if (ProStore.email.isBlank()) t("انتخاب حساب گوگل") else t("عوض کردن"), primary = ProStore.email.isBlank(), onClick = {
                                runCatching {
                                    pickAccount.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null))
                                }
                            })
                        }
                        Spacer(Modifier.height(14.dp))
                        Step(3, t("رسید و ایمیلت رو بفرست"), if (PRO_CONTACT.isBlank()) t("رسید پرداخت و ایمیل گوگلت رو برای سازنده بفرست؛ کد بازگشایی به همون ایمیل میاد.") else t("رسید پرداخت و ایمیل گوگلت رو بفرست به: ") + PRO_CONTACT)
                        if (ProStore.email.isNotBlank()) GlassButton(t("فرستادن درخواست"), primary = false, modifier = Modifier.padding(start = 40.dp, top = 6.dp), onClick = {
                            val text = t("سلام! برای «شاخ گاو حرفه‌ای» حمایت کردم. رسید پیوسته‌ست.") + "\n" + t("ایمیل گوگل: ") + ProStore.email
                            runCatching {
                                // An email to the maker, ready to send (the receipt photo can be attached in the mail app).
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + PRO_CONTACT))
                                        .putExtra(android.content.Intent.EXTRA_SUBJECT, t("درخواست شاخ گاو حرفه‌ای"))
                                        .putExtra(android.content.Intent.EXTRA_TEXT, text),
                                )
                            }
                        })
                        Spacer(Modifier.height(14.dp))
                        Step(4, t("کد رو اینجا بذار"), t("کدی که به ایمیلت اومده رو کپی کن و اینجا بچسبون."))
                        OutlinedTextField(
                            code, { code = it; msg = null }, modifier = Modifier.padding(start = 40.dp, top = 6.dp).fillMaxWidth(),
                            label = { Text(t("کد بازگشایی")) }, minLines = 2,
                        )
                        GlassButton(t("باز کردن حرفه‌ای"), modifier = Modifier.padding(start = 40.dp, top = 8.dp), onClick = {
                            msg = when {
                                ProStore.email.isBlank() -> t("اول حساب گوگلت رو انتخاب کن.")
                                ProStore.unlock(context, code) -> t("باز شد! ممنون از حمایتت 🎉")
                                else -> t("این کد با این ایمیل جور نیست.")
                            }
                        })
                        msg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (ProStore.isPro) g.moneyIn else g.moneyOut, modifier = Modifier.padding(start = 40.dp, top = 6.dp)) }
                    }
                }
            } else item {
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Text(t("حساب: ") + ProStore.email, style = MaterialTheme.typography.bodyMedium, color = g.text)
                }
            }
        }
    }
}

/**
 * The hidden place: a small dialog for a secret code ("GAU-XXXX-XXXX-XXXX-XXXX"). Opened by tapping the cow logo on
 * the home page 7 times quickly (or the version line in Settings). Codes are checked offline against their SHA-256;
 * a valid one turns Pro on for this phone.
 */
@Composable
fun SecretProDialog(onDismiss: () -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("کد ویژه")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("کد ویژه‌ی «شاخ گاو حرفه‌ای» رو اینجا بچسبون."), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                OutlinedTextField(
                    code, { code = it.take(60); msg = null }, label = { Text(t("کد ویژه")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                msg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (ok) g.moneyIn else g.moneyOut) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = code.isNotBlank(), onClick = {
                val id = ProStore.enterSecret(context, code)
                if (id != null) {
                    ok = true
                    msg = t("باز شد! شاخ گاو حرفه‌ای فعاله 🎉") + "  ·  " + id
                } else {
                    ok = false
                    msg = t("این کد ویژه درست نیست.")
                }
            }) { Text(t("فعال کردن")) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("بستن")) } },
    )
}

@Composable
private fun Step(n: Int, title: String, hint: String) {
    val g = LocalGlass.current
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(30.dp).background(g.accent2, CircleShape), contentAlignment = Alignment.Center) {
            Text(com.rez.notif.ui.components.fa(n.toString()), color = Color(0xFF2D2236), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = g.text)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = g.textDim)
        }
    }
}
