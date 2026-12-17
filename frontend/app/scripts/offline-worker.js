// Source for public/ppdk-worker.js. Install one worker: app-shell routing and unchanged MSW.
const ppdkShellCache = 'ppdk.app-shell.v1';
const ppdkUiCache = 'ppdk.ui-art.v1';
addEventListener('message', (event) => {
  // MSW normally unregisters on the last CLIENT_CLOSED. This combined worker
  // must keep its app-shell registration for a real close/reopen while offline.
  // This small adapter is pinned to MSW 2.12.10's classic-worker lexical binding.
  // generate-worker verifies the binding before producing the combined worker.
  // Keep the vendor file unchanged while releasing the closed client from its set.
  if (event.data === 'CLIENT_CLOSED') {
    event.stopImmediatePropagation();
    const clientId = Reflect.get(event.source || {}, 'id');
    if (clientId) activeClientIds.delete(clientId);
  }
});
addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  const navigation = event.request.mode === 'navigate';
  const appAsset =
    /^\/(assets|src|node_modules|@vite|@react-refresh)\//.test(url.pathname) ||
    url.pathname === '/@react-refresh';
  // Vite's ?import PNG modules are JavaScript shell dependencies, not image bytes.
  const uiImage = appAsset && url.pathname.endsWith('.png') && !url.searchParams.has('import');
  if (
    url.origin !== self.location.origin ||
    event.request.method !== 'GET' ||
    (!navigation && !appAsset)
  )
    return;
  // MSW owns /api requests. Only this listener owns app files, including cold offline navigation.
  event.stopImmediatePropagation();
  event.respondWith(
    (async () => {
      const cache = await caches.open(uiImage ? ppdkUiCache : ppdkShellCache);
      const cacheKey = new URL(event.request.url);
      const verificationFetch = cacheKey.searchParams.has('ppdk-ui-verify');
      // Preserve Vite's bare ?import key exactly; deleting an absent parameter
      // would serialize it as ?import= and miss the prepared JavaScript entry.
      if (verificationFetch) cacheKey.searchParams.delete('ppdk-ui-verify');
      if (uiImage && !verificationFetch && event.request.cache !== 'no-store') {
        const prepared = await cache.match(cacheKey.href, { ignoreVary: true });
        if (prepared) return prepared;
      }
      try {
        const response = await fetch(event.request);
        // Only prepareUiAssets may write PNGs, after SHA/decode/dimension checks.
        if (response.ok && !uiImage)
          await cache.put(navigation ? '/index.html' : event.request, response.clone());
        return response;
      } catch {
        // Public app files are scoped to this origin; Vite's Vary: Origin must not
        // make a prewarmed fetch miss the same file requested as a module script.
        const cached = await cache.match(navigation ? '/index.html' : cacheKey.href, {
          ignoreVary: true,
        });
        return (
          cached ??
          new Response('This app is not prepared offline. Reconnect on the original device.', {
            status: 503,
            headers: { 'Content-Type': 'text/plain' },
          })
        );
      }
    })(),
  );
});
importScripts('./mockServiceWorker.js');
