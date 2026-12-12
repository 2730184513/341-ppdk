import { useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../../api/client';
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
}: {
  local: LocalContext;
  session: Session;
  onSession: SessionSink;
}) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [unknown, setUnknown] = useState(
    !!local.closeUnknown &&
      session.mode === 'TEACHER' &&
      session.teacherId === local.info.ownerTeacherId,
  );
  const [checkingClose, setCheckingClose] = useState(!!local.closeUnknown);
  const [confirm, setConfirm] = useState(false);
  const [phase, setPhase] = useState('');
  const drafts = useQuery('adult-drafts:' + local.info.contextId, async () =>
    (await allLocal<Draft>('draft:')).filter(
      (draft) => draft.envelope.contextId === local.info.contextId,
    ),
  );
  const owner = session.mode === 'TEACHER' && session.teacherId === local.info.ownerTeacherId;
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
    try {
      const checked = learner
        ? await api.teacherSession(local.info.contextId, { username, password })
        : await api.login({ username, password });
      setPassword('');
      await onSession(checked);
      if (checked.mode !== 'TEACHER' || checked.teacherId !== local.info.ownerTeacherId)
        throw new Error('Only the teacher who started this session can help here.');
      setUnknown(!!local.closeUnknown);
    } catch (failure) {
      setPassword('');
      setUnknown(!(failure instanceof ApiError) || failure.status >= 500);
      let message = 'Verification is unconfirmed. Check the current session.';
      if (failure instanceof ApiError && failure.status === 401)
        message = 'Username or password is incorrect. Re-enter your password and try again.';
      if (failure instanceof ApiError && failure.status === 404)
        message =
          'This is not the teacher who started this session. Learning is still paused here.';
      setError(message);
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
          <Notice title="Action not confirmed" tone="warning">
            {error}
          </Notice>
        )}
        {phase && <p role="status">{phase}</p>}
        {owner ? (
          <>
            <p className="eyebrow">VERIFIED TEACHER</p>
            <h2>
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
                  value={username}
                  disabled={busy || unknown}
                  autoComplete="username"
                  onChange={(event) => setUsername(event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="adult-password">Password</label>
                <input
                  id="adult-password"
                  required
                  type="password"
                  value={password}
                  disabled={busy || unknown}
                  autoComplete="current-password"
                  onChange={(event) => setPassword(event.target.value)}
                />
              </div>
              <div className="adult-actions">
                {unknown ? (
                  <Button pending={busy} onClick={() => void checkIdentity()}>
                    Check current session
                  </Button>
                ) : (
                  <Button type="submit" pending={busy}>
                    Verify teacher
                  </Button>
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
