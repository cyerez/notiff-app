package com.rez.notif

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.rez.notif.security.AppLock
import com.rez.notif.security.WalletVault
import com.rez.notif.sms.HeadlessSmsSendService
import com.rez.notif.sms.SmsNotifier
import com.rez.notif.ui.AppRoot
import com.rez.notif.ui.OpenRequests
import com.rez.notif.ui.Screen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AppRoot() }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** Opens a conversation for a tapped SMS notification, or for "send message" from another app. */
    private fun handle(intent: Intent?) {
        intent ?: return
        intent.getLongExtra(com.rez.notif.notif.Reminders.EXTRA_ITEM, 0L).takeIf { it > 0 }?.let {
            intent.removeExtra(com.rez.notif.notif.Reminders.EXTRA_ITEM)
            OpenRequests.openItem(it)
            return
        }
        if (intent.hasExtra(com.rez.notif.widget.CalendarWidget.EXTRA_CALENDAR)) {
            val add = intent.getBooleanExtra(com.rez.notif.widget.CalendarWidget.EXTRA_CALENDAR, false)
            intent.removeExtra(com.rez.notif.widget.CalendarWidget.EXTRA_CALENDAR)
            OpenRequests.open(Screen.Calendar(add))
            return
        }
        if (intent.getBooleanExtra(com.rez.notif.notif.LedgerAsk.EXTRA_OPEN_LEDGER, false)) {
            intent.removeExtra(com.rez.notif.notif.LedgerAsk.EXTRA_OPEN_LEDGER)
            OpenRequests.open(Screen.Ledger)
            return
        }
        intent.getStringExtra(SmsNotifier.EXTRA_ADDRESS)?.let {
            intent.removeExtra(SmsNotifier.EXTRA_ADDRESS)
            OpenRequests.open(Screen.Conversation(it))
            return
        }
        // A shared picture (S Pen Smart select → Share → "Picture to text").
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            @Suppress("DEPRECATION")
            val uri = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM) ?: intent.clipData?.getItemAt(0)?.uri ?: return
            OpenRequests.open(Screen.Ocr(uri.toString()))
            return
        }
        // Text shared from another app (a message, a note, a browser page) → the work assistant reads it as a task.
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/plain") == true) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
            OpenRequests.open(Screen.Tasks(prefill = text.trim().take(1500)))
            return
        }
        if (intent.action == Intent.ACTION_SENDTO || intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_VIEW) {
            val to = HeadlessSmsSendService.recipients(intent.data).firstOrNull() ?: return
            val draft = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
            OpenRequests.open(Screen.Conversation(to, draft))
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onReturn(NotifApp.repo(this).prefs.current.relock)
        // While the lock is on, the recent-apps preview stays blank.
        // Android 13+ only (the app also runs on 12, where this call would crash).
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!NotifApp.repo(this).prefs.current.appLock)
    }

    override fun onDestroy() {
        // Closed for real (swiped away from recent apps), not just rotated: lock again.
        if (isFinishing && !isChangingConfigurations) AppLock.lockNow()
        super.onDestroy()
    }

    override fun onStop() {
        AppLock.onLeave()
        WalletVault.lock()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Pro: the weekly auto backup, if it is due.
        val app = applicationContext
        Thread { kotlinx.coroutines.runBlocking { runCatching { com.rez.notif.backup.AutoBackup.runIfDue(app) } } }.start()
        // Widget prices: refresh when the saved ones are older than 30 minutes (no-op otherwise); a success redraws the widget.
        Thread { runCatching { com.rez.notif.data.PriceStore.refreshIfOld(app) } }.start()
        // Catch SMS that arrived while the app was not running (for example right after a reboot).
        val repo = NotifApp.repo(this)
        if (!repo.prefs.current.firstScanDone) return
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // Contacts may have changed while the app was closed.
                com.rez.notif.sms.ContactNames.refresh(this@MainActivity)
            }
            if (hasSmsPermission()) runCatching { repo.syncSms() }
            // One time after the update: only bank and installment/bill SMS stay; the rest are hidden from this app.
            if (!repo.prefs.current.smsPruned) runCatching {
                repo.pruneNonMoneySms()
                repo.prefs.update { it.copy(smsPruned = true) }
            }
            runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.ensureLearner() } }
        }
    }

    private fun hasSmsPermission() =
        checkSelfPermission(android.Manifest.permission.READ_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
