import { useEffect, useRef, useState } from 'react';
import type { Activity } from '../../api/types';
import { readLocal, saveDraft, type LocalContext } from '../../storage/database';
import { isTerminal, replayItem } from './evidence';
import {
  advanceDraft,
  appendEvent,
  freezeDraft,
  learningBudgetReached,
  LearningBudgetReached,
  MAX_ACTIVE_MS,
  skipDraft,
  type Draft,
  type EventInput,
} from './draft';
import { playAudio, stopAudio } from '../../media/audio';
import { navigate } from '../../routes/navigation';
import { useNavigationGuard } from '../../routes/useNavigationGuard';
import { acquireLearningLock } from '../../storage/learning-lock';
import { beginAdultHelp } from '../../storage/session-handover';
import { useSound } from './useSound';

const freshAttempts = new Set<string>();
export function markFreshAttempt(attemptId: string) {
  freshAttempts.add(attemptId);
}
export function useLearning(attemptId: string, local: LocalContext) {
  const sound = useSound(local);
  const [draft, setDraft] = useState<Draft>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [audioError, setAudioError] = useState('');
  const [teacherError, setTeacherError] = useState('');
  const [handoverBusy, setHandoverBusy] = useState(false);
  const [block, setBlock] = useState<'budget' | 'resource'>();
  const [resourceRevision, setResourceRevision] = useState(0);
  const [saved, setSaved] = useState(false);
  const candidate = useRef<Draft | undefined>(undefined);
  const current = useRef<Draft | undefined>(undefined);
  const writing = useRef(false);
  const pauseRequested = useRef(false);
  const activeStart = useRef(performance.now());
  const alive = useRef(true);
  const replaying = useRef(false);
  useNavigationGuard(
    () => writing.current || !!candidate.current,
    () => setError('This change is not confirmed locally. Keep this page open and retry saving.'),
  );
  const activity = local.bundle.activities.find((entry) => entry.id === draft?.envelope.activityId);
  const item = activity?.items[draft?.index ?? 0];
  const outcome =
    item && draft
      ? replayItem(item, draft.envelope.items[draft.index], local.bundle.settings.optionCount)
      : undefined;
  const terminal = outcome ? isTerminal(outcome.outcome) : false;
  function adopt(value: Draft) {
    current.current = value;
    if (alive.current) setDraft(value);
  }
  useEffect(() => {
    let active = true;
    alive.current = true;
    const fresh = freshAttempts.has(attemptId);
    void (async () => {
      await acquireLearningLock(local.info.contextId);
      if (!active) return;
      const stored = await readLocal<Draft>('draft:' + attemptId);
      if (!active) return;
      if (!stored || stored.envelope.contextId !== local.info.contextId)
        throw new Error('This practice is not available in this arrangement.');
      if (stored.terminal) {
        navigate('/learn/result/' + stored.envelope.attemptId, true);
        return;
      }
      const restored = { ...stored, paused: !fresh };
      await saveDraft(restored, local);
      if (active) {
        freshAttempts.delete(attemptId);
        adopt(restored);
        setSaved(true);
        if (learningBudgetReached(restored) && !restored.terminal) setBlock('budget');
      }
    })().catch((e) => {
      if (active) setError(e instanceof Error ? e.message : 'Practice unavailable.');
    });
    return () => {
      active = false;
      alive.current = false;
      stopAudio();
    };
  }, [attemptId, local.info.contextId]);
  useEffect(() => {
    function hide() {
      if (!document.hidden) return;
      stopAudio();
      pauseRequested.current = true;
      const value = current.current;
      if (!writing.current && !candidate.current && value && !value.paused && !value.terminal)
        void commit(withTime({ ...value, paused: true }));
    }
    document.addEventListener('visibilitychange', hide);
    return () => document.removeEventListener('visibilitychange', hide);
  });
  function elapsed() {
    return Math.max(0, Math.round(performance.now() - activeStart.current));
  }
  function withTime(value: Draft) {
    const next = structuredClone(value);
    if (!current.current?.paused && activity && !terminal) {
      next.envelope.items[next.index].activeMs += Math.min(
        elapsed(),
        Math.max(0, MAX_ACTIVE_MS - next.envelope.activeMs),
      );
      next.envelope.activeMs = next.envelope.items.reduce((sum, row) => sum + row.activeMs, 0);
    }
    activeStart.current = performance.now();
    return next;
  }
  async function commit(value: Draft): Promise<boolean> {
    writing.current = true;
    candidate.current = value;
    setBusy(true);
    setSaved(false);
    setError('');
    try {
      await saveDraft(value, local);
      let committed = value;
      if (pauseRequested.current && !value.paused && !value.terminal) {
        committed = { ...value, paused: true };
        candidate.current = committed;
        await saveDraft(committed, local);
      }
      candidate.current = undefined;
      if (!alive.current) return false;
      adopt(committed);
      setError('');
      setSaved(true);
      activeStart.current = performance.now();
      if (committed.terminal) {
        writing.current = false;
        navigate('/learn/result/' + committed.envelope.attemptId, true);
      }
      return true;
    } catch (e) {
      if (alive.current)
        setError(e instanceof Error ? e.message : 'Not saved. Keep this page open and retry.');
      return false;
    } finally {
      writing.current = false;
      if (alive.current) setBusy(false);
    }
  }
  function event(input: EventInput) {
    const value = current.current;
    if (
      !value ||
      value.paused ||
      value.terminal ||
      !activity ||
      writing.current ||
      candidate.current ||
      block
    )
      return;
    const start = performance.now();
    if (input.kind === 'SKIP') stopAudio();
    let next: Draft;
    try {
      next =
        input.kind === 'SKIP'
          ? skipDraft(value, activity, local.bundle.settings, value.paused ? 0 : elapsed())
          : appendEvent(value, activity, input, value.paused ? 0 : elapsed());
      activeStart.current = performance.now();
      if (!next.terminal && learningBudgetReached(next)) {
        next.paused = true;
        stopAudio();
        setBlock('budget');
      }
    } catch (error) {
      if (!(error instanceof LearningBudgetReached)) console.error(error);
      setBlock('budget');
      pause();
      return;
    }
    // Feedback is immediate; saved status and navigation wait for the transaction.
    if (
      isTerminal(
        replayItem(
          activity.items[next.index],
          next.envelope.items[next.index],
          local.bundle.settings.optionCount,
        ).outcome,
      )
    )
      stopAudio();
    // A Skip destination becomes visible only once its whole transaction succeeds.
    if (input.kind !== 'SKIP') adopt(next);
    requestAnimationFrame(() => {
      const metrics = window as unknown as { __PPDK_FEEDBACK__?: { engine: string; ms: number }[] };
      metrics.__PPDK_FEEDBACK__ ??= [];
      metrics.__PPDK_FEEDBACK__.push({ engine: activity.type, ms: performance.now() - start });
    });
    void commit(next);
  }
  function choose(id: string) {
    if (!draft || !item || busy || candidate.current) return;
    if (item.type === 'SELECT_ONE') {
      event({ kind: 'ANSWER', answer: { type: 'SELECT_ONE', selectedChoiceId: id } });
      return;
    }
    if (draft.order.includes(id)) return;
    const next = withTime({ ...draft, order: [...draft.order, id] });
    adopt(next);
    void commit(next);
  }
  function pause() {
    stopAudio();
    pauseRequested.current = true;
    if (draft && !writing.current && !candidate.current)
      void commit(withTime({ ...draft, paused: true }));
  }
  function resume() {
    if (!draft || writing.current || candidate.current || block) return;
    pauseRequested.current = false;
    void commit({ ...draft, paused: false });
  }
  function next() {
    stopAudio();
    if (draft && activity && !writing.current && !candidate.current && terminal)
      void commit(
        draft.index === activity.items.length - 1
          ? freezeDraft(draft, activity, local.bundle.settings, 'FINISHED')
          : advanceDraft(draft, activity),
      );
  }
  function undo() {
    if (draft && !writing.current && !candidate.current)
      void commit(withTime({ ...draft, order: draft.order.slice(0, -1) }));
  }
  function stop() {
    if (!draft || !activity || writing.current || candidate.current) return;
    stopAudio();
    const value = withTime(draft);
    const allTerminal = value.envelope.items.every((entry, index) =>
      isTerminal(
        replayItem(activity.items[index], entry, local.bundle.settings.optionCount).outcome,
      ),
    );
    void commit(
      freezeDraft(value, activity, local.bundle.settings, allTerminal ? 'FINISHED' : 'STOPPED'),
    );
  }
  async function replay() {
    if (
      !item ||
      !sound.enabled ||
      !sound.ready ||
      terminal ||
      busy ||
      writing.current ||
      !!candidate.current ||
      draft?.paused ||
      replaying.current ||
      block
    )
      return;
    const index = draft?.index;
    replaying.current = true;
    try {
      await playAudio(item.instructionAudioUrl);
      const value = current.current;
      if (!alive.current || !value || value.index !== index || value.paused || value.terminal)
        return;
      if (
        isTerminal(
          replayItem(item, value.envelope.items[value.index], local.bundle.settings.optionCount)
            .outcome,
        )
      )
        return;
      event({ kind: 'REPLAY' });
      setAudioError('');
    } catch (error) {
      if (alive.current && !(error instanceof DOMException && error.name === 'AbortError'))
        setAudioError('Sound could not play. Pictures and words are still available.');
    } finally {
      replaying.current = false;
    }
  }
  return {
    draft,
    activity: activity as Activity | undefined,
    item,
    outcome,
    terminal,
    busy: busy || handoverBusy,
    error,
    audioError,
    teacherError,
    saved,
    block,
    resourceRevision,
    resourceFailure: () => {
      setBlock('resource');
      pause();
    },
    retryResources: async () => {
      try {
        const { prepareResources } = await import('../../storage/resources');
        await prepareResources(local.bundle, () => undefined);
        if (alive.current) {
          setResourceRevision((value) => value + 1);
          setBlock(undefined);
        }
      } catch {
        if (alive.current) setBlock('resource');
      }
    },
    choose,
    event,
    pause,
    resume,
    next,
    undo,
    stop,
    replay,
    sound,
    teacher: async () => {
      const value = current.current;
      if (!value || writing.current || candidate.current) return;
      setHandoverBusy(true);
      setTeacherError('');
      stopAudio();
      pauseRequested.current = true;
      if (await commit(withTime({ ...value, paused: true }))) {
        writing.current = true;
        try {
          await beginAdultHelp(local);
        } catch (e) {
          if (alive.current)
            setTeacherError(
              e instanceof Error ? e.message : 'Ask teacher could not open. Try again.',
            );
        } finally {
          writing.current = false;
        }
      }
      if (alive.current) setHandoverBusy(false);
    },
    retry: () => {
      if (candidate.current && !writing.current) void commit(candidate.current);
    },
  };
}
