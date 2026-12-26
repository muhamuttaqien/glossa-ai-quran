import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { Readable } from 'node:stream';
import { ground, resolveClaims } from './grounding.mjs';
import { requestedWorks, rank, dimensions } from './tafsir.mjs';
import { chunks } from './build-tafsir.mjs';
import { handler, openAI } from './api.mjs';
import { loadBook, prepare } from './study.mjs';

const book = loadBook(new URL('../app/src/main/assets/', import.meta.url));
const account = { uid: 'test', email: 'test@example.org', email_verified: true,
  firebase: { sign_in_provider: 'google.com' } };
const search = { query: 'patience during hardship' };
const chat = { ref: '2:255', question: 'What is the main message?' };
const daily = { ...chat, topic: 'theology' };
const suggestions = { arabic_wording: 'Why use this verb form?', main_message: 'What is the central lesson?' };
const ordered = [suggestions.main_message, suggestions.arabic_wording];

// Synthetic commentary only. No private text or database in CI.
const example = { id: 'T1', workId: 60, work: 'Al-Tabari', source: '2:255', anchor: '2:255',
  offset: 0, excerpt: '﴿عبارة للاختبار﴾ نص تجريبي للمراجعة.', rule: 'source', note: null };
const index = { retrieve: () => [example] };
const claims = [{ statement: 'Example', citations: ['T1.1'] }];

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
          getAll: async (...keys) => {
            assert.equal(keys.length, 2);
            assert.match(keys[0], /^glossaAccounts\//);
            assert.match(keys[1], /^glossaWeeks\//);
            return keys.map(key => ({ data: () => structuredClone(rows.get(key)) }));
          },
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
    book, db, index, invited: new Set([account.email]), maxTotal: 350,
    verify: async token => {
      if (token === 'invalid') throw new Error('invalid');
      return { ...account, uid: token };
    },
    now: () => new Date('2026-12-25T10:00:00Z'),
    generate: async (...args) => { calls.push(args); return {}; }, ...options
  });
  async function run(feature, body = {}, token = 'test', id = randomUUID(), zone, searchMode) {
    const req = Readable.from([Buffer.from(JSON.stringify(body))]);
    req.url = '/v1/' + feature;
    req.method = feature === 'usage' ? 'GET' : 'POST';
    req.headers = { authorization: token && 'Bearer ' + token, 'content-type': 'application/json', 'idempotency-key': id };
    if (zone) req.headers['x-time-zone'] = zone;
    if (searchMode) req.headers['x-glossa-search'] = searchMode;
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

test('chat and daily get commentary as context for a connected explanation in one request', () => {
  for (const [route, data] of [['chat', chat], ['daily', daily]]) {
    const body = { ...data, language: 'id', question: 'Apa pesan utamanya?' };
    const request = ground(prepare(book, route, body), body, index);
    const context = JSON.parse(request.input[0].content);
    assert.equal(context.ref, body.ref);
    assert.equal(context.topic, body.topic);
    assert.equal(context.evidence[0].parts.find(p => p.key === 'T1.1').text.trim(), 'نص تجريبي للمراجعة.');
    assert.equal(request.input.at(-1).content, body.question);
    assert.match(request.instructions, /80–130 words/);
    assert.match(request.instructions, /everyday language/);
    assert.match(request.instructions, /without direct quotations/);
    assert.match(request.instructions, /Indonesian/);
    assert.doesNotMatch(request.instructions, /brief claims|entire reply concise/);
    const paragraphs = ['First idea. An explanation.', 'A related detail. Its significance.'];
    const result = resolveClaims({ claims: paragraphs.map(statement => ({ statement, citations: ['T1.1'] })) }, request);
    assert.equal(result.answer, paragraphs.map(p => p + ' [T1]').join('\n\n'));
    assert.equal(result.references.length, 1);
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

test('concept mode makes one query-only call and returns no verses or chat context', async () => {
  const query = 'knowledge urgency';
  const plan = { intent: 'importance of seeking knowledge', primary_concepts: ['increase knowledge'],
    secondary_concepts: ['teaching'], related_concepts: ['understanding'] };
  const calls = [];
  const generate = openAI('dummy', book, async (_, options) => {
    calls.push(JSON.parse(options.body));
    return Response.json({ status: 'completed', output: [{ type: 'message',
      content: [{ type: 'output_text', text: JSON.stringify(plan) }] }] });
  });
  const { run } = fixture({ index: undefined, generate });
  const reply = await run('search', { query }, 'test', randomUUID(), 'UTC', 'concepts-v1');
  assert.equal(reply.status, 200);
  assert.deepEqual(reply.body.result, plan);
  assert.equal(reply.body.usage.remaining.search, 49);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].input, query);
  const schema = calls[0].text.format.schema;
  assert.deepEqual(schema.required, Object.keys(plan));
  assert.equal(schema.properties.primary_concepts.maxItems, 6);
  assert.equal(schema.additionalProperties, false);
  assert.match(calls[0].instructions, /Never output verse numbers/);
  assert.equal(prepare(book, 'search', search).schema.properties.matches.maxItems, 5);
});

test('rejects malformed or partial search plans, accepts an explicit miss', async () => {
  const request = prepare(book, 'search', search, true);
  const miss = { intent: '', primary_concepts: [], secondary_concepts: [], related_concepts: [] };
  const respond = (result, status = 'completed') => openAI('dummy', book, async () =>
    Response.json({ status, output: [{ type: 'message',
      content: [{ type: 'output_text', text: JSON.stringify(result) }] }] }))('search', request);
  assert.deepEqual(await respond(miss), miss);
  await assert.rejects(respond(miss, 'incomplete'), /Incomplete/);
  for (const bad of [{ ...miss, matches: [] }, { ...miss, intent: 'patience' },
    { ...miss, related_concepts: ['unrelated'] }, { ...miss, primary_concepts: [false] },
    { ...miss, intent: 'test', primary_concepts: Array(7).fill('test') },
    { ...miss, intent: 'test', primary_concepts: ['x'.repeat(65)] }]) {
    await assert.rejects(respond(bad), /Invalid search plan/);
  }
});

test('paraphrase search keeps usable references from a mixed response in ranked order', async () => {
  const query = 'dunia tempat senda gurau belaka';
  const request = prepare(book, 'search', { query });
  const first = { ref: '29:64', cue: 'إلا لهو ولعب' };
  const second = { ref: '6:32', cue: 'إلا لعب ولهو' };
  const invalid = [{ ref: '115:1', cue: 'لعب ولهو' }, { ref: '2:1', cue: '' }];
  const respond = matches => openAI('dummy', book, async (_, options) => {
    const sent = JSON.parse(options.body);
    assert.equal(sent.input, query);
    assert.match(sent.instructions, /paraphrases.*closest first/);
    const text = JSON.stringify({ matches });
    return Response.json({ status: 'completed',
      output: [{ type: 'message', content: [{ type: 'output_text', text }] }] });
  })('search', request);
  assert.deepEqual(await respond([first, ...invalid, second]), { matches: [first, second] });
  await assert.rejects(respond(invalid), /Invalid matches/);
  await assert.rejects(respond(Array(6).fill(first)), /Invalid matches/);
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
      content: [{ type: 'output_text', text: JSON.stringify({ claims, reflection: '', save_as_note: true, note_title: 'Wisdom', follow_ups: ['unused'] }) }] }] });
  });
  const { run } = fixture({ generate });
  const result = await run('daily', { ...daily, suggest: false });
  const { note, ...citation } = example;
  assert.deepEqual(result.body.result, { answer: 'Example [T1]', save_as_note: true, note_title: 'Wisdom',
    grounding: 'tafsir', references: [{ ...citation, ref: daily.ref }] });
  assert.deepEqual(result.body.usage.remaining, { search: 50, chat: 250, daily: 49 });
});

