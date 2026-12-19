import { Button } from '../../components/Button';
import { Icon } from '../../components/Icon';
import { Dialog } from '../../components/ui';
import type { useSoundCheck } from './useSoundCheck';

/** Presents the playback state owned by useSoundCheck. */
export function SoundCheckDialog({ sound }: { sound: ReturnType<typeof useSoundCheck> }) {
  return (
    <>
      {sound.open && (
        <Dialog title="Check sound" surfaceId="S-24" onClose={sound.close}>
          <div className="sound-check-content">
            <span aria-hidden="true">
              <Icon name="sound" size={48} />
            </span>
            <strong>Sound is on</strong>
            <p>
              Play this activity instruction and use the device volume control. To prepare without
              sound, return to the profile, save sound off, then prepare again.
            </p>
            <div role="status" aria-live="polite">
              {sound.status === 'pending' && 'Starting playback…'}
              {sound.status === 'success' && 'Test sound started.'}
              {sound.status === 'failure' &&
                'Sound could not play. Retry, or save sound off in the profile and prepare again.'}
            </div>
            <div className="sound-check-actions">
              <Button
                data-safe
                pending={sound.status === 'pending'}
                onClick={() => void sound.play()}
              >
                Play test
              </Button>
              <Button variant="secondary" onClick={sound.close}>
                Done
              </Button>
            </div>
          </div>
        </Dialog>
      )}
    </>
  );
}
