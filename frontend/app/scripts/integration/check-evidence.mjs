// Read-only inventory checks. Passing cannot substitute for review of real UI/DB effects.
import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { parseArgs } from 'node:util';
import { fileURLToPath } from 'node:url';

class EvidenceError extends Error {}
const hash = (bytes) => createHash('sha256').update(bytes).digest('hex');
const isHash = (value) => typeof value === 'string' && /^[a-f0-9]{64}$/.test(value);
const levels = [
  'provider_verified',
  'consumer_mock_verified',
  'live_browser_verified',
  'business_effect_verified',
];
const statuses = new Set(['passed', 'failed', 'blocked', 'not_run', 'not_applicable']);
// These operations need security/resource/no-write proof, but no domain-row mutation assertion.
const noDomainMutation = new Set([
  'readCsrf',
  'readSession',
  'login',
  'logout',
  'listActivities',
  'readActivity',
]);
function requireEvidence(condition, message) {
  if (!condition) throw new EvidenceError(message);
}

function localFile(root, relative) {
  requireEvidence(
    typeof relative === 'string' &&
      (relative === 'ui-references/selected.json' ||
        /^(app|contracts|docs|verification)\//.test(relative)) &&
      !relative.includes('\\') &&
      !relative.split('/').includes('..'),
    'Evidence paths must stay inside the project artifact directories.',
  );
  const resolved = fs.realpathSync(path.resolve(root, relative));
  const outside = path.relative(root, resolved);
  requireEvidence(
    outside !== '..' && !outside.startsWith('..' + path.sep) && !path.isAbsolute(outside),
    'Resolved evidence path escapes the selected project.',
  );
  return resolved;
}

function boundReader(root) {
  const files = new Map();
  return {
    get size() {
      return files.size;
    },
    read(proof) {
      requireEvidence(proof && isHash(proof.sha256), 'Every artifact needs a SHA-256 binding.');
      const file = localFile(root, proof.path);
      if (!files.has(file)) files.set(file, fs.readFileSync(file));
      const bytes = files.get(file);
      requireEvidence(hash(bytes) === proof.sha256, 'An evidence artifact is stale or changed.');
      return bytes;
    },
  };
}

function verifyBindings(value, reader) {
  if (Array.isArray(value)) {
    for (const entry of value) verifyBindings(entry, reader);
  } else if (value && typeof value === 'object') {
    if ('path' in value && 'sha256' in value) reader.read(value);
    for (const entry of Object.values(value)) verifyBindings(entry, reader);
  }
}

function verifyConsumer(matrix, reader) {
  const source = JSON.parse(reader.read(matrix.consumerSource.receipt));
  const entries = Object.entries(source.files).sort(([a], [b]) => (a < b ? -1 : Number(a > b)));
  requireEvidence(entries.length > 0, 'The consumer source map cannot be empty.');
  const calculated = hash(JSON.stringify(Object.fromEntries(entries)));
  requireEvidence(
    calculated === source.identity && source.identity === matrix.consumerSource.identity,
    'The consumer source identity does not match its complete file map.',
  );
  for (const [file, sha256] of entries) reader.read({ path: file, sha256 });
  const build = JSON.parse(reader.read(matrix.currentConsumerBuild));
  requireEvidence(
    build.status === 'passed' && build.sourceIdentity === source.identity,
    'The local-live build is not bound to the current accepted consumer.',
  );
  const outputs = Object.entries(build.files);
  requireEvidence(outputs.length > 0, 'The current build has no artifact bindings.');
  for (const [file, sha256] of outputs) reader.read({ path: file, sha256 });
  return { sourceFiles: entries.length, buildFiles: outputs.length };
}

function declaredOperations(contract) {
  const operations = new Map();
  for (const [route, methods] of Object.entries(contract.paths)) {
    for (const [method, operation] of Object.entries(methods)) {
      if (!operation.operationId) continue;
      requireEvidence(
        !operations.has(operation.operationId),
        'The adopted contract repeats an ID.',
      );
      operations.set(operation.operationId, {
        method: method.toUpperCase(),
        path: '/api/v1' + route,
        responses: Object.keys(operation.responses).sort(),
      });
    }
  }
  return operations;
}

function verifyProviderIdentity(matrix, proof, reader) {
  requireEvidence(
    matrix.providerReceipt &&
      matrix.providerReceipt.path.startsWith('verification/') &&
      proof.providerReceiptSha256 === matrix.providerReceipt.sha256 &&
      proof.contractSha256 === matrix.contract.sha256,
    'Real proof needs the exact current provider receipt and adopted contract.',
  );
  const provider = JSON.parse(reader.read(matrix.providerReceipt));
  requireEvidence(
    provider.contractSha256 === matrix.contract.sha256 &&
      isHash(provider.jarSha256) &&
      typeof provider.sourceCommit === 'string' &&
      /^[a-f0-9]{40}$/.test(provider.sourceCommit) &&
      ['isolated-dev', 'isolated-it'].includes(provider.dbProfile) &&
      provider.tlsVerified === true,
    'The provider receipt lacks its actual source/JAR, isolated DB or verified TLS identity.',
  );
}

function verifyPassedProof(matrix, row, level, proof, reader) {
  requireEvidence(
    typeof proof.scope === 'string' && proof.scope.trim() && proof.evidence.length > 0,
    'Passed proof needs a stated scope and actual bound artifacts.',
  );
  if (level === 'consumer_mock_verified') return;
  verifyProviderIdentity(matrix, proof, reader);
  requireEvidence(
    proof.evidence.some((entry) => entry.path.startsWith('verification/')),
    'Real proof must include a bound verification artifact.',
  );
  if (level === 'live_browser_verified')
    requireEvidence(
      proof.consumerSourceIdentity === matrix.consumerSource.identity,
      'Live browser proof belongs to another consumer source.',
    );
  if (level === 'business_effect_verified')
    requireEvidence(
      typeof proof.runTag === 'string' && proof.runTag.trim() && row.requiredChecks.length > 0,
      'Business proof needs its synthetic run identity and scoped assertions.',
    );
}

function inspectLevel(matrix, row, level, reader) {
  const proof = row[level];
  requireEvidence(proof && statuses.has(proof.status), 'Missing or unknown proof status.');
  requireEvidence(Array.isArray(proof.evidence), 'Every proof level needs its evidence list.');
  for (const artifact of proof.evidence) reader.read(artifact);
  if (proof.status === 'not_applicable') {
    requireEvidence(
      level === 'business_effect_verified' &&
        noDomainMutation.has(row.operationId) &&
        typeof proof.reason === 'string' &&
        proof.reason.trim(),
      'Not-applicable cannot exempt a required provider, browser or domain business check.',
    );
  } else if (proof.status === 'passed') {
    verifyPassedProof(matrix, row, level, proof, reader);
  } else {
    requireEvidence(
      typeof proof.reason === 'string' && proof.reason.trim(),
      'Unfinished or failed proof needs an explicit reason.',
    );
    return { operationId: row.operationId, level, status: proof.status };
  }
}

function verifyOperation(row, operations) {
  const adopted = operations.get(row.operationId);
  requireEvidence(
    adopted &&
      row.method === adopted.method &&
      row.path === adopted.path &&
      JSON.stringify([...row.declaredResponseStatuses].sort()) ===
        JSON.stringify(adopted.responses),
    'Operation method, path or declared responses drifted from the adopted contract.',
  );
}

export function inspectEvidence(projectRoot, matrixOverride) {
  const root = fs.realpathSync(projectRoot);
  const reader = boundReader(root);
  const matrix =
    matrixOverride ??
    JSON.parse(fs.readFileSync(localFile(root, 'docs/integration/operation-matrix.json')));
  requireEvidence(
    matrix.schemaVersion === 1 && ['T09', 'R3-05'].includes(matrix.task),
    'Unknown evidence matrix.',
  );
  requireEvidence(
    matrix.contract.path === 'contracts/http/openapi.json',
    'Use the adopted contract rather than a replacement snapshot.',
  );
  const contract = JSON.parse(reader.read(matrix.contract));
  const operations = declaredOperations(contract);
  const ids = matrix.operations.map((row) => row.operationId);
  requireEvidence(
    operations.size === 23 && ids.length === 23 && new Set(ids).size === 23,
    'Expected the exact 23 unique adopted operations.',
  );
  verifyBindings(matrix, reader);
  const consumer = verifyConsumer(matrix, reader);
  const pending = [];
  for (const row of matrix.operations) {
    verifyOperation(row, operations);
    for (const level of levels) {
      const missing = inspectLevel(matrix, row, level, reader);
      if (missing) pending.push(missing);
    }
  }
  return {
    status: pending.length ? 'pending' : 'ready_for_owner_review',
    scope: 'Read-only inventory integrity; does not establish real UI/DB behavior or accept T09.',
    operations: ids.length,
    boundFiles: reader.size,
    ...consumer,
    pending,
  };
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    const { values } = parseArgs({ options: { project: { type: 'string' } }, strict: true });
    const result = inspectEvidence(
      values.project ?? fileURLToPath(new URL('../../..', import.meta.url)),
    );
    console.log(JSON.stringify(result, null, 2));
    process.exitCode = result.status === 'pending' ? 2 : 0;
  } catch (error) {
    console.error(
      JSON.stringify({
        status: 'invalid',
        reason:
          error instanceof EvidenceError
            ? error.message
            : 'A required project artifact is missing, unreadable or malformed.',
      }),
    );
    process.exitCode = 1;
  }
}
