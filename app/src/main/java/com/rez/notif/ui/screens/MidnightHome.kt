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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rez.notif.R
import com.rez.notif.classify.Banks
import com.rez.notif.classify.Jokes
import com.rez.notif.classify.Ledger
import com.rez.notif.data.BankNames
import com.rez.notif.data.Repository
import com.rez.notif.i18n.t
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.Screen
import com.rez.notif.ui.components.BankBadge
import com.rez.notif.ui.components.subhead
import com.rez.notif.ui.components.BankNameDialog
import com.rez.notif.ui.components.softShadow
import com.rez.notif.ui.components.extrude
import com.rez.notif.ui.components.pressable
import com.rez.notif.ui.components.raised
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.components.shortTime
import com.rez.notif.ui.theme.Lalezar
import com.rez.notif.ui.theme.LocalGlass
import com.rez.notif.ui.theme.soft

/*
 * The home of the "آبی شب (آزمایشی)" test style: a blue balance card at the top, bank cards that look like
 * bank cards, and round quick actions. The rest of the home is shared with the other styles.
 */


/** Top of the home: the cow and the name, the guide ("!") and the settings gear next to them, and the support coin opposite. */
@Composable
fun HomeTopRow(onSettings: (() -> Unit)? = null) {
    val g = LocalGlass.current
    // Hidden place: 7 quick taps on the cow logo open the secret Pro-code dialog.
    var showSecret by remember { mutableStateOf(false) }
    val taps = remember { com.rez.notif.classify.Pro.TapCounter(7, 3000L) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        // The cow sits on a small raised glass coin, the app's "logo keycap".
        Box(
            Modifier.size(40.dp)
                .then(if (g.depth > 0f) Modifier.raised(CircleShape, g.raiseTop, g.raiseBottom, g.raiseSide, depth = 3.dp) else Modifier.clip(CircleShape).background(g.accent))
                .clickable(androidx.compose.foundation.interaction.MutableInteractionSource(), indication = null) {
                    if (taps.tap(System.currentTimeMillis())) showSecret = true
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.cow_cut), null, Modifier.size(26.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(t("شاخ گاو"), color = g.text, fontFamily = Lalezar, fontSize = 22.sp)
        Spacer(Modifier.weight(1f))
        com.rez.notif.ui.components.HelpButton(t("شاخ گاو"))
        if (onSettings != null) {
            Spacer(Modifier.width(2.dp))
            com.rez.notif.ui.components.IconBubble(androidx.compose.material.icons.Icons.Rounded.Settings, onSettings)
        }
        Spacer(Modifier.width(4.dp))
        // Top-left (opposite the cow): support the app.
        DonateCoin()
    }
    if (showSecret) SecretProDialog { showSecret = false }
}

@Composable
fun MidnightHeader(v: Repository.HomeView?, jokes: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        HomeTopRow()
        HeroCard(v, jokes, Modifier.padding(horizontal = 16.dp))
    }
}

/** The main card: total of all accounts, what is left per day, and the joke. Fills [modifier]'s size in the deck. */
@Composable
fun HeroCard(v: Repository.HomeView?, jokes: Boolean, modifier: Modifier = Modifier) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(28.dp)
    val top = g.raiseTop
    val bottom = g.raiseBottom
    Column(
        modifier.fillMaxWidth()
            .softShadow(shape, Color.Black.copy(alpha = if (g.isDark) 0.5f else 0.22f), blur = 18.dp, offsetY = 9.dp)
            .extrude(shape, g.raiseSide, 7.dp, g.raiseSide, 12.dp, spread = 3.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(top, lerpTo(top, bottom, 0.55f), bottom)))
            // A soft light from the top-left: the "thickness" of the card.
            .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f), Color.Transparent), center = Offset(90f, 20f), radius = 700f))
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.14f), 0.3f to Color.Transparent, 0.82f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.20f)))
            .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.70f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.28f))), shape)
            .padding(vertical = 14.dp, horizontal = 18.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A tiny raised chip, like the card's glass badge.
            Box(
                Modifier.size(30.dp).raised(RoundedCornerShape(10.dp), Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f), g.raiseSide.copy(alpha = 0.7f), depth = 2.dp, rim = Color.White.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.material.icons.Icons.Rounded.AccountBalance, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(8.dp))
            Text(t("موجودی همه‌ی حساب‌ها"), style = MaterialTheme.typography.subhead(), color = Color.White.copy(alpha = 0.84f))
        }
        Spacer(Modifier.height(4.dp))
        if (v == null) { Spacer(Modifier.height(60.dp)); return@Column }
        // The currency is part of the same line, so it never wraps letter by letter next to a long amount.
        RollingToman(v.total, Color.White, suffix = t("تومان"), fontSize = 38.sp)
        v.left?.let { l ->
            Spacer(Modifier.height(2.dp))
            Text(
                if (l.perDay > 0) t("تا آخر ماه روزی ") + shortToman(l.perDay * 10) + t(" می‌تونی خرج کنی")
                else t("این ماه از برنامه‌ت بیشتر خرج شده"),
                style = MaterialTheme.typography.subhead(), color = Color.White.copy(alpha = 0.88f),
            )
        }
        JokePill(v, jokes, onBlue = true)
    }
}

