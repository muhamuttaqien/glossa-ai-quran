import { createHash } from 'node:crypto';

export const limits = Object.freeze({ search: 10, chat: 10, daily: 10 });
const serviceZone = 'Asia/Tokyo';

function calendar(zone) {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: zone });
}

// Android can report a region or a fixed GMT offset. Older clients omit the header.
function deviceZone(value) {
  if (typeof value !== 'string' || value.length > 80) return serviceZone;
  const zone = value.replace(/^GMT(?=[+-]\d{2}:\d{2}$)/, '');
  try {
    calendar(zone);
    return zone;
  } catch {
    return serviceZone;
  }
}

export class Failure extends Error {
  constructor(status, code) {
    super(code);
    this.status = status;
  }
}

// One rolling document per account, at most 30 request IDs. No questions or answers.
// The transaction callback can run multiple times. Only call the provider after commit.
export async function quota(db, uid, date, maxTotal, feature, requestId, timeZone) {
  if (!Number.isSafeInteger(maxTotal) || maxTotal < 1) throw new Error('Missing daily cap');
  const serviceDay = calendar(serviceZone).format(date);
  const requestedZone = deviceZone(timeZone);
  const user = createHash('sha256').update(uid).digest('hex');
  const totalRef = db.doc('glossaDays/' + serviceDay);
  const userRef = db.doc('glossaAccounts/' + user);
  return db.runTransaction(async tx => {
    // Keep one window per UID across devices. The first reservation fixes its
    // zone until midnight there. A usage check never writes or locks a zone.
    const previous = (await tx.get(userRef)).data();
    let state = previous;
    if (!previous || calendar(previous.zone).format(date) > previous.day) {
      // Carry over existing Tokyo-day reservations on the first upgrade.
      const legacy = previous ? null : (await tx.get(db.doc(
        'glossaDays/' + serviceDay + '/accounts/' + user
      ))).data();
      state = legacy
        ? { ...legacy, zone: serviceZone, day: serviceDay }
        : { zone: requestedZone, day: calendar(requestedZone).format(date), search: 0, chat: 0, daily: 0, ids: [] };
    }
    const { day, zone } = state;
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
