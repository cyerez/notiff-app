package com.rez.notif.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.unit.dp
import com.rez.notif.NotifApp
import com.rez.notif.classify.Assistant
import com.rez.notif.classify.Jalali
import com.rez.notif.classify.Todos
import com.rez.notif.data.AiClient
import com.rez.notif.data.ProStore
import com.rez.notif.data.Repository
import com.rez.notif.i18n.t
import com.rez.notif.ui.Navigator
import com.rez.notif.ui.Screen
import com.rez.notif.ui.components.GlassButton
import com.rez.notif.ui.components.GlassCard
import com.rez.notif.ui.components.GlassChip
import com.rez.notif.ui.components.GlassTopBar
import com.rez.notif.ui.components.HigSwitch
import com.rez.notif.ui.components.IconBubble
import com.rez.notif.ui.components.NeonIcon
import com.rez.notif.ui.components.SectionTitle
import com.rez.notif.ui.components.fa
import com.rez.notif.ui.components.shortTime
import com.rez.notif.ui.rememberLoaded
import com.rez.notif.ui.theme.LocalGlass
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** "۳۰ آبان ۱۴۰۵ · ۱۴:۲۰" for the memory list. */
private fun noteTime(ms: Long): String {
    val d = dayOf(ms)
    val time = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime()
    return fa(Jalali.dayMonth(d)) + "  " + fa(String.format(java.util.Locale.US, "%d:%02d", time.hour, time.minute))
}

/**
 * Speech to Persian text using the phone's own speech recognizer (Google voice typing). Opens the recognizer for
 * one utterance; the result is passed to [onText]. Works offline or online as the phone's recognizer is set up.
 */
