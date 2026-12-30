/* Formatting helpers: Persian digits, money, amounts typed in words ("۲٬۵ میلیون"), dates. */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});
  var J = SG.J;
  var FA = '۰۱۲۳۴۵۶۷۸۹';

  function fa(v) {
    return String(v)
      .replace(/[0-9]/g, function (d) { return FA[+d]; })
      .replace(/٬/g, '٬');
  }
  /** Persian/Arabic digits and separators to plain Latin. */
  function en(s) {
    return String(s == null ? '' : s)
      .replace(/[۰-۹]/g, function (d) { return String(FA.indexOf(d)); })
      .replace(/[٠-٩]/g, function (d) { return String('٠١٢٣٤٥٦٧٨٩'.indexOf(d)); });
  }
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }
  /** Toman integer with thousands separators and Persian digits: 24900000 → ۲۴٬۹۰۰٬۰۰۰ */
  function money(n) {
    n = Math.round(Number(n) || 0);
    var neg = n < 0;
    var s = String(Math.abs(n)).replace(/\B(?=(\d{3})+(?!\d))/g, '٬');
    return (neg ? '−' : '') + fa(s);
  }
  function group(n) {
    n = Math.round(Number(n) || 0);
    return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, '٬');
  }
  /** Short toman for small chips: 289500 → «۲۸۹٫۵ هزار»، 24700000 → «۲۴٫۷ م» */
  function shortMoney(n) {
    n = Math.round(Number(n) || 0);
    var neg = n < 0 ? '−' : '';
    var a = Math.abs(n);
    function trim(x) { return x.replace(/\.0$/, '').replace('.', '٫'); }
    if (a >= 1e9) return neg + fa(trim((a / 1e9).toFixed(a >= 1e10 ? 0 : 1))) + ' میلیارد';
    if (a >= 1e6) return neg + fa(trim((a / 1e6).toFixed(a >= 1e8 ? 0 : 1))) + ' م';
    if (a >= 1e3) return neg + fa(trim((a / 1e3).toFixed(1))) + ' هزار';
    return neg + fa(a);
  }

  /**
   * Reads an amount the user typed: "2500000", "۲٬۵۰۰٬۰۰۰", "2.5 میلیون", "۳۰۰ هزار", "50هزارتومان", "250ک".
   * Returns whole toman (0 when nothing usable).
   */
  function parseAmount(input) {
    if (input == null) return 0;
    var t = en(input).trim().replace(/[,\u066C\s]/g, '').replace(/تومان|تومن|ریال/g, '');
    var mult = 1;
    if (/میلیارد$/.test(t)) mult = 1e9;
    else if (/میلیون$/.test(t)) mult = 1e6;
    else if (/هزار$/.test(t)) mult = 1e3;
    else if (/[0-9.]م$/.test(t)) mult = 1e6;
    else if (/[0-9.]ک$/.test(t)) mult = 1e3;
    t = t.replace(/میلیارد$|میلیون$|هزار$|م$|ک$/, '');
    t = t.replace(/٫/g, '.').replace(/\//g, '.');
    // several dots: they are thousands separators ("2.500.000")
    var dots = (t.match(/\./g) || []).length;
    if (dots > 1) t = t.replace(/\./g, '');
    t = t.replace(/[^0-9.]/g, '');
    var v = parseFloat(t);
    if (!isFinite(v)) return 0;
    return Math.round(v * mult);
  }

  // ---------- dates (epoch days) ----------

  function jp(day) { return J.ofDay(day); }

  /** «۱۰ آذر ۱۴۰۵» */
  function fmtDay(day) {
    var d = jp(day);
    return fa(d.jd) + ' ' + J.MONTHS[d.jm - 1] + ' ' + fa(d.jy);
  }
  /** «۱۰ آذر» */
  function fmtDayShort(day) {
    var d = jp(day);
    return fa(d.jd) + ' ' + J.MONTHS[d.jm - 1];
  }
  /** «۱۰ آذر ۱۴۰۵» + weekday, for detail headings. */
  function fmtDayLong(day) {
    var d = jp(day);
    return J.WEEK[J.weekday(day)] + ' ' + fa(d.jd) + ' ' + J.MONTHS[d.jm - 1] + ' ' + fa(d.jy);
  }
  /** «امروز»، «فردا»، «دیروز»، otherwise the day (with year when it is another year). */
  function relDay(day, today) {
    if (today == null) today = J.today();
    if (day === today) return 'امروز';
    if (day === today + 1) return 'فردا';
    if (day === today - 1) return 'دیروز';
    var d = jp(day), t = jp(today);
    if (d.jy === t.jy) return fmtDayShort(day);
    return fmtDay(day);
  }
  /** yyyymm → «آذر ۱۴۰۵» */
  function fmtMonth(ym) {
    var y = Math.floor(ym / 100), m = ym % 100;
    return J.MONTHS[m - 1] + ' ' + fa(y);
  }
  /** Days between two epoch days (b - a). */
  function daysBetween(a, b) { return b - a; }
  /** First epoch day of a Jalaali month. */
  function monthStart(ym) { return J.toDay(Math.floor(ym / 100), ym % 100, 1); }
  /** Days left in the month of `day`, counting today. */
  function daysLeftInMonth(day) {
    var d = jp(day);
    return J.daysInMonth(d.jy, d.jm) - d.jd + 1;
  }

  SG.F = {
    fa: fa, en: en, esc: esc, money: money, group: group, shortMoney: shortMoney, parseAmount: parseAmount,
    fmtDay: fmtDay, fmtDayShort: fmtDayShort, fmtDayLong: fmtDayLong, relDay: relDay, fmtMonth: fmtMonth,
    daysBetween: daysBetween, monthStart: monthStart, daysLeftInMonth: daysLeftInMonth, jp: jp
  };
})();
