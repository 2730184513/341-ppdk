import type { ReactNode } from 'react';
import { ErrorDetails } from '../../components/ErrorDetails';
import { Button } from '../../components/Button';
import { Notice } from '../../components/ui';
import type { useHandoffController } from './useHandoffController';

type Props = Pick<
  ReturnType<typeof useHandoffController>,
  | 'result'
  | 'displayError'
  | 'checkFailure'
  | 'errorTitle'
  | 'problem'
  | 'reauthenticate'
  | 'reviewRequired'
  | 'error'
> & { children: ReactNode };
export function HandoffNotices({
  result,
  displayError,
  checkFailure,
  errorTitle,
  problem,
  reauthenticate,
  reviewRequired,
  error,
  children,
}: Props) {
  return (
    <>
      {result.error && (
        <Notice
          title="Arrangement unavailable"
          tone="danger"
          action={<Button onClick={result.reload}>Retry</Button>}
        >
          <ErrorDetails error={result.error} />
        </Notice>
      )}
      {result.data?.student.archived && (
        <Notice title="Archived profile" tone="warning">
          This profile cannot start or resume a learning session.
        </Notice>
      )}
      {children}
      {displayError && !checkFailure && (
        <Notice title={errorTitle} tone="warning" live="alert">
          {displayError}
          {problem && [401, 403].includes(problem.status) && (
            <a className="button secondary" href="/login?reauth=1" onClick={reauthenticate}>
              Sign in again
            </a>
          )}
          {reviewRequired && (
            <p>
              Keep the original preparation. A prepared session can be cancelled explicitly; an
              active session keeps its original supports.
            </p>
          )}
          {error.includes('active arrangement') && (
            <p data-surface="S-19">
              Use the original device or a locally known session. Only sessions already known on
              this device can be reviewed here.
            </p>
          )}
        </Notice>
      )}
    </>
  );
}
