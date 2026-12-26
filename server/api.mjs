import { Failure, limits, quota } from './quota.mjs';
import { createHash } from 'node:crypto';
import { ground, resolveClaims } from './grounding.mjs';
import { prepare, validSearchPlan } from './study.mjs';

const maxBytes = 48 * 1024;

// Only locally defined stages can be recorded. Never forward an exception,
// provider payload, request ID, account identifier or model text to the logger.
class GenerationFailure extends Error {
  constructor(stage, message, status) {
    super(message);
    this.stage = stage;
    if (Number.isInteger(status) && status >= 400 && status < 600) this.status = status;
  }
}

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

export function handler({ book, db, verify, invited, maxTotal, generate, index, report, now = () => new Date() }) {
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
      let request = prepare(book, feature, body, req.headers['x-glossa-search'] === 'concepts-v1');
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
        try {
          request = ground(request, body, index);
        } catch {
          // Keep the validated ayah and its neighbors during a retrieval failure.
          // Do not cache a degraded response when the index might recover.
          request = ground(request, body, { retrieve: () => [] });
          cacheKey = undefined;
          try { report?.({ event: 'retrieval_failed', feature }); } catch { /* Best effort. */ }
        }
      }
      const usage = await usageFor(feature, id);
      // Reserve before dispatch. Never retry a potentially billable call.
      try {
        const result = await generate(feature, request);
        if (cacheKey && (result.grounding === 'tafsir' || result.supplemented === true)) {
          const ttl = 15 * 60000;
          const entry = { result, until: now().getTime() + ttl };
          cache.set(cacheKey, entry);
          // Avoid retaining the result inside the timer if its entry is evicted earlier.
          expire(cache, cacheKey, entry.until, ttl);
          if (cache.size > 32) cache.delete(cache.keys().next().value);
        }
        send(200, { result, usage });
      } catch (error) {
        const event = { event: 'generation_failed', feature, stage: 'internal' };
        if (error instanceof GenerationFailure) {
          event.stage = error.stage;
          if (error.status) event.providerStatus = error.status;
        }
        // A failed diagnostic must not change the response or repeat the request.
        try { report?.(event); } catch { /* Logging is best effort. */ }
        send(502, { error: 'generation_failed', usage });
      }
    } catch (e) {
      if (e instanceof Failure) send(e.status, { error: e.message });
      else send(503, { error: 'unavailable' });
    }
  };
}

// The opening has its own provenance. Never strip a failed citation and reuse
// its statement as if it were independent, or keep metadata from discarded text.
function openingOnly(overview, request) {
  if (typeof overview !== 'string' || !overview.trim()) return null;
  try {
    const result = resolveClaims({ claims: [{ statement: overview, citations: [] }] }, request);
    return { ...result, save_as_note: false, note_title: '' };
  } catch { return null; }
}

// The provider writes overview and claims before any optional reflection,
// questions and note metadata. Validate the complete core as one unit.
function withOpening(verified, opening) {
  if (!opening || opening.answer === verified.answer) return verified;
  const answer = opening.answer + '\n\n' + verified.answer;
  return answer.length <= 4000 ? { ...verified, answer, supplemented: true } : opening;
}

function coreOnly(value, request, opening) {
  try {
    const verified = resolveClaims({ claims: value.claims }, request);
    return { ...withOpening(verified, opening), save_as_note: false, note_title: '' };
  } catch { return opening; }
}

function tokenLimitedAnswer(text, request) {
  const match = /^\s*\{\s*"overview"\s*:\s*("(?:[^"\\]|\\.)*")\s*,/u.exec(text);
  if (!match) return null;
  let opening;
  try { opening = openingOnly(JSON.parse(match[1]), request); }
  catch { return null; }
  const end = text.search(/,\s*"reflection"\s*:/u);
  if (end < 0) return opening;
  try {
    const value = JSON.parse(text.slice(0, end) + '}');
    if (Object.keys(value).join(',') === 'overview,claims') return coreOnly(value, request, opening);
  } catch { /* The claims array did not finish. */ }
  return opening;
}

export function openAI(key, book, transport = fetch) {
  return async (feature, request) => {
    const { instructions, input, schema } = request;
    if (feature !== 'search' && !Array.isArray(request.evidence)) throw Error('Missing tafsir retrieval');
    const search = feature === 'search';
    let response;
    const signal = AbortSignal.timeout(45000);
    try {
      response = await transport('https://api.openai.com/v1/responses', {
        method: 'POST', redirect: 'error', signal,
        headers: { Authorization: 'Bearer ' + key, 'Content-Type': 'application/json' },
        body: JSON.stringify({
          model: 'gpt-6-luna', store: false, instructions, input,
          reasoning: { effort: search ? 'none' : 'low' }, max_output_tokens: search ? 384 : 1600,
          text: { format: { type: 'json_schema', name: feature, strict: true, schema } }
        })
      });
    } catch {
      throw new GenerationFailure(signal.aborted ? 'timeout' : 'network', 'Provider connection failed');
    }
    if (!response.ok) {
      throw new GenerationFailure('provider_http', 'Provider failure', response.status);
    }
    let data;
    try { data = await response.json(); }
    catch { throw new GenerationFailure(signal.aborted ? 'timeout' : 'response', 'Invalid response'); }
    const parts = Array.isArray(data?.output)
      ? data.output.filter(item => item?.type === 'message').flatMap(item => item.content) : [];
    if (data?.status !== 'completed') {
      // Never recover a partial paragraph, a refusal, or content-filtered output.
      if (!search && data?.status === 'incomplete' && data.incomplete_details?.reason === 'max_output_tokens' &&
          parts.length === 1 && parts[0]?.type === 'output_text' && typeof parts[0].text === 'string') {
        const recovered = tokenLimitedAnswer(parts[0].text, request);
        if (recovered) return recovered;
      }
      throw new GenerationFailure('incomplete', 'Incomplete response');
    }
    if (parts.length !== 1 || parts[0]?.type !== 'output_text') {
      throw new GenerationFailure('format', 'Incomplete response');
    }
    let value;
    try { value = JSON.parse(parts[0].text); }
    catch { throw new GenerationFailure('format', 'Invalid result'); }
    if (!value || typeof value !== 'object' || Array.isArray(value)) {
      throw new GenerationFailure('format', 'Invalid result');
    }
    const nonempty = x => typeof x === 'string' && x.trim().length > 0;
    if (search) {
      if (request.concepts) {
        if (!validSearchPlan(value)) throw new GenerationFailure('concepts', 'Invalid search plan');
        return value;
      }
      if (!Array.isArray(value.matches) || value.matches.length > 5) {
        throw new GenerationFailure('matches', 'Invalid matches');
      }
      const matches = value.matches.filter(m => book.has(m?.ref) && nonempty(m.cue));
      if (value.matches.length && !matches.length) throw new GenerationFailure('matches', 'Invalid matches');
      return { matches: matches.map(({ ref, cue }) => ({ ref, cue })) };
    }
    const opening = openingOnly(value.overview, request);
    let verified;
    try { verified = withOpening(resolveClaims(value, request), opening); }
    catch {
      const recovered = value.reflection ? coreOnly(value, request, opening) : opening;
      if (recovered) return recovered;
      throw new GenerationFailure('validation', 'Invalid tafsir attribution');
    }
    if (verified === opening) return opening;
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
