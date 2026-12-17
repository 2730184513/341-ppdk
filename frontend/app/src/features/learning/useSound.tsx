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
  const alive = useRef(true);
  const pending = useRef<boolean | undefined>(undefined);
  const key = 'sound:' + local.info.contextId;
  useEffect(() => {
    alive.current = true;
    void readLocal<boolean>(key)
      .then(async (stored) => {
        const value = stored ?? local.bundle.settings.soundEnabled;
        if (stored === undefined) await saveLocal(key, value);
        if (alive.current) {
          setEnabled(value);
          setReady(true);
        }
      })
      .catch(() => {
        if (alive.current) setError('Sound preference could not be saved. Try the switch again.');
      });
    return () => {
      alive.current = false;
      stopAudio();
    };
  }, [key, local.bundle.settings.soundEnabled]);
  async function setValue(next: boolean): Promise<boolean> {
    if (writing.current) return false;
    pending.current = next;
    if (!next) {
      stopAudio();
      if (alive.current) setEnabled(false);
    }
    writing.current = true;
    if (alive.current) {
      setBusy(true);
      setError('');
    }
    try {
      await saveLocal(key, next);
      if (alive.current) {
        setEnabled(next);
        setReady(true);
      }
      pending.current = undefined;
      return true;
    } catch {
      if (alive.current) {
        if (!next) setEnabled(true);
        setError('Sound preference could not be saved. Try the switch again.');
      }
      return false;
    } finally {
      writing.current = false;
      if (alive.current) setBusy(false);
    }
  }
  async function toggle() {
    const next = pending.current ?? !enabled;
    return setValue(next);
  }
  async function enable() {
    if (enabled && ready) return true;
    return setValue(true);
  }
  return { enabled, ready, busy, error, toggle, enable };
}

export function SoundToggle({
  sound,
  disabled = false,
  label = 'Sound',
  onLabel = 'On',
  offLabel = 'Off',
}: {
  sound: ReturnType<typeof useSound>;
  disabled?: boolean;
  label?: string;
  onLabel?: string;
  offLabel?: string;
}) {
  return (
    <div className="learning-sound">
      <label className="sound-toggle">
        <Icon name={sound.enabled ? 'sound' : 'sound-off'} size={28} />
        <input
          type="checkbox"
          role="switch"
          checked={sound.enabled}
          disabled={disabled || sound.busy || (!sound.ready && !sound.error)}
          onChange={() => void sound.toggle()}
        />
        {label}: {sound.enabled ? onLabel : offLabel}
      </label>
      {sound.error && <p role="alert">{sound.error}</p>}
    </div>
  );
}