test('chat and daily ask once for the main message and Arabic wording, in that order', async () => {
  for (const [feature, input] of [['daily', daily], ['chat', chat]]) {
    const request = ground(prepare(book, feature, input), input, index);
    const fields = request.schema.properties.follow_ups;
    assert.equal(fields.type, 'object');
    assert.deepEqual(fields.required, ['main_message', 'arabic_wording']);
    assert.equal(fields.additionalProperties, false);
    assert.match(request.instructions, /main_message.*arabic_wording/);
    assert.equal(prepare(book, feature, { ...input, suggest: false }).schema.properties.follow_ups, undefined);
    let count = 0;
    const generate = openAI('dummy', book, async () => {
      count++;
      const text = JSON.stringify({ claims, reflection: '', follow_ups: suggestions });
      return Response.json({ status: 'completed', output: [{ type: 'message', content: [{ type: 'output_text', text }] }] });
    });
    assert.deepEqual((await generate(feature, request)).follow_ups, ordered);
    assert.equal(count, 1);
  }
});

test('chat never saves an unrelated answer or trusts a nonboolean decision', async () => {
  for (const flag of [false, 'true', undefined]) {
    const generate = openAI('dummy', book, async (_url, { body }) => {
      const schema = JSON.parse(body).text.format.schema;
      assert.equal(schema.properties.save_as_note.type, 'boolean');
      const text = JSON.stringify({ claims, reflection: '', save_as_note: flag,
        note_title: 'Discard this', follow_ups: suggestions });
      return Response.json({ status: 'completed', output: [{ type: 'message',
        content: [{ type: 'output_text', text }] }] });
    });
    const result = await generate('chat', ground(prepare(book, 'chat', chat), chat, index));
    assert.equal(result.save_as_note, false);
    assert.equal(result.note_title, '');
    assert.deepEqual(result.follow_ups, ordered);
  }
  assert.equal(prepare(book, 'search', search).schema.properties.save_as_note, undefined);
});

