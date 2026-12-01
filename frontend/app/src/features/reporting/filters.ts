export type ReportFilter = {
  range: '7' | '30' | 'all' | 'custom';
  start: string;
  end: string;
  activityId: string;
};
export const defaultFilter: ReportFilter = { range: '7', start: '', end: '', activityId: '' };
function calendarToday(now: Date) {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kuala_Lumpur',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(now);
}
function midnight(date: string) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) throw new Error('Enter both dates in YYYY-MM-DD format.');
  const value = Date.parse(date + 'T00:00:00+08:00');
  if (!Number.isFinite(value) || new Date(value + 8 * 3600000).toISOString().slice(0, 10) !== date)
    throw new Error('Enter a valid calendar date.');
  return value;
}
export function filterQuery(filter: ReportFilter, now = new Date()): Record<string, string> {
  const query: Record<string, string> = {};
  if (filter.activityId) query.activityId = filter.activityId;
  if (filter.range === 'all') return query;
  let from: number;
  let to: number;
  if (filter.range === 'custom') {
    from = midnight(filter.start);
    to = midnight(filter.end) + 86400000;
  } else {
    to = midnight(calendarToday(now)) + 86400000;
    from = to - Number(filter.range) * 86400000;
  }
  if (from >= to) throw new Error('The start date must be on or before the end date.');
  return { ...query, from: new Date(from).toISOString(), to: new Date(to).toISOString() };
}
function parsePagination(params: URLSearchParams) {
  const page = Number(params.get('page') ?? 0);
  const pageSize = Number(params.get('pageSize') ?? 20);
  if (!Number.isInteger(page) || page < 0 || ![20, 50].includes(pageSize))
    throw new Error('Use a non-negative page and 20 or 50 rows.');
  return { page, pageSize };
}
export function parseFilter(search: string) {
  const params = new URLSearchParams(search);
  const range = params.get('range') ?? '7';
  if (!['7', '30', 'all', 'custom'].includes(range))
    throw new Error('Choose a valid reporting period.');
  const { page, pageSize } = parsePagination(params);
  const filter: ReportFilter = {
    range: range as ReportFilter['range'],
    start: params.get('start') ?? '',
    end: params.get('end') ?? '',
    activityId: params.get('activityId') ?? '',
  };
  filterQuery(filter);
  return { filter, page, pageSize };
}
export function filterSearch(filter: ReportFilter, page: number, pageSize: number) {
  const params = new URLSearchParams({
    range: filter.range,
    page: String(page),
    pageSize: String(pageSize),
  });
  for (const key of ['start', 'end', 'activityId'] as const)
    if (filter[key]) params.set(key, filter[key]);
  return '?' + params;
}
export function formatTime(value: string | null) {
  return value
    ? new Intl.DateTimeFormat('en-GB', {
        timeZone: 'Asia/Kuala_Lumpur',
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      }).format(new Date(value))
    : '—';
}
export const stateLabels = {
  completed: 'Completed',
  finished_with_skips: 'With skips',
  ended_early: 'Ended early',
};
