import { createHash } from 'node:crypto';

export const limits = Object.freeze({ chat: 250, daily: 50, search: 50 });
const serviceZone = 'Asia/Tokyo';

function calendar(zone) {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: zone });
}

// Use the local calendar date, then do civil date arithmetic in UTC so a
// daylight-saving transition cannot shift the Monday boundary by an hour.
function weekOf(date, zone) {
  const day = new Date(calendar(zone).format(date) + 'T00:00:00Z');
  day.setUTCDate(day.getUTCDate() - (day.getUTCDay() + 6) % 7);
  return day.toISOString().slice(0, 10);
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

// One rolling document per account, at most 350 request IDs. No questions or answers.
// The transaction callback can run multiple times. Only call the provider after commit.
export async function quota(db, uid, date, maxTotal, feature, requestId, timeZone) {
  if (!Number.isSafeInteger(maxTotal) || maxTotal < 1) throw new Error('Missing weekly cap');
  const serviceWeek = weekOf(date, serviceZone);
  const requestedZone = deviceZone(timeZone);
  const user = createHash('sha256').update(uid).digest('hex');
  const totalRef = db.doc('glossaWeeks/' + serviceWeek);
  const userRef = db.doc('glossaAccounts/' + user);
  return db.runTransaction(async tx => {
    // Each UID shares one weekly balance across devices. The first reservation
    // pins the zone until Monday. Reading usage never writes or locks a zone.
    // Both document IDs are known up front. Keep the reads in the transaction
    // but avoid a second round trip between the pilot and Firestore.
    const [account, service] = await tx.getAll(userRef, totalRef);
    const previous = account.data();
    const state = previous && weekOf(date, previous.zone) <= previous.week ? previous : {
      zone: requestedZone, week: weekOf(date, requestedZone), search: 0, chat: 0, daily: 0, ids: []
    };
    const { week, zone } = state;
    const total = service.data()?.count ?? 0;
    if (!Number.isSafeInteger(total) || total < 0 || !Array.isArray(state.ids) ||
        Object.keys(limits).some(k => !Number.isInteger(state[k]) || state[k] < 0 || state[k] > limits[k])) {
      throw new Error('Invalid quota record');
    }
    if (requestId && state.ids.includes(requestId)) throw new Failure(409, 'duplicate_request');
    if (feature !== undefined) {
      if (!Object.hasOwn(limits, feature) || !requestId) throw new Failure(400, 'invalid_request');
      if (state[feature] >= limits[feature]) throw new Failure(429, 'feature_limit');
      if (total >= maxTotal) throw new Failure(429, 'service_limit');
      state[feature]++;
      state.ids.push(requestId);
      tx.set(userRef, state);
      tx.set(totalRef, { count: total + 1 });
    }
    const remaining = Object.fromEntries(Object.entries(limits).map(([k, n]) => [k, n - state[k]]));
    return { week, zone, limits, remaining, serviceLimitReached: total + Number(!!feature) >= maxTotal };
  });
}
