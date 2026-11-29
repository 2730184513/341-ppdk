import { realmName } from '../storage/realm';
export const CONTENT_CACHE = realmName('ppdk.verified-content.v1');
export async function contentResponse(url: string) {
  const cache = await caches.open(CONTENT_CACHE);
  const response = (await cache.match(url)) ?? (await fetch(url));
  if (!response.ok) throw new Error('Required media is unavailable. Ask an adult for help.');
  return response;
}
