import { ErrorDetails } from '../../components/ErrorDetails';
import { api } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import type { DTO } from '../../api/types';
import { Button } from '../../components/Button';
import { Dialog, Identity, Notice, Panel, SettingsSummary } from '../../components/ui';
import { formatTime, parseFilter, stateLabels } from './filters';

const outcomeLabels: Record<DTO['ItemOutcome']['outcome'], string> = {
  correct_first: 'Correct first try',
  correct_after_retry: 'Correct after retry',
  correct_with_hint: 'Correct with help',
  assisted_demo: 'Completed with example',
  skipped: 'Skipped',
  unattempted: 'Unstarted',
  unfinished: 'Unfinished',
};
const outcomeClasses: Record<DTO['ItemOutcome']['outcome'], string> = {
  correct_first: 'badge success',
  correct_after_retry: 'badge success',
  correct_with_hint: 'badge info',
  assisted_demo: 'badge info',
  skipped: 'badge warning',
  unfinished: 'badge outcome-unfinished',
  unattempted: 'badge outcome-unstarted',
};
const eventLabels: Record<DTO['EvidenceEvent']['kind'], string> = {
  ANSWER: 'Answer submitted',
  HINT_REVEALED: 'Help shown',
  DEMO_REVEALED: 'Example shown',
  DEMO_COMPLETED: 'Example finished',
  REPLAY: 'Instruction replayed',
  SKIP: 'Question skipped',
};
const sessionStatusLabels: Record<DTO['ContextInfo']['status'], string> = {
  CLOSED: 'Closed',
  ACTIVE: 'Active',
  PREPARED: 'Prepared',
};

function answerText(event: DTO['EvidenceEvent'], item: DTO['ActivityItem'] | undefined) {
  if (event.kind !== 'ANSWER') return '';
  const choices = item?.type === 'SELECT_ONE' ? item.choices : (item?.cards ?? []);
  const label = (id: string) => choices.find((choice) => choice.id === id)?.label ?? id;
  const answer =
    event.answer.type === 'SELECT_ONE'
      ? label(event.answer.selectedChoiceId)
      : event.answer.orderedCardIds.map(label).join(' → ');
  return `: ${answer}`;
}

