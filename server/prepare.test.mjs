import assert from 'node:assert/strict';
import { test } from 'node:test';
import { checkCloud, plan, validateLock } from './prepare.mjs';

test('initial plan keeps the service private and limits scale and usage', () => {
  const args = plan();
  for (const item of ['--project=glossa-ai-quran', '--region=asia-southeast2', '--source=.',
    '--no-allow-unauthenticated', '--invoker-iam-check', '--min=0', '--max=1',
    '--set-env-vars=SERVICE_WEEKLY_LIMIT=350']) assert.ok(args.includes(item));
  assert.ok(args.includes('--set-secrets=OPENAI_API_KEY=glossa-openai-key:1,INVITED_EMAILS=glossa-invited-emails:1'));
  assert.doesNotMatch(args.join(' '), /:latest|--allow-unauthenticated|--no-invoker-iam-check/);
});

test('disabled billing or missing permissions stop all subsequent checks', () => {
  let calls = 0;
  assert.throws(() => checkCloud((...args) => {
    assert.deepEqual(args, ['billing', 'projects', 'describe', 'glossa-ai-quran']);
    calls++;
    return { billingEnabled: false };
  }), /billing is disabled/);
  assert.equal(calls, 1);
  assert.throws(() => checkCloud(() => { throw new Error('denied'); }), /denied/);
});

test('cloud checks read only metadata and reject unavailable secrets or existing services', () => {
  function fixture(secretState = 'ENABLED', services = []) {
    return (...args) => {
      switch (args.slice(0, 2).join(' ')) {
        case 'billing projects': return { billingEnabled: true, projectId: 'glossa-ai-quran' };
        case 'services list': return ['run', 'cloudbuild', 'artifactregistry', 'secretmanager', 'firestore',
          'identitytoolkit'].map(n => ({ config: { name: n + '.googleapis.com' } }));
        case 'firestore databases': return { locationId: 'asia-northeast1', type: 'FIRESTORE_NATIVE' };
        case 'iam service-accounts': return { email: args[3] };
        case 'secrets versions':
          assert.equal(args[2], 'describe');
          return { state: secretState };
        case 'run services':
          assert.deepEqual(args, ['run', 'services', 'list', '--region=asia-southeast2']);
          return services;
        default: assert.fail('Unexpected command');
      }
    };
  }
  checkCloud(fixture());
  const read = fixture();
  assert.throws(() => checkCloud((...args) => args[0] === 'firestore'
    ? { locationId: 'asia-southeast2', type: 'FIRESTORE_NATIVE' } : read(...args)), /Firestore database/);
  assert.throws(() => checkCloud(fixture('DISABLED')), /Unavailable/);
  assert.throws(() => checkCloud(fixture('ENABLED', [{ metadata: { name: 'glossa-api' } }])), /Existing service/);
});

test('bundle refuses stale or unverified dependency metadata', () => {
  const dependencies = { 'firebase-admin': '1.0.0' };
  const pkg = { version: '1.0.0', resolved: 'https://registry.npmjs.org/firebase-admin/-/sample.tgz', integrity: 'sha512-' + Buffer.alloc(64).toString('base64') };
  const lock = { lockfileVersion: 3, packages: { '': { dependencies }, 'node_modules/firebase-admin': pkg } };
  validateLock({ dependencies }, lock);
  pkg.version = '2.0.0';
  assert.throws(() => validateLock({ dependencies }, lock), /stale/);
  pkg.version = '1.0.0';
  pkg.resolved = 'file:local';
  assert.throws(() => validateLock({ dependencies }, lock), /origin/);
});
