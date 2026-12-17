import fs from 'node:fs';
import path from 'node:path';
import net from 'node:net';
import { spawn } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { chromium, expect } from '@playwright/test';
import { signIn } from '../tests/helpers.ts';

const port = await new Promise((resolve, reject) => {
  const server = net.createServer();
  server.on('error', reject);
  server.listen(0, '127.0.0.1', () => {
    const selected = server.address().port;
    server.close(() => resolve(selected));
  });
});
const baseURL = `http://127.0.0.1:${port}`;
const output = path.resolve('../verification/repair/production-probe');
fs.mkdirSync(output, { recursive: true });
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
const records = [];
let context;
try {
  await expect
    .poll(async () => {
      try {
        return (await fetch(baseURL)).status;
      } catch {
        return 0;
      }
    })
    .toBe(200);
  for (const persistent of [false, true]) {
    for (let run = 1; run <= 3; run++) {
      context = persistent
        ? await chromium.launchPersistentContext(
            path.resolve('../.cache/production-probe', randomUUID()),
            { headless: true, baseURL },
          )
        : await (await chromium.launch()).newContext({ baseURL });
      const browser = context.browser();
      const page = context.pages()[0] ?? (await context.newPage());
      const failures = [];
      page.on('requestfailed', (request) =>
        failures.push({
          url: request.url(),
          type: request.resourceType(),
          error: request.failure()?.errorText,
        }),
      );
      await signIn(page);
      const coldWorker = await page.evaluate(
        () => navigator.serviceWorker.controller?.scriptURL ?? null,
      );
      await page.reload();
      await expect(page.getByRole('heading', { name: 'Your students', exact: true })).toBeVisible();
      records.push({
        persistent,
        run,
        cold: 'passed',
        warmReload: 'passed',
        coldWorker,
        warmWorker: await page.evaluate(
          () => navigator.serviceWorker.controller?.scriptURL ?? null,
        ),
        failures,
      });
      await context.close();
      context = undefined;
      if (!persistent) await browser.close();
    }
  }
  context = await (await chromium.launch()).newContext({ baseURL });
  const browser = context.browser(),
    page = await context.newPage();
  let intercepted = 0;
  await context.route('**/assets/TeacherArea-*.js', (route) => {
    intercepted++;
    return route.abort('failed');
  });
  await page.goto('/login');
  await page.getByLabel('Username', { exact: true }).fill('teacher');
  await page.getByLabel('Password', { exact: true }).fill('virtual-password');
  await page.evaluate(
    () =>
      new Promise((resolve, reject) => {
        const request = indexedDB.open('ppdk.learning.v1', 1);
        request.onsuccess = () => {
          const db = request.result,
            tx = db.transaction('records', 'readwrite');
          tx.objectStore('records').put({ key: 'production-probe-sentinel', value: 'retained' });
          tx.oncomplete = () => {
            db.close();
            resolve(true);
          };
          tx.onabort = () => reject(tx.error);
        };
      }),
  );
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(
    page.getByRole('heading', { name: 'This view could not open', exact: true }),
  ).toBeVisible();
  expect(intercepted).toBeGreaterThan(0);
  await page.screenshot({ path: path.join(output, 'missing-chunk-recovery.png'), fullPage: true });
  await context.unroute('**/assets/TeacherArea-*.js');
  await page.getByRole('button', { name: 'Reload this view', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Your students', exact: true })).toBeVisible();
  const saved = await page.evaluate(
    () =>
      new Promise((resolve) => {
        const request = indexedDB.open('ppdk.learning.v1', 1);
        request.onsuccess = () => {
          const db = request.result,
            tx = db.transaction('records', 'readonly'),
            read = tx.objectStore('records').get('production-probe-sentinel');
          tx.oncomplete = () => {
            db.close();
            resolve(read.result?.value);
          };
        };
      }),
  );
  expect(saved).toBe('retained');
  records.push({ missingChunk: 'recovered', intercepted, savedData: saved, automaticReloads: 0 });
  await context.close();
  context = undefined;
  await browser.close();
  console.log(
    JSON.stringify({ normalColdAndWarmRuns: 6, missingChunk: 'recovered', savedData: 'retained' }),
  );
} finally {
  if (context) await context.close();
  server.kill();
  fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify(records, null, 2) + '\n');
}
