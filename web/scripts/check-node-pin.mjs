// Fails when the web image's Node version differs from the pin in .nvmrc (design D2).
// The Dockerfile's FROM line cannot read .nvmrc, so this check keeps the two in step.
// It reads ../docker/web.Dockerfile, so it runs from a repository checkout, never inside the image build.
import { readFileSync } from 'node:fs';

const root = new URL('../', import.meta.url);
const pinned = readFileSync(new URL('.nvmrc', root), 'utf8').trim();
const dockerfile = readFileSync(new URL('../docker/web.Dockerfile', root), 'utf8');
const used = [...dockerfile.matchAll(/^FROM\s+node:([^\s-]+)/gm)].map((match) => match[1]);

if (used.length === 0) {
  console.error('docker/web.Dockerfile has no FROM node:<version> line');
  process.exit(1);
}
const drifted = used.filter((version) => version !== pinned);
if (drifted.length > 0) {
  console.error(`docker/web.Dockerfile uses node ${drifted.join(', ')}, but web/.nvmrc pins ${pinned}`);
  process.exit(1);
}
console.log(`Node pin ${pinned} matches docker/web.Dockerfile`);
