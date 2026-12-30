/* UI helpers shared by all screens: icons, bottom sheets, toast, confirm dialog and voice input. */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});
  var F = SG.F;

  var ICONS = {
    home: '<path d="M3 10.8 12 3.5l9 7.3V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
    tx: '<path d="M7 4v13m0 0-3-3m3 3 3-3M17 20V7m0 0-3 3m3-3 3 3"/>',
    plans: '<rect x="3.5" y="5" width="17" height="15" rx="2.5"/><path d="M3.5 10h17M8 3v4M16 3v4M8.5 14h2M13.5 14h2M8.5 17h2"/>',
    more: '<rect x="4" y="4" width="6.5" height="6.5" rx="1.6"/><rect x="13.5" y="4" width="6.5" height="6.5" rx="1.6"/><rect x="4" y="13.5" width="6.5" height="6.5" rx="1.6"/><rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.6"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    mic: '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21"/>',
    trash: '<path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/>',
    edit: '<path d="M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"/>',
    close: '<path d="M6 6l12 12M18 6 6 18"/>',
    check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
    refresh: '<path d="M20 12a8 8 0 1 1-2.3-5.6M20 4v5h-5"/>',
    download: '<path d="M12 4v11m0 0-4-4m4 4 4-4M5 19h14"/>',
    upload: '<path d="M12 16V5m0 0-4 4m4-4 4 4M5 19h14"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.2M12 19.3v2.2M4.6 4.6 6.2 6.2M17.8 17.8l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.6 19.4 6.2 17.8M17.8 6.2l1.6-1.6"/>',
    moon: '<path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z"/>',
    wallet: '<path d="M4 7.5A2.5 2.5 0 0 1 6.5 5H18v3M4 7.5V18a2 2 0 0 0 2 2h14V10H6.5A2.5 2.5 0 0 1 4 7.5z"/><circle cx="16.5" cy="15" r="1" fill="currentColor" stroke="none"/>',
    bank: '<path d="M3 9.5 12 4l9 5.5M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18"/>',
    card: '<rect x="3" y="5.5" width="18" height="13" rx="2.5"/><path d="M3 10h18M7 15h4"/>',
    cash: '<rect x="3" y="6" width="18" height="12" rx="2.5"/><circle cx="12" cy="12" r="2.6"/><path d="M6.5 9v.01M17.5 15v.01"/>',
    users: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 14.2a6 6 0 0 1 3.5 5.8"/>',
    target: '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r="1" fill="currentColor" stroke="none"/>',
    pie: '<path d="M12 3.5a8.5 8.5 0 1 0 8.5 8.5H12z"/><path d="M15 4.2A8.5 8.5 0 0 1 19.8 9H15z"/>',
    tag: '<path d="M3.5 12.2V4.5a1 1 0 0 1 1-1h7.7l8.3 8.3a1.4 1.4 0 0 1 0 2l-6.7 6.7a1.4 1.4 0 0 1-2 0z"/><circle cx="8" cy="8" r="1.3"/>',
    settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3h.1a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8v.1a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 7.8v.01"/>',
    chevron: '<path d="m9 5 7 7-7 7"/>',
    up: '<path d="m5 15 7-7 7 7"/>',
    down: '<path d="m5 9 7 7 7-7"/>',
    phone: '<rect x="6" y="2.5" width="12" height="19" rx="2.5"/><path d="M10.5 18.5h3"/>',
    calendar: '<rect x="3.5" y="5" width="17" height="15" rx="2.5"/><path d="M3.5 10h17M8 3v4M16 3v4"/>',
    check2: '<rect x="3.5" y="3.5" width="17" height="17" rx="4"/><path d="m8 12.3 2.8 2.8L16 9.5"/>',
    chevronLeft: '<path d="m15 5-7 7 7 7"/>',
    note: '<path d="M5 4h14v16H5zM8.5 9h7M8.5 13h7M8.5 17h4"/>',
    bell: '<path d="M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0"/>'
  };

  function icon(name, cls) {
    return '<svg class="ic' + (cls ? ' ' + cls : '') + '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + (ICONS[name] || '') + '</svg>';
  }

  var toastTimer = null;
  function toast(msg, type) {
    var el = document.getElementById('toast');
    if (!el) return;
    el.textContent = msg;
    el.className = 'toast show' + (type ? ' ' + type : '');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.className = 'toast'; }, 3200);
  }

  // ---------- bottom sheets ----------

  var openSheetEl = null;
  function sheetRoot() { return document.getElementById('sheet-root'); }

  /**
   * Opens a bottom sheet. opts: { title, body (HTML), className, onMount(root), onClose }.
   * Returns { root, close }.
   */
  function openSheet(opts) {
    closeSheet(true);
    var root = sheetRoot();
    root.innerHTML =
      '<div class="scrim" data-sheet-scrim></div>' +
      '<section class="sheet ' + (opts.className || '') + '" role="dialog" aria-modal="true" aria-label="' + F.esc(opts.title || '') + '">' +
      '<header class="sheet-head"><h2>' + F.esc(opts.title || '') + '</h2>' +
      '<button type="button" class="icon-btn" data-sheet-close aria-label="بستن">' + icon('close') + '</button></header>' +
      '<div class="sheet-body" id="sheet-body">' + (opts.body || '') + '</div></section>';
    document.documentElement.classList.add('sheet-open');
    var scrim = root.querySelector('[data-sheet-scrim]');
    var panel = root.querySelector('.sheet');
    openSheetEl = { root: panel, close: function () { closeSheet(); }, onClose: opts.onClose };
    scrim.addEventListener('click', function () { closeSheet(); });
    panel.addEventListener('click', function (e) { if (e.target.closest('[data-sheet-close]')) closeSheet(); });
    requestAnimationFrame(function () { root.classList.add('open'); });
    if (opts.onMount) opts.onMount(panel, openSheetEl);
    return openSheetEl;
  }

  function closeSheet(silent) {
    var root = sheetRoot();
    if (!root || !root.innerHTML.trim()) { openSheetEl = null; return; }
    var prev = openSheetEl;
    root.classList.remove('open');
    document.documentElement.classList.remove('sheet-open');
    openSheetEl = null;
    setTimeout(function () {
      if (!openSheetEl) root.innerHTML = '';
    }, silent ? 0 : 180);
    if (prev && prev.onClose && !silent) { try { prev.onClose(); } catch (e) { console.error(e); } }
  }

  function isSheetOpen() { return !!openSheetEl; }

  /** A confirm dialog in a sheet. opts: { title, text, okLabel, cancelLabel, danger, onOk } */
  function confirmSheet(opts) {
    openSheet({
      title: opts.title || 'مطمئنی؟',
      body: '<p class="sheet-text">' + F.esc(opts.text || '') + '</p>' +
        '<div class="sheet-actions">' +
        '<button type="button" class="btn ghost" data-sheet-close>' + F.esc(opts.cancelLabel || 'بی‌خیال') + '</button>' +
        '<button type="button" class="btn ' + (opts.danger ? 'danger' : 'primary') + '" data-ok>' + F.esc(opts.okLabel || 'بله') + '</button>' +
        '</div>',
      onMount: function (root, h) {
        root.querySelector('[data-ok]').addEventListener('click', function () {
          h.close();
          opts.onOk && opts.onOk();
        });
      }
    });
  }

  // ---------- voice input (Web Speech API) ----------

  function speechCtor() {
    return window.SpeechRecognition || window.webkitSpeechRecognition || null;
  }
  function voiceAvailable() { return !!speechCtor(); }

  var WORD_NUM = {
    صفر: 0, یک: 1, 'یه': 1, 'یک': 1, دو: 2, سه: 3, چهار: 4, چار: 4, پنج: 5, شش: 6, شیش: 6, هفت: 7, هشت: 8, نه: 9, ده: 10,
    یازده: 11, دوازده: 12, سیزده: 13, چهارده: 14, پانزده: 15, پونزده: 15, شانزده: 16, هفده: 17, هجده: 18, نوزده: 19,
    بیست: 20, سی: 30, چهل: 40, پنجاه: 50, شصت: 60, هفتاد: 70, هشتاد: 80, نود: 90,
    صد: 100, یکصد: 100, دویست: 200, سیصد: 300, چهارصد: 400, پانصد: 500, پونصد: 500, ششصد: 600, هفتصد: 700, هشتصد: 800, نهصد: 900,
    نیم: 0.5, ربع: 0.25
  };
  var WORD_MULT = { هزار: 1e3, میلیون: 1e6, میلیارد: 1e9, 'م': 1e6, 'ک': 1e3 };

  /** "دویست و پنجاه هزار" / "۲۵۰ هزار تومان" → 250000. Falls back to parseAmount. */
  function spokenAmount(text) {
    var t = F.en(text || '').replace(/[،,]/g, ' ').replace(/تومان|تومن|ریال/g, ' ').trim();
    var tokens = t.split(/\s+/).filter(Boolean);
    var total = 0, current = 0, sawWord = false;
    for (var i = 0; i < tokens.length; i++) {
      var w = tokens[i];
      if (w === 'و' || w === 'وُ') continue;
      if (WORD_MULT[w] != null || w === 'هزارم' || (i > 0 && /^[0-9]+$/.test(tokens[i - 1]) && (w === 'میلیون' || w === 'هزار' || w === 'میلیارد'))) {
        var m = WORD_MULT[w] || 0;
        if (!m) continue;
        if (current === 0) current = 1;
        total += current * m;
        current = 0;
        continue;
      }
      if (WORD_NUM[w] != null) {
        sawWord = true;
        current += WORD_NUM[w];
        continue;
      }
      if (/^[0-9]+([.][0-9]+)?$/.test(w)) {
        current += parseFloat(w);
        continue;
      }
      // mixed like "۲۵۰هزار"
      var mm = w.match(/^([0-9]+)(هزار|میلیون|میلیارد)$/);
      if (mm) { total += parseFloat(mm[1]) * WORD_MULT[mm[2]]; continue; }
    }
    total += current;
    if (sawWord || total > 0) return Math.round(total);
    return F.parseAmount(text);
  }

  /**
   * Wires a mic button to a target input.
   * mode: 'amount' (parses spoken numbers into a plain number) or 'text' (appends the transcript).
   */
  function attachVoice(btn, target, mode) {
    if (!btn) return;
    if (!voiceAvailable()) { btn.hidden = true; return; }
    var rec = null, listening = false;
    btn.addEventListener('click', function (e) {
      e.preventDefault();
      if (listening && rec) { try { rec.stop(); } catch (err) { /* ignore */ } return; }
      var SR = speechCtor();
      rec = new SR();
      rec.lang = 'fa-IR';
      rec.interimResults = false;
      rec.maxAlternatives = 1;
      listening = true;
      btn.classList.add('listening');
      btn.setAttribute('aria-pressed', 'true');
      rec.onresult = function (ev) {
        var txt = (ev.results && ev.results[0] && ev.results[0][0] && ev.results[0][0].transcript) || '';
        txt = txt.trim();
        if (!txt) return;
        if (mode === 'amount') {
          var n = spokenAmount(txt);
          if (n > 0) target.value = String(n);
          else { toast('عدد را نفهمیدم؛ دوباره بگو.', 'error'); return; }
        } else {
          target.value = (target.value ? target.value.trim() + ' ' : '') + txt;
        }
        target.dispatchEvent(new Event('input', { bubbles: true }));
      };
      rec.onerror = function (ev) {
        var err = ev && ev.error;
        if (err === 'not-allowed' || err === 'service-not-allowed') toast('اجازهٔ میکروفون را به مرورگر بده.', 'error');
        else if (err === 'audio-capture') toast('میکروفونی پیدا نشد.', 'error');
        else if (err !== 'aborted' && err !== 'no-speech') toast('صدا را نگرفتم؛ دوباره امتحان کن.', 'error');
      };
      rec.onend = function () {
        listening = false;
        btn.classList.remove('listening');
        btn.removeAttribute('aria-pressed');
      };
      try { rec.start(); } catch (err) { listening = false; btn.classList.remove('listening'); }
    });
  }

  SG.UI = {
    icon: icon, toast: toast, openSheet: openSheet, closeSheet: closeSheet, isSheetOpen: isSheetOpen,
    confirmSheet: confirmSheet, voiceAvailable: voiceAvailable, attachVoice: attachVoice, spokenAmount: spokenAmount
  };
})();
