// Fails when a dependency in package.json isn't an exact released version, or when the web app's own
// sources name the ingester (Answering is the only service with an API, ADR 0019). Run by `npm run lint`.
import { readdirSync, readFileSync, statSync } from 'node:fs';

const root = new URL('../', import.meta.url);
const problems = [];

const manifest = JSON.parse(readFileSync(new URL('package.json', root), 'utf8'));
for (const field of ['dependencies', 'devDependencies', 'optionalDependencies', 'peerDependencies']) {
  for (const [name, version] of Object.entries(manifest[field] ?? {})) {
    if (!/^\d+\.\d+\.\d+$/.test(version)) {
      problems.push(`package.json ${field} ${name} is "${version}", not an exact released version`);
    }
  }
}

function files(path) {
  const url = new URL(path, root);
  if (!statSync(url).isDirectory()) {
    return [path];
  }
  return readdirSync(url).flatMap((entry) => files(`${path}/${entry}`));
}

for (const path of ['src', 'nginx', 'index.html', 'vite.config.ts'].flatMap(files)) {
  if (/ingester/i.test(readFileSync(new URL(path, root), 'utf8'))) {
    problems.push(`${path} names the ingester; the web app talks only to Answering`);
  }
}

if (problems.length > 0) {
  console.error(problems.join('\n'));
  process.exit(1);
}
console.log('package.json pins exact versions, and the web sources name no ingester');
