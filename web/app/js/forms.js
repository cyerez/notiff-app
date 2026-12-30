/* Bottom-sheet forms: transactions, accounts, installments/bills, payments, debts, cheques, goals, budget, tasks. */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});
  var J = SG.J, F = SG.F, L = SG.L, UI = SG.UI, Store = SG.Store, icon = UI.icon;

  function esc(s) { return F.esc(s); }
  function $(id) { return document.getElementById(id); }

  // ---------- building blocks ----------

  function field(label, control, hint) {
    return '<div class="field"><label class="field-label" for="' + (control.match(/id="([^"]+)"/) || ['', ''])[1] + '">' + label + '</label>' + control +
      (hint ? '<small class="hint">' + hint + '</small>' : '') + '</div>';
  }
  function group(label, control, hint) {
    return '<div class="field"><span class="field-label">' + label + '</span>' + control + (hint ? '<small class="hint">' + hint + '</small>' : '') + '</div>';
  }
  function micBtn(id, label) {
    return '<button type="button" class="icon-btn mic" id="' + id + '-mic" aria-label="' + (label || 'گفتن با صدا') + '" aria-pressed="false">' + icon('mic') + '</button>';
  }
  function inputText(id, value, placeholder, opts) {
    opts = opts || {};
    return '<div class="input-wrap"><input id="' + id + '" class="input' + (opts.cls ? ' ' + opts.cls : '') + '" type="text" autocomplete="off" placeholder="' + esc(placeholder || '') + '" value="' + esc(value == null ? '' : value) + '"' +
      (opts.maxlength ? ' maxlength="' + opts.maxlength + '"' : '') + (opts.inputmode ? ' inputmode="' + opts.inputmode + '"' : '') + '>' +
      (opts.mic ? micBtn(id) : '') + '</div>';
  }
  function inputAmount(id, value, placeholder) {
    return '<div class="input-wrap amount-wrap"><input id="' + id + '" class="input amount" type="text" inputmode="decimal" autocomplete="off" placeholder="' + esc(placeholder || 'مثلاً ۲۵۰ هزار') + '" value="' + esc(value == null || value === 0 ? '' : value) + '">' +
      '<span class="suffix">تومان</span>' + micBtn(id, 'گفتن مبلغ') + '</div>';
  }
  function chips(group, options, selected, cls) {
    return '<div class="chips ' + (cls || '') + '" data-group="' + group + '" role="radiogroup">' +
      options.map(function (o) {
        return '<button type="button" role="radio" aria-checked="' + (String(o.v) === String(selected)) + '" class="chip' + (String(o.v) === String(selected) ? ' selected' : '') + '" data-v="' + esc(o.v) + '">' + esc(o.label) + '</button>';
      }).join('') + '</div><input type="hidden" id="g-' + group + '" value="' + esc(selected) + '">';
  }
  function selectHtml(id, options, selected) {
    return '<select id="' + id + '" class="input select">' + options.map(function (o) {
      return '<option value="' + esc(o.v) + '"' + (String(o.v) === String(selected) ? ' selected' : '') + '>' + esc(o.label) + '</option>';
    }).join('') + '</select>';
  }
  function yearOptions(center, back, fwd) {
    var out = [];
    for (var y = center - (back == null ? 2 : back); y <= center + (fwd == null ? 4 : fwd); y++) out.push({ v: y, label: F.fa(y) });
    return out;
  }
  function monthOptions() {
    return J.MONTHS.map(function (m, i) { return { v: i + 1, label: m }; });
  }
  function dayOptions(jy, jm, sel) {
    var n = J.daysInMonth(jy, jm), out = [];
    for (var d = 1; d <= Math.min(n, sel || n); d++) out.push({ v: d, label: F.fa(d) });
    return out;
  }
  /** Three selects (year, month, day) for a Jalaali date, prefilled with [day] (default today). */
  function dateRow(prefix, day) {
    if (!day) day = J.today();
    var d = J.ofDay(day);
    return '<div class="date-row" id="' + prefix + '-row">' +
      selectHtml(prefix + '-y', yearOptions(d.jy), d.jy) +
      selectHtml(prefix + '-m', monthOptions(), d.jm) +
      selectHtml(prefix + '-d', dayOptions(d.jy, d.jm, d.jd), d.jd) + '</div>';
  }
  function rebuildDays(prefix) {
    var y = +$(prefix + '-y').value, m = +$(prefix + '-m').value, dEl = $(prefix + '-d');
    var cur = +dEl.value || 1;
    var n = J.daysInMonth(y, m);
    var html = '';
    for (var d = 1; d <= n; d++) html += '<option value="' + d + '"' + (d === Math.min(cur, n) ? ' selected' : '') + '>' + F.fa(d) + '</option>';
    dEl.innerHTML = html;
  }
  function mountDate(prefix, onChange) {
    ['-y', '-m'].forEach(function (s) {
      var el = $(prefix + s);
      if (!el) return;
      el.addEventListener('change', function () { rebuildDays(prefix); if (onChange) onChange(); });
    });
    var dEl = $(prefix + '-d');
    if (dEl && onChange) dEl.addEventListener('change', onChange);
  }
  function readDate(prefix) {
    return J.toDay(+$(prefix + '-y').value, +$(prefix + '-m').value, +$(prefix + '-d').value);
  }
  function setDate(prefix, day) {
    var d = J.ofDay(day);
    $(prefix + '-y').value = String(d.jy);
    $(prefix + '-m').value = String(d.jm);
    rebuildDays(prefix);
    $(prefix + '-d').value = String(d.jd);
  }
  /** Optional date: a switch + hidden date row. */
  function optDate(prefix, label, day, defaultOn) {
    var on = day ? true : !!defaultOn;
    return '<div class="field"><label class="switch-row"><input type="checkbox" id="' + prefix + '-on" class="switch"' + (on ? ' checked' : '') + '><span>' + label + '</span></label>' +
      '<div id="' + prefix + '-wrap"' + (on ? '' : ' hidden') + ' style="margin-top:8px">' + dateRow(prefix, day || J.today()) + '</div></div>';
  }
  function mountOptDate(prefix) {
    var on = $(prefix + '-on'), wrap = $(prefix + '-wrap');
    on.addEventListener('change', function () { wrap.hidden = !on.checked; });
    mountDate(prefix);
  }
  function readOptDate(prefix) { return $(prefix + '-on').checked ? readDate(prefix) : 0; }

  function actions(okLabel, opts) {
    opts = opts || {};
    return '<div class="sheet-actions">' +
      (opts.del ? '<button type="button" class="btn outline danger" id="f-del">' + icon('trash') + '</button>' : '') +
      '<span class="spacer"></span>' +
      '<button type="button" class="btn ghost" data-sheet-close>بی‌خیال</button>' +
      '<button type="submit" class="btn primary" id="f-ok">' + esc(okLabel || 'ذخیره') + '</button></div>';
  }
  function openForm(title, body, onMount) {
    var h = UI.openSheet({
      title: title, className: 'form-sheet', body: '<form id="f" novalidate autocomplete="off">' + body + '</form>',
      onMount: function (panel, handle) {
        mountChips(panel);
        var form = panel.querySelector('#f');
        form.addEventListener('submit', function (e) { e.preventDefault(); });
        onMount(form, handle);
        var first = panel.querySelector('.sheet-body input:not([type=hidden]):not([type=checkbox]), .sheet-body select');
        if (first && !('ontouchstart' in window)) setTimeout(function () { try { first.focus({ preventScroll: true }); } catch (err) { /* ignore */ } }, 220);
      }
    });
    return h;
  }
  function mountChips(panel) {
    panel.addEventListener('click', function (e) {
      var c = e.target.closest('.chip[data-v]');
      if (!c) return;
      var wrap = c.closest('.chips[data-group]');
      if (!wrap) return;
      Array.prototype.forEach.call(wrap.querySelectorAll('.chip'), function (x) { x.classList.remove('selected'); x.setAttribute('aria-checked', 'false'); });
      c.classList.add('selected'); c.setAttribute('aria-checked', 'true');
      var hidden = $('g-' + wrap.getAttribute('data-group'));
      if (hidden) hidden.value = c.getAttribute('data-v');
    });
  }
  function bad(msg, el) {
    UI.toast(msg, 'error');
    if (el && el.focus) { try { el.focus(); } catch (e) { /* ignore */ } }
    if (el && el.scrollIntoView) el.scrollIntoView({ block: 'center', behavior: 'smooth' });
  }
  function commit(fn) { Store.commit(fn); }
  function findById(list, id) { for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i]; return null; }

  // ---------- transaction ----------

  function txForm(existing, type, accountId) {
    var st = Store.get();
    var txType = existing ? existing.type : (type === 'in' ? 'in' : 'out');
    var cat = existing ? existing.cat : (txType === 'in' ? 'salary' : 'food');
    var acc = existing ? existing.accountId : (accountId || (st.accounts[0] ? st.accounts[0].id : ''));
    var title = existing ? 'ویرایش تراکنش' : (txType === 'in' ? 'درآمد تازه' : 'هزینهٔ تازه');
    var accChips = st.accounts.length
      ? chips('acc', st.accounts.map(function (a) { return { v: a.id, label: a.name }; }), acc, 'wrap')
      : '<button type="button" class="btn ghost small" data-act="account-new">' + icon('plus') + ' اول یک حساب بساز</button><input type="hidden" id="g-acc" value="">';

    var body =
      '<div class="field"><div class="segmented" id="tx-type-seg" role="radiogroup" aria-label="نوع">' +
      '<button type="button" role="radio" data-txtype="out" aria-checked="' + (txType === 'out') + '" class="' + (txType === 'out' ? 'sel' : '') + '">هزینه</button>' +
      '<button type="button" role="radio" data-txtype="in" aria-checked="' + (txType === 'in') + '" class="' + (txType === 'in' ? 'sel' : '') + '">درآمد</button>' +
      '</div></div>' +
      field('مبلغ', inputAmount('f-amount', existing ? existing.amount : '')) +
      group('دسته', '<div id="cat-side">' + catChips(txType, cat) + '</div>') +
      group('از حساب', accChips) +
      field('تاریخ', dateRow('txd', existing ? existing.day : J.today()) + '<div class="quick-dates"><button type="button" class="chip small" data-qd="0">امروز</button><button type="button" class="chip small" data-qd="-1">دیروز</button><button type="button" class="chip small" data-qd="-2">۲ روز پیش</button></div>') +
      field('یادداشت (اختیاری)', inputText('f-note', existing ? existing.note : '', 'مثلاً نان سنگک، تاکسی، حقوق…', { mic: true })) +
      actions(existing ? 'ذخیره' : 'ثبت', { del: !!existing });

    openForm(title, body, function (form, handle) {
      mountDate('txd');
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      UI.attachVoice($('f-note-mic'), $('f-note'), 'text');
      form.querySelector('#tx-type-seg').addEventListener('click', function (e) {
        var b = e.target.closest('[data-txtype]');
        if (!b || b.classList.contains('sel')) return;
        txType = b.getAttribute('data-txtype');
        Array.prototype.forEach.call(form.querySelectorAll('[data-txtype]'), function (x) { x.classList.toggle('sel', x === b); x.setAttribute('aria-checked', x === b ? 'true' : 'false'); });
        cat = txType === 'in' ? 'salary' : 'food';
        $('cat-side').innerHTML = catChips(txType, cat);
      });
      form.querySelector('.quick-dates').addEventListener('click', function (e) {
        var b = e.target.closest('[data-qd]');
        if (b) setDate('txd', J.today() + parseInt(b.getAttribute('data-qd'), 10));
      });
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف تراکنش؟', text: 'این تراکنش از حساب و گزارش‌ها پاک می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.tx = s.tx.filter(function (x) { return x.id !== existing.id; }); }); UI.toast('تراکنش حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var amount = F.parseAmount($('f-amount').value);
        if (amount <= 0) return bad('مبلغ را درست وارد کن.', $('f-amount'));
        var day = readDate('txd');
        var note = $('f-note').value.trim();
        var c = $('g-cat').value;
        var a = $('g-acc') ? $('g-acc').value : '';
        commit(function (s) {
          if (existing) {
            var t = findById(s.tx, existing.id);
            if (t) { t.type = txType; t.amount = amount; t.cat = c; t.accountId = a; t.day = day; t.note = note; }
          } else {
            s.tx.push({ id: Store.uid(), type: txType, amount: amount, cat: c, accountId: a, day: day, note: note, planId: '', created: Date.now() });
          }
        });
        handle.close();
        UI.toast(existing ? 'تراکنش به‌روز شد' : 'ثبت شد');
      });
    });
  }
  function catChips(type, selected) {
    var list = type === 'in' ? L.INCOME_CATS : L.EXPENSE_CATS;
    return chips('cat', list.map(function (c) { return { v: c.id, label: c.emoji + ' ' + c.label }; }), selected, 'wrap');
  }

  // ---------- account ----------

  function accountForm(existing) {
    var st = Store.get();
    var body =
      field('نام حساب', inputText('f-name', existing ? existing.name : '', 'مثلاً کارت حقوق، نقدی کیف پول', { mic: true, maxlength: 40 })) +
      field('بانک', selectHtml('f-bank', L.BANKS.map(function (b) { return { v: b.id, label: b.name }; }), existing ? existing.bank : 'melli')) +
      group('نوع', chips('kind', [{ v: 'bank', label: 'حساب بانکی' }, { v: 'card', label: 'کارت بانکی' }, { v: 'cash', label: 'نقدی' }], existing ? existing.kind : 'bank')) +
      field('موجودی فعلی', inputAmount('f-initial', existing ? existing.initial : ''), 'همان مبلغی که الان توی حساب هست؛ تراکنش‌های بعدی خودشان کم و زیاد می‌کنند.' ) +
      actions(existing ? 'ذخیره' : 'افزودن حساب', { del: !!existing });

    openForm(existing ? 'ویرایش حساب' : 'حساب یا کارت جدید', body, function (form, handle) {
      UI.attachVoice($('f-name-mic'), $('f-name'), 'text');
      UI.attachVoice($('f-initial-mic'), $('f-initial'), 'amount');
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        var hasTx = Store.get().tx.some(function (t) { return t.accountId === existing.id; });
        if (hasTx) { UI.toast('این حساب تراکنش دارد؛ اول تراکنش‌هایش را حذف یا به حسابی دیگر منتقل کن.', 'error'); return; }
        UI.confirmSheet({
          title: 'حذف حساب؟', text: 'حساب «' + existing.name + '» حذف می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () {
            commit(function (s) { s.accounts = s.accounts.filter(function (a) { return a.id !== existing.id; }); });
            handle.close();
            UI.toast('حساب حذف شد');
          }
        });
      });
      form.addEventListener('submit', function () {
        var name = $('f-name').value.trim();
        if (!name) return bad('اسم حساب را بنویس.', $('f-name'));
        var initial = F.parseAmount($('f-initial').value);
        if ($('f-initial').value.trim() && isNaN(initial)) return bad('موجودی را درست وارد کن.', $('f-initial'));
        var bank = $('f-bank').value, kind = $('g-kind').value;
        commit(function (s) {
          if (existing) {
            var a = findById(s.accounts, existing.id);
            if (a) { a.name = name; a.bank = bank; a.kind = kind; a.initial = initial; }
          } else {
            var maxOrder = s.accounts.reduce(function (m, a) { return Math.max(m, a.order || 0); }, -1);
            s.accounts.push({ id: Store.uid(), name: name, bank: bank, kind: kind, initial: initial, order: maxOrder + 1, created: Date.now() });
          }
        });
        handle.close();
        UI.toast(existing ? 'حساب به‌روز شد' : 'حساب اضافه شد');
      });
    });
  }

  // ---------- installment / bill ----------

  function planForm(kind, existing) {
    var isInst = kind === 'installment';
    var today = J.today();
    var t = J.ofDay(today);
    var body =
      field(isInst ? 'نام قسط' : 'نام قبض', inputText('f-title', existing ? existing.title : '', isInst ? 'مثلاً وام مسکن، خرید یخچال' : 'مثلاً برق، گاز، اینترنت', { mic: true, maxlength: 60 })) +
      field(isInst ? 'مبلغ هر قسط' : 'مبلغ ماهانه', inputAmount('f-amount', existing ? existing.amount : '')) +
      (isInst
        ? group('تعداد اقساط', '<div class="input-wrap"><input id="f-total" class="input" type="text" inputmode="numeric" autocomplete="off" placeholder="مثلاً ۱۲ — خالی بگذار تا هر ماه ادامه داشته باشد" value="' + (existing && existing.total ? existing.total : '') + '"></div>') +
          field('تاریخ اولین قسط', dateRow('std', existing && existing.startDay ? existing.startDay : today))
        : group('روز سررسید در ماه', '<div class="input-wrap"><input id="f-day" class="input" type="text" inputmode="numeric" autocomplete="off" value="' + (existing ? existing.day : t.jd) + '"><span class="suffix">هر ماه</span></div>') +
          group('چند قسط مانده؟', '<div class="input-wrap"><input id="f-left" class="input" type="text" inputmode="numeric" autocomplete="off" placeholder="خالی = هر ماه بدون پایان" value="' + (existing && existing.remaining ? existing.remaining : '') + '"></div>', 'اگر قبض یا قسط تمام می‌شود، تعدادش را بنویس؛ با هر «ثبت پرداخت» یکی کم می‌شود.')) +
      '<div class="plan-summary" id="plan-summary" aria-live="polite"></div>' +
      field('یادداشت (اختیاری)', inputText('f-note', existing ? existing.note : '', 'مثلاً شمارهٔ قرارداد، شمارهٔ قبض…', { mic: true })) +
      actions(existing ? 'ذخیره' : (isInst ? 'افزودن قسط' : 'افزودن قبض'), { del: !!existing });

    openForm(existing ? (isInst ? 'ویرایش قسط' : 'ویرایش قبض') : (isInst ? 'قسط جدید' : 'قبض جدید'), body, function (form, handle) {
      UI.attachVoice($('f-title-mic'), $('f-title'), 'text');
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      UI.attachVoice($('f-note-mic'), $('f-note'), 'text');
      function updateSummary() {
        var el = $('plan-summary');
        var amount = F.parseAmount($('f-amount').value);
        if (isInst) {
          var total = parseInt(F.en($('f-total').value).replace(/[^0-9]/g, ''), 10) || 0;
          var start = readDate('std');
          var s = J.ofDay(start);
          var firstTxt = F.fa(s.jd) + ' ' + J.MONTHS[s.jm - 1] + ' ' + F.fa(s.jy);
          if (amount <= 0) { el.textContent = ''; return; }
          if (total > 0) {
            var last = L.dueDayOf(start, total - 1);
            var next = L.planState({ kind: 'installment', amount: amount, total: total, startDay: start }, J.today());
            el.innerHTML = '<b>' + F.fa(total) + ' قسط × ' + F.money(amount) + ' = ' + F.money(amount * total) + ' تومان</b>' +
              '<span>شروع ' + firstTxt + ' · آخرین قسط ' + F.fmtDay(last) + '</span>' +
              (next.done ? '<span>همهٔ این اقساط گذشته‌اند؛ تاریخ شروع را عوض کن.</span>' : '<span>قسط بعدی: ' + F.fa(next.nextNo) + ' از ' + F.fa(total) + ' · ' + F.relDay(next.nextDay) + ' (' + F.fmtDay(next.nextDay) + ')</span>');
            el.classList.toggle('warn', next.done);
          } else {
            el.innerHTML = '<b>هر ماه ' + F.money(amount) + ' تومان</b><span>از ' + firstTxt + ' به بعد، روز ' + F.fa(s.jd) + ' هر ماه</span>';
            el.classList.remove('warn');
          }
        } else {
          var day = Math.min(31, Math.max(1, parseInt(F.en($('f-day').value).replace(/[^0-9]/g, ''), 10) || 1));
          var left = parseInt(F.en($('f-left').value).replace(/[^0-9]/g, ''), 10) || 0;
          if (amount <= 0) { el.textContent = ''; return; }
          var nextD = L.nextOnDayOfMonth(day, J.today());
          el.innerHTML = '<b>روز ' + F.fa(day) + ' هر ماه</b><span>قسط بعدی: ' + F.relDay(nextD) + ' (' + F.fmtDay(nextD) + ')</span>' +
            (left > 0 ? '<span>' + F.fa(left) + ' قسط مونده · جمع ' + F.money(left * amount) + ' تومان</span>' : '<span>هر ماه بدون تاریخ پایان</span>');
          el.classList.remove('warn');
        }
      }
      ['f-amount', 'f-total', 'f-day', 'f-left'].forEach(function (id) { var el = $(id); if (el) el.addEventListener('input', updateSummary); });
      if (isInst) mountDate('std', updateSummary);
      updateSummary();
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف «' + existing.title + '»؟', text: 'قسط یا قبض از لیست پاک می‌شود. تراکنش‌های پرداخت‌شده‌اش سر جایشان می‌مانند.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.bills = s.bills.filter(function (b) { return b.id !== existing.id; }); }); handle.close(); UI.toast('حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var title = $('f-title').value.trim();
        if (!title) return bad('اسم را بنویس.', $('f-title'));
        var amount = F.parseAmount($('f-amount').value);
        if (amount <= 0) return bad('مبلغ را درست وارد کن.', $('f-amount'));
        var note = $('f-note').value.trim();
        var rec = { kind: kind, title: title, amount: amount, note: note };
        if (isInst) {
          var total = parseInt(F.en($('f-total').value).replace(/[^0-9]/g, ''), 10) || 0;
          var startDay = readDate('std');
          if (total > 0 && L.dueDayOf(startDay, total - 1) < J.today()) {
            return bad('همهٔ این اقساط گذشته‌اند؛ تاریخ شروع یا تعداد را عوض کن.', $('f-total'));
          }
          rec.total = total; rec.startDay = startDay; rec.day = J.ofDay(startDay).jd; rec.remaining = total;
        } else {
          var day = parseInt(F.en($('f-day').value).replace(/[^0-9]/g, ''), 10);
          if (!(day >= 1 && day <= 31)) return bad('روز سررسید باید بین ۱ تا ۳۱ باشد.', $('f-day'));
          rec.day = day; rec.total = 0; rec.startDay = 0; rec.remaining = parseInt(F.en($('f-left').value).replace(/[^0-9]/g, ''), 10) || 0;
        }
        commit(function (s) {
          if (existing) {
            var b = findById(s.bills, existing.id);
            if (b) { b.kind = rec.kind; b.title = rec.title; b.amount = rec.amount; b.note = rec.note; b.total = rec.total; b.startDay = rec.startDay; b.day = rec.day; b.remaining = rec.remaining; }
          } else {
            rec.id = Store.uid(); rec.created = Date.now();
            s.bills.push(rec);
          }
        });
        handle.close();
        UI.toast(existing ? 'به‌روز شد' : 'اضافه شد');
      });
    });
  }

  // ---------- pay a plan ----------

  function payForm(planId) {
    var st = Store.get();
    var b = findById(st.bills, planId);
    if (!b) return;
    var s = L.planState(b, J.today());
    var acc = st.accounts[0] ? st.accounts[0].id : '';
    var what = b.kind === 'installment' ? (s.infinite ? 'قسط این ماه' : ('قسط ' + F.fa(s.nextNo) + ' از ' + F.fa(s.total))) : 'قسط قبض';
    var accChips = st.accounts.length
      ? chips('payacc', st.accounts.map(function (a) { return { v: a.id, label: a.name }; }), acc, 'wrap')
      : '<p class="hint">حسابی نداری؛ پرداخت بدون حساب ثبت می‌شود.</p><input type="hidden" id="g-payacc" value="">';
    var body = '<p class="sheet-text">' + what + ' «' + esc(b.title) + '»' + (b.kind === 'bill' && b.remaining > 0 ? ' · ' + F.fa(b.remaining) + ' قسط مونده' : '') + '</p>' +
      field('مبلغ پرداخت', inputAmount('f-amount', b.amount)) +
      group('از حساب', accChips) +
      field('تاریخ', dateRow('pyd', J.today())) +
      actions('ثبت پرداخت');
    openForm('ثبت پرداخت', body, function (form, handle) {
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      mountDate('pyd');
      form.addEventListener('submit', function () {
        var amount = F.parseAmount($('f-amount').value);
        if (amount <= 0) return bad('مبلغ را درست وارد کن.', $('f-amount'));
        var a = $('g-payacc') ? $('g-payacc').value : '';
        var day = readDate('pyd');
        var doneNow = false;
        commit(function (stt) {
          stt.tx.push({ id: Store.uid(), type: 'out', amount: amount, cat: b.kind === 'installment' ? 'installment' : 'bills', accountId: a, day: day, note: b.title + (b.kind === 'installment' && !s.infinite ? (' — قسط ' + F.fa(s.nextNo)) : ''), planId: b.id, created: Date.now() });
          if (b.kind === 'bill' && b.remaining > 0) {
            var bb = findById(stt.bills, b.id);
            if (bb) {
              if (bb.remaining <= 1) { doneNow = true; stt.bills = stt.bills.filter(function (x) { return x.id !== b.id; }); }
              else bb.remaining -= 1;
            }
          }
        });
        handle.close();
        UI.toast(doneNow ? 'آخرین قسط ثبت شد؛ قبض تمام شد ✓' : 'پرداخت ثبت شد');
      });
    });
  }

  // ---------- debts ----------

  function debtForm(existing) {
    var body =
      field('نام طرف حساب', inputText('f-person', existing ? existing.person : '', 'مثلاً علی، آقای رضایی', { mic: true, maxlength: 50 })) +
      field('مبلغ', inputAmount('f-amount', existing ? existing.amount : '')) +
      group('نوع', chips('dir', [{ v: 'owe', label: 'به او بدهکارم' }, { v: 'owed', label: 'او به من بدهکاره' }], existing && !existing.iOwe ? 'owed' : 'owe', 'wrap')) +
      optDate('dud', 'سررسید دارد', existing ? existing.dueDay : 0) +
      field('یادداشت (اختیاری)', inputText('f-note', existing ? existing.note : '', 'بابت چه چیزی؟', { mic: true })) +
      (existing ? '<label class="switch-row"><input type="checkbox" id="f-settled" class="switch"' + (existing.settled ? ' checked' : '') + '><span>تسویه شده</span></label>' : '') +
      actions(existing ? 'ذخیره' : 'ثبت');
    openForm(existing ? 'ویرایش بدهی' : 'بدهی یا طلب جدید', body, function (form, handle) {
      UI.attachVoice($('f-person-mic'), $('f-person'), 'text');
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      UI.attachVoice($('f-note-mic'), $('f-note'), 'text');
      mountOptDate('dud');
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف این بدهی؟', text: 'از لیست بدهی‌ها پاک می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.debts = s.debts.filter(function (d) { return d.id !== existing.id; }); }); handle.close(); UI.toast('حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var person = $('f-person').value.trim();
        var amount = F.parseAmount($('f-amount').value);
        if (!person) return bad('اسم طرف حساب را بنویس.', $('f-person'));
        if (amount <= 0) return bad('مبلغ را درست وارد کن.', $('f-amount'));
        var iOwe = $('g-dir').value === 'owe';
        var dueDay = readOptDate('dud');
        var note = $('f-note').value.trim();
        var settled = existing ? $('f-settled').checked : false;
        commit(function (s) {
          if (existing) {
            var d = findById(s.debts, existing.id);
            if (d) { d.person = person; d.amount = amount; d.iOwe = iOwe; d.dueDay = dueDay; d.note = note; d.settled = settled; }
          } else {
            s.debts.push({ id: Store.uid(), person: person, amount: amount, iOwe: iOwe, dueDay: dueDay, note: note, settled: false, created: Date.now() });
          }
        });
        handle.close();
        UI.toast(existing ? 'به‌روز شد' : 'ثبت شد');
      });
    });
  }

  // ---------- cheques ----------

  function chequeForm(existing) {
    var body =
      field('نام طرف حساب', inputText('f-person', existing ? existing.person : '', 'مثلاً فروشنده، صاحبخانه', { mic: true, maxlength: 50 })) +
      field('مبلغ چک', inputAmount('f-amount', existing ? existing.amount : '')) +
      group('جهت چک', chips('cdir', [{ v: 'out', label: 'صادره — خودم دادم' }, { v: 'in', label: 'دریافتی — پیش من است' }], existing && existing.incoming ? 'in' : 'out', 'wrap')) +
      field('تاریخ سررسید', dateRow('chd', existing ? existing.dueDay : J.today())) +
      field('شمارهٔ چک (اختیاری)', inputText('f-number', existing ? existing.number : '', 'مثلاً ۱۲۳۴۵۶', { inputmode: 'numeric', maxlength: 20 })) +
      group('وضعیت', chips('cstat', [{ v: 'pending', label: 'منتظر' }, { v: 'cleared', label: 'پاس شد' }, { v: 'bounced', label: 'برگشت خورد' }], existing ? existing.status : 'pending', 'wrap')) +
      actions(existing ? 'ذخیره' : 'ثبت چک');
    openForm(existing ? 'ویرایش چک' : 'چک جدید', body, function (form, handle) {
      UI.attachVoice($('f-person-mic'), $('f-person'), 'text');
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      mountDate('chd');
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف این چک؟', text: 'از لیست چک‌ها پاک می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.cheques = s.cheques.filter(function (c) { return c.id !== existing.id; }); }); handle.close(); UI.toast('حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var amount = F.parseAmount($('f-amount').value);
        if (amount <= 0) return bad('مبلغ چک را درست وارد کن.', $('f-amount'));
        var rec = {
          person: $('f-person').value.trim(), amount: amount, incoming: $('g-cdir').value === 'in',
          dueDay: readDate('chd'), number: $('f-number').value.trim(), status: $('g-cstat').value
        };
        commit(function (s) {
          if (existing) { var c = findById(s.cheques, existing.id); if (c) Object.assign(c, rec); }
          else { rec.id = Store.uid(); rec.created = Date.now(); s.cheques.push(rec); }
        });
        handle.close();
        UI.toast(existing ? 'به‌روز شد' : 'چک ثبت شد');
      });
    });
  }

  // ---------- goals ----------

  function goalForm(existing) {
    var body =
      field('نام هدف', inputText('f-title', existing ? existing.title : '', 'مثلاً پس‌انداز اضطراری، سفر شمال', { mic: true, maxlength: 60 })) +
      field('مبلغ هدف', inputAmount('f-target', existing ? existing.target : '')) +
      field('تا الان کنار گذاشته‌ای', inputAmount('f-saved', existing ? existing.saved : 0)) +
      field('ماهی چقدر کنار می‌گذاری؟ (اختیاری)', inputAmount('f-monthly', existing ? existing.monthly : ''), 'برای اینکه بگیم چند ماه دیگه به هدف می‌رسی.') +
      actions(existing ? 'ذخیره' : 'ساختن هدف', { del: !!existing });
    openForm(existing ? 'ویرایش هدف' : 'هدف پس‌انداز جدید', body, function (form, handle) {
      UI.attachVoice($('f-title-mic'), $('f-title'), 'text');
      ['f-target', 'f-saved', 'f-monthly'].forEach(function (id) { UI.attachVoice($(id + '-mic'), $(id), 'amount'); });
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف هدف؟', text: 'هدف «' + existing.title + '» حذف می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.goals = s.goals.filter(function (g) { return g.id !== existing.id; }); }); handle.close(); UI.toast('حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var title = $('f-title').value.trim();
        var target = F.parseAmount($('f-target').value);
        var saved = F.parseAmount($('f-saved').value);
        var monthly = F.parseAmount($('f-monthly').value);
        if (!title) return bad('اسم هدف را بنویس.', $('f-title'));
        if (target <= 0) return bad('مبلغ هدف را درست وارد کن.', $('f-target'));
        commit(function (s) {
          if (existing) {
            var g = findById(s.goals, existing.id);
            if (g) { g.title = title; g.target = target; g.saved = Math.max(0, saved); g.monthly = Math.max(0, monthly); }
          } else {
            s.goals.push({ id: Store.uid(), title: title, target: target, saved: Math.max(0, saved), monthly: Math.max(0, monthly), created: Date.now() });
          }
        });
        handle.close();
        UI.toast(existing ? 'به‌روز شد' : 'هدف ساخته شد');
      });
    });
  }

  function goalAddForm(goalId) {
    var g = findById(Store.get().goals, goalId);
    if (!g) return;
    var gi = L.goalInfo(g);
    var body = '<p class="sheet-text">هدف «' + esc(g.title) + '» · ' + F.money(g.saved) + ' از ' + F.money(g.target) + ' تومان (' + F.fa(gi.pct) + '٪)</p>' +
      field('چقدر کنار گذاشتی؟', inputAmount('f-amount', '')) +
      actions('اضافه کن');
    openForm('پس‌انداز برای هدف', body, function (form, handle) {
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      form.addEventListener('submit', function () {
        var amount = F.parseAmount($('f-amount').value);
        if (amount <= 0) return bad('مبلغ را درست وارد کن.', $('f-amount'));
        commit(function (s) { var x = findById(s.goals, goalId); if (x) x.saved += amount; });
        handle.close();
        UI.toast('به هدف اضافه شد');
      });
    });
  }

  // ---------- budget line ----------

  function budgetForm(existing) {
    var today = J.today(), t = J.ofDay(today), curYm = J.ymOf(t.jy, t.jm);
    var month = existing && existing.month ? existing.month : curYm;
    var mj = { jy: Math.floor(month / 100), jm: month % 100 };
    var until = existing && existing.until ? existing.until : 0;
    var uj = { jy: Math.floor(until / 100) || t.jy, jm: until % 100 || t.jm };
    var html = field('عنوان', inputText('f-title', existing ? existing.title : '', 'مثلاً حقوق، اجاره، باشگاه', { mic: true, maxlength: 50 })) +
      field('مبلغ ماهانه', inputAmount('f-amount', existing ? existing.amount : '')) +
      group('نوع', chips('btype', [{ v: 'out', label: 'خرج' }, { v: 'in', label: 'درآمد' }], existing && existing.income ? 'in' : 'out')) +
      group('از کِی؟', chips('bwhen', [{ v: 'monthly', label: 'هر ماه' }, { v: 'once', label: 'فقط یک ماه' }], existing ? (existing.monthly ? 'monthly' : 'once') : 'monthly')) +
      '<div class="field"><span class="field-label" id="bm-label">ماه شروع</span><div class="date-row two">' +
      selectHtml('bm-y', yearOptions(t.jy, 2, 3), mj.jy) + selectHtml('bm-m', monthOptions(), mj.jm) + '</div></div>' +
      '<div id="until-box"><label class="switch-row"><input type="checkbox" id="until-on" class="switch"' + (until ? ' checked' : '') + '><span>تا ماه مشخصی ادامه دارد</span></label>' +
      '<div class="date-row two" id="until-row"' + (until ? '' : ' hidden') + ' style="margin-top:8px">' +
      selectHtml('bu-y', yearOptions(t.jy, 2, 4), uj.jy) + selectHtml('bu-m', monthOptions(), uj.jm) + '</div></div>' +
      actions(existing ? 'ذخیره' : 'افزودن به بودجه', { del: !!existing });
    openForm(existing ? 'ویرایش ردیف بودجه' : 'ردیف بودجه', html, function (form, handle) {
      UI.attachVoice($('f-title-mic'), $('f-title'), 'text');
      UI.attachVoice($('f-amount-mic'), $('f-amount'), 'amount');
      var when = $('g-bwhen').value;
      function sync() {
        when = $('g-bwhen').value;
        $('bm-label').textContent = when === 'monthly' ? 'از کدام ماه؟' : 'فقط در کدام ماه؟';
        $('until-box').hidden = when !== 'monthly';
        $('until-row').hidden = !$('until-on').checked || when !== 'monthly';
      }
      form.addEventListener('click', function (e) { if (e.target.closest('.chip[data-group="bwhen"]')) setTimeout(sync, 0); });
      $('until-on').addEventListener('change', sync);
      sync();
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف ردیف بودجه؟', text: 'ردیف «' + existing.title + '» از بودجه حذف می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.budget = s.budget.filter(function (l) { return l.id !== existing.id; }); }); handle.close(); UI.toast('حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var title = $('f-title').value.trim();
        var amount = F.parseAmount($('f-amount').value);
        if (!title) return bad('عنوان را بنویس.', $('f-title'));
        if (amount <= 0) return bad('مبلغ را درست وارد کن.', $('f-amount'));
        var ym = (+$('bm-y').value) * 100 + (+$('bm-m').value);
        var monthly = $('g-bwhen').value === 'monthly';
        var untilYm = monthly && $('until-on').checked ? (+$('bu-y').value) * 100 + (+$('bu-m').value) : 0;
        if (untilYm && untilYm < ym) return bad('ماه پایان نباید قبل از ماه شروع باشد.');
        var rec = { title: title, amount: amount, income: $('g-btype').value === 'in', monthly: monthly, month: ym, until: untilYm };
        commit(function (s) {
          if (existing) { var l = findById(s.budget, existing.id); if (l) Object.assign(l, rec); }
          else { rec.id = Store.uid(); rec.created = Date.now(); s.budget.push(rec); }
        });
        handle.close();
        UI.toast(existing ? 'به‌روز شد' : 'به بودجه اضافه شد');
      });
    });
  }

  // ---------- tasks ----------

  function taskForm(existing) {
    var body =
      field('کار', inputText('f-title', existing ? existing.title : '', 'مثلاً پرداخت قبض برق، تماس با بانک', { mic: true, maxlength: 100 })) +
      group('اولویت', chips('prio', [{ v: '0', label: 'عادی' }, { v: '1', label: 'مهم' }, { v: '2', label: 'فوری' }], existing ? String(existing.priority) : '0')) +
      optDate('tkd', 'تاریخ دارد', existing ? existing.dueDay : 0) +
      field('یادداشت (اختیاری)', inputText('f-note', existing ? existing.note : '', '', { mic: true })) +
      actions(existing ? 'ذخیره' : 'افزودن کار', { del: !!existing });
    openForm(existing ? 'ویرایش کار' : 'کار جدید', body, function (form, handle) {
      UI.attachVoice($('f-title-mic'), $('f-title'), 'text');
      UI.attachVoice($('f-note-mic'), $('f-note'), 'text');
      mountOptDate('tkd');
      if (existing) form.querySelector('#f-del').addEventListener('click', function () {
        UI.confirmSheet({
          title: 'حذف کار؟', text: 'کار «' + existing.title + '» حذف می‌شود.', okLabel: 'حذف کن', danger: true,
          onOk: function () { commit(function (s) { s.tasks = s.tasks.filter(function (t) { return t.id !== existing.id; }); }); handle.close(); UI.toast('حذف شد'); }
        });
      });
      form.addEventListener('submit', function () {
        var title = $('f-title').value.trim();
        if (!title) return bad('متن کار را بنویس.', $('f-title'));
        var rec = { title: title, priority: parseInt($('g-prio').value, 10) || 0, dueDay: readOptDate('tkd'), note: $('f-note').value.trim() };
        commit(function (s) {
          if (existing) { var t = findById(s.tasks, existing.id); if (t) Object.assign(t, rec); }
          else { rec.id = Store.uid(); rec.done = false; rec.created = Date.now(); s.tasks.push(rec); }
        });
        handle.close();
        UI.toast(existing ? 'به‌روز شد' : 'کار اضافه شد');
      });
    });
  }

  SG.Forms = {
    tx: txForm, account: accountForm, plan: planForm, pay: payForm, debt: debtForm, cheque: chequeForm,
    goal: goalForm, goalAdd: goalAddForm, budget: budgetForm, task: taskForm
  };
})();
