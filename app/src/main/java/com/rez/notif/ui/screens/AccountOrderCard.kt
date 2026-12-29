package com.rez.notif.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rez.notif.NotifApp
import com.rez.notif.classify.Banks
import com.rez.notif.classify.Ledger
import com.rez.notif.data.BankNames
import com.rez.notif.i18n.I18n
import com.rez.notif.i18n.t
import com.rez.notif.ui.components.BankBadge
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassChip
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.rememberLoaded
import com.rez.notif.ui.theme.LocalGlass

/**
 * The user's own order for the bank cards (like sorting the cards in a wallet): move a card up or down and the
 * home screen's card deck follows. New accounts that are not in the saved order show up at the end.
 */
@Composable
fun AccountOrderCard() {
    val g = LocalGlass.current
    val context = LocalContext.current
    val repo = remember { NotifApp.repo(context) }
    val s by repo.prefs.state.collectAsState()
    val v by rememberLoaded(repo) { repo.home() }
    val balances = v?.balances.orEmpty()
    // Same order as the home screen: the saved order first, then any new accounts.
    val current = Ledger.ordered(balances, s.accountOrder).map { it.account }
    val balanceOf = balances.associateBy { it.account }
    fun move(account: String, by: Int) {
        val i = current.indexOf(account)
        val j = i + by
        if (i < 0 || j !in current.indices) return
        val next = current.toMutableList().apply { add(j, removeAt(i)) }
        repo.prefs.update { it.copy(accountOrder = next) }
    }
    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(t("ترتیب کارت‌های بانکی"), style = MaterialTheme.typography.titleSmall, color = g.text)
        Text(
            t("همون ترتیبی که اینجا می‌چینی، توی صفحه اصلی و کارت‌های بانکی هم دیده میشه. کارت جدید خودش میاد آخر."),
            style = MaterialTheme.typography.bodySmall, color = g.textDim, modifier = Modifier.padding(top = 4.dp),
        )
        if (v != null && balances.isEmpty()) {
            Text(
                t("هنوز کارت یا حسابی از پیامک‌های بانک پیدا نشده."),
                style = MaterialTheme.typography.bodySmall, color = g.textDim, modifier = Modifier.padding(top = 10.dp),
            )
        }
        current.forEachIndexed { i, account ->
            val b = balanceOf[account]
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(fa(i + 1), style = MaterialTheme.typography.labelMedium, color = g.textDim, modifier = Modifier.width(20.dp))
                BankBadge(account, 28.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        Banks.shown(account, BankNames.map, I18n.isFa, BankNames.auto).name,
                        style = MaterialTheme.typography.titleSmall, color = g.text, maxLines = 1,
                    )
                    if (b != null) Text(shortToman(b.rial), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                }
                if (i > 0) GlassChip(t("بالا"), false, { move(account, -1) })
                if (i < current.lastIndex) {
                    Spacer(Modifier.width(4.dp))
                    GlassChip(t("پایین"), false, { move(account, 1) })
                }
            }
        }
        if (s.accountOrder.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            GlassChip(t("برگردون به ترتیب پیش‌فرض"), false, { repo.prefs.update { it.copy(accountOrder = emptyList()) } })
        }
    }
}
