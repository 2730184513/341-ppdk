import { expect, test } from 'vitest';
import content from '../../mocks/activities.json';
import type { Activity, Bundle } from '../../api/types';
import { createDraft, appendEvent, advanceDraft, freezeDraft, skipDraft } from './draft';
import { replayAttempt } from './evidence';

const activity = content.activities[0] as Activity;
const bundle = {
  contextId: crypto.randomUUID(),
  student: { ownerTeacherId: crypto.randomUUID() },
  settings: { optionCount: 2, soundEnabled: false, celebrationEnabled: false, rewardKind: 'STAR' },
  activities: [activity],
} as Bundle;

test.each(['STOPPED', 'FINISHED'] as const)('clock rollback permits a valid %s draft', (reason) => {
  let draft = createDraft(bundle, activity, crypto.randomUUID());
  draft.envelope.startedAt = new Date(Date.now() + 3600000).toISOString();
  if (reason === 'FINISHED') {
    for (let index = 0; index < activity.items.length; index++) {
      draft = appendEvent(draft, activity, { kind: 'SKIP' }, 12);
      if (index + 1 < activity.items.length) draft = advanceDraft(draft, activity);
    }
  }
  const saved = freezeDraft(draft, activity, bundle.settings, reason);
  expect(saved.terminal).toBe(true);
  expect(Date.parse(saved.envelope.endedAt)).toBeLessThan(Date.parse(saved.envelope.startedAt));
  expect(saved.envelope.activeMs).toBe(reason === 'FINISHED' ? activity.items.length * 12 : 0);
  expect(saved.derived.state).toBe(reason === 'FINISHED' ? 'finished_with_skips' : 'ended_early');
});

test('rollback policy still rejects invalid timestamps and negative item time', () => {
  const draft = createDraft(bundle, activity, crypto.randomUUID());
  draft.envelope.startedAt = 'invalid';
  expect(() => replayAttempt(activity, draft.envelope, bundle.settings)).toThrow();
  draft.envelope.startedAt = new Date().toISOString();
  draft.envelope.items[0].activeMs = -1;
  draft.envelope.activeMs = -1;
  expect(() => replayAttempt(activity, draft.envelope, bundle.settings)).toThrow();
});
test('a draft keeps its ID and evidence, closes terminal items and freezes all authored items', () => {
  let draft = createDraft(bundle, activity, crypto.randomUUID());
  const id = draft.envelope.attemptId;
  draft = appendEvent(draft, activity, { kind: 'HINT_REVEALED' }, 25);
  draft = appendEvent(
    draft,
    activity,
    { kind: 'ANSWER', answer: { type: 'SELECT_ONE', selectedChoiceId: 'c1' } },
    10,
  );
  expect(draft.envelope.items[0].events.map((e) => e.seq)).toEqual([1, 2]);
  expect(() => appendEvent(draft, activity, { kind: 'SKIP' }, 0)).toThrow();
  draft = advanceDraft(draft, activity);
  expect(draft.index).toBe(1);
  expect(draft.envelope.attemptId).toBe(id);
  const terminal = freezeDraft(draft, activity, bundle.settings, 'STOPPED');
  expect(terminal.envelope.items).toHaveLength(5);
  expect(terminal.envelope.items[0].activeMs).toBe(35);
  expect(terminal.derived.state).toBe('ended_early');
  expect(terminal.derived.counts).toMatchObject({
    hintedItems: 1,
    unfinishedItems: 1,
    unattemptedItems: 3,
  });
  expect(terminal.derived.rewardKind).toBeNull();
});

test('the authored 2000-event and active-time limits preserve a stop budget rather than silently accepting overflow', () => {
  const draft = createDraft(bundle, activity, crypto.randomUUID());
  draft.envelope.items[0].events = Array.from({ length: 1000 }, (_, index) => ({
    seq: index + 1,
    kind: 'REPLAY' as const,
  }));
  expect(appendEvent(draft, activity, { kind: 'REPLAY' }, 0).envelope.items[0].events).toHaveLength(
    1001,
  );
  draft.envelope.items[0].events = Array.from({ length: 2000 }, (_, index) => ({
    seq: index + 1,
    kind: 'REPLAY' as const,
  }));
  expect(() => appendEvent(draft, activity, { kind: 'REPLAY' }, 0)).toThrow();
  draft.envelope.items[0].events = [];
  draft.envelope.items[0].activeMs = 86400000;
  draft.envelope.activeMs = 86400000;
  expect(() => appendEvent(draft, activity, { kind: 'REPLAY' }, 1)).toThrow();
  const stopped = freezeDraft(draft, activity, bundle.settings, 'STOPPED');
  expect(stopped.envelope.activeMs).toBe(86400000);
  expect(stopped.derived.state).toBe('ended_early');
});

test('Skip builds one immutable save candidate containing evidence and its destination', () => {
  const original = createDraft(bundle, activity, crypto.randomUUID());
  const candidate = skipDraft(original, activity, bundle.settings, 17);
  expect(original.index).toBe(0);
  expect(original.envelope.items[0].events).toEqual([]);
  expect(candidate.index).toBe(1);
  expect(candidate.envelope.items[0].events).toEqual([{ kind: 'SKIP', seq: 1 }]);
  expect(candidate.envelope.items[0].activeMs).toBe(17);
  expect(candidate.envelope.items[1].visited).toBe(true);
  expect(candidate.terminal).toBe(false);
  expect(candidate.envelope.attemptId).toBe(original.envelope.attemptId);
});

test('last Skip seals the same candidate, while an ordinary last answer requires explicit Finish', () => {
  let draft = createDraft(bundle, activity, crypto.randomUUID());
  for (let i = 0; i < activity.items.length - 1; i++)
    draft = skipDraft(draft, activity, bundle.settings, 3);
  const finalSkip = skipDraft(draft, activity, bundle.settings, 7);
  expect(finalSkip.terminal).toBe(true);
  expect(finalSkip.envelope.endReason).toBe('FINISHED');
  expect(replayAttempt(activity, finalSkip.envelope, bundle.settings).state).toBe(
    'finished_with_skips',
  );
  const last = activity.items[draft.index];
  if (last.type !== 'SELECT_ONE') throw new Error('Expected select fixture');
  const answered = appendEvent(
    draft,
    activity,
    { kind: 'ANSWER', answer: { type: 'SELECT_ONE', selectedChoiceId: last.correctChoiceId } },
    5,
  );
  expect(answered.terminal).toBe(false);
  expect(freezeDraft(answered, activity, bundle.settings, 'FINISHED').terminal).toBe(true);
});

test('ORDER_STEPS Skip preserves demo facts and advances without completing the demonstration', () => {
  const orderActivity = content.activities.find(
    (entry) => entry.type === 'ORDER_STEPS',
  ) as Activity;
  const original = appendEvent(
    createDraft(bundle, orderActivity, crypto.randomUUID()),
    orderActivity,
    { kind: 'DEMO_REVEALED' },
    4,
  );
  const candidate = skipDraft(original, orderActivity, bundle.settings, 6);
  expect(candidate.index).toBe(1);
  expect(candidate.envelope.items[0].events.map((event) => event.kind)).toEqual([
    'DEMO_REVEALED',
    'SKIP',
  ]);
  expect(candidate.envelope.items[0].activeMs).toBe(10);
  expect(candidate.order).toEqual([]);
});
