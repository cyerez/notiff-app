package com.rez.notif.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rez.notif.R
import com.rez.notif.i18n.t
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.theme.LocalGlass
import kotlinx.coroutines.delay

/** Support the app. Fill in [DONATE_URL] (a payment page) and/or [DONATE_CARD] (a card number) when rez sends them. */
const val DONATE_URL = ""
const val DONATE_CARD = "6219861979177762"

/**
 * The coin at the top-left of the home screen. Every few seconds it turns once and bounces a little
 * (under half a second; still when motion is calm). Tapping it opens [DonateDialog].
 */
@Composable
fun DonateCoin(modifier: Modifier = Modifier) {
    val calm = calmMotion()
    var open by remember { mutableStateOf(false) }
    val spin = remember { Animatable(0f) }
    val hop = remember { Animatable(0f) }
    LaunchedEffect(calm) {
        if (calm) return@LaunchedEffect
        delay(1_500)
        while (true) {
            spin.snapTo(0f)
            hop.snapTo(0f)
            spin.animateTo(360f, tween(480, easing = FastOutSlowInEasing))
            hop.animateTo(1f, tween(160))
            hop.animateTo(0f, tween(200))
            delay(6_000)
        }
    }
    val lift = with(LocalDensity.current) { 5.dp.toPx() }
    Box(
        modifier.size(46.dp).clip(CircleShape).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.ic_price_coin), t("حمایت از شاخ گاو"),
            Modifier.size(38.dp).graphicsLayer {
                rotationY = spin.value
                cameraDistance = 12f * density
                translationY = -hop.value * lift
            },
        )
    }
    if (open) DonateDialog { open = false }
}

/** "First release" note: support from 1,000 toman up to a few million opens the Pro part of the app. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DonateDialog(onDismiss: () -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Image(painterResource(R.drawable.cow_cut), null, Modifier.size(64.dp)) },
        title = { Text(t("اولین نسخه‌ی شاخ گاو 🎉"), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    t("این اولین انتشار شاخ گاوه و هنوز داره بزرگ میشه. اگه به کارت اومده، با حمایت از ۱,۰۰۰ تومن تا چند میلیون تومن، بخش «حرفه‌ای» (Pro) اپ برات باز میشه."),
                    style = MaterialTheme.typography.bodyMedium, color = g.text, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    t("هر مبلغی، حتی یه چای، دلگرمیه 🙏"),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFF2D2236),
                    modifier = Modifier.background(g.accent2, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp),
                )
                Spacer(Modifier.height(12.dp))
                if (DONATE_URL.isBlank() && DONATE_CARD.isBlank()) {
                    Text(t("راه پرداخت به‌زودی همینجا اضافه میشه."), style = MaterialTheme.typography.bodySmall, color = g.textDim, textAlign = TextAlign.Center)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (DONATE_URL.isNotBlank()) GlassButton(t("حمایت"), onClick = {
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(DONATE_URL))) }
                    })
                    if (DONATE_CARD.isNotBlank()) GlassButton(t("کپی شماره کارت"), primary = false, onClick = {
                        context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("card", DONATE_CARD))
                        android.widget.Toast.makeText(context, t("شماره کارت کپی شد"), android.widget.Toast.LENGTH_SHORT).show()
                    })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); com.rez.notif.ui.OpenRequests.open(com.rez.notif.ui.Screen.Pro) }) {
                Text(if (com.rez.notif.data.ProStore.isPro) t("حرفه‌ای من") else t("شاخ گاو حرفه‌ای"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("بعداً")) } },
    )
}
