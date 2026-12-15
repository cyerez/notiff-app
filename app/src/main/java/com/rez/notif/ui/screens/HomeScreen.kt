package com.rez.notif.ui.screens

import com.rez.notif.ui.components.styledShape
import com.rez.notif.ui.components.softShadow
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rez.notif.classify.Category
import com.rez.notif.i18n.t
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.Screen
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassTopBar
import com.rez.notif.ui.components.NeonIcon
import com.rez.notif.ui.components.ValuableColor
import com.rez.notif.ui.components.VipColor
import com.rez.notif.ui.components.pressable
import com.rez.notif.ui.components.tint
import com.rez.notif.ui.theme.LocalGlass

/** The tabs at the bottom: the money manager — home, transactions, calendar, tools and settings. */
enum class HomeTab(val label: String, val icon: ImageVector) {
    /** "شاخ گاو" home: total balance, bank cards, what was this, next 7 days, today. */
    MONEY("خانه", Icons.Rounded.Home),
    /** The ledger: every spending and income with categories. */
    LEDGER("تراکنش‌ها", Icons.Rounded.AccountBalance),
    /** Persian calendar: installments, cheques, trips, reminders. */
    CALENDAR("تقویم", Icons.Rounded.CalendarMonth),
    /** All the tools: commitments, budget, dong, wallet, OCR... */
    APPS("برنامه‌ها", Icons.Rounded.Apps),
    SETTINGS("تنظیمات", Icons.Rounded.Settings),
}

/** The tabs shown at the bottom. */
private val tabs = listOf(HomeTab.MONEY, HomeTab.LEDGER, HomeTab.CALENDAR, HomeTab.APPS, HomeTab.SETTINGS)

/** Stays on the same tab when coming back from another screen. */
private val currentTab = mutableStateOf(HomeTab.MONEY)

@Composable
fun HomeScreen(nav: Navigator) {
    var tab by currentTab
    val first = tabs.first()
    if (tab !in tabs) tab = first

    // Back from another tab goes to the first tab.
    BackHandler(enabled = tab != first) { tab = first }
    val calm = calmMotion()
    Box(Modifier.fillMaxSize()) {
        // Tabs slide a little toward where the tapped tab is (right to left), with a fade; none when motion is calm.
        androidx.compose.animation.AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (calm) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else {
                    val forward = tabs.indexOf(targetState) > tabs.indexOf(initialState)
                    val dir = if (forward) -1 else 1
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240)) +
                        androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(240)) { dir * it / 10 }) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140))
                }
            },
            label = "tabs",
            modifier = Modifier.fillMaxSize(),
        ) { tb ->
            when (tb) {
                HomeTab.MONEY -> MoneyHomeScreen(nav)
                HomeTab.LEDGER -> LedgerScreen(nav, embedded = true)
                HomeTab.CALENDAR -> CalendarScreen(nav, embedded = true)
                HomeTab.APPS -> AppsTab(nav)
                HomeTab.SETTINGS -> SettingsScreen(nav, embedded = true)
            }
        }
        BottomTabs(
            tabs = tabs,
            current = tab,
            onPick = { tab = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

// ---------- all tools ----------

private data class Tool(val label: String, val hint: String, val icon: ImageVector, val color: androidx.compose.ui.graphics.Color?, val go: Screen)

@Composable
private fun AppsTab(nav: Navigator) {
    val tools = listOf(
        Tool("دفتر حساب", "همه خرج‌ها با دسته", Icons.Rounded.AccountBalance, Category.BANK.tint, Screen.Ledger),
        Tool("طلب، بدهی، چک و قلک", "تعهدها و پس‌انداز", Icons.Rounded.Savings, VipColor, Screen.Commitments),
        Tool("قسط و قبض", "خلاصه بانک، قسط و قبض", Icons.Rounded.AccountBalance, Category.BANK.tint, Screen.Money),
        Tool("دخل و خرج", "درآمد و خرج ماه", Icons.Rounded.AccountBalanceWallet, Category.PERSONAL.tint, Screen.Budget),
        Tool("تقویم", "قسط، سفر و یادآور", Icons.Rounded.CalendarMonth, Category.SERVICES.tint, Screen.Calendar()),
        Tool("حساب دنگ", "سفر و دورهمی", Icons.Rounded.Groups, Category.SOCIAL.tint, Screen.Dong),
        Tool("اشتراک با پارتنر", "حرفه‌ای", Icons.Rounded.Favorite, androidx.compose.ui.graphics.Color(0xFFE57BB8), Screen.Partner),
        Tool("کیف پسورد", "رمزها با اثر انگشت", Icons.Rounded.Key, ValuableColor, Screen.Wallet),
        Tool("متن از عکس", "بدون اینترنت", Icons.Rounded.DocumentScanner, Category.OTP.tint, Screen.Ocr()),
        Tool("پشتیبان رمزدار", "ذخیره و بازگردانی", Icons.Rounded.Lock, null, Screen.Backup),
    ).filter { it.go != Screen.Ledger }
    val g = LocalGlass.current
    Column {
        GlassTopBar(title = t("برنامه‌ها"))
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 130.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tools.size) { i ->
                val tool = tools[i]
                GlassCard(Modifier.fillMaxWidth().height(112.dp), onClick = { nav.go(tool.go) }, contentPadding = 12.dp) {
                    NeonIcon(tool.icon, tool.color ?: g.accent, size = 38.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(t(tool.label), style = MaterialTheme.typography.titleSmall, color = g.text, maxLines = 1)
                    Text(t(tool.hint), style = MaterialTheme.typography.labelSmall, color = g.textDim, maxLines = 1)
                }
            }
        }
    }
}

// ---------- bottom bar ----------

private fun outlined(tb: HomeTab): androidx.compose.ui.graphics.vector.ImageVector = when (tb) {
    HomeTab.MONEY -> androidx.compose.material.icons.Icons.Outlined.Home
    HomeTab.LEDGER -> androidx.compose.material.icons.Icons.Outlined.AccountBalance
    HomeTab.CALENDAR -> androidx.compose.material.icons.Icons.Outlined.CalendarMonth
    HomeTab.APPS -> androidx.compose.material.icons.Icons.Outlined.Apps
    HomeTab.SETTINGS -> androidx.compose.material.icons.Icons.Outlined.Settings
}

@Composable
private fun BottomTabs(tabs: List<HomeTab>, current: HomeTab, onPick: (HomeTab) -> Unit, modifier: Modifier) {
    val g = LocalGlass.current
    // Solid, not glass: list rows scroll behind it and must not show through.
    val barShape = styledShape(RoundedCornerShape(28.dp))
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .softShadow(barShape, g.shadow.copy(alpha = 0.35f), 14.dp)
            .background(MaterialTheme.colorScheme.surface, barShape)
            .border(1.dp, g.edge.copy(alpha = if (g.isDark) 0.5f else 0.9f), barShape)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        // Minimal: thin outlined icons; the current tab gets a soft pill and its name.
        tabs.forEach { tb ->
            val on = tb == current
            Column(
                Modifier.weight(1f).pressable({ onPick(tb) }).padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .background(if (on) g.accent.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Icon(if (on) tb.icon else outlined(tb), null, tint = if (on) g.accent else g.textDim, modifier = Modifier.size(22.dp))
                }
                Text(
                    t(tb.label),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (on) g.accent else g.textDim,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
