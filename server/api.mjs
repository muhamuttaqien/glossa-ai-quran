import { Failure, limits, quota } from './quota.mjs';
import { createHash } from 'node:crypto';
import { ground, resolveClaims } from './grounding.mjs';
import { prepare } from './study.mjs';

const maxBytes = 48 * 1024;

function expire(cache, key, until, ttl) {
  setTimeout(() => {
    if (cache.get(key)?.until === until) cache.delete(key);
  }, ttl).unref();
}

async function parseBody(req) {
  if (req.headers['content-type']?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    throw new Failure(415, 'json_required');
  }
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > maxBytes) throw new Failure(413, 'too_large');
    chunks.push(chunk);
  }
  try { return JSON.parse(Buffer.concat(chunks).toString()); }
  catch { throw new Failure(400, 'invalid_json'); }
}

export function handler({ book, db, verify, invited, maxTotal, generate, index, now = () => new Date() }) {
  // Process-local and account scoped. An index rollout always starts with an empty cache.
  const cache = new Map();
  return async (req, res) => {
    function send(code, result) {
      res.writeHead(code, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' });
      res.end(JSON.stringify(result));
    }
    try {
      const reading = req.method === 'GET' && req.url === '/v1/usage';
      const feature = req.url.slice(4);
      if (!reading && !(req.method === 'POST' && req.url.startsWith('/v1/') && Object.hasOwn(limits, feature))) {
        throw new Failure(404, 'not_found');
      }
      const token = /^Bearer ([^\s,]+)$/.exec(req.headers.authorization ?? '')?.[1];
      if (!token) throw new Failure(401, 'sign_in_required');
      let user;
      try { user = await verify(token); }
      catch { throw new Failure(401, 'sign_in_required'); }
      if (!user.uid || user.firebase?.sign_in_provider !== 'google.com' || user.email_verified !== true ||
          !user.email || !invited.has(user.email.toLowerCase())) throw new Failure(403, 'invite_required');

      const usageFor = (route, id) => quota(db, user.uid, now(), maxTotal, route, id, req.headers['x-time-zone']);
      if (reading) return send(200, await usageFor());
      const id = req.headers['idempotency-key'];
      if (!/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/.test(id ?? '')) {
        throw new Failure(400, 'request_id_required');
      }
      const body = await parseBody(req);
      let request = prepare(book, feature, body);
      let cacheKey;
      if (feature !== 'search') {
        if (!index) throw new Failure(503, 'knowledge_unavailable');
        if (!body.history?.length) {
          cacheKey = createHash('sha256').update(JSON.stringify([user.uid, feature, body])).digest('hex');
          const hit = cache.get(cacheKey);
          if (hit && hit.until > now().getTime()) {
            return send(200, { result: hit.result, usage: await usageFor(undefined, id) });
          }
        }
        request = ground(request, body, index);
        if (request.refusal) return send(200, { result: request.refusal, usage: await usageFor(undefined, id) });
      }
      const usage = await usageFor(feature, id);
      // Reserve before dispatch. Never retry a potentially billable call.
      try {
        const result = await generate(feature, request);
        if (cacheKey && result.grounding === 'tafsir') {
          const ttl = 15 * 60000;
          const entry = { result, until: now().getTime() + ttl };
          cache.set(cacheKey, entry);
          // Avoid retaining the result inside the timer if its entry is evicted earlier.
          expire(cache, cacheKey, entry.until, ttl);
          if (cache.size > 32) cache.delete(cache.keys().next().value);
        }
        send(200, { result, usage });
      } catch {
        send(502, { error: 'generation_failed', usage });
      }
    } catch (e) {
      if (e instanceof Failure) send(e.status, { error: e.message });
      else send(503, { error: 'unavailable' });
    }
  };
}

export function openAI(key, book, transport = fetch) {
  return async (feature, request) => {
    const { instructions, input, schema } = request;
    if (feature !== 'search' && !request.evidence?.length) throw Error('Missing tafsir evidence');
    const search = feature === 'search';
    const response = await transport('https://api.openai.com/v1/responses', {
      method: 'POST', redirect: 'error', signal: AbortSignal.timeout(45000),
      headers: { Authorization: 'Bearer ' + key, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        model: 'gpt-6-luna', store: false, instructions, input,
        reasoning: { effort: search ? 'none' : 'low' }, max_output_tokens: search ? 384 : 1600,
        text: { format: { type: 'json_schema', name: feature, strict: true, schema } }
      })
    });
    if (!response.ok) throw new Error('Provider failure');
    const data = await response.json();
    const parts = data.output?.filter(item => item.type === 'message').flatMap(item => item.content);
    if (data.status !== 'completed' || parts?.length !== 1 || parts[0].type !== 'output_text') {
      throw new Error('Incomplete response');
    }
    const value = JSON.parse(parts[0].text);
    const nonempty = x => typeof x === 'string' && x.trim().length > 0;
    if (search) {
      if (!Array.isArray(value.matches) || value.matches.length > 5 ||
          value.matches.some(m => !book.has(m.ref) || !nonempty(m.cue))) throw new Error('Invalid matches');
      return { matches: value.matches.map(({ ref, cue }) => ({ ref, cue })) };
    }
    const verified = resolveClaims(value, request);
    if (verified.grounding === 'insufficient') return verified;
    if (!nonempty(verified.answer)) throw new Error('Missing answer');
    const save = value.save_as_note === true && nonempty(value.note_title) &&
      value.note_title.length <= 100 && !/[\r\n]/.test(value.note_title);
    const reply = { ...verified, save_as_note: save, note_title: save ? value.note_title.trim() : '' };
    if (!schema.properties.follow_ups) return reply;
    // Keep the v1 wire format ordered and preserve the verified answer if an optional suggestion is malformed.
    const { main_message, arabic_wording } = value.follow_ups ?? {};
    const questions = [main_message, arabic_wording].filter(nonempty).map(q => q.trim());
    return { ...reply, follow_ups: [...new Set(questions)] };
  };
}
