import type { Student } from '../../api/types';
import type { LocalContext } from '../../storage/database';
import type { Check } from './HandoffPresentation';

type ViewInput = {
  local?: LocalContext;
  currentStudent?: Student;
  checks: Check[];
  unknown: boolean;
  reviewRequired: boolean;
  busy: boolean;
  phase: 'prepare' | 'activate' | 'close';
  soundChecked: boolean;
  error: string;
  problem?: { status: number; code: string };
};

/** Derived readiness facts for the current frozen handover. */
export function handoffView(input: ViewInput) {
  const { local, currentStudent, checks, unknown, reviewRequired, busy, phase, soundChecked } =
    input;

  const student = local?.bundle.student ?? currentStudent;
  const ready =
    !!local?.ready &&
    (local.info.status === 'PREPARED' || local.info.status === 'ACTIVE') &&
    !currentStudent?.archived &&
    !local.closeUnknown &&
    !unknown &&
    !reviewRequired &&
    checks.every((check) => check.state === 'ready') &&
    (!local?.bundle.settings.soundEnabled || soundChecked);
  const reviewStep = ready || (!!local && (unknown || (busy && phase === 'activate')));
  return { student, ready, reviewStep, ...handoffErrorView(input) };
}

/** Chooses the recovery notice without changing operation state. */
function handoffErrorView({
  local,
  checks,
  unknown,
  reviewRequired,
  busy,
  error,
  problem,
}: ViewInput) {
  let errorTitle = 'Not ready yet';
  if (unknown) errorTitle = busy ? 'Checking session' : 'Session start unconfirmed';
  if (reviewRequired) errorTitle = 'Preparation changed';
  if (local?.closeUnknown) errorTitle = 'Closure unconfirmed';
  const displayError =
    local?.closeUnknown && !busy
      ? 'The close result is unconfirmed. Check this original session before continuing.'
      : error;
  const checkFailure =
    !!local &&
    !!error &&
    !unknown &&
    !local.closeUnknown &&
    !reviewRequired &&
    !problem &&
    checks.some((c) => c.state === 'failed');
  return { errorTitle, displayError, checkFailure };
}
