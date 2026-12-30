/* Service worker for the شاخ گاو web app: offline shell, network for live prices only. */
var CACHE = 'shakhegav-web-v2';
var SHELL = [
  './',
  './index.html',
  './css/app.css',
  './js/jalali.js',
  './js/util.js',
  './js/store.js',
  './js/logic.js',
  './js/ui.js',
  './js/views.js',
  './js/forms.js',
  './js/app.js',
  './manifest.webmanifest',
  './icons/icon-192.png',
  './icons/icon-512.png',
  './icons/apple-touch-icon.png',
  './icons/favicon-64.png',
  '../fonts/Vazirmatn-Regular.ttf',
  '../fonts/Vazirmatn-Medium.ttf',
  '../fonts/Vazirmatn-Bold.ttf',
  '../fonts/Lalezar-Regular.ttf'
];

self.addEventListener('install', function (event) {
  event.waitUntil(
    caches.open(CACHE).then(function (cache) {
      // Add one by one so a single missing file does not fail the whole install.
      return Promise.all(SHELL.map(function (url) {
        return cache.add(new Request(url, { cache: 'reload' })).catch(function () { /* optional */ });
      }));
    }).then(function () { return self.skipWaiting(); })
  );
});

self.addEventListener('activate', function (event) {
  event.waitUntil(
    caches.keys().then(function (keys) {
      return Promise.all(keys.map(function (k) { return k === CACHE ? null : caches.delete(k); }));
    }).then(function () { return self.clients.claim(); })
  );
});

function store(req, res) {
  if (res && res.ok && res.type === 'basic') {
    var copy = res.clone();
    caches.open(CACHE).then(function (c) { c.put(req, copy); });
  }
  return res;
}

self.addEventListener('fetch', function (event) {
  var req = event.request;
  if (req.method !== 'GET') return;
  var url;
  try { url = new URL(req.url); } catch (e) { return; }
  if (url.origin !== self.location.origin) return;
  // Live prices always go to the network; never cached.
  if (url.pathname.indexOf('/api/') === 0) return;

  var isPage = req.mode === 'navigate';
  // Pages, scripts, styles and the manifest: network first so updates land right away, cache when offline.
  // Images and fonts never change: cache first.
  var freshFirst = isPage || /\.(js|css|webmanifest|html)$/.test(url.pathname);
  var cacheKey = isPage ? './index.html' : req;

  if (freshFirst) {
    event.respondWith(
      fetch(req).then(function (res) { return store(cacheKey, res); })
        .catch(function () {
          return caches.match(cacheKey).then(function (hit) { return hit || caches.match('./'); });
        })
    );
    return;
  }

  event.respondWith(
    caches.match(req).then(function (hit) {
      return hit || fetch(req).then(function (res) { return store(req, res); });
    })
  );
});
