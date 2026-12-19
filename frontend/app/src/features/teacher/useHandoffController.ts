import { useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import type { DTO, SessionSink } from '../../api/types';
import type { Check } from './HandoffPresentation';
import { allLocal, saveLocal, type LocalContext } from '../../storage/database';
import { releaseLearningLock } from '../../storage/learning-lock';
import { stopAudio } from '../../media/audio';
import { navigate } from '../../routes/navigation';
import { useNavigationGuard, type NavigationIntent } from '../../routes/useNavigationGuard';
import { useSoundCheck } from './useSoundCheck';
import { handoffView } from './handoffView';
import {
  preparationInput,
  loadPreparedBundle,
  verifyPreparedBundle,
  recheckActivation,
  handoffProblem,
  inspectOriginalPreparation,
  activationFailure,
  isPreparedSnapshotOutdated,
} from './handoffPreparation';

const waiting: Check[] = ['Resources', 'Storage', 'Learning lock', 'Media'].map((label) => ({
  label,
  state: 'waiting',
}));
/** Owns the handover state and operation lifecycle; views consume its facts and actions. */
export function useHandoffController(studentId: string, onSession: SessionSink) {
  const result = useQuery('handoff:' + studentId, async () => {
    const [student, plan, known, catalog] = await Promise.all([
      api.student(studentId),
      api.plan(studentId),
      allLocal<LocalContext>('context:'),
      api.activities(),
    ]);
    const local = known.find(
      (c) =>
        c.info.studentId === studentId &&
        c.info.ownerTeacherId === student.ownerTeacherId &&
        c.info.status !== 'CLOSED',
    );
    return { student, plan, local, catalog };
  });
  const [local, setLocal] = useState<LocalContext>();
  const [cancelConfirm, setCancelConfirm] = useState(false);
  const cancelDestination = useRef<NavigationIntent | undefined>(undefined);
  const [checks, setChecks] = useState(waiting);
  const [busy, setBusy] = useState(false);
  const [phase, setPhase] = useState<'prepare' | 'activate' | 'close'>('prepare');
  const [error, setError] = useState('');
  const [unknown, setUnknown] = useState(false);
  const [reviewRequired, setReviewRequired] = useState(false);
  const [problem, setProblem] = useState<{ status: number; code: string }>();
  const sound = useSoundCheck(local?.bundle.activities[0]?.items[0]?.instructionAudioUrl);
  const [conflictPanel, setConflictPanel] = useState(false);
  const [reviewInput, setReviewInput] = useState<DTO['PrepareContextRequest']>();
  const lockOwner = useRef(Symbol('handoff'));
  const alive = useRef(true);
  const transferred = useRef(false);
  const navigating = useRef(false);
  const adoptedStudent = useRef<string | undefined>(undefined);
  useEffect(() => {
    if (result.data && adoptedStudent.current !== studentId) {
      adoptedStudent.current = studentId;
      setLocal(result.data.local);
    }
  }, [studentId, result.data]);
  useNavigationGuard(
    () =>
      !navigating.current &&
      (busy || unknown || !!local?.closeUnknown || local?.info.status === 'PREPARED'),
    (intent) => {
      if (busy || unknown || local?.closeUnknown) {
        setError('Keep this preparation open until the current action is confirmed.');
        return;
      }
      cancelDestination.current = intent;
      setCancelConfirm(true);
    },
  );
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
      stopAudio();
      if (!transferred.current) releaseLearningLock(lockOwner.current);
    };
  }, []);
  useEffect(() => {
    const before = (event: BeforeUnloadEvent) => {
      if (busy || unknown || local?.info.status === 'PREPARED' || local?.closeUnknown)
        event.preventDefault();
    };
    window.addEventListener('beforeunload', before);
    return () => window.removeEventListener('beforeunload', before);
  }, [busy, unknown, local]);
  function mark(index: number, state: Check['state'], detail?: string) {
    if (alive.current)
      setChecks((current) =>
        current.map((check, i) => (i === index ? { ...check, state, detail } : check)),
      );
  }
  async function prepare() {
    if (!result.data || busy) return;
    setBusy(true);
    setPhase('prepare');
    setReviewRequired(false);
    setProblem(undefined);
    setError('');
    sound.reset();
    setChecks(waiting);
    try {
      const { student, plan } = result.data;
      const known = local ?? result.data.local;
      const input = await preparationInput(studentId, student, plan, known);
      setReviewInput(input);
      if (known) setLocal({ ...known, ready: false });
      const candidate = await loadPreparedBundle(input, known);
      if (!alive.current) return;
      setLocal(candidate);
      if (isPreparedSnapshotOutdated(candidate, input, student, plan)) {
        setReviewRequired(true);
        throw new Error(
          'The saved profile or arrangement changed. Cancel this preparation before preparing the latest saved version.',
        );
      }
      const verified = await verifyPreparedBundle(
        candidate,
        mark,
        () => alive.current,
        lockOwner.current,
      );
      if (!verified) return;
      if (alive.current) {
        setLocal(verified);
        setError('');
      }
    } catch (e) {
      if (alive.current) {
        const classification = handoffProblem(e);
        if (classification) {
          setProblem({ status: classification.status, code: classification.code });
          if (classification.conflict) setConflictPanel(true);
          if (classification.review) setReviewRequired(true);
        }
        setLocal((current) => (current ? { ...current, ready: false } : current));
        setError(e instanceof Error ? e.message : 'Preparation failed.');
        setChecks((current) =>
          current.map((check) =>
            check.state === 'checking'
              ? { ...check, state: 'failed', detail: 'Check did not complete. Retry checks.' }
              : check,
          ),
        );
      }
    } finally {
      if (alive.current) setBusy(false);
    }
  }
  async function activate() {
    if (!local || busy || reviewRequired) return;
    setBusy(true);
    setPhase('activate');
    setError('');
    setProblem(undefined);
    let sent = false;
    let acknowledged = false;
    let checkIndex = 1;
    try {
      await recheckActivation(local, lockOwner.current, mark, (index) => {
        checkIndex = index;
      });
      if (!alive.current) return;
      sent = true;
      await api.activate(local.info.contextId, local.bundle.bundleDigest);
      acknowledged = true;
      if (alive.current) await confirmActivation();
    } catch (e) {
      if (!alive.current) return;
      const failure = activationFailure(e, sent, acknowledged);
      setUnknown(failure.unknown);
      if (failure.failedCheck) mark(checkIndex, 'failed', failure.checkMessage);
      if (failure.invalidateReadiness)
        setLocal((current) => (current ? { ...current, ready: false } : current));
      if (failure.problem)
        setProblem({ status: failure.problem.status, code: failure.problem.code });
      if (failure.conflict) setConflictPanel(true);
      if (failure.review) {
        setReviewRequired(true);
        result.reload();
      }
      setError(failure.message);
    } finally {
      if (alive.current) setBusy(false);
    }
  }
  async function confirmActivation() {
    if (!local) return;
    const [session, info] = await Promise.all([api.session(), api.context(local.info.contextId)]);
    if (!alive.current) return;
    if (info.contextId !== local.info.contextId)
      throw new Error('The original session was not confirmed. Keep this task open.');
    if (
      session.mode !== 'LEARNER' ||
      session.contextId !== info.contextId ||
      info.status !== 'ACTIVE'
    ) {
      const checked = { ...local, info, ready: false };
      await saveLocal('context:' + info.contextId, checked);
      setLocal(checked);
      setUnknown(false);
      if (info.status === 'CLOSED') setReviewRequired(true);
      throw new Error(
        'Session start is not confirmed. Check this same original preparation before continuing.',
      );
    }
    await saveLocal('context:' + info.contextId, { ...local, info });
    if (!alive.current) return;
    transferred.current = true;
    await onSession(session);
    if (!alive.current) return;
    navigating.current = true;
    navigate('/learn', true);
  }
  function requestCancel() {
    cancelDestination.current = undefined;
    setCancelConfirm(true);
  }
  function leaveAfterCancellation() {
    navigating.current = true;
    const next = cancelDestination.current;
    if (next?.resume) next.resume();
    else navigate(next?.path ?? '/teacher/students/' + studentId, next?.replace);
  }
  async function cancel() {
    if (!local || busy || local.info.status !== 'PREPARED' || local.closeUnknown) return;
    setBusy(true);
    setPhase('close');
    setError('');
    try {
      const latest = await api.context(local.info.contextId);
      if (latest.contextId !== local.info.contextId)
        throw new Error('The original preparation could not be confirmed.');
      if (latest.status === 'CLOSED') {
        await saveLocal('context:' + latest.contextId, {
          ...local,
          info: latest,
          ready: false,
          closeUnknown: false,
        });
        await saveLocal('prepare:' + studentId, null);
        releaseLearningLock(lockOwner.current);
        setCancelConfirm(false);
        leaveAfterCancellation();
        return;
      }
      if (latest.status !== 'PREPARED') {
        const checked = { ...local, info: latest };
        await saveLocal('context:' + latest.contextId, checked);
        setLocal(checked);
        throw new Error('This session changed. Review known sessions in Sync before closing.');
      }
      const closing = { ...local, closeUnknown: true };
      await saveLocal('context:' + local.info.contextId, closing);
      setLocal(closing);
      const info = await api.close(local.info.contextId);
      if (info.contextId !== local.info.contextId || info.status !== 'CLOSED')
        throw new Error('Closure of this original preparation is unconfirmed. Check its status.');
      await saveLocal('context:' + info.contextId, { ...local, info, closeUnknown: false });
      await saveLocal('prepare:' + studentId, null);
      releaseLearningLock(lockOwner.current);
      setCancelConfirm(false);
      leaveAfterCancellation();
    } catch (e) {
      setCancelConfirm(false);
      setError(e instanceof Error ? e.message : 'Closure unconfirmed. Keep the same session.');
    } finally {
      setBusy(false);
    }
  }
  async function checkClosure() {
    if (!local || busy) return;
    setBusy(true);
    setPhase('close');
    setError('');
    try {
      const info = await api.context(local.info.contextId);
      if (info.contextId !== local.info.contextId)
        throw new Error('The original session remains unconfirmed.');
      const checked = { ...local, info, closeUnknown: false, ready: false };
      await saveLocal('context:' + info.contextId, checked);
      setLocal(checked);
      if (info.status === 'CLOSED') {
        await saveLocal('prepare:' + studentId, null);
        releaseLearningLock(lockOwner.current);
        leaveAfterCancellation();
      } else
        setError(
          'The original session is still ' +
            info.status.toLowerCase() +
            '. Review it before continuing.',
        );
    } catch (e) {
      setError(
        e instanceof Error ? e.message : 'Closure remains unconfirmed. Keep this task open.',
      );
    } finally {
      setBusy(false);
    }
  }
  async function reviewPreparation() {
    if (!reviewInput || busy || local?.closeUnknown) return;
    setBusy(true);
    try {
      const info = await inspectOriginalPreparation(reviewInput);
      await saveLocal('prepare:' + studentId, null);
      if (local && info) await saveLocal('context:' + info.contextId, { ...local, info });
      releaseLearningLock(lockOwner.current);
      setLocal(undefined);
      setReviewInput(undefined);
      setChecks(waiting);
      setError(
        'The original ID was checked. Review the latest saved arrangement, then prepare again.',
      );
      result.reload();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Preparation check unavailable. Keep the same ID.');
    } finally {
      setBusy(false);
    }
  }
  const { student, ready, reviewStep, errorTitle, displayError, checkFailure } = handoffView({
    local,
    currentStudent: result.data?.student,
    checks,
    unknown,
    reviewRequired,
    busy,
    phase,
    soundChecked: sound.checked,
    error,
    problem,
  });
  function checkStatus() {
    setBusy(true);
    void confirmActivation()
      .catch((e) => {
        if (e instanceof ApiError) setProblem({ status: e.status, code: e.problem.code });
        setError(e instanceof Error ? e.message : 'Check unavailable.');
      })
      .finally(() => setBusy(false));
  }
  function reauthenticate(event: React.MouseEvent<HTMLAnchorElement>) {
    if (busy) event.preventDefault();
    else navigating.current = true;
  }
  return {
    result,
    local,
    checks,
    busy,
    phase,
    error,
    unknown,
    reviewRequired,
    problem,
    conflictPanel,
    setConflictPanel,
    reviewInput,
    sound,
    student,
    ready,
    reviewStep,
    errorTitle,
    displayError,
    checkFailure,
    prepare,
    activate,
    cancel: requestCancel,
    confirmCancel: cancel,
    cancelConfirm,
    setCancelConfirm,
    checkClosure,
    reviewPreparation,
    checkStatus,
    reauthenticate,
    waiting,
  };
}
