import { existsSync } from 'node:fs';
import { openTafsir } from './tafsir.mjs';
import { createServer } from 'node:http';
import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
import { handler, openAI } from './api.mjs';
import { loadBook } from './study.mjs';

const { OPENAI_API_KEY, INVITED_EMAILS, SERVICE_WEEKLY_LIMIT, PORT } = process.env;
const invited = new Set((INVITED_EMAILS ?? '').split(',').map(s => s.trim().toLowerCase()).filter(Boolean));
const maxTotal = Number(SERVICE_WEEKLY_LIMIT);
if (!OPENAI_API_KEY?.trim() || !invited.size || !Number.isSafeInteger(maxTotal) || maxTotal < 1 ||
    process.env.FIREBASE_AUTH_EMULATOR_HOST || process.env.FIRESTORE_EMULATOR_HOST) {
  throw new Error('Check service secrets, weekly cap and Firebase settings');
}
const book = loadBook(new URL('./assets/', import.meta.url));
const file = new URL('./assets/tafsir.sqlite', import.meta.url);
// Public smoke-test bundles contain no private texts. Keep Chat and Daily closed there.
const index = existsSync(file) ? openTafsir(file) : null;
const app = initializeApp();
const auth = getAuth(app);
createServer({ requestTimeout: 15000, headersTimeout: 10000 }, handler({
  book, index, invited, maxTotal, db: getFirestore(app),
  verify: token => auth.verifyIdToken(token, true),
  report: event => console.warn(JSON.stringify(event)),
  generate: openAI(OPENAI_API_KEY, book)
})).listen(Number(PORT || 8080), '0.0.0.0');
