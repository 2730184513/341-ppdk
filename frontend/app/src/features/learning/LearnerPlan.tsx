import { useEffect, useRef, useState } from 'react';
import { PageFrame } from '../../components/PageFrame';
import { Button } from '../../components/Button';
import { Icon, Notice } from '../../components/ui';
import {
  allLocal,
  deviceId,
  probeStorage,
  saveDraft,
  type LocalContext,
} from '../../storage/database';
import { acquireLearningLock } from '../../storage/learning-lock';
import { beginAdultHelp } from '../../storage/session-handover';
import { useQuery } from '../../api/useQuery';
import { navigate } from '../../routes/navigation';
import { createDraft, type Draft } from './draft';
import { markFreshAttempt } from './useLearning';
import { useOnline } from '../../routes/useOnline';
import { Avatar } from '../shared/Identity';
import { orderedPlan } from './plan';
import { SoundToggle, useSound } from './useSound';

export function LearnerPlan({ local }: { local: LocalContext }) {
  const drafts = useQuery('plan:' + local.info.contextId, async () =>
    (await allLocal<Draft>('draft:')).filter(
      (draft) => draft.envelope.contextId === local.info.contextId,
    ),
  );
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const writing = useRef(false);
  const candidate = useRef<Draft | undefined>(undefined);
  const online = useOnline();
  const sound = useSound(local);
  const plan = orderedPlan(local.bundle, drafts.data ?? []);
  const recommended = plan.active
    ? local.bundle.activities.find((activity) => activity.id === plan.active?.envelope.activityId)
    : plan.next;
  useEffect(() => {
    document.querySelector<HTMLElement>('.learning-plan-title')?.focus();
  }, []);
  async function teacher() {
    if (writing.current || drafts.loading || drafts.error) return;
    writing.current = true;
    setBusy(true);
    setError('');
    try {
      if (plan.active) await saveDraft({ ...plan.active, paused: true }, local);
      await beginAdultHelp(local);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Ask teacher could not open. Try again.');
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }
  async function start() {
    if (writing.current || !recommended || drafts.loading || drafts.error) return;
    if (plan.active) {
      navigate('/learn/attempt/' + plan.active.envelope.attemptId);
      return;
    }
    writing.current = true;
    setBusy(true);
    setError('');
    try {
      await probeStorage();
      await acquireLearningLock(local.info.contextId);
      candidate.current ??= createDraft(local.bundle, recommended, await deviceId());
      await saveDraft(candidate.current, local);
      markFreshAttempt(candidate.current.envelope.attemptId);
      navigate('/learn/attempt/' + candidate.current.envelope.attemptId);
    } catch {
      setError("Couldn't save on this device. Nothing has started yet. Try Start activity again.");
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }
  return (
    <PageFrame className="learner-main">
      <div className="learner-top learner-plan-header">
        <div className="learner-plan-identity">
          <Avatar avatarKey={local.bundle.student.avatarKey} large />
          <p className="learner-plan-name">{local.bundle.student.alias}</p>
        </div>
        <SoundToggle sound={sound} disabled={busy} />
      </div>
      <h1 className="learning-plan-title" tabIndex={-1}>
        Your activities
      </h1>
      {error && (
        <Notice title="Please try again" tone="warning">
          {error}
        </Notice>
      )}
      {drafts.loading && <p role="status">Opening your activities…</p>}
      {drafts.error && (
        <Notice
          title="Saved activities unavailable"
          tone="warning"
          action={
            <Button learner onClick={drafts.reload}>
              Try again
            </Button>
          }
        >
          Ask an adult to help check your saved activities.
        </Notice>
      )}
      {!drafts.loading && !drafts.error && (
        <>
          {recommended ? (
            <section className="panel recommended-activity">
              <p>{plan.active ? 'Your activity is waiting' : 'Up next'}</p>
              <Icon name={recommended.type === 'ORDER_STEPS' ? 'arrange' : 'cup'} size={112} />
              <h2>{recommended.title}</h2>
              <p>
                {plan.active
                  ? `Question ${plan.active.index + 1} of ${recommended.itemCount}`
                  : `${recommended.itemCount} questions`}
              </p>
              <Button learner disabled={busy} pending={busy} onClick={() => void start()}>
                {plan.active ? 'Resume activity' : 'Start activity'}
              </Button>
            </section>
          ) : (
            <section className="centered-task">
              <h2>All activities have ended</h2>
              <p>Your teacher can help with what comes next.</p>
            </section>
          )}
          <ol className="learning-plan-list" aria-label="Your activity order">
            {local.bundle.activities.map((activity) => {
              const terminal = drafts.data?.find(
                (draft) => draft.terminal && draft.envelope.activityId === activity.id,
              );
              let label = 'Later';
              if (plan.next?.id === activity.id) label = 'Up next';
              if (plan.active?.envelope.activityId === activity.id) label = 'In progress';
              if (terminal)
                label = terminal.envelope.endReason === 'STOPPED' ? 'Ended early' : 'Finished';
              return (
                <li key={activity.id}>
                  <span>{activity.title}</span>
                  <strong>{label}</strong>
                </li>
              );
            })}
          </ol>
          <div className="learning-plan-help">
            <Button
              learner
              variant={recommended ? 'secondary' : 'primary'}
              disabled={busy || !online}
              onClick={() => void teacher()}
            >
              {recommended ? 'Ask teacher' : 'Ask teacher to finish'}
            </Button>
          </div>
          {!online && <p className="muted">Ask teacher needs an online sign-in.</p>}
        </>
      )}
    </PageFrame>
  );
}
