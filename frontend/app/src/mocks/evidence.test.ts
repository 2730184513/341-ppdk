import { afterAll, beforeAll, expect, it } from 'vitest';
import { setupServer } from 'msw/node';
import { createHandlers } from './handlers';
import golden from '../../../contracts/examples/golden-attempts.json';
import invalid from '../../../contracts/examples/invalid-attempts.json';

const server = setupServer(...createHandlers('http://evidence.test'));
beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterAll(() => server.close());
let token = '';
const contextId = golden.preconditions.contextId;
let studentId = '';
async function call(path: string, method = 'GET', body?: unknown, etag?: string) {
  return fetch('http://evidence.test/api/v1' + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      'X-CSRF-TOKEN': token,
      ...(etag ? { 'If-Match': etag } : {}),
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  });
}
beforeAll(async () => {
  token = (await (await call('/auth/csrf')).json()).token;
  await call('/auth/login', 'POST', { username: 'golden-teacher', password: 'virtual-password' });
  token = (await (await call('/auth/csrf')).json()).token;
  const student = await (
    await call('/students', 'POST', {
      alias: 'Golden learner',
      avatarKey: 'AVATAR_1',
      settings: golden.preconditions.settings,
    })
  ).json();
  studentId = student.id;
  const plan = await (
    await call(
      `/students/${studentId}/plan`,
      'PUT',
      {
        entries: golden.preconditions.activityKeys.map(([activityId, activityVersion]) => ({
          activityId,
          activityVersion,
        })),
      },
      '"0"',
    )
  ).json();
  const context = await (
    await call('/learning-contexts', 'POST', {
      contextId,
      studentId,
      planRevisionId: plan.revisionId,
      expectedProfileVersion: 1,
      deviceId: golden.preconditions.deviceId,
    })
  ).json();
  expect(context.status).toBe('PREPARED');
  const activated = await call(`/learning-contexts/${contextId}/activate`, 'POST', {
    bundleDigest: context.bundleDigest,
  });
  expect(activated.status).toBe(200);
  token = (await (await call('/auth/csrf')).json()).token;
});
for (const vector of golden.cases)
  it(`${vector.id}: recomputes ${vector.title} from frozen evidence`, async () => {
    const response = await call('/attempts/' + vector.request.attemptId, 'PUT', vector.request);
    expect(response.status).toBe(201);
    const receipt = await response.json();
    expect(receipt).toMatchObject({
      state: vector.expected.state,
      counts: vector.expected.counts,
      rewardKind: vector.expected.rewardKind,
      replayed: false,
    });
  });
for (const vector of invalid.cases)
  it(`${vector.id}: rejects invalid evidence without recording it`, async () => {
    const response = await call('/attempts/' + vector.request.attemptId, 'PUT', vector.request);
    expect(response.status).toBe(422);
  });
it('replays the exact receipt ten times and rejects a different body with the same ID', async () => {
  const vector = golden.cases[1];
  let original: unknown;
  for (let i = 0; i < 10; i++) {
    const response = await call('/attempts/' + vector.request.attemptId, 'PUT', vector.request);
    expect(response.status).toBe(200);
    const receipt = await response.json();
    expect(receipt.replayed).toBe(true);
    original ??= receipt;
    expect(receipt).toEqual(original);
  }
  expect(
    (
      await call('/attempts/' + vector.request.attemptId, 'PUT', {
        ...vector.request,
        activeMs: 5001,
      })
    ).status,
  ).toBe(409);
  expect(
    (
      await call('/auth/login', 'POST', {
        username: 'another-teacher',
        password: 'virtual-password',
      })
    ).status,
  ).toBe(403);
  const otherTeacher = await call(`/learning-contexts/${contextId}/teacher-session`, 'POST', {
    username: 'another-teacher',
    password: 'virtual-password',
  });
  expect(otherTeacher.status).toBe(401);
  expect((await otherTeacher.json()).code).toBe('INVALID_CREDENTIALS');
  expect(await (await call('/auth/session')).json()).toMatchObject({ mode: 'LEARNER', contextId });
  const teacher = await call(`/learning-contexts/${contextId}/teacher-session`, 'POST', {
    username: 'golden-teacher',
    password: 'virtual-password',
  });
  expect(teacher.status).toBe(200);
  token = (await (await call('/auth/csrf')).json()).token;
  const summary = await (await call(`/students/${studentId}/summary`)).json();
  expect(summary.completedCount).toBe(3);
  expect(summary.finishedWithSkipsCount).toBe(1);
  expect(summary.endedEarlyCount).toBe(3);
  expect(summary.rewardCount).toBe(3);
  expect(summary.adultAssistance).toBe('UNKNOWN');
  const page = await (await call(`/students/${studentId}/attempts?page=99&pageSize=20`)).json();
  expect(page.total).toBe(7);
  expect(page.items).toEqual([]);
  const detail = await (await call('/attempts/' + golden.cases[0].request.attemptId)).json();
  expect(detail.items.map((item: { outcome: string }) => item.outcome)).toEqual(
    golden.cases[0].expected.itemOutcomes,
  );
});

for (const reason of ['STOPPED', 'FINISHED'])
  it(`accepts clock rollback for valid ${reason} evidence without changing receipt semantics`, async () => {
    const vector = golden.cases.find((entry) => entry.request.endReason === reason)!;
    const request = {
      ...structuredClone(vector.request),
      attemptId: crypto.randomUUID(),
      startedAt: '2026-10-27T10:00:00Z',
      endedAt: '2026-10-27T09:00:00Z',
    };
    const response = await call('/attempts/' + request.attemptId, 'PUT', request);
    expect(response.status).toBe(201);
    expect(await response.json()).toMatchObject({
      state: vector.expected.state,
      counts: vector.expected.counts,
      rewardKind: vector.expected.rewardKind,
      replayed: false,
    });
    const invalidTime = { ...request, attemptId: crypto.randomUUID(), activeMs: -1 };
    expect((await call('/attempts/' + invalidTime.attemptId, 'PUT', invalidTime)).status).toBe(422);
  });
