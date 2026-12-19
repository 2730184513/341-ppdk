import { ErrorDetails } from '../../components/ErrorDetails';
import { useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../../api/client';
import type { DTO, Student } from '../../api/types';
import { useQuery } from '../../api/useQuery';
import { navigate } from '../../routes/navigation';
import { useNavigationGuard, type NavigationIntent } from '../../routes/useNavigationGuard';
import { Button } from '../../components/Button';
import { Avatar, Dialog, Icon, Identity, Notice, Pagination, Panel } from '../../components/ui';
import { StudentEditor } from './StudentEditor';
import { ActivitySelection, PlanSummary } from './PlanEditor';

export function Students() {
  const params = new URLSearchParams(location.search);
  const [page, setPage] = useState(() => Math.max(0, Number(params.get('page')) || 0));
  const [pageSize, setPageSize] = useState(() =>
    [20, 50].includes(Number(params.get('pageSize'))) ? Number(params.get('pageSize')) : 20,
  );
  const [includeArchived, setArchived] = useState(params.get('archived') === '1');
  const [adding, setAdding] = useState(false);
  const [selected, setSelected] = useState<string[]>([]);
  const [recipients, setRecipients] = useState<Student[]>();
  const switchedView = useRef(false);
  useEffect(() => {
    if (!switchedView.current) return;
    switchedView.current = false;
    document.querySelector<HTMLElement>('main h1')?.focus();
  }, [recipients]);
  const result = useQuery(`students:${page}:${pageSize}:${includeArchived}`, () =>
    api.students({ page, pageSize, includeArchived }),
  );
  const selectable = result.data?.items.filter((s) => !s.archived) ?? [];
  const selectedStudents = selectable.filter((s) => selected.includes(s.id));
  function changePage(nextPage: number, size = pageSize, archived = includeArchived) {
    setPage(nextPage);
    setPageSize(size);
    setArchived(archived);
    setSelected([]);
    const next = new URLSearchParams({
      page: String(nextPage),
      pageSize: String(size),
      archived: archived ? '1' : '0',
    });
    history.replaceState(history.state, '', location.pathname + '?' + next);
  }
  if (recipients)
    return (
      <BatchActivities
        students={recipients}
        onClose={() => {
          switchedView.current = true;
          setRecipients(undefined);
          setSelected([]);
        }}
      />
    );
  return (
    <>
      <Identity
        title="Students"
        subtitle="Open a student profile, or select students on this page to set their activities."
      >
        <Button onClick={() => setAdding(true)}>Add student</Button>
      </Identity>
      <section aria-label="Student profiles">
        <div className="students-filter">
          <label className="check-label">
            <input
              type="checkbox"
              disabled={!selectable.length || result.loading}
              checked={selectable.length > 0 && selectedStudents.length === selectable.length}
              ref={(element) => {
                if (element)
                  element.indeterminate =
                    selectedStudents.length > 0 && selectedStudents.length < selectable.length;
              }}
              onChange={(e) => setSelected(e.target.checked ? selectable.map((s) => s.id) : [])}
            />
            Select all on this page ({selectable.length})
          </label>
          <label className="check-label">
            <input
              type="checkbox"
              checked={includeArchived}
              onChange={(e) => changePage(0, pageSize, e.target.checked)}
            />
            Include archived
          </label>
        </div>
        {result.loading && <p role="status">Loading students…</p>}
        {result.error && (
          <Notice
            tone="danger"
            title="Students could not be loaded"
            action={
              <Button variant="secondary" onClick={result.reload}>
                Retry
              </Button>
            }
          >
            <ErrorDetails error={result.error} />
          </Notice>
        )}
        {result.data && (
          <>
            <ul className="student-list">
              {result.data.items.map((student) => (
                <li className="student-row" key={student.id}>
                  <label className="student-select">
                    <input
                      type="checkbox"
                      aria-label={`Select ${student.alias}`}
                      disabled={student.archived}
                      checked={selectedStudents.some((s) => s.id === student.id)}
                      onChange={(e) =>
                        setSelected((current) =>
                          e.target.checked
                            ? [...current, student.id]
                            : current.filter((id) => id !== student.id),
                        )
                      }
                    />
                  </label>
                  <Avatar avatarKey={student.avatarKey} />
                  <div className="grow">
                    <h2>{student.alias}</h2>
                    <p className="muted">
                      {student.settings.optionCount} picture choices · Sound{' '}
                      {student.settings.soundEnabled ? 'on' : 'off'}
                    </p>
                    {student.archived && (
                      <p className="muted">Archived students cannot receive new activities.</p>
                    )}
                  </div>
                  {student.archived && <span className="badge">Archived</span>}
                  <a className="button secondary" href={`/teacher/students/${student.id}`}>
                    Open profile
                  </a>
                </li>
              ))}
            </ul>
            {!result.data.items.length && (
              <div className="empty">
                <h2>{result.data.total ? 'No students on this page' : 'Add your first student'}</h2>
                <p className="muted">
                  {result.data.total
                    ? 'Return to the first page to see your students.'
                    : 'Use a virtual alias to prepare learning activities.'}
                </p>
                {result.data.total ? (
                  <Button onClick={() => changePage(0)}>Back to first page</Button>
                ) : (
                  <Button onClick={() => setAdding(true)}>Add student</Button>
                )}
              </div>
            )}
            <Pagination
              page={page}
              pageSize={pageSize}
              total={result.data.total}
              onPage={(next) => changePage(next)}
              onPageSize={(size) => changePage(0, size)}
            />
          </>
        )}
        {selectedStudents.length > 0 && (
          <div className="batch-selection-bar" role="region" aria-label="Selected students">
            <p role="status">
              {selectedStudents.length} {selectedStudents.length === 1 ? 'student' : 'students'}{' '}
              selected on this page
            </p>
            <div className="actions">
              <Button
                onClick={() => {
                  switchedView.current = true;
                  setRecipients(selectedStudents);
                }}
              >
                Set activities
              </Button>
              <Button variant="quiet" onClick={() => setSelected([])}>
                Clear selection
              </Button>
            </div>
          </div>
        )}
      </section>
      {adding && (
        <StudentEditor
          onClose={() => setAdding(false)}
          onSaved={(student) => {
            setAdding(false);
            navigate(`/teacher/students/${student.id}`);
          }}
        />
      )}
    </>
  );
}

type Recipient = {
  student: Student;
  plan?: DTO['Plan'];
  status: 'ready' | 'updated' | 'failed' | 'kept';
  reason?: string;
  reviewed: boolean;
  refreshed?: boolean;
};
/** Sequential individual writes preserve each success and never silently refresh an ETag. */
function BatchActivities({ students, onClose }: { students: Student[]; onClose: () => void }) {
  const data = useQuery('batch:' + students.map((s) => s.id).join(','), async () => {
    const catalog = await api.activities();
    const rows: Recipient[] = await Promise.all(
      students.map(async (student) => {
        try {
          return {
            student,
            plan: await api.plan(student.id),
            status: 'ready' as const,
            reviewed: false,
          };
        } catch (e) {
          return {
            student,
            status: 'failed' as const,
            reviewed: false,
            reason: e instanceof Error ? e.message : 'Current activities could not be loaded.',
          };
        }
      }),
    );
    return { catalog, rows };
  });
  const [rows, setRows] = useState<Recipient[]>();
  const recipients = rows ?? data.data?.rows ?? [];
  const [entries, setEntries] = useState<DTO['PlanEntry'][]>([]);
  const [busy, setBusy] = useState(false);
  const [started, setStarted] = useState(false);
  const [leaving, setLeaving] = useState(false);
  const destination = useRef<NavigationIntent | undefined>(undefined);
  const allowNavigation = useRef(false);
  const targets = recipients.filter((row) => row.status !== 'updated' && row.status !== 'kept');
  useNavigationGuard(
    () => !allowNavigation.current && (busy || (entries.length > 0 && targets.length > 0)),
    (intent) => {
      if (!busy) {
        destination.current = intent;
        setLeaving(true);
      }
    },
  );
  function change(id: string, patch: Partial<Recipient>) {
    setRows((current) =>
      (current ?? data.data?.rows ?? []).map((row) =>
        row.student.id === id ? { ...row, ...patch } : row,
      ),
    );
  }
  const eligible = targets.filter((row) => row.plan && row.reviewed);
  const updated = recipients.filter((row) => row.status === 'updated').length;
  async function apply() {
    if (
      busy ||
      !entries.length ||
      entries.length > 3 ||
      eligible.length !== targets.length ||
      !eligible.length
    )
      return;
    setBusy(true);
    setStarted(true);
    for (const row of eligible) {
      try {
        await api.replacePlan(row.student.id, { entries });
        change(row.student.id, {
          status: 'updated',
          reason: 'Saved for the next learning session.',
          reviewed: false,
        });
      } catch (e) {
        const conflict = e instanceof ApiError && [412, 428].includes(e.status);
        let reason =
          e instanceof Error
            ? e.message
            : 'Save not confirmed. Load and review the latest plan before retrying.';
        if (conflict)
          reason = 'The saved activities changed. Load and review the latest plan before retrying.';
        change(row.student.id, { status: 'failed', reviewed: false, refreshed: false, reason });
      }
    }
    setBusy(false);
  }
  async function refresh(row: Recipient) {
    if (busy) return;
    setBusy(true);
    try {
      const plan = await api.plan(row.student.id);
      change(row.student.id, {
        plan,
        refreshed: true,
        reviewed: false,
        reason: 'Latest saved activities loaded. Compare them with your selection before deciding.',
      });
    } catch (e) {
      change(row.student.id, {
        refreshed: false,
        reviewed: false,
        reason: e instanceof Error ? e.message : 'Latest plan unavailable. Retry is blocked.',
      });
    } finally {
      setBusy(false);
    }
  }
  function leave() {
    allowNavigation.current = true;
    const next = destination.current;
    if (next?.resume) next.resume();
    else if (next) navigate(next.path, next.replace);
    else onClose();
  }
  return (
    <>
      <Identity
        title={`Set activities for ${students.length} ${students.length === 1 ? 'student' : 'students'}`}
        subtitle="Applies to the next learning session. Current learning keeps its frozen activities and settings."
      />
      <details className="disclosure">
        <summary>Selected students ({students.length})</summary>
        <ul>
          {students.map((student) => (
            <li key={student.id}>{student.alias}</li>
          ))}
        </ul>
      </details>
      {data.loading && <p role="status">Loading activities and each student's current plan…</p>}
      {data.error && (
        <Notice
          title="Batch details unavailable"
          tone="danger"
          action={<Button onClick={data.reload}>Retry</Button>}
        >
          <ErrorDetails error={data.error} />
        </Notice>
      )}
      {data.data && (
        <>
          {!started && (
            <ActivitySelection
              entries={entries}
              catalog={data.data.catalog}
              disabled={busy}
              onChange={(next) => {
                setEntries(next);
                setRows((current) =>
                  (current ?? data.data!.rows).map((row) => ({ ...row, reviewed: false })),
                );
              }}
            />
          )}
          {started && (
            <Panel title="Selected activities for the next session">
              <PlanSummary entries={entries} catalog={data.data.catalog} />
            </Panel>
          )}
          <h2 className="section-gap">{started ? 'Per-student results' : 'Review each student'}</h2>
          {started && (
            <p role="status">
              {updated} updated · {recipients.filter((r) => r.status === 'failed').length} not
              updated · {recipients.filter((r) => r.status === 'kept').length} kept unchanged
            </p>
          )}
          <div className="stack">
            {recipients.map((row) => (
              <Panel
                key={row.student.id}
                title={row.student.alias}
                className={row.status === 'failed' ? 'batch-failed' : ''}
              >
                <p>
                  <strong>
                    {row.status === 'failed' && <Icon name="warning" />}
                    {
                      {
                        ready: 'Ready for review',
                        updated: 'Updated',
                        failed: 'Not updated',
                        kept: 'Kept unchanged',
                      }[row.status]
                    }
                  </strong>
                  {row.reason ? ` — ${row.reason}` : ''}
                </p>
                <div className="batch-comparison">
                  <div>
                    <h3>
                      {row.status === 'updated' && 'Before'}
                      {row.status !== 'updated' &&
                        (row.refreshed ? 'Latest saved activities' : 'Saved activities')}
                    </h3>
                    {row.plan ? (
                      <PlanSummary entries={row.plan.entries} catalog={data.data!.catalog} />
                    ) : (
                      <p>Current plan unavailable</p>
                    )}
                  </div>
                  <div>
                    <h3>{row.status === 'updated' ? 'Now saved' : 'New activities'}</h3>
                    <PlanSummary entries={entries} catalog={data.data!.catalog} />
                  </div>
                </div>
                {row.plan &&
                  entries.length === row.plan.entries.length &&
                  entries.every(
                    (entry, index) =>
                      entry.activityId === row.plan!.entries[index].activityId &&
                      entry.activityVersion === row.plan!.entries[index].activityVersion,
                  ) && (
                    <p className="muted">
                      Saved contents match your selection.
                      {row.status === 'failed' && ' Review the newer version before retrying.'}
                    </p>
                  )}
                {row.status === 'ready' && (
                  <label className="check-label">
                    <input
                      type="checkbox"
                      disabled={busy || !entries.length}
                      checked={row.reviewed}
                      onChange={(e) => change(row.student.id, { reviewed: e.target.checked })}
                    />
                    I reviewed {row.student.alias}'s current and new activities
                  </label>
                )}
                {row.status === 'failed' && (
                  <div className="actions">
                    {!row.refreshed && (
                      <Button variant="secondary" pending={busy} onClick={() => void refresh(row)}>
                        Load latest for {row.student.alias}
                      </Button>
                    )}
                    {row.refreshed && (
                      <>
                        <label className="check-label">
                          <input
                            type="checkbox"
                            disabled={busy}
                            checked={row.reviewed}
                            onChange={(e) => change(row.student.id, { reviewed: e.target.checked })}
                          />
                          I reviewed latest; apply my selection to {row.student.alias}
                        </label>
                        <Button
                          variant="quiet"
                          disabled={busy}
                          onClick={() =>
                            change(row.student.id, {
                              status: 'kept',
                              reviewed: false,
                              reason: 'Latest saved activities retained.',
                            })
                          }
                        >
                          Keep latest for {row.student.alias}
                        </Button>
                      </>
                    )}
                  </div>
                )}
                {row.status === 'updated' && (
                  <a className="button secondary" href={`/teacher/students/${row.student.id}/plan`}>
                    Adjust activities for {row.student.alias}
                  </a>
                )}
              </Panel>
            ))}
          </div>
          <div className="actions between task-action-bar">
            <Button
              variant="quiet"
              disabled={busy}
              onClick={() => (entries.length && targets.length ? setLeaving(true) : leave())}
            >
              {started || !targets.length ? 'Back to students' : 'Cancel'}
            </Button>
            {targets.length > 0 && (
              <Button
                pending={busy}
                disabled={!entries.length || eligible.length !== targets.length}
                onClick={() => void apply()}
              >
                {busy
                  ? 'Applying…'
                  : `${started ? 'Retry' : 'Apply to'} ${targets.length} ${targets.length === 1 ? 'student' : 'students'}`}
              </Button>
            )}
            {targets.length > 0 && eligible.length !== targets.length && (
              <p className="muted batch-retry-guidance">
                Review each pending row, or keep its latest plan. Only reviewed rows will be
                retried.
              </p>
            )}
          </div>
        </>
      )}
      {!data.data && (
        <Button variant="secondary" onClick={onClose}>
          Back to students
        </Button>
      )}
      {leaving && (
        <Dialog title="Leave this batch?" onClose={() => setLeaving(false)}>
          <p>Saved updates are kept. Any pending selections will not be applied.</p>
          <div className="actions">
            <Button
              data-safe
              variant="secondary"
              onClick={() => {
                destination.current = undefined;
                setLeaving(false);
              }}
            >
              Stay
            </Button>
            <Button variant="quiet" onClick={leave}>
              Leave
            </Button>
          </div>
        </Dialog>
      )}
    </>
  );
}
