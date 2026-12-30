/* All screen views of the web app. Each returns { title, back, end, html, tab }. */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});
  var J = SG.J, F = SG.F, L = SG.L, UI = SG.UI, icon = UI.icon;

  function esc(s) { return F.esc(s); }

  function empty(emoji, title, text, cta) {
    return '<div class="empty"><div class="empty-emoji" aria-hidden="true">' + emoji + '</div>' +
      '<h3>' + esc(title) + '</h3><p>' + esc(text) + '</p>' + (cta || '') + '</div>';
  }
  function bar(pct, cls) {
    var p = Math.max(0, Math.min(100, pct || 0));
    return '<div class="bar ' + (cls || '') + '" role="progressbar" aria-valuenow="' + p + '" aria-valuemin="0" aria-valuemax="100"><i style="width:' + p + '%"></i></div>';
  }
  function acctName(st, id) {
    for (var i = 0; i < st.accounts.length; i++) if (st.accounts[i].id === id) return st.accounts[i].name;
    return '';
  }
  function monthNav(base, ym, label) {
    var prev = J.ymPlus(ym, -1), next = J.ymPlus(ym, 1);
    return '<div class="month-nav">' +
      '<a class="icon-btn" href="' + base + '?ym=' + prev + '" aria-label="ماه قبل">' + icon('chevron') + '</a>' +
      '<strong>' + label + '</strong>' +
      '<a class="icon-btn" href="' + base + '?ym=' + next + '" aria-label="ماه بعد">' + icon('chevronLeft') + '</a>' +
      '</div>';
  }

  // ---------- shared rows ----------

  function txRow(t, st) {
    var c = L.catOf(t.type, t.cat);
    var acc = acctName(st, t.accountId);
    var sub = [c.label, acc, F.relDay(t.day)].filter(Boolean).join(' · ');
    return '<button type="button" class="row" data-act="tx-edit" data-id="' + t.id + '">' +
      '<span class="avatar' + (t.planId ? ' plan' : '') + '">' + (t.planId ? '🏦' : c.emoji) + '</span>' +
      '<span class="row-main"><span class="row-title">' + esc(t.note || c.label) + '</span><span class="row-sub">' + esc(sub) + '</span></span>' +
      '<span class="row-amount ' + (t.type === 'in' ? 'in' : 'out') + '">' + (t.type === 'in' ? '+' : '−') + F.money(t.amount) + '</span>' +
      '</button>';
  }
  function txDayGroups(list, st, today) {
    var byDay = {};
    list.forEach(function (t) { (byDay[t.day] = byDay[t.day] || []).push(t); });
    return Object.keys(byDay).map(Number).sort(function (a, b) { return b - a; }).map(function (day) {
      var items = byDay[day].slice().sort(function (a, b) { return (b.created || 0) - (a.created || 0); });
      return '<div class="day-group"><h3 class="day-head">' + esc(F.relDay(day, today)) + ' <small>' + esc(F.fmtDay(day)) + '</small></h3>' +
        '<div class="list">' + items.map(function (t) { return txRow(t, st); }).join('') + '</div></div>';
    }).join('');
  }

  // ---------- home ----------

  function home(ui, st) {
    var today = J.today();
    var t = J.ofDay(today), ym = J.ymOf(t.jy, t.jm);
    var total = L.totalBalance(st.accounts, st.tx);
    var m = L.monthInOut(st.tx, ym);
    var pd = L.perDayLeft(st, today);
    var heroSub = pd.left > 0
      ? 'تا آخر ماه روزی <b>' + F.money(pd.perDay) + '</b> تومان می‌تونی خرج کنی'
      : (pd.hasIncome
        ? 'این ماه از درآمدت بیشتر خرج شده'
        : (m.out > 0 ? 'این ماه از درآمدت بیشتر خرج شده' : 'برای اینکه بگیم روزی چقدر می‌تونی خرج کنی، <a href="#/budget" style="color:inherit;text-decoration:underline">درآمد ماه را در بودجه</a> بنویس'));

    var html = '';
    html += '<section class="hero">' +
      '<div class="hero-label">' + icon('wallet') + ' موجودی همه‌ی حساب‌ها</div>' +
      '<div class="hero-amount">' + F.money(total) + ' <small>تومان</small></div>' +
      '<div class="hero-sub">' + heroSub + '</div>' +
      '</section>';

    html += '<section class="quick" aria-label="ثبت سریع">' +
      '<button type="button" class="quick-btn" data-act="tx-new" data-type="out"><span class="quick-ic out">' + icon('plus') + '</span><span>هزینه</span></button>' +
      '<button type="button" class="quick-btn" data-act="tx-new" data-type="in"><span class="quick-ic in">' + icon('plus') + '</span><span>درآمد</span></button>' +
      '<button type="button" class="quick-btn" data-act="plan-new" data-kind="installment"><span class="quick-ic gold">' + icon('plans') + '</span><span>قسط</span></button>' +
      '<button type="button" class="quick-btn" data-act="debt-new"><span class="quick-ic plum">' + icon('users') + '</span><span>بدهی</span></button>' +
      '</section>';

    // accounts strip
    if (st.accounts.length) {
      html += '<section class="sec"><div class="sec-head"><h2>حساب‌ها</h2><a class="link" href="#/accounts">مدیریت</a></div><div class="cards-scroll">';
      st.accounts.forEach(function (a) {
        var bank = L.bankOf(a.bank);
        var bal = L.accountBalance(a, st.tx);
        html += '<a class="bank-card" href="#/account/' + a.id + '" style="--c:' + bank.color + '">' +
          '<span class="bank-card-kind">' + esc(L.KIND_LABEL[a.kind]) + '</span>' +
          '<span class="bank-card-name">' + esc(a.name) + '</span>' +
          '<span class="bank-card-bank">' + esc(bank.name) + '</span>' +
          '<span class="bank-card-bal">' + F.money(bal) + ' <small>تومان</small></span>' +
          '</a>';
      });
      html += '</div></section>';
    } else {
      html += '<section class="sec"><button type="button" class="cta-card" data-act="account-new">' +
        '<span class="avatar big">' + icon('bank') + '</span>' +
        '<span class="row-main"><span class="row-title">اولین حسابت را بساز</span><span class="row-sub">نقدی، حساب بانکی یا کارت — موجودی‌اش را وارد کن تا همه‌چیز از همان‌جا حساب بشه</span></span>' +
        icon('chevron', 'cta-arrow') + '</button></section>';
    }

    // prices
    html += pricesStrip(st);

    // upcoming
    var up = L.upcoming(st, today, 7);
    if (up.length) {
      html += '<section class="sec"><div class="sec-head"><h2>پیش رو <small>۷ روز آینده</small></h2></div><div class="list">';
      up.slice(0, 6).forEach(function (u) {
        html += '<a class="row" href="' + u.href + '">' +
          '<span class="avatar">' + u.emoji + '</span>' +
          '<span class="row-main"><span class="row-title">' + esc(u.title) + '</span><span class="row-sub">' + esc(u.sub + ' · ' + F.relDay(u.day, today)) + '</span></span>' +
          (u.amount ? '<span class="row-amount">' + F.money(u.amount) + '</span>' : '') + '</a>';
      });
      html += '</div></section>';
    }

    // this month
    if (m.list.length) {
      var cats = L.byCategory(st.tx, ym).slice(0, 4);
      var catMax = cats.length ? cats[0].total : 1;
      html += '<section class="sec"><div class="sec-head"><h2>این ماه <small>' + F.fmtMonth(ym) + '</small></h2><a class="link" href="#/tx">همه</a></div>' +
        '<div class="card">' +
        '<div class="stats"><div><span class="stat-label">درآمد</span><span class="stat in">' + F.money(m.inn) + '</span></div>' +
        '<div><span class="stat-label">خرج</span><span class="stat out">' + F.money(m.out) + '</span></div>' +
        '<div><span class="stat-label">مانده</span><span class="stat">' + F.money(m.inn - m.out) + '</span></div></div>';
      if (cats.length) {
        html += '<div class="cat-bars">';
        cats.forEach(function (c) {
          var cat = L.catOf('out', c.cat);
          html += '<div class="cat-bar"><span class="cat-bar-name">' + cat.emoji + ' ' + esc(cat.label) + '</span>' +
            bar(c.total * 100 / catMax, 'gold') +
            '<span class="cat-bar-val">' + F.money(c.total) + '</span></div>';
        });
        html += '</div>';
      }
      html += '</div></section>';
    }

    // today
    var todayTx = st.tx.filter(function (x) { return x.day === today; }).sort(function (a, b) { return (b.created || 0) - (a.created || 0); });
    html += '<section class="sec"><div class="sec-head"><h2>امروز</h2></div>';
    if (todayTx.length) {
      html += '<div class="list">' + todayTx.map(function (x) { return txRow(x, st); }).join('') + '</div>';
    } else {
      html += empty('🐄', 'امروز هنوز خرجی ثبت نشده', 'هر خرید یا دریافتی را همان لحظه بنویس؛ با میکروفون هم می‌شود.', '<button type="button" class="btn primary" data-act="tx-new" data-type="out">' + icon('plus') + ' ثبت هزینه</button>');
    }
    html += '</section>';

    return { title: 'شاخ گاو', brand: true, tab: 'home', html: html };
  }

  function pricesStrip(st) {
    var q = st.settings.prices.quotes;
    var html = '<section class="sec"><div class="sec-head"><h2>طلا و دلار</h2><button type="button" class="link" data-act="prices-refresh">به‌روزرسانی</button></div>';
    if (!q.length) {
      html += '<button type="button" class="card prices-empty" data-act="prices-refresh">' + icon('refresh') + ' <span>گرفتن قیمت دلار، طلا و سکه</span></button>';
    } else {
      html += '<div class="prices">';
      q.forEach(function (x) {
        var ch = x.changePct || 0;
        var cls = ch > 0.05 ? 'up' : ch < -0.05 ? 'down' : 'flat';
        var arrow = ch > 0.05 ? '▲' : ch < -0.05 ? '▼' : '';
        html += '<div class="price"><span class="price-label">' + esc(x.label) + '</span>' +
          '<span class="price-val">' + F.shortMoney(Math.round(x.rial / 10)) + '</span>' +
          '<span class="price-chg ' + cls + '">' + arrow + ' ' + F.fa(Math.abs(ch).toFixed(1).replace(/\.0$/, '') + '٪') + '</span></div>';
      });
      html += '</div>';
    }
    html += '</section>';
    return html;
  }

  // ---------- transactions ----------

  function tx(ui, st) {
    var today = J.today();
    var t = J.ofDay(today);
    var ym = ui.txYm || J.ymOf(t.jy, t.jm);
    var m = L.monthInOut(st.tx, ym);
    var q = (ui.txQuery || '').trim();
    var html = monthNav('#/tx', ym, F.fmtMonth(ym));
    html += '<div class="card"><div class="stats three"><div><span class="stat-label">درآمد</span><span class="stat in">' + F.money(m.inn) + '</span></div>' +
      '<div><span class="stat-label">خرج</span><span class="stat out">' + F.money(m.out) + '</span></div>' +
      '<div><span class="stat-label">مانده</span><span class="stat">' + F.money(m.inn - m.out) + '</span></div></div></div>';
    html += '<div class="search"><span class="search-ic">' + icon('tag') + '</span>' +
      '<input id="tx-search" type="search" placeholder="جست‌وجو در یادداشت‌ها یا دسته‌ها" value="' + esc(q) + '" autocomplete="off">' +
      '<button type="button" class="icon-btn mic" id="tx-search-mic" aria-label="جست‌وجو با صدا">' + icon('mic') + '</button></div>';
    html += '<div id="tx-list">' + txListHtml(st, ym, q, today) + '</div>';
    return {
      title: 'تراکنش‌ها', tab: 'tx', html: html,
      end: '<button type="button" class="icon-btn accent" data-act="tx-new" data-type="out" aria-label="تراکنش جدید">' + icon('plus') + '</button>'
    };
  }

  function txListHtml(st, ym, q, today) {
    var m = L.monthInOut(st.tx, ym);
    var list = m.list;
    if (q) {
      var qq = q.toLowerCase();
      list = list.filter(function (x) {
        var c = L.catOf(x.type, x.cat);
        return (x.note || '').toLowerCase().indexOf(qq) >= 0 || c.label.indexOf(q) >= 0;
      });
    }
    if (!list.length) {
      return empty('🧾', q ? 'چیزی پیدا نشد' : 'این ماه تراکنشی نیست', q ? 'عبارت دیگری را امتحان کن.' : 'هزینه‌ها و درآمدهای این ماه را بنویس تا اینجا مرتب شوند.',
        q ? '' : '<button type="button" class="btn primary" data-act="tx-new" data-type="out">' + icon('plus') + ' ثبت تراکنش</button>');
    }
    return txDayGroups(list, st, today);
  }

  // ---------- plans (installments & bills) ----------

  function plans(ui, st) {
    var today = J.today();
    var t = J.ofDay(today), ym = J.ymOf(t.jy, t.jm);
    var thisMonth = L.installmentsInMonth(st.bills, ym, today);
    var totalLeft = 0;
    st.bills.forEach(function (b) {
      var s = L.planState(b, today);
      if (b.kind === 'installment' && b.total > 0) totalLeft += s.remaining * b.amount;
      else if (b.kind === 'bill') totalLeft += b.remaining > 0 ? b.remaining * b.amount : b.amount;
    });
    var html = '<div class="card two-stats">' +
      '<div><span class="stat-label">قسط‌های این ماه</span><span class="stat">' + F.money(thisMonth) + ' <small>تومان</small></span></div>' +
      '<div><span class="stat-label">جمع باقی‌مانده</span><span class="stat">' + F.money(totalLeft) + ' <small>تومان</small></span></div></div>';
    html += '<div class="btn-row">' +
      '<button type="button" class="btn primary" data-act="plan-new" data-kind="installment">' + icon('plus') + ' قسط جدید</button>' +
      '<button type="button" class="btn ghost" data-act="plan-new" data-kind="bill">' + icon('plus') + ' قبض جدید</button></div>';
    if (!st.bills.length) {
      html += empty('🏦', 'هنوز قسط یا قبضی ثبت نشده', 'وام، خرید اقساطی یا قبض‌های ماهانه را اضافه کن؛ سررسید بعدی، پیشرفت پرداخت و آخرین قسط را حساب می‌کنیم.',
        '<button type="button" class="btn primary" data-act="plan-new" data-kind="installment">' + icon('plus') + ' افزودن قسط</button>');
      return { title: 'قسط و قبض', tab: 'plans', html: html };
    }
    var list = st.bills.slice().sort(function (a, b) {
      var sa = L.planState(a, today), sb = L.planState(b, today);
      if (sa.done !== sb.done) return sa.done ? 1 : -1;
      return sa.nextDay - sb.nextDay;
    });
    html += '<div class="plan-list">' + list.map(function (b) { return planCard(b, st, today); }).join('') + '</div>';
    return { title: 'قسط و قبض', tab: 'plans', html: html };
  }

  function planCard(b, st, today) {
    var s = L.planState(b, today);
    var paidNow = L.paidThisMonth(st.tx, b.id, today);
    var status, progress = '';
    if (b.kind === 'installment') {
      if (s.infinite) {
        status = 'هر ماه، روز ' + F.fa(J.ofDay(s.nextDay).jd) + ' · قسط بعدی ' + F.relDay(s.nextDay, today) + ' · ' + F.fa(s.nextNo) + 'مین قسط';
      } else if (s.done) {
        status = 'همهٔ اقساط پرداخت شده ✓';
      } else {
        status = 'قسط ' + F.fa(s.nextNo) + ' از ' + F.fa(s.total) + ' · ' + F.fa(s.remaining) + ' قسط مونده · آخرین قسط ' + F.fmtDay(s.endDay);
      }
      if (!s.infinite) {
        progress = bar(s.pct, 'brand') + '<div class="plan-meta"><span>' + F.fa(s.pct) + '٪ پرداخت شده · ' + F.fa(s.paid) + ' از ' + F.fa(s.total) + '</span><span>جمع: ' + F.money(s.totalAmount) + '</span></div>';
      } else {
        progress = '<div class="plan-meta"><span>' + F.fa(s.paid) + ' قسط گذشته</span><span>قسط بعدی: ' + F.fmtDay(s.nextDay) + '</span></div>';
      }
    } else {
      status = 'روز ' + F.fa(b.day) + ' هر ماه' + (s.infinite ? ' · هر ماه' : ' · ' + F.fa(s.remaining) + ' قسط مونده') + ' · بعدی ' + F.relDay(s.nextDay, today);
      progress = '<div class="plan-meta"><span>جمع باقی‌مانده: ' + F.money(s.totalAmount) + '</span><span>قسط بعدی: ' + F.fmtDay(s.nextDay) + '</span></div>';
    }
    var canPay = !(b.kind === 'installment' && s.done);
    var html = '<article class="card plan-card' + (s.done ? ' done' : '') + '">' +
      '<header class="plan-head"><span class="avatar plan-emoji">' + (b.kind === 'installment' ? '🏦' : '🧾') + '</span>' +
      '<div class="plan-title"><h3>' + esc(b.title) + '</h3><p class="row-sub">' + status + '</p></div>' +
      '<div class="plan-amount"><strong>' + F.money(b.amount) + '</strong><small>' + (b.kind === 'installment' ? 'هر قسط' : 'هر ماه') + '</small></div></header>' +
      progress +
      (b.note ? '<p class="plan-note">' + icon('note') + ' ' + esc(b.note) + '</p>' : '') +
      '<footer class="plan-foot">' +
      (canPay ? (paidNow
        ? '<span class="paid-chip">' + icon('check') + ' این ماه پرداخت شده</span>'
        : '<button type="button" class="btn small primary" data-act="plan-pay" data-id="' + b.id + '">ثبت پرداخت</button>')
        : '') +
      '<span class="spacer"></span>' +
      '<button type="button" class="icon-btn" data-act="plan-edit" data-id="' + b.id + '" aria-label="ویرایش">' + icon('edit') + '</button>' +
      '<button type="button" class="icon-btn danger" data-act="plan-del" data-id="' + b.id + '" aria-label="حذف">' + icon('trash') + '</button>' +
      '</footer></article>';
    return html;
  }

  // ---------- commitments: debts, cheques, goals ----------

  function debts(ui, st) {
    var today = J.today();
    var tab = ui.debtsTab || 'debts';
    var tot = L.commitmentTotals(st.debts, st.cheques);
    var openDebts = st.debts.filter(function (d) { return !d.settled; });
    var settled = st.debts.filter(function (d) { return d.settled; });
    var html = '<div class="tiles four">' +
      '<div class="tile"><span class="tile-label">بدهی من</span><span class="tile-val out">' + F.shortMoney(tot.iOwe) + '</span></div>' +
      '<div class="tile"><span class="tile-label">طلب من</span><span class="tile-val in">' + F.shortMoney(tot.owedToMe) + '</span></div>' +
      '<div class="tile"><span class="tile-label">چک صادره</span><span class="tile-val">' + F.shortMoney(tot.chequesOut) + '</span></div>' +
      '<div class="tile"><span class="tile-label">چک دریافتی</span><span class="tile-val">' + F.shortMoney(tot.chequesIn) + '</span></div></div>';
    html += '<div class="segmented tabs" role="tablist">' +
      '<button type="button" role="tab" aria-selected="' + (tab === 'debts') + '" data-act="debts-tab" data-tab="debts">بدهی و طلب</button>' +
      '<button type="button" role="tab" aria-selected="' + (tab === 'cheques') + '" data-act="debts-tab" data-tab="cheques">چک‌ها</button>' +
      '<button type="button" role="tab" aria-selected="' + (tab === 'goals') + '" data-act="debts-tab" data-tab="goals">هدف‌ها</button></div>';

    if (tab === 'debts') {
      html += '<div class="btn-row"><button type="button" class="btn primary" data-act="debt-new">' + icon('plus') + ' بدهی یا طلب جدید</button></div>';
      if (!openDebts.length) {
        html += empty('🤝', 'با کسی حساب و کتابی نداری', 'قرضی که دادی یا گرفتی را اینجا بنویس تا سررسیدش یادت نره.');
      } else {
        openDebts.sort(function (a, b) { return (a.dueDay || 9e9) - (b.dueDay || 9e9); });
        html += '<div class="list">' + openDebts.map(function (d) { return debtRow(d, today); }).join('') + '</div>';
      }
      if (settled.length) {
        html += '<details class="settled"><summary>تسویه‌شده‌ها (' + F.fa(settled.length) + ')</summary><div class="list">' +
          settled.map(function (d) { return debtRow(d, today); }).join('') + '</div></details>';
      }
    } else if (tab === 'cheques') {
      html += '<div class="btn-row"><button type="button" class="btn primary" data-act="cheque-new">' + icon('plus') + ' چک جدید</button></div>';
      if (!st.cheques.length) {
        html += empty('📜', 'چکی ثبت نشده', 'چک‌های صادره و دریافتی را با سررسید بنویس؛ نزدیک که شد در «پیش رو» می‌بینی.');
      } else {
        var pend = st.cheques.filter(function (c) { return c.status === 'pending'; }).sort(function (a, b) { return (a.dueDay || 0) - (b.dueDay || 0); });
        var other = st.cheques.filter(function (c) { return c.status !== 'pending'; }).sort(function (a, b) { return (b.dueDay || 0) - (a.dueDay || 0); });
        html += '<div class="list">' + pend.concat(other).map(function (c) { return chequeRow(c, today); }).join('') + '</div>';
      }
    } else {
      html += '<div class="btn-row"><button type="button" class="btn primary" data-act="goal-new">' + icon('plus') + ' هدف جدید</button></div>';
      if (!st.goals.length) {
        html += empty('🎯', 'هدف پس‌اندازی نداری', 'مثلاً «پس‌انداز اضطراری» یا «سفر»؛ مبلغ هدف را بگذار و هر بار که کنار گذاشتی ثبت کن.');
      } else {
        html += '<div class="plan-list">' + st.goals.map(function (g) { return goalCard(g); }).join('') + '</div>';
      }
    }
    return { title: 'بدهی، چک و هدف', tab: 'debts', html: html };
  }

  function debtRow(d, today) {
    var sub = [d.iOwe ? 'بدهی من' : 'طلب من', d.dueDay ? ('سررسید ' + F.relDay(d.dueDay, today)) : 'بدون سررسید', d.note].filter(Boolean).join(' · ');
    return '<div class="row static' + (d.settled ? ' done' : '') + '">' +
      '<button type="button" class="row-hit" data-act="debt-edit" data-id="' + d.id + '">' +
      '<span class="avatar">' + (d.iOwe ? '📤' : '📥') + '</span>' +
      '<span class="row-main"><span class="row-title">' + esc(d.person || 'بدون نام') + '</span><span class="row-sub">' + esc(sub) + '</span></span>' +
      '<span class="row-amount ' + (d.iOwe ? 'out' : 'in') + '">' + F.money(d.amount) + '</span></button>' +
      '<button type="button" class="icon-btn' + (d.settled ? ' accent' : '') + '" data-act="debt-toggle" data-id="' + d.id + '" aria-label="' + (d.settled ? 'بازگشت به باز' : 'تسویه شد') + '" title="' + (d.settled ? 'بازگشت به باز' : 'تسویه شد') + '">' + icon('check') + '</button></div>';
  }

  function chequeRow(c, today) {
    var stLabel = c.status === 'cleared' ? 'پاس شد' : c.status === 'bounced' ? 'برگشت خورد' : 'منتظر';
    var sub = [(c.incoming ? 'دریافتی' : 'صادره'), c.dueDay ? F.relDay(c.dueDay, today) : '', c.number ? ('شماره ' + esc(c.number)) : ''].filter(Boolean).join(' · ');
    return '<button type="button" class="row" data-act="cheque-edit" data-id="' + c.id + '">' +
      '<span class="avatar">📜</span>' +
      '<span class="row-main"><span class="row-title">' + esc(c.person || 'بدون نام') + ' <span class="pill ' + c.status + '">' + stLabel + '</span></span><span class="row-sub">' + sub + '</span></span>' +
      '<span class="row-amount ' + (c.incoming ? 'in' : 'out') + '">' + F.money(c.amount) + '</span></button>';
  }

  function goalCard(g) {
    var gi = L.goalInfo(g);
    return '<article class="card plan-card' + (gi.done ? ' done' : '') + '">' +
      '<header class="plan-head"><span class="avatar plan-emoji">🎯</span>' +
      '<div class="plan-title"><h3>' + esc(g.title) + '</h3><p class="row-sub">' + F.money(g.saved) + ' از ' + F.money(g.target) + ' تومان</p></div>' +
      '<div class="plan-amount"><strong>' + F.fa(gi.pct) + '٪</strong><small>' + (gi.done ? 'رسیدی!' : 'ذخیره شده') + '</small></div></header>' +
      bar(gi.pct, 'brand') +
      '<div class="plan-meta"><span>' + (gi.monthsLeft ? ('با ماهی ' + F.money(g.monthly) + ' تومان: ' + F.fa(gi.monthsLeft) + ' ماه دیگه') : (gi.done ? '' : 'باقی‌مانده: ' + F.money(gi.left) + ' تومان')) + '</span></div>' +
      '<footer class="plan-foot">' +
      (gi.done ? '' : '<button type="button" class="btn small primary" data-act="goal-add" data-id="' + g.id + '">پس‌انداز کن</button>') +
      '<span class="spacer"></span>' +
      '<button type="button" class="icon-btn" data-act="goal-edit" data-id="' + g.id + '" aria-label="ویرایش">' + icon('edit') + '</button>' +
      '<button type="button" class="icon-btn danger" data-act="goal-del" data-id="' + g.id + '" aria-label="حذف">' + icon('trash') + '</button>' +
      '</footer></article>';
  }

  // ---------- accounts ----------

  function accounts(ui, st) {
    var html = '<div class="btn-row"><button type="button" class="btn primary" data-act="account-new">' + icon('plus') + ' حساب یا کارت جدید</button></div>';
    if (!st.accounts.length) {
      html += empty('🏦', 'هنوز حسابی نداری', 'نقدی، حساب بانکی یا کارت را با موجودی فعلی‌اش اضافه کن.');
      return { title: 'حساب‌ها و کارت‌ها', back: '#/more', html: html };
    }
    html += '<div class="list">';
    st.accounts.forEach(function (a, i) {
      var bank = L.bankOf(a.bank);
      var bal = L.accountBalance(a, st.tx);
      var kindIcon = a.kind === 'cash' ? 'cash' : a.kind === 'card' ? 'card' : 'bank';
      html += '<div class="row static">' +
        '<button type="button" class="row-hit" data-act="account-edit" data-id="' + a.id + '">' +
        '<span class="avatar" style="background:' + bank.color + ';color:#fff">' + icon(kindIcon) + '</span>' +
        '<span class="row-main"><span class="row-title">' + esc(a.name) + '</span><span class="row-sub">' + esc(L.KIND_LABEL[a.kind] + ' · ' + bank.name) + '</span></span>' +
        '<span class="row-amount">' + F.money(bal) + '</span></button>' +
        '<button type="button" class="icon-btn" data-act="account-up" data-id="' + a.id + '" aria-label="بالا"' + (i === 0 ? ' disabled' : '') + '>' + icon('up') + '</button>' +
        '<button type="button" class="icon-btn" data-act="account-down" data-id="' + a.id + '" aria-label="پایین"' + (i === st.accounts.length - 1 ? ' disabled' : '') + '>' + icon('down') + '</button>' +
        '</div>';
    });
    html += '</div>';
    return { title: 'حساب‌ها و کارت‌ها', back: '#/more', html: html };
  }

  function accountDetail(ui, st) {
    var a = null;
    for (var i = 0; i < st.accounts.length; i++) if (st.accounts[i].id === ui.id) a = st.accounts[i];
    if (!a) return { title: 'حساب', back: '#/accounts', html: empty('🏦', 'این حساب پیدا نشد', 'شاید حذف شده باشد.') + '<a class="btn ghost" href="#/accounts">رفتن به حساب‌ها</a>' };
    var today = J.today();
    var bank = L.bankOf(a.bank);
    var bal = L.accountBalance(a, st.tx);
    var list = st.tx.filter(function (x) { return x.accountId === a.id; });
    var inn = 0, out = 0;
    list.forEach(function (x) { if (x.type === 'in') inn += x.amount; else out += x.amount; });
    var html = '<div class="bank-card big" style="--c:' + bank.color + '">' +
      '<span class="bank-card-kind">' + esc(L.KIND_LABEL[a.kind]) + '</span>' +
      '<span class="bank-card-name">' + esc(a.name) + '</span>' +
      '<span class="bank-card-bank">' + esc(bank.name) + '</span>' +
      '<span class="bank-card-bal">' + F.money(bal) + ' <small>تومان</small></span></div>';
    html += '<div class="card two-stats"><div><span class="stat-label">واریز</span><span class="stat in">' + F.money(inn) + '</span></div>' +
      '<div><span class="stat-label">برداشت</span><span class="stat out">' + F.money(out) + '</span></div></div>';
    html += '<div class="btn-row"><button type="button" class="btn primary" data-act="tx-new" data-type="out" data-account="' + a.id + '">' + icon('plus') + ' هزینه از این حساب</button>' +
      '<button type="button" class="btn ghost" data-act="account-edit" data-id="' + a.id + '">' + icon('edit') + ' ویرایش</button></div>';
    if (list.length) html += txDayGroups(list, st, today);
    else html += empty('🧾', 'این حساب تراکنشی ندارد', 'با تراکنش‌های این حساب، موجودی‌اش همین‌جا به‌روز می‌شود.');
    return { title: a.name, back: '#/accounts', html: html };
  }

  // ---------- budget ----------

  function budget(ui, st) {
    var today = J.today();
    var t = J.ofDay(today);
    var ym = ui.budgetYm || J.ymOf(t.jy, t.jm);
    var inst = L.installmentsInMonth(st.bills, ym, today);
    var bm = L.budgetMonth(st.budget, ym, inst);
    var actual = L.monthInOut(st.tx, ym);
    var html = monthNav('#/budget', ym, F.fmtMonth(ym));
    html += '<div class="card">' +
      '<div class="stats two"><div><span class="stat-label">درآمد پیش‌بینی</span><span class="stat in">' + F.money(bm.income) + '</span></div>' +
      '<div><span class="stat-label">خرج برنامه‌ریزی‌شده</span><span class="stat out">' + F.money(bm.totalOut) + '</span></div></div>' +
      '<div class="budget-left ' + (bm.left < 0 ? 'out' : '') + '"><span>ماندهٔ ماه</span><strong>' + F.money(bm.left) + ' تومان</strong></div>' +
      (bm.installments ? '<p class="hint">شامل ' + F.money(bm.installments) + ' تومان قسط و قبض این ماه</p>' : '') +
      '</div>';
    html += '<div class="btn-row"><button type="button" class="btn primary" data-act="budget-new">' + icon('plus') + ' ردیف بودجه</button></div>';
    if (!bm.incomeLines.length && !bm.spendLines.length) {
      html += empty('📊', 'برای ' + F.fmtMonth(ym) + ' بودجه‌ای ننوشتی', 'حقوق، اجاره، باشگاه و بقیهٔ دخل و خرج‌های ثابت یا این ماه را بنویس تا بگیم چقدر می‌مونه.');
    } else {
      html += budgetGroup('درآمد', bm.incomeLines, 'in') + budgetGroup('خرج', bm.spendLines, 'out');
    }
    html += '<p class="hint center">خرج واقعی این ماه (از تراکنش‌ها): ' + F.money(actual.out) + ' تومان · درآمد: ' + F.money(actual.inn) + ' تومان</p>';
    return { title: 'بودجهٔ ماهانه', back: '#/more', html: html };
  }
  function budgetGroup(title, lines, cls) {
    if (!lines.length) return '';
    var sum = lines.reduce(function (s, l) { return s + l.amount; }, 0);
    var html = '<section class="sec"><div class="sec-head"><h2>' + title + '</h2><span class="sec-sum">' + F.money(sum) + '</span></div><div class="list">';
    lines.forEach(function (l) {
      var when = l.monthly ? ('از ' + F.fmtMonth(l.month) + (l.until ? ' تا ' + F.fmtMonth(l.until) : ' · هر ماه')) : ('فقط ' + F.fmtMonth(l.month));
      html += '<button type="button" class="row" data-act="budget-edit" data-id="' + l.id + '">' +
        '<span class="avatar">' + (l.income ? '💰' : '🧮') + '</span>' +
        '<span class="row-main"><span class="row-title">' + esc(l.title) + '</span><span class="row-sub">' + when + '</span></span>' +
        '<span class="row-amount ' + cls + '">' + F.money(l.amount) + '</span></button>';
    });
    return html + '</div></section>';
  }

  // ---------- prices ----------

  function prices(ui, st) {
    var q = st.settings.prices.quotes;
    var html = '<div class="btn-row"><button type="button" class="btn primary" data-act="prices-refresh">' + icon('refresh') + ' به‌روزرسانی قیمت‌ها</button></div>';
    if (!q.length) {
      html += empty('💱', 'قیمت‌ها هنوز گرفته نشده', 'دکمهٔ بالا را بزن یا اول با اینترنت وصل شو.');
    } else {
      html += '<div class="price-list">';
      q.forEach(function (x) {
        var ch = x.changePct || 0;
        var cls = ch > 0.05 ? 'up' : ch < -0.05 ? 'down' : 'flat';
        var arrow = ch > 0.05 ? '▲' : ch < -0.05 ? '▼' : '—';
        html += '<div class="card price-big"><span class="price-label">' + esc(x.label) + '</span>' +
          '<strong>' + F.money(Math.round(x.rial / 10)) + ' <small>تومان</small></strong>' +
          '<span class="price-chg ' + cls + '">' + arrow + ' ' + F.fa(Math.abs(ch).toFixed(1).replace(/\.0$/, '') + '٪') + ' نسبت به دیروز</span></div>';
      });
      html += '</div>';
      if (st.settings.prices.at) html += '<p class="hint center">آخرین به‌روزرسانی: ' + clock(st.settings.prices.at) + '</p>';
    }
    html += '<p class="hint center">قیمت‌ها از tgju.org خوانده می‌شوند؛ از این دستگاه فقط درخواست قیمت می‌رود، نه اطلاعات حسابت.</p>';
    return { title: 'قیمت طلا و دلار', back: '#/more', html: html };
  }
  function clock(ts) {
    var d = new Date(ts);
    var day = J.ofDate(d), jd = J.ofDay(day);
    return F.fa(d.getHours()) + ':' + F.fa(('0' + d.getMinutes()).slice(-2)) + ' · ' + F.fa(jd.jd) + ' ' + J.MONTHS[jd.jm - 1];
  }

  // ---------- calendar ----------

  function calendar(ui, st) {
    var today = J.today();
    var t = J.ofDay(today);
    var ym = ui.calYm || J.ymOf(t.jy, t.jm);
    var jy = Math.floor(ym / 100), jm = ym % 100;
    var first = J.toDay(jy, jm, 1);
    var dim = J.daysInMonth(jy, jm);
    var startCol = J.weekday(first);
    var sel = ui.calSel && J.ofDay(ui.calSel).jy === jy && J.ofDay(ui.calSel).jm === jm ? ui.calSel : (J.ymOf(t.jy, t.jm) === ym ? today : first);

    // events per day: { plan, commit, task, tx }
    var marks = {};
    function mark(day, k) { if (!day) return; (marks[day] = marks[day] || {})[k] = true; }
    st.bills.forEach(function (b) {
      var s = L.planState(b, today);
      if (s.done) return;
      if (b.kind === 'installment' && b.total > 0 && b.startDay) {
        for (var k = 0; k < b.total; k++) mark(L.dueDayOf(b.startDay, k), 'plan');
      } else {
        mark(s.nextDay, 'plan');
      }
    });
    st.debts.forEach(function (d) { if (!d.settled && d.dueDay) mark(d.dueDay, 'commit'); });
    st.cheques.forEach(function (c) { if (c.status === 'pending' && c.dueDay) mark(c.dueDay, 'commit'); });
    st.tasks.forEach(function (k) { if (!k.done && k.dueDay) mark(k.dueDay, 'task'); });
    st.tx.forEach(function (x) { mark(x.day, 'tx'); });

    var html = monthNav('#/calendar', ym, F.fmtMonth(ym));
    html += '<div class="card cal-card"><div class="cal-grid cal-head">' + J.WEEK_SHORT.map(function (w) { return '<span>' + w + '</span>'; }).join('') + '</div><div class="cal-grid">';
    for (var i = 0; i < startCol; i++) html += '<span class="cal-pad"></span>';
    for (var d = 1; d <= dim; d++) {
      var day = first + d - 1;
      var mk = marks[day] || {};
      var cls = 'cal-day' + (day === today ? ' today' : '') + (day === sel ? ' sel' : '') + (J.weekday(day) === 6 ? ' fri' : '');
      html += '<a class="' + cls + '" href="#/calendar?ym=' + ym + '&d=' + day + '" aria-label="' + F.fmtDay(day) + '"><span>' + F.fa(d) + '</span><span class="cal-dots">' +
        (mk.tx ? '<i class="d-tx"></i>' : '') + (mk.plan ? '<i class="d-plan"></i>' : '') + (mk.commit ? '<i class="d-commit"></i>' : '') + (mk.task ? '<i class="d-task"></i>' : '') +
        '</span></a>';
    }
    html += '</div><div class="cal-legend"><span><i class="d-tx"></i> تراکنش</span><span><i class="d-plan"></i> قسط و قبض</span><span><i class="d-commit"></i> بدهی و چک</span><span><i class="d-task"></i> کار</span></div></div>';

    // selected day detail
    var sd = sel;
    html += '<section class="sec"><div class="sec-head"><h2>' + F.fmtDayLong(sd) + '</h2>' + (sd !== today ? '<a class="link" href="#/calendar">برو به امروز</a>' : '') + '</div>';
    var items = [];
    st.bills.forEach(function (b) {
      var s = L.planState(b, today);
      if (s.done) return;
      if (b.kind === 'installment' && b.total > 0 && b.startDay) {
        for (var k = 0; k < b.total; k++) if (L.dueDayOf(b.startDay, k) === sd) items.push({ emoji: '🏦', title: b.title, sub: 'قسط ' + F.fa(k + 1) + ' از ' + F.fa(b.total), amount: b.amount, href: '#/plans' });
      } else if (s.nextDay === sd) {
        items.push({ emoji: b.kind === 'installment' ? '🏦' : '🧾', title: b.title, sub: b.kind === 'installment' ? 'قسط ماهانه' : 'قبض ماهانه', amount: b.amount, href: '#/plans' });
      }
    });
    st.debts.forEach(function (x) { if (!x.settled && x.dueDay === sd) items.push({ emoji: '🤝', title: (x.iOwe ? 'بدهی به ' : 'طلب از ') + (x.person || '—'), sub: 'بدهی', amount: x.amount, href: '#/debts' }); });
    st.cheques.forEach(function (x) { if (x.status === 'pending' && x.dueDay === sd) items.push({ emoji: '📜', title: 'چک ' + (x.incoming ? 'دریافتی' : 'صادره') + (x.person ? ' — ' + x.person : ''), sub: 'چک', amount: x.amount, href: '#/debts' }); });
    st.tasks.forEach(function (x) { if (!x.done && x.dueDay === sd) items.push({ emoji: '✅', title: x.title, sub: 'کار', amount: 0, href: '#/tasks' }); });
    if (items.length) {
      html += '<div class="list">' + items.map(function (u) {
        return '<a class="row" href="' + u.href + '"><span class="avatar">' + u.emoji + '</span><span class="row-main"><span class="row-title">' + esc(u.title) + '</span><span class="row-sub">' + esc(u.sub) + '</span></span>' +
          (u.amount ? '<span class="row-amount">' + F.money(u.amount) + '</span>' : '') + '</a>';
      }).join('') + '</div>';
    }
    var dayTx = st.tx.filter(function (x) { return x.day === sd; }).sort(function (a, b) { return (b.created || 0) - (a.created || 0); });
    if (dayTx.length) html += '<div class="list">' + dayTx.map(function (x) { return txRow(x, st); }).join('') + '</div>';
    if (!items.length && !dayTx.length) html += '<p class="hint center">این روز خبری نیست.</p>';
    html += '</section>';
    return { title: 'تقویم شمسی', back: '#/more', html: html };
  }

  // ---------- tasks ----------

  function tasks(ui, st) {
    var today = J.today();
    var open = st.tasks.filter(function (t) { return !t.done; }).sort(function (a, b) {
      var da = a.dueDay || 9e9, db = b.dueDay || 9e9;
      if (da !== db) return da - db;
      return b.priority - a.priority || (b.created || 0) - (a.created || 0);
    });
    var done = st.tasks.filter(function (t) { return t.done; }).sort(function (a, b) { return (b.created || 0) - (a.created || 0); });
    var html = '<div class="btn-row"><button type="button" class="btn primary" data-act="task-new">' + icon('plus') + ' کار جدید</button></div>';
    if (!st.tasks.length) {
      html += empty('✅', 'کاری برای انجام نداری', 'یادت را بنویس؛ با میکروفون هم می‌توانی بگویی و متنش اضافه می‌شود.');
    } else {
      if (open.length) html += '<div class="list">' + open.map(function (t) { return taskRow(t, today); }).join('') + '</div>';
      else html += empty('🎉', 'همهٔ کارها انجام شده', 'کار تازه‌ای اضافه کن.');
      if (done.length) html += '<details class="settled"><summary>انجام‌شده‌ها (' + F.fa(done.length) + ')</summary><div class="list">' + done.map(function (t) { return taskRow(t, today); }).join('') + '</div></details>';
    }
    return { title: 'کارها', back: '#/more', html: html };
  }
  function taskRow(t, today) {
    var pr = t.priority === 2 ? '<span class="pill urgent">فوری</span>' : t.priority === 1 ? '<span class="pill important">مهم</span>' : '';
    var sub = [t.dueDay ? F.relDay(t.dueDay, today) : '', t.note].filter(Boolean).join(' · ');
    return '<div class="row static' + (t.done ? ' done' : '') + '">' +
      '<button type="button" class="check-btn' + (t.done ? ' on' : '') + '" data-act="task-toggle" data-id="' + t.id + '" role="checkbox" aria-checked="' + t.done + '" aria-label="انجام شد">' + (t.done ? icon('check') : '') + '</button>' +
      '<button type="button" class="row-hit" data-act="task-edit" data-id="' + t.id + '">' +
      '<span class="row-main"><span class="row-title">' + esc(t.title) + ' ' + pr + '</span>' + (sub ? '<span class="row-sub">' + esc(sub) + '</span>' : '') + '</span></button>' +
      '</div>';
  }

  // ---------- more & settings ----------

  function more(ui, st) {
    var items = [
      ['#/accounts', 'bank', 'حساب‌ها و کارت‌ها', 'حساب‌های نقدی، بانکی و کارت‌ها با موجودی'],
      ['#/budget', 'pie', 'بودجهٔ ماهانه', 'دخل و خرج برنامه‌ریزی‌شده و ماندهٔ ماه'],
      ['#/prices', 'tag', 'قیمت طلا و دلار', 'دلار، طلا ۱۸ و سکهٔ امامی'],
      ['#/calendar', 'calendar', 'تقویم شمسی', 'روزها، تراکنش‌ها و سررسیدها'],
      ['#/tasks', 'check2', 'کارها', 'یادآور و کارهای روزانه'],
      ['#/settings', 'settings', 'تنظیمات و پشتیبان', 'تم، خروجی گرفتن و بازگردانی داده‌ها']
    ];
    var html = '<div class="list menu">' + items.map(function (it) {
      return '<a class="row" href="' + it[0] + '"><span class="avatar soft">' + icon(it[1]) + '</span><span class="row-main"><span class="row-title">' + it[2] + '</span><span class="row-sub">' + it[3] + '</span></span>' + icon('chevron', 'cta-arrow') + '</a>';
    }).join('') + '</div>';
    html += '<a class="card app-promo" href="/">' +
      '<img src="icons/icon-192.png" alt="" width="56" height="56">' +
      '<span class="row-main"><span class="row-title">اپ اندروید شاخ گاو</span><span class="row-sub">همین حساب‌ها را خودکار از پیامک بانک‌ها پر کن، ویجت تقویم و قیمت‌ها را روی صفحهٔ خانه داشته باش.</span></span>' +
      icon('chevron', 'cta-arrow') + '</a>';
    html += '<p class="hint center">وب‌اپ نسخهٔ ۱٫۰ · داده‌ها فقط روی همین دستگاه ذخیره می‌شوند.</p>';
    return { title: 'بیشتر', tab: 'more', html: html };
  }

  function settings(ui, st) {
    var theme = st.settings.theme;
    var html = '<section class="sec"><h2 class="sec-title">تم</h2>' +
      '<div class="segmented" role="radiogroup" aria-label="تم">' +
      '<button type="button" role="radio" aria-checked="' + (theme === 'auto') + '" data-act="theme" data-v="auto">خودکار</button>' +
      '<button type="button" role="radio" aria-checked="' + (theme === 'light') + '" data-act="theme" data-v="light">روشن</button>' +
      '<button type="button" role="radio" aria-checked="' + (theme === 'dark') + '" data-act="theme" data-v="dark">تیره</button></div></section>';

    html += '<section class="sec"><h2 class="sec-title">پشتیبان‌گیری</h2><div class="card stack">' +
      '<p class="muted">داده‌هایت در همین مرورگر نگه داشته می‌شوند. برای اطمینان، فایل پشتیبان بگیر؛ بعداً می‌شود آن را در مرورگر یا گوشی دیگری بازگرداند.</p>' +
      '<button type="button" class="btn primary wide" data-act="export">' + icon('download') + ' خروجی گرفتن (فایل پشتیبان)</button>' +
      '<button type="button" class="btn ghost wide" data-act="import">' + icon('upload') + ' بازگردانی از فایل پشتیبان</button>' +
      '<input type="file" id="import-file" accept="application/json,.json" hidden>' +
      '</div></section>';

    html += '<section class="sec"><h2 class="sec-title">داده‌ها</h2><div class="card stack">' +
      '<p class="muted">' + F.fa(st.accounts.length) + ' حساب · ' + F.fa(st.tx.length) + ' تراکنش · ' + F.fa(st.bills.length) + ' قسط و قبض · ' + F.fa(st.debts.length) + ' بدهی/طلب · ' + F.fa(st.tasks.length) + ' کار</p>' +
      '<button type="button" class="btn outline danger wide" data-act="clear-all">' + icon('trash') + ' پاک کردن همهٔ داده‌ها</button>' +
      '</div></section>';

    html += '<section class="sec"><h2 class="sec-title">درباره</h2><div class="card stack">' +
      '<p class="muted">«شاخ گاو» وب‌اپ حساب و کتاب شخصی است: حساب‌ها، تراکنش‌ها، قسط و قبض، بدهی و چک، هدف‌ها، بودجه، قیمت طلا و دلار، تقویم شمسی و کارها. هیچ ثبت‌نامی ندارد، تبلیغ و ردیاب ندارد و همه‌چیز روی دستگاه خودت می‌ماند.</p>' +
      '<a class="btn ghost wide" href="/">' + icon('phone') + ' صفحهٔ اپ اندروید</a>' +
      '</div></section>';
    return { title: 'تنظیمات', back: '#/more', html: html };
  }

  SG.Views = {
    home: home, tx: tx, plans: plans, debts: debts, accounts: accounts, account: accountDetail,
    budget: budget, prices: prices, calendar: calendar, tasks: tasks, more: more, settings: settings,
    txListHtml: txListHtml, pricesStrip: pricesStrip
  };
})();
