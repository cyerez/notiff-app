/* Web app core: hash router, top bar + tab bar, event delegation, theme, prices, backup, service worker. */
(function () {
  'use strict';
  var SG = window.SG, J = SG.J, F = SG.F, L = SG.L, UI = SG.UI, Store = SG.Store, Views = SG.Views, Forms = SG.Forms, icon = UI.icon;

  var ui = { txYm: 0, txQuery: '', budgetYm: 0, calYm: 0, calSel: 0, debtsTab: 'debts', id: '' };
  SG.App = { ui: ui };

  var TABS = [
    { id: 'home', route: '#/home', label: 'خانه', icon: 'home' },
    { id: 'tx', route: '#/tx', label: 'تراکنش‌ها', icon: 'tx' },
    { id: 'plans', route: '#/plans', label: 'قسط و قبض', icon: 'plans' },
    { id: 'debts', route: '#/debts', label: 'بدهی و چک', icon: 'users' },
    { id: 'more', route: '#/more', label: 'بیشتر', icon: 'more' }
  ];

  var viewEl = document.getElementById('view');
  var topEl = document.getElementById('topbar');
  var tabEl = document.getElementById('tabbar');
  var lastHash = '';

  function intOr(v, d) { var n = parseInt(v, 10); return isFinite(n) && n > 0 ? n : d; }

  function parseHash() {
    var h = (location.hash || '').replace(/^#\/?/, '');
    var qi = h.indexOf('?');
    var path = qi >= 0 ? h.slice(0, qi) : h;
    var qs = qi >= 0 ? h.slice(qi + 1) : '';
    var parts = path.split('/').filter(Boolean).map(function (p) { try { return decodeURIComponent(p); } catch (e) { return p; } });
    var q = {};
    qs.split('&').forEach(function (kv) {
      if (!kv) return;
      var i = kv.indexOf('=');
      var k = i >= 0 ? kv.slice(0, i) : kv, v = i >= 0 ? kv.slice(i + 1) : '';
      try { q[decodeURIComponent(k)] = decodeURIComponent(v.replace(/\+/g, ' ')); } catch (e) { /* ignore */ }
    });
    return { parts: parts.length ? parts : ['home'], q: q };
  }

  function render() {
    var st = Store.get();
    var r = parseHash();
    var name = r.parts[0];
    var today = J.today(), t = J.ofDay(today), curYm = J.ymOf(t.jy, t.jm);
    var v;
    switch (name) {
      case 'tx': ui.txYm = intOr(r.q.ym, curYm); v = Views.tx(ui, st); break;
      case 'plans': v = Views.plans(ui, st); break;
      case 'debts': ui.debtsTab = (r.q.tab === 'cheques' || r.q.tab === 'goals') ? r.q.tab : (ui.debtsTab && !r.q.tab && lastHash.indexOf('#/debts') === 0 ? ui.debtsTab : 'debts'); v = Views.debts(ui, st); break;
      case 'accounts': v = Views.accounts(ui, st); break;
      case 'account': ui.id = r.parts[1] || ''; v = Views.account(ui, st); break;
      case 'budget': ui.budgetYm = intOr(r.q.ym, curYm); v = Views.budget(ui, st); break;
      case 'prices': v = Views.prices(ui, st); break;
      case 'calendar': {
        var ym = intOr(r.q.ym, curYm);
        ui.calYm = ym;
        var d0 = J.ofDay(r.q.d ? intOr(r.q.d, 0) : 0);
        ui.calSel = r.q.d && d0.jy * 100 + d0.jm === ym ? intOr(r.q.d, 0) : 0;
        v = Views.calendar(ui, st); break;
      }
      case 'tasks': v = Views.tasks(ui, st); break;
      case 'settings': v = Views.settings(ui, st); break;
      case 'more': v = Views.more(ui, st); break;
      default: name = 'home'; v = Views.home(ui, st); break;
    }
    var isMain = TABS.some(function (tb) { return tb.id === v.tab; });
    var tab = isMain ? v.tab : '';
    var back = v.back || (isMain ? null : '#/more');
    var end = v.end || (v.tab === 'home' ? '<a class="icon-btn" href="#/settings" aria-label="تنظیمات">' + icon('settings') + '</a>' : '');
    topEl.innerHTML = (back ? '<a class="icon-btn" href="' + back + '" aria-label="بازگشت">' + icon('chevron') + '</a>' : (v.brand ? '<img class="top-logo" src="../assets/cow-cut.png" alt="">' : '')) +
      '<h1 class="top-title' + (v.brand ? ' brand' : '') + '">' + F.esc(v.title) + '</h1><span class="spacer"></span>' + end;
    viewEl.innerHTML = v.html;
    document.title = (v.brand ? '' : v.title + ' · ') + 'شاخ گاو';
    tabEl.hidden = !isMain;
    if (isMain) {
      tabEl.innerHTML = TABS.map(function (tb) {
        var on = tb.id === tab;
        return '<a class="tab' + (on ? ' on' : '') + '" href="' + tb.route + '"' + (on ? ' aria-current="page"' : '') + '>' + icon(tb.icon) + '<span>' + tb.label + '</span></a>';
      }).join('');
    }
    bindView(name);
  }

  function bindView(name) {
    if (name === 'tx') {
      var s = document.getElementById('tx-search');
      if (s) {
        var onSearch = function () {
          ui.txQuery = s.value;
          var list = document.getElementById('tx-list');
          if (list) list.innerHTML = Views.txListHtml(Store.get(), ui.txYm, ui.txQuery, J.today());
        };
        s.addEventListener('input', onSearch);
        UI.attachVoice(document.getElementById('tx-search-mic'), s, 'text');
      }
    }
  }

  // ---------- actions (event delegation) ----------

  function find(list, id) { for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i]; return null; }

  document.addEventListener('click', function (e) {
    var el = e.target.closest('[data-act]');
    if (!el || el.disabled) return;
    var act = el.getAttribute('data-act');
    var id = el.getAttribute('data-id') || '';
    var st = Store.get();
    switch (act) {
      case 'tx-new': Forms.tx(null, el.getAttribute('data-type') || 'out', el.getAttribute('data-account') || ''); break;
      case 'tx-edit': { var t = find(st.tx, id); if (t) Forms.tx(t); break; }
      case 'account-new': Forms.account(null); break;
      case 'account-edit': { var a = find(st.accounts, id); if (a) Forms.account(a); break; }
      case 'account-up': moveAccount(id, -1); break;
      case 'account-down': moveAccount(id, 1); break;
      case 'plan-new': Forms.plan(el.getAttribute('data-kind') === 'bill' ? 'bill' : 'installment', null); break;
      case 'plan-edit': { var b = find(st.bills, id); if (b) Forms.plan(b.kind, b); break; }
      case 'plan-pay': Forms.pay(id); break;
      case 'plan-del': {
        var pb = find(st.bills, id);
        if (pb) UI.confirmSheet({
          title: 'حذف «' + pb.title + '»؟', text: 'قسط یا قبض از لیست پاک می‌شود. تراکنش‌های پرداخت‌شده‌اش سر جایشان می‌مانند.', okLabel: 'حذف کن', danger: true,
          onOk: function () { Store.commit(function (s) { s.bills = s.bills.filter(function (x) { return x.id !== id; }); }); UI.toast('حذف شد'); }
        });
        break;
      }
      case 'debt-new': Forms.debt(null); break;
      case 'debt-edit': { var d = find(st.debts, id); if (d) Forms.debt(d); break; }
      case 'debt-toggle': {
        var open = false;
        Store.commit(function (s) { var x = find(s.debts, id); if (x) { x.settled = !x.settled; open = !x.settled; } });
        UI.toast(open ? 'دوباره باز شد' : 'تسویه شد ✓');
        break;
      }
      case 'cheque-new': Forms.cheque(null); break;
      case 'cheque-edit': { var c = find(st.cheques, id); if (c) Forms.cheque(c); break; }
      case 'goal-new': Forms.goal(null); break;
      case 'goal-edit': { var g = find(st.goals, id); if (g) Forms.goal(g); break; }
      case 'goal-add': Forms.goalAdd(id); break;
      case 'goal-del': {
        var gd = find(st.goals, id);
        if (gd) UI.confirmSheet({
          title: 'حذف هدف؟', text: 'هدف «' + gd.title + '» حذف می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { Store.commit(function (s) { s.goals = s.goals.filter(function (x) { return x.id !== id; }); }); UI.toast('حذف شد'); }
        });
        break;
      }
      case 'budget-new': Forms.budget(null); break;
      case 'budget-edit': { var l = find(st.budget, id); if (l) Forms.budget(l); break; }
      case 'task-new': Forms.task(null); break;
      case 'task-edit': { var tk = find(st.tasks, id); if (tk) Forms.task(tk); break; }
      case 'task-toggle': {
        var nowDone = false;
        Store.commit(function (s) { var x = find(s.tasks, id); if (x) { x.done = !x.done; nowDone = x.done; } });
        if (nowDone) UI.toast('انجام شد ✓');
        break;
      }
      case 'debts-tab': ui.debtsTab = el.getAttribute('data-tab') || 'debts'; render(); break;
      case 'prices-refresh': fetchPrices(true); break;
      case 'theme': Store.commit(function (s) { s.settings.theme = el.getAttribute('data-v') || 'auto'; }); break;
      case 'export': exportBackup(); break;
      case 'import': { var f = document.getElementById('import-file'); if (f) f.click(); break; }
      case 'clear-all':
        UI.confirmSheet({
          title: 'پاک کردن همهٔ داده‌ها؟', text: 'همهٔ حساب‌ها، تراکنش‌ها، اقساط، بدهی‌ها و کارها برای همیشه از این مرورگر پاک می‌شوند. اگر لازم داری اول پشتیبان بگیر.', okLabel: 'همه را پاک کن', danger: true,
          onOk: function () { Store.clearAll(); ui.txQuery = ''; ui.txYm = 0; ui.budgetYm = 0; ui.calYm = 0; ui.calSel = 0; location.hash = '#/home'; render(); UI.toast('همهٔ داده‌ها پاک شد'); }
        });
        break;
    }
  });

  document.addEventListener('change', function (e) {
    if (e.target && e.target.id === 'import-file') {
      var file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (!file) return;
      var reader = new FileReader();
      reader.onload = function () {
        try {
          var obj = JSON.parse(String(reader.result || ''));
          Store.replaceState(obj);
          UI.toast('پشتیبان بازگردانی شد ✓');
        } catch (err) {
          UI.toast('این فایل پشتیبان شاخ گاو نیست یا خراب است.', 'error');
        }
      };
      reader.onerror = function () { UI.toast('فایل خوانده نشد.', 'error'); };
      reader.readAsText(file);
    }
  });

  function moveAccount(id, dir) {
    Store.commit(function (s) {
      var list = s.accounts.slice().sort(function (a, b) { return a.order - b.order || a.created - b.created; });
      var i = -1;
      for (var k = 0; k < list.length; k++) if (list[k].id === id) i = k;
      var j = i + dir;
      if (i < 0 || j < 0 || j >= list.length) return;
      var tmp = list[i]; list[i] = list[j]; list[j] = tmp;
      list.forEach(function (a, n) { a.order = n; });
      s.accounts = list;
    });
  }

  // ---------- backup ----------

  function exportBackup() {
    try {
      var json = Store.exportJson();
      var blob = new Blob([json], { type: 'application/json' });
      var d = J.ofDay(J.today());
      var name = 'shakhegav-backup-' + d.jy + '-' + ('0' + d.jm).slice(-2) + '-' + ('0' + d.jd).slice(-2) + '.json';
      var url = URL.createObjectURL(blob);
      var a = document.createElement('a');
      a.href = url; a.download = name; a.style.display = 'none';
      document.body.appendChild(a);
      a.click();
      setTimeout(function () { URL.revokeObjectURL(url); a.remove(); }, 2000);
      UI.toast('فایل پشتیبان ساخته شد: ' + name);
    } catch (e) {
      UI.toast('خروجی گرفتن نشد.', 'error');
    }
  }

  // ---------- prices ----------

  var PRICE_KEYS = [
    { key: 'price_dollar_rl', label: 'دلار' },
    { key: 'geram18', label: 'طلا ۱۸' },
    { key: 'sekee', label: 'سکه امامی' }
  ];
  var MAX_AGE = 30 * 60 * 1000;
  var lastTry = 0, fetching = false;

  function maybeRefreshPrices(force) {
    var p = Store.get().settings.prices;
    if (fetching) return;
    if (!force && p.quotes.length && Date.now() - p.at < MAX_AGE) return;
    if (!force && Date.now() - lastTry < 60 * 1000) return;
    fetchPrices(false);
  }

  function fetchPrices(manual) {
    if (fetching) return;
    fetching = true; lastTry = Date.now();
    if (manual) UI.toast('در حال گرفتن قیمت‌ها…');
    var ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
    var to = setTimeout(function () { if (ctrl) ctrl.abort(); }, 12000);
    fetch('/api/prices', { signal: ctrl ? ctrl.signal : undefined, headers: { Accept: 'application/json' }, cache: 'no-store' })
      .then(function (r) { if (!r.ok) throw new Error('http ' + r.status); return r.json(); })
      .then(function (data) {
        var cur = data && data.current;
        if (!cur) throw new Error('bad');
        var quotes = [];
        PRICE_KEYS.forEach(function (k) {
          var o = cur[k.key];
          if (!o) return;
          var p = parseInt(String(o.p || '').replace(/,/g, '').split('.')[0], 10);
          if (!(p > 0)) return;
          var dp = Math.abs(parseFloat(o.dp) || 0);
          var d = parseFloat(o.d) || 0;
          var down = String(o.dt || '').toLowerCase() === 'low' || d < 0;
          quotes.push({ key: k.key, label: k.label, rial: p, changePct: down ? -dp : dp });
        });
        if (!quotes.length) throw new Error('empty');
        clearTimeout(to);
        fetching = false;
        Store.commit(function (s) { s.settings.prices = { at: Date.now(), quotes: quotes }; });
        if (manual) UI.toast('قیمت‌ها به‌روز شد ✓');
      })
      .catch(function () {
        clearTimeout(to);
        fetching = false;
        if (manual) UI.toast('قیمت‌ها در دسترس نیست؛ اینترنت را چک کن و دوباره امتحان کن.', 'error');
      });
  }

  // ---------- theme ----------

  var mq = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
  function applyTheme() {
    var pref = Store.get().settings.theme;
    var dark = pref === 'dark' || (pref === 'auto' && mq && mq.matches);
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', dark ? '#14111C' : '#FBF7EA');
  }
  if (mq) {
    if (mq.addEventListener) mq.addEventListener('change', applyTheme); else if (mq.addListener) mq.addListener(applyTheme);
  }

  // ---------- welcome (first run) ----------

  function maybeWelcome() {
    var st = Store.get();
    if (st.settings.seenWelcome) return;
    if (st.accounts.length || st.tx.length || st.bills.length || st.debts.length) return;
    UI.openSheet({
      title: 'به شاخ گاو خوش آمدی 🐄',
      body: '<ul class="welcome-list">' +
        '<li><span class="w-ic">' + icon('wallet') + '</span><div><b>همه‌چیز روی همین دستگاه می‌مونه</b><p>بدون ثبت‌نام؛ داده‌ها در همین مرورگر ذخیره می‌شوند و از تنظیمات می‌توانی فایل پشتیبان بگیری.</p></div></li>' +
        '<li><span class="w-ic">' + icon('phone') + '</span><div><b>مثل اپ روی صفحهٔ خانه</b><p>در آیفون: سافاری ← دکمهٔ اشتراک‌گذاری ← «افزودن به صفحهٔ اصلی». در اندروید: منوی کروم ← «افزودن به صفحهٔ اصلی».</p></div></li>' +
        '<li><span class="w-ic">' + (UI.voiceAvailable() ? icon('mic') : '⌨️') + '</span><div><b>بنویس یا بگو</b><p>' + (UI.voiceAvailable() ? 'کنار کادر مبلغ و یادداشت، دکمهٔ میکروفون هست؛ بگو «دویست و پنجاه هزار» تا خودش بنویسد.' : 'مبالغ را می‌توانی مثل «۲۵۰ هزار» یا «۲٫۵ میلیون» هم بنویسی.') + '</p></div></li>' +
        '</ul>' +
        '<div class="sheet-actions"><span class="spacer"></span><button type="button" class="btn ghost" data-sheet-close>بعداً</button><button type="button" class="btn primary" id="welcome-go">شروع کنیم</button></div>',
      onMount: function (panel, handle) {
        panel.querySelector('#welcome-go').addEventListener('click', function () {
          Store.commit(function (s) { s.settings.seenWelcome = true; });
          handle.close();
          Forms.account(null);
        });
      },
      onClose: function () {
        var s = Store.get();
        if (!s.settings.seenWelcome) Store.commit(function (x) { x.settings.seenWelcome = true; });
      }
    });
  }

  // ---------- boot ----------

  function onHashChange() {
    if (UI.isSheetOpen()) UI.closeSheet();
    var h = location.hash;
    var sameParams = h.split('?')[0] === lastHash.split('?')[0];
    lastHash = h;
    render();
    if (!sameParams) window.scrollTo(0, 0);
    else window.scrollTo(0, 0);
  }

  Store.subscribe(function () { applyTheme(); render(); });

  if (!location.hash) location.hash = '#/home';
  lastHash = location.hash;
  applyTheme();
  render();
  window.addEventListener('hashchange', function () {
    var h = location.hash;
    lastHash = h;
    if (UI.isSheetOpen()) UI.closeSheet();
    render();
    window.scrollTo(0, 0);
  });
  setTimeout(maybeWelcome, 350);
  setTimeout(function () { maybeRefreshPrices(false); }, 800);
  document.addEventListener('visibilitychange', function () {
    if (!document.hidden) maybeRefreshPrices(false);
  });

  if ('serviceWorker' in navigator) {
    window.addEventListener('load', function () {
      navigator.serviceWorker.register('./sw.js').catch(function () { /* offline support is optional */ });
    });
  }
})();