test('local retrieval is verse-scoped and respects editorial constraints', () => {
  const vector = new Int8Array(dimensions);
  const rows = [{ ...example, vector, rule: 'withhold' },
    { ...example, vector, workId: 40, rule: 'lexical', note: 'Only تجريبي.' },
    ...['2:254', '2:255'].map(anchor => ({ ...example, vector, workId: 30, rule: 'split', anchor }))];
  const find = q => rank(rows, 'example', q, () => undefined);
  assert.deepEqual(find('Al-Tabari'), []);
  assert.deepEqual(find('Al-Baghawi'), []);
  assert.equal(find('Arti kata menurut Al-Baghawi')[0].rule, 'lexical');
  assert.deepEqual(find('Ibn Kathir').map(s => s.anchor), ['2:254', '2:255']);
  assert.deepEqual(requestedWorks('Ibn Katsir, ابن عاشور, البغوي, الطبري, Al-Razi, Abu Hayyan'),
    [30, 36, 40, 60, 1195, 1275]);
  assert.deepEqual(requestedWorks('البحر'), []);
  const text = 'نص تجريبي، '.repeat(100);
  const parts = [...chunks(text)];
  assert.equal(parts.map(s => s.excerpt).join(''), text);
  assert.ok(parts.every(s => s.excerpt.length <= 460 && text.startsWith(s.excerpt, s.offset)));
});

test('the three main-message starters rank the selected verse without rewriting the conversation', () => {
  const ref = '2:26';
  const history = [{ question: 'Earlier topic?', answer: 'Earlier answer.' }];
  for (const question of ['what is the main message of this ayah', 'What is the main message of this ayah?',
    'Apa pesan utama ayat ini?', 'ما المعنى الرئيس لهذه الآية؟', 'What is the main message of this ayah about guidance?']) {
    const body = { ref, question, history };
    let query;
    const req = ground(prepare(book, 'chat', body), body, {
      retrieve: (...args) => { query = args[2]; return []; }
    });
    assert.equal(query, question.includes('guidance') ? question + ' Earlier topic?' : book.get(ref).arabic);
    assert.equal(req.input.at(-1).content, question);
    assert.equal(req.input[1].content, history[0].question);
  }
});

