import net from 'node:net';
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
const mode = process.argv[2];
if (!['dev', 'preview', 'browser', 'storybook'].includes(mode))
  throw Error('Unsupported local command');
const first =
  mode === 'storybook'
    ? Number(process.env.PPDK_STORYBOOK_PORT ?? 6006)
    : mode === 'preview'
      ? 4173
      : Number(process.env.PPDK_DEV_PORT ?? (mode === 'browser' ? 43129 : 43127));
let port;
for (let candidate = first; candidate < first + 50; candidate++) {
  const free = await new Promise((resolve) => {
    const s = net.createServer();
    s.once('error', () => resolve(false));
    s.listen(candidate, '127.0.0.1', () => s.close(() => resolve(true)));
  });
  if (free) {
    port = candidate;
    break;
  }
}
if (!port) throw Error('No available loopback port in the selected range.');
if (
  ((process.env.PPDK_DEV_PORT && mode === 'dev') ||
    (process.env.PPDK_STORYBOOK_PORT && mode === 'storybook')) &&
  port !== first
)
  throw Error('Test port was taken before startup; rerun test.');
const pkg = mode === 'browser' ? '@playwright/test' : mode === 'storybook' ? 'storybook' : 'vite';
const info = JSON.parse(fs.readFileSync(path.join('node_modules', pkg, 'package.json'), 'utf8'));
const rel = typeof info.bin === 'string' ? info.bin : Object.values(info.bin)[0];
const bin = path.resolve('node_modules', pkg, rel);
const args =
  mode === 'browser'
    ? ['test']
    : mode === 'storybook'
      ? ['dev', '-p', String(port), '--host', '127.0.0.1', '--no-open', '--disable-telemetry']
      : [
          ...(mode === 'preview' ? ['preview'] : []),
          '--host',
          '127.0.0.1',
          '--port',
          String(port),
          '--strictPort',
        ];
console.log(`PPDK ${mode}: http://127.0.0.1:${port} (${process.env.PPDK_RUNTIME_MODE ?? 'mock'})`);
const child = spawn(process.execPath, [bin, ...args], {
  stdio: 'inherit',
  env: {
    ...process.env,
    ...(mode === 'browser' ? { PPDK_DEV_PORT: String(port) } : {}),
  },
});
child.on('error', (error) => {
  console.error(error);
  process.exitCode = 1;
});
child.on('exit', (code) => {
  process.exitCode = code ?? 1;
});
