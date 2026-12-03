import { useRef, useState } from 'react';
import { api } from '../api/client';
import type { Session } from '../api/types';
import { readLocal, saveLocal } from '../storage/database';

export function useSession() {
  const [session, setSession] = useState<Session>();
  const [error, setError] = useState('');
  const generation = useRef(0);
  const writes = useRef(Promise.resolve());
  async function applySession(current: Session) {
    const currentGeneration = ++generation.current;
    writes.current = writes.current
      .catch(() => undefined)
      .then(() => saveLocal('offline-session', current.mode === 'LEARNER' ? current : null));
    await writes.current;
    if (currentGeneration === generation.current) setSession(current);
  }
  async function refresh() {
    const currentGeneration = generation.current;
    setError('');
    try {
      const current = await api.session();
      if (currentGeneration !== generation.current) return;
      await applySession(current);
      return current;
    } catch (e) {
      if (!navigator.onLine) {
        try {
          const offline = await readLocal<Session>('offline-session');
          if (currentGeneration !== generation.current) return;
          if (offline?.mode === 'LEARNER' && Date.parse(offline.expiresAt) > Date.now()) {
            setSession(offline);
            return offline;
          }
        } catch {
          setError(
            'Saved learning cannot be read. Keep this browser data and ask an adult to retry.',
          );
          return;
        }
      }
      setError(e instanceof Error ? e.message : 'Unable to check the session.');
    }
  }
  return { session, error, applySession, refresh };
}
