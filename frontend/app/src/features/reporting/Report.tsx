import { isMock } from '../../config/runtime';
import { StudentWorkspaceNav } from '../../components/StudentWorkspaceNav';
import { ErrorDetails } from '../../components/ErrorDetails';
import { AttemptList } from '../../components/AttemptList';
import { ReportFilter } from '../../components/ReportFilter';
import { useEffect, useRef, useState } from 'react';
import { api } from '../../api/client';
import type { Dispatch, SetStateAction } from 'react';
import { useQuery } from '../../api/useQuery';
import { Button } from '../../components/Button';
import { Dialog, Identity, Notice, Panel, Pagination, Popover } from '../../components/ui';
import { ReportMetrics, ReportMetricsSkeleton } from '../../components/ReportMetrics';
import { queueStates } from '../../components/DeviceSyncStatus';
import { navigate } from '../../routes/navigation';
import { useOwnedQueue } from '../../storage/useOwnedQueue';
import { ownedQueue, type QueueEntry } from '../../storage/database';
import { retryOwnedQueue } from '../../storage/queue-commands';
import { AttemptDetail } from './AttemptDetail';
import { isSent } from './sync-view';
import {
  filterQuery,
  filterSearch,
  formatTime,
  parseFilter,
  type ReportFilter as Filter,
} from './filters';

export function Report({ studentId, path }: { studentId: string; path: string }) {
  let parsed: ReturnType<typeof parseFilter>;
  try {
    parsed = parseFilter(path.split('?')[1] ?? '');
  } catch (e) {
    return (
      <Notice
        title="Check the report filters"
        tone="warning"
        live="alert"
        action={
          <a className="button secondary" href={`/teacher/students/${studentId}/progress`}>
            Reset report filters
          </a>
        }
      >
        {e instanceof Error ? e.message : 'Invalid report link.'}
      </Notice>
    );
  }
  return <ReportBody studentId={studentId} parsed={parsed} path={path} />;
}
function ReportBody({
  studentId,
  parsed,
  path,
}: {
  studentId: string;
  parsed: ReturnType<typeof parseFilter>;
  path: string;
}) {
  const { filter, page, pageSize } = parsed;
  const filters = filterQuery(filter);
  const filterKey = JSON.stringify(filters);
  const identity = useQuery('report-student:' + studentId, async () => ({
    student: await api.student(studentId),
    catalog: await api.activities(),
  }));
  const summary = useQuery('summary:' + studentId + filterKey, () =>
    api.summary(studentId, filters),
  );
  const attempts = useQuery(`attempts:${studentId}:${filterKey}:${page}:${pageSize}`, async () => ({
    ...(await api.attempts(studentId, { ...filters, page, pageSize })),
    readAt: new Date().toISOString(),
  }));
  const local = useOwnedQueue(identity.data?.student.ownerTeacherId, studentId);
  const needsAuthentication = [identity.error, summary.error, attempts.error].some(
    isAuthenticationRequired,
  );
  const [editing, setEditing] = useState<false | 'current' | 'custom'>(false);
  const [selected, setSelected] = useState<string>();
  const issueController = useLocalIssue(local, identity.data?.student.ownerTeacherId);
  function apply(next: Filter, nextPage = 0, size = pageSize) {
    navigate(`/teacher/students/${studentId}/progress` + filterSearch(next, nextPage, size));
  }
  function refresh() {
    identity.reload();
    summary.reload();
    attempts.reload();
    local.reload();
  }
  return (
    <>
      <ReportHeader
        key={filterKey}
        studentId={studentId}
        filter={filter}
        identity={identity}
        apply={apply}
        refresh={refresh}
      />
      {needsAuthentication && (
        <Notice
          title="Sign in to refresh this report"
          tone="warning"
          live="alert"
          action={
            <a className="button secondary" href="/login?reauth=1">
              Sign in again
            </a>
          }
        >
          Your teacher session needs checking. Saved records stay on this device.
        </Notice>
      )}
      <StudentWorkspaceNav studentId={studentId} active="Progress" />
      {new URLSearchParams(path.split('?')[1]).get('sessionClosed') === '1' && (
        <p className="report-session-note" role="status">
          Teaching session closed. Locally saved practices appear here after service confirmation.
        </p>
      )}
      <ReportDevice local={local} unavailable={!!identity.error} controller={issueController} />
      <a className="button quiet report-practice-jump" href="#confirmed-practices">
        View confirmed practices
      </a>
      <ReportSummary summary={summary} />
      <section id="confirmed-practices" aria-label="Confirmed practice records">
        <ReportAttempts
          attempts={attempts}
          identity={identity}
          filter={filter}
          page={page}
          pageSize={pageSize}
          apply={apply}
          setSelected={setSelected}
          setEditing={setEditing}
        />
      </section>
      {editing && (
        <ReportFilter
          applied={filter}
          initialRange={editing === 'custom' ? 'custom' : undefined}
          catalog={identity.data?.catalog.items ?? []}
          onClose={() => setEditing(false)}
          onApply={(next) => {
            apply(next);
            setEditing(false);
          }}
        />
      )}
      <ReportIssueDialog
        controller={issueController}
        ownerTeacherId={identity.data?.student.ownerTeacherId}
      />
      {selected && (
        <AttemptDetail
          attemptId={selected}
          drawer
          onClose={() => setSelected(undefined)}
          returnTo={path}
        />
      )}
    </>
  );
}

