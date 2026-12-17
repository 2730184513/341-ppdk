import { describe, expect, it } from 'vitest';
import { handoffView } from './handoffView';
describe('handoff notice', () => {
  const input = {
    checks: [],
    unknown: true,
    reviewRequired: false,
    busy: false,
    phase: 'activate' as const,
    soundChecked: false,
    error: 'Unconfirmed',
  };
  it('distinguishes an idle unconfirmed result from an active check', () => {
    expect(handoffView(input).errorTitle).toBe('Session start unconfirmed');
    expect(handoffView({ ...input, busy: true }).errorTitle).toBe('Checking session');
    expect(handoffView({ ...input, unknown: false }).errorTitle).toBe('Not ready yet');
  });
});
