package com.rez.notif.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rez.notif.classify.Banks
import com.rez.notif.classify.Ledger
import com.rez.notif.data.BankNames
import com.rez.notif.i18n.I18n
import com.rez.notif.i18n.t
import com.rez.notif.ui.components.BankBadge
import com.rez.notif.ui.components.BankNameDialog
import com.rez.notif.ui.components.bankLogo
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.components.shortTime
import com.rez.notif.ui.components.softShadow

/** Moves the content up by [by] and gives that height back, so it can slide under what is above it. */
fun Modifier.pullUp(by: Dp): Modifier = layout { m, c ->
    val p = m.measure(c)
    val d = by.roundToPx()
    layout(p.width, (p.height - d).coerceAtLeast(0)) { p.place(0, -d) }
}

private fun mix(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f, green = a.green + (b.green - a.green) * f, blue = a.blue + (b.blue - a.blue) * f, alpha = 1f,
)

/** The row of bank cards. [topSpace]: empty room at the top of each card (it sits under the main card). */
@Composable
fun BankCardsRow(v: com.rez.notif.data.Repository.HomeView, modifier: Modifier = Modifier, topSpace: Dp = 0.dp) {
    val g = com.rez.notif.ui.theme.LocalGlass.current
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val width = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 56).dp
    Column(modifier) {
        LazyRow(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(v.balances, key = { it.account }) { b -> WalletCard(b, v.lastTx[b.account], topSpace, width) }
        }
        // Which card is in view.
        if (v.balances.size > 1) Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // The card nearest the middle of the row is the one in view.
            val at by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf {
                val info = state.layoutInfo
                val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
                info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - mid) }?.index ?: 0
            } }
            v.balances.indices.forEach { i ->
                Box(
                    Modifier.height(6.dp).width(if (i == at) 18.dp else 6.dp)
                        .background(if (i == at) g.accent else g.textDim.copy(alpha = 0.35f), RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

/**
 * One bank account as a bank card: the bank's colors with a soft shine, its logo as a big watermark,
 * the balance, the last 4 digits, and the account's last money movement. Tap to name the account.
 */
@Composable
fun WalletCard(b: Ledger.Balance, last: Ledger.Entry?, topSpace: Dp = 0.dp, width: Dp = 276.dp) {
    var naming by remember { mutableStateOf(false) }
    if (naming) BankNameDialog(b.account) { naming = false }
    val shown = Banks.shown(b.account, BankNames.map, I18n.isFa, BankNames.auto)
    val base = shown.bank?.let { Color(it.color) } ?: Color(0xFF4A5A8A)
    val credit = Banks.isCredit(b.account)
    val fresh = Ledger.isFresh(b, System.currentTimeMillis())
    val logo = shown.bank?.let { bankLogo(it.id) }
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.padding(vertical = 10.dp).width(width).height(172.dp + topSpace)
            .alpha(if (fresh || credit) 1f else 0.6f)
            .softShadow(shape, mix(base, Color.Black, 0.4f).copy(alpha = 0.55f), blur = 18.dp, offsetY = 8.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(mix(base, Color.White, 0.18f), base, mix(base, Color(0xFF0B1230), 0.55f))))
            .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), center = Offset(80f, 40f), radius = 520f))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.22f))), shape)
            .clickable { naming = true },
    ) {
        // The bank's symbol, big and see-through, half out of the card.
        if (logo != null) Image(
            painterResource(logo), null,
            Modifier.align(Alignment.BottomEnd).offset(x = (-26).dp, y = 30.dp).size(150.dp).rotate(-14f).alpha(0.2f),
            colorFilter = ColorFilter.tint(Color.White),
        ) else Text(
            (shown.bank?.let { if (I18n.isFa) it.fa else it.en } ?: shown.name).take(1), color = Color.White.copy(alpha = 0.14f), fontSize = 150.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-20).dp, y = 40.dp),
        )
        // Two soft rings, like on real cards.
        Box(Modifier.align(Alignment.TopEnd).offset(x = (-30).dp, y = (-50).dp).size(140.dp).border(18.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(70.dp)))

        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp + topSpace, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BankBadge(b.account, 30.dp)
                Spacer(Modifier.width(8.dp))
                Text(shown.name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                val tag = when { credit -> t("اعتبار"); !fresh -> t("قدیمی"); else -> null }
                if (tag != null) Text(
                    tag, color = Color.White, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(if (credit) t("اعتبار باقی‌مونده") else t("موجودی"), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
            Text(shortToman(b.rial), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    shown.last4?.let { "••••  " + fa(it) } ?: shortTime(b.time),
                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp,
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
            if (credit || !fresh) Text(
                t("تو جمع نیست"), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
