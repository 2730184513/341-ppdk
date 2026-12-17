import type { DTO, Item } from '../../api/types';
import { visibleChoices } from './evidence';

function fnv1a(input: string): number {
  let hash = 0x811c9dc5;
  for (let i = 0; i < input.length; i++) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 0x01000193);
  }
  return hash >>> 0;
}

/**
 * Deterministic, session-stable, non-identity display ordering for learning items.
 * Never mutates frozen bundle data or affects evidence replay by choice/card ID.
 */
export function orderedDisplayChoices(
  item: Item,
  optionCount: 2 | 3,
  seed: string,
  itemIndex: number,
  demonstrated = false,
): DTO['Choice'][] {
  if (item.type === 'SELECT_ONE') {
    const base = visibleChoices(item, optionCount);
    const n = base.length;
    if (n <= 1) return base;
    const correct = base.find((choice) => choice.id === item.correctChoiceId);
    if (!correct) return base;
    const distractors = base.filter((choice) => choice.id !== item.correctChoiceId);
    const orderedDistractors =
      distractors.length === 2 && fnv1a(`${seed}:${item.id}:d`) % 2 === 1
        ? [distractors[1], distractors[0]]
        : distractors;
    // Rotate the correct option slot deterministically across items so answers are balanced
    // across all positions in both 2-option and 3-option modes for every context/preview.
    const targetSlot = (fnv1a(seed) + itemIndex) % n;
    const result = [...orderedDistractors];
    result.splice(targetSlot, 0, correct);
    return result;
  }

  if (demonstrated) {
    return item.correctOrder.flatMap((id) => item.cards.filter((card) => card.id === id));
  }

  const byId = new Map(item.cards.map((card) => [card.id, card]));
  const correctIds = item.correctOrder;
  const n = item.cards.length;
  if (n <= 1) return item.cards;

  // For 3 cards, enumerate all permutations that differ from correctOrder and do not
  // place correctOrder[0] in slot 0, preventing left-to-right perseveration.
  const permutations: string[][] = [];
  const ids = item.cards.map((card) => card.id);
  const permute = (prefix: string[], rest: string[]) => {
    if (!rest.length) {
      const isIdentity = prefix.every((id, idx) => id === correctIds[idx]);
      if (!isIdentity && prefix[0] !== correctIds[0]) permutations.push(prefix);
      return;
    }
    for (let i = 0; i < rest.length; i++) {
      permute([...prefix, rest[i]], [...rest.slice(0, i), ...rest.slice(i + 1)]);
    }
  };
  permute([], ids);
  const chosenIds =
    permutations.length > 0
      ? permutations[(fnv1a(`${seed}:${item.id}`) + itemIndex) % permutations.length]
      : [...ids].reverse();
  return chosenIds.map((id) => byId.get(id)!).filter(Boolean);
}
