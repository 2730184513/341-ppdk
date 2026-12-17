import type { Bundle } from '../api/types';
import { decodeAudio } from '../media/audio';
import {
  CONTENT_CACHE,
  registerContentResources,
  verifyContentBytes,
} from '../media/content-cache';

export async function prepareResources(
  bundle: Bundle,
  onProgress: (ready: number, total: number) => void,
) {
  const resources = [
    ...new Map(
      bundle.activities
        .flatMap((activity) => activity.resources)
        .map((resource) => [resource.url, resource]),
    ).values(),
  ];
  registerContentResources(resources);
  const cache = await caches.open(CONTENT_CACHE);
  let ready = 0;
  for (const resource of resources) {
    const cached = await cache.match(resource.url);
    async function verify(response: Response) {
      if (!response.ok) throw new Error('Resource unavailable: ' + resource.url);
      const bytes = await response.clone().arrayBuffer();
      await verifyContentBytes(resource.url, bytes, resource);
      if (resource.url.endsWith('.wav')) {
        try {
          await decodeAudio(resource.url, bytes);
        } catch (error) {
          // Verified audio bytes may still fail decoding on muted/restricted devices; degrade to visual-usable mode.
          console.warn('Audio decode degraded to visual-only mode:', resource.url, error);
        }
      }
    }
    if (cached) {
      try {
        await verify(cached);
        onProgress(++ready, resources.length);
        continue;
      } catch {
        // Replace only this damaged entry, and only after the new bytes verify.
      }
    }
    const response = await fetch(resource.url, { cache: 'no-store' });
    await verify(response);
    await cache.put(resource.url, response);
    onProgress(++ready, resources.length);
  }
}
