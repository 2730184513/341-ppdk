import { createHash, randomUUID } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const workspace = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const requestedRun = process.env.PPDK_VERIFICATION_RUN;
if (requestedRun && !/^[A-Za-z0-9][A-Za-z0-9_-]{0,79}$/.test(requestedRun)) {
  throw new Error(
    'PPDK_VERIFICATION_RUN must contain only letters, digits, underscores or hyphens.',
  );
}
const run = requestedRun ?? `run-${new Date().toISOString().replace(/[:.]/g, '-')}-${randomUUID()}`;
const invocation = randomUUID();

export function verificationFolder(suite, project = 'default', attempt = 0) {
  if (
    !/^[A-Za-z0-9][A-Za-z0-9_-]*$/.test(suite) ||
    !/^[A-Za-z0-9][A-Za-z0-9_-]*$/.test(project) ||
    !Number.isSafeInteger(attempt) ||
    attempt < 0
  ) {
    throw new Error('Invalid verification output path component.');
  }
  const folder = path.join(
    workspace,
    'verification',
    'refactor-execution',
    run,
    suite,
    project,
    `attempt-${attempt}`,
    invocation,
  );
  fs.mkdirSync(folder, { recursive: true });
  return folder;
}

export function workspaceRelative(file) {
  return path.relative(workspace, file).split(path.sep).join('/');
}

export function evidenceHashes(testPath) {
  const files = [testPath, 'app/package-lock.json', 'app/src/mocks/seed.generated.json'];
  return Object.fromEntries(
    files.map((file) => [
      file,
      createHash('sha256')
        .update(fs.readFileSync(path.join(workspace, file)))
        .digest('hex'),
    ]),
  );
}

export function referenceProvenance(id) {
  const manifest = JSON.parse(
    fs.readFileSync(path.join(workspace, 'docs/visual-tasks.json'), 'utf8'),
  );
  const matches = manifest.tasks.filter((task) => task.id === id);
  if (matches.length === 0) return null;
  if (matches.length !== 1) throw new Error(`Duplicate reference ID ${id}`);
  const task = matches[0];
  const implementation =
    manifest.refactorExecution?.implementationOwners?.[id] ?? task.implementation;
  const hash = (relative) => {
    const target = path.resolve(workspace, relative);
    if (!target.startsWith(workspace + path.sep))
      throw new Error('Reference path escapes workspace');
    return fs.existsSync(target)
      ? createHash('sha256').update(fs.readFileSync(target)).digest('hex')
      : null;
  };
  return {
    id,
    reference: task.reference,
    referenceSha256: hash(task.reference),
    source: implementation,
    sourceSha256: hash(implementation),
    manifest: 'docs/visual-tasks.json',
    manifestSha256: hash('docs/visual-tasks.json'),
  };
}
