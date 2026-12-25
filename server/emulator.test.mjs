import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { test } from 'node:test';
import { quota } from './quota.mjs';

test('only the server can access quota records, even after sign-in', async t => {
  const projectId = 'demo-glossa';
  const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST;
  const dbHost = process.env.FIRESTORE_EMULATOR_HOST;
  assert.equal(authHost, '127.0.0.1:9099', 'Run through the local Firebase emulators');
  assert.equal(dbHost, '127.0.0.1:8080');
  const { initializeApp, deleteApp } = await import('firebase-admin/app');
  const { getFirestore } = await import('firebase-admin/firestore');
  const { getAuth } = await import('firebase-admin/auth');
  const app = initializeApp({ projectId });
  t.after(() => deleteApp(app));
  const db = getFirestore(app);
  // A local emulator identity tests signed-in access without using a Google account.
  const signup = await fetch('http://' + authHost + '/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo', {
    method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ returnSecureToken: true })
  });
  assert.equal(signup.status, 200);
  const { idToken } = await signup.json();
  const { uid } = await getAuth(app).verifyIdToken(idToken);
  const date = new Date('2026-12-25T10:00:00Z');
  const reserve = () => quota(db, uid, date, 350, 'search', randomUUID());
  for (let i = 0; i < 49; i++) await reserve();
  const race = await Promise.allSettled([reserve(), reserve()]);
  assert.equal(race.filter(r => r.status === 'fulfilled').length, 1);
  const rejection = race.find(r => r.status === 'rejected').reason;
  assert.equal(rejection.status, 429);
  assert.equal(rejection.message, 'feature_limit');
  const usage = await quota(db, uid, date, 350);
  assert.deepEqual(usage.remaining, { chat: 250, search: 0, daily: 50 });
  const week = db.doc('glossaWeeks/' + usage.week);
  const accounts = await db.collection('glossaAccounts').get();
  assert.equal(accounts.size, 1);
  for (const path of [week.path, accounts.docs[0].ref.path]) {
    const url = 'http://' + dbHost + '/v1/projects/' + projectId + '/databases/(default)/documents/' + path;
    for (const headers of [{}, { Authorization: 'Bearer ' + idToken }]) {
      assert.equal((await fetch(url, { headers })).status, 403);
      assert.equal((await fetch(url, {
        method: 'PATCH', headers: { ...headers, 'content-type': 'application/json' },
        body: JSON.stringify({ fields: { chat: { integerValue: '0' } } })
      })).status, 403);
    }
  }
  assert.equal((await week.get()).data().count, 50);
});
