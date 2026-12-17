import { useEffect, useRef, useState } from 'react';
import { PageFrame } from '../../components/PageFrame';
import { PauseStopGate, type PausePanel } from '../../components/PauseStopGate';
import { Button } from '../../components/Button';
import { Icon, Notice } from '../../components/ui';
import type { LocalContext } from '../../storage/database';
import { LearningStage, LearningSupports } from './LearningStage';
import { learnerCopy, resolveLearnerLocale } from './learner-copy';
import { useLearning } from './useLearning';
import { useOnline } from '../../routes/useOnline';
import { SoundToggle } from './useSound';

export function LearningAttempt({ attemptId, local }: { attemptId: string; local: LocalContext }) {
  const learning = useLearning(attemptId, local);
  const online = useOnline();
  const [panel, setPanel] = useState<PausePanel>('pause');
  const { draft, item, activity, outcome } = learning;
  const disabled = learning.busy || !!learning.error;
  let focusTarget: 'terminal' | 'demonstrated' | undefined;
  if (draft && !draft.paused) {
    if (learning.terminal) focusTarget = 'terminal';
    else if (outcome?.demonstrated) focusTarget = 'demonstrated';
  }
  const focusKey = focusTarget ? `${draft?.index ?? -1}:${focusTarget}` : undefined;
  const lastFocused = useRef<string | undefined>(undefined);
  useEffect(() => {
    document
      .querySelector<HTMLElement>(draft?.paused ? '.pause-gate h1' : '.learner-instruction')
      ?.focus();
  }, [draft?.index, draft?.paused]);
  useEffect(() => {
    if (!focusKey) {
      lastFocused.current = undefined;
      return;
    }
    if (disabled || lastFocused.current === focusKey) return;
    const selector =
      focusTarget === 'terminal' ? '.learning-advance button' : 'button[data-example-done]';
    const button = document.querySelector<HTMLButtonElement>(selector);
    if (button && !button.disabled) {
      button.focus();
      lastFocused.current = focusKey;
    }
  }, [focusKey, focusTarget, disabled]);
  const locale = resolveLearnerLocale(activity?.locale);
  const copy = learnerCopy(locale);
  if (!draft || !item || !activity || !outcome)
    return (
      <PageFrame className="learner-main" lang={copy.lang}>
        {learning.error ? (
          <section className="centered-task">
            <h1>{copy.attempt.askAdultHeading}</h1>
            <Notice title={copy.attempt.activityUnavailable} tone="warning" live="alert">
              {learning.error}
            </Notice>
          </section>
        ) : (
          <p role="status">{copy.attempt.openingActivity}</p>
        )}
      </PageFrame>
    );
  let saveStatus = learning.saved ? copy.attempt.saved : copy.attempt.notSavedYet;
  if (learning.busy) saveStatus = copy.attempt.saving;
  let feedback = outcome.firstSubmitted ? copy.attempt.tryAgain : '';
  if (learning.terminal)
    feedback = outcome.demonstrated ? copy.attempt.helpShowedOrder : copy.stage.correct;
  const feedbackSeq = draft.envelope.items[draft.index].events.filter(
    (entry) => entry.kind === 'ANSWER',
  ).length;
  const notices = (
    <>
      {learning.error && (
        <Notice
          title={copy.attempt.notSavedYet}
          tone="warning"
          live="alert"
          action={
            <Button learner data-retry-save onClick={learning.retry}>
              {copy.attempt.retrySave}
            </Button>
          }
        >
          {copy.attempt.saveErrorBody}
        </Notice>
      )}
      {learning.audioError && (
        <Notice title={copy.attempt.soundUnavailable} tone="neutral" live="status">
          {learning.audioError}
        </Notice>
      )}
      {learning.teacherError && (
        <Notice title={copy.attempt.askTeacherFailed} tone="warning" live="alert">
          {learning.teacherError} {copy.attempt.askTeacherRetrySuffix}
        </Notice>
      )}
      {learning.block && (
        <Notice
          title={copy.attempt.adultCanHelp}
          tone="warning"
          live="alert"
          action={
            learning.block === 'resource' ? (
              <Button learner onClick={() => void learning.retryResources()}>
                {copy.attempt.checkPicturesAgain}
              </Button>
            ) : undefined
          }
        >
          {copy.attempt.adultCanHelpBody}
        </Notice>
      )}
    </>
  );
  return (
    <PageFrame
      className={`learner-main ${item.type === 'ORDER_STEPS' ? 'ordering-attempt' : ''}`}
      lang={copy.lang}
    >
      <div className="learner-top">
        <div>
          <p className="learner-activity-title">{activity.title}</p>
          <p aria-live="polite">
            {copy.attempt.questionProgress(draft.index + 1, activity.itemCount)}
          </p>
        </div>
      </div>
      {notices}
      {draft.paused && !draft.terminal ? (
        <PauseStopGate
          activity={activity}
          panel={panel}
          disabled={disabled}
          continueDisabled={!!learning.block}
          online={online}
          copy={copy.pause}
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
            itemIndex={draft.index}
            displaySeed={`${local.info.contextId}:${activity.id}`}
            optionCount={local.bundle.settings.optionCount}
            selected={draft.selected}
            order={draft.order}
            hinted={outcome.hinted}
            demonstrated={outcome.demonstrated}
            terminal={learning.terminal}
            locked={disabled}
            feedback={feedback}
            feedbackSeq={feedbackSeq}
            copy={copy.stage}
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
                {draft.index === activity.itemCount - 1
                  ? copy.attempt.finishActivity
                  : copy.attempt.continueLabel}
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
              <Icon name="skip" /> {copy.attempt.skipQuestion}
            </Button>
          </div>
          <LearningSupports
            sound={learning.sound.enabled && learning.sound.ready}
            soundBusy={learning.sound.busy}
            helpUsed={outcome.hinted || outcome.demonstrated}
            disabled={disabled || learning.terminal}
            breakDisabled={disabled}
            copy={copy.supports}
            onReplay={() => void learning.replay(false)}
            onEnableAndReplay={() => void learning.replay(true)}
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
      <div className="learner-bottom-sound">
        <SoundToggle
          sound={learning.sound}
          disabled={disabled}
          label={copy.sound.label}
          onLabel={copy.sound.on}
          offLabel={copy.sound.off}
        />
      </div>
      <p className="learning-save-status">{saveStatus}</p>
      {!online && <p className="muted">{copy.attempt.offlineNote}</p>}
    </PageFrame>
  );
}
