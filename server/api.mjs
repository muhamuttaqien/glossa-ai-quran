import { Failure, limits, quota } from './quota.mjs';
import { prepare } from './study.mjs';

const maxBytes = 48 * 1024;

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

export function handler({ book, db, verify, invited, maxTotal, generate, now = () => new Date() }) {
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
      const request = prepare(book, feature, await parseBody(req));
      const usage = await usageFor(feature, id);
      // Reserve before dispatch. Never retry a potentially billable call.
      try {
        const result = await generate(feature, request);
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
  return async (feature, { instructions, input, schema }) => {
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
    if (!nonempty(value.answer)) throw new Error('Missing answer');
    const save = value.save_as_note === true && nonempty(value.note_title) &&
      value.note_title.length <= 100 && !/[\r\n]/.test(value.note_title);
    const reply = { answer: value.answer, save_as_note: save, note_title: save ? value.note_title.trim() : '' };
    if (!schema.properties.follow_ups) return reply;
    if (!Array.isArray(value.follow_ups) || value.follow_ups.length !== 3 ||
        !value.follow_ups.every(nonempty)) throw new Error('Invalid suggestions');
    return { ...reply, follow_ups: value.follow_ups };
  };
}
