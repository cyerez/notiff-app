package com.rez.notif.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rez.notif.i18n.t
import com.rez.notif.ui.components.GlassChip
import com.rez.notif.ui.theme.LocalGlass

/**
 * Makes a tag (category) of the user's own, or removes one they made before. The tags are stored on the phone
 * (ledger_cats) and show up next to the built-in categories as suggestion chips everywhere in the ledger.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTagDialog(suggested: String, existing: List<String>, onDismiss: () -> Unit, onCreate: (String) -> Unit, onDelete: (String) -> Unit) {
    val g = LocalGlass.current
    var name by remember { mutableStateOf(suggested) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("تگ تازه")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("اسم تگ رو بنویس تا بعد از این هر خرجی رو با یه ضربه توی این تگ بذاری."), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                OutlinedTextField(
                    name, { name = it.take(24) }, label = { Text(t("اسم تگ")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existing.isNotEmpty()) {
                    Text(t("تگ‌هایی که خودت ساختی (برای حذف بزن):"), style = MaterialTheme.typography.labelMedium, color = g.textDim)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        existing.forEach { c -> GlassChip(t(c) + "  ✕", false, { onDelete(c) }) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim()); onDismiss() }) { Text(t("ساختن تگ")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("بی‌خیال")) } },
    )
}