/** A bank card: the bank's color as a glossy gradient, its logo, the balance and the last 4 digits. */
@Composable
fun MidnightBankCard(b: Ledger.Balance) {
    var naming by remember { mutableStateOf(false) }
    if (naming) BankNameDialog(b.account) { naming = false }
    val shown = Banks.shown(b.account, BankNames.map, auto = BankNames.auto)
    val base = shown.bank?.let { Color(it.color) } ?: Color(0xFF3A4A7A)
    val fresh = Ledger.isFresh(b, System.currentTimeMillis())
    Column(
        Modifier.padding(vertical = 10.dp).width(210.dp).height(128.dp).alpha(if (fresh) 1f else 0.5f)
            .softShadow(RoundedCornerShape(22.dp), Color(0xFF02061A).copy(alpha = 0.7f), blur = 18.dp, offsetY = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(base.copy(alpha = 0.95f), lerpTo(base, Color(0xFF0B1230), 0.55f))))
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent, Color.Transparent)))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.2f))), RoundedCornerShape(22.dp))
            .clickable { naming = true }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BankBadge(b.account, 30.dp)
            Spacer(Modifier.weight(1f))
            Text(shortTime(b.time), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
        }
        Spacer(Modifier.weight(1f))
        Text(shortToman(b.rial), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            if (Banks.isCredit(b.account)) shown.name + t("  ·  تو جمع نیست")
            else if (!fresh) t("قدیمی؛ تو جمع نیست") else shown.name + (shown.last4?.let { "   •••• " + fa(it) } ?: ""),
            style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1,
        )
    }
}

private fun lerpTo(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f, green = a.green + (b.green - a.green) * f, blue = a.blue + (b.blue - a.blue) * f, alpha = 1f,
)

/** Round quick buttons, like a bank app's "card control". */
@Composable
fun MidnightActions(nav: Navigator) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        QuickAction(androidx.compose.material.icons.Icons.Outlined.CalendarMonth, t("تقویم")) { nav.go(Screen.Calendar()) }
        QuickAction(androidx.compose.material.icons.Icons.Outlined.AccountBalance, t("قسط و قبض")) { nav.go(Screen.Money) }
        QuickAction(androidx.compose.material.icons.Icons.Outlined.Groups, t("دنگ")) { nav.go(Screen.Dong) }
        QuickAction(androidx.compose.material.icons.Icons.Outlined.DocumentScanner, t("متن از عکس")) { nav.go(Screen.Ocr()) }
    }
}

/** Minimal: a raised 3D glass disc with a thin icon in the theme color. */
@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    val shape = CircleShape
    val three = g.depth > 0f && g.animations
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp).pressable(onClick).padding(vertical = 4.dp)) {
        Box(
            Modifier.size(50.dp)
                .then(
                    if (three) Modifier.raised(shape, g.soft(g.accent).copy(alpha = if (g.isDark) 0.42f else 0.30f), g.soft(g.accent).copy(alpha = if (g.isDark) 0.20f else 0.16f), g.raiseSide.copy(alpha = if (g.isDark) 0.85f else 0.55f), depth = 3.dp, rim = Color.White.copy(alpha = 0.55f))
                    else Modifier.clip(shape).background(g.accent.copy(alpha = 0.10f)).border(1.dp, g.accent.copy(alpha = 0.35f), shape)
                ),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (g.isDark) Color.White else g.accent, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = g.textDim, maxLines = 1)
    }
}
