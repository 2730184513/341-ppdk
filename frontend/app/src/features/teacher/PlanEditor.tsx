import { ErrorDetails } from '../../components/ErrorDetails';
import { useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import type { DTO } from '../../api/types';
import { navigate } from '../../routes/navigation';
import { useNavigationGuard, type NavigationIntent } from '../../routes/useNavigationGuard';
import { Button } from '../../components/Button';
import { StudentWorkspaceNav } from '../../components/StudentWorkspaceNav';
import { ActivityRow, Dialog, Identity, Notice, Panel, Popover } from '../../components/ui';
import { QuickPreview } from './QuickPreview';

type Entry = DTO['PlanEntry'];
/** Shared single/batch draft picker. It never reads or writes a student's plan. */
export function ActivitySelection({
  entries,
  catalog,
  onChange,
  disabled = false,
  returnTo,
}: {
  entries: Entry[];
  catalog: DTO['ActivityCatalog'];
  onChange: (entries: Entry[]) => void;
  disabled?: boolean;
  returnTo?: string;
}) {
  function move(index: number, delta: number) {
    const next = [...entries];
    [next[index], next[index + delta]] = [next[index + delta], next[index]];
    onChange(next);
  }
  return (
    <div className="stack">
      <Panel title={`Selected activities · ${entries.length} / 3`}>
        <p className="muted">
          Choose 1–3 different activities. Use Up and Down to set their order.
        </p>
        {entries.map((entry, index) => {
          const activity = catalog.items.find(
            (a) => a.id === entry.activityId && a.version === entry.activityVersion,
          );
          const title = activity?.title ?? `${entry.activityId} · Version ${entry.activityVersion}`;
          const controls = (
            <div className="row plan-entry-controls">
              <Button
                variant="quiet"
                aria-label={`Move ${title} up`}
                disabled={disabled || index === 0}
                onClick={() => move(index, -1)}
              >
                ↑ Up
              </Button>
              <Button
                variant="quiet"
                aria-label={`Move ${title} down`}
                disabled={disabled || index === entries.length - 1}
                onClick={() => move(index, 1)}
              >
                ↓ Down
              </Button>
              <Button
                variant="quiet"
                aria-label={`Remove ${title}`}
                disabled={disabled}
                onClick={() => onChange(entries.filter((_, i) => i !== index))}
              >
                Remove
              </Button>
            </div>
          );
          return activity ? (
            <ActivityRow activity={activity} index={index} key={entry.activityId}>
              {controls}
            </ActivityRow>
          ) : (
            <div className="activity-row" key={entry.activityId}>
              <p>
                {index + 1}. {title}
              </p>
              {controls}
            </div>
          );
        })}
        {!entries.length && (
          <p className="empty">Choose at least 1 activity below before saving.</p>
        )}
      </Panel>
      <Panel title="Available activities">
        {catalog.items.map((activity) => {
          const selected = entries.some((entry) => entry.activityId === activity.id);
          let label = 'Add';
          if (selected) label = 'Already added';
          else if (entries.length >= 3) label = '3 selected';
          return (
            <ActivityRow activity={activity} key={activity.id}>
              <div className="plan-picker-controls">
                <Button
                  variant="secondary"
                  aria-label={`Add ${activity.title}`}
                  disabled={disabled || selected || entries.length >= 3}
                  onClick={() =>
                    onChange([
                      ...entries,
                      { activityId: activity.id, activityVersion: activity.version },
                    ])
                  }
                >
                  {label}
                </Button>
                <Popover label={`Preview ${activity.title}`} surfaceId="S-06">
                  <QuickPreview
                    activityId={activity.id}
                    version={activity.version}
                    returnTo={returnTo}
                  />
                </Popover>
              </div>
            </ActivityRow>
          );
        })}
        {!catalog.items.length && <p>No activities are available. The saved selection is kept.</p>}
      </Panel>
    </div>
  );
}

export function PlanSummary({
  entries,
  catalog,
}: {
  entries: Entry[];
  catalog: DTO['ActivityCatalog'];
}) {
  if (!entries.length) return <p>No activities arranged</p>;
  return (
    <ol className="plan-summary">
      {entries.map((entry) => (
        <li key={entry.activityId}>
          {catalog.items.find(
            (a) => a.id === entry.activityId && a.version === entry.activityVersion,
          )?.title ?? entry.activityId}{' '}
          <span className="muted">· v{entry.activityVersion}</span>
        </li>
      ))}
    </ol>
  );
}

export function PlanEditor({ studentId }: { studentId: string }) {
  const result = useQuery('plan:' + studentId, async () => {
    const [student, plan, catalog] = await Promise.all([
      api.student(studentId),
      api.plan(studentId),
      api.activities(),
    ]);
    return { student, plan, catalog };
  });
  const [entries, setEntries] = useState<Entry[]>([]);
  const [initial, setInitial] = useState('[]');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [stale, setStale] = useState(false);
  const [latest, setLatest] = useState<DTO['Plan']>();
  const [leaving, setLeaving] = useState(false);
  const allowNavigation = useRef(false);
  const destination = useRef<NavigationIntent | undefined>(undefined);
  useEffect(() => {
    if (result.data) {
      setEntries(result.data.plan.entries);
      setInitial(JSON.stringify(result.data.plan.entries));
    }
  }, [result.data]);
  const dirty = JSON.stringify(entries) !== initial;
  useNavigationGuard(
    () => !allowNavigation.current && (busy || dirty),
    (intent) => {
      if (busy) {
        setError('Wait for this save to be confirmed before leaving.');
        return;
      }
      destination.current = intent;
      setLeaving(true);
    },
  );
  useEffect(() => {
    const before = (event: BeforeUnloadEvent) => {
      if (busy || dirty) event.preventDefault();
    };
    window.addEventListener('beforeunload', before);
    return () => window.removeEventListener('beforeunload', before);
  }, [busy, dirty]);
  function leave() {
    allowNavigation.current = true;
    const next = destination.current;
    if (next?.resume) next.resume();
    else navigate(next?.path ?? `/teacher/students/${studentId}`, next?.replace);
  }
  async function save() {
    if (
      busy ||
      stale ||
      entries.length < 1 ||
      entries.length > 3 ||
      new Set(entries.map((e) => e.activityId)).size !== entries.length
    )
      return;
    setBusy(true);
    setError('');
    try {
      await api.replacePlan(studentId, { entries });
      allowNavigation.current = true;
      navigate(`/teacher/students/${studentId}`);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to save. Your selection is kept.');
      if (e instanceof ApiError && [412, 428].includes(e.status)) setStale(true);
    } finally {
      setBusy(false);
    }
  }
  async function reloadVersion() {
    setBusy(true);
    setLatest(undefined);
    try {
      setLatest(await api.plan(studentId));
      setError('');
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to reload. Your selection is kept.');
    } finally {
      setBusy(false);
    }
  }
  return (
    <>
      <div className="breadcrumb">
        <a href="/teacher/students">Students</a>
        <span>›</span>
        <a href={`/teacher/students/${studentId}`}>Overview</a>
        <span>›</span>
        <span>Activities</span>
      </div>
      {result.loading && <p role="status">Loading activities…</p>}
      {result.error && (
        <Notice
          tone="danger"
          title="Activities unavailable"
          action={<Button onClick={result.reload}>Retry</Button>}
        >
          <ErrorDetails error={result.error} />
        </Notice>
      )}
      {result.data && (
        <>
          <Identity
            title={result.data.student.alias}
            avatarKey={result.data.student.avatarKey}
            subtitle="Student activities"
          />
          <StudentWorkspaceNav studentId={studentId} active="Activities" />
          <h2 className="section-gap">Activities for the next learning session</h2>
          <p className="section-gap muted">
            Applies to the next learning session. A current learning session keeps its frozen
            activities and settings.
          </p>
          {result.data.student.archived ? (
            <Notice title="Archived profile" tone="neutral">
              Activities are read only.
              <PlanSummary entries={result.data.plan.entries} catalog={result.data.catalog} />
            </Notice>
          ) : (
            <>
              <ActivitySelection
                entries={entries}
                catalog={result.data.catalog}
                onChange={setEntries}
                disabled={busy}
                returnTo={`/teacher/students/${studentId}/plan`}
              />
              {error && (
                <Notice title="Activities not saved" tone="danger">
                  {error}
                </Notice>
              )}
              {stale && (
                <Notice title="Review the newer activities" tone="warning">
                  <p>
                    Your selection is kept. Read the latest saved order before choosing whether to
                    replace it.
                  </p>
                  <Button onClick={() => void reloadVersion()} pending={busy} variant="secondary">
                    Reload current version
                  </Button>
                  {latest && (
                    <>
                      <div className="batch-comparison">
                        <div>
                          <h3>Latest saved · version {latest.version}</h3>
                          <PlanSummary entries={latest.entries} catalog={result.data.catalog} />
                        </div>
                        <div>
                          <h3>Your selection</h3>
                          <PlanSummary entries={entries} catalog={result.data.catalog} />
                        </div>
                      </div>
                      <div className="actions">
                        <Button
                          variant="secondary"
                          onClick={() => {
                            setEntries(latest.entries);
                            setInitial(JSON.stringify(latest.entries));
                            setStale(false);
                            setLatest(undefined);
                          }}
                        >
                          Use latest activities
                        </Button>
                        <Button
                          variant="secondary"
                          onClick={() => {
                            setStale(false);
                            setLatest(undefined);
                          }}
                        >
                          I reviewed latest; keep my selection
                        </Button>
                      </div>
                    </>
                  )}
                </Notice>
              )}
              <div className="actions between task-action-bar">
                <Button
                  variant="quiet"
                  disabled={busy}
                  onClick={() =>
                    dirty ? setLeaving(true) : navigate(`/teacher/students/${studentId}`)
                  }
                >
                  Cancel
                </Button>
                <Button
                  onClick={() => void save()}
                  pending={busy}
                  disabled={!entries.length || stale}
                >
                  {busy ? 'Saving…' : 'Save activities'}
                </Button>
              </div>
            </>
          )}
        </>
      )}
      {leaving && (
        <Dialog title="Leave without saving?" surfaceId="S-21" onClose={() => setLeaving(false)}>
          <p>Your activity selection has not been saved.</p>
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
