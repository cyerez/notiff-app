/*
 * Persian (Jalali) calendar, ported from jalaali-js (the same algorithm the Android app uses in
 * classify/Bills.kt + Jalali.kt). Days are handled as "epoch days": whole days since 1970-01-01 in
 * the local calendar, so there are no time-zone surprises.
 */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});
  var BREAKS = [-61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178];
  var JDN_EPOCH = 2440588; // Julian day number of 1970-01-01

  function div(a, b) { return ~~(a / b); }
  function mod(a, b) { return a - ~~(a / b) * b; }

  function jalCal(jy, withoutLeap) {
    var bl = BREAKS.length, gy = jy + 621, leapJ = -14, jp = BREAKS[0], jm, jump, leap, leapG, march, n, i;
    if (jy < jp || jy >= BREAKS[bl - 1]) throw new Error('Invalid Jalaali year ' + jy);
    jump = 0;
    for (i = 1; i < bl; i += 1) {
      jm = BREAKS[i];
      jump = jm - jp;
      if (jy < jm) break;
      leapJ = leapJ + div(jump, 33) * 8 + div(mod(jump, 33), 4);
      jp = jm;
    }
    n = jy - jp;
    leapJ = leapJ + div(n, 33) * 8 + div(mod(n, 33) + 3, 4);
    if (mod(jump, 33) === 4 && jump - n === 4) leapJ += 1;
    leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150;
    march = 20 + leapJ - leapG;
    if (!withoutLeap) {
      if (jump - n < 6) n = n - jump + div(jump + 4, 33) * 33;
      leap = mod(mod(n + 1, 33) - 1, 4);
      if (leap === -1) leap = 4;
    }
    return { leap: leap, gy: gy, march: march };
  }

  function g2d(gy, gm, gd) {
    var d = div((gy + div(gm - 8, 6) + 100100) * 1461, 4) + div(153 * mod(gm + 9, 12) + 2, 5) + gd - 34840408;
    d = d - div(div(gy + 100100 + div(gm - 8, 6), 100) * 3, 4) + 752;
    return d;
  }

  function d2g(jdn) {
    var j = 4 * jdn + 139361631;
    j = j + div(div(4 * jdn + 183187720, 146097) * 3, 4) * 4 - 3908;
    var i = div(mod(j, 1461), 4) * 5 + 308;
    var gd = div(mod(i, 153), 5) + 1;
    var gm = mod(div(i, 153), 12) + 1;
    var gy = div(j, 1461) - 100100 + div(8 - gm, 6);
    return { gy: gy, gm: gm, gd: gd };
  }

  /** Julian day number of a Jalaali date. */
  function j2d(jy, jm, jd) {
    var r = jalCal(jy, true);
    return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - div(jm, 7) * (jm - 7) + jd - 1;
  }

  function d2j(jdn) {
    var gy = d2g(jdn).gy, jy = gy - 621, r = jalCal(jy, false), jdn1f = g2d(gy, 3, r.march), jd, jm, k;
    k = jdn - jdn1f;
    if (k >= 0) {
      if (k <= 185) {
        jm = 1 + div(k, 31);
        jd = mod(k, 31) + 1;
        return { jy: jy, jm: jm, jd: jd };
      }
      k -= 186;
    } else {
      jy -= 1;
      k += 179;
      if (r.leap === 1) k += 1;
    }
    jm = 7 + div(k, 30);
    jd = mod(k, 30) + 1;
    return { jy: jy, jm: jm, jd: jd };
  }

  var J = {
    MONTHS: ['فروردین', 'اردیبهشت', 'خرداد', 'تیر', 'مرداد', 'شهریور', 'مهر', 'آبان', 'آذر', 'دی', 'بهمن', 'اسفند'],
    WEEK_SHORT: ['ش', 'ی', 'د', 'س', 'چ', 'پ', 'ج'],
    WEEK: ['شنبه', 'یکشنبه', 'دوشنبه', 'سه‌شنبه', 'چهارشنبه', 'پنجشنبه', 'جمعه'],

    /** Jalaali date to epoch day (days since 1970-01-01). */
    toDay: function (jy, jm, jd) { return j2d(jy, jm, jd) - JDN_EPOCH; },
    /** Epoch day to { jy, jm, jd }. */
    ofDay: function (day) { return d2j(day + JDN_EPOCH); },
    /** Epoch day of a JS Date's local calendar date. */
    ofDate: function (d) { return g2d(d.getFullYear(), d.getMonth() + 1, d.getDate()) - JDN_EPOCH; },
    /** Local midnight Date of an epoch day. */
    toDate: function (day) { var g = d2g(day + JDN_EPOCH); return new Date(g.gy, g.gm - 1, g.gd); },

    today: function () { return J.ofDate(new Date()); },

    isLeap: function (jy) { return jalCal(jy, false).leap === 0; },
    daysInMonth: function (jy, jm) {
      if (jm <= 6) return 31;
      if (jm <= 11) return 30;
      return J.isLeap(jy) ? 30 : 29;
    },
    /** 0 = Saturday ... 6 = Friday. */
    weekday: function (day) { return (new Date(day * 86400000).getUTCDay() + 1) % 7; },
    /** Jalaali month n months after (jy, jm); n may be negative. */
    plusMonths: function (jy, jm, n) {
      var i = jy * 12 + (jm - 1) + n;
      var y = Math.floor(i / 12);
      return [y, i - y * 12 + 1];
    },
    /** yyyymm (an integer like 140508) of a month n months after ym. */
    ymPlus: function (ym, n) {
      var r = J.plusMonths(Math.floor(ym / 100), ym % 100, n);
      return r[0] * 100 + r[1];
    },
    ymOf: function (jy, jm) { return jy * 100 + jm; }
  };

  SG.J = J;
})();