type Query<T> = ReturnType<typeof useQuery<T>>;
type IdentityData = {
  student: Awaited<ReturnType<typeof api.student>>;
  catalog: Awaited<ReturnType<typeof api.activities>>;
};
type LocalQuery = ReturnType<typeof useOwnedQueue>;
type EditMode = false | 'current' | 'custom';

function useLocalIssue(local: LocalQuery, ownerTeacherId: string | undefined) {
  const [localIssue, setLocalIssue] = useState<QueueEntry>();
  const deviceRef = useRef<HTMLDetailsElement>(null);
  const returnToDevice = useRef(false);
  const issueRetrying = useRef(false);
  const retryFocus = useRef(false);
  const [issueBusy, setIssueBusy] = useState(false);
  const [issueError, setIssueError] = useState('');
  const [online, setOnline] = useState(navigator.onLine);
  useEffect(() => {
    const update = () => setOnline(navigator.onLine);
    addEventListener('online', update);
    addEventListener('offline', update);
    return () => {
      removeEventListener('online', update);
      removeEventListener('offline', update);
    };
  }, []);
  useEffect(() => {
    if (!localIssue && returnToDevice.current) {
      returnToDevice.current = false;
      deviceRef.current?.querySelector('summary')?.focus();
    }
  }, [localIssue]);
  useEffect(() => {
    if (!issueBusy && retryFocus.current) {
      retryFocus.current = false;
      document.querySelector<HTMLButtonElement>('[data-issue-retry]')?.focus();
    }
  }, [issueBusy, localIssue]);
  function closeIssue() {
    returnToDevice.current = true;
    setLocalIssue(undefined);
  }
  async function retryIssue() {
    if (!localIssue || !ownerTeacherId || !navigator.onLine || issueRetrying.current) return;
    issueRetrying.current = true;
    retryFocus.current = true;
    setIssueBusy(true);
    setIssueError('');
    try {
      await retryOwnedQueue({
        ownerTeacherId,
        resumeNeedsAuth: true,
        attemptId: localIssue.envelope.attemptId,
      });
      const rows = await ownedQueue(ownerTeacherId);
      const refreshed = rows.find(
        (row) => row.envelope.attemptId === localIssue.envelope.attemptId,
      );
      local.reload();
      if (refreshed && isSent(refreshed)) {
        retryFocus.current = false;
        closeIssue();
      } else if (refreshed) setLocalIssue(refreshed);
      else setIssueError('The selected record is unavailable. The original record is kept.');
    } catch (error) {
      setIssueError(error instanceof Error ? error.message : 'The original record is kept.');
    } finally {
      issueRetrying.current = false;
      setIssueBusy(false);
    }
  }
  return {
    localIssue,
    setLocalIssue,
    deviceRef,
    issueBusy,
    issueError,
    setIssueError,
    online,
    closeIssue,
    retryIssue,
  };
}
type LocalIssueController = ReturnType<typeof useLocalIssue>;
function ReportHeader({
  studentId,
  filter,
  identity,
  apply,
  refresh,
}: {
  studentId: string;
  filter: Filter;
  identity: Query<IdentityData>;
  apply: (next: Filter, nextPage?: number, size?: number) => void;
  refresh: () => void;
}) {
  const [draft, setDraft] = useState(filter);
  const [filterError, setFilterError] = useState('');
  return (
    <>
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <a href="/teacher/students">Students</a>
        <span aria-hidden="true">›</span>
        <a href={`/teacher/students/${studentId}`}>{identity.data?.student.alias ?? 'Profile'}</a>
        <span aria-hidden="true">›</span>
        <span aria-current="page">Progress</span>
      </nav>
      <Identity
        title="Progress"
        loading={identity.loading && !identity.data}
        alias={identity.data?.student.alias}
        avatarKey={identity.data?.student.avatarKey}
      />
      <form
        className="row report-toolbar report-toolbar-bar"
        onSubmit={(event) => {
          event.preventDefault();
          try {
            filterQuery(draft);
            setFilterError('');
            apply(draft);
          } catch (error) {
            setFilterError(error instanceof Error ? error.message : 'Check the dates.');
          }
        }}
      >
        <label>
          Reporting period
          <select
            aria-label="Reporting period"
            value={draft.range}
            onChange={(event) => {
              const range = event.target.value as Filter['range'];
              setDraft({ ...draft, range });
              setFilterError('');
            }}
          >
            <option value="7">Last 7 days</option>
            <option value="30">Last 30 days</option>
            <option value="all">All dates</option>
            <option value="custom">Custom dates</option>
          </select>
        </label>
        <label>
          Activity
          <select
            aria-label="Reporting activity"
            value={draft.activityId}
            onChange={(event) => setDraft({ ...draft, activityId: event.target.value })}
          >
            <option value="">All activities</option>
            {identity.data?.catalog.items.map((activity) => (
              <option key={activity.id} value={activity.id}>
                {activity.title}
              </option>
            ))}
          </select>
        </label>
        {draft.range === 'custom' && (
          <>
            <label>
              Start date
              <input
                type="date"
                aria-invalid={!!filterError || undefined}
                aria-describedby={filterError ? 'report-filter-error' : undefined}
                value={draft.start}
                onChange={(event) => {
                  setDraft({ ...draft, start: event.target.value });
                  setFilterError('');
                }}
              />
            </label>
            <label>
              End date
              <input
                type="date"
                aria-invalid={!!filterError || undefined}
                aria-describedby={filterError ? 'report-filter-error' : undefined}
                value={draft.end}
                onChange={(event) => {
                  setDraft({ ...draft, end: event.target.value });
                  setFilterError('');
                }}
              />
            </label>
          </>
        )}
        <Button type="submit">Apply</Button>
        <Button type="button" variant="secondary" onClick={refresh}>
          Refresh
        </Button>
        {filterError && (
          <p id="report-filter-error" className="report-filter-error" role="alert">
            <span className="report-filter-error-icon" aria-hidden="true">
              !
            </span>
            {filterError}
          </p>
        )}
      </form>
      {filter.range === 'custom' && (
        <p className="muted report-applied-range">
          {filter.start} – {filter.end} (UTC+8) · Inclusive dates
        </p>
      )}
      {identity.error && (
        <Notice
          title="Profile unavailable"
          tone="danger"
          action={<Button onClick={identity.reload}>Retry profile</Button>}
        >
          <ReportError error={identity.error} />
        </Notice>
      )}
      {identity.data?.student.archived && <p className="badge">Archived · History is read only</p>}
    </>
  );
}
function isAuthenticationRequired(error: (Error & { status?: number }) | undefined) {
  return error?.status === 401;
}
function ReportError({ error }: { error: Error }) {
  return isAuthenticationRequired(error) ? error.message : <ErrorDetails error={error} />;
}
function needsLocalAttention(row: QueueEntry) {
  return ['needs_auth', 'conflict', 'invalid'].includes(row.state);
}
function localQueueView(local: LocalQuery, unavailable: boolean) {
  const ready = !unavailable && !local.loading && !local.error;
  const rows = ready ? (local.data ?? []) : [];
  const awaiting = rows.filter((row) => !isSent(row)).length;
  const attention = rows.filter(needsLocalAttention).length;
  let status = 'Checking local records…';
  if (unavailable || local.error) status = 'Local status: Unknown';
  else if (ready) status = `${awaiting} await confirmation · ${attention} need attention`;
  return { ready, rows, awaiting, attention, status };
}
function ReportDevice({
  local,
  unavailable,
  controller,
}: {
  local: LocalQuery;
  unavailable: boolean;
  controller: LocalIssueController;
}) {
  const { deviceRef, setIssueError, setLocalIssue } = controller;
  const view = localQueueView(local, unavailable);
  let status = view.status;
  if (view.ready)
    status = view.awaiting
      ? `${view.awaiting} unconfirmed records · ${view.attention} need attention`
      : 'This browser has no unconfirmed records';
  return (
    <>
      <div className="report-provenance">
        <p>Confirmed records for this period</p>
        <Popover label="About confirmed records" icon="info" surfaceId="S-10">
          <p>
            Only {isMock ? 'Mock service-confirmed' : 'service-confirmed'} records belong in this
            report. Local unconfirmed records stay separate.
          </p>
        </Popover>
      </div>
      <div className={`report-device${view.attention ? ' report-device--attention' : ''}`}>
        <p role="status">{status}</p>
        <small>This browser · this student · all dates</small>
        {view.ready && view.awaiting > 0 && <a href="/teacher/sync">Open Sync</a>}
      </div>
      <details className="disclosure report-data-details" ref={deviceRef}>
        <summary>Data details</summary>
        <p>
          Adult assistance: Unknown · Other devices: Unknown. Neither is inferred from this browser.
        </p>
        <p>
          The summary counts and practice list load separately and may reflect slightly different
          moments.
        </p>
        {view.ready && (
          <dl className="report-local-counts">
            {queueStates.map((state) => (
              <div key={state}>
                <dt>{state === 'needs_auth' ? 'Sign in required' : state}</dt>
                <dd>{view.rows.filter((row) => row.state === state).length}</dd>
              </div>
            ))}
          </dl>
        )}
        {view.rows.filter(needsLocalAttention).map((row) => (
          <div className="report-local-issue" key={row.envelope.attemptId}>
            <span>
              {row.title} · {row.state.replace('_', ' ')}
            </span>
            <Button
              variant="secondary"
              onClick={() => {
                setIssueError('');
                setLocalIssue(row);
              }}
            >
              Review issue
            </Button>
          </div>
        ))}
      </details>
    </>
  );
}
function ReportSummary({ summary }: { summary: Query<Awaited<ReturnType<typeof api.summary>>> }) {
  return (
    <>
      <p className="summary-status" role="status">
        {summary.loading ? 'Loading confirmed summary…' : null}
      </p>
      {summary.loading && !summary.data && <ReportMetricsSkeleton />}
      {summary.error && (
        <Notice
          title="Summary unavailable"
          tone="danger"
          action={<Button onClick={summary.reload}>Retry summary</Button>}
        >
          <ReportError error={summary.error} />
        </Notice>
      )}
      {summary.data && (
        <>
          <ReportMetrics summary={summary.data} />
          <p className="muted report-time">
            Summary generated {formatTime(summary.data.generatedAt)} · UTC+8
          </p>
          <details className="disclosure report-data-details">
            <summary>Summary data details</summary>
            <p>Generated: {formatTime(summary.data.generatedAt)} · UTC+8</p>
            <p>Latest service receipt: {formatTime(summary.data.latestReceivedAt)} · UTC+8</p>
            <p>
              Summary counts and the practice list load separately. An empty receipt time means no
              receipt is available.
            </p>
          </details>
        </>
      )}
    </>
  );
}
function ReportAttempts({
  attempts,
  identity,
  filter,
  page,
  pageSize,
  apply,
  setSelected,
  setEditing,
}: {
  attempts: Query<Awaited<ReturnType<typeof api.attempts>> & { readAt: string }>;
  identity: Query<IdentityData>;
  filter: Filter;
  page: number;
  pageSize: number;
  apply: (next: Filter, nextPage?: number, size?: number) => void;
  setSelected: Dispatch<SetStateAction<string | undefined>>;
  setEditing: Dispatch<SetStateAction<EditMode>>;
}) {
  return (
    <>
      <Panel title="Confirmed practices">
        {attempts.data && (
          <p className="muted report-time">List read {formatTime(attempts.data.readAt)} · UTC+8</p>
        )}
        {attempts.loading && <p role="status">Loading confirmed attempts…</p>}
        {attempts.error && (
          <Notice
            title="Attempt list unavailable"
            tone="danger"
            action={<Button onClick={attempts.reload}>Retry attempts</Button>}
          >
            <ReportError error={attempts.error} />
          </Notice>
        )}
        {attempts.data && (
          <>
            <AttemptList
              items={attempts.data.items}
              catalog={identity.data?.catalog.items ?? []}
              onQuickView={setSelected}
            />
            {!attempts.data.items.length && (
              <ReportEmpty
                total={attempts.data.total}
                filter={filter}
                apply={apply}
                setEditing={setEditing}
              />
            )}
            <Pagination
              page={page}
              pageSize={pageSize}
              total={attempts.data.total}
              onPage={(next) => apply(filter, next)}
              onPageSize={(size) => apply(filter, 0, size)}
            />
          </>
        )}
      </Panel>
    </>
  );
}
function ReportEmpty({
  total,
  filter,
  apply,
  setEditing,
}: {
  total: number;
  filter: Filter;
  apply: (filter: Filter) => void;
  setEditing: Dispatch<SetStateAction<EditMode>>;
}) {
  let title = 'No records match these filters';
  if (total) title = 'No records on this page';
  else if (filter.range === 'all' && !filter.activityId) title = 'No confirmed records yet';
  return (
    <div className="empty">
      <h3>{title}</h3>
      <p className="muted">
        Unconfirmed practices stay separate. This does not describe a learner’s ability.
      </p>
      {total > 0 ? (
        <Button onClick={() => apply(filter)}>Back to first page</Button>
      ) : (
        (filter.range !== 'all' || !!filter.activityId) && (
          <Button onClick={() => setEditing('current')}>Change filters</Button>
        )
      )}
    </div>
  );
}
function ReportIssueDialog({
  controller,
  ownerTeacherId,
}: {
  controller: LocalIssueController;
  ownerTeacherId: string | undefined;
}) {
  const { localIssue, issueBusy, closeIssue, issueError, online, retryIssue } = controller;
  return (
    <>
      {localIssue && (
        <Dialog
          drawer
          title="Sync record detail"
          surfaceId="S-11"
          busy={issueBusy}
          onClose={closeIssue}
        >
          <p>
            {localIssue.title} · {localIssue.state.replace('_', ' ')}
          </p>
          <p>
            Practice {localIssue.envelope.attemptId.slice(0, 8)} · Occurred:{' '}
            {formatTime(localIssue.envelope.endedAt)}
          </p>
          <p>{localIssue.error ?? 'Original frozen record is kept on this browser.'}</p>
          <p className="muted">
            Conflicting or invalid records are retained and never overwritten or assigned a new ID
            here.
          </p>
          {issueError && (
            <Notice title="Action not confirmed" tone="warning" live="alert">
              {issueError}
            </Notice>
          )}
          <div className="actions">
            {(localIssue.state === 'pending' || localIssue.state === 'needs_auth') && (
              <Button
                data-issue-retry
                pending={issueBusy}
                disabled={!online || !ownerTeacherId}
                onClick={() => void retryIssue()}
              >
                Retry this record
              </Button>
            )}
            {!issueBusy && localIssue.state === 'needs_auth' && (
              <a className="button primary" href="/login?reauth=1&amp;returnTo=%2Fteacher%2Fsync">
                Sign in as original teacher
              </a>
            )}
            {!issueBusy && (
              <a className="button secondary" href="/teacher/sync">
                Open sync center
              </a>
            )}
          </div>
        </Dialog>
      )}
    </>
  );
}
