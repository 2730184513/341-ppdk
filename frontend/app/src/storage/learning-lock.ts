import { realmName } from './realm';
type Owner = string | symbol;
let lease: { contextId: string; owner: Owner; release: () => void } | undefined;
let pending:
  { contextId: string; owner: Owner; promise: Promise<void>; active: boolean } | undefined;
export async function acquireLearningLock(contextId: string, owner: Owner = 'learning') {
  if (!navigator.locks) throw new Error('This browser does not support the learning lock.');
  if (lease?.contextId === contextId) {
    lease.owner = owner;
    return;
  }
  if (pending?.contextId === contextId && pending.active) {
    pending.owner = owner;
    return pending.promise;
  }
  if (lease || pending) throw new Error('Another arrangement is already open in this tab.');
  const acquisition = { contextId, owner, promise: Promise.resolve(), active: true };
  acquisition.promise = new Promise<void>((resolve, reject) => {
    void navigator.locks
      .request(realmName('ppdk.learning-device'), { ifAvailable: true }, async (lock) => {
        if (!lock) {
          reject(new Error('Learning is open in another tab. Return to that tab, then retry.'));
          return;
        }
        if (!acquisition.active) {
          reject(new Error('The preparation has closed. Retry from the current view.'));
          return;
        }
        await new Promise<void>((release) => {
          lease = { contextId, owner: acquisition.owner, release };
          resolve();
        });
      })
      .catch(reject);
  });
  pending = acquisition;
  try {
    await acquisition.promise;
  } finally {
    if (pending === acquisition) pending = undefined;
  }
}
export function releaseLearningLock(owner?: Owner) {
  if (pending && (owner === undefined || pending.owner === owner)) pending.active = false;
  if (owner !== undefined && lease?.owner !== owner) return;
  lease?.release();
  lease = undefined;
}
addEventListener('pagehide', () => releaseLearningLock());
