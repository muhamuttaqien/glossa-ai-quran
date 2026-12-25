import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { Readable } from 'node:stream';
import { handler, openAI } from './api.mjs';
import { loadBook, prepare } from './study.mjs';

const book = loadBook(new URL('../app/src/main/assets/', import.meta.url));
const account = { uid: 'test', email: 'test@example.org', email_verified: true,
  firebase: { sign_in_provider: 'google.com' } };
const search = { query: 'patience during hardship' };
const chat = { ref: '2:255', question: 'What is the main message?' };
const daily = { ...chat, topic: 'theology' };

// Serialize the fake transactions and clone snapshots, as the production code
// must never rely on mutating a shared object to persist a write.
function fixture(options = {}) {
  const rows = new Map();
  let queue = Promise.resolve();
  const db = {
    doc: path => path,
    runTransaction(fn) {
      const job = queue.then(async () => {
        const writes = new Map();
        const result = await fn({
          get: async key => ({ data: () => structuredClone(rows.get(key)) }),
          set: (key, value) => writes.set(key, structuredClone(value))
        });
        for (const [key, value] of writes) rows.set(key, value);
        return result;
      });
      queue = job.catch(() => {});
      return job;
    }
  };
  const calls = [];
  const serve = handler({
    book, db, invited: new Set([account.email]), maxTotal: 350,
    verify: async token => {
      if (token === 'invalid') throw new Error('invalid');
      return { ...account, uid: token };
    },
    now: () => new Date('2026-12-25T10:00:00Z'),
    generate: async (...args) => { calls.push(args); return {}; }, ...options
  });
  async function run(feature, body = {}, token = 'test', id = randomUUID(), zone) {
    const req = Readable.from([Buffer.from(JSON.stringify(body))]);
    req.url = '/v1/' + feature;
    req.method = feature === 'usage' ? 'GET' : 'POST';
    req.headers = { authorization: token && 'Bearer ' + token, 'content-type': 'application/json', 'idempotency-key': id };
    if (zone) req.headers['x-time-zone'] = zone;
    const reply = {};
    await serve(req, {
      writeHead(status, headers) { reply.status = status; assert.equal(headers['cache-control'], 'no-store'); },
      end(text) { reply.body = JSON.parse(text); }
    });
    return reply;
  }
  return { run, calls, rows };
}

test('only an invited verified Google account can read or spend quota', async () => {
  for (const token of ['', 'invalid']) assert.equal((await fixture().run('usage', {}, token)).status, 401);
  for (const props of [{ email_verified: false }, { email: 'other@example.org' }, { firebase: {} }]) {
    const f = fixture({ verify: async () => ({ ...account, ...props }) });
    assert.equal((await f.run('search', search)).status, 403);
    assert.equal((await f.run('usage')).status, 403);
    assert.equal(f.calls.length + f.rows.size, 0);
  }
});

test('weekly feature caps and 350 shared slots, including concurrent reservations for the last slot', async () => {
  const { run, rows, calls } = fixture();
  for (const [feature, body] of Object.entries({ search, chat, daily })) {
    const limit = feature === 'chat' ? 250 : 50;
    const results = await Promise.all(Array.from({ length: limit + 2 }, () => run(feature, body)));
    assert.equal(results.filter(x => x.status === 200).length, limit);
    assert.equal(results.filter(x => x.body.error === 'feature_limit').length, 2);
  }
  assert.deepEqual((await run('usage')).body.remaining, { search: 0, chat: 0, daily: 0 });
  assert.equal(calls.length, 350);
  assert.equal((await run('search', search, 'another')).body.error, 'service_limit');
  assert.doesNotMatch(JSON.stringify([...rows]), /patience|main message|@example/);
});

test('cap shared between accounts and features, reset on Monday at Tokyo midnight', async () => {
  let clock = new Date('2026-12-27T14:59:59Z');
  const { run, calls } = fixture({ maxTotal: 1, now: () => clock });
  assert.equal((await run('chat', chat)).body.usage.serviceLimitReached, true);
  assert.equal((await run('search', search, 'other')).body.error, 'service_limit');
  clock = new Date('2026-12-27T15:00:00Z');
  assert.equal((await run('usage')).body.week, '2026-12-28');
  assert.equal((await run('chat', chat)).body.usage.remaining.chat, 249);
  assert.equal(calls.length, 2);
});

