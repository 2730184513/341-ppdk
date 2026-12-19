import { realmName } from '../storage/realm';

export const CONTENT_CACHE = realmName('ppdk.verified-content.v1');

export type ResourceIntegrity = {
  url: string;
  sha256: string;
  bytes: number;
};

export class ContentIntegrityError extends Error {
  constructor(
    public readonly url: string,
    detail: string,
  ) {
    super(detail);
    this.name = 'ContentIntegrityError';
  }
}

const knownResources = new Map<string, ResourceIntegrity>();

export function registerContentResources(resources: readonly ResourceIntegrity[]) {
  for (const resource of resources) {
    knownResources.set(resource.url, {
      url: resource.url,
      sha256: resource.sha256.toLowerCase(),
      bytes: resource.bytes,
    });
  }
}

export function clearRegisteredContentResources() {
  knownResources.clear();
}

export async function sha256Hex(bytes: ArrayBuffer): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, '0')).join('');
}

export async function verifyContentBytes(
  url: string,
  bytes: ArrayBuffer,
  expected: Pick<ResourceIntegrity, 'sha256' | 'bytes'>,
): Promise<void> {
  if (bytes.byteLength !== expected.bytes) {
    throw new ContentIntegrityError(url, `Resource integrity mismatch: ${url}`);
  }
  const actualHash = await sha256Hex(bytes);
  if (actualHash !== expected.sha256.toLowerCase()) {
    throw new ContentIntegrityError(url, `Resource integrity mismatch: ${url}`);
  }
}

export async function contentResponse(
  url: string,
  expected?: Pick<ResourceIntegrity, 'sha256' | 'bytes'>,
): Promise<Response> {
  const cache = await caches.open(CONTENT_CACHE);
  const cached = await cache.match(url);
  if (cached) {
    if (!cached.ok) throw new Error('Required media is unavailable. Ask an adult for help.');
    return cached;
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error('Required media is unavailable. Ask an adult for help.');

  const integrity = expected ?? knownResources.get(url);
  if (!integrity) return response;

  const buffer = await response.arrayBuffer();
  await verifyContentBytes(url, buffer, integrity);

  const verified = new Response(buffer, {
    status: response.status,
    statusText: response.statusText,
    headers: new Headers(response.headers),
  });
  await cache.put(url, verified.clone());
  return verified;
}
