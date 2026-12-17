import { afterEach, beforeEach, expect, it, vi } from 'vitest';

beforeEach(() => {
  vi.resetModules();
  vi.useFakeTimers();
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

it('times out a hung AudioContext.resume() instead of permanently locking Replay', async () => {
  class HungAudioContext {
    state = 'suspended';
    resume = vi.fn(() => new Promise<void>(() => undefined));
  }
  vi.stubGlobal('AudioContext', HungAudioContext);
  const { playAudio } = await import('./audio');
  const pending = playAudio('/content/object-recognition/v1/cup.wav');
  const assertion = expect(pending).rejects.toThrow(/did not become ready/i);
  await vi.advanceTimersByTimeAsync(1600);
  await assertion;
});

it('tolerates InvalidStateError inside stopAudio() without breaking callers', async () => {
  const stop = vi.fn(() => {
    throw new DOMException('Cannot stop', 'InvalidStateError');
  });
  const disconnect = vi.fn();
  const start = vi.fn();
  class MockAudioContext {
    state = 'running';
    currentTime = 0;
    destination = {};
    resume = vi.fn(async () => undefined);
    decodeAudioData = vi.fn(async () => ({ duration: 1 }) as unknown as AudioBuffer);
    createBufferSource = vi.fn(() => ({
      buffer: null,
      onended: null,
      connect: vi.fn(),
      start,
      stop,
      disconnect,
    }));
  }
  vi.stubGlobal('AudioContext', MockAudioContext);
  vi.stubGlobal('window', {});
  const { decodeAudio, playAudio, stopAudio } = await import('./audio');
  await decodeAudio('/content/test.wav', new ArrayBuffer(8));
  await playAudio('/content/test.wav');
  expect(start).toHaveBeenCalledTimes(1);
  expect(() => stopAudio()).not.toThrow();
  expect(stop).toHaveBeenCalledTimes(1);
  expect(disconnect).toHaveBeenCalledTimes(1);
});