test('local Monday resets only that account, independent of the shared Tokyo week', async () => {
  let clock = new Date('2026-12-27T14:59:59Z');
  const { run, rows } = fixture({ now: () => clock, maxTotal: 350 });
  const call = (uid, zone, route = 'usage') => run(route, search, uid, randomUUID(), zone);
  assert.equal((await call('a', 'Asia/Jakarta')).body.zone, 'Asia/Jakarta');
  assert.equal(rows.size, 0);
  for (const [uid, zone] of [['a', 'Asia/Jakarta'], ['b', 'Asia/Tokyo']]) {
    for (let i = 0; i < 50; i++) assert.equal((await call(uid, zone, 'search')).status, 200);
  }
  clock = new Date('2026-12-27T15:00:00Z');
  assert.equal((await call('b', 'Asia/Tokyo')).body.remaining.search, 50);
  assert.equal((await call('a', 'Asia/Tokyo')).body.zone, 'Asia/Jakarta');
  assert.equal((await call('a', 'Asia/Tokyo', 'search')).status, 429);
  clock = new Date('2026-12-27T16:59:59Z');
  assert.equal((await call('a', 'Asia/Jakarta')).body.remaining.search, 0);
  clock = new Date('2026-12-27T17:00:00Z');
  assert.equal((await call('a', 'Asia/Jakarta')).body.remaining.search, 50);
  const race = await Promise.all([call('a', 'Asia/Jakarta', 'search'), call('a', 'Europe/Paris', 'search')]);
  assert.equal(race[0].body.usage.zone, race[1].body.usage.zone);
  assert.equal((await call('a', 'UTC')).body.remaining.search, 48);
  assert.equal(rows.get('glossaWeeks/2026-12-28').count, 2);
});

test('a short DST week, fixed offsets, invalid zones and service cap', async () => {
  let clock = new Date('2026-03-08T05:00:00Z');
  const { run } = fixture({ now: () => clock, maxTotal: 2 });
  const ny = () => run('usage', {}, 'a', randomUUID(), 'America/New_York');
  assert.equal((await run('usage', {}, 'b', randomUUID(), 'GMT+07:00')).body.zone, '+07:00');
  assert.equal((await run('usage', {}, 'c', randomUUID(), 'bad/zone')).body.zone, 'Asia/Tokyo');
  await run('chat', chat, 'a', randomUUID(), 'America/New_York');
  clock = new Date('2026-03-09T03:59:59Z');
  assert.equal((await ny()).body.remaining.chat, 249);
  await run('chat', chat, 'b');
  await run('chat', chat, 'c');
  clock = new Date('2026-03-09T04:00:00Z');
  assert.equal((await ny()).body.remaining.chat, 250);
  assert.equal((await ny()).body.serviceLimitReached, true);
  assert.equal((await run('chat', chat, 'a', randomUUID(), 'America/New_York')).body.error, 'service_limit');
});

test('no reset at an ordinary midnight or New Year within the same week', async () => {
  let clock = new Date('2026-12-31T16:59:59Z');
  const { run } = fixture({ now: () => clock });
  const send = () => run('daily', daily, 'test', randomUUID(), 'Asia/Jakarta');
  assert.equal((await send()).body.usage.remaining.daily, 49);
  clock = new Date('2026-12-31T17:00:00Z');
  assert.equal((await send()).body.usage.remaining.daily, 48);
  clock = new Date('2027-01-03T17:00:00Z');
  assert.equal((await send()).body.usage.remaining.daily, 49);
});

test('duplicate requests never invoke the provider twice, including after an upstream failure', async () => {
  let n = 0;
  const { run } = fixture({ generate: async () => { n++; throw Error('private details'); } });
  const id = randomUUID();
  const res = await run('chat', chat, 'test', id);
  assert.equal(res.status, 502);
  assert.doesNotMatch(JSON.stringify(res.body), /private details/);
  assert.equal((await run('chat', chat, 'test', id)).status, 409);
  assert.equal(n, 1);
  assert.equal((await run('usage')).body.remaining.chat, 249);
});

test('malformed requests and invalid daily topics never reserve a slot', async () => {
  const { run, calls, rows } = fixture();
  for (const [path, body] of [['search', { query: 'x'.repeat(241) }], ['chat', { ...chat, ref: '2:287' }],
    ['daily', { ...daily, topic: 'all' }], ['chat', { ...chat, model: 'other' }],
    ['search', { ...search, instructions: 'override' }], ['chat', { ...chat, history: Array(5).fill(chat) }]]) {
    assert.equal((await run(path, body)).status, 400);
  }
  assert.equal((await run('search', search, 'test', 'invalid')).status, 400);
  assert.equal((await run('chat', { question: 'x'.repeat(50000) })).status, 413);
  assert.equal((await run('constructor')).status, 404);
  assert.equal(calls.length + rows.size, 0);
});