test('a transient index fault preserves verse context and does not cache the outage', async () => {
  const events = [];
  let attempts = 0;
  const f = fixture({ index: { retrieve() {
    if (++attempts === 1) throw Error('private data');
    return [example];
  } }, report: e => events.push(e), generate: async (_, req) => {
    const context = JSON.parse(req.input[0].content);
    assert.equal(context.arabic, book.get(chat.ref).arabic);
    assert.equal(context.evidence.length, attempts - 1);
    return { supplemented: true, answer: 'Explanation' };
  } });
  assert.equal((await f.run('chat', chat)).body.usage.remaining.chat, 249);
  assert.equal((await f.run('chat', chat)).body.usage.remaining.chat, 248);
  assert.equal(attempts, 2);
  assert.deepEqual(events, [{ event: 'retrieval_failed', feature: 'chat' }]);
});

test('missing index keeps the public smoke image closed for study but not search', async () => {
  const closed = fixture({ index: undefined });
  assert.equal((await closed.run('chat', chat)).body.error, 'knowledge_unavailable');
  assert.equal((await closed.run('search', search)).status, 200);
  assert.equal(closed.calls.length, 1);
  await assert.rejects(openAI('dummy', book, () => assert.fail())('chat', prepare(book, 'chat', chat)),
    /Missing tafsir retrieval/);
});

test('chat and daily can explain an ayah in one call without citing unsupported sources', async () => {
  for (const [feature, input] of [['chat', chat], ['daily', daily]]) {
    for (const rows of [[], [{ ...example, rule: 'parallel' }], [{ ...example, excerpt: '﴿عبارة للاختبار﴾' }]]) {
      let count = 0;
      const answer = 'The ayah draws attention to God’s care for creation.';
      const generate = openAI('dummy', book, async (_, options) => {
        count++;
        const { input: turns, instructions, text: format } = JSON.parse(options.body);
        const context = JSON.parse(turns[0].content);
        assert.equal(context.arabic, book.get(input.ref).arabic);
        assert.equal(context.neighbors.length, 4);
        assert.deepEqual(context.evidence, []);
        assert.match(instructions, /well-established general knowledge/);
        assert.match(instructions, /Skip stock refusals/);
        assert.match(instructions, /without attributing any view/);
        const schema = format.format.schema.properties.claims;
        assert.equal(schema.minItems, 1);
        assert.deepEqual(schema.items.required, ['statement']);
        const text = JSON.stringify({ claims: [{ statement: answer }], reflection: '',
          follow_ups: suggestions, save_as_note: true, note_title: 'Care for creation' });
        return Response.json({ status: 'completed', output: [{ type: 'message', content: [{ type: 'output_text', text }] }] });
      });
      const { run } = fixture({ generate, index: { retrieve: () => rows } });
      const response = await run(feature, input);
      assert.equal(response.status, 200);
      assert.deepEqual(response.body.result, { answer, references: [], supplemented: true,
        save_as_note: true, note_title: 'Care for creation', follow_ups: ordered });
      assert.equal(response.body.usage.remaining[feature], feature === 'chat' ? 249 : 49);
      assert.deepEqual((await run(feature, input)).body, response.body);
      assert.equal(count, 1);
    }
  }
});

test('partial commentary and independent explanation remain separate, including named works', () => {
  const body = { ...chat, language: 'id', question: 'Al-Tabari dan Al-Baghawi?' };
  const req = ground(prepare(book, 'chat', body), body, index);
  assert.match(req.instructions, /Indonesian/);
  assert.match(req.instructions, /Use relevant tafsir first/);
  const general = { statement: 'Penjelasan tambahan.', citations: [] };
  const mixed = resolveClaims({ claims: [...claims, general] }, req);
  assert.equal(mixed.answer, 'Example [T1]\n\nPenjelasan tambahan.');
  assert.deepEqual(mixed.references.map(r => r.workId), [60]);
  assert.equal(mixed.supplemented, true);
  assert.equal(mixed.grounding, 'tafsir');
  const independent = resolveClaims({ claims: [general] }, req);
  assert.equal(independent.grounding, undefined);
  assert.deepEqual(independent.references, []);
  assert.equal(independent.answer, general.statement);
  for (const statement of ['Menurut Al-Baghawi', 'Menurut Al-Tabari', 'Forged [T1]', 'https://invalid.example']) {
    assert.throws(() => resolveClaims({ claims: [...claims, { statement, citations: [] }] }, req));
  }
  const language = { ...chat, wording: true, suggest: false };
  const grammar = ground(prepare(book, 'chat', language), language, { retrieve: () => [] });
  assert.match(grammar.instructions, /No reflection or translation/);
  assert.equal(grammar.schema.properties.follow_ups, undefined);
  assert.throws(() => resolveClaims({ claims }, grammar));
  assert.throws(() => resolveClaims({ claims: [{ statement: 'According to Al-Tabari' }] }, grammar));
});

