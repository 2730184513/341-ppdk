import fs from 'node:fs';
import path from 'node:path';
import { chromium } from 'playwright';
import AxeBuilder from '@axe-core/playwright';
import {
  evidenceHashes,
  referenceProvenance,
  verificationFolder,
  workspaceRelative,
} from './verification-output.mjs';

const origin = `http://127.0.0.1:${process.env.PPDK_STORYBOOK_PORT ?? 6006}`;
const index = await (await fetch(origin + '/index.json')).json();
const stories = Object.values(index.entries).filter(
  (entry) => entry.type === 'story' && entry.title === 'PPDK/Components',
);
const requiredFamilies = [
  'Cmp01TeacherShell',
  'Cmp02IdentityHeader',
  'Cmp03HandoffStepper',
  'Cmp04ReadinessChecklist',
  'Cmp05FrozenActivities',
  'Cmp06FrozenSettings',
  'Cmp07ActionBar',
  'Cmp08LearnerFrame',
  'Cmp09ChoiceGrid',
  'Cmp10FeedbackAndSaving',
  'Cmp11PauseStopGate',
  'Cmp12ReportFilter',
  'Cmp13ReportMetrics',
  'Cmp14AttemptList',
  'Cmp15OverlayContainers',
  'Cmp16DeviceSync',
];
const familyByStoryId = new Map();
for (const [index, exportName] of requiredFamilies.entries()) {
  const matches = stories.filter((entry) => entry.exportName === exportName);
  if (matches.length !== 1)
    throw new Error(`Expected one story for ${exportName}, found ${matches.length}.`);
  familyByStoryId.set(matches[0].id, `UI-${201 + index}-DEFAULT-BOARD`);
}
const folder = verificationFolder('components');
console.log(`Component evidence output: ${folder}`);
const browser = await chromium.launch();
const results = [];
try {
  for (const viewport of [
    { width: 1440, height: 900 },
    { width: 390, height: 844 },
  ]) {
    const context = await browser.newContext({
      viewport,
      locale: 'en',
      timezoneId: 'Asia/Kuala_Lumpur',
      reducedMotion: 'reduce',
    });
    const page = await context.newPage();
    for (const story of stories) {
      const errors = [];
      const collectError = (error) => errors.push(error.message);
      page.on('pageerror', collectError);
      await page.goto(`${origin}/iframe.html?id=${encodeURIComponent(story.id)}&viewMode=story`);
      await page.locator('main').first().waitFor();
      await page.evaluate(() => document.fonts.ready);
      if (await page.locator('.choice-card img').count())
        await page.waitForFunction(() =>
          [...document.querySelectorAll('.choice-card img')].every((img) => img.naturalWidth > 0),
        );
      const accessibility = await new AxeBuilder({ page }).analyze();
      const serious = accessibility.violations.filter((violation) =>
        ['critical', 'serious'].includes(violation.impact),
      );
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth > innerWidth);
      const screenshot = `${story.id}-${viewport.width}.png`;
      await page.screenshot({
        path: path.join(folder, screenshot),
        fullPage: true,
        animations: 'disabled',
      });
      results.push({
        id: story.id,
        referenceId: familyByStoryId.get(story.id) ?? null,
        reference: familyByStoryId.has(story.id)
          ? referenceProvenance(familyByStoryId.get(story.id))
          : null,
        hashes: evidenceHashes('app/scripts/check-storybook.mjs'),
        viewport,
        browser: browser.version(),
        locale: 'en',
        timezone: 'Asia/Kuala_Lumpur',
        deviceScale: 1,
        touch: false,
        reducedMotion: 'reduce',
        clock: new Date().toISOString(),
        animation: 'disabled for screenshot',
        errors,
        serious: serious.map((violation) => ({
          id: violation.id,
          nodes: violation.nodes.map((node) => node.target),
        })),
        overflow,
        screenshot: workspaceRelative(path.join(folder, screenshot)),
      });
      page.off('pageerror', collectError);
      console.log(
        `${story.id} ${viewport.width}: ${errors.length || serious.length || overflow ? 'FAILED' : 'passed'}`,
      );
    }
    await context.close();
  }
} finally {
  await browser.close();
  fs.writeFileSync(path.join(folder, 'checks.json'), JSON.stringify(results, null, 2) + '\n');
}
if (results.some((result) => result.errors.length || result.serious.length || result.overflow))
  throw new Error(`Component browser checks failed; inspect ${path.join(folder, 'checks.json')}.`);
console.log(
  `${results.length} component viewport checks passed. Screenshots await individual visual review.`,
);