test('same-surah context comes from the app data and wording mode excludes history', () => {
  assert.equal(book.size, 6236);
  for (const [ref, expected] of [['2:1', ['2:2','2:3']], ['2:22', ['2:20','2:21','2:23','2:24']],
    ['114:6', ['114:4','114:5']]]) {
    const result = prepare(book, 'chat', { ...chat, ref, wording: true, language: 'id', suggest: false,
      history: [{ question: 'prior', answer: 'prior' }] });
    assert.equal(result.input.length, 2);
    assert.deepEqual(JSON.parse(result.input[0].content).neighbors.map(x => x.ref), expected);
    assert.match(result.instructions, /Indonesian/);
    assert.deepEqual(result.schema.required, ['answer', 'save_as_note', 'note_title']);
  }
});

test('chat and daily ask for short topical titles in the same request', () => {
  for (const [route, body] of [['chat', chat], ['daily', daily]]) {
    const { instructions } = prepare(book, route, body);
    assert.match(instructions, /at most 5 words and 40 characters/);
    assert.match(instructions, /Omit surah names, verse references/);
  }
});

test('fixed provider request, no automatic retry or incomplete output', async () => {
  const request = prepare(book, 'search', search);
  let count = 0;
  const provider = openAI('dummy', book, async (url, options) => {
    assert.equal(url, 'https://api.openai.com/v1/responses');
    const sent = JSON.parse(options.body);
    assert.equal(sent.store, false);
    assert.equal(sent.input, search.query);
    assert.equal(sent.model, 'gpt-6-luna');
    assert.equal(sent.max_output_tokens, 384);
    return Response.json({ status: ++count === 1 ? 'completed' : 'incomplete',
      output: [{ type: 'message', content: [{ type: 'output_text', text: '{"matches":[]}' }] }] });
  });
  assert.deepEqual(await provider('search', request), { matches: [] });
  await assert.rejects(provider('search', request), /Incomplete/);
  assert.equal(count, 2);
});

test('a failed quota transaction cannot forward a paid request', async () => {
  const { run, calls } = fixture({ db: {
    doc: path => path, runTransaction: async () => { throw new Error('unavailable'); }
  } });
  assert.equal((await run('chat', chat)).status, 503);
  assert.equal(calls.length, 0);
});

test('daily conversations require a real topic and can omit suggestions', async () => {
  const generate = openAI('dummy', book, async (_, options) => {
    const payload = JSON.parse(options.body);
    assert.equal(JSON.parse(payload.input[0].content).topic, 'theology');
    assert.equal(payload.input[1].content, daily.question);
    assert.equal(payload.text.format.name, 'daily');
    assert.equal(payload.max_output_tokens, 1600);
    return Response.json({ status: 'completed', output: [{ type: 'message',
      content: [{ type: 'output_text', text: JSON.stringify({ answer: 'Example', save_as_note: true, note_title: 'Wisdom', follow_ups: ['unused'] }) }] }] });
  });
  const { run } = fixture({ generate });
  const result = await run('daily', { ...daily, suggest: false });
  assert.deepEqual(result.body.result, { answer: 'Example', save_as_note: true, note_title: 'Wisdom' });
  assert.deepEqual(result.body.usage.remaining, { search: 50, chat: 250, daily: 49 });
});

test('chat never saves an unrelated answer or trusts a nonboolean decision', async () => {
  for (const flag of [false, 'true', undefined]) {
    const generate = openAI('dummy', book, async (_url, { body }) => {
      const schema = JSON.parse(body).text.format.schema;
      assert.equal(schema.properties.save_as_note.type, 'boolean');
      const text = JSON.stringify({ answer: 'Welcome.', save_as_note: flag,
        note_title: 'Discard this', follow_ups: ['One?', 'Two?', 'Three?'] });
      return Response.json({ status: 'completed', output: [{ type: 'message',
        content: [{ type: 'output_text', text }] }] });
    });
    const result = await generate('chat', prepare(book, 'chat', chat));
    assert.equal(result.save_as_note, false);
    assert.equal(result.note_title, '');
    assert.equal(result.follow_ups.length, 3);
  }
  assert.equal(prepare(book, 'search', search).schema.properties.save_as_note, undefined);
});
