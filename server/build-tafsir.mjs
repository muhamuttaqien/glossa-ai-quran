// Run offline on the reviewed private research copy, never in public CI.
import { DatabaseSync } from 'node:sqlite';
import { createHash } from 'node:crypto';
import { createReadStream, readFileSync, rmSync, openSync, closeSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
import assert from 'node:assert/strict';
import { loadBook } from './study.mjs';
import { terms, dimensions, embed, unit, format } from './tafsir.mjs';

const assets = new URL('../app/src/main/assets/', import.meta.url);
const sourceDigest = '9081ff11ac3b9b80daf736df9e18e1be7e360ec4dc193ae45bdf82866c985e42';

function train() {
  const sums = new Map();
  // Each Arabic headword defines a sparse signed random basis. Co-occurrence
  // in aligned glosses and adjacent words places related terms in that space.
  const basis = new Map();
  function seed(head) {
    if (!basis.has(head)) {
      const bytes = createHash('sha256').update(head).digest();
      basis.set(head, [...bytes.subarray(0, 12)].map((n, i) => [n, bytes[12 + i] % 2 ? 1 : -1]));
    }
    return basis.get(head);
  }
  const read = name => readFileSync(new URL('morphology/' + name, assets), 'utf8')
    .split(/\r?\n/).filter(s => s && !s.startsWith('#')).map(s => s.split('\t'));
  let count = 0;
  for (let j = 1; j <= 30; j++) {
    const words = read('juz' + j + '.tsv');
    const gloss = read('gloss' + j + '.tsv');
    assert.equal(words.length, gloss.length);
    let pos = 0;
    for (const [i, [ref, arabic, en]] of words.entries()) {
      pos = words[i - 1]?.[0] === ref ? pos + 1 : 1;
      const [key, id, note] = gloss[i];
      assert.equal(key, ref + ':' + pos);
      count++;
      const heads = terms(arabic);
      if (!heads.length) continue;
      const tokens = new Set(terms([arabic, en, id, note].join(' ')));
      const neighbors = [words[i - 1], words[i + 1]].filter(w => w?.[0] === ref).flatMap(w => terms(w[1]));
      for (const token of tokens) {
        if (!sums.has(token)) sums.set(token, new Float32Array(dimensions));
        const v = sums.get(token);
        for (const head of heads) for (const [p, sign] of seed(head)) v[p] += sign * (head === token ? 3 : 1);
        for (const head of neighbors) for (const [p, sign] of seed(head)) v[p] += sign * 0.12;
      }
    }
  }
  assert.equal(count, 77429);
  for (const [key, sum] of sums) sums.set(key, unit(sum));
  return sums;
}

// Offset is in UTF-16 code units of the reviewed reading, not the archive HTML.
export function* chunks(text) {
  let offset = 0;
  while (offset < text.length) {
    let end = Math.min(text.length, offset + 460);
    if (end < text.length) {
      const candidate = text.slice(offset, end);
      const boundary = Math.max(...['\n', '. ', '؟', '؛', '،'].map(x => candidate.lastIndexOf(x)));
      const cut = boundary >= 230 ? boundary : candidate.lastIndexOf(' ');
      if (cut > 0) end = offset + cut + 1;
      if (/[\uD800-\uDBFF]/.test(text[end - 1])) end--;
    }
    const excerpt = text.slice(offset, end);
    if (excerpt.trim()) yield { offset, excerpt };
    offset = end;
  }
}

async function build(source, output) {
  const hash = createHash('sha256');
  for await (const block of createReadStream(source)) hash.update(block);
  assert.equal(hash.digest('hex'), sourceDigest, 'Review new corpus versions before importing');
  const src = new DatabaseSync(source, { readOnly: true });
  assert.equal(src.prepare('PRAGMA integrity_check').get().integrity_check, 'ok');
  assert.equal(src.prepare('PRAGMA foreign_key_check').all().length, 0);
  const book = loadBook(assets);
  const vocab = train();
  console.log('Trilingual vocabulary:', vocab.size);
  closeSync(openSync(output, 'wx', 0o600));
  let done = false;
  const db = new DatabaseSync(output);
  try {
    db.exec('PRAGMA page_size=16384; BEGIN; CREATE TABLE vocabulary(term TEXT PRIMARY KEY,vector BLOB NOT NULL) WITHOUT ROWID;' +
      'CREATE TABLE mapping(ref TEXT,workId INTEGER,work TEXT,source TEXT,rule TEXT,note TEXT,anchor TEXT,extra TEXT,PRIMARY KEY(ref,workId)) WITHOUT ROWID;' +
      'CREATE TABLE chunks(workId INTEGER,anchor TEXT,offset INTEGER,excerpt TEXT,vector BLOB NOT NULL,PRIMARY KEY(workId,anchor,offset)) WITHOUT ROWID;');
    const addWord = db.prepare('INSERT INTO vocabulary VALUES (?,?)');
    for (const [term, vector] of vocab) addWord.run(term, vector);
    const add = db.prepare('INSERT INTO mapping VALUES (?,?,?,?,?,?,?,?)');
    const addChunk = db.prepare('INSERT INTO chunks VALUES (?,?,?,?,?)');
    const mapped = new Set();
    let total = 0;
    const decisions = {};
    const select = src.prepare('SELECT * FROM retrieval WHERE ayah_key=? ORDER BY work_id');
    for (const ref of book.keys()) {
      const rows = select.all(ref);
      assert.equal(rows.length, 6, ref);
      for (const row of rows) {
        const { work_id: id, decision, evidence_anchor: anchor, additional_anchor: extra } = row;
        decisions[decision] = (decisions[decision] || 0) + 1;
        assert.equal(decision === 'withhold', row.context_text == null);
        assert.equal(decision === 'split', extra != null);
        add.run(ref, id, row.title, row.source_anchor, decision, row.note, anchor, extra);
        for (const [key, value] of [[anchor, row.context_text], [extra, row.additional_text]]) {
          if (!key || mapped.has(id + '/' + key)) continue;
          assert.ok(value?.trim());
          for (const { offset, excerpt } of chunks(value)) {
            addChunk.run(id, key, offset, excerpt, embed(terms(excerpt), t => vocab.get(t)));
            total++;
          }
          mapped.add(id + '/' + key);
        }
      }
    }
    assert.deepEqual(decisions, {source:37332, continuation:13, adjacent:51, retain:1,
      split:1, lexical:3, parallel:10, withhold:5});
    db.exec('PRAGMA user_version=' + format + '; COMMIT;');
    assert.equal(db.prepare('PRAGMA integrity_check').get().integrity_check, 'ok');
    console.log('Indexed chunks:', total, decisions);
    done = true;
  } finally {
    src.close();
    db.close();
    if (!done) rmSync(output, { force: true });
  }
}

if (process.argv[1] && pathToFileURL(process.argv[1]).href === import.meta.url) {
  if (process.argv.length !== 4) throw Error('Usage: node build-tafsir.mjs source.sqlite new-index.sqlite');
  await build(process.argv[2], process.argv[3]);
}
