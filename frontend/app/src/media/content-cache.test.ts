import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  clearRegisteredContentResources,
  CONTENT_CACHE,
  ContentIntegrityError,
  contentResponse,
  registerContentResources,
  sha256Hex,
} from './content-cache';

function createMemoryCacheStorage() {
  const stores = new Map<string, Map<string, Response>>();
  const putSpies = new Map<
    string,
    ReturnType<typeof vi.fn<(request: RequestInfo | URL, response: Response) => Promise<void>>>
  >();
  const storage = {
    open: vi.fn(async (name: string) => {
      if (!stores.has(name)) stores.set(name, new Map());
      const map = stores.get(name)!;
      if (!putSpies.has(name)) {
        putSpies.set(
          name,
          vi.fn<(request: RequestInfo | URL, response: Response) => Promise<void>>(
            async (request, response) => {
              map.set(String(request), response);
            },
          ),
        );
      }
      return {
        match: vi.fn(async (request: RequestInfo | URL) => map.get(String(request))?.clone()),
        put: putSpies.get(name)!,
      };
    }),
  };
  return { storage, stores, putSpies };
}

async function makePayload(text: string) {
  const encoded = new TextEncoder().encode(text);
  const buffer = encoded.buffer.slice(encoded.byteOffset, encoded.byteOffset + encoded.byteLength);
  return {
    text,
    buffer,
    bytes: buffer.byteLength,
    sha256: await sha256Hex(buffer),
  };
}

describe('contentResponse fallback integrity verification (FE-15)', () => {
  let memory: ReturnType<typeof createMemoryCacheStorage>;

  beforeEach(() => {
    clearRegisteredContentResources();
    memory = createMemoryCacheStorage();
    vi.stubGlobal('caches', memory.storage);
  });

  afterEach(() => {
    clearRegisteredContentResources();
    vi.unstubAllGlobals();
  });

  it('returns pre-verified cached responses on fast path without calling fetch (offline compatible)', async () => {
    const url = '/content/object-recognition/v1/cup-c1.svg';
    const cache = await memory.storage.open(CONTENT_CACHE);
    await cache.put(url, new Response('<svg>cached</svg>', { status: 200 }));
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);

    const response = await contentResponse(url);
    expect(await response.text()).toBe('<svg>cached</svg>');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('verifies sha256 and bytes on cache miss, writes back to CONTENT_CACHE, and serves verified bytes', async () => {
    const url = '/content/asas-komunikasi-ms/v1/minum-air-c3.svg';
    const payload = await makePayload(
      '<svg xmlns="http://www.w3.org/2000/svg"><circle r="10"/></svg>',
    );
    registerContentResources([{ url, sha256: payload.sha256, bytes: payload.bytes }]);
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response(payload.buffer.slice(0), {
            status: 200,
            headers: { 'Content-Type': 'image/svg+xml' },
          }),
      ),
    );

    const response = await contentResponse(url);
    expect(await response.text()).toBe(payload.text);
    expect(memory.putSpies.get(CONTENT_CACHE)).toHaveBeenCalledTimes(1);

    const stored = memory.stores.get(CONTENT_CACHE)?.get(url);
    expect(stored).toBeDefined();
    expect(await stored!.text()).toBe(payload.text);
  });

  it('rejects byte-length mismatch without polluting CONTENT_CACHE', async () => {
    const url = '/content/everyday-communication/v1/drink-water-c1.svg';
    const expected = await makePayload('<svg>expected-content</svg>');
    const tampered = await makePayload('<svg>short</svg>');
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(tampered.buffer.slice(0), { status: 200 })),
    );

    await expect(
      contentResponse(url, { sha256: expected.sha256, bytes: expected.bytes }),
    ).rejects.toThrow(ContentIntegrityError);
    expect(memory.putSpies.get(CONTENT_CACHE)).not.toHaveBeenCalled();
    expect(memory.stores.get(CONTENT_CACHE)?.has(url)).toBe(false);
  });

  it('rejects sha256 mismatch with identical byte length without polluting CONTENT_CACHE', async () => {
    const url = '/content/social-greetings/v1/say-hello-c2.svg';
    const expected = await makePayload('<svg>AAAA</svg>');
    const tampered = await makePayload('<svg>BBBB</svg>');
    expect(tampered.bytes).toBe(expected.bytes);
    registerContentResources([{ url, sha256: expected.sha256, bytes: expected.bytes }]);
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(tampered.buffer.slice(0), { status: 200 })),
    );

    await expect(contentResponse(url)).rejects.toThrow(/Resource integrity mismatch/);
    expect(memory.putSpies.get(CONTENT_CACHE)).not.toHaveBeenCalled();
    expect(memory.stores.get(CONTENT_CACHE)?.has(url)).toBe(false);
  });

  it('throws controlled error on HTTP failure without writing to CONTENT_CACHE', async () => {
    const url = '/content/missing.svg';
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response('missing', { status: 404 })),
    );

    await expect(contentResponse(url)).rejects.toThrow(/Required media is unavailable/);
    expect(memory.putSpies.get(CONTENT_CACHE)).not.toHaveBeenCalled();
  });

  it('does not write unverified responses to CONTENT_CACHE when no integrity metadata is registered', async () => {
    const url = '/content/unregistered-story-preview.svg';
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response('<svg>preview</svg>', { status: 200 })),
    );

    const response = await contentResponse(url);
    expect(await response.text()).toBe('<svg>preview</svg>');
    expect(memory.putSpies.get(CONTENT_CACHE)).not.toHaveBeenCalled();
  });
});
