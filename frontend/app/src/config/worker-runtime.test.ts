import { afterEach, expect, test, vi } from 'vitest';

class Channel {
  port1 = {
    onmessage: null as ((event: { data: unknown }) => void) | null,
    close() {},
  };
  port2 = { postMessage: (data: unknown) => this.port1.onmessage?.({ data }) };
}

function installFixture(live = false) {
  const mode = live ? 'local-live' : 'mock';
  const realm = live ? 'unit-provider' : 'default';
  function worker(respond: boolean) {
    return {
      respond,
      scriptURL: live
        ? 'https://localhost/ppdk-live-worker.js?realm=unit-provider'
        : 'https://localhost/ppdk-worker.js',
      state: 'activated',
      postMessage(data: { nonce: string; type: string }, ports: Channel['port2'][]) {
        if (this.respond)
          ports[0].postMessage(
            data.type === 'PPDK_IDENTIFY'
              ? { nonce: data.nonce, mode, realm, version: 2 }
              : { nonce: data.nonce, allowed: false },
          );
      },
    };
  }
  const initial = worker(true);
  const serviceWorker = Object.assign(new EventTarget(), {
    controller: live ? null : (initial as ReturnType<typeof worker> | null),
    getRegistration: async () => ({
      scope: 'https://localhost/',
      active: initial,
      waiting: null,
      installing: null,
    }),
  });
  vi.doMock('./runtime', () => ({
    isMock: !live,
    runtimeConfig: { apiMode: mode, realmId: realm },
    runtimeProblem: () => undefined,
  }));
  vi.stubGlobal('MessageChannel', Channel);
  vi.stubGlobal('location', { origin: 'https://localhost', href: 'https://localhost/login' });
  vi.stubGlobal('localStorage', { getItem: () => null, setItem() {} });
  vi.stubGlobal('navigator', {
    serviceWorker,
    locks: { request: async (_name: string, run: () => Promise<void>) => run() },
  });
  vi.stubGlobal('dispatchEvent', (event: Event) => new EventTarget().dispatchEvent(event));
  return { serviceWorker, worker };
}

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.doUnmock('./runtime');
  vi.resetModules();
});

test.each([false, true])(
  'an obsolete controller timeout cannot pause newer validation (same worker: %s)',
  async (sameWorker) => {
    vi.useFakeTimers();
    const { serviceWorker, worker } = installFixture();
    const runtime = await import('./worker-runtime');
    const { assertApiTransportReady } = await import('../api/transport');
    await runtime.startRuntime();
    expect(runtime.runtimeStatus().ready).toBe(true);

    // The first check never replies; the next check verifies before its timeout.
    const delayed = worker(false);
    serviceWorker.controller = delayed;
    serviceWorker.dispatchEvent(new Event('controllerchange'));
    expect(runtime.runtimeStatus().ready).toBe(false);
    delayed.respond = true;
    serviceWorker.controller = sameWorker ? delayed : worker(true);
    serviceWorker.dispatchEvent(new Event('controllerchange'));
    await vi.waitFor(() => expect(runtime.runtimeStatus().ready).toBe(true));
    await vi.advanceTimersByTimeAsync(4001);

    expect(runtime.runtimeStatus().ready).toBe(true);
    expect(assertApiTransportReady).not.toThrow();
  },
);

test('verified online live access does not promise offline access without a controller', async () => {
  const { serviceWorker } = installFixture(true);
  const runtime = await import('./worker-runtime');
  const { assertApiTransportReady } = await import('../api/transport');
  await runtime.startRuntime();
  expect(serviceWorker.controller).toBeNull();
  expect(runtime.runtimeStatus().ready).toBe(true);
  expect(assertApiTransportReady).not.toThrow();
  expect(runtime.assertOfflineReady).toThrow('The offline worker is not ready');
});
