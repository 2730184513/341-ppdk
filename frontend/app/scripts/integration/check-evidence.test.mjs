import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';
import { inspectEvidence } from './check-evidence.mjs';

// An isolated tools worktree may read the integrated project's evidence. Neither
// these tests nor the checker writes there or connects to its backend.
const project =
  process.env.PPDK_EVIDENCE_PROJECT_ROOT ?? fileURLToPath(new URL('../../..', import.meta.url));
const current = JSON.parse(
  fs.readFileSync(path.join(project, 'docs/integration/operation-matrix.json'), 'utf8'),
);
const candidate = () => structuredClone(current);

test('current inventory is hash checked without promoting unfinished real proof', () => {
  const result = inspectEvidence(project);
  const unfinished = current.operations.flatMap((row) =>
    [
      'provider_verified',
      'consumer_mock_verified',
      'live_browser_verified',
      'business_effect_verified',
    ]
      .filter((level) => ['not_run', 'failed', 'blocked'].includes(row[level].status))
      .map((level) => ({ operationId: row.operationId, level, status: row[level].status })),
  );
  assert.deepEqual(result.pending, unfinished);
  assert.equal(result.status, unfinished.length ? 'pending' : 'ready_for_owner_review');
  assert.ok(result.boundFiles > 0 && result.sourceFiles > 0 && result.buildFiles > 0);
});

test('missing or duplicate adopted operations cannot hide an unverified endpoint', () => {
  const missing = candidate();
  missing.operations.pop();
  assert.throws(() => inspectEvidence(project, missing), /23 unique/);
  const duplicate = candidate();
  duplicate.operations[1] = structuredClone(duplicate.operations[0]);
  assert.throws(() => inspectEvidence(project, duplicate), /23 unique/);
});

test('method, path and declared status drift are rejected against the actual adopted contract', () => {
  for (const change of [
    (row) => (row.method = 'DELETE'),
    (row) => (row.path = '/api/v1/invented-operation'),
    (row) => row.declaredResponseStatuses.push('599'),
  ]) {
    const matrix = candidate();
    change(matrix.operations[0]);
    assert.throws(() => inspectEvidence(project, matrix), /drifted/);
  }
});

test('an existing artifact with a changed binding and a stale consumer identity are rejected', () => {
  const artifact = candidate();
  artifact.contract.sha256 = '0'.repeat(64);
  assert.throws(() => inspectEvidence(project, artifact), /stale or changed/);
  const source = candidate();
  source.consumerSource.identity = '0'.repeat(64);
  assert.throws(() => inspectEvidence(project, source), /source identity/);
});

test('Mock success cannot be relabelled as current real provider proof', () => {
  const matrix = candidate();
  matrix.operations[0].provider_verified = {
    ...structuredClone(matrix.operations[0].consumer_mock_verified),
    scope: 'Claimed provider pass backed only by a Mock fixture.',
  };
  assert.throws(() => inspectEvidence(project, matrix), /exact current provider receipt/);
});

test('not-applicable cannot bypass provider/browser checks or required attempt persistence', () => {
  for (const level of ['provider_verified', 'live_browser_verified']) {
    const matrix = candidate();
    matrix.operations[0][level] = { status: 'not_applicable', reason: 'Probe', evidence: [] };
    assert.throws(() => inspectEvidence(project, matrix), /cannot exempt/);
  }
  const matrix = candidate();
  matrix.operations.find((row) => row.operationId === 'putAttempt').business_effect_verified = {
    status: 'not_applicable',
    reason: 'Probe',
    evidence: [],
  };
  assert.throws(() => inspectEvidence(project, matrix), /cannot exempt/);
});

test('a passed flag needs actual bound artifacts rather than an empty or malformed list', () => {
  for (const evidence of [[], [{}]]) {
    const matrix = candidate();
    matrix.operations[0].consumer_mock_verified.evidence = evidence;
    assert.throws(() => inspectEvidence(project, matrix), /actual bound artifacts|SHA-256/);
  }
});

test('unknown proof states and unresolved states without reasons are rejected', () => {
  for (const proof of [
    { status: 'green', evidence: [] },
    { status: 'not_run', evidence: [] },
  ]) {
    const matrix = candidate();
    matrix.operations[0].provider_verified = proof;
    assert.throws(() => inspectEvidence(project, matrix), /unknown proof status|explicit reason/);
  }
});

test('an escaping artifact reference is rejected before reading outside the project', () => {
  const matrix = candidate();
  matrix.operations[0].consumer_mock_verified.evidence[0].path = 'app/../../private-input.json';
  assert.throws(() => inspectEvidence(project, matrix), /stay inside/);
});

test('CLI exit status distinguishes pending evidence from inventory readiness', () => {
  const execution = spawnSync(
    process.execPath,
    [fileURLToPath(new URL('./check-evidence.mjs', import.meta.url)), '--project', project],
    { encoding: 'utf8', windowsHide: true, timeout: 15000 },
  );
  const result = JSON.parse(execution.stdout);
  assert.equal(execution.status, result.status === 'pending' ? 2 : 0);
  assert.equal(execution.stderr, '');
});
