import { useEffect, useRef, useState } from 'react';
import { api, ApiError, formatRetryWait } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import type { Session, SessionSink } from '../../api/types';
import { Button } from '../../components/Button';
import { PageFrame } from '../../components/PageFrame';
import { Avatar, Dialog, Notice, Panel } from '../../components/ui';
import { navigate } from '../../routes/navigation';
import { allLocal, saveLocal, type LocalContext } from '../../storage/database';
import {
  adultContextKey,
  closeLearningContext,
  reconcileClosedContext,
} from '../../storage/session-handover';
import type { Draft } from '../learning/draft';

export function AdultHelp({
  local,
  session,
  onSession,
  onClearAdult,
}: {
  local: LocalContext;
  session: Session;
  onSession: SessionSink;
  onClearAdult?: () => void;
}) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [unknown, setUnknown] = useState(
    !!local.closeUnknown &&
      session.mode === 'TEACHER' &&
      session.teacherId === local.info.ownerTeacherId,
  );
  const [checkSessionSuggested, setCheckSessionSuggested] = useState(false);
  const [checkingClose, setCheckingClose] = useState(!!local.closeUnknown);
  const [confirm, setConfirm] = useState(false);
  const [phase, setPhase] = useState('');
  const passwordInput = useRef<HTMLInputElement>(null);
  const ownerHeading = useRef<HTMLHeadingElement>(null);
  const drafts = useQuery('adult-drafts:' + local.info.contextId, async () =>
    (await allLocal<Draft>('draft:')).filter(
      (draft) => draft.envelope.contextId === local.info.contextId,
    ),
  );
  const owner = session.mode === 'TEACHER' && session.teacherId === local.info.ownerTeacherId;
  const previousOwner = useRef(owner);
  useEffect(() => {
    if (owner && !previousOwner.current) {
      ownerHeading.current?.focus();
    }
    previousOwner.current = owner;
  }, [owner]);
  const identity = useRef(session);
  identity.current = session;
  const mounted = useRef(true);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);
  const learner = session.mode === 'LEARNER' && session.contextId === local.info.contextId;
  const ended = local.bundle.activities.filter((activity) =>
    drafts.data?.some(
      (draft) =>
        draft.terminal &&
        draft.envelope.activityId === activity.id &&
        draft.envelope.activityVersion === activity.version,
    ),
  ).length;
  const allEnded = ended === local.bundle.activities.length;

  async function verify() {
    if (busy) return;
    setBusy(true);
    setError('');
    setCheckSessionSuggested(false);
    try {
      const checked = learner
        ? await api.teacherSession(local.info.contextId, { username, password })
        : await api.login({ username, password });
      setPassword('');
      await onSession(checked);
      if (checked.mode !== 'TEACHER' || checked.teacherId !== local.info.ownerTeacherId) {
        setUnknown(false);
        setError(
          'This is not the teacher who started this session. Learning is still paused here. Sign in as the original teacher.',
        );
        requestAnimationFrame(() => passwordInput.current?.focus());
        return;
      }
      setUnknown(!!local.closeUnknown);
    } catch (failure) {
      setPassword('');
      if (!(failure instanceof ApiError) || failure.status >= 500) {
        setUnknown(true);
        setCheckSessionSuggested(true);
        setError('Verification is unconfirmed. Check the current session.');
      } else if (failure.status === 401 && failure.problem.code === 'AUTH_REQUIRED') {
        setUnknown(false);
        setCheckSessionSuggested(true);
        setError(
          'This learning session is no longer active on the server. Check the current session to continue.',
        );
      } else if (failure.status === 401) {
        setUnknown(false);
        setError('Username or password is incorrect. Re-enter your password and try again.');
        requestAnimationFrame(() => passwordInput.current?.focus());
      } else if (failure.status === 403 && failure.problem.code === 'CONTEXT_CLOSED') {
        setUnknown(false);
        setCheckSessionSuggested(true);
        setError(
          'This learning session has already closed. Check the current session to continue.',
        );
      } else if (failure.status === 403 && failure.problem.code === 'CONTEXT_NOT_ACTIVATED') {
        setUnknown(false);
        setCheckSessionSuggested(true);
        setError(
          'This learning session has not been started yet. Check the current session to review it.',
        );
      } else if (failure.status === 404) {
        setUnknown(false);
        setError(
          'This is not the teacher who started this session. Learning is still paused here.',
        );
      } else if (failure.status === 429) {
        setUnknown(false);
        setError(
          `Too many verification attempts. Wait ${formatRetryWait(failure.retryAfterMs)} before trying again.`,
        );
      } else {
        setUnknown(false);
        setError(
          failure.problem.detail ||
            'Verification was not accepted. Review your details and try again.',
        );
      }
    } finally {
      setBusy(false);
    }
  }

  async function checkIdentity() {
    setBusy(true);
    setError('');
    try {
      const checked = await api.session();
      await onSession(checked);
      setCheckSessionSuggested(false);
      setUnknown(
        !!local.closeUnknown &&
          checked.mode === 'TEACHER' &&
          checked.teacherId === local.info.ownerTeacherId,
      );
      if (checked.mode === 'ANONYMOUS')
        setError('Sign in online as the original teacher to continue.');
    } catch (failure) {
      setError(
        failure instanceof Error ? failure.message : 'The current identity is still unknown.',
      );
    } finally {
      setBusy(false);
    }
  }

  async function returnToLearning() {
    if (busy) return;
    setBusy(true);
    setError('');
    setCheckingClose(false);
    try {
      const checked = owner ? await api.resumeContext(local.info.contextId) : session;
      if (checked.mode !== 'LEARNER' || checked.contextId !== local.info.contextId)
        throw new Error('This learning identity is unconfirmed. Check the current session.');
      await onSession(checked);
      await saveLocal(adultContextKey, null);
      onClearAdult?.();
      navigate('/learn', true);
    } catch (failure) {
      setUnknown(!(failure instanceof ApiError) || failure.status >= 500);
      setError(failure instanceof Error ? failure.message : 'Resume could not be confirmed.');
    } finally {
      setBusy(false);
    }
  }

  async function finish() {
    if (busy || !owner) return;
    setBusy(true);
    setError('');
    setPhase('Saving practices and confirming closure…');
    try {
      await closeLearningContext(local, () => mounted.current && identity.current === session);
      await onSession(session);
      onClearAdult?.();
      navigate(
        '/teacher/students/' +
          encodeURIComponent(local.info.studentId) +
          '/progress?sessionClosed=1',
        true,
      );
    } catch {
      setError(
        'Session ending is unconfirmed. Saved work is kept. Check status before trying again.',
      );
      setPhase('');
      setUnknown(true);
      setCheckingClose(true);
    } finally {
      setBusy(false);
      setConfirm(false);
    }
  }

  async function checkClosure() {
    setBusy(true);
    setError('');
    try {
      const current = await api.context(local.info.contextId);
      const stillCurrent = () => mounted.current && identity.current === session;
      if (!stillCurrent()) return;
      if (
        current.contextId !== local.info.contextId ||
        current.ownerTeacherId !== local.info.ownerTeacherId ||
        current.studentId !== local.info.studentId
      )
        throw new Error('The same saved learning session could not be verified.');
      if (current.status === 'CLOSED') {
        await reconcileClosedContext(local, current, stillCurrent);
        onClearAdult?.();
        navigate(
          '/teacher/students/' +
            encodeURIComponent(local.info.studentId) +
            '/progress?sessionClosed=1',
          true,
        );
      } else {
        if (current.status !== 'ACTIVE')
          throw new Error(
            'This session is not active. Keep the saved records and ask the original teacher.',
          );
        await saveLocal('context:' + local.info.contextId, {
          ...local,
          info: current,
          closeUnknown: false,
        });
        setCheckingClose(false);
        setUnknown(false);
        setPhase('This session is still open. Review your choice, then retry.');
      }
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Closure is still unconfirmed.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <PageFrame className="adult-help-page">
      <Panel className="adult-help-card">
        <div className="adult-context-strip">
          <Avatar avatarKey={local.bundle.student.avatarKey} large />
          <div>
            <p className="eyebrow">THIS LEARNING DEVICE</p>
            <h1>{local.bundle.student.alias}</h1>
          </div>
        </div>
        <p className="adult-save-status">
          Learning is paused. Previously saved work stays on this device.
        </p>
        {error && (
          <Notice id="adult-error" title="Action not confirmed" tone="warning" live="alert">
            {error}
          </Notice>
        )}
        {phase && <p role="status">{phase}</p>}
        {owner ? (
          <>
            <p className="eyebrow">VERIFIED TEACHER</p>
            <h2 ref={ownerHeading} tabIndex={-1}>
              {unknown && checkingClose
                ? 'Session closure not confirmed'
                : 'Continue or finish this session'}
            </h2>
            <p>
              {ended} of {local.bundle.activities.length} activities ended.{' '}
              {allEnded
                ? 'All activities have ended.'
                : 'Continue with the same saved activities and settings.'}
            </p>
            {drafts.loading && <p role="status">Checking saved practices…</p>}
            {drafts.error && (
              <Notice
                title="Saved practices unavailable"
                tone="warning"
                live="alert"
                action={<Button onClick={drafts.reload}>Retry reading</Button>}
              >
                {drafts.error.message}
              </Notice>
            )}
            <div className="adult-actions">
              {!allEnded && !unknown && (
                <Button
                  pending={busy}
                  disabled={drafts.loading || !!drafts.error}
                  onClick={() => void returnToLearning()}
                >
                  Resume learning
                </Button>
              )}
              {!unknown && (
                <Button
                  variant={allEnded ? 'primary' : 'secondary'}
                  disabled={busy || drafts.loading || !!drafts.error}
                  onClick={() => setConfirm(true)}
                >
                  Finish session…
                </Button>
              )}
              {unknown && (
                <Button
                  pending={busy}
                  onClick={() => void (checkingClose ? checkClosure() : checkIdentity())}
                >
                  {checkingClose ? 'Check closure status' : 'Check current session'}
                </Button>
              )}
            </div>
            {!unknown && (
              <p className="muted">
                Finish saves unfinished practices and closes this session. The report opens next;
                uploads may appear shortly.
              </p>
            )}
          </>
        ) : (
          <>
            <h2>Ask your teacher for help</h2>
            <p>The original teacher must verify online. Other learning devices stay active.</p>
            <form
              onSubmit={(event) => {
                event.preventDefault();
                void verify();
              }}
            >
              <div className="field">
                <label htmlFor="adult-username">Username</label>
                <input
                  id="adult-username"
                  required
                  aria-required="true"
                  value={username}
                  disabled={busy || unknown}
                  autoComplete="username"
                  aria-invalid={Boolean(error)}
                  aria-describedby={error ? 'adult-error' : undefined}
                  onChange={(event) => setUsername(event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="adult-password">Password</label>
                <input
                  id="adult-password"
                  ref={passwordInput}
                  required
                  aria-required="true"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  disabled={busy || unknown}
                  autoComplete="current-password"
                  aria-invalid={Boolean(error)}
                  aria-describedby={error ? 'adult-error' : undefined}
                  onChange={(event) => setPassword(event.target.value)}
                />
              </div>
              <label className="check-label">
                <input
                  type="checkbox"
                  checked={showPassword}
                  disabled={busy || unknown}
                  onChange={(event) => setShowPassword(event.target.checked)}
                />
                Show password
              </label>
              <div className="adult-actions">
                {unknown ? (
                  <Button pending={busy} onClick={() => void checkIdentity()}>
                    Check current session
                  </Button>
                ) : (
                  <>
                    <Button type="submit" pending={busy}>
                      Verify teacher
                    </Button>
                    {checkSessionSuggested && (
                      <Button
                        variant="secondary"
                        pending={busy}
                        onClick={() => void checkIdentity()}
                      >
                        Check current session
                      </Button>
                    )}
                  </>
                )}
                {learner && !unknown && (
                  <Button
                    variant="secondary"
                    disabled={busy}
                    onClick={() => void returnToLearning()}
                  >
                    Back to activities
                  </Button>
                )}
              </div>
            </form>
          </>
        )}
      </Panel>
      {confirm && (
        <Dialog
          title="Finish and close this session?"
          busy={busy}
          onClose={() => setConfirm(false)}
        >
          <p>
            Unfinished activities will be saved as ended early. This learning session cannot be
            resumed after it closes.
          </p>
          <div className="actions">
            <Button variant="secondary" data-safe disabled={busy} onClick={() => setConfirm(false)}>
              Cancel
            </Button>
            <Button variant="danger" pending={busy} onClick={() => void finish()}>
              Finish session
            </Button>
          </div>
        </Dialog>
      )}
    </PageFrame>
  );
}
