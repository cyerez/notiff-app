/*
 * Local data store for the web app. Everything the user writes stays in this browser (localStorage).
 *
 * The interface is deliberately the same shape a server-synced store would have:
 *   get() · subscribe(fn) · commit(fn) · replaceState(obj) · exportJson() · clearAll() · uid()
 * so later a per-user cloud store can replace SG.Store without touching the views.
 */
(function () {
  'use strict';
  var SG = (window.SG = window.SG || {});

  var KEY = 'shakhegav.v1';
  var VERSION = 1;

  function empty() {
    return {
      version: VERSION,
      accounts: [],
      tx: [],
      bills: [],
      debts: [],
      cheques: [],
      goals: [],
      budget: [],
      tasks: [],
      settings: { theme: 'auto', prices: { at: 0, quotes: [] }, seenWelcome: false },
      meta: { createdAt: Date.now(), updatedAt: 0 }
    };
  }

  function arr(v) { return Array.isArray(v) ? v : []; }

  function normalize(s) {
    var base = empty();
    if (!s || typeof s !== 'object') return base;
    base.accounts = arr(s.accounts).filter(function (a) { return a && a.id && a.name; }).map(function (a) {
      return {
        id: String(a.id), name: String(a.name || ''), bank: String(a.bank || 'other'),
        kind: a.kind === 'cash' || a.kind === 'card' ? a.kind : 'bank',
        initial: Math.round(Number(a.initial) || 0), order: Number(a.order) || 0, created: Number(a.created) || 0
      };
    }).sort(function (x, y) { return x.order - y.order || x.created - y.created; });
    base.tx = arr(s.tx).filter(function (t) { return t && t.id && Number(t.amount) > 0; }).map(function (t) {
      return {
        id: String(t.id), type: t.type === 'in' ? 'in' : 'out', amount: Math.round(Number(t.amount) || 0),
        cat: String(t.cat || 'other'), accountId: t.accountId ? String(t.accountId) : '',
        day: Math.round(Number(t.day) || 0), note: String(t.note || ''), planId: t.planId ? String(t.planId) : '',
        created: Number(t.created) || 0
      };
    });
    base.bills = arr(s.bills).filter(function (b) { return b && b.id && b.title; }).map(function (b) {
      return {
        id: String(b.id), kind: b.kind === 'bill' ? 'bill' : 'installment', title: String(b.title || ''),
        amount: Math.round(Number(b.amount) || 0), total: Math.max(0, Math.round(Number(b.total) || 0)),
        startDay: Math.round(Number(b.startDay) || 0), day: Math.min(31, Math.max(1, Math.round(Number(b.day) || 1))),
        remaining: Math.max(0, Math.round(Number(b.remaining) || 0)), note: String(b.note || ''),
        created: Number(b.created) || 0
      };
    });
    base.debts = arr(s.debts).filter(function (d) { return d && d.id && Number(d.amount) > 0; }).map(function (d) {
      return {
        id: String(d.id), person: String(d.person || ''), amount: Math.round(Number(d.amount) || 0),
        iOwe: !!d.iOwe, dueDay: Math.round(Number(d.dueDay) || 0), note: String(d.note || ''),
        settled: !!d.settled, created: Number(d.created) || 0
      };
    });
    base.cheques = arr(s.cheques).filter(function (c) { return c && c.id && Number(c.amount) > 0; }).map(function (c) {
      return {
        id: String(c.id), person: String(c.person || ''), amount: Math.round(Number(c.amount) || 0),
        dueDay: Math.round(Number(c.dueDay) || 0), incoming: !!c.incoming, number: String(c.number || ''),
        status: c.status === 'cleared' || c.status === 'bounced' ? c.status : 'pending', created: Number(c.created) || 0
      };
    });
    base.goals = arr(s.goals).filter(function (g) { return g && g.id && Number(g.target) > 0; }).map(function (g) {
      return {
        id: String(g.id), title: String(g.title || ''), target: Math.round(Number(g.target) || 0),
        saved: Math.max(0, Math.round(Number(g.saved) || 0)), monthly: Math.max(0, Math.round(Number(g.monthly) || 0)),
        created: Number(g.created) || 0
      };
    });
    base.budget = arr(s.budget).filter(function (l) { return l && l.id && l.title; }).map(function (l) {
      return {
        id: String(l.id), title: String(l.title || ''), amount: Math.round(Number(l.amount) || 0),
        income: !!l.income, monthly: !!l.monthly, month: Math.round(Number(l.month) || 0),
        until: Math.round(Number(l.until) || 0), created: Number(l.created) || 0
      };
    });
    base.tasks = arr(s.tasks).filter(function (t) { return t && t.id && t.title; }).map(function (t) {
      return {
        id: String(t.id), title: String(t.title || ''), done: !!t.done,
        priority: t.priority === 1 || t.priority === 2 ? t.priority : 0,
        dueDay: Math.round(Number(t.dueDay) || 0), note: String(t.note || ''), created: Number(t.created) || 0
      };
    });
    var st = s.settings && typeof s.settings === 'object' ? s.settings : {};
    base.settings.theme = st.theme === 'light' || st.theme === 'dark' ? st.theme : 'auto';
    base.settings.seenWelcome = !!st.seenWelcome;
    var pr = st.prices && typeof st.prices === 'object' ? st.prices : {};
    base.settings.prices = {
      at: Number(pr.at) || 0,
      quotes: arr(pr.quotes).filter(function (q) { return q && q.key; }).map(function (q) {
        return { key: String(q.key), label: String(q.label || ''), rial: Math.round(Number(q.rial) || 0), changePct: Number(q.changePct) || 0 };
      })
    };
    base.meta.createdAt = Number(s.meta && s.meta.createdAt) || Date.now();
    base.meta.updatedAt = Number(s.meta && s.meta.updatedAt) || 0;
    return base;
  }

  var state = load();
  var listeners = [];
  var saveFailed = false;

  function load() {
    try {
      var raw = localStorage.getItem(KEY);
      if (!raw) return empty();
      return normalize(JSON.parse(raw));
    } catch (e) {
      return empty();
    }
  }

  function persist() {
    state.meta.updatedAt = Date.now();
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
      saveFailed = false;
    } catch (e) {
      if (!saveFailed) {
        saveFailed = true;
        setTimeout(function () {
          if (SG.UI && SG.UI.toast) SG.UI.toast('حافظهٔ مرورگر پر است؛ فضا خالی کن یا پشتیبان بگیر.', 'error');
        }, 0);
      }
    }
  }

  function emit() {
    listeners.slice().forEach(function (fn) { try { fn(state); } catch (e) { console.error(e); } });
  }

  function uid() {
    return Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
  }

  function commit(fn) {
    fn(state);
    persist();
    emit();
  }

  /** Replace everything (restore from a backup file). Throws when the object is not a backup. */
  function replaceState(obj) {
    if (!obj || typeof obj !== 'object' || obj.app !== 'shakhegav-web' || !obj.version) {
      throw new Error('not a backup');
    }
    state = normalize(obj);
    persist();
    emit();
  }

  function exportJson() {
    var copy = JSON.parse(JSON.stringify(state));
    copy.app = 'shakhegav-web';
    copy.exportedAt = new Date().toISOString();
    return JSON.stringify(copy, null, 1);
  }

  function clearAll() {
    var theme = state.settings.theme;
    state = empty();
    state.settings.theme = theme;
    state.settings.seenWelcome = true;
    persist();
    emit();
  }

  SG.Store = {
    KEY: KEY,
    get: function () { return state; },
    subscribe: function (fn) { listeners.push(fn); return function () { listeners = listeners.filter(function (f) { return f !== fn; }); }; },
    commit: commit,
    replaceState: replaceState,
    exportJson: exportJson,
    clearAll: clearAll,
    uid: uid
  };
})();
