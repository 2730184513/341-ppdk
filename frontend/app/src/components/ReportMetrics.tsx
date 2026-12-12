import type { Counts, DTO } from '../api/types';
import { Popover } from './ui';

const groups: { title: string; note: string; keys: (keyof Counts)[] }[] = [
  {
    title: 'Question outcomes',
    note: 'Planned is the total. Resolved, skipped, unfinished and unstarted questions make up that total.',
    keys: ['plannedItems', 'resolvedItems', 'skippedItems', 'unfinishedItems', 'unattemptedItems'],
  },
  {
    title: 'Answer evidence',
    note: 'Questions answered and first correct answers are evidence within the planned questions. Do not add them to the outcomes above.',
    keys: ['firstSubmitted', 'firstCorrectUnassisted'],
  },
  {
    title: 'Support used',
    note: 'Help and examples count questions and may overlap other outcomes. Replays count times, not questions.',
    keys: ['hintedItems', 'demonstratedItems', 'replayCount'],
  },
];
const countLabels: Record<keyof Counts, string> = {
  plannedItems: 'Planned questions',
  resolvedItems: 'Resolved questions',
  skippedItems: 'Skipped questions',
  unfinishedItems: 'Unfinished questions',
  unattemptedItems: 'Unstarted questions',
  firstSubmitted: 'Questions answered',
  firstCorrectUnassisted: 'Correct first time without help',
  hintedItems: 'Questions with help',
  demonstratedItems: 'Questions with an example',
  replayCount: 'Replays (times)',
};
const overviewLabels = [
  'Completed practices',
  'With skipped questions',
  'Ended early',
  'Participation rewards',
];
const rateLabels = [
  'Completed practice rate',
  'Correct first time without help',
  'Questions answered',
  'Questions resolved',
];

function CountGroups({ counts }: { counts?: Counts }) {
  return (
    <div className="count-groups">
      {groups.map((group) => (
        <section className="panel count-group" key={group.title}>
          <h2>{group.title}</h2>
          <p className="muted">{group.note}</p>
          <dl className="count-group-values">
            {group.keys.map((key) => (
              <div key={key}>
                <dt>{countLabels[key]}</dt>
                <dd>{counts ? counts[key] : '…'}</dd>
              </div>
            ))}
          </dl>
        </section>
      ))}
    </div>
  );
}

export function ReportMetrics({ summary }: { summary: DTO['Summary'] }) {
  const count = summary.counts;
  const total = summary.completedCount + summary.finishedWithSkipsCount + summary.endedEarlyCount;
  const values = [
    summary.completedCount,
    summary.finishedWithSkipsCount,
    summary.endedEarlyCount,
    summary.rewardCount,
  ];
  const metrics = [
    {
      value: summary.completionRate,
      n: summary.completedCount,
      d: total,
      definition:
        'Completed practices / all completed, finished with skips and ended-early practices',
    },
    {
      value: summary.firstCorrectRate,
      n: count.firstCorrectUnassisted,
      d: count.firstSubmitted,
      definition: 'Questions correct first time without help / questions answered',
    },
    {
      value: summary.responseCoverage,
      n: count.firstSubmitted,
      d: count.plannedItems,
      definition: 'Questions answered / planned questions',
    },
    {
      value: summary.resolutionRate,
      n: count.resolvedItems,
      d: count.plannedItems,
      definition: 'Resolved questions / planned questions',
    },
  ];
  return (
    <>
      <div className="metrics-grid">
        {overviewLabels.map((label, index) => (
          <section className="panel metric state-metric" key={label}>
            <h2>{label}</h2>
            <strong>{values[index]}</strong>
            <p className="muted">
              {index === 3 ? 'reward' : 'practice'}
              {values[index] === 1 ? '' : 's'}
            </p>
          </section>
        ))}
      </div>
      <div className="metrics-grid">
        {metrics.map((metric, index) => (
          <section className="panel metric" key={rateLabels[index]}>
            <div className="metric-heading">
              <h2>{rateLabels[index]}</h2>
              <Popover
                label={`About ${rateLabels[index].toLowerCase()}`}
                surfaceId="S-23"
                icon="info"
              >
                <p className="metric-formula">
                  {metric.n} / {metric.d} ={' '}
                  {metric.value === null ? '—' : `${Number((metric.value * 100).toFixed(1))}%`}
                </p>
                <p>{metric.definition}. A zero denominator means there is not enough data.</p>
                <p>
                  Confirmed records only. This is not a measure of mastery. Support can overlap with
                  skipping; adult assistance is unknown.
                </p>
              </Popover>
            </div>
            <strong>
              {metric.value === null ? '—' : `${Number((metric.value * 100).toFixed(1))}%`}
            </strong>
            <p className="metric-denominator">
              {metric.n} / {metric.d}{' '}
              {['practices', 'answered questions', 'planned questions', 'planned questions'][index]}
              {metric.value === null && <span> · Not enough data</span>}
            </p>
          </section>
        ))}
      </div>
      <CountGroups counts={count} />
    </>
  );
}

/** Geometry only. No number or ratio is guessed while the summary is unavailable. */
export function ReportMetricsSkeleton() {
  return (
    <div aria-hidden="true">
      {[overviewLabels, rateLabels].map((labels, index) => (
        <div className="metrics-grid" key={index}>
          {labels.map((label) => (
            <section className="panel metric" key={label}>
              <h2>{label}</h2>
              <strong>…</strong>
              <p>Loading</p>
            </section>
          ))}
        </div>
      ))}
      <CountGroups />
    </div>
  );
}
