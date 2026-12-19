// Production-build lab audit, separate from the course's 100ms interaction experiment.
import fs from 'node:fs';
import path from 'node:path';
import net from 'node:net';
import { spawn } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
import { chromium } from '@playwright/test';
import lighthouse from 'lighthouse';
import desktop from 'lighthouse/core/config/desktop-config.js';
import { expect } from '@playwright/test';
import { prepareHandoff, finishWithTeacher } from '../tests/helpers.ts';
// Lighthouse owns this locked adapter. Its public page argument keeps the audit
// on our verified tab, rather than measuring a second tab's learning-lock gate.
const puppeteer = createRequire(import.meta.resolve('lighthouse'))('puppeteer-core');
const freePort = () =>
  new Promise((resolve, reject) => {
    const s = net.createServer();
    s.on('error', reject);
    s.listen(0, '127.0.0.1', () => {
      const p = s.address().port;
      s.close(() => resolve(p));
    });
  });
const output = path.resolve(
  '../verification/performance',
  new Date().toISOString().replace(/[:.]/g, '-'),
);
fs.mkdirSync(output, { recursive: true });
console.log(`Audit output: ${output}`);
const port = await freePort();
const base = `http://127.0.0.1:${port}`;
const server = spawn(
  process.execPath,
  [
    'node_modules/vite/bin/vite.js',
    'preview',
    '--host',
    '127.0.0.1',
    '--port',
    String(port),
    '--strictPort',
  ],
  { stdio: 'inherit' },
);
let context;
const diagnostics = [];
async function auditSurface(audited, url, kind) {
  await expect(audited).toHaveURL(url);
  const heading = {
    login: 'Teacher sign in',
    handoff: 'Prepare learning',
    learner: 'Take a little break',
    report: 'Progress',
  }[kind];
  await expect(audited.getByRole('heading', { name: heading, exact: true })).toBeVisible();
  if (kind === 'learner')
    await expect(
      audited.getByRole('button', { name: 'Continue learning', exact: true }),
    ).toBeVisible();
  await expect
    .poll(() =>
      audited.evaluate(
        () =>
          [...document.images].filter((img) => {
            const rect = img.getBoundingClientRect();
            return (
              rect.width > 0 &&
              rect.height > 0 &&
              rect.top < innerHeight &&
              rect.bottom > 0 &&
              (!img.complete || img.naturalWidth === 0)
            );
          }).length,
      ),
    )
    .toBe(0);
  return { expectedHeading: heading, intendedSurfaceVisible: true, visibleImageFailures: 0 };
}
async function auditOwnedPage(page, url, flags, config) {
  const browser = await puppeteer.connect({
    browserURL: `http://127.0.0.1:${flags.port}`,
    defaultViewport: null,
  });
  try {
    const candidates = (await browser.pages()).filter(
      (candidate) => candidate.url() === page.url(),
    );
    if (candidates.length !== 1) throw Error('The seeded audit target is ambiguous.');
    return await lighthouse(url, flags, config, candidates[0]);
  } finally {
    await browser.disconnect();
  }
}
try {
  let ready = false;
  for (let i = 0; i < 100; i++) {
    try {
      if ((await fetch(base)).ok) {
        ready = true;
        break;
      }
    } catch {}
    await new Promise((r) => setTimeout(r, 100));
  }
  if (!ready) throw Error('Production preview did not start. Run npm run build first.');
  let route = process.argv.find((x) => x.startsWith('--route='))?.slice(8) ?? '/login';
  const kind = process.argv.find((x) => x.startsWith('--kind='))?.slice(7) ?? 'login';
  if (!['login', 'handoff', 'learner', 'report'].includes(kind)) throw Error('Unknown audit kind');
  if (!route.startsWith('/') || route.startsWith('//'))
    throw Error('Route must be a local app path');
  const summaries = [];
  for (const mode of ['desktop', 'mobile']) {
    const scores = [];
    for (let run = 1; run <= 3; run++) {
      const debugPort = await freePort();
      const profile = path.resolve('../.cache/lighthouse', randomUUID());
      context = await chromium.launchPersistentContext(profile, {
        headless: true,
        baseURL: base,
        args: [`--remote-debugging-port=${debugPort}`],
      });
      const page = context.pages()[0] ?? (await context.newPage());
      let stage = 'seeding';
      context.on('requestfailed', (request) =>
        diagnostics.push({
          mode,
          run,
          stage,
          type: 'request-failed',
          url: request.url(),
          resourceType: request.resourceType(),
          error: request.failure()?.errorText,
        }),
      );
      page.on('pageerror', (error) =>
        diagnostics.push({ mode, run, stage, type: 'page-error', message: error.message }),
      );
      context.on('page', (target) =>
        target.on('pageerror', (error) =>
          diagnostics.push({ mode, run, stage, type: 'page-error', message: error.message }),
        ),
      );
      context.on('response', (response) => {
        if (response.status() >= 400)
          diagnostics.push({
            mode,
            run,
            stage,
            type: 'http-error',
            url: response.url(),
            status: response.status(),
            contentType: response.headers()['content-type'],
          });
      });
      if (kind !== 'login') {
        // Seed via actual application controls. No authentication bypass or anonymous redirect.
        await prepareHandoff(page);
        const studentId = new URL(page.url()).pathname.split('/').at(-2);
        if (kind === 'learner' || kind === 'report') {
          await page.getByRole('button', { name: 'Start learning', exact: true }).click();
          await page.getByRole('button', { name: 'Start activity', exact: true }).click();
          await expect(page.getByText('Saved on this device', { exact: true })).toBeVisible();
        }
        if (kind === 'report') {
          for (let item = 0; item < 5; item++) {
            await page.getByRole('button', { name: 'Skip this question', exact: true }).click();
          }
          await expect(page.getByRole('heading', { name: 'Finished with skips' })).toBeVisible();
          await finishWithTeacher(page);
          await page.goto(`/teacher/students/${studentId}/progress?range=all`);
          await expect(page.getByRole('button', { name: /^Quick view\b/ })).toBeVisible();
        }
        route = new URL(page.url()).pathname + new URL(page.url()).search;
      }
      if (kind === 'learner') {
        await page.getByRole('button', { name: 'Break', exact: true }).click();
        await expect(
          page.getByRole('heading', { name: 'Take a little break', exact: true }),
        ).toBeVisible();
        // Commit a safe pause, then unload the seed document so its Web Lock is
        // released before the measured navigation restores the same attempt.
        await page.goto('about:blank');
      }
      stage = 'audit';
      const result = await auditOwnedPage(
        page,
        base + route,
        {
          port: debugPort,
          output: 'json',
          onlyCategories: ['performance', 'accessibility'],
          logLevel: 'error',
          disableStorageReset: kind !== 'login',
        },
        mode === 'desktop' ? desktop : undefined,
      );
      if (!result) throw Error('No Lighthouse result');
      fs.writeFileSync(path.join(output, `${mode}-${run}.json`), result.report);
      const lhr = result.lhr;
      diagnostics.push({
        mode,
        run,
        stage,
        type: 'navigation-result',
        finalUrl: lhr.finalDisplayedUrl ?? lhr.finalUrl,
        contextServiceWorkers: context.serviceWorkers().map((worker) => worker.url()),
        observedPages: context.pages().map((target) => target.url()),
      });
      if ((lhr.finalDisplayedUrl ?? lhr.finalUrl) !== base + route)
        throw Error('Audit navigated away from the intended authenticated route.');
      const surface = await auditSurface(page, base + route, kind);
      scores.push(lhr.categories.performance.score * 100);
      summaries.push({
        mode,
        run,
        performance: lhr.categories.performance.score * 100,
        accessibility: lhr.categories.accessibility.score * 100,
        lcp: lhr.audits['largest-contentful-paint'].numericValue,
        cls: lhr.audits['cumulative-layout-shift'].numericValue,
        tbt: lhr.audits['total-blocking-time'].numericValue,
        route,
        finalUrl: lhr.finalDisplayedUrl ?? lhr.finalUrl,
        surface,
      });
      await context.close();
      context = undefined;
    }
    const median = [...scores].sort((a, b) => a - b)[1];
    console.log(`${mode} Lighthouse median: ${median}`);
  }
  fs.writeFileSync(
    path.join(output, 'summary.json'),
    JSON.stringify(
      {
        kind: 'lab-only-not-field-vitals',
        auditPage: kind,
        route,
        conditions:
          kind === 'login'
            ? 'fresh anonymous profile, cold login'
            : 'fresh profile seeded by real UI, authenticated navigation, verified resources retained; learner navigation restores a safe silent pause by design',
        results: summaries,
      },
      null,
      2,
    ),
  );
  for (const mode of ['desktop', 'mobile']) {
    const scores = summaries
      .filter((s) => s.mode === mode)
      .map((s) => s.performance)
      .sort((a, b) => a - b);
    if (scores[1] < 90) process.exitCode = 1;
    const samples = summaries.filter((sample) => sample.mode === mode);
    const lcpMedian = samples.map((sample) => sample.lcp).sort((a, b) => a - b)[1];
    const clsMedian = samples.map((sample) => sample.cls).sort((a, b) => a - b)[1];
    if (lcpMedian > 2500 || clsMedian > 0.1) process.exitCode = 1;
  }
  console.log(
    `Reports: ${output}. This does not measure learning-engine feedback, INP field p75 or actual acoustic output.`,
  );
} finally {
  // Evidence publication or browser-close failure must still stop our preview.
  try {
    fs.writeFileSync(
      path.join(output, 'diagnostics.json'),
      JSON.stringify(diagnostics, null, 2) + '\n',
    );
  } finally {
    try {
      if (context) await context.close();
    } finally {
      server.kill();
    }
  }
}
