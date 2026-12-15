export const queueStates = [
  'pending',
  'sending',
  'synced',
  'needs_auth',
  'conflict',
  'invalid',
] as const;
export type QueueCounts = Record<(typeof queueStates)[number], number>;
export function DeviceSyncStatus({ counts }: { counts: QueueCounts }) {
  const unconfirmed =
    counts.pending + counts.sending + counts.needs_auth + counts.conflict + counts.invalid;
  const attention = counts.needs_auth + counts.conflict + counts.invalid;
  return (
    <div className={`sync-summary${attention ? ' sync-summary--attention' : ''}`}>
      <p role="status">
        {unconfirmed
          ? `Unconfirmed: ${unconfirmed} · Needs attention: ${attention}`
          : 'Saved work is up to date'}
      </p>
      <p className="muted">
        {unconfirmed ? 'Needs attention is part of the unconfirmed total. ' : ''}Only this browser,
        for this teacher.
      </p>
    </div>
  );
}
