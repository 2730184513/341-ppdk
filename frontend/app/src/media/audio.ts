import { contentResponse } from './content-cache';
const RESUME_TIMEOUT_MS = 1500;
let context: AudioContext | undefined;
let source: AudioBufferSourceNode | undefined;
let generation = 0;
const decoded = new Map<string, AudioBuffer>();
function audioContext() {
  if (typeof AudioContext === 'undefined') throw new Error('Audio playback is unavailable.');
  context ??= new AudioContext();
  return context;
}
async function resumeWithTimeout(ctx: AudioContext) {
  if (ctx.state === 'running') return;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    await Promise.race([
      ctx.resume(),
      new Promise<never>((_, reject) => {
        timer = setTimeout(
          () => reject(new Error('Audio playback did not become ready in time.')),
          RESUME_TIMEOUT_MS,
        );
      }),
    ]);
  } finally {
    if (timer !== undefined) clearTimeout(timer);
  }
}
export async function decodeAudio(url: string, bytes: ArrayBuffer) {
  decoded.set(url, await audioContext().decodeAudioData(bytes.slice(0)));
}
export async function playAudio(url: string) {
  const requestedAt = performance.now();
  const requestGeneration = ++generation;
  const ctx = audioContext();
  await resumeWithTimeout(ctx);
  if (ctx.state !== 'running') throw new Error('Audio playback was not enabled.');
  if (!decoded.has(url)) {
    const response = await contentResponse(url);
    if (!response.ok) throw new Error('Audio is unavailable.');
    await decodeAudio(url, await response.arrayBuffer());
  }
  if (requestGeneration !== generation) throw new DOMException('Playback cancelled.', 'AbortError');
  stopCurrentSource();
  const nextSource = ctx.createBufferSource();
  nextSource.buffer = decoded.get(url)!;
  nextSource.connect(ctx.destination);
  nextSource.onended = () => {
    if (source === nextSource) source = undefined;
    try {
      nextSource.disconnect();
    } catch {
      // Node may already be disconnected.
    }
  };
  source = nextSource;
  const scheduledAt = performance.now();
  nextSource.start(ctx.currentTime);
  const metrics = window as unknown as { __PPDK_AUDIO__?: { url: string; ms: number }[] };
  metrics.__PPDK_AUDIO__ ??= [];
  metrics.__PPDK_AUDIO__.push({ url, ms: scheduledAt - requestedAt });
  return scheduledAt;
}
export function stopAudio() {
  generation++;
  stopCurrentSource();
}
function stopCurrentSource() {
  const currentSource = source;
  source = undefined;
  if (!currentSource) return;
  currentSource.onended = null;
  try {
    currentSource.stop();
  } catch {
    // Ignore InvalidStateError if the source already ended or was never started.
  }
  try {
    currentSource.disconnect();
  } catch {
    // Ignore disconnect errors on already-detached audio nodes.
  }
}
