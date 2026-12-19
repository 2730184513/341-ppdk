import { Button } from '../../components/Button';
import { Checklist, Notice, Panel } from '../../components/ui';
import { FrozenHandoff } from './FrozenHandoff';
import type { useHandoffController } from './useHandoffController';

type Props = Pick<
  ReturnType<typeof useHandoffController>,
  'local' | 'busy' | 'unknown' | 'checks' | 'checkFailure' | 'sound'
> & { studentId: string };

export function PreparedHandoffStatus({
  local,
  busy,
  unknown,
  checks,
  checkFailure,
  sound,
  studentId,
}: Props) {
  return (
    <>
      {local && (
        <>
          <FrozenHandoff local={local} locked={busy || unknown} studentId={studentId} />
          <div className="section-gap">
            <Panel title="Device checks">
              <Checklist checks={checks} />
              {checkFailure && (
                <div className="section-gap">
                  <Notice title="Not ready yet" tone="warning" live="alert">
                    {checks.find((check) => check.state === 'failed')?.label ?? 'Device'} check did
                    not complete. Check this browser’s storage and connection, then choose Retry
                    checks. Existing saved work is kept.
                  </Notice>
                </div>
              )}
            </Panel>
          </div>
          {local.bundle.settings.soundEnabled && (
            <div className="actions">
              <Button
                variant="secondary"
                disabled={busy || checks[3].state !== 'ready'}
                onClick={() => sound.setOpen(true)}
              >
                Check sound
              </Button>
              <p>
                {sound.checked
                  ? 'Playback enabled by your action.'
                  : 'Enable playback before starting.'}
              </p>
            </div>
          )}
          {local.info.status === 'ACTIVE' && (
            <Notice title="Resume the original arrangement" tone="neutral">
              The original frozen settings and activity versions are retained.
            </Notice>
          )}
        </>
      )}
    </>
  );
}
