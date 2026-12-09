import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import vm from 'node:vm';

const source = await readFile(new URL('../portal_core.html', import.meta.url), 'utf8');
const implementation = source.slice(source.indexOf('var BULK_PUBLISH_BUSY=false;'), source.indexOf('function saveDraft(){'));
function setup(options = {}) {
  const elements = {};
  for (const id of ['bulk-publish-status', 'publish-all-btn', 'unpublish-all-btn', 'scores-sheet-view']) {
    elements[id] = { textContent: '', style: { display: 'none' }, attrs: {}, getAttribute(k) { return this.attrs[k]; }, setAttribute(k, v) { this.attrs[k] = v; } };
  }
  const events = [], published = new Set(options.published || []);
  let pending = options.pending || [], failOnce = options.failOnce;
  const context = vm.createContext({
    CLS: 'example-class', TERM: '1st Term', CONTEXT_READ_ONLY: !!options.readOnly,
    DB_STUDENTS: { 'example-class': [{ id: 'example' }] }, DEPTS: { 'example-class': { label: 'Example Class' } },
    PUB_CACHE: {}, SCORE_SAVE_TIMERS: {}, SCORE_SAVE_REQUESTS: options.saves || [], OUTBOX_BUSY: false,
    currentSheetIdx: -1, Date, Promise, setTimeout, clearTimeout,
    getActiveSession: () => '2026/2027', dbClassKey: () => 'example-class@2026/2027',
    subjects: () => ['Example English', 'Example Maths', 'Example Science'],
    isCentralAuth: () => options.signedIn !== false,
    outboxRows: () => pending,
    document: { getElementById: id => elements[id] },
    showLoad: () => {}, hideLoad: () => {}, renderScoreGrid: () => {}, openSheet: () => {},
    showToast: message => events.push(['toast', message]),
    pubKey: (cls, term, idx) => `${cls}|${term}|${idx}`,
    freezeAssessmentScheme: () => events.push(['freeze']),
    flushOutbox: async () => { events.push(['save']); if (!options.saveFails) pending = []; },
    dbGet: async () => {
      events.push(['read']);
      if (options.readFails) throw new Error('Read failed');
      return [...published].map(subject_index => ({ subject_index, term: '1st Term' }));
    },
    resultDataRequest: async (action, payload) => {
      events.push(['write', action, payload]);
      assert.equal(payload.class_key, 'example-class@2026/2027');
      assert.equal(payload.term, '1st Term');
      assert.equal(payload.academic_session, '2026/2027');
      if (payload.subject_index === failOnce) { failOnce = undefined; throw new Error('Example server refusal'); }
      if (!options.noPersist) {
        if (payload.published) published.add(payload.subject_index); else published.delete(payload.subject_index);
      }
      if (options.switchClass) context.CLS = 'another-class';
      return { ok: true };
    },
  });
  vm.runInContext(implementation, context);
  context.updateBulkPublishButtons();
  return { context, elements, events, published };
}

{
  const t = setup({ published: [1], pending: [{ class_key: 'example-class@2026/2027', term: '1st Term', session: '2026/2027' }] });
  await t.context.setAllSubjectsPublished(true);
  assert.deepEqual([...t.published].sort(), [0, 1, 2]);
  assert.deepEqual(t.events.filter(e => e[0] === 'write').map(e => e[2].subject_index), [0, 2]);
  assert.equal(t.events[0][0], 'save');
  assert.equal(t.events.filter(e => e[0] === 'read').length, 2);
  assert.match(t.elements['bulk-publish-status'].textContent, /All 3 subjects published/);
  await t.context.setAllSubjectsPublished(false);
  assert.equal(t.published.size, 0);
  assert.equal(Object.keys(t.context.PUB_CACHE).length, 0);
  assert.match(t.elements['bulk-publish-status'].textContent, /All 3 subjects unpublished/);
}
for (const options of [{ readOnly: true }, { signedIn: false }, { readFails: true }, { saveFails: true, pending: [{ class_key: 'example-class@2026/2027', term: '1st Term', session: '2026/2027' }] }]) {
  const t = setup(options);
  await t.context.setAllSubjectsPublished(true);
  assert.equal(t.events.filter(e => e[0] === 'write').length, 0);
  assert.equal(t.context.BULK_PUBLISH_BUSY, false);
}
{
  const t = setup({ failOnce: 1 });
  await t.context.setAllSubjectsPublished(true);
  assert.deepEqual([...t.published], [0]);
  assert.match(t.elements['bulk-publish-status'].textContent, /Not all subjects changed/);
  assert.equal(t.context.PUB_CACHE['example-class|1st Term|0'], true);
  assert.equal(t.events.some(e => e[0] === 'freeze'), false);
  await t.context.setAllSubjectsPublished(true);
  assert.equal(t.published.size, 3);
}
{
  const t = setup({ noPersist: true });
  await t.context.setAllSubjectsPublished(true);
  assert.match(t.elements['bulk-publish-status'].textContent, /Not all subjects changed/);
  assert.equal(t.events.some(e => e[0] === 'freeze'), false);
}
{
  const t = setup({ switchClass: true });
  await t.context.setAllSubjectsPublished(true);
  assert.equal(t.events.filter(e => e[0] === 'write').length, 1);
  assert.equal(t.context.BULK_PUBLISH_BUSY, false);
}
{
  let finish;
  const t = setup({ saves: [new Promise(resolve => { finish = resolve; })] });
  const first = t.context.setAllSubjectsPublished(true);
  await t.context.setAllSubjectsPublished(true);
  assert.equal(t.events.filter(e => e[0] === 'write').length, 0);
  assert.equal(t.elements['publish-all-btn'].disabled, true);
  finish(); await first;
  assert.equal(t.events.filter(e => e[0] === 'write').length, 3);
  assert.equal(t.context.BULK_PUBLISH_BUSY, false);
}
console.log('Bulk publication: save ordering, scope, publish/unpublish, readback, denial, partial failure, retry and duplicate clicks passed.');
