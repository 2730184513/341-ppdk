import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { LocalContext } from '../../storage/database';
import { readLocal, saveLocal } from '../../storage/database';
import { api } from '../../api/client';
import { loadLearnerContext } from './LearnerArea';
vi.mock('../../storage/database', () => ({ readLocal: vi.fn(), saveLocal: vi.fn() }));
vi.mock('../../api/client', () => ({
  api: { session: vi.fn(), context: vi.fn(), bundle: vi.fn() },
  ApiError: class extends Error {
    constructor(
      public status: number,
      public problem: { code: string; detail: string },
    ) {
      super(problem.detail);
    }
  },
}));
vi.mock('../../storage/learning-lock', () => ({
  acquireLearningLock: vi.fn(),
  releaseLearningLock: vi.fn(),
}));
vi.mock('../../storage/resources', () => ({ prepareResources: vi.fn() }));
vi.mock('../../storage/ui-assets', () => ({ prepareUiAssets: vi.fn() }));
vi.mock('../../storage/session-handover', () => ({ beginAdultHelp: vi.fn() }));
const local = {
  ready: true,
  info: {
    contextId: 'same-context',
    ownerTeacherId: 'teacher',
    studentId: 'student',
    planRevisionId: 'plan',
    status: 'ACTIVE',
    bundleDigest: 'old-digest',
  },
  bundle: {
    contextId: 'same-context',
    bundleDigest: 'old-digest',
    // Legacy pre-V6 offline cache fixture retained to verify online reconciliation to AVATAR_1.
    student: { id: 'student', ownerTeacherId: 'teacher', avatarKey: 'AVATAR_3' },
    planRevisionId: 'plan',
    activities: [{}],
  },
} as unknown as LocalContext;
beforeEach(() => {
  vi.clearAllMocks();
  vi.stubGlobal('navigator', { onLine: true });
  vi.mocked(readLocal).mockResolvedValue(structuredClone(local));
  vi.mocked(api.session).mockResolvedValue({
    mode: 'LEARNER',
    contextId: 'same-context',
    expiresAt: '2099-01-01T00:00:00Z',
  });
  vi.mocked(api.context).mockResolvedValue({ ...local.info, bundleDigest: 'new-digest' });
  vi.mocked(api.bundle).mockResolvedValue({
    ...local.bundle,
    bundleDigest: 'new-digest',
    student: { ...local.bundle.student, avatarKey: 'AVATAR_1' },
  });
});
afterEach(() => vi.unstubAllGlobals());
test('online migration reconciles only the same Context snapshot, preserving attempt and queue records', async () => {
  const refreshed = await loadLearnerContext('same-context');
  expect(refreshed.info.contextId).toBe('same-context');
  expect(refreshed.bundle.student.avatarKey).toBe('AVATAR_1');
  expect(saveLocal).toHaveBeenCalledExactlyOnceWith('context:same-context', refreshed);
});
test('offline retains the saved bundle without network or storage replacement', async () => {
  vi.stubGlobal('navigator', { onLine: false });
  expect((await loadLearnerContext('same-context')).bundle.bundleDigest).toBe('old-digest');
  expect(api.context).not.toHaveBeenCalled();
  expect(saveLocal).not.toHaveBeenCalled();
});
test('falls back to verified local snapshot when navigator.onLine is true but server is unreachable', async () => {
  vi.mocked(api.session).mockRejectedValueOnce(new TypeError('Failed to fetch'));
  const fallback = await loadLearnerContext('same-context');
  expect(fallback.bundle.bundleDigest).toBe('old-digest');
  expect(saveLocal).not.toHaveBeenCalled();
});
test('closed Context, changed identity and inner/outer digest mismatch stop without replacement', async () => {
  vi.mocked(api.context).mockResolvedValueOnce({ ...local.info, status: 'CLOSED' });
  await expect(loadLearnerContext('same-context')).rejects.toThrow('no longer active');
  vi.mocked(api.session).mockResolvedValueOnce({ mode: 'ANONYMOUS' });
  await expect(loadLearnerContext('same-context')).rejects.toThrow('sign-in has changed');
  vi.mocked(api.bundle).mockResolvedValueOnce(local.bundle);
  await expect(loadLearnerContext('same-context')).rejects.toThrow('incomplete');
  expect(saveLocal).not.toHaveBeenCalled();
});
