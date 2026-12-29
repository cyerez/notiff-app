package com.rez.notif.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rez.notif.classify.AccountInfo
import com.rez.notif.classify.Banks
import com.rez.notif.classify.Ledger
import com.rez.notif.data.AccountInfoStore
import com.rez.notif.data.BankNames
import com.rez.notif.i18n.I18n
import com.rez.notif.i18n.t
import com.rez.notif.ui.components.BankBadge
import com.rez.notif.ui.components.bankLogo
import com.rez.notif.ui.components.extrude
import com.rez.notif.ui.components.pressable
import com.rez.notif.ui.components.softShadow
import com.rez.notif.ui.theme.LocalGlass
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.components.shortTime

private fun mixC(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f, green = a.green + (b.green - a.green) * f, blue = a.blue + (b.blue - a.blue) * f, alpha = 1f,
)

/**
 * A bank account as a full bank card in the deck (same size as the main card): the bank's colors, its logo as a big
 * watermark, the balance, the card number (middle hidden), account number and holder, and the last money movement.
 * Tap: the card details page (edit and copy).
 */
@Composable
fun AccountCard(b: Ledger.Balance, last: Ledger.Entry?, guess: AccountInfo?, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    if (open) AccountSheet(b.account, guess) { open = false }
    val saved = AccountInfoStore.all[b.account]
    val info = merged(saved, guess)
    val shown = Banks.shown(b.account, BankNames.map, I18n.isFa, BankNames.auto)
    val bank = shown.bank ?: AccountInfo.bankId(info)?.let { Banks.byId(it) }
    val base = bank?.let { Color(it.color) } ?: Color(0xFF4A5A8A)
    val credit = Banks.isCredit(b.account)
    val fresh = Ledger.isFresh(b, System.currentTimeMillis())
    val logo = bank?.let { bankLogo(it.id) }
    val shape = RoundedCornerShape(30.dp)
    val g = LocalGlass.current
    val d = if (g.animations) 1f else 0.7f
    Box(
        modifier.fillMaxSize()
            .softShadow(shape, Color.Black.copy(alpha = if (g.isDark) 0.5f else 0.22f), blur = 18.dp, offsetY = 9.dp)
            .extrude(shape, mixC(base, Color.Black, 0.62f), (6f * d).dp, mixC(base, Color.Black, 0.70f), (11f * d).dp, spread = 3.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(mixC(base, Color.White, 0.22f), base, mixC(base, Color(0xFF0B1230), 0.55f))))
            .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.32f), Color.Transparent), center = Offset(90f, 40f), radius = 640f))
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.12f), 0.3f to Color.Transparent, 0.82f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.22f)))
            .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.70f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.30f))), shape)
            .pressable(onClick = { open = true }),
    ) {
        if (logo != null) Image(
            painterResource(logo), null,
            Modifier.align(Alignment.BottomEnd).offset(x = (-24).dp, y = 34.dp).size(190.dp).rotate(-14f).alpha(0.18f),
            colorFilter = ColorFilter.tint(Color.White),
        ) else Text(
            (bank?.let { if (I18n.isFa) it.fa else it.en } ?: shown.name).take(1), color = Color.White.copy(alpha = 0.13f),
            fontSize = 190.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-20).dp, y = 50.dp),
        )
        Box(Modifier.align(Alignment.TopEnd).offset(x = (-40).dp, y = (-70).dp).size(180.dp).border(22.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(90.dp)))

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BankBadge(b.account, 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(shown.name, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (info.holder.isNotBlank()) Text(info.holder, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                val tag = when { credit -> t("اعتبار"); !fresh -> t("قدیمی"); else -> null }
                if (tag != null) Text(
                    tag, color = Color.White, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(if (credit) t("اعتبار باقی‌مونده") else t("موجودی"), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
            Text(shortToman(b.rial), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, maxLines = 1)
            if (credit || !fresh) Text(t("تو جمع نیست"), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            // Card number (middle hidden) like on a real card; else the account number.
            val number = when {
                info.card.isNotBlank() -> AccountInfo.maskCard(info.card)
                info.accountNo.isNotBlank() -> info.accountNo
                else -> shown.last4?.let { "•••• •••• •••• $it" } ?: ""
            }
            if (number.isNotBlank()) Text(
                fa(number), color = Color.White, style = MaterialTheme.typography.titleMedium, letterSpacing = 2.sp, maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    if (info.isEmpty) t("بزن، مشخصات کارت رو بنویس") else shortTime(b.time),
                    color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                if (last != null) {
                    val inn = last.inn > 0 && last.out == 0L
                    Text(
                        (if (inn) "+" else "−") + shortToman(if (inn) last.inn else last.out) + "  ·  " + shortTime(last.time),
                        color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Saved details win; empty fields are filled with what the SMS tell. */
private fun merged(saved: AccountInfo?, guess: AccountInfo?): AccountInfo {
    val s = saved ?: AccountInfo()
    val g = guess ?: return s
    return s.copy(card = s.card.ifBlank { g.card }, accountNo = s.accountNo.ifBlank { g.accountNo })
}

/** The card details page: name, holder, card number, account number, Sheba, note. Each can be copied; all can be edited. */
@Composable
fun AccountSheet(account: String, guess: AccountInfo?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sender = Banks.split(account).first
    val saved = AccountInfoStore.all[account]
    val start = merged(saved, guess)
    var name by remember { mutableStateOf(BankNames.map[sender] ?: BankNames.map[account] ?: "") }
    var holder by remember { mutableStateOf(start.holder) }
    var card by remember { mutableStateOf(start.card) }
    var accountNo by remember { mutableStateOf(start.accountNo) }
    var sheba by remember { mutableStateOf(start.sheba) }
    var note by remember { mutableStateOf(start.note) }
    val fromSms = saved == null && guess != null && !guess.isEmpty
    val draft = AccountInfo(holder.trim(), card.trim(), accountNo.trim(), sheba.trim(), note.trim())
    val detected = AccountInfo.bankId(draft)?.let { Banks.byId(it) }

    fun copy(label: String, value: String) {
        context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
        android.widget.Toast.makeText(context, label + t(" کپی شد"), android.widget.Toast.LENGTH_SHORT).show()
    }

    @Composable
    fun field(value: String, onChange: (String) -> Unit, label: String, copyValue: String, number: Boolean = false, hint: String? = null, ok: Boolean? = null) {
        OutlinedTextField(
            value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            supportingText = when {
                ok == false -> ({ Text(t("درست به نظر نمیاد"), color = Color(0xFFE0604E)) })
                ok == true -> ({ Text(t("درسته ✓") + (hint?.let { "  ·  $it" } ?: "")) })
                hint != null -> ({ Text(hint) })
                else -> null
            },
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            trailingIcon = if (copyValue.isNotBlank()) ({ IconButton(onClick = { copy(label, copyValue) }) { Icon(Icons.Outlined.ContentCopy, t("کپی")) } }) else null,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("مشخصات کارت و حساب")) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (fromSms) Text(t("بعضی‌ها از روی پیامک‌ها پر شدن؛ اگه درست نیستن عوضشون کن."), style = MaterialTheme.typography.bodySmall)
                field(name, { name = it.take(30) }, t("اسم این حساب"), "", hint = t("مثلاً «ملت حقوق»"))
                field(holder, { holder = it.take(40) }, t("صاحب حساب"), holder)
                field(
                    card, { card = it.filter { c -> c.isDigit() || c == '*' || c == ' ' }.take(24) }, t("شماره کارت"),
                    AccountInfo.digits(card), number = true,
                    ok = if (AccountInfo.digits(card).length == 16) AccountInfo.cardValid(card) else null,
                    hint = detected?.let { t("بانک ") + if (I18n.isFa) it.fa else it.en },
                )
                field(accountNo, { accountNo = it.take(30) }, t("شماره حساب"), accountNo, number = true)
                field(
                    sheba, { sheba = it.take(34) }, t("شماره شبا"), AccountInfo.formatSheba(sheba).replace(" ", ""),
                    ok = if (sheba.isNotBlank()) AccountInfo.shebaValid(sheba) else null,
                )
                field(note, { note = it.take(80) }, t("یادداشت"), "")
                Text(t("این‌ها فقط روی همین گوشی و قفل‌شده نگه داشته میشن."), style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AccountInfoStore.save(context, account, draft)
                // A card or Sheba tells the bank: use it as the name when the account has none.
                val n = name.trim().ifBlank { if (Banks.shown(account, BankNames.map, auto = BankNames.auto).bank == null) detected?.fa.orEmpty() else "" }
                BankNames.set(context, sender, n)
                onDismiss()
            }) { Text(t("ذخیره")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("بی‌خیال")) } },
    )
}
