import assert from 'node:assert/strict';
import path from 'node:path';
import fs from 'node:fs';
import childProcess from 'node:child_process';
import { test } from 'node:test';
import { localhostOrigin, parseOptions, loadSettings } from './config.mjs';

test('origins use browser serialization and strict loopback HTTPS syntax', () => {
  assert.equal(localhostOrigin('https://localhost:0043429'), 'https://localhost:43429');
  assert.equal(localhostOrigin('https://localhost:443'), 'https://localhost');
  for (const origin of [
    'http://localhost:43429',
    'https://localhost/',
    'https://user@localhost',
    'https://localhost?',
    'https://localhost#',
    'https://localhost:',
    'https://localhost:0',
    'https://localhost:65536',
    'https://localhost\n',
    'https://127.0.0.1:43429',
    'https://other.invalid',
  ])
    assert.throws(() => localhostOrigin(origin));
});

test('edge options preserve separate public origins and stable realm', () => {
  const config = parseOptions(['--backend-root', path.resolve('provider')]);
  assert.equal(config.browserOrigin, 'https://localhost:43429');
  assert.equal(config.backendOrigin, 'https://localhost:8443');
  assert.equal(config.realm, 'fusion-local-java');
  for (const args of [
    ['--backend-root', 'relative'],
    ['--port', '-1'],
    ['--port', '0'],
    ['--realm', 'bad/realm'],
    ['--realm', 'realm\n'],
    ['--backend-origin', 'https://localhost:43429'],
  ])
    assert.throws(() => parseOptions(['--backend-root', path.resolve('provider'), ...args]));
});

test('unverified provider identity fails before any private TLS input is read', (t) => {
  const options = parseOptions(['--backend-root', path.resolve('provider')]);
  const reads = [];
  t.mock.method(fs, 'realpathSync', (value) => value);
  t.mock.method(fs, 'readFileSync', (file) => {
    reads.push(file);
    if (file.endsWith('openapi.json')) return '{}';
    if (file.endsWith('index.html'))
      return '<meta name="ppdk-runtime" content="local-live:fusion-local-java" />';
    throw new Error('Private input must not be read.');
  });
  t.mock.method(childProcess, 'execFileSync', () => JSON.stringify({ running: false }));
  assert.throws(() => loadSettings(options, path.resolve('app')), /Start the owned backend/);
  assert.equal(
    reads.some((file) => file.includes('credentials.json') || file.endsWith('.p12')),
    false,
  );
});

test('private material load failures expose only a fixed configuration message', (t) => {
  const options = parseOptions(['--backend-root', path.resolve('provider')]);
  t.mock.method(fs, 'realpathSync', (value) => value);
  t.mock.method(fs, 'readFileSync', (file) => {
    if (file.endsWith('openapi.json')) return '{}';
    if (file.endsWith('index.html'))
      return '<meta name="ppdk-runtime" content="local-live:fusion-local-java" />';
    throw new Error('Synthetic private material must never appear in the public error.');
  });
  t.mock.method(childProcess, 'execFileSync', () =>
    JSON.stringify({
      running: true,
      owner: { port: 8443, browserOrigin: options.browserOrigin },
    }),
  );
  assert.throws(
    () => loadSettings(options, path.resolve('app')),
    /^Error: Existing backend TLS material could not be loaded; preserve it for diagnosis\.$/,
  );
});
