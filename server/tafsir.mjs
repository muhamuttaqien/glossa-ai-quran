import { DatabaseSync } from 'node:sqlite';

// Random indexing over aligned Quran word forms and EN/ID glosses. Vectors
// live in the private index. No network, API tokens or model download at query time.
export const dimensions = 256;
export const format = 1;
const stop = new Set(('the and or in to of for with as that from who this why how what is it about ' +
  'yang dan atau dari untuk itu ini pada mengapa apa bagaimana dengan dalam adalah ayat tersebut ' +
  'من في على الى عن قال ان او ما لا هو هذا ثم الذي لم كان ذلك الله allah').split(' '));

export function terms(text) {
  return (text.normalize('NFKD').toLowerCase().replace(/[\p{M}ـ]/gu, '').replace(/ٱ/g, 'ا')
    .replace(/صلوة/g, 'صلاة').match(/\p{L}+/gu) ?? [])
    .map(t => t.replace(/^[وفبك]?ال(?=.{3})/u, '').replace(/^لل(?=.{3})/u, ''))
    .filter(t => t.length > 1 && !stop.has(t));
}

export function unit(sum) {
  let norm = 0;
  for (const x of sum) norm += x * x;
  const scale = norm ? 127 / Math.sqrt(norm) : 0;
  return Int8Array.from(sum, n => Math.round(n * scale));
}

export function embed(tokens, lookup) {
  const sum = new Float32Array(dimensions);
  for (const word of new Set(tokens)) {
    const v = lookup(word);
    if (v) for (let i = 0; i < dimensions; i++) sum[i] += v[i];
  }
  return unit(sum);
}

function dot(a, b) {
  let sum = 0;
  for (let i = 0; i < dimensions; i++) sum += a[i] * b[i];
  return sum / (127 * 127);
}

const authors = new Map([
  [30, /ibn[u]?\s*(?:kathir|katsir|kaseer)|ابن كثير/],
  [36, /tahrir|tanwir|ibn[u]?\s*[‘'’]?(?:ashur|asyur)|التحرير|ابن عاشور/],
  [40, /bagh?aw[iy]|بغوي/], [60, /(?:th?|ṭ)abari|طبري/],
  [1195, /\brazi\b|رازي/], [1275, /bahr (?:al )?muhit|abu hayyan|البحر المحيط|ابو حيان/]
]);

export function requestedWorks(question) {
  const name = question.normalize('NFKD').toLowerCase().replace(/\p{M}/gu, '').replace(/-/g, ' ');
  return [...authors].filter(([, re]) => re.test(name)).map(([id]) => id);
}

// An excerpt can start or end inside a Quran quotation.
export function commentary(str) {
  return str.replace(/^[^﴿﴾]*﴾|﴿[^﴾]*(?:﴾|$)/gu, '\u0000');
}

// Score only within the requested ayah. Use a verse prior to disambiguate
// multi-ayah passages. Normalize for scoring only, never for display.
export function rank(rows, verse, question, lookup, requested = requestedWorks(question)) {
  const q = new Set(terms(question));
  const selected = new Set(terms(verse));
  const vector = embed(q, lookup);
  const compare = requested.length > 1 || /compar|banding|perbedaan|قارن|اختلاف/i.test(question);
  const lexical = /\b(?:words?|wording|meaning|arti|kata|makna|lafaz)\b|لفظ|معنى|كلمة/iu.test(question);
  const best = new Map();
  for (const row of rows) {
    if (row.rule === 'withhold' || (requested.length && !requested.includes(row.workId))) continue;
    if (row.rule === 'lexical' && (!lexical ||
        !terms(row.note).some(w => /[ء-ي]/u.test(w) && terms(row.excerpt).includes(w)))) continue;
    // Quoting the target verse is not evidence of commentary. Downweight
    // headings ending in a quotation and prioritize the discussion itself.
    const discussion = commentary(row.excerpt);
    const tokens = new Set(terms(discussion));
    if (!tokens.size) continue;
    const heading = /﴾\s*$/.test(row.excerpt) && row.excerpt.includes('﴿');
    const overlap = set => {
      let hits = 0;
      for (const w of set) if (tokens.has(w)) hits++;
      return hits / Math.max(1, set.size);
    };
    const semantic = dot(vector, new Int8Array(row.vector.buffer, row.vector.byteOffset, dimensions));
    const score = 1.6 * overlap(q) + semantic + 0.55 * overlap(selected) - (heading ? 0.55 : 0) + 0.06 / (1 + row.offset / 500);
    const key = row.workId + '/' + row.anchor;
    if (!best.has(key) || best.get(key).score < score) best.set(key, { row, score });
  }
  const sorted = [...best.values()].sort((a, b) => b.score - a.score || a.row.workId - b.row.workId);
  const out = [];
  const seen = new Set();
  let remaining = compare ? 3400 : 1800;
  for (const { row } of sorted) {
    if (seen.has(row.workId)) continue;
    const parts = row.rule === 'split' ? sorted.filter(p => p.row.workId === row.workId).map(p => p.row) : [row];
    if (row.rule === 'split' && parts.length !== 2) continue;
    const size = parts.reduce((sum, p) => sum + p.excerpt.length, 0);
    if (size > remaining) continue;
    for (const { vector, ...item } of parts) out.push({ id: 'T' + (out.length + 1), ...item });
    seen.add(row.workId);
    remaining -= size;
    if (seen.size >= (compare ? 6 : 3)) break;
  }
  return out;
}

export function openTafsir(file) {
  const db = new DatabaseSync(file, { readOnly: true });
  db.exec('PRAGMA query_only=ON; PRAGMA cache_size=-8192');
  if (db.prepare('PRAGMA user_version').get().user_version !== format ||
      db.prepare('SELECT count(*) AS n FROM mapping').get().n !== 37416) {
    throw new Error('Incomplete tafsir index');
  }
  const query = db.prepare('SELECT m.workId,m.work,m.source,m.rule,m.note,c.anchor,c.offset,c.excerpt,c.vector ' +
    'FROM mapping m JOIN chunks c ON c.workId=m.workId AND (c.anchor=m.anchor OR c.anchor=m.extra) ' +
    "WHERE m.ref=? AND m.rule!='withhold' ORDER BY m.workId,c.anchor,c.offset");
  const word = db.prepare('SELECT vector FROM vocabulary WHERE term=?');
  return {
    close: () => db.close(),
    retrieve(ref, verse, question, requested) {
      const lookup = t => {
        const v = word.get(t)?.vector;
        return v && new Int8Array(v.buffer, v.byteOffset, dimensions);
      };
      return rank(query.all(ref), verse, question, lookup, requested);
    }
  };
}