test('grounded responses come from one call, cached only for the same user and first turn', async () => {
  const requests = [];
  let ms = Date.parse('2026-12-25T10:00:00Z');
  const generate = openAI('dummy', book, async (_, options) => {
    requests.push(JSON.parse(options.body));
    return Response.json({ status: 'completed', output: [{ type: 'message', content: [{ type: 'output_text',
      text: JSON.stringify({ claims, reflection: 'Consider this.', follow_ups: suggestions,
        save_as_note: true, note_title: 'Topic' }) }] }] });
  });
  const { run, rows } = fixture({ generate, now: () => new Date(ms) });
  const id = randomUUID();
  const first = await run('chat', chat, 'test', id);
  assert.equal(first.body.result.answer, 'Example [T1]\n\nAI reflection\nConsider this.');
  assert.equal(first.body.result.references[0].excerpt, example.excerpt);
  assert.deepEqual(first.body.result.follow_ups, ordered);
  assert.equal(first.body.result.note_title, 'Topic');
  assert.equal(JSON.parse(requests[0].input[0].content).evidence[0].id, 'T1');
  assert.deepEqual(requests[0].text.format.schema.properties.claims.items.properties.citations.items.enum, ['T1.1']);
  assert.equal((await run('chat', chat, 'test', id)).status, 409);
  assert.deepEqual((await run('chat', chat)).body, first.body);
  assert.equal(requests.length, 1);
  await run('chat', chat, 'other');
  await run('chat', { ...chat, language: 'id' });
  await run('daily', daily);
  await run('chat', { ...chat, history: [{ question: 'older', answer: 'a'.repeat(2400) }, { question: 'last', answer: 'last' }] });
  assert.equal(requests.at(-1).input.length, 4);
  assert.equal(requests.at(-1).input[1].content, 'last');
  assert.equal(requests.length, 5);
  ms += 16 * 60000;
  await run('chat', chat);
  assert.equal(requests.length, 6);
  assert.doesNotMatch(JSON.stringify([...rows]), /Consider this|main message|Topic/);
});

test('false citations and incomplete split evidence never reach the reader', async () => {
  const req = ground(prepare(book, 'chat', chat), chat, index);
  const resolve = (citations, statement = 'Example', request = req) =>
    resolveClaims({ claims: [{ statement, citations }] }, request);
  const citation = claims[0].citations[0];
  for (const bad of ['T2.1', 'T1.0', 'T1.2', 'T1', { id: 'T1', quote: 'عبارة للاختبار' },
    { id: 'T1', quote: 'نص غير موجود' }]) assert.throws(() => resolve([bad]));
  for (const quote of ['عبارة للاختبار', 'نص غير موجود']) {
    const spans = new Map([[citation, { id: 'T1', quote }]]);
    assert.throws(() => resolve([citation], 'Example', { ...req, spans }));
  }
  assert.throws(() => resolve([citation], 'Forged [T1]'));
  assert.throws(() => resolve([citation], 'According to Ibn Kathir'));
  assert.throws(() => resolve([citation], 'https://invalid.example'));
  assert.throws(() => resolve([citation], 'Example', { ...req, requested: [40] }));
  assert.throws(() => resolve([citation], 'Example', { ...req, evidence: [{ ...example, rule: 'split' }] }));
  assert.throws(() => resolveClaims({ claims, reflection: 'Additional content' }, { ...req, wording: true }));
  assert.throws(() => resolveClaims({ claims: [], save_as_note: true }, req));
  const lexical = { ...example, rule: 'lexical', excerpt: 'كَلِمَةٌ﴾ شرح' };
  const gloss = ground(prepare(book, 'chat', chat), chat, { retrieve: () => [lexical] });
  assert.equal(resolve(['T1.1'], 'A gloss', gloss).references[0].rule, 'lexical');
  let calls = 0;
  const generate = openAI('dummy', book, async () => {
    calls++;
    return Response.json({ status: 'completed', output: [{ type: 'message', content: [{ type: 'output_text',
      text: JSON.stringify({ claims: [{ statement: 'Example', citations: ['T2.1'] }] }) }] }] });
  });
  const f = fixture({ generate });
  assert.equal((await f.run('chat', chat)).status, 502);
  assert.equal(calls, 1);
});

