/*
 * Pure logic for the web app: banks, categories, balances, installments and bills, debts, budget,
 * and the "what's next" list. Mirrors the Android app's classify/ classes (InstallmentPlan, Commitments,
 * Budget, Ledger) so the numbers match the phone.
 */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});
  var J = SG.J, F = SG.F;

  var BANKS = [
    { id: 'melli', name: 'بانک ملی', color: '#B3232A' },
    { id: 'mellat', name: 'بانک ملت', color: '#C8102E' },
    { id: 'saderat', name: 'بانک صادرات', color: '#0B4EA2' },
    { id: 'tejarat', name: 'بانک تجارت', color: '#1E5AA8' },
    { id: 'sepah', name: 'بانک سپه', color: '#1B4F9C' },
    { id: 'refah', name: 'بانک رفاه', color: '#1D6FB8' },
    { id: 'maskan', name: 'بانک مسکن', color: '#2B6CB0' },
    { id: 'keshavarzi', name: 'بانک کشاورزی', color: '#2E7D32' },
    { id: 'parsian', name: 'بانک پارسیان', color: '#0E8A7D' },
    { id: 'pasargad', name: 'بانک پاسارگاد', color: '#C99700' },
    { id: 'saman', name: 'بانک سامان', color: '#1F6FEB' },
    { id: 'ayandeh', name: 'بانک آینده', color: '#243B7A' },
    { id: 'shahr', name: 'بانک شهر', color: '#0F8FA8' },
    { id: 'blubank', name: 'بلوبانک', color: '#2563EB' },
    { id: 'resalat', name: 'بانک قرض‌الحسنه رسالت', color: '#3B7A57' },
    { id: 'mehr', name: 'قرض‌الحسنه مهر ایران', color: '#4A7C59' },
    { id: 'post', name: 'پست‌بانک', color: '#D4A017' },
    { id: 'other', name: 'سایر بانک‌ها', color: '#5B6478' }
  ];
  var KIND_LABEL = { cash: 'نقدی', bank: 'حساب بانکی', card: 'کارت بانکی' };

  var EXPENSE_CATS = [
    { id: 'food', label: 'خوراک', emoji: '🍽' },
    { id: 'shop', label: 'خرید', emoji: '🛍' },
    { id: 'transport', label: 'حمل‌ونقل', emoji: '🚕' },
    { id: 'bills', label: 'قبض و شارژ', emoji: '🧾' },
    { id: 'home', label: 'خانه', emoji: '🏠' },
    { id: 'health', label: 'سلامت', emoji: '💊' },
    { id: 'fun', label: 'سرگرمی', emoji: '🎬' },
    { id: 'clothes', label: 'پوشاک', emoji: '👕' },
    { id: 'edu', label: 'آموزش', emoji: '📚' },
    { id: 'installment', label: 'قسط', emoji: '🏦' },
    { id: 'gift', label: 'هدیه', emoji: '🎁' },
    { id: 'travel', label: 'سفر', emoji: '✈️' },
    { id: 'other', label: 'سایر', emoji: '📌' }
  ];
  var INCOME_CATS = [
    { id: 'salary', label: 'حقوق', emoji: '💼' },
    { id: 'sell', label: 'فروش', emoji: '🏷' },
    { id: 'gift', label: 'هدیه و قرض', emoji: '🤝' },
    { id: 'profit', label: 'سود', emoji: '📈' },
    { id: 'other', label: 'سایر', emoji: '📌' }
  ];

  function bankOf(id) {
    for (var i = 0; i < BANKS.length; i++) if (BANKS[i].id === id) return BANKS[i];
    return BANKS[BANKS.length - 1];
  }
  function catOf(type, id) {
    var list = type === 'in' ? INCOME_CATS : EXPENSE_CATS;
    for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i];
    return list[list.length - 1];
  }

  // ---------- accounts & transactions ----------

  function accountBalance(acc, tx) {
    var b = Number(acc.initial) || 0;
    for (var i = 0; i < tx.length; i++) {
      var t = tx[i];
      if (t.accountId !== acc.id) continue;
      b += t.type === 'in' ? t.amount : -t.amount;
    }
    return b;
  }
  function totalBalance(accounts, tx) {
    var s = 0;
    for (var i = 0; i < accounts.length; i++) s += accountBalance(accounts[i], tx);
    return s;
  }
  function txInMonth(tx, ym) {
    var from = F.monthStart(ym);
    var to = from + J.daysInMonth(Math.floor(ym / 100), ym % 100);
    return tx.filter(function (t) { return t.day >= from && t.day < to; });
  }
  function monthInOut(tx, ym) {
    var list = txInMonth(tx, ym), inn = 0, out = 0;
    for (var i = 0; i < list.length; i++) {
      if (list[i].type === 'in') inn += list[i].amount; else out += list[i].amount;
    }
    return { inn: inn, out: out, list: list };
  }
  /** Spending by category for a month, biggest first: [{ cat, total }] */
  function byCategory(tx, ym) {
    var map = {};
    txInMonth(tx, ym).forEach(function (t) {
      if (t.type !== 'out') return;
      map[t.cat] = (map[t.cat] || 0) + t.amount;
    });
    return Object.keys(map).map(function (k) { return { cat: k, total: map[k] }; })
      .sort(function (a, b) { return b.total - a.total; });
  }

  // ---------- installments & bills (mirrors classify/InstallmentPlan.kt) ----------

  function dueDayOf(startDay, k) {
    var d = J.ofDay(startDay);
    var ym = J.plusMonths(d.jy, d.jm, k);
    var day = Math.min(d.jd, J.daysInMonth(ym[0], ym[1]));
    return J.toDay(ym[0], ym[1], day);
  }
  function dueDayAnchor(anchor, k) {
    var ym = J.plusMonths(anchor.jy, anchor.jm, k);
    var day = Math.min(anchor.jd, J.daysInMonth(ym[0], ym[1]));
    return J.toDay(ym[0], ym[1], day);
  }
  /** First due day (anchor + k months, day clamped) that is today or later. */
  function nextFromAnchor(anchorDay, anchorDayOfMonth, today) {
    var a = J.ofDay(anchorDay);
    var an = { jy: a.jy, jm: a.jm, jd: anchorDayOfMonth };
    if (anchorDay >= today) return anchorDay;
    var t = J.ofDay(today);
    var diff = (t.jy * 12 + t.jm) - (a.jy * 12 + a.jm);
    for (var k = Math.max(0, diff - 1); k <= diff + 1; k++) {
      var d = dueDayAnchor(an, k);
      if (d >= today) return d;
    }
    return dueDayAnchor(an, diff + 1);
  }
  /** A bill on day-of-month `dom`, in the current month if not passed yet, else next month. */
  function nextOnDayOfMonth(dom, today) {
    var t = J.ofDay(today);
    var d = Math.min(dom, J.daysInMonth(t.jy, t.jm));
    var cand = J.toDay(t.jy, t.jm, d);
    if (cand >= today) return cand;
    var ym = J.plusMonths(t.jy, t.jm, 1);
    return J.toDay(ym[0], ym[1], Math.min(dom, J.daysInMonth(ym[0], ym[1])));
  }

  /**
   * Everything the plan screen needs:
   * { kind, infinite, total, remaining, paid, nextNo, pct, totalAmount, nextDay, endDay, done, perMonth }
   */
  function planState(b, today) {
    if (today == null) today = J.today();
    if (b.kind === 'installment') {
      var total = b.total | 0;
      if (total > 0 && b.startDay) {
        var rem = 0;
        for (var k = 0; k < total; k++) if (dueDayOf(b.startDay, k) >= today) rem++;
        var paid = Math.max(0, Math.min(total, total - rem));
        var nextDay = dueDayOf(b.startDay, Math.min(paid, total - 1));
        return {
          kind: 'installment', infinite: false, total: total, remaining: rem, paid: paid,
          nextNo: Math.min(paid + 1, total), pct: Math.round(paid * 100 / total),
          totalAmount: b.amount * total, nextDay: nextDay, endDay: dueDayOf(b.startDay, total - 1),
          done: rem === 0, perMonth: b.amount
        };
      }
      // forever: same day each month from the first date on
      var anchor = b.startDay || today;
      var a = J.ofDay(anchor);
      var next = nextFromAnchor(anchor, a.jd, today);
      var nd = J.ofDay(next);
      var paidCount = (nd.jy * 12 + nd.jm) - (a.jy * 12 + a.jm);
      return {
        kind: 'installment', infinite: true, total: 0, remaining: 0, paid: Math.max(0, paidCount), nextNo: Math.max(0, paidCount) + 1,
        pct: 0, totalAmount: 0, nextDay: next, endDay: 0, done: false, perMonth: b.amount
      };
    }
    // simple monthly bill
    var nxt = nextOnDayOfMonth(b.day, today);
    return {
      kind: 'bill', infinite: b.remaining === 0, total: b.remaining, remaining: b.remaining, paid: 0, nextNo: 0,
      pct: 0, totalAmount: b.remaining > 0 ? b.remaining * b.amount : 0, nextDay: nxt, endDay: 0, done: false, perMonth: b.amount
    };
  }

  /** The year-month (yyyymm) a plan is due in (for "اقساط این ماه"). */
  function planDueYm(b, today) {
    var d = J.ofDay(planState(b, today).nextDay);
    return J.ymOf(d.jy, d.jm);
  }
  /** Sum of plan amounts due in [ym] (installment plans count each month they fall in). */
  function installmentsInMonth(bills, ym, today) {
    var sum = 0;
    bills.forEach(function (b) {
      var s = planState(b, today);
      if (b.kind === 'installment' && b.total > 0 && b.startDay) {
        for (var k = 0; k < b.total; k++) {
          var d = J.ofDay(dueDayOf(b.startDay, k));
          if (J.ymOf(d.jy, d.jm) === ym) sum += b.amount;
        }
      } else if (J.ymOf(J.ofDay(s.nextDay).jy, J.ofDay(s.nextDay).jm) === ym) {
        sum += b.amount;
      }
    });
    return sum;
  }
  /** Has this plan been paid in the month of [today]? (a payment transaction tagged with planId) */
  function paidThisMonth(tx, planId, today) {
    var t = J.ofDay(today), ym = J.ymOf(t.jy, t.jm);
    var from = F.monthStart(ym), to = from + J.daysInMonth(t.jy, t.jm);
    return tx.some(function (x) { return x.planId === planId && x.day >= from && x.day < to; });
  }

  // ---------- commitments ----------

  function commitmentTotals(debts, cheques) {
    var r = { iOwe: 0, owedToMe: 0, chequesOut: 0, chequesIn: 0 };
    debts.forEach(function (d) {
      if (d.settled) return;
      if (d.iOwe) r.iOwe += d.amount; else r.owedToMe += d.amount;
    });
    cheques.forEach(function (c) {
      if (c.status !== 'pending') return;
      if (c.incoming) r.chequesIn += c.amount; else r.chequesOut += c.amount;
    });
    return r;
  }
  function goalInfo(g) {
    var pct = g.target > 0 ? Math.max(0, Math.min(100, Math.round(g.saved * 100 / g.target))) : 0;
    var done = g.target > 0 && g.saved >= g.target;
    var monthsLeft = g.monthly > 0 && !done ? Math.ceil((g.target - g.saved) / g.monthly) : 0;
    return { pct: pct, done: done, monthsLeft: monthsLeft, left: Math.max(0, g.target - g.saved) };
  }

  // ---------- budget (mirrors classify/Budget.kt) ----------

  function budgetCounts(l, ym) {
    return l.monthly ? (ym >= l.month && (l.until === 0 || ym <= l.until)) : l.month === ym;
  }
  function budgetMonth(lines, ym, installments) {
    var active = lines.filter(function (l) { return budgetCounts(l, ym); });
    var income = 0, spending = 0;
    active.forEach(function (l) { if (l.income) income += l.amount; else spending += l.amount; });
    var out = spending + (installments || 0);
    return {
      income: income, spending: spending, installments: installments || 0, totalOut: out, left: income - out,
      incomeLines: active.filter(function (l) { return l.income; }),
      spendLines: active.filter(function (l) { return !l.income; }),
      savedPercent: income > 0 ? Math.round((income - out) * 100 / income) : 0
    };
  }

  // ---------- dashboard ----------

  /** Everything due in [today, today + days): plans, debts, cheques and tasks. */
  function upcoming(state, today, days) {
    if (days == null) days = 7;
    var end = today + days, out = [];
    state.bills.forEach(function (b) {
      var s = planState(b, today);
      if (s.done) return;
      if (s.nextDay >= today && s.nextDay < end) {
        out.push({
          kind: 'plan', id: b.id, day: s.nextDay, title: b.title,
          sub: s.infinite ? 'هر ماه' : (b.kind === 'installment' ? ('قسط ' + F.fa(s.nextNo) + ' از ' + F.fa(s.total)) : ('روز ' + F.fa(b.day) + ' هر ماه')),
          amount: b.amount, emoji: b.kind === 'installment' ? '🏦' : '🧾', href: '#/plans'
        });
      }
    });
    state.debts.forEach(function (d) {
      if (d.settled || !d.dueDay) return;
      if (d.dueDay >= today && d.dueDay < end) {
        out.push({ kind: 'debt', id: d.id, day: d.dueDay, title: (d.iOwe ? 'بدهی به ' : 'طلب از ') + (d.person || '—'), sub: 'بدهی', amount: d.amount, emoji: '🤝', href: '#/debts' });
      }
    });
    state.cheques.forEach(function (c) {
      if (c.status !== 'pending' || !c.dueDay) return;
      if (c.dueDay >= today && c.dueDay < end) {
        out.push({ kind: 'cheque', id: c.id, day: c.dueDay, title: 'چک ' + (c.incoming ? 'دریافتی' : 'صادره') + (c.person ? ' — ' + c.person : ''), sub: 'چک', amount: c.amount, emoji: '📜', href: '#/debts' });
      }
    });
    state.tasks.forEach(function (t) {
      if (t.done || !t.dueDay) return;
      if (t.dueDay >= today && t.dueDay < end) {
        out.push({ kind: 'task', id: t.id, day: t.dueDay, title: t.title, sub: 'کار', amount: 0, emoji: '✅', href: '#/tasks' });
      }
    });
    out.sort(function (a, b) { return a.day - b.day; });
    return out;
  }

  /**
   * How much can be spent per day for the rest of this month:
   * income this month (budget lines if any, else the income written down) minus what already went out
   * and what is still due in installments/bills this month.
   */
  function perDayLeft(state, today) {
    var d = J.ofDay(today), ym = J.ymOf(d.jy, d.jm);
    var m = monthInOut(state.tx, ym);
    var bm = budgetMonth(state.budget, ym, 0);
    var income = bm.income > 0 ? bm.income : m.inn;
    var dueLeft = 0;
    state.bills.forEach(function (b) {
      var s = planState(b, today);
      if (s.done) return;
      if (b.kind === 'installment' && b.total > 0 && b.startDay) {
        for (var k = 0; k < b.total; k++) {
          var dd = dueDayOf(b.startDay, k);
          var dj = J.ofDay(dd);
          if (J.ymOf(dj.jy, dj.jm) === ym && dd >= today) dueLeft += b.amount;
        }
      } else {
        var sj = J.ofDay(s.nextDay);
        if (J.ymOf(sj.jy, sj.jm) === ym && s.nextDay >= today) dueLeft += b.amount;
      }
    });
    // Plan payments (tx with planId) are counted through dueLeft, not again as free spending.
    var variableOut = 0;
    m.list.forEach(function (t) { if (t.type === 'out' && !t.planId) variableOut += t.amount; });
    var left = income - variableOut - dueLeft;
    var daysLeft = F.daysLeftInMonth(today);
    return { hasIncome: income > 0, left: left, perDay: left > 0 ? Math.floor(left / daysLeft) : 0, daysLeft: daysLeft, income: income, spent: variableOut, dueLeft: dueLeft };
  }

  SG.L = {
    BANKS: BANKS, KIND_LABEL: KIND_LABEL, EXPENSE_CATS: EXPENSE_CATS, INCOME_CATS: INCOME_CATS,
    bankOf: bankOf, catOf: catOf,
    accountBalance: accountBalance, totalBalance: totalBalance, txInMonth: txInMonth, monthInOut: monthInOut, byCategory: byCategory,
    dueDayOf: dueDayOf, nextOnDayOfMonth: nextOnDayOfMonth, planState: planState, planDueYm: planDueYm,
    installmentsInMonth: installmentsInMonth, paidThisMonth: paidThisMonth,
    commitmentTotals: commitmentTotals, goalInfo: goalInfo,
    budgetCounts: budgetCounts, budgetMonth: budgetMonth,
    upcoming: upcoming, perDayLeft: perDayLeft
  };
})();
