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
import { beginAdultHelp } from '../../storage/session-handover';
import { useSavedResult } from './useSavedResult';
import { Artwork } from '../../components/Artwork';
import { navigate } from '../../routes/navigation';
import { useQuery } from '../../api/useQuery';
import { orderedPlan } from './plan';
import { createDraft, type Draft } from './draft';
import { markFreshAttempt } from './useLearning';
import { useOnline } from '../../routes/useOnline';
import { SoundToggle, useSound } from './useSound';

export function LearningResult({ attemptId, local }: { attemptId: string; local: LocalContext }) {
  const result = useSavedResult(attemptId, local);
  return (
    <PageFrame className="learner-main">
      <section className="centered-task learning-result">
        {result.loading && <p role="status">Opening your saved result…</p>}
        {result.error && (
          <Notice title="Ask an adult for help" tone="warning">
            {result.error.message}
          </Notice>
        )}
        {result.data && (
          <SavedResultContent data={result.data} attemptId={attemptId} local={local} />
        )}
      </section>
    </PageFrame>
  );
}

function SavedResultContent({
  data,
  attemptId,
  local,
}: {
  data: NonNullable<ReturnType<typeof useSavedResult>['data']>;
  attemptId: string;
  local: LocalContext;
}) {
  const drafts = useQuery('result-plan:' + attemptId, () => allLocal<Draft>('draft:'));
  const plan = orderedPlan(local.bundle, drafts.data ?? []);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [resting, setResting] = useState(false);
  const writing = useRef(false);
  const candidate = useRef<Draft | undefined>(undefined);
  const sound = useSound(local);
  const online = useOnline();
  const state = data.derived.state;
  const receipt = data.queued.receipt;
  const confirmed =
    receipt?.attemptId === attemptId &&
    receipt.contextId === local.info.contextId &&
    receipt.studentId === local.info.studentId &&
    receipt.state === state &&
    receipt.rewardKind === data.derived.rewardKind;
  const next = state !== 'ended_early' && !plan.active ? plan.next : undefined;
  let title = 'Activity stopped';
  if (state === 'completed') title = 'Activity completed';
  if (state === 'finished_with_skips') title = 'Finished with skips';
  useEffect(() => {
    document.querySelector<HTMLElement>('.learning-result h1')?.focus();
  }, [attemptId, resting]);
  async function teacher() {
    if (writing.current) return;
    writing.current = true;
    setBusy(true);
    setError('');
    try {
      await beginAdultHelp(local);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Ask teacher could not open. Try again.');
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }
  async function startNext() {
    if (!next || writing.current || drafts.loading || drafts.error) return;
    writing.current = true;
    setBusy(true);
    setError('');
    try {
      await probeStorage();
      candidate.current ??= createDraft(local.bundle, next, await deviceId());
      await saveDraft(candidate.current, local);
      markFreshAttempt(candidate.current.envelope.attemptId);
      navigate('/learn/attempt/' + candidate.current.envelope.attemptId);
    } catch {
      setError("The next activity couldn't be saved. Stay here and try Next activity again.");
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }
  return (
    <>
      <SoundToggle sound={sound} disabled={busy} />
      <h1 tabIndex={-1}>{resting ? 'Take a little break' : title}</h1>
      {error && (
        <Notice title="Please try again" tone="warning">
          {error}
        </Notice>
      )}
      {drafts.error && (
        <Notice
          title="Next activity unavailable"
          tone="warning"
          action={
            <Button learner onClick={drafts.reload}>
              Try again
            </Button>
          }
        >
          Your saved result is kept. Ask teacher for help.
        </Notice>
      )}
      {resting ? (
        <>
          <p>Take your time. Continue when you are ready.</p>
          <Button learner disabled={busy} onClick={() => setResting(false)}>
            Continue
          </Button>
          <Button
            learner
            variant="secondary"
            disabled={busy || !online}
            onClick={() => void teacher()}
          >
            Ask teacher
          </Button>
        </>
      ) : (
        <>
          <h2>{data.queued.title}</h2>
          <p>
            {data.derived.counts.plannedItems} questions
            {data.derived.counts.skippedItems
              ? ` · ${data.derived.counts.skippedItems} skipped`
              : ''}
          </p>
          {state === 'ended_early' && <p>Your teacher will help with what comes next.</p>}
          {data.derived.rewardKind && (
            <div
              key={attemptId}
              className="result-artwork"
              data-celebration={local.bundle.settings.celebrationEnabled ? 'on' : 'off'}
            >
              <Artwork
                assetId={data.derived.rewardKind === 'STAR' ? 'reward-star' : 'reward-leaf'}
                size={144}
              />
              <p>
                {data.derived.rewardKind === 'STAR' ? 'Star' : 'Leaf'}{' '}
                {confirmed ? 'confirmed' : 'saved on this device'}
              </p>
            </div>
          )}
          {next && <p>Next: {next.title}</p>}
          {next ? (
            <>
              <Button
                learner
                pending={busy}
                disabled={drafts.loading || !!drafts.error}
                onClick={() => void startNext()}
              >
                Next activity
              </Button>
              <Button
                learner
                variant="secondary"
                disabled={busy || !online}
                onClick={() => void teacher()}
              >
                Ask teacher
              </Button>
            </>
          ) : (
            <Button
              learner
              pending={busy}
              disabled={!online || drafts.loading}
              onClick={() => void teacher()}
            >
              {state === 'ended_early' ? 'Ask teacher' : 'Ask teacher to finish'}
            </Button>
          )}
          <Button
            className="result-rest"
            learner
            variant="quiet"
            disabled={busy}
            onClick={() => setResting(true)}
          >
            <Icon name="pause" /> Break
          </Button>
        </>
      )}
      <p className="learning-save-status" role="status">
        Saved on this device
      </p>
      {!online && <p className="muted">Ask teacher needs an online sign-in.</p>}
    </>
  );
}
