// No tracing, HAR, raw request bodies, credential output or TLS bypass in this runner.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseOptions, verifyProvider } from './config.mjs';

process.env.DEBUG = '';
const { chromium } = await import('@playwright/test');
const appRoot = fileURLToPath(new URL('../..', import.meta.url));
const options = parseOptions(process.argv.slice(2));
const { owner } = verifyProvider(options, appRoot);
if (!options.output) throw new Error('Provide a fresh verification JSON output path.');
const output = path.resolve(options.output);
const verificationRoot = fs.realpathSync(path.join(appRoot, '../verification'));
const outputParent = fs.realpathSync(path.dirname(output));
if (
  (outputParent !== verificationRoot && !outputParent.startsWith(verificationRoot + path.sep)) ||
  fs.existsSync(output)
)
  throw new Error('Output must be a new file inside the existing verification tree.');

const result = {
  scope: 'T04 trusted browser authentication and limited reads; not full business integration',
  browserOrigin: options.browserOrigin,
  realm: options.realm,
  providerPid: owner.pid,
  providerJarSha256: owner.jarSha256,
  requests: [],
  stage: 'trusted_navigation',
  status: 'in_progress',
};
const browser = await chromium.launch({ headless: true });
try {
  const context = await browser.newContext({ ignoreHTTPSErrors: false });
  const page = await context.newPage();
  let pageErrors = 0;
  page.on('pageerror', () => pageErrors++);
  page.on('response', (response) => {
    const request = response.request();
    const url = new URL(response.url());
    if (url.origin !== options.browserOrigin || !url.pathname.startsWith('/api/v1/')) return;
    const headers = request.headers();
    result.requests.push({
      method: request.method(),
      path: url.pathname,
      status: response.status(),
      fromServiceWorker: response.fromServiceWorker(),
      csrfHeaderPresent: Object.keys(headers).some((key) => key.toLowerCase() === 'x-csrf-token'),
    });
  });
  const response = await page.goto(options.browserOrigin + '/login');
  result.security = await response.securityDetails();
  const runtime = await page.locator('meta[name="ppdk-runtime"]').getAttribute('content');
  if (runtime !== `local-live:${options.realm}`)
    throw new Error('The browser did not receive the verified live build.');
  result.runtime = runtime;
  await page.getByRole('button', { name: 'Sign in', exact: true }).waitFor();
  const readCsrf = () =>
    page.evaluate(async () => {
      const response = await fetch('/api/v1/auth/csrf', { credentials: 'same-origin' });
      if (!response.ok) throw new Error('CSRF unavailable');
      return response.json();
    });
  const csrfBefore = await readCsrf();
  const cookieBefore = (await context.cookies(options.browserOrigin)).find((cookie) =>
    cookie.name.startsWith('__Host-'),
  );
  result.stage = 'ui_login';
  await page.getByLabel('Username', { exact: true }).fill('demo-a');
  const passwordControl = page.getByLabel('Password', { exact: true });
  await passwordControl.waitFor({ state: 'visible' });
  // Read only the existing backend input, after verified TLS and a ready login form.
  let password = JSON.parse(
    fs.readFileSync(
      path.join(options.backendRoot, '.verification/service/credentials.json'),
      'utf8',
    ),
  ).PPDK_DEMO_PASSWORD_A;
  if (typeof password !== 'string' || !password) throw new Error('Private input unavailable');
  try {
    await passwordControl.fill(password);
  } finally {
    password = undefined;
  }
  const [loginResponse] = await Promise.all([
    page.waitForResponse(
      (value) =>
        new URL(value.url()).pathname === '/api/v1/auth/login' &&
        value.request().method() === 'POST',
    ),
    page.getByRole('button', { name: 'Sign in', exact: true }).click(),
  ]);
  result.loginStatus = loginResponse.status();
  result.setCookieAttributes = (await loginResponse.headersArray())
    .filter((header) => header.name.toLowerCase() === 'set-cookie')
    .map(({ value }) => ({
      name: value.split('=')[0],
      attributeNames: value
        .split(';')
        .slice(1)
        .map((attribute) => attribute.trim().split('=')[0].toLowerCase()),
    }));
  await page.waitForURL((url) => url.pathname === '/teacher/students', { timeout: 15000 });
  await page.locator('main h1').waitFor();
  const session = await page.evaluate(async () =>
    (await fetch('/api/v1/auth/session', { credentials: 'same-origin' })).json(),
  );
  if (session.mode !== 'TEACHER') throw new Error('Teacher session not established');
  const csrfAfter = await readCsrf();
  const cookieAfter = (await context.cookies(options.browserOrigin)).find((cookie) =>
    cookie.name.startsWith('__Host-'),
  );
  result.cookie = cookieAfter
    ? {
        name: cookieAfter.name,
        secure: cookieAfter.secure,
        httpOnly: cookieAfter.httpOnly,
        sameSite: cookieAfter.sameSite,
        path: cookieAfter.path,
        domain: cookieAfter.domain,
      }
    : null;
  result.cookieRotated = Boolean(
    cookieBefore && cookieAfter && cookieBefore.value !== cookieAfter.value,
  );
  result.csrfRotated = csrfBefore.token !== csrfAfter.token;
  if (
    !cookieAfter?.secure ||
    !cookieAfter.httpOnly ||
    cookieAfter.sameSite !== 'Lax' ||
    cookieAfter.path !== '/' ||
    !result.cookieRotated ||
    !result.csrfRotated
  )
    throw new Error('Cookie or CSRF contract not established');
  result.stage = 'missing_csrf_rejection';
  const rejected = await page.evaluate(async () => {
    const response = await fetch('/api/v1/auth/logout', {
      method: 'POST',
      credentials: 'same-origin',
    });
    const body = await response.json();
    return { status: response.status, code: body.code };
  });
  result.missingCsrf = rejected;
  if (rejected.status !== 403 || rejected.code !== 'CSRF_INVALID')
    throw new Error('Missing CSRF was not rejected');
  result.stage = 'limited_reads';
  await Promise.all([
    page.waitForResponse(
      (value) => new URL(value.url()).pathname === '/api/v1/activities' && value.status() === 200,
    ),
    page.getByRole('link', { name: 'Activities', exact: true }).click(),
  ]);
  await page.waitForURL((url) => url.pathname === '/teacher/activities', { timeout: 15000 });
  await page.locator('main h1').waitFor();
  result.studentRead = result.requests.some(
    (request) => request.path === '/api/v1/students' && request.status === 200,
  );
  result.activityRead = result.requests.some(
    (request) => request.path === '/api/v1/activities' && request.status === 200,
  );
  if (
    !result.studentRead ||
    !result.activityRead ||
    result.requests.some((request) => request.fromServiceWorker)
  )
    throw new Error('Limited real network reads not established');
  result.stage = 'cleanup_logout';
  const recoveryCsrf = await readCsrf();
  const logoutStatus = await page.evaluate(
    async (csrf) =>
      (
        await fetch('/api/v1/auth/logout', {
          method: 'POST',
          credentials: 'same-origin',
          headers: { [csrf.headerName]: csrf.token },
        })
      ).status,
    recoveryCsrf,
  );
  const anonymous = await page.evaluate(async () =>
    (await fetch('/api/v1/auth/session', { credentials: 'same-origin' })).json(),
  );
  result.logout = { status: logoutStatus, anonymous: anonymous.mode === 'ANONYMOUS' };
  if (logoutStatus !== 204 || !result.logout.anonymous || pageErrors)
    throw new Error('Cleanup or browser execution failed');
  result.pageErrors = pageErrors;
  result.status = 'passed';
  result.stage = 'completed';
  await context.close();
} catch {
  // Playwright errors may contain input arguments. Publish only the safe stage and request metadata.
  result.status = 'failed';
  result.failure =
    'The scoped browser check did not complete; no private error details were published.';
  process.exitCode = 1;
} finally {
  await browser.close();
  fs.writeFileSync(output, JSON.stringify(result, null, 2) + '\n', { flag: 'wx' });
  console.log(JSON.stringify({ status: result.status, stage: result.stage, evidence: output }));
}
