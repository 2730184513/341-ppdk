import { describe, expect, it } from 'vitest';
import content from '../../mocks/activities.json';
import type { Activity, Item } from '../../api/types';
import { orderedDisplayChoices } from './display-order';
import { visibleChoices } from './evidence';

const activities = content.activities as Activity[];
const quantity = activities.find((a) => a.id === 'quantity-one-five')!;
const sequences = activities.find((a) => a.id === 'daily-sequences')!;

describe('UX-01 deterministic non-identity display ordering', () => {
  it.each([2, 3] as const)(
    'balances quantity-one-five@1 answers across positions in %i-option mode without mutating frozen items',
    (optionCount) => {
      const seeds = [
        '00000000-0000-4000-8000-000000000001:quantity-one-five',
        '11111111-2222-4333-8444-555555555555:quantity-one-five',
        'preview:quantity-one-five:1',
      ];
      for (const seed of seeds) {
        const snapshot = JSON.stringify(quantity);
        const positions = quantity.items.map((item, idx) => {
          const shown = orderedDisplayChoices(item, optionCount, seed, idx, false);
          // Exact same visible choice set as evidence.ts optionCount rule
          const expectedIds = visibleChoices(
            item as Extract<Item, { type: 'SELECT_ONE' }>,
            optionCount,
          )
            .map((c) => c.id)
            .sort();
          expect(shown.map((c) => c.id).sort()).toEqual(expectedIds);
          // Stable across repeated renders for the same seed and item
          expect(orderedDisplayChoices(item, optionCount, seed, idx, false)).toEqual(shown);
          return shown.findIndex(
            (c) => c.id === (item as Extract<Item, { type: 'SELECT_ONE' }>).correctChoiceId,
          );
        });
        expect(new Set(positions).size).toBe(optionCount);
        expect(positions.every((p) => p === 0)).toBe(false);
        expect(JSON.stringify(quantity)).toBe(snapshot);
      }
    },
  );

  it('never starts daily-sequences@1 in correctOrder and restores correctOrder during demonstration', () => {
    const seeds = [
      '00000000-0000-4000-8000-000000000001:daily-sequences',
      '99999999-aaaa-4bbb-8ccc-dddddddddddd:daily-sequences',
      'preview:daily-sequences:1',
    ];
    for (const seed of seeds) {
      const snapshot = JSON.stringify(sequences);
      sequences.items.forEach((rawItem, idx) => {
        const item = rawItem as Extract<Item, { type: 'ORDER_STEPS' }>;
        const shown = orderedDisplayChoices(item, 3, seed, idx, false);
        const shownIds = shown.map((c) => c.id);
        expect(shownIds).not.toEqual(item.correctOrder);
        expect(shownIds[0]).not.toBe(item.correctOrder[0]);
        expect([...shownIds].sort()).toEqual([...item.correctOrder].sort());
        expect(orderedDisplayChoices(item, 3, seed, idx, false)).toEqual(shown);

        const demo = orderedDisplayChoices(item, 3, seed, idx, true);
        expect(demo.map((c) => c.id)).toEqual(item.correctOrder);
      });
      expect(JSON.stringify(sequences)).toBe(snapshot);
    }
  });
});
