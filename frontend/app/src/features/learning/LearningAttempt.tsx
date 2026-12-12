import { useEffect, useState } from 'react';
import { PageFrame } from '../../components/PageFrame';
import { PauseStopGate, type PausePanel } from '../../components/PauseStopGate';
import { Button } from '../../components/Button';
import { Icon, Notice } from '../../components/ui';
import type { LocalContext } from '../../storage/database';
import { LearningStage, LearningSupports } from './LearningStage';
import { useLearning } from './useLearning';
import { useOnline } from '../../routes/useOnline';
import { SoundToggle } from './useSound';

export function LearningAttempt({ attemptId, local }: { attemptId: string; local: LocalContext }) {
  const learning = useLearning(attemptId, local);
  const online = useOnline();
  const [panel, setPanel] = useState<PausePanel>('pause');
  const { draft, item, activity, outcome } = learning;
  useEffect(() => {
    document
      .querySelector<HTMLElement>(draft?.paused ? '.pause-gate h1' : '.learner-instruction')
      ?.focus();
  }, [draft?.index, draft?.paused]);
  if (!draft || !item || !activity || !outcome)
    return (
      <PageFrame className="learner-main">
        {learning.error ? (
          <Notice title="Ask an adult for help" tone="warning">
            {learning.error}
          </Notice>
        ) : (
          <p role="status">Opening your saved activity…</p>
        )}
      </PageFrame>
    );
  const disabled = learning.busy || !!learning.error;
  let saveStatus = learning.saved ? 'Saved on this device' : 'Not saved yet';
  if (learning.busy) saveStatus = 'Saving on this device…';
  let feedback = outcome.firstSubmitted ? 'Try again' : '';
  if (learning.terminal) feedback = outcome.demonstrated ? 'Help showed the order' : "That's right";
  const notices = (
    <>
      {learning.error && (
        <Notice
          title="Not saved yet"
          tone="warning"
          action={
            <Button learner data-retry-save onClick={learning.retry}>
              Try saving again
            </Button>
          }
        >
          Your latest change is still here. Keep this page open and try saving again.
        </Notice>
      )}
      {learning.audioError && (
        <Notice title="Sound unavailable" tone="neutral">
          {learning.audioError}
        </Notice>
      )}
      {learning.teacherError && (
        <Notice title="Ask teacher could not open" tone="warning">
          {learning.teacherError} Try Ask teacher again.
        </Notice>
      )}
      {learning.block && (
        <Notice
          title="An adult can help"
          tone="warning"
          action={
            learning.block === 'resource' ? (
              <Button learner onClick={() => void learning.retryResources()}>
                Check pictures again
              </Button>
            ) : undefined
          }
        >
          Your place is kept. Ask an adult to help with this activity.
        </Notice>
      )}
    </>
  );
  return (
    <PageFrame className={`learner-main ${item.type === 'ORDER_STEPS' ? 'ordering-attempt' : ''}`}>
      <div className="learner-top">
        <div>
          <h2>{activity.title}</h2>
          <p aria-live="polite">
            Question {draft.index + 1} of {activity.itemCount}
          </p>
        </div>
        <SoundToggle sound={learning.sound} />
      </div>
      {notices}
      {draft.paused && !draft.terminal ? (
        <PauseStopGate
          activity={activity}
          panel={panel}
          disabled={disabled}
          continueDisabled={!!learning.block}
          online={online}
          onPanel={setPanel}
          onContinue={learning.resume}
          onStop={learning.stop}
          onTeacher={() => void learning.teacher()}
        />
      ) : (
        <>
          <LearningStage
            key={learning.resourceRevision}
            onResourceFailure={learning.resourceFailure}
            item={item}
            optionCount={local.bundle.settings.optionCount}
            selected={draft.selected}
            order={draft.order}
            hinted={outcome.hinted}
            demonstrated={outcome.demonstrated}
            terminal={learning.terminal}
            locked={disabled}
            feedback={feedback}
            onChoose={learning.choose}
            onUndo={learning.undo}
            onCheck={() =>
              learning.event({
                kind: 'ANSWER',
                answer: { type: 'ORDER_STEPS', orderedCardIds: draft.order },
              })
            }
            onExampleDone={() => learning.event({ kind: 'DEMO_COMPLETED' })}
          />
          <div className="learning-advance">
            {learning.terminal && (
              <Button learner disabled={disabled} onClick={learning.next}>
                {draft.index === activity.itemCount - 1 ? 'Finish activity' : 'Continue'}
              </Button>
            )}
          </div>
          <div className="learning-skip">
            <Button
              learner
              variant="quiet"
              disabled={disabled || learning.terminal}
              onClick={() => learning.event({ kind: 'SKIP' })}
            >
              <Icon name="skip" /> Skip this question
            </Button>
          </div>
          <LearningSupports
            sound={learning.sound.enabled && learning.sound.ready}
            helpUsed={outcome.hinted || outcome.demonstrated}
            disabled={disabled || learning.terminal}
            breakDisabled={disabled}
            onReplay={() => void learning.replay()}
            onHelp={() =>
              learning.event({
                kind: item.type === 'SELECT_ONE' ? 'HINT_REVEALED' : 'DEMO_REVEALED',
              })
            }
            onBreak={() => {
              setPanel('pause');
              learning.pause();
            }}
          />
        </>
      )}
      <p className="learning-save-status" role="status">
        {saveStatus}
      </p>
      {!online && <p className="muted">Offline · Your activity stays on this device.</p>}
    </PageFrame>
  );
}
