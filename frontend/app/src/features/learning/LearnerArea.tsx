import { PageFrame } from '../../components/PageFrame';
import type { Session } from '../../api/types';
import { api } from '../../api/client';
import { Button } from '../../components/Button';
import { Icon } from '../../components/Icon';
import { readLocal, saveLocal, type LocalContext } from '../../storage/database';
import { beginAdultHelp } from '../../storage/session-handover';
import { useState } from 'react';
import { acquireLearningLock } from '../../storage/learning-lock';
import { prepareResources } from '../../storage/resources';
import { prepareUiAssets } from '../../storage/ui-assets';
import { useQuery } from '../../api/useQuery';
import { LearnerPlan } from './LearnerPlan';
import { LearningAttempt } from './LearningAttempt';
import { LearningResult } from './LearningResult';
type LearnerSession = Extract<Session, { mode: 'LEARNER' }>;
export async function loadLearnerContext(contextId: string) {
  let stored = await readLocal<LocalContext>('context:' + contextId);
  if (!stored || !stored.ready || !stored.info || !stored.bundle || stored.info.status !== 'ACTIVE')
    throw new Error('Ask an adult to check this handover online.');
  validateBundle(stored, contextId);
  if (navigator.onLine) {
    const identity = await api.session();
    if (identity.mode !== 'LEARNER' || identity.contextId !== contextId)
      throw new Error(
        'This learning sign-in has changed. Ask the original teacher to check it online.',
      );
    const info = await api.context(contextId);
    if (info.contextId !== contextId || info.status !== 'ACTIVE')
      throw new Error(
        'This learning session is no longer active. Ask the original teacher for help.',
      );
    const bundle = await api.bundle(contextId);
    const refreshed = { ...stored, info, bundle };
    validateBundle(refreshed, contextId);
    if (
      info.ownerTeacherId !== stored.info.ownerTeacherId ||
      info.studentId !== stored.info.studentId
    )
      throw new Error('This saved learning session needs an adult to check its identity.');
    // Migration refreshes only this Context snapshot; attempt and queue bodies stay untouched.
    if (info.bundleDigest !== stored.info.bundleDigest) {
      await saveLocal('context:' + contextId, refreshed);
      stored = refreshed;
    }
  }
  await acquireLearningLock(stored.info.contextId);
  await prepareResources(stored.bundle, () => undefined);
  await prepareUiAssets();
  return stored;
}
function validateBundle(stored: LocalContext, contextId: string) {
  if (
    stored.info.contextId !== contextId ||
    stored.bundle.contextId !== contextId ||
    stored.info.bundleDigest !== stored.bundle.bundleDigest ||
    stored.info.studentId !== stored.bundle.student.id ||
    stored.info.ownerTeacherId !== stored.bundle.student.ownerTeacherId ||
    stored.info.planRevisionId !== stored.bundle.planRevisionId ||
    !Array.isArray(stored.bundle.activities) ||
    stored.bundle.activities.length < 1 ||
    stored.bundle.activities.length > 3
  )
    throw new Error('This handover is incomplete. Ask an adult to check it online.');
}
export default function LearnerArea({ session, path }: { session: LearnerSession; path: string }) {
  const [helpError, setHelpError] = useState('');
  const [helpBusy, setHelpBusy] = useState(false);
  const local = useQuery('learner:' + session.contextId, () =>
    loadLearnerContext(session.contextId),
  );
  async function teacher() {
    if (helpBusy) return;
    setHelpBusy(true);
    setHelpError('');
    try {
      const stored = await readLocal<LocalContext>('context:' + session.contextId);
      if (!stored || stored.info.contextId !== session.contextId)
        throw new Error(
          'Saved session unavailable. Keep this browser data and ask the original teacher.',
        );
      await beginAdultHelp(stored);
    } catch (e) {
      setHelpError(e instanceof Error ? e.message : 'Ask teacher could not open.');
    } finally {
      setHelpBusy(false);
    }
  }
  if (local.loading)
    return (
      <PageFrame className="learner-main">
        <p role="status">Getting your learning ready…</p>
      </PageFrame>
    );
  if (local.error || !local.data)
    return (
      <PageFrame className="learner-main">
        <section className="centered-task learner-recovery panel">
          <Icon name="device" size={64} />
          <h1>Ask an adult for help</h1>
          <p role="alert">{local.error?.message}</p>
          <Button learner onClick={local.reload}>
            Check again
          </Button>
          <Button
            learner
            variant="secondary"
            disabled={helpBusy || !navigator.onLine}
            onClick={() => void teacher()}
          >
            Ask teacher
          </Button>
          {helpError && <p role="alert">{helpError}</p>}
        </section>
      </PageFrame>
    );
  const attempt = path.match(/^\/learn\/attempt\/([^/?]+)/);
  const result = path.match(/^\/learn\/result\/([^/?]+)/);
  if (attempt)
    return <LearningAttempt key={attempt[1]} attemptId={attempt[1]} local={local.data} />;
  if (result) return <LearningResult key={result[1]} attemptId={result[1]} local={local.data} />;
  return <LearnerPlan local={local.data} />;
}
