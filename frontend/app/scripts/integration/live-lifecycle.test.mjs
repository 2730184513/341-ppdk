import assert from 'node:assert/strict';
import { test } from 'node:test';
import { openSession, finishSession } from './live-lifecycle.mjs';

const privateSentinel = 'FAKE_PRIVATE_DIAGNOSTIC_NOT_FOR_EVIDENCE';
function fixture(fail = {}) {
  const events = [];
  const context = {
    async newPage() {
      events.push('page');
      if (fail.page) throw new Error(privateSentinel);
      return {};
    },
    async close() {
      events.push('context.close');
      if (fail.contextClose) throw new Error(privateSentinel);
    },
  };
  const browser = {
    async newContext(options) {
      assert.equal(options.ignoreHTTPSErrors, false);
      events.push('context');
      if (fail.context) throw new Error(privateSentinel);
      return context;
    },
    async close() {
      events.push('browser.close');
      if (fail.browserClose) throw new Error(privateSentinel);
    },
  };
  return {
    events,
    browser,
    context,
    type: {
      async launch(options) {
        assert.equal(options.headless, true);
        events.push('launch');
        if (fail.launch) throw new Error(privateSentinel);
        return browser;
      },
    },
  };
}

for (const point of ['context', 'page']) {
  test(`initializer ${point} failure closes every already acquired resource`, async () => {
    const f = fixture({ [point]: true });
    let failure;
    try {
      await openSession(f.type);
    } catch (error) {
      failure = error;
    }
    assert.ok(failure);
    const expected =
      point === 'context'
        ? ['launch', 'context', 'browser.close']
        : ['launch', 'context', 'page', 'context.close', 'browser.close'];
    assert.deepEqual(f.events, expected);
    assert.equal(failure.name, 'BrowserInitializationFailure');
    assert.equal(JSON.stringify(failure.details).includes(privateSentinel), false);
    assert.equal(failure.details.cleanup.passed, true);
  });
}

for (const point of ['contextClose', 'browserClose']) {
  test(`${point} rejection still attempts both closes and publishes only a failed run`, async () => {
    const f = fixture({ [point]: true });
    const resources = await openSession(f.type);
    const result = { status: 'passed', stage: 'completed' };
    let published;
    const completed = await finishSession(resources, result, (value) => {
      published = structuredClone(value);
    });
    assert.deepEqual(f.events.slice(-2), ['context.close', 'browser.close']);
    assert.equal(completed, false);
    assert.equal(published.status, 'failed');
    assert.equal(published.stage, 'browser_cleanup');
    assert.equal(published.cleanup.passed, false);
    assert.equal(JSON.stringify(published).includes(privateSentinel), false);
  });
}

test('successful lifecycle retains strict TLS and publishes after both closes', async () => {
  const f = fixture();
  const resources = await openSession(f.type);
  const result = { status: 'passed', stage: 'completed' };
  const completed = await finishSession(resources, result, () => {
    f.events.push('published');
  });
  assert.equal(completed, true);
  assert.equal(result.status, 'passed');
  assert.deepEqual(f.events, [
    'launch',
    'context',
    'page',
    'context.close',
    'browser.close',
    'published',
  ]);
});

test('publication failure occurs after both resource close attempts', async () => {
  const f = fixture();
  const resources = await openSession(f.type);
  await assert.rejects(
    finishSession(resources, { status: 'passed' }, () => {
      throw new Error('Synthetic output failure');
    }),
  );
  assert.deepEqual(f.events.slice(-2), ['context.close', 'browser.close']);
});

test('launch failure has a sanitized failure record without invented cleanup', async () => {
  const f = fixture({ launch: true });
  let failure;
  try {
    await openSession(f.type);
  } catch (error) {
    failure = error;
  }
  assert.deepEqual(f.events, ['launch']);
  assert.equal(failure.name, 'BrowserInitializationFailure');
  assert.equal(failure.details.cleanup.context.status, 'not_created');
  assert.equal(failure.details.cleanup.browser.status, 'not_created');
  assert.equal(JSON.stringify(failure.details).includes(privateSentinel), false);
});
