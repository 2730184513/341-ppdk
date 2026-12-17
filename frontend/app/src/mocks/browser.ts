import { setupWorker } from 'msw/browser';
import { createHandlers } from './handlers';
import {
  clearAllOperationFaults,
  clearOperationFault,
  setOperationFault,
  setScenario,
} from './scenarios';
import {
  allLocal,
  deviceId,
  readLocal,
  saveDraft,
  saveLocal,
  type LocalContext,
  type QueueEntry,
} from '../storage/database';
import { createDraft, freezeDraft } from '../features/learning/draft';

type DemoQueueState = 'pending' | 'needs_auth' | 'conflict' | 'invalid';

const storageRestorers = new Map<string, () => void>();

function installStoragePutFailure(kind: 'probe' | 'draft:'): string {
  const token = crypto.randomUUID();
  const original = IDBObjectStore.prototype.put;
  IDBObjectStore.prototype.put = function (value: { key: string }, key?: IDBValidKey) {
    if (
      typeof value?.key === 'string' &&
      (kind === 'probe' ? value.key === 'probe' : value.key.startsWith('draft:'))
    ) {
      IDBObjectStore.prototype.put = original;
      throw new DOMException('Injected storage failure', 'QuotaExceededError');
    }
    return key === undefined ? original.call(this, value) : original.call(this, value, key);
  };
  storageRestorers.set(token, () => {
    IDBObjectStore.prototype.put = original;
  });
  return token;
}

function restoreStorageFault(token: string) {
  storageRestorers.get(token)?.();
  storageRestorers.delete(token);
}

function restoreStorageFaults() {
  for (const restore of [...storageRestorers.values()].reverse()) restore();
  storageRestorers.clear();
}

async function seedSyncQueueStates(states: readonly DemoQueueState[]): Promise<number> {
  const [local] = await allLocal<LocalContext>('context:');
  if (!local) throw new Error('No local learning context available for sync fixture.');
  const activity = local.bundle.activities[0];
  for (const state of states) {
    let draft = createDraft(local.bundle, activity, await deviceId());
    draft = freezeDraft(draft, activity, local.bundle.settings, 'STOPPED');
    await saveDraft(draft, local);
    const row = await readLocal<QueueEntry>('queue:' + draft.envelope.attemptId);
    if (!row) throw new Error('Saved sync fixture queue row is unavailable.');
    await saveLocal('queue:' + row.envelope.attemptId, {
      ...row,
      state,
      retryAt: Number.MAX_SAFE_INTEGER,
      error: 'Demonstration fixture: ' + state,
    });
  }
  return states.length;
}

async function readQueueConfirmation(attemptId: string): Promise<boolean> {
  const row = await readLocal<QueueEntry>('queue:' + attemptId);
  return Boolean(
    row?.state === 'synced' &&
    row.receipt?.attemptId === attemptId &&
    row.receipt?.contextId === row.envelope.contextId &&
    row.receipt?.studentId === row.studentId,
  );
}

function resetFaults() {
  restoreStorageFaults();
  clearAllOperationFaults();
  setScenario('normal');
}

export const worker = setupWorker(...createHandlers(window.location.origin));
export async function startMocks() {
  await worker.start({
    serviceWorker: { url: '/ppdk-worker.js' },
    onUnhandledRequest(request, print) {
      if (new URL(request.url).pathname.startsWith('/api/')) print.error();
    },
  });
  Object.assign(window, {
    __PPDK_MOCK__: {
      setScenario,
      setOperationFault,
      clearOperationFault,
      clearAllOperationFaults,
      resetFaults,
      installStoragePutFailure,
      restoreStorageFault,
      restoreStorageFaults,
      seedSyncQueueStates,
      readQueueConfirmation,
    },
  });
}
