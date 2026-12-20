// BoliBazz service worker: makes the app installable and opens the app shell when the network drops.
// API responses are NEVER cached: they hold private organizer data and live scores that must be fresh.
// shortcut: hashed /assets files pile up in the cache across releases; bump CACHE to clear them if it matters.
const CACHE = 'bolibazz-v1';
const SHELL = ['/', '/manifest.json', '/icons/icon-192.png'];

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  const url = new URL(req.url);
  if (req.method !== 'GET' || url.origin !== self.location.origin) return;
  if (['/api/', '/v3/', '/swagger-ui'].some((p) => url.pathname.startsWith(p))) return;

  if (req.mode === 'navigate') {
    // Network first so a new release shows at once; the cached shell only when offline.
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res.ok) { // never keep an error page (e.g. a proxy 502 during a restart) as the offline shell
            const copy = res.clone();
            caches.open(CACHE).then((c) => c.put('/', copy));
          }
          return res;
        })
        .catch(() => caches.match('/')),
    );
    return;
  }

  if (url.pathname.startsWith('/assets/') || url.pathname.startsWith('/icons/')) {
    // File names under /assets carry a content hash, so a cached copy is never stale.
    event.respondWith(
      caches.match(req).then((hit) => hit || fetch(req).then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(req, copy));
        }
        return res;
      })),
    );
  }
});
