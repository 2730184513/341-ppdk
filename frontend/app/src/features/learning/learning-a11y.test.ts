import { createElement } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it, vi } from 'vitest';
import { Notice } from '../../components/primitives/Notice';
import { ActivityRow } from '../shared/ActivityPresentation';
import { LearningStage, LearningSupports } from './LearningStage';
import { learnerCopy } from './learner-copy';
import content from '../../mocks/activities.json';
import type { Activity } from '../../api/types';

const activities = content.activities as Activity[];

describe('UX-04, UX-11, UX-12 accessible markup verification', () => {
  it('Notice renders role according to explicit live prop and danger default', () => {
    expect(
      renderToStaticMarkup(createElement(Notice, { title: 'Saved', tone: 'info' })),
    ).not.toContain('role=');
    expect(
      renderToStaticMarkup(createElement(Notice, { title: 'Failed', tone: 'danger' })),
    ).toContain('role="alert"');
    expect(
      renderToStaticMarkup(
        createElement(Notice, { title: 'Conflict', tone: 'warning', live: 'alert' }),
      ),
    ).toContain('role="alert"');
    expect(
      renderToStaticMarkup(
        createElement(Notice, { title: 'Loaded', tone: 'info', live: 'status' }),
      ),
    ).toContain('role="status"');
    expect(
      renderToStaticMarkup(createElement(Notice, { title: 'Quiet', tone: 'danger', live: 'none' })),
    ).not.toContain('role=');
  });

  it('LearningStage mounts persistent polite live region with incrementing feedbackSeq and Malay copy', () => {
    const msActivity = activities.find((a) => a.id === 'asas-komunikasi-ms')!;
    const ms = learnerCopy('ms');

    const wrongOnce = renderToStaticMarkup(
      createElement(LearningStage, {
        item: msActivity.items[0],
        optionCount: 3,
        order: [],
        hinted: false,
        demonstrated: false,
        terminal: false,
        feedback: ms.attempt.tryAgain,
        feedbackSeq: 1,
        copy: ms.stage,
        onChoose: vi.fn(),
        onUndo: vi.fn(),
        onCheck: vi.fn(),
        onExampleDone: vi.fn(),
      }),
    );
    expect(wrongOnce).toContain('role="status"');
    expect(wrongOnce).toContain('aria-live="polite"');
    expect(wrongOnce).toContain('aria-atomic="true"');
    expect(wrongOnce).toContain('data-feedback-seq="1"');
    expect(wrongOnce).toContain('Cuba lagi');

    const wrongTwice = renderToStaticMarkup(
      createElement(LearningStage, {
        item: msActivity.items[0],
        optionCount: 3,
        order: [],
        hinted: false,
        demonstrated: false,
        terminal: false,
        feedback: ms.attempt.tryAgain,
        feedbackSeq: 2,
        copy: ms.stage,
        onChoose: vi.fn(),
        onUndo: vi.fn(),
        onCheck: vi.fn(),
        onExampleDone: vi.fn(),
      }),
    );
    expect(wrongTwice).toContain('data-feedback-seq="2"');
    expect(wrongTwice).toContain('Cuba lagi');

    const correctHtml = renderToStaticMarkup(
      createElement(LearningStage, {
        item: msActivity.items[0],
        optionCount: 3,
        selected:
          msActivity.items[0].type === 'SELECT_ONE'
            ? msActivity.items[0].correctChoiceId
            : undefined,
        order: [],
        hinted: false,
        demonstrated: false,
        terminal: true,
        feedback: ms.stage.correct,
        feedbackSeq: 3,
        copy: ms.stage,
        onChoose: vi.fn(),
        onUndo: vi.fn(),
        onCheck: vi.fn(),
        onExampleDone: vi.fn(),
      }),
    );
    expect(correctHtml).toContain('Betul!');
    expect(correctHtml).toContain('resolved');
    expect(correctHtml).not.toContain('Well done!');

    const supportsHtml = renderToStaticMarkup(
      createElement(LearningSupports, {
        sound: true,
        helpUsed: false,
        copy: ms.supports,
        onReplay: vi.fn(),
        onHelp: vi.fn(),
        onBreak: vi.fn(),
      }),
    );
    expect(supportsHtml).toContain('Minta bantuan');
    expect(supportsHtml).toContain('Ulang');
    expect(supportsHtml).toContain('Rehat');
  });

  it('ActivityRow renders EN and BM language badges accurately across all 6 packs', () => {
    expect(activities).toHaveLength(6);
    const enHtml = renderToStaticMarkup(createElement(ActivityRow, { activity: activities[0] }));
    expect(enHtml).toContain('>EN<');
    expect(enHtml).toContain('English');

    const bmActivity = activities.find((a) => a.locale === 'ms')!;
    const bmHtml = renderToStaticMarkup(createElement(ActivityRow, { activity: bmActivity }));
    expect(bmHtml).toContain('>BM<');
    expect(bmHtml).toContain('Bahasa Melayu');
  });
});
