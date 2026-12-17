import fs from 'node:fs';
import { createHash } from 'node:crypto';
import { inflateSync } from 'node:zlib';

const manifest = JSON.parse(fs.readFileSync('../docs/frontend/ui-asset-manifest.json', 'utf8'));
const hash = (bytes) => createHash('sha256').update(bytes).digest('hex');
const ids = new Set();
let total = 0;
function alphaCounts(raw, width, height) {
  const stride = width * 4;
  let previous = Buffer.alloc(stride),
    offset = 0,
    transparentPixels = 0,
    partialPixels = 0;
  function paeth(a, b, c) {
    const p = a + b - c,
      da = Math.abs(p - a),
      db = Math.abs(p - b),
      dc = Math.abs(p - c);
    if (da <= db && da <= dc) return a;
    return db <= dc ? b : c;
  }
  for (let y = 0; y < height; y++) {
    const filter = raw[offset++],
      row = Buffer.alloc(stride);
    if (filter > 4) throw Error('Unsupported PNG scanline filter');
    for (let x = 0; x < stride; x++) {
      const left = x >= 4 ? row[x - 4] : 0,
        up = previous[x],
        upperLeft = x >= 4 ? previous[x - 4] : 0;
      let predictor = 0;
      if (filter === 1) predictor = left;
      if (filter === 2) predictor = up;
      if (filter === 3) predictor = Math.floor((left + up) / 2);
      if (filter === 4) predictor = paeth(left, up, upperLeft);
      row[x] = (raw[offset++] + predictor) & 255;
      if (x % 4 === 3) {
        transparentPixels += Number(row[x] === 0);
        partialPixels += Number(row[x] > 0 && row[x] < 255);
      }
    }
    previous = row;
  }
  return { transparentPixels, partialPixels };
}
for (const asset of manifest) {
  if (ids.has(asset.assetId)) throw Error('Duplicate artwork ID: ' + asset.assetId);
  ids.add(asset.assetId);
  const source = fs.readFileSync('../' + asset.sourceImage);
  const bytes = fs.readFileSync('../' + asset.outputFile);
  if (hash(source) !== asset.sourceSha256 || hash(bytes) !== asset.outputSha256)
    throw Error('Artwork fingerprint mismatch: ' + asset.assetId);
  if (bytes.toString('hex', 0, 8) !== '89504e470d0a1a0a' || bytes[25] !== 6 || bytes[24] !== 8)
    throw Error('Expected an 8-bit RGBA PNG: ' + asset.assetId);
  const width = bytes.readUInt32BE(16),
    height = bytes.readUInt32BE(20);
  if (width !== asset.pixelSize[0] || height !== asset.pixelSize[1] || bytes.length !== asset.bytes)
    throw Error('Artwork metadata mismatch: ' + asset.assetId);
  const chunks = [];
  for (let offset = 8; offset < bytes.length;) {
    const length = bytes.readUInt32BE(offset);
    if (bytes.toString('ascii', offset + 4, offset + 8) === 'IDAT')
      chunks.push(bytes.subarray(offset + 8, offset + 8 + length));
    offset += length + 12;
  }
  const raw = inflateSync(Buffer.concat(chunks));
  if (
    raw.length !== height * (width * 4 + 1) ||
    !asset.alpha.transparentPixels ||
    !asset.alpha.partialPixels
  )
    throw Error('Artwork alpha/decode check failed: ' + asset.assetId);
  const alpha = alphaCounts(raw, width, height);
  if (
    alpha.transparentPixels !== asset.alpha.transparentPixels ||
    alpha.partialPixels !== asset.alpha.partialPixels
  )
    throw Error('Artwork alpha metadata does not match decoded pixels: ' + asset.assetId);
  const budget =
    asset.recommendedCssSize > 48 || asset.assetId.startsWith('avatar') ? 163840 : 20480;
  if (bytes.length > budget) throw Error('Artwork exceeds its size budget: ' + asset.assetId);
  if (!asset.usedBy.length || !asset.reviewStatus.startsWith('reviewed'))
    throw Error('Artwork use/review has not been recorded: ' + asset.assetId);
  if (
    asset.method === 'generated-from-reference' &&
    !fs.existsSync('../verification/repair/assets/generation-records.json')
  )
    throw Error('Missing generation provenance: ' + asset.assetId);
  total += bytes.length;
}
if (total > 1572864) throw Error('UI PNG total exceeds 1.5MiB');
console.log(JSON.stringify({ assets: ids.size, totalBytes: total, budgetBytes: 1572864 }));
