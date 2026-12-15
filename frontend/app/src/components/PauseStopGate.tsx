import { useEffect, useRef, type ReactNode, type Ref } from 'react';
import { Button } from './Button';
import { Dialog, Icon } from './ui';
import type { Activity } from '../api/types';
import './PauseStopGate.css';

export type PausePanel = 'pause' | 'stop' | 'teacher';
type Props = {
  panel: PausePanel;
  disabled: boolean;
  continueDisabled?: boolean;
  online: boolean;
  onPanel: (panel: PausePanel) => void;
  onContinue: () => void;
  onStop: () => void;
  onTeacher: () => void;
  modal?: boolean;
  onDismiss?: () => void;
  notice?: ReactNode;
  status?: string;
  activity?: Pick<Activity, 'id' | 'type' | 'title'>;
};
const panelInfo = {
  pause: { surface: 'S-13', title: 'Take a little break' },
  stop: { surface: 'S-14', title: 'Stop this activity?' },
  teacher: { surface: 'S-18', title: 'An adult needs to sign in' },
};

export function PauseStopGate(props: Props) {
  const { panel, disabled, onPanel, modal = false, onDismiss, notice } = props;
  const contentRef = useRef<HTMLElement>(null);
  const hadRetry = useRef(false);
  useEffect(() => {
    if (!modal) {
      contentRef.current
        ?.querySelector<HTMLButtonElement>('[data-safe], .pause-gate-actions > button')
        ?.focus();
      return;
    }
    const dialog = contentRef.current?.closest('dialog[open]');
    (
      dialog?.querySelector<HTMLButtonElement>('[data-retry-save]') ??
      (panel !== 'pause' ? dialog?.querySelector<HTMLButtonElement>('[data-safe]') : null)
    )?.focus();
  }, [modal, panel]);
  useEffect(() => {
    const retry = modal
      ? contentRef.current
          ?.closest('dialog[open]')
          ?.querySelector<HTMLButtonElement>('[data-retry-save]')
      : null;
    if (retry && !hadRetry.current) retry.focus();
    hadRetry.current = Boolean(retry);
  }, [modal, notice]);
  const info = panelInfo[panel];

  if (modal)
    return (
      <Dialog
        learner
        presentation="learning-pause"
        headingIcon={<Icon name={'pause'} size={64} />}
        title={info.title}
        surfaceId={info.surface}
        busy={disabled}
        onClose={() => {
          if (panel === 'pause') onDismiss?.();
          else onPanel('pause');
        }}
      >
        <PauseContent {...props} contentRef={contentRef} />
      </Dialog>
    );
  return <PauseContent {...props} contentRef={contentRef} />;
}

function PauseContent({ contentRef, ...props }: Props & { contentRef: Ref<HTMLElement> }) {
  const { panel, modal = false, notice, status, activity } = props;
  const info = panelInfo[panel];
  return (
    <section
      ref={contentRef}
      className={`pause-gate ${modal ? 'pause-gate-modal' : 'pause-gate-page'}`}
      data-surface={info.surface}
    >
      {!modal && <PausePageIntro panel={panel} title={info.title} activity={activity} />}
      {panel === 'stop' && <p>What you did is kept. This activity will end early.</p>}
      {notice && <div className="pause-gate-notice">{notice}</div>}
      {status && <p role="status">{status}</p>}
      <PauseActions {...props} />
    </section>
  );
}

function PausePageIntro({
  panel,
  title,
  activity,
}: Pick<Props, 'panel' | 'activity'> & { title: string }) {
  return (
    <>
      <h1 tabIndex={-1}>{title}</h1>
      {panel === 'pause' && <p>Take your time. Continue when you are ready.</p>}
      {panel === 'pause' && activity && (
        <div className="pause-activity panel">
          <h2>{activity.title}</h2>
          <Icon name={activity.type === 'ORDER_STEPS' ? 'sunrise' : 'cup'} size={144} />
        </div>
      )}
    </>
  );
}

function PauseActions({
  panel,
  disabled,
  continueDisabled,
  online,
  onPanel,
  onContinue,
  onStop,
  onTeacher,
}: Props) {
  return (
    <div className="pause-gate-actions">
      {panel === 'pause' && (
        <>
          <Button learner disabled={disabled || continueDisabled} onClick={onContinue}>
            Continue learning
          </Button>
          {
            <Button
              learner
              variant="secondary"
              disabled={disabled}
              onClick={() => onPanel('teacher')}
            >
              Ask teacher
            </Button>
          }
          <Button learner variant="quiet" disabled={disabled} onClick={() => onPanel('stop')}>
            Stop this activity
          </Button>
        </>
      )}
      {panel === 'stop' && (
        <>
          <Button
            learner
            variant="secondary"
            data-safe
            disabled={disabled}
            onClick={() => onPanel('pause')}
          >
            Keep learning
          </Button>
          <Button learner disabled={disabled} onClick={onStop}>
            Stop activity
          </Button>
        </>
      )}
      {panel === 'teacher' && (
        <>
          <Button
            learner
            variant="secondary"
            data-safe
            disabled={disabled}
            onClick={() => onPanel('pause')}
          >
            Stay here
          </Button>
          <Button learner disabled={disabled || !online} onClick={onTeacher}>
            Ask teacher
          </Button>
          <p>Online sign in is needed. This handover stays open.</p>
        </>
      )}
    </div>
  );
}