test('2:26 keeps only the independent answer when its supporting paragraph fails checks', async () => {
  const body = { ref: '2:26', question: 'What is the main message of this ayah?' };
  const overview = 'Even a tiny creature can carry an important lesson.';
  for (const valid of [true, false]) {
    let count = 0;
    const generate = openAI('dummy', book, async (_, opts) => {
      count++;
      assert.equal(JSON.parse(opts.body).text.format.schema.required[0], 'overview');
      const text = JSON.stringify({ overview, claims: valid ? claims : [{ statement: 'Unverified', citations: ['T9.1'] }],
        reflection: '', save_as_note: true, note_title: 'A lesson', follow_ups: suggestions });
      return Response.json({ status: 'completed', output: [{ type: 'message', content: [{ type: 'output_text', text }] }] });
    });
    const { run } = fixture({ generate, index: { retrieve: () => [{ ...example, source: body.ref, anchor: body.ref }] } });
    const { result, usage } = (await run('chat', body)).body;
    assert.equal(count, 1);
    assert.equal(usage.remaining.chat, 249);
    assert.equal(result.supplemented, true);
    if (valid) {
      assert.equal(result.answer, overview + '\n\nExample [T1]');
      assert.equal(result.grounding, 'tafsir');
      assert.equal(result.references[0].ref, body.ref);
      assert.deepEqual(result.follow_ups, ordered);
      assert.equal(result.save_as_note, true);
    } else {
      assert.deepEqual(result, { answer: overview, references: [], supplemented: true, save_as_note: false, note_title: '' });
    }
  }
});

test('keep verified paragraphs when optional fields fail, without reusing discarded metadata', async () => {
  const overview = 'A complete opening.';
  const full = JSON.stringify({ overview, claims, reflection: 'Unverified [T9]', follow_ups: suggestions,
    save_as_note: true, note_title: 'Discard this' });
  const partial = full.slice(0, full.indexOf('Unverified') + 2);
  for (const [feature, body] of [['chat', chat], ['daily', daily]]) {
    for (const text of [full, partial, partial.replace('T1.1', 'T9.1')]) {
      let count = 0;
      const generate = openAI('dummy', book, async () => {
        count++;
        return Response.json({ status: text === full ? 'completed' : 'incomplete',
          incomplete_details: { reason: 'max_output_tokens' },
          output: [{ type: 'message', content: [{ type: 'output_text', text }] }] });
      });
      const { run } = fixture({ generate });
      const { result, usage } = (await run(feature, body)).body;
      assert.equal(count, 1);
      assert.equal(usage.remaining[feature], usage.limits[feature] - 1);
      assert.equal(result.save_as_note, false);
      assert.equal(result.note_title, '');
      assert.equal(result.follow_ups, undefined);
      if (text.includes('T9.1')) {
        assert.equal(result.answer, overview);
        assert.deepEqual(result.references, []);
      } else {
        assert.equal(result.answer, overview + '\n\nExample [T1]');
        assert.equal(result.grounding, 'tafsir');
        assert.equal(result.references[0].ref, body.ref);
      }
    }
  }
});

