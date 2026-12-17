import fs from 'node:fs';
import path from 'node:path';

const roots = ['src', 'tests', 'scripts', '.storybook', '../docs', '../contracts', '../deploy'];
const files = ['../README.md', '../setup.ps1', '../setup.sh', '../verify-package.ps1'];
// Retired design documents and completed R3 delivery snapshots retain their original bytes and local provenance.
// They are not active build inputs; current active files remain fully checked.
const archiveRoot = path.resolve('../docs/archive');
const historicalEvidence = new Set([path.resolve('../docs/R3-DELIVERY.md')]);
function collect(folder) {
  if (path.resolve(folder) === archiveRoot) return;
  if (!fs.existsSync(folder)) return;
  for (const entry of fs.readdirSync(folder, { withFileTypes: true })) {
    const file = path.join(folder, entry.name);
    if (entry.isDirectory()) collect(file);
    else if (
      !historicalEvidence.has(path.resolve(file)) &&
      /\.(?:[cm]?js|tsx?|css|json|md|ps1|sh|cmd|html|conf)$/.test(file)
    )
      files.push(file);
  }
}
roots.forEach(collect);
const failures = [];
for (const file of files) {
  if (!fs.existsSync(file)) continue;
  const lines = fs.readFileSync(file, 'utf8').split('\n');
  lines.forEach((line, index) => {
    if (/(?:[A-Za-z]:[\\/](?!\/)|\\\\[A-Za-z0-9_.-]+\\(?:Users|home|projects))/.test(line))
      failures.push(`${file}:${index + 1}`);
  });
}
if (failures.length) throw Error('Machine-specific paths in active files: ' + failures.join(', '));
console.log(`${files.length} active files checked; no machine-specific path references.`);
