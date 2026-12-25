// No deployment path. Only --check-cloud runs read-only gcloud commands.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { copyFileSync, lstatSync, mkdirSync, mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { openTafsir } from './tafsir.mjs';
import { loadBook } from './study.mjs';
import { limits } from './quota.mjs';

const root = fileURLToPath(new URL('.', import.meta.url));
const project = 'glossa-ai-quran';
const region = 'asia-southeast2';
const databaseRegion = 'asia-northeast1';
const service = 'glossa-api';
const identity = name => service + '-' + name + '@' + project + '.iam.gserviceaccount.com';
const required = ['run', 'cloudbuild', 'artifactregistry', 'secretmanager', 'firestore', 'identitytoolkit'];

function check(ok, message) {
  if (!ok) throw new Error(message);
}

// Describe metadata only. Never read secret payloads, change IAM or enable APIs.
export function checkCloud(read) {
  const billing = read('billing', 'projects', 'describe', project);
  check(billing.billingEnabled === true && billing.projectId === project, 'Project billing is disabled or unverified');
  const services = read('services', 'list', '--enabled').map(s => s.config.name);
  for (const name of required) check(services.includes(name + '.googleapis.com'), 'Missing API: ' + name);
  const database = read('firestore', 'databases', 'describe', '--database=(default)');
  check(database.locationId === databaseRegion && database.type === 'FIRESTORE_NATIVE', 'Check the Firestore database');
  for (const name of ['runtime', 'build']) {
    const id = identity(name);
    const account = read('iam', 'service-accounts', 'describe', id);
    check(account.email === id && !account.disabled, 'Missing or disabled service identity: ' + id);
  }
  for (const secret of ['glossa-openai-key', 'glossa-invited-emails']) {
    const version = read('secrets', 'versions', 'describe', '1', '--secret=' + secret);
    check(version.state === 'ENABLED', 'Unavailable initial version: ' + secret);
  }
  const existing = read('run', 'services', 'list', '--region=' + region);
  check(!existing.some(s => s.metadata.name === service), 'Existing service found. Review revisions before updating');
}

// The deployment operator reviews this command separately. Never infer a live
// endpoint from the proposed region or pass real secret values as arguments.
export function plan() {
  const cap = Object.values(limits).reduce((total, n) => total + n, 0);
  return [
    'gcloud run deploy ' + service, '--project=' + project, '--region=' + region, '--source=.',
    '--service-account=' + identity('runtime'),
    '--build-service-account=projects/' + project + '/serviceAccounts/' + identity('build'),
    '--no-allow-unauthenticated', '--invoker-iam-check',
    '--min=0', '--max=1', '--cpu=1', '--memory=512Mi', '--concurrency=4', '--timeout=90s',
    '--set-env-vars=SERVICE_WEEKLY_LIMIT=' + cap,
    '--set-secrets=OPENAI_API_KEY=glossa-openai-key:1,INVITED_EMAILS=glossa-invited-emails:1'
  ];
}

export function validateLock(manifest, lock) {
  const name = 'firebase-admin';
  check(lock.lockfileVersion === 3 && lock.packages?.['']?.dependencies?.[name] === manifest.dependencies[name] &&
    lock.packages['node_modules/' + name]?.version === manifest.dependencies[name], 'Missing or stale Firebase Admin lock');
  for (const [path, pkg] of Object.entries(lock.packages)) {
    if (!path) continue;
    check(pkg.resolved?.startsWith('https://registry.npmjs.org/') && /^sha512-[A-Za-z0-9+/]{86}==$/.test(pkg.integrity),
      'Unverified package origin or integrity: ' + path);
  }
}

function stage(bundle) {
  const dir = mkdtempSync(join(tmpdir(), 'glossa-run-'));
  let keep = false;
  try {
    const files = ['Dockerfile', 'api.mjs', 'main.mjs', 'package.json', 'quota.mjs', 'study.mjs', 'tafsir.mjs', 'grounding.mjs',
      'assets/daily_ayah.csv', 'assets/qpc_hafs_v22.dat', 'assets/surahs.json'];
    const privateIndex = process.env.GLOSSA_TAFSIR_INDEX;
    if (privateIndex) {
      check(!process.env.GITHUB_ACTIONS, 'Do not package private tafsir in public CI');
      files.push('assets/tafsir.sqlite');
    } else {
      console.error('No private index. Chat and Daily disabled. Do not deploy this smoke-test bundle.');
    }
    if (bundle) files.push('package-lock.json');
    mkdirSync(join(dir, 'assets'));
    for (const path of files) {
      const src = path === 'assets/tafsir.sqlite' ? privateIndex : path.startsWith('assets/') ? join(root, '../app/src/main', path) : join(root, path);
      check(lstatSync(src, { throwIfNoEntry: false })?.isFile(), path === 'package-lock.json'
        ? 'Generate the npm lock in server/ first. See server/README.md.'
        : 'Expected regular file: ' + path);
      copyFileSync(src, join(dir, path));
    }
    if (bundle) {
      const json = path => JSON.parse(readFileSync(join(dir, path)));
      validateLock(json('package.json'), json('package-lock.json'));
    }
    const book = loadBook(pathToFileURL(dir + '/assets/'));
    check(book.size === 6236, 'Incomplete edition');
    if (privateIndex) {
      const index = openTafsir(join(dir, 'assets/tafsir.sqlite'));
      try {
        check(index.retrieve('2:153', book.get('2:153').arabic, 'patience and prayer').length > 0 &&
          !index.retrieve('23:102', book.get('23:102').arabic, 'Al-Baghawi').length, 'Invalid retrieval smoke test');
      } finally { index.close(); }
    }
    const hash = createHash('sha256');
    for (const path of files.sort()) {
      hash.update(path).update(createHash('sha256').update(readFileSync(join(dir, path))).digest());
    }
    console.error('Verified ' + files.length + ' files and 6,236 ayahs. Content SHA-256: ' + hash.digest('hex'));
    if (bundle) {
      keep = true;
      console.log(dir);
    }
  } finally {
    if (!keep) rmSync(dir, { recursive: true, force: true });
  }
}

function main(args) {
  const mode = args[0] ?? '--offline';
  check(args.length <= 1 && ['--offline', '--bundle', '--check-cloud'].includes(mode),
    'Usage: node server/prepare.mjs [--offline | --bundle | --check-cloud]');
  stage(mode === '--bundle');
  if (mode === '--bundle') return;
  if (mode === '--check-cloud') {
    checkCloud((...args) => JSON.parse(execFileSync('gcloud',
      [...args, '--project=' + project, '--format=json', '--quiet'], { encoding: 'utf8', timeout: 30000 })));
    console.log('Prerequisite metadata checked. Verify effective IAM permissions separately.');
  }
  if (!process.env.GLOSSA_TAFSIR_INDEX) return;
  console.log('Private deployment preview only. No changes made. Run only from a reviewed locked bundle after approval.');
  console.log(plan().join(' '));
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try { main(process.argv.slice(2)); }
  catch (error) {
    console.error('Preparation stopped:', error.message);
    process.exitCode = 1;
  }
}
