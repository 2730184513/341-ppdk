import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { parseArgs } from 'node:util';

const { values } = parseArgs({ options: { 'design-root': { type: 'string' } } });
if (!values['design-root']) throw Error('Provide --design-root for the mounted design workspace.');
const project = fileURLToPath(new URL('../..', import.meta.url));
const design = fs.realpathSync(path.join(values['design-root'], 'docs/frontend'));
const names = [
  'README.md',
  'interaction-model.md',
  'page-spec.md',
  'visual-system.md',
  'decisions.md',
  'implementation-plan.md',
  'page-review-protocol.md',
  'page-review-register.json',
  'acceptance.md',
  'prototype.html',
  'design-state.json',
];
const files = Object.fromEntries(names.map((name) => [name, path.join(design, name)]));
if (!Object.values(files).every((file) => fs.statSync(file).isFile()))
  throw Error('The mounted workspace is missing a required current design artifact.');
const output = path.join(project, 'verification/interaction-r3');
fs.mkdirSync(output, { recursive: true });
const binding = {
  canonicalDesignRoot: design,
  files,
  scope: 'Local navigation only. Normative text remains in the mounted design workspace.',
};
fs.writeFileSync(
  path.join(output, 'design-workspace.json'),
  JSON.stringify(binding, null, 2) + '\n',
);
const links = names
  .map((name) => `<li id="${name}"><a href="${pathToFileURL(files[name]).href}">${name}</a></li>`)
  .join('\n');
fs.writeFileSync(
  path.join(output, 'design-workspace.html'),
  '<!doctype html><html lang="en"><meta charset="utf-8"><title>Current interaction design</title>' +
    '<h1>interaction-r3 design workspace</h1><p>Navigation only; product implementation is pending.</p><ul>' +
    links +
    '</ul></html>\n',
);
console.log('Local design navigation prepared; no normative files were copied or modified.');
