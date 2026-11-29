import { useEffect, useRef, useState } from 'react';
import { playAudio, stopAudio } from '../../media/audio';

/** Owns the dialog playback lifecycle, not the handover operation. */
export function useSoundCheck(audioUrl: string | undefined) {
  const [checked, setChecked] = useState(false);
  const [open, setOpen] = useState(false);
  const [status, setStatus] = useState<'idle' | 'pending' | 'success' | 'failure'>('idle');
  const generation = useRef(0);
  const pending = useRef(false);
  useEffect(
    () => () => {
      generation.current++;
      stopAudio();
    },
    [],
  );
  function close() {
    generation.current++;
    pending.current = false;
    stopAudio();
    setOpen(false);
    setStatus('idle');
  }
  async function play() {
    if (!audioUrl || pending.current) return;
    const attempt = ++generation.current;
    pending.current = true;
    setChecked(false);
    setStatus('pending');
    try {
      await playAudio(audioUrl);
      if (attempt !== generation.current) return;
      setChecked(true);
      setStatus('success');
    } catch (error) {
      if (attempt !== generation.current) return;
      setChecked(false);
      if (!(error instanceof DOMException && error.name === 'AbortError')) setStatus('failure');
    } finally {
      if (attempt === generation.current) pending.current = false;
    }
  }
  return { checked, reset: () => setChecked(false), open, setOpen, status, close, play };
}
