// Private, offline validation against the audited retrieval view. Never log excerpts.
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { loadBook } from './study.mjs';
import { openTafsir, terms } from './tafsir.mjs';

const [, , original, file] = process.argv;
if (!original || !file) throw Error('Usage: node check-tafsir.mjs source.sqlite index.sqlite');
const src = new DatabaseSync(original, { readOnly: true });
const db = new DatabaseSync(file, { readOnly: true });
const index = openTafsir(file);
const book = loadBook(new URL('../app/src/main/assets/', import.meta.url));
const fetch = src.prepare('SELECT * FROM retrieval WHERE ayah_key=? ORDER BY work_id');
const mapping = db.prepare('SELECT * FROM mapping WHERE ref=? ORDER BY workId');
const get = (ref, query) => index.retrieve(ref, book.get(ref).arabic, query);
const times = [];
let checked = 0;
let decisions = 0;
try {
  assert.equal(db.prepare('PRAGMA integrity_check').get().integrity_check, 'ok');
  for (const ref of book.keys()) {
    const rows = fetch.all(ref);
    const map = mapping.all(ref);
    assert.equal(map.length, 6, ref);
    for (const [i, r] of rows.entries()) {
      const m = map[i];
      assert.ok(m.workId === r.work_id && m.work === r.title && m.rule === r.decision &&
        m.source === r.source_anchor && m.note === r.note && m.anchor === r.evidence_anchor &&
        m.extra === r.additional_anchor, ref);
      if (m.rule !== 'source') decisions++;
    }
    const start = performance.now();
    const selected = get(ref, 'What is the main message of this ayah?');
    times.push(performance.now() - start);
    assert.ok(selected.some(s => s.rule !== 'parallel'), ref);
    assert.ok(selected.reduce((n, s) => n + s.excerpt.length, 0) <= 1800);
    for (const s of selected) {
      const r = rows.find(r => r.work_id === s.workId);
      assert.ok(r && !['lexical', 'withhold'].includes(r.decision));
      const text = s.anchor === r.evidence_anchor ? r.context_text :
        s.anchor === r.additional_anchor ? r.additional_text : null;
      assert.ok(text && text.slice(s.offset, s.offset + s.excerpt.length) === s.excerpt, ref);
      checked++;
    }
  }
  assert.equal(decisions, 84);
  assert.equal(get('23:102', 'Al-Baghawi').length, 0);
  const split = get('6:109', 'Menurut Al-Tabari?');
  assert.equal(new Set(split.map(s => s.anchor)).size, 2);
  assert.ok(split.every(s => s.workId === 60 && s.rule === 'split'));
  assert.equal(get('31:10', 'Al-Baghawi').length, 0);
  assert.equal(get('31:10', 'Al-Baghawi arti kata كريم')[0].rule, 'lexical');
  for (const q of ['Why are patience and prayer paired?', 'Apa hubungan sabar dan salat?', 'الصبر والصلاة']) {
    const matches = get('2:153', q);
    assert.ok(matches.some(s => {
      const words = terms(s.excerpt).join(' ');
      return words.includes('صبر') && words.includes('صلا');
    }), q);
  }
  times.sort((a, b) => a - b);
  console.log({ verses: times.length, mappings: times.length * 6, decisions, checked,
    p50ms: times[Math.floor(times.length / 2)], p95ms: times[Math.floor(times.length * 0.95)] });
} finally {
  src.close();
  db.close();
  index.close();
}