export function DetailContent({
  detail,
  evidence = true,
}: {
  detail: DTO['AttemptDetail'];
  evidence?: boolean;
}) {
  const activity = detail.bundle.activities.find(
    (a) => a.id === detail.activityId && a.version === detail.activityVersion,
  );
  return (
    <div className={`stack detail-content${evidence ? '' : ' detail-content--quick'}`}>
      <section className="panel detail-receipt" aria-label="Confirmed practice summary">
        <div>
          <h2>{stateLabels[detail.receipt.state]}</h2>
          <p>
            {activity?.title ?? detail.activityId} · Version {detail.activityVersion}
          </p>
          <p>
            Participation reward:{' '}
            {detail.receipt.rewardKind
              ? { STAR: 'Star', LEAF: 'Leaf' }[detail.receipt.rewardKind]
              : 'None'}
          </p>
        </div>
        <div>
          <strong>Occurred · device time (UTC+8)</strong>
          <p>{formatTime(detail.occurredAt)}</p>
          {Date.parse(detail.occurredAt) > Date.parse(detail.receipt.receivedAt) && (
            <p className="clock-warning">
              Device clock may be inaccurate. Original times are kept.
            </p>
          )}
        </div>
        <div>
          <strong>Received · service time (UTC+8)</strong>
          <p>{formatTime(detail.receipt.receivedAt)}</p>
        </div>
        <div>
          <strong>Active interaction</strong>
          <p>Approx. {(detail.activeMs / 1000).toFixed(1)} seconds</p>
        </div>
      </section>
      <Panel title="Item outcomes">
        <ol className="item-outcomes">
          {detail.items.map((item, index) => (
            <li key={item.itemId}>
              <div className="detail-item-title">
                <span className="step-number">{index + 1}</span>
                <h3>
                  {activity?.items.find((frozenItem) => frozenItem.id === item.itemId)
                    ?.instruction ?? item.itemId}
                </h3>
              </div>
              <span className={outcomeClasses[item.outcome]}>{outcomeLabels[item.outcome]}</span>
              {evidence && (
                <div>
                  <p>
                    {[
                      item.hinted && 'Help shown',
                      item.demonstrated && 'Example shown',
                      item.replayCount > 0 && `Replay ×${item.replayCount}`,
                    ]
                      .filter(Boolean)
                      .join(' · ') || 'No help, example or replay recorded'}
                  </p>
                  <details className="detail-nested-disclosure">
                    <summary>Answer and support evidence</summary>
                    <p>
                      First submitted: {item.firstSubmitted ? 'Yes' : 'No'} · First correct without
                      help: {item.firstCorrectUnassisted ? 'Yes' : 'No'}
                    </p>
                    <p className="muted">
                      Help: {item.hinted ? 'Shown' : 'Not shown'} · Example:{' '}
                      {item.demonstrated ? 'Shown' : 'Not shown'} · Replay: {item.replayCount} ·
                      Active: {(item.activeMs / 1000).toFixed(1)} seconds
                    </p>
                  </details>
                </div>
              )}
            </li>
          ))}
        </ol>
      </Panel>
      <div className="detail-support-grid">
        <Panel title="Frozen learning supports">
          <SettingsSummary settings={detail.settings} variant="compact" />
        </Panel>
        <Panel title="Provenance">
          <p>Service-confirmed practice · frozen learning materials</p>
          <p>Adult assistance: Unknown</p>
          <p>
            Teaching session:{' '}
            {
              {
                CLOSED: 'Closed',
                ACTIVE: 'Active',
                PREPARED: 'Prepared',
              }[detail.context.status]
            }
          </p>
          <p className="muted">Original device and session IDs are in the evidence disclosure.</p>
        </Panel>
      </div>
      {evidence && (
        <details className="disclosure" data-surface="S-22">
          <summary>Original evidence &amp; frozen content</summary>
          <p>
            Read only. Outcomes above are derived from the original events. These records cannot be
            edited.
          </p>
          <p>
            Frozen activity: {activity?.title ?? detail.activityId} · Version{' '}
            {detail.activityVersion} · Teaching session:{' '}
            {sessionStatusLabels[detail.context.status]}
          </p>
          <div className="sync-table-wrap">
            <table className="sync-table">
              <thead>
                <tr>
                  <th scope="col">Item</th>
                  <th scope="col">Visited</th>
                  <th scope="col">Event sequence and recorded answer</th>
                  <th scope="col">Active time</th>
                </tr>
              </thead>
              <tbody>
                {detail.evidence.items.map((item) => (
                  <tr key={item.itemId}>
                    <th scope="row" data-label="Item">
                      {activity?.items.find((frozenItem) => frozenItem.id === item.itemId)
                        ?.instruction ?? item.itemId}
                    </th>
                    <td data-label="Visited">{item.visited ? 'Yes' : 'No'}</td>
                    <td data-label="Event sequence and recorded answer">
                      {item.events.length ? (
                        <ol>
                          {item.events.map((event) => (
                            <li key={event.seq}>
                              {event.seq}. {eventLabels[event.kind] ?? event.kind}
                              {answerText(
                                event,
                                activity?.items.find((frozenItem) => frozenItem.id === item.itemId),
                              )}
                            </li>
                          ))}
                        </ol>
                      ) : (
                        'No events'
                      )}
                    </td>
                    <td data-label="Active time">{(item.activeMs / 1000).toFixed(1)} seconds</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <details className="detail-nested-disclosure">
            <summary>Technical original JSON</summary>
            <pre className="evidence-json" tabIndex={0} aria-label="Original evidence JSON">
              {JSON.stringify(
                {
                  deviceId: detail.deviceId,
                  context: detail.context,
                  evidence: detail.evidence,
                  bundle: detail.bundle,
                },
                null,
                2,
              )}
            </pre>
          </details>
        </details>
      )}
    </div>
  );
}
export function AttemptDetail({
  attemptId,
  returnTo,
  drawer,
  onClose,
}: {
  attemptId: string;
  returnTo?: string;
  drawer?: boolean;
  onClose?: () => void;
}) {
  const result = useQuery('detail:' + attemptId, () => api.attempt(attemptId));
  const back = progressReturnTarget(returnTo, result.data?.receipt.studentId);
  const content = (
    <>
      {result.loading && <p role="status">Loading the original record…</p>}
      {result.error && (
        <Notice
          title="Record unavailable"
          tone="danger"
          action={<Button onClick={result.reload}>Retry</Button>}
        >
          <ErrorDetails error={result.error} />
        </Notice>
      )}
      {result.data &&
        (drawer ? <QuickContent detail={result.data} /> : <DetailContent detail={result.data} />)}
    </>
  );
  if (drawer && onClose)
    return (
      <Dialog drawer title="Practice quick view" surfaceId="S-12" onClose={onClose}>
        <div className="detail-quick-body" role="region" aria-label="Practice details" tabIndex={0}>
          {content}
        </div>
        <div className="actions detail-quick-actions">
          {result.data && (
            <a
              className="button primary"
              href={`/teacher/attempts/${attemptId}?returnTo=${encodeURIComponent(back)}`}
            >
              Open full detail
            </a>
          )}
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
        </div>
      </Dialog>
    );
  return (
    <>
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <a href={back}>Back to progress</a>
        <span aria-hidden="true">›</span>
        <span aria-current="page">Practice detail</span>
      </nav>
      <Identity
        title="Practice detail"
        alias={result.data?.bundle.student.alias}
        avatarKey={result.data?.bundle.student.avatarKey}
        loading={result.loading && !result.data}
      />
      {content}
      <div className="actions">
        <a className="button secondary" href={back}>
          Back to progress
        </a>
      </div>
    </>
  );
}

/** Only a valid same-student Progress URL can be carried through a detail page. */
export function progressReturnTarget(source?: string, studentId?: string) {
  const fallback = studentId
    ? `/teacher/students/${encodeURIComponent(studentId)}/progress`
    : '/teacher/students';
  if (!source || !/^\/teacher\/students\/[^/?#]+\/progress(?:\?[^#]*)?$/.test(source))
    return fallback;
  try {
    const url = new URL(source, 'https://progress.invalid');
    if (studentId && url.pathname !== `/teacher/students/${encodeURIComponent(studentId)}/progress`)
      return fallback;
    parseFilter(url.search.slice(1));
    return url.pathname + url.search;
  } catch {
    return fallback;
  }
}
function QuickContent({ detail }: { detail: DTO['AttemptDetail'] }) {
  const activity = detail.bundle.activities.find(
    (entry) => entry.id === detail.activityId && entry.version === detail.activityVersion,
  );
  const count = detail.receipt.counts;
  return (
    <div className="stack detail-quick-summary">
      <div>
        <h3>
          {activity?.title ?? 'Practice'} · Version {detail.activityVersion}
        </h3>
        <p className="badge">{stateLabels[detail.receipt.state]}</p>
      </div>
      <dl>
        <dt>Occurred · device time (UTC+8)</dt>
        <dd>{formatTime(detail.occurredAt)}</dd>
        {Date.parse(detail.occurredAt) > Date.parse(detail.receipt.receivedAt) && (
          <dd className="clock-warning">
            Device clock may be inaccurate. Original times are kept.
          </dd>
        )}
        <dt>Received · service time (UTC+8)</dt>
        <dd>{formatTime(detail.receipt.receivedAt)}</dd>
      </dl>
      <section>
        <h3>Question outcomes</h3>
        <p>
          {count.resolvedItems} resolved / {count.plannedItems} planned · {count.skippedItems}{' '}
          skipped · {count.unfinishedItems} unfinished · {count.unattemptedItems} unstarted
        </p>
        <p>
          {count.hintedItems} with help · {count.demonstratedItems} with an example ·{' '}
          {count.replayCount} replays
        </p>
      </section>
      <section>
        <h3>Frozen learning supports</h3>
        <SettingsSummary settings={detail.settings} variant="compact" />
      </section>
      <p className="muted">
        Confirmed practice. Full detail contains each question and the original evidence.
      </p>
    </div>
  );
}
