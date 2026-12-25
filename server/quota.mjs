import { createHash } from 'node:crypto';

export const limits = Object.freeze({ search: 10, chat: 10, daily: 10 });
export const zone = 'Asia/Tokyo';
const calendar = new Intl.DateTimeFormat('sv-SE', { timeZone: zone });
export const dayOf = date => calendar.format(date);

export class Failure extends Error {
  constructor(status, code) {
    super(code);
    this.status = status;
  }
}

// One small user document per day, at most 30 request IDs. No questions or answers.
// The transaction callback can run multiple times. Only call the provider after commit.
export async function quota(db, uid, date, maxTotal, feature, requestId) {
  if (!Number.isSafeInteger(maxTotal) || maxTotal < 1) throw new Error('Missing daily cap');
  const day = dayOf(date);
  const user = createHash('sha256').update(uid).digest('hex');
  const totalRef = db.doc('glossaDays/' + day);
  const userRef = db.doc('glossaDays/' + day + '/accounts/' + user);
  return db.runTransaction(async tx => {
    const state = (await tx.get(userRef)).data() ?? { search: 0, chat: 0, daily: 0, ids: [] };
    const total = (await tx.get(totalRef)).data()?.count ?? 0;
    if (!Number.isSafeInteger(total) || total < 0 || !Array.isArray(state.ids) ||
        Object.keys(limits).some(k => !Number.isInteger(state[k]) || state[k] < 0 || state[k] > limits[k])) {
      throw new Error('Invalid quota record');
    }
    if (feature !== undefined) {
      if (!Object.hasOwn(limits, feature) || !requestId) throw new Failure(400, 'invalid_request');
      if (state.ids.includes(requestId)) throw new Failure(409, 'duplicate_request');
      if (state[feature] >= limits[feature]) throw new Failure(429, 'feature_limit');
      if (total >= maxTotal) throw new Failure(429, 'service_limit');
      state[feature]++;
      state.ids.push(requestId);
      tx.set(userRef, state);
      tx.set(totalRef, { count: total + 1 });
    }
    const remaining = Object.fromEntries(Object.entries(limits).map(([k, n]) => [k, n - state[k]]));
    return { day, zone, limits, remaining, serviceLimitReached: total + Number(!!feature) >= maxTotal };
  });
}