@Composable
private fun rememberVoice(onText: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val cb by rememberUpdatedState(onText)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { cb(it) }
        }
    }
    return {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, t("بگو چه کاری داری…"))
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        runCatching { launcher.launch(intent) }.onFailure {
            Toast.makeText(context, t("برنامه‌ی تبدیل گفتار به متن پیدا نشد"), Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * "کارها": the work assistant. It listens (voice or text), separates the user's personal-brand work from the
 * company work, turns notes into tasks with reminders, writes daily/weekly/monthly work reports and keeps them in
 * its memory on the phone. It only starts working after a short onboarding interview (its own name, the user's name,
 * the brand and the company); Pro + AI can make it smarter, the offline rules always work.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(nav: Navigator, embedded: Boolean = false, initialText: String = "") {
    val g = LocalGlass.current
    val context = LocalContext.current
    val repo = remember { NotifApp.repo(context) }
    val scope = rememberCoroutineScope()
    val view by rememberLoaded(repo) { repo.todoView() }
    val notes by rememberLoaded(repo) { repo.assistantNotes() }
    val profile by rememberLoaded(repo) { repo.assistantProfile() }
    val settings by repo.prefs.state.collectAsState()
    val aiReady = settings.aiOn && ProStore.isPro && settings.aiKey.isNotBlank() && settings.aiBaseUrl.isNotBlank()
    val today = LocalDate.now().toEpochDay()

    var input by rememberSaveable { mutableStateOf(initialText.take(1500)) }
    var prefilled by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var parsing by remember { mutableStateOf(false) }
    var parsed by remember { mutableStateOf<Assistant.Parsed?>(null) }
    var world by rememberSaveable { mutableStateOf(Assistant.BRAND) }
    var editing by remember { mutableStateOf<Todos.Todo?>(null) }
    var showOnboarding by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }
    var reportPeriod by remember { mutableStateOf("امروز") }
    var reportBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // The three lists of the assistant exist from the start (each task belongs to one world).
    LaunchedEffect(Unit) {
        Assistant.WORLDS.forEach { repo.worldListUid(it) }
        repo.worldListUid(Assistant.GENERAL)
    }

    fun capture(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        parsing = true
        message = null
        scope.launch {
            parsed = runCatching { repo.assistantCapture(clean) }.getOrNull()
            parsing = false
        }
    }

    val voice = rememberVoice { text -> input = text; capture(text) }
    // Text shared from another app ("send to Tasks"): capture it right away.
    LaunchedEffect(initialText) {
        if (!prefilled && initialText.isNotBlank()) { prefilled = true; capture(initialText) }
    }

    fun saveParsed(p: Assistant.Parsed) {
        val title = p.title.trim()
        if (title.isEmpty()) return
        scope.launch {
            val uid = repo.worldListUid(p.world)
            val dueMs = p.dueDay?.let { millisOf(it, p.hour ?: 9) } ?: 0L
            val remindAt = if (p.remind && dueMs > 0) dueMs else 0L
            // The full note (with all the details the user said) stays in the assistant's memory; the task's own
            // note is kept only when it adds something the title does not already say.
            // Compare normalized (Persian/Latin digits, half-space) so "ساعت ۹" and "ساعت 9" count as the same text.
            val note = p.detail.trim().takeIf { Assistant.norm(it) != Assistant.norm(title) }.orEmpty()
            repo.saveTodo(
                Todos.Todo(
                    uid = Todos.newUid(), listUid = uid, title = title, due = dueMs, remindAt = remindAt,
                    note = note, updated = System.currentTimeMillis(),
                    priority = if (p.important) Todos.PRIORITY_HIGH else Todos.PRIORITY_NONE,
                    repeat = p.repeat,
                ),
            )
            // The full note (with all the details the user said) stays in the assistant's memory.
            repo.addAssistantNote("note", p.world, note)
            parsed = null
            input = ""
            message = t("ثبت شد: ") + title + "  ·  " + p.world
        }
    }

    fun saveNoteOnly(p: Assistant.Parsed) {
        scope.launch {
            repo.addAssistantNote("note", p.world, p.detail.trim())
            parsed = null
            input = ""
            message = t("به‌عنوان یادداشت در حافظه ذخیره شد.")
        }
    }

    fun makeReport(period: String, polish: Boolean) {
        reportBusy = true
        reportPeriod = period
        scope.launch {
            val text = runCatching { repo.buildWorkReport(world, period, polish) }.getOrElse { t("نوشتن گزارش خطا داد.") }
            report = text
            reportBusy = false
        }
    }

    Column(Modifier.imePadding()) {
        GlassTopBar(
            title = t("کارها"),
            subtitle = t("دستیار کاری، یادآور و گزارش"),
            onBack = if (embedded) null else nav::back,
        ) {
            IconBubble(Icons.Rounded.Share, { nav.go(Screen.TodoLists) })
        }
        val p = profile
        val v = view
        LazyColumn(contentPadding = PaddingValues(bottom = if (embedded) 130.dp else 60.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // ---------- the assistant ----------
            if (p != null) item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NeonIcon(Icons.Rounded.SmartToy, Color(0xFF8E6CEF), size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (p.assistantName.isNotBlank()) p.assistantName else t("دستیار کاری"),
                                style = MaterialTheme.typography.titleMedium, color = g.text, fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (p.intro().isNotBlank() && p.userName.isNotBlank()) p.intro() else t("دستیار کاری شخصی تو؛ یادآور، گزارش‌نویس و حافظه"),
                                style = MaterialTheme.typography.bodySmall, color = g.textDim,
                            )
                        }
                    }
                    if (!p.onboarded) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t("هنوز با هم آشنا نشدیم! یه مصاحبه‌ی کوتاه تا بگم کی هستم و چه کارهایی دارم."),
                            style = MaterialTheme.typography.bodyMedium, color = g.text,
                        )
                        Spacer(Modifier.height(8.dp))
                        GlassButton(t("آموزش دستیار"), icon = Icons.Rounded.SmartToy, onClick = { showOnboarding = true })
                    } else {
                        val bits = listOfNotNull(
                            p.brandName.takeIf { it.isNotBlank() }?.let { t("برند: ") + it },
                            p.companyName.takeIf { it.isNotBlank() }?.let { t("شرکت: ") + it },
                            p.companyRole.takeIf { it.isNotBlank() },
                        )
                        if (bits.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(bits.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium, color = g.textDim)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassChip(
                            t("هوش مصنوعی: ") + if (aiReady) t("روشن") else t("خاموش"),
                            aiReady, { showAi = true }, icon = Icons.Rounded.AutoAwesome,
                        )
                        if (p.onboarded) GlassChip(t("مشخصات دستیار"), false, { showOnboarding = true }, icon = Icons.Rounded.EditNote)
                        GlassChip(
                            t("برنامهٔ صبحگاهی: ") + if (settings.briefingOn) t("روشن") else t("خاموش"),
                            settings.briefingOn, { repo.setBriefing(!settings.briefingOn) }, icon = Icons.Rounded.Notifications,
                        )
                    }
                }
            }

            // ---------- voice / text capture ----------
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 12.dp, glow = g.accent.copy(alpha = 0.6f)) {
                    Text(t("بگو یا بنویس چه کاری داری"), style = MaterialTheme.typography.titleSmall, color = g.text)
                    Text(
                        t("مثلاً: «یادم بنداز فردا ساعت ۱۰ با مدیر جلسه دارم» یا «برند: کپشن پست این هفته»"),
                        style = MaterialTheme.typography.bodySmall, color = g.textDim, modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        input, { input = it.take(1500) },
                        placeholder = { Text(t("اینجا بنویس…")) },
                        modifier = Modifier.fillMaxWidth(), maxLines = 4,
                        trailingIcon = { IconBubble(Icons.Rounded.Mic, voice, tint = g.accent) },
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassButton(if (parsing) t("می‌خونم…") else t("ثبت"), icon = Icons.Rounded.Mic, enabled = input.isNotBlank() && !parsing, onClick = { capture(input) })
                        GlassButton(t("با میکروفون بگو"), primary = false, icon = Icons.Rounded.Mic, onClick = voice)
                    }
                }
            }
            message?.let { m -> item { Text(m, style = MaterialTheme.typography.bodySmall, color = g.accent, modifier = Modifier.padding(horizontal = 22.dp)) } }

            // ---------- what the assistant understood (editable before saving) ----------
            parsed?.let { pr ->
                item {
                    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 12.dp, glow = Color(0xFF8E6CEF)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NeonIcon(Icons.Rounded.SmartToy, Color(0xFF8E6CEF), size = 30.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(t("دستیار این‌طوری فهمید"), style = MaterialTheme.typography.titleSmall, color = g.text)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            pr.title, { parsed = pr.copy(title = it.take(120)) },
                            label = { Text(t("عنوان کار")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        if (pr.summary.isNotBlank() && pr.summary != pr.title) {
                            Text(pr.summary, style = MaterialTheme.typography.bodySmall, color = g.textDim, modifier = Modifier.padding(top = 4.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(t("کدام بخش؟"), style = MaterialTheme.typography.labelLarge, color = g.text)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            (Assistant.WORLDS + Assistant.GENERAL).forEach { w ->
                                GlassChip(t(w), pr.world == w, { parsed = pr.copy(world = w) })
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(t("کی؟"), style = MaterialTheme.typography.labelLarge, color = g.text)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassChip(t("بدون تاریخ"), pr.dueDay == null, { parsed = pr.copy(dueDay = null) })
                            GlassChip(t("امروز"), pr.dueDay == today, { parsed = pr.copy(dueDay = today) })
                            GlassChip(t("فردا"), pr.dueDay == today + 1, { parsed = pr.copy(dueDay = today + 1) })
                            GlassChip(t("هفته‌ی بعد"), pr.dueDay == today + 7, { parsed = pr.copy(dueDay = today + 7) })
                            val d = pr.dueDay
                            if (d != null && d != today && d != today + 1 && d != today + 7) {
                                GlassChip(fa(Jalali.dayMonth(d)), true, {})
                            }
                        }
                        if (pr.dueDay != null) {
                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                // The hour the note named (e.g. "ساعت ۹") is shown selected too, not only the preset chips.
                                (listOf(8, 10, 12, 15, 18, 21) + listOfNotNull(pr.hour).filter { it !in listOf(8, 10, 12, 15, 18, 21) }).sorted().forEach { h ->
                                    GlassChip(t("ساعت ") + fa(h.toString()), pr.hour == h, { parsed = pr.copy(hour = h) })
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Text(t("یادم بنداز سر همون وقت"), color = g.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                HigSwitch(pr.remind, { parsed = pr.copy(remind = it) })
                            }
                        } // end of the due-date block
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassChip(t("بی‌تکرار"), pr.repeat.isEmpty(), { parsed = pr.copy(repeat = "") })
                            GlassChip(t("هر روز"), pr.repeat == Todos.REPEAT_DAILY, { parsed = pr.copy(repeat = Todos.REPEAT_DAILY, dueDay = pr.dueDay ?: today) })
                            GlassChip(t("هر هفته"), pr.repeat == Todos.REPEAT_WEEKLY, { parsed = pr.copy(repeat = Todos.REPEAT_WEEKLY, dueDay = pr.dueDay ?: today) })
                            GlassChip(t("هر ماه"), pr.repeat == Todos.REPEAT_MONTHLY, { parsed = pr.copy(repeat = Todos.REPEAT_MONTHLY, dueDay = pr.dueDay ?: today) })
                            if (pr.important) GlassChip(t("مهم"), true, { parsed = pr.copy(important = false) }, icon = Icons.Rounded.PriorityHigh)
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassButton(t("ذخیره در کارها"), enabled = pr.title.isNotBlank(), onClick = { saveParsed(pr) })
                            GlassButton(t("فقط یادداشت"), primary = false, onClick = { saveNoteOnly(pr) })
                            GlassChip(t("بی‌خیال"), false, { parsed = null })
                        }
                    }
                }
            }

            // ---------- the worlds and their tasks ----------
            if (v != null) {
                val openAll = v.todos.filter { !it.done }
                val dueNow = openAll.filter { it.due > 0 && dayOf(it.due) <= today }.sortedBy { it.due }
                if (dueNow.isNotEmpty()) {
                    item(key = "todayTitle") { SectionTitle(t("امروز و عقب‌افتاده") + "  ·  " + fa(dueNow.size), icon = Icons.Rounded.CheckCircle, color = Color(0xFF3FB27F)) }
                    item(key = "todayList") {
                        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 12.dp) {
                            dueNow.take(6).forEach { td ->
                                val listName = v.lists.firstOrNull { it.uid == td.listUid }?.name.orEmpty()
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconBubble(Icons.Rounded.CheckCircle, { scope.launch { repo.setTodoDone(td, true) } }, tint = if (dayOf(td.due) < today) g.moneyOut else g.accent)
                                    Column(Modifier.weight(1f)) {
                                        Text(td.title, style = MaterialTheme.typography.bodyLarge, color = g.text, maxLines = 1)
                                        Text(
                                            listOf(
                                                when (td.priority) { Todos.PRIORITY_URGENT -> "‼️ " + t("فوری"); Todos.PRIORITY_HIGH -> "❗ " + t("مهم"); else -> "" },
                                                if (td.repeat.isNotEmpty()) "🔁 " + t(repeatLabel(td.repeat)) else "",
                                                listName, todoWhen(td.due), td.note.take(24),
                                            ).filter { it.isNotBlank() }.joinToString("  ·  "),
                                            style = MaterialTheme.typography.labelSmall, color = g.textDim, maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "worlds") {
                    FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        (Assistant.WORLDS + Assistant.GENERAL).forEach { w ->
                            val n = v.todos.count { !it.done && v.lists.firstOrNull { l -> l.uid == it.listUid }?.name == w }
                            GlassChip(t(w) + if (n > 0) "  " + fa(n.toString()) else "", world == w, { world = w })
                        }
                    }
                }
                val list = v.lists.firstOrNull { it.name == world }
                val mine = v.todos.filter { it.listUid == list?.uid }
                val open = Todos.sortByPriority(mine.filter { !it.done })
                val done = mine.filter { it.done }
                val color = Color(list?.color ?: 0xFF3FB27F)

                // ---------- search and filters across every list ----------
                item(key = "search") {
                    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 10.dp) {
                        OutlinedTextField(
                            query, { query = it.take(60) },
                            placeholder = { Text(t("جست‌وجو در کارها…")) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = g.textDim) },
                            trailingIcon = if (query.isNotEmpty()) ({ IconBubble(Icons.Rounded.Close, { query = "" }) }) else null,
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassChip(t("همه"), filter == "all", { filter = "all" })
                            GlassChip(t("امروز"), filter == "today", { filter = "today" })
                            GlassChip(t("عقب‌افتاده"), filter == "overdue", { filter = "overdue" })
                            GlassChip(t("مهم و فوری"), filter == "high", { filter = "high" }, icon = Icons.Rounded.PriorityHigh)
                            GlassChip(t("بدون تاریخ"), filter == "nodate", { filter = "nodate" })
                        }
                    }
                }
                val filtering = query.isNotBlank() || filter != "all"
                val found = if (!filtering) emptyList() else Todos.sortByPriority(
                    Todos.search(v.todos, query).filter { td ->
                        !td.done && when (filter) {
                            "today" -> td.due > 0 && dayOf(td.due) == today
                            "overdue" -> td.due > 0 && dayOf(td.due) < today
                            "high" -> td.priority >= Todos.PRIORITY_HIGH
                            "nodate" -> td.due == 0L
                            else -> true
                        }
                    },
                )
                if (filtering) {
                    item(key = "searchTitle") { SectionTitle(t("نتیجه") + "  ·  " + fa(found.size.toString()), icon = Icons.Rounded.Search, color = g.accent) }
                    if (found.isEmpty()) item(key = "searchEmpty") {
                        EmptyCow(t("چیزی با این فیلتر پیدا نشد."), calmMotion(), Modifier.padding(16.dp), size = 48.dp)
                    }
                    items(found, key = { "find-" + it.uid }) { td ->
                        val c = Color(v.lists.firstOrNull { it.uid == td.listUid }?.color ?: 0xFF3FB27F)
                        TodoRow(td, c, Modifier.animateItem(), onTick = { scope.launch { repo.setTodoDone(td, true) } }, onOpen = { editing = td })
                    }
                }
                if (!filtering) {
                item(key = "addTask") {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassButton(
                            t("+ کار تازه"), modifier = Modifier.weight(1f),
                            onClick = { editing = Todos.Todo(uid = Todos.newUid(), listUid = list?.uid.orEmpty(), title = "") },
                        )
                    }
                }
                if (open.isEmpty()) item(key = "emptyTask") {
                    EmptyCow(t("توی این بخش کاری نمونده! گاوه داره استراحت می‌کنه."), calmMotion(), Modifier.padding(16.dp), size = 56.dp)
                }
                items(open, key = { "open-" + it.uid }) { td ->
                    TodoRow(td, color, Modifier.animateItem(), onTick = { scope.launch { repo.setTodoDone(td, true) } }, onOpen = { editing = td })
                }
                if (done.isNotEmpty()) item(key = "doneToggle") {
                    Text(
                        (if (showDone) "▾ " else "▸ ") + t("انجام‌شده‌ها") + "  ·  " + fa(done.size.toString()),
                        style = MaterialTheme.typography.labelLarge, color = g.textDim,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { showDone = !showDone },
                    )
                }
                if (showDone) items(done, key = { "done-" + it.uid }) { td ->
                    TodoRow(td, color, Modifier.animateItem(), onTick = { scope.launch { repo.setTodoDone(td, false) } }, onOpen = { editing = td })
                }
                } // end of !filtering
            }

            // ---------- the report writer ----------
            item(key = "reportTitle") { SectionTitle(t("گزارش کار"), icon = Icons.Rounded.Summarize, color = Color(0xFFF2A93B)) }
            item(key = "report") {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 12.dp) {
                    Text(
                        t("گزارش «") + t(world) + t("» رو از روی کارهای انجام‌شده، کارهای باز و یادداشت‌ها می‌نویسم."),
                        style = MaterialTheme.typography.bodySmall, color = g.textDim,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("امروز", "این هفته", "این ماه").forEach { per ->
                            GlassChip(t(per), false, { makeReport(per, false) }, icon = if (reportBusy && reportPeriod == per) Icons.Rounded.Summarize else null)
                        }
                        if (aiReady) GlassChip(t("با AI"), false, { makeReport("این هفته", true) }, icon = Icons.Rounded.AutoAwesome)
                    }
                    if (reportBusy) Text(t(" دارم گزارش رو می‌نویسم…"), style = MaterialTheme.typography.bodySmall, color = g.accent, modifier = Modifier.padding(top = 6.dp))
                }
            }

            // ---------- the assistant's memory ----------
            val memory = notes.orEmpty()
            if (memory.isNotEmpty()) {
                item(key = "memTitle") { SectionTitle(t("حافظهٔ دستیار") + "  ·  " + fa(memory.size), icon = Icons.Rounded.Memory, color = Color(0xFF26A6B5)) }
                memory.take(40).forEach { n ->
                    item(key = "note" + n.id) {
                        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        (if (n.kind == "report") t("گزارش") else t("یادداشت")) + (if (n.world.isNotBlank()) "  ·  " + t(n.world) else ""),
                                        style = MaterialTheme.typography.labelMedium, color = g.accent,
                                    )
                                    Text(noteTime(n.time), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                                }
                                IconBubble(Icons.Rounded.ContentCopy, {
                                    context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("note", n.body))
                                    Toast.makeText(context, t("کپی شد"), Toast.LENGTH_SHORT).show()
                                })
                                IconBubble(Icons.Rounded.Delete, { scope.launch { repo.deleteAssistantNote(n.id) } }, tint = g.moneyOut)
                            }
                            Text(n.body, style = MaterialTheme.typography.bodySmall, color = g.text, maxLines = 6, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }

    val startProfile = profile
    if (startProfile != null && showOnboarding) OnboardingDialog(
        repo, startProfile, aiReady,
        onClose = { showOnboarding = false },
        onSaved = { message = t("دستیار آماده‌ست!") + (if (aiReady) "" else t(" (هوش مصنوعی خاموشه؛ بعداً از تنظیمات هوش مصنوعی روشنش کن)")) },
    )
    if (showAi) AiDialog(repo, onClose = { showAi = false }, onOpenPro = { showAi = false; nav.go(Screen.Pro) })

    editing?.let { td ->
        val lists = view?.lists.orEmpty()
        TodoDialog(
            td, lists, today, onDismiss = { editing = null },
            onSave = { nt -> editing = null; scope.launch { repo.saveTodo(nt) } },
            onDelete = if (td.id > 0) ({ editing = null; scope.launch { repo.deleteTodo(td) } }) else null,
        )
    }

    report?.let { text ->
        ReportDialog(
            text = text, world = world, period = reportPeriod, aiReady = aiReady, busy = reportBusy,
            onPolish = { makeReport(reportPeriod, true) },
            onSave = {
                scope.launch {
                    repo.addAssistantNote("report", world, text)
                    report = null
                    message = t("گزارش در حافظه ذخیره شد.")
                }
            },
            onClose = { report = null },
        )
    }
}

/** "دستیار" onboarding interview: one question at a time; the answers become the assistant's memory. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingDialog(repo: Repository, start: Assistant.Profile, aiReady: Boolean, onClose: () -> Unit, onSaved: (Assistant.Profile) -> Unit) {
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf(start) }
    var step by remember { mutableIntStateOf(0) }
    var question by remember { mutableStateOf(Assistant.STEPS[0].question) }
    var input by remember { mutableStateOf(valueOf(start, 0)) }
    var loadingQ by remember { mutableStateOf(false) }
    val voice = rememberVoice { input = it }

    fun loadQuestion(s: Int) {
        val fallback = Assistant.STEPS[s].question
        question = fallback
        if (!aiReady) return
        loadingQ = true
        scope.launch {
            question = repo.assistantOnboardingQuestion(p, s, input)
            loadingQ = false
        }
    }

    fun next() {
        val np = Assistant.answer(p, step, input)
        p = np
        if (step >= Assistant.STEPS.lastIndex) {
            val done = np.copy(onboarded = true, assistantName = np.assistantName.ifBlank { "دستیار" })
            scope.launch { repo.saveAssistantProfile(done) }
            onSaved(done)
            onClose()
        } else {
            step += 1
            input = valueOf(np, step)
            loadQuestion(step)
        }
    }

    val cur = Assistant.STEPS[step]
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (start.onboarded) t("مشخصات دستیار") else t("آشنایی با دستیار")) },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    fa((step + 1).toString()) + t(" از ") + fa(Assistant.STEPS.size.toString()),
                    style = MaterialTheme.typography.labelSmall, color = g.textDim,
                )
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp, glow = Color(0xFF8E6CEF)) {
                    Row(verticalAlignment = Alignment.Top) {
                        NeonIcon(Icons.Rounded.SmartToy, Color(0xFF8E6CEF), size = 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(if (loadingQ) t("دارم فکر می‌کنم…") else question, style = MaterialTheme.typography.bodyMedium, color = g.text)
                    }
                }
                if (cur.key == "reportStyle") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Assistant.REPORT_STYLES.forEach { st -> GlassChip(t(st), input.trim() == st, { input = st }) }
                    }
                } else {
                    OutlinedTextField(
                        input, { input = it.take(400) },
                        placeholder = { Text(t(cur.placeholder)) },
                        modifier = Modifier.fillMaxWidth(), maxLines = 4,
                        trailingIcon = { IconBubble(Icons.Rounded.Mic, voice) },
                    )
                }
                if (!aiReady) Text(
                    t("هوش مصنوعی خاموشه؛ این مصاحبه بدون اینترنت هم کار می‌کنه. با نسخه‌ی حرفه‌ای و کلید هوش مصنوعی، دستیار طبیعی‌تر سؤال می‌پرسه و کارها رو بهتر می‌فهمه."),
                    style = MaterialTheme.typography.labelSmall, color = g.textDim,
                )
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (cur.key != "reportStyle") IconBubble(Icons.Rounded.Mic, voice)
                TextButton(onClick = { next() }) {
                    Text(if (step >= Assistant.STEPS.lastIndex) t("شروع کار") else t("بعدی"))
                }
            }
        },
        dismissButton = {
            Row {
                if (!start.onboarded) TextButton(onClick = {
                    val done = p.copy(onboarded = true, assistantName = p.assistantName.ifBlank { "دستیار" })
                    scope.launch { repo.saveAssistantProfile(done) }
                    onSaved(done)
                    onClose()
                }) { Text(t("بعداً")) }
                TextButton(onClick = onClose) { Text(t("بی‌خیال")) }
            }
        },
    )
}

private fun valueOf(p: Assistant.Profile, step: Int): String = when (Assistant.STEPS.getOrNull(step)?.key) {
    "assistantName" -> p.assistantName
    "userName" -> p.userName
    "brandName" -> p.brandName
    "brandAbout" -> p.brandAbout
    "companyName" -> p.companyName
    "companyRole" -> p.companyRole
    "companyAbout" -> p.companyAbout
    "reportStyle" -> p.reportStyle
    else -> ""
}

/** Pro: connect an OpenAI-compatible AI provider (URL, key, model). Off by default; only used when turned on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiDialog(repo: Repository, onClose: () -> Unit, onOpenPro: () -> Unit) {
    val g = LocalGlass.current
    val s by repo.prefs.state.collectAsState()
    val scope = rememberCoroutineScope()
    val isPro = ProStore.isPro
    var on by remember { mutableStateOf(s.aiOn) }
    var base by remember { mutableStateOf(s.aiBaseUrl) }
    var key by remember { mutableStateOf(s.aiKey) }
    var model by remember { mutableStateOf(s.aiModel) }
    var testing by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<AiClient.CheckResult?>(null) }
    val aban = AiClient.isAban(base)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("هوش مصنوعی دستیار")) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isPro) {
                    Text(t("هوش مصنوعی دستیار بخشی از «شاخ گاو حرفه‌ای»ه."), style = MaterialTheme.typography.bodyMedium, color = g.text)
                    GlassButton(t("شاخ گاو حرفه‌ای"), onClick = onOpenPro)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("استفاده از هوش مصنوعی"), style = MaterialTheme.typography.titleSmall, color = g.text)
                            Text(t("فقط برای مصاحبه‌ی اولیه، فهمیدن کارها و مرتب‌کردن گزارش؛ خاموش باشه هیچ چیزی به اینترنت نمی‌ره."), style = MaterialTheme.typography.bodySmall, color = g.textDim)
                        }
                        HigSwitch(on, { on = it })
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassChip(t("آبان AI"), aban, {
                            base = AiClient.ABAN_BASE
                            if (model.isBlank() || model == AiClient.DEFAULT_MODEL) model = AiClient.ABAN_MODEL
                            check = null
                        })
                        GlassChip(t("OpenAI"), AiClient.isOpenAi(base), {
                            base = AiClient.DEFAULT_BASE
                            if (model == AiClient.ABAN_MODEL || model.isBlank()) model = AiClient.DEFAULT_MODEL
                            check = null
                        })
                    }
                    OutlinedTextField(base, { base = it.take(200); check = null }, label = { Text(t("آدرس API (سازگار با OpenAI)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (aban) Text(t("آدرس آبان AI: https://api.aban.ai/v1 — کلیدت رو از پنل aban.ai بساز."), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                    OutlinedTextField(
                        key, { key = it.take(300); check = null }, label = { Text(t("کلید API")) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(model, { model = it.take(80); check = null }, label = { Text(t("نام مدل")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiClient.MODEL_PRESETS.forEach { m ->
                            GlassChip(m, model.trim() == m, { model = m; check = null })
                        }
                    }
                    GlassButton(
                        if (testing) t("در حال تست…") else t("تست اتصال"),
                        primary = false, icon = Icons.Rounded.Wifi,
                        enabled = !testing && key.isNotBlank() && base.isNotBlank() && model.isNotBlank(),
                        onClick = {
                            testing = true; check = null
                            scope.launch {
                                check = runCatching { repo.testAi(base, key, model) }.getOrElse { AiClient.CheckResult(false, AiClient.Problem.OTHER, detail = it.message.orEmpty()) }
                                testing = false
                            }
                        },
                    )
                    check?.let { r ->
                        Text(
                            if (r.ok) t("اتصال برقرار شد! جواب سرور: ") + r.answer else t("اتصال برقرار نشد: ") + aiProblemText(r),
                            style = MaterialTheme.typography.bodySmall, color = if (r.ok) g.moneyIn else g.moneyOut,
                        )
                    }
                    Text(t("متن پیامک‌ها و تراکنش‌ها هرگز فرستاده نمی‌شه؛ فقط متن یادداشت‌ها و کارهایی که خودت می‌نویسی، وقتی هوش مصنوعی روشنه."), style = MaterialTheme.typography.labelSmall, color = g.textDim)
                }
            }
        },
        confirmButton = {
            if (isPro) TextButton(onClick = {
                val fixedBase = AiClient.normalizeBase(base)
                repo.prefs.update {
                    it.copy(
                        aiOn = on,
                        aiBaseUrl = fixedBase,
                        aiKey = key.trim(),
                        aiModel = model.trim().ifBlank { if (AiClient.isAban(fixedBase)) AiClient.ABAN_MODEL else AiClient.DEFAULT_MODEL },
                    )
                }
                onClose()
            }) { Text(t("ذخیره")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("بستن")) } },
    )
}

/** A Persian sentence for a failed connection test (the key itself is never shown or sent anywhere else). */
@Composable
private fun aiProblemText(r: AiClient.CheckResult): String {
    val tail = if (r.detail.isNotBlank()) " (" + r.detail.take(120) + ")" else ""
    return when (r.problem) {
        AiClient.Problem.EMPTY -> t("آدرس API یا کلید API خالیه.")
        AiClient.Problem.AUTH -> t("کلید API قبول نشد (401/403). کلید رو دوباره از پنل سرویس کپی کن.")
        AiClient.Problem.NOT_FOUND -> t("آدرس API یا نام مدل پیدا نشد (404). آدرس پایه باید مثل https://api.aban.ai/v1 باشه.")
        AiClient.Problem.RATE -> t("اعتبار کلید تمام شده یا تعداد درخواست‌ها زیاده (429).")
        AiClient.Problem.BAD_REQUEST -> t("سرور درخواست رو قبول نکرد (400).") + tail
        AiClient.Problem.SERVER -> t("سرور سرویس خطا داد (5xx). کمی بعد دوباره امتحان کن.")
        AiClient.Problem.TIMEOUT -> t("سرور جواب نداد؛ وقت تمام شد. اینترنت یا آدرس API رو چک کن.")
        AiClient.Problem.NETWORK -> t("به سرور وصل نشد؛ اینترنت یا آدرس API رو چک کن.") + tail
        AiClient.Problem.EMPTY_ANSWER -> t("سرور وصل شد ولی جواب خالی برگشت؛ شاید نام مدل اشتباهه.") + tail
        else -> t("خطای نامشخص: ") + r.detail.take(160)
    }
}

/** Shows a generated work report: copy, share, polish with AI, or keep it in the assistant's memory. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportDialog(text: String, world: String, period: String, aiReady: Boolean, busy: Boolean, onPolish: () -> Unit, onSave: () -> Unit, onClose: () -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("گزارش کار") + "  ·  " + t(period)) },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t(world), style = MaterialTheme.typography.labelMedium, color = g.accent)
                Text(text, style = MaterialTheme.typography.bodySmall, color = g.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(t("کپی"), false, {
                        context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("report", text))
                        Toast.makeText(context, t("کپی شد"), Toast.LENGTH_SHORT).show()
                    }, icon = Icons.Rounded.ContentCopy)
                    GlassChip(t("اشتراک"), false, {
                        runCatching {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), t("فرستادن گزارش")))
                        }
                    }, icon = Icons.Rounded.Share)
                    if (aiReady) GlassChip(if (busy) t("دارم مرتب می‌کنم…") else t("مرتب‌سازی با AI"), false, onPolish, icon = Icons.Rounded.AutoAwesome)
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onSave) { Text(t("ذخیره در حافظه")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(t("بستن")) } },
    )
}
