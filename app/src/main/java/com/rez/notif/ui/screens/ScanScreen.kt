package com.rez.notif.ui.screens

import com.rez.notif.i18n.t
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rez.notif.NotifApp
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.components.NeonRing
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.theme.LocalGlass

/**
 * First scan: reads every SMS and sorts the bank messages, so the ledger and the account
 * balances have their history from the start.
 */
@Composable
fun ScanScreen(onDone: () -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val repo = remember { NotifApp.repo(context) }
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            repo.firstScan { d, t -> done = d; total = t }
        } catch (e: SecurityException) {
            error = t("دسترسی پیامک داده نشده.")
        } catch (e: Exception) {
            error = t("اسکن با خطا روبه‌رو شد: ") + (e.message ?: "")
        }
        reading = false
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NeonRing(progress = if (total > 0) done.toFloat() / total else null, size = 200.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fa(done), style = MaterialTheme.typography.headlineLarge, color = g.text)
                if (total > 0) Text(t("از ") + fa(total), style = MaterialTheme.typography.bodyMedium, color = g.textDim)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            error ?: if (reading) t("دارم پیامک‌ها رو می‌خونم و دسته‌ها رو حدس می‌زنم…") else t("همه پیامک‌ها خونده شد."),
            style = MaterialTheme.typography.titleMedium,
            color = g.text,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        if (!reading) {
            GlassButton(t("تأیید و شروع"), onClick = {
                repo.prefs.update { it.copy(firstScanDone = true) }
                onDone()
            })
        }
    }
}
