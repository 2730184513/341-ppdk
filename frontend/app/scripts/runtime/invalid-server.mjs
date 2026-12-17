import { spawn } from 'node:child_process';
const realmTest = process.argv[2] === 'realm';
const port = realmTest ? '43632' : '43631';
const child = spawn(
  process.execPath,
  ['node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', port, '--strictPort'],
  {
    stdio: 'inherit',
    env: {
      ...process.env,
      PPDK_RUNTIME_MODE: realmTest ? 'local-live' : 'invalid-test-mode',
      PPDK_PROVIDER_REALM: realmTest ? 'bad/realm' : 'bad',
    },
  },
);
child.on('exit', (code) => {
  process.exitCode = code ?? 1;
});
