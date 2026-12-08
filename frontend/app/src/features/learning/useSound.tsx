import { useEffect, useRef, useState } from 'react';
import { readLocal, saveLocal, type LocalContext } from '../../storage/database';
import { stopAudio } from '../../media/audio';
import { Icon } from '../../components/Icon';

/** Playback preference belongs to this Context, never to its frozen settings. */
export function useSound(local: LocalContext) {
  const [enabled, setEnabled] = useState(local.bundle.settings.soundEnabled);
  const [ready, setReady] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const writing = useRef(false);
  const pending = useRef<boolean | undefined>(undefined);
  const key = 'sound:' + local.info.contextId;
  useEffect(() => {
    let alive = true;
    void readLocal<boolean>(key)
      .then(async (stored) => {
        const value = stored ?? local.bundle.settings.soundEnabled;
        if (stored === undefined) await saveLocal(key, value);
        if (alive) {
          setEnabled(value);
          setReady(true);
        }
      })
      .catch(() => {
        if (alive) setError('Sound preference could not be saved. Try the switch again.');
      });
    return () => {
      alive = false;
      stopAudio();
    };
  }, [key, local.bundle.settings.soundEnabled]);
  async function toggle() {
    if (writing.current) return;
    const next = pending.current ?? !enabled;
    pending.current = next;
    if (!next) {
      stopAudio();
      setEnabled(false);
    }
    writing.current = true;
    setBusy(true);
    setError('');
    try {
      await saveLocal(key, next);
      setEnabled(next);
      setReady(true);
      pending.current = undefined;
    } catch {
      setError('Sound preference could not be saved. Try the switch again.');
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }
  return { enabled, ready, busy, error, toggle };
}

export function SoundToggle({
  sound,
  disabled = false,
}: {
  sound: ReturnType<typeof useSound>;
  disabled?: boolean;
}) {
  return (
    <div className="learning-sound">
      <label className="sound-toggle">
        <Icon name={sound.enabled ? 'sound' : 'sound-off'} size={28} />
        <input
          type="checkbox"
          checked={sound.enabled}
          disabled={disabled || sound.busy || (!sound.ready && !sound.error)}
          onChange={() => void sound.toggle()}
        />
        Sound: {sound.enabled ? 'On' : 'Off'}
      </label>
      {sound.error && <p role="alert">{sound.error}</p>}
    </div>
  );
}
