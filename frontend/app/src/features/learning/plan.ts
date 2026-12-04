import type { Bundle } from '../../api/types';
import type { Draft } from './draft';

/** A terminal attempt consumes its frozen slot, regardless of its result. */
export function orderedPlan(bundle: Bundle, drafts: Draft[]) {
  const matching = drafts.filter((draft) => draft.envelope.contextId === bundle.contextId);
  const active = matching.find((draft) => !draft.terminal);
  const consumed = new Set(
    matching.filter((draft) => draft.terminal).map((draft) => draft.envelope.activityId),
  );
  const next = bundle.activities.find((activity) => !consumed.has(activity.id));
  return { active, consumed, next };
}