test('only a complete independent opening survives truncated claims, never a refusal or fabricated attribution', async () => {
  const req = ground(prepare(book, 'daily', daily), daily, index);
  const overview = 'A complete explanation with a "quoted" term.';
  const partial = JSON.stringify({ overview, claims }).slice(0, -10);
  const call = (text, reason = 'max_output_tokens', type = 'output_text') =>
    openAI('dummy', book, async () => Response.json({ status: 'incomplete', incomplete_details: { reason },
      output: [{ type: 'message', content: [{ type, text }] }] }))('daily', req);
  assert.deepEqual(await call(partial),
    { answer: overview, references: [], supplemented: true, save_as_note: false, note_title: '' });
  for (const text of ['{"overview":"Too short', '{"overview":"Forged [T1]",', '{"overview":"Al-Tabari says",',
    '{"overview":"https://example.org",', '{"overview":"",', '{"other":{"overview":"Wrong field",']) {
    await assert.rejects(call(text), /Incomplete/);
  }
  await assert.rejects(call(partial, 'content_filter'), /Incomplete/);
  await assert.rejects(call(partial, 'max_output_tokens', 'refusal'), /Incomplete/);
});

test('daily citations select exact marked commentary without reproducing or exposing model quotes', () => {
  const excerpt = 'بداية﴾ ﴿عبارة للاختبار﴾ ' + 'شَرْحٌ تَجْرِيبِيٌّ، '.repeat(14) + '﴿نهاية';
  const req = ground(prepare(book, 'daily', daily), daily, { retrieve: () => [{ ...example, excerpt }] });
  const [{ parts }] = JSON.parse(req.input[0].content).evidence;
  assert.equal(parts.map(p => p.text ?? p).join(''), excerpt);
  const keys = req.schema.properties.claims.items.properties.citations.items.enum;
  assert.ok(keys.length >= 2);
  assert.deepEqual(keys, parts.filter(p => p.key).map(p => p.key));
  for (const key of keys) {
    const { quote } = req.spans.get(key);
    assert.ok(excerpt.includes(quote) && quote.length <= 180);
    assert.doesNotMatch(quote, /بداية|عبارة|نهاية/);
    const answer = resolveClaims({ claims: [{ statement: 'Example', citations: [key] }] }, req);
    assert.equal(answer.answer, 'Example [T1]');
    assert.equal(answer.references[0].excerpt, excerpt);
  }
});

test('a short fragment provides no keys and cannot fabricate citations', () => {
  for (const excerpt of ['﴿عبارة للاختبار﴾', 'داخل﴾ قصر ﴿كلمة', '123456789']) {
    const req = ground(prepare(book, 'daily', daily), daily, { retrieve: () => [{ ...example, excerpt }] });
    assert.equal(req.spans.size, 0);
    assert.equal(req.schema.properties.claims.items.properties.citations, undefined);
    assert.throws(() => resolveClaims({ claims }, req));
  }
});

test('generation diagnostics distinguish stages without leaking requests or charging twice', async () => {
  const sensitive = 'private user data';
  const result = text => Response.json({ status: 'completed', output: [
    { type: 'message', content: [{ type: 'output_text', text }] }
  ] });
  for (const [stage, response] of [
    ['network', () => { throw Error(sensitive); }],
    ['provider_http', () => new Response(sensitive, { status: 429 })],
    ['response', () => new Response(sensitive)],
    ['incomplete', () => Response.json({ status: 'incomplete' })],
    ['format', () => result(sensitive)],
    ['validation', () => result(JSON.stringify({ claims: [{ statement: sensitive, citations: ['T99'] }] }))]
  ]) {
    const events = [];
    let calls = 0;
    const f = fixture({
      report: event => events.push(event),
      generate: openAI(sensitive, book, async () => { calls++; return response(); })
    });
    const res = await f.run('chat', { ...chat, question: sensitive });
    assert.equal(res.status, 502);
    assert.equal(res.body.error, 'generation_failed');
    assert.equal(res.body.usage.remaining.chat, 249);
    assert.equal(calls, 1);
    assert.deepEqual(events, [{ event: 'generation_failed', feature: 'chat', stage,
      ...(stage === 'provider_http' ? { providerStatus: 429 } : {}) }]);
    assert.ok(!JSON.stringify(res.body).includes(sensitive));
  }
});
