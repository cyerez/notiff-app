/* شاخ گاو — landing page: live prices strip inside the "prices" feature tile.
   Reads the same-origin /api/prices relay (tgju.org). Values in `p` are rial; toman = rial / 10. */
(function () {
  'use strict';

  var FA = '۰۱۲۳۴۵۶۷۸۹';
  function fa(n) { return String(n).replace(/\d/g, function (d) { return FA[+d]; }); }
  function money(n) { return fa(String(Math.round(n)).replace(/\B(?=(\d{3})+(?!\d))/g, '٬')); }

  var box = document.getElementById('lp');
  if (!box) return;
  var rows = [].slice.call(box.querySelectorAll('.lp-row[data-k]'));
  var foot = box.querySelector('.lp-foot');
  var footDefault = foot ? foot.textContent : '';

  function render(quotes) {
    var shown = 0;
    rows.forEach(function (row) {
      var q = quotes[row.getAttribute('data-k')];
      var rial = q ? parseInt(String(q.p || '').replace(/,/g, '').split('.')[0], 10) : NaN;
      var val = row.querySelector('.lp-val');
      var chg = row.querySelector('.lp-chg');
      if (!q || !(rial > 0)) { row.hidden = true; return; }
      row.hidden = false;
      shown++;
      val.textContent = money(rial / 10) + ' تومان';
      var dp = Math.abs(parseFloat(q.dp) || 0);
      var d = parseFloat(q.d) || 0;
      var hasChange = isFinite(parseFloat(q.dp)) && (dp > 0 || d !== 0);
      if (hasChange) {
        var down = String(q.dt || '').toLowerCase() === 'low' || d < 0;
        chg.className = 'lp-chg ' + (down ? 'down' : 'up');
        chg.textContent = (down ? '▼ ' : '▲ ') + fa(dp.toFixed(dp < 10 ? 1 : 0)) + '٪';
        chg.hidden = false;
      } else {
        chg.textContent = '';
        chg.hidden = true;
      }
    });
    if (!shown) throw new Error('no quotes');
    var now = new Date();
    if (foot) foot.textContent = 'قیمت‌های امروز، ساعت ' + fa(('0' + now.getHours()).slice(-2)) + ':' + fa(('0' + now.getMinutes()).slice(-2)) + ' — از tgju.org';
    box.classList.add('lp-ready');
  }

  function fail() {
    box.classList.add('lp-fail');
    if (foot) foot.textContent = 'قیمت‌ها همین حالا در دسترس نیست — در وب‌اپ دوباره امتحان کن';
  }

  var ctrl = typeof AbortController === 'function' ? new AbortController() : null;
  var timer = setTimeout(function () { if (ctrl) ctrl.abort(); }, 8000);

  fetch('/api/prices', { cache: 'no-store', signal: ctrl ? ctrl.signal : undefined })
    .then(function (r) { if (!r.ok) throw new Error('http ' + r.status); return r.json(); })
    .then(function (data) {
      clearTimeout(timer);
      if (data && data.current) return data.current;
      throw new Error('shape');
    })
    .then(render)
    .catch(function () { clearTimeout(timer); fail(); });
})();
