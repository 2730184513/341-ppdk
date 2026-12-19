import { expect, test } from 'vitest';
import content from '../../mocks/activities.json';
import type { Activity, Bundle } from '../../api/types';
import { createDraft, freezeDraft } from './draft';
import { orderedPlan } from './plan';
const activities = content.activities as Activity[];
const bundle = {
  contextId: crypto.randomUUID(),
  student: { ownerTeacherId: crypto.randomUUID() },
  activities,
  settings: { optionCount: 2, soundEnabled: false, celebrationEnabled: false, rewardKind: 'STAR' },
} as Bundle;
test('the frozen order has one recommendation and every terminal outcome consumes its slot', () => {
  expect(orderedPlan(bundle, []).next?.id).toBe(activities[0].id);
  const stopped = freezeDraft(
    createDraft(bundle, activities[0], crypto.randomUUID()),
    activities[0],
    bundle.settings,
    'STOPPED',
  );
  const plan = orderedPlan(bundle, [stopped]);
  expect(plan.active).toBeUndefined();
  expect(plan.next?.id).toBe(activities[1].id);
  expect(plan.consumed.has(activities[0].id)).toBe(true);
});
test('another Context cannot consume this plan; an active saved draft remains resumable', () => {
  const active = createDraft(bundle, activities[0], crypto.randomUUID());
  const other = structuredClone(active);
  other.envelope.contextId = crypto.randomUUID();
  other.terminal = true;
  const plan = orderedPlan(bundle, [other, active]);
  expect(plan.active).toBe(active);
  expect(plan.consumed.size).toBe(0);
});

test('all consumed slots have no recommendation and never become a repeat loop', () => {
  const terminal = activities.map((activity) =>
    freezeDraft(
      createDraft(bundle, activity, crypto.randomUUID()),
      activity,
      bundle.settings,
      'STOPPED',
    ),
  );
  expect(orderedPlan(bundle, terminal).next).toBeUndefined();
  expect(orderedPlan(bundle, terminal).consumed.size).toBe(activities.length);
});
