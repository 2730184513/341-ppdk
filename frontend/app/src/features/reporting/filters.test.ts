import { expect, test } from 'vitest';
import { filterQuery, parseFilter } from './filters';
test('calendar ranges include the end date and use Kuala Lumpur midnight UTC half-open bounds', () => {
  expect(
    filterQuery({ range: 'custom', start: '2026-10-17', end: '2026-10-17', activityId: '' }),
  ).toEqual({ from: '2026-10-16T16:00:00.000Z', to: '2026-10-17T16:00:00.000Z' });
  expect(() =>
    filterQuery({ range: 'custom', start: '2026-10-18', end: '2026-10-17', activityId: '' }),
  ).toThrow();
  expect(() => parseFilter('?page=-1')).toThrow();
  expect(() => parseFilter('?pageSize=200')).toThrow();
});
