package com.rez.notif.ui.screens

import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.rez.notif.NotifApp
import com.rez.notif.backup.BackupCrypto
import com.rez.notif.classify.Jalali
import com.rez.notif.classify.Todos
import com.rez.notif.data.PartnerStore
import com.rez.notif.i18n.t
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassChip
import com.rez.notif.ui.components.GlassTopBar
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.rememberLoaded
import com.rez.notif.ui.theme.LocalGlass
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal fun dayOf(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
internal fun millisOf(day: Long, hour: Int, minute: Int = 0): Long = LocalDate.ofEpochDay(day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Persian label of a repeat key (for t()). */
internal fun repeatLabel(key: String): String = when (key) {
    Todos.REPEAT_DAILY -> "هر روز"
    Todos.REPEAT_WEEKLY -> "هر هفته"
    Todos.REPEAT_MONTHLY -> "هر ماه"
    else -> ""
}

/** "امروز"، "فردا"، "۱۸ آذر" and the hour. */
fun todoWhen(ms: Long): String {
    val today = LocalDate.now().toEpochDay()
    val d = dayOf(ms)
    val day = when (d - today) { 0L -> t("امروز"); 1L -> t("فردا"); -1L -> t("دیروز"); else -> fa(Jalali.dayMonth(d)) }
    val time = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime()
    return if (time.hour == 0 && time.minute == 0) day else day + "  " + fa(String.format(java.util.Locale.US, "%d:%02d", time.hour, time.minute))
}

/**
 * The list manager ("لیست‌ها و اشتراک"): make lists with colors, edit/delete them, and share a list with a team or
 * friends as a locked file that merges back. Opened from the top of the "کارها" tab.
 */
@Composable
fun TodoListsScreen(nav: Navigator) {
    Column(Modifier.imePadding()) {
        GlassTopBar(title = t("لیست‌ها و اشتراک"), subtitle = t("ساخت لیست، اشتراک با تیم و دریافت"), onBack = nav::back)
        TodoPane(LocalDate.now().toEpochDay())
    }
}

/**
 * The to-do part of the Calendar tab: lists as chips (each with its color), the tasks of the chosen list, and
 * sharing a list with a team or friends (a locked file, merged when it comes back).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodoPane(startDay: Long) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val repo = remember { NotifApp.repo(context) }
    val scope = rememberCoroutineScope()
    val view by rememberLoaded(repo) { repo.todoView() }
    var listUid by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Todos.Todo?>(null) }
    var editingList by remember { mutableStateOf<Todos.TodoList?>(null) }
    var ledgerAsk by remember { mutableStateOf<Todos.Todo?>(null) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Pair<String, Uri?>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.data?.takeIf { r.resultCode == Activity.RESULT_OK }?.let { ask = "open" to it }
    }

    val v = view ?: return
    val current = v.lists.firstOrNull { it.uid == listUid } ?: v.lists.firstOrNull() ?: return
    val items = v.todos.filter { it.listUid == current.uid }
    val open = items.filter { !it.done }
    val done = items.filter { it.done }
    val color = Color(current.color)

    val today = LocalDate.now().toEpochDay()
    val dueToday = open.count { it.due > 0 && dayOf(it.due) <= today }
    LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            com.rez.notif.ui.components.ScreenHero(
                androidx.compose.material.icons.Icons.Rounded.Checklist, current.name, t("لیست کارها، با تیم و دوستات"), color = color,
                stats = listOf(
                    com.rez.notif.ui.components.HeroStat(t("مونده"), fa(open.size.toString())),
                    com.rez.notif.ui.components.HeroStat(t("امروز"), fa(dueToday.toString()), if (dueToday > 0) Color(0xFFFFE08A) else null),
                    com.rez.notif.ui.components.HeroStat(t("انجام شده"), fa(done.size.toString())),
                ),
            )
        }
        // Lists
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(v.lists, key = { it.uid }) { l ->
                    val on = l.uid == current.uid
                    val n = v.todos.count { it.listUid == l.uid && !it.done }
                    Row(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (on) Color(l.color) else Color(l.color).copy(alpha = 0.14f))
                            .border(1.dp, Color(l.color).copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable { if (on) editingList = l else listUid = l.uid }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(l.name, color = if (on) Color.White else g.text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        if (n > 0) Text("  " + fa(n.toString()), color = if (on) Color.White.copy(alpha = 0.85f) else g.textDim, style = MaterialTheme.typography.labelMedium)
                    }
                }
                item {
                    GlassChip(t("+ لیست"), false, { editingList = Todos.TodoList(uid = Todos.newUid(), name = "", color = Todos.COLORS[v.lists.size % Todos.COLORS.size]) })
                }
            }
        }
        // Add + share
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton(t("+ کار تازه"), modifier = Modifier.weight(1f), onClick = { editing = Todos.Todo(uid = Todos.newUid(), listUid = current.uid, title = "") })
                com.rez.notif.ui.components.IconBubble(androidx.compose.material.icons.Icons.Rounded.Share, { ask = "share" to null })
                com.rez.notif.ui.components.IconBubble(androidx.compose.material.icons.Icons.Rounded.Download, {
                    openFile.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"))
                })
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = g.accent, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        }
        if (open.isEmpty()) item {
            EmptyCow(t("کاری نمونده! گاوه داره استراحت می‌کنه."), calmMotion(), Modifier.padding(16.dp), size = 60.dp)
        }
        if (open.isNotEmpty()) item { com.rez.notif.ui.components.SectionTitle(t("کارهای مونده"), icon = androidx.compose.material.icons.Icons.Rounded.RadioButtonUnchecked, color = color) }
        items(open, key = { it.uid }) { td ->
            TodoRow(td, color, Modifier.animateItem(), onTick = {
                if (td.toman > 0) ledgerAsk = td else scope.launch { repo.setTodoDone(td, true) }
            }, onOpen = { editing = td })
        }
        if (done.isNotEmpty()) item {
            Text(
                (if (showDone) "▾ " else "▸ ") + t("انجام‌شده‌ها") + "  ·  " + fa(done.size.toString()),
                style = MaterialTheme.typography.labelLarge, color = g.textDim,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { showDone = !showDone }.padding(4.dp),
            )
        }
        if (showDone) items(done, key = { it.uid }) { td ->
            TodoRow(td, color, Modifier.animateItem(), onTick = { scope.launch { repo.setTodoDone(td, false) } }, onOpen = { editing = td })
        }
    }

    editing?.let { td ->
        TodoDialog(td, v.lists, startDay, onDismiss = { editing = null }, onSave = { nt -> editing = null; scope.launch { repo.saveTodo(nt) } },
            onDelete = if (td.id > 0) ({ editing = null; scope.launch { repo.deleteTodo(td) } }) else null)
    }
    editingList?.let { l ->
        ListDialog(l, canDelete = l.id > 0 && v.lists.size > 1, onDismiss = { editingList = null },
            onSave = { nl -> editingList = null; listUid = nl.uid; scope.launch { repo.saveTodoList(nl) } },
            onDelete = { editingList = null; listUid = null; scope.launch { repo.deleteTodoList(l.uid) } })
    }
    ledgerAsk?.let { td ->
        AlertDialog(
            onDismissRequest = { ledgerAsk = null },
            title = { Text(t("انجام شد! 🎉")) },
            text = { Text(t("این کار ") + shortToman(td.toman * 10) + t(" خرج داشت. به دفتر حساب اضافه بشه؟")) },
            confirmButton = { TextButton(onClick = { ledgerAsk = null; scope.launch { repo.setTodoDone(td, true, toLedger = true) } }) { Text(t("آره، اضافه کن")) } },
            dismissButton = { TextButton(onClick = { ledgerAsk = null; scope.launch { repo.setTodoDone(td, true) } }) { Text(t("نه، فقط تیک بزن")) } },
        )
    }
    ask?.let { (what, uri) ->
        ShareDialog(
            what, current,
            onDismiss = { ask = null },
            onText = {
                ask = null
                val text = Todos.asText(current, items)
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), t("فرستادن لیست")))
            },
            onPassword = { pass ->
                ask = null
                scope.launch {
                    message = try {
                        if (what == "open") {
                            val r = repo.mergeTodoFile(uri!!, pass)
                            if (r == null) t("این فایل لیست کارهای شاخ گاو نیست.")
                            else t("لیست «") + r.first + t("» اومد: ") + fa(r.second.toString()) + t(" کار تازه، ") + fa(r.third.toString()) + t(" تغییر.")
                        } else {
                            val me = PartnerStore.myName(context)
                            val bytes = repo.todoFile(current.uid, me, pass)
                            val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
                            val file = java.io.File(dir, "shakhegav-" + current.name.filter { it.isLetterOrDigit() }.take(20).ifEmpty { "list" } + ".shtodo").apply { writeBytes(bytes) }
                            val shared = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, shared).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                    t("فرستادن لیست"),
                                ),
                            )
                            null
                        }
                    } catch (e: BackupCrypto.WrongPassword) {
                        t("رمز اشتباهه.")
                    } catch (e: Exception) {
                        t("خطا: ") + (e.message ?: t("نامشخص"))
                    }
                }
            },
        )
    }
}

@Composable
internal fun TodoRow(td: Todos.Todo, color: Color, modifier: Modifier, onTick: () -> Unit, onOpen: () -> Unit) {
    val g = LocalGlass.current
    val overdue = !td.done && td.due > 0 && dayOf(td.due) < LocalDate.now().toEpochDay()
    GlassCard(modifier.fillMaxWidth().padding(horizontal = 16.dp).animateContentSize(), contentPadding = 12.dp, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(if (overdue) g.moneyOut else color.copy(alpha = if (td.done) 0.3f else 1f)))
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.size(28.dp).clip(CircleShape)
                    .background(if (td.done) color else Color.Transparent)
                    .border(2.dp, color, CircleShape)
                    .clickable(onClick = onTick),
                contentAlignment = Alignment.Center,
            ) { if (td.done) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    td.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2,
                    color = if (td.done) g.textDim else g.text,
                    textDecoration = if (td.done) TextDecoration.LineThrough else null,
                )
                // Priority and repeat first so a long note preview never pushes them off the line.
                val bits = listOfNotNull(
                    when (td.priority) { Todos.PRIORITY_URGENT -> "‼️ " + t("فوری"); Todos.PRIORITY_HIGH -> "❗ " + t("مهم"); else -> null },
                    if (td.repeat.isNotEmpty()) "🔁 " + t(repeatLabel(td.repeat)) else null,
                    td.due.takeIf { it > 0 }?.let { (if (td.remindAt > 0) "⏰ " else "") + todoWhen(it) },
                    td.assignee.takeIf { it.isNotBlank() }?.let { "👤 $it" },
                    td.note.takeIf { it.isNotBlank() }?.take(24),
                )
                if (bits.isNotEmpty()) Text(bits.joinToString("  ·  "), style = MaterialTheme.typography.labelSmall, color = if (overdue) g.moneyOut else g.textDim, maxLines = 1)
            }
            if (td.toman > 0) Text(shortToman(td.toman * 10), style = MaterialTheme.typography.labelLarge, color = g.moneyOut)
        }
    }
}

/** Add or edit a task: title, list, day + hour, reminder, amount, person, note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodoDialog(start: Todos.Todo, lists: List<Todos.TodoList>, defaultDay: Long, onDismiss: () -> Unit, onSave: (Todos.Todo) -> Unit, onDelete: (() -> Unit)?) {
    val g = LocalGlass.current
    val today = LocalDate.now().toEpochDay()
    var title by remember { mutableStateOf(start.title) }
    var listUid by remember { mutableStateOf(start.listUid) }
    // -1 = no date; else epoch day.
    var day by remember { mutableStateOf(if (start.due > 0) dayOf(start.due) else -1L) }
    var hour by remember { mutableStateOf(if (start.due > 0) Instant.ofEpochMilli(start.due).atZone(ZoneId.systemDefault()).hour else 9) }
    var remind by remember { mutableStateOf(start.remindAt > 0 || start.id == 0L) }
    var amount by remember { mutableStateOf(if (start.toman > 0) start.toman.toString() else "") }
    var person by remember { mutableStateOf(start.assignee) }
    var note by remember { mutableStateOf(start.note) }
    var priority by remember { mutableStateOf(start.priority) }
    var repeat by remember { mutableStateOf(start.repeat) }
    val a = amount.toLongOrNull() ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id > 0) t("ویرایش کار") else t("کار تازه")) },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(120) }, label = { Text(t("چی کار؟")) }, modifier = Modifier.fillMaxWidth())
                if (lists.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    lists.forEach { l -> GlassChip(l.name, listUid == l.uid, { listUid = l.uid }, color = Color(l.color)) }
                }
                Text(t("کی؟"), style = MaterialTheme.typography.labelLarge, color = g.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(t("بدون تاریخ"), day < 0, { day = -1 })
                    GlassChip(t("امروز"), day == today, { day = today })
                    GlassChip(t("فردا"), day == today + 1, { day = today + 1 })
                    GlassChip(t("هفته‌ی بعد"), day == today + 7, { day = today + 7 })
                    if (defaultDay != today && defaultDay > today + 1 && defaultDay != today + 7) GlassChip(fa(Jalali.dayMonth(defaultDay)), day == defaultDay, { day = defaultDay })
                    if (day >= 0 && day != today && day != today + 1 && day != today + 7 && day != defaultDay) GlassChip(fa(Jalali.dayMonth(day)), true, {})
                }
                if (day >= 0) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(9, 12, 15, 18, 21).forEach { h -> GlassChip(t("ساعت ") + fa(h.toString()), hour == h, { hour = h }) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("یادآوری سر همون ساعت"), color = g.text, modifier = Modifier.weight(1f))
                        androidx.compose.material3.Switch(remind, { remind = it })
                    }
                }
                Text(t("اولویت"), style = MaterialTheme.typography.labelLarge, color = g.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(t("عادی"), priority == Todos.PRIORITY_NONE, { priority = Todos.PRIORITY_NONE })
                    GlassChip(t("مهم"), priority == Todos.PRIORITY_HIGH, { priority = Todos.PRIORITY_HIGH })
                    GlassChip(t("فوری"), priority == Todos.PRIORITY_URGENT, { priority = Todos.PRIORITY_URGENT })
                }
                Text(t("تکرار"), style = MaterialTheme.typography.labelLarge, color = g.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(t("بی‌تکرار"), repeat.isEmpty(), { repeat = "" })
                    GlassChip(t("هر روز"), repeat == Todos.REPEAT_DAILY, { repeat = Todos.REPEAT_DAILY; if (day < 0) day = today })
                    GlassChip(t("هر هفته"), repeat == Todos.REPEAT_WEEKLY, { repeat = Todos.REPEAT_WEEKLY; if (day < 0) day = today })
                    GlassChip(t("هر ماه"), repeat == Todos.REPEAT_MONTHLY, { repeat = Todos.REPEAT_MONTHLY; if (day < 0) day = today })
                }
                if (repeat.isNotEmpty()) Text(t("کار تکرارشونده با زدن تیک، نسخه‌ی بعدی‌ش خودکار ساخته میشه."), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                OutlinedTextField(
                    amount, { v -> amount = v.map { c -> if (c in '۰'..'۹') '0' + (c - '۰') else c }.filter { it.isDigit() }.joinToString("").take(12) },
                    label = { Text(t("هزینه به تومان (اختیاری)")) }, singleLine = true,
                    supportingText = { if (a > 0) Text(shortToman(a * 10)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(person, { person = it.take(30) }, label = { Text(t("کی انجامش بده؟ (اختیاری)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it.take(200) }, label = { Text(t("یادداشت")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                val due = if (day >= 0) millisOf(day, hour) else 0L
                onSave(start.copy(title = title.trim(), listUid = listUid, due = due, remindAt = if (day >= 0 && remind) due else 0L, toman = a, assignee = person.trim(), note = note.trim(), priority = priority, repeat = if (day >= 0) repeat else ""))
            }) { Text(t("ذخیره")) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text(t("حذف"), color = g.moneyOut) }
                TextButton(onClick = onDismiss) { Text(t("بی‌خیال")) }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListDialog(start: Todos.TodoList, canDelete: Boolean, onDismiss: () -> Unit, onSave: (Todos.TodoList) -> Unit, onDelete: () -> Unit) {
    val g = LocalGlass.current
    var name by remember { mutableStateOf(start.name) }
    var color by remember { mutableStateOf(start.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id > 0) t("ویرایش لیست") else t("لیست تازه")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text(t("اسم لیست (مثلاً خرید، خونه، کار)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Todos.COLORS.forEach { c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                                .border(if (c == color) 3.dp else 0.dp, g.text, CircleShape).clickable { color = c },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(start.copy(name = name.trim(), color = color)) }) { Text(t("ذخیره")) } },
        dismissButton = {
            Row {
                if (canDelete) TextButton(onClick = onDelete) { Text(t("حذف لیست"), color = g.moneyOut) }
                TextButton(onClick = onDismiss) { Text(t("بی‌خیال")) }
            }
        },
    )
}

/** Share a list (locked file to merge, or a plain checklist), or open one that came back. */
@Composable
private fun ShareDialog(what: String, list: Todos.TodoList, onDismiss: () -> Unit, onText: () -> Unit, onPassword: (CharArray) -> Unit) {
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (what == "open") t("دریافت لیست") else t("اشتراک «") + list.name + "»") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (what == "open") t("فایل لیستی که دوستت یا همکارت فرستاده رو انتخاب کردی. رمزش رو بزن؛ کارهای تازه اضافه میشن و تیک‌ها و تغییرها با لیست تو یکی میشن.")
                    else t("یه فایل رمزدار ساخته میشه که با تلگرام، واتساپ یا گوگل درایو برای تیم یا دوستات می‌فرستی. اون‌ها با «دریافت» بازش می‌کنن، کار اضافه می‌کنن یا تیک می‌زنن و برات پس می‌فرستن؛ همه‌چی خودکار یکی میشه. رمز رو جدا بهشون بگو."),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    pass, { pass = it }, label = { Text(t("رمز")) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                )
                if (what != "open") TextButton(onClick = onText) { Text(t("یا فقط متن لیست رو بفرست (بدون یکی شدن)")) }
            }
        },
        confirmButton = { TextButton(enabled = pass.length >= 4, onClick = { onPassword(pass.toCharArray()) }) { Text(if (what == "open") t("باز کن") else t("بفرست")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("لغو")) } },
    )
}
