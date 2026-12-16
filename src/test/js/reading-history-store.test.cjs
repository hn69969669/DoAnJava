const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {test} = require('node:test');
const vm = require('node:vm');

const code = readFileSync(join(__dirname, '../../main/resources/static/reading-history-store.js'), 'utf8');
const dayMs = 86_400_000;
const clip = '12345678901';
function browser(initial = '2026-12-16T10:00:00Z', map = new Map(), appMode = 'normal', libraryStorage = 'goctin.') {
  let now = Date.parse(initial);
  let blocked = false;
  let writable = true;
  const storage = {
    getItem(key) { if (blocked) throw new Error('blocked'); return map.get(key) ?? null; },
    setItem(key, value) { if (blocked || !writable) throw new Error('quota'); map.set(key, value); },
    removeItem(key) { if (blocked) throw new Error('blocked'); map.delete(key); }
  };
  class Clock extends Date {
    static now() { return now; }
  }
  const window = {localStorage: storage};
  const document = {querySelector: () => ({dataset: {appMode, libraryStorage}})};
  vm.runInNewContext(code, {window, document, Date: Clock, URL});
  return {history: window.GocTinHistory, map,
    time(value) { now = Date.parse(value); }, advance(ms) { now += ms; },
    block() { blocked = true; }, failWrites() { writable = false; }};
}

test('groups at Vietnam midnight and remembers the latest place without mutating prior days', () => {
  const ctx = browser('2026-12-16T16:59:00Z');
  const {history} = ctx;
  assert.equal(history.available(), true);
  assert.equal(history.save({kind: 'article', id: 27, title: 'Bài   đã đọc', progress: 0.43}).day, '2026-12-16');
  ctx.time('2026-12-16T17:00:00Z');
  const reopen = history.save({kind: 'article', id: '27', title: 'Bài đã đọc', status: 'opened'});
  assert.equal(reopen.visitedAt, '2026-12-16T17:00:00.000Z');
  assert.equal(reopen.day, '2026-12-17');
  assert.equal(reopen.progress, 0.43);
  assert.equal(reopen.status, 'in_progress');
  ctx.advance(1000);
  history.save({kind: 'article', id: '27', progress: 0.73});
  assert.deepEqual(Array.from(history.list(), row => row.progress), [0.73, 0.43]);
  assert.equal(history.get('article', 27).progress, 0.73);
  assert.equal(history.remove('article', '27', 'invalid-date'), false);
  assert.equal(history.remove('article', '27', '2026-12-17'), true);
  assert.equal(history.get('article', '27').progress, 0.43);
  assert.equal(history.remove('article', '27'), true);
  assert.equal(history.list().length, 0);
  assert.equal(history.get('article', '27'), null);
});

test('video returns concrete seconds, clamps to duration, and keeps completion on open', () => {
  const {history} = browser();
  assert.equal(history.save({kind: 'video', id: clip, title: 'Video mẫu', progress: 75,
    duration: 70, status: 'completed'}).progress, 70);
  const again = history.save({kind: 'video', id: clip, status: 'opened'});
  assert.equal(again.status, 'completed');
  assert.equal(again.progress, 70);
  assert.equal(again.duration, 70);
  assert.equal(history.save({kind: 'video', id: clip, progress: 12}).status, 'in_progress');
  assert.equal(history.list().length, 1);
});

test('uses separate mode and library namespaces even within the same browser origin', () => {
  const disk = new Map();
  const normal = browser(undefined, disk).history;
  const demo = browser(undefined, disk, 'demo').history;
  const restore = browser(undefined, disk, 'normal', 'goctin.restore.id.').history;
  const other = browser(undefined, disk, 'normal', 'goctin.normal.other.').history;
  const item = {kind: 'article', id: '5', progress: 0.5};
  for (const [store, title] of [[normal, 'Thật'], [demo, 'Demo'], [restore, 'Khôi phục'], [other, 'Thư viện khác']]) {
    assert.equal(store.save({...item, title}).title, title);
    assert.equal(store.list().length, 1);
  }
  assert.equal(restore.clear(), true);
  assert.equal(restore.get('article', '5'), null);
  assert.equal(browser(undefined, disk).history.get('article', '5').title, 'Thật');
  assert.equal(demo.get('article', '5').title, 'Demo');
  assert.equal(other.get('article', '5').title, 'Thư viện khác');
});

test('sanitizes web URLs, ignores local links, and rejects malformed identities', () => {
  const {history, map} = browser();
  const item = {kind: 'article', id: '2', title: 'Bài viết'};
  const saved = history.save({...item, url: 'https://user:password@news.example/a?id=2&token=nop#private'});
  assert.equal(saved.url, 'https://news.example/a?id=2');
  for (const value of ['javascript:alert(1)', 'file:///test', '/items/2']) {
    assert.equal(history.save({...item, id: '3', url: value}).url, null);
  }
  assert.equal(history.save({...item, id: '9223372036854775808'}), null);
  assert.equal(history.save({...item, kind: 'video', id: '/videos?id=12345678901'}), null);
  assert.equal(history.save({...item, id: '112', progress: 2}).progress, 1);
  assert.ok(Array.from(map.values()).every(entry => !/password|token=nop|#private/.test(entry)));
});

test('reports disabled, quota-denied, and corrupt storage without inventing saved state', () => {
  const quota = browser();
  quota.failWrites();
  assert.equal(quota.history.available(), false);
  assert.equal(quota.history.save({kind: 'article', id: '8', title: 'Tin'}), null);
  assert.equal(quota.history.list().length, 0);
  const malformed = browser();
  malformed.map.set('goctin.history.v1:normal:goctin.', 'not json');
  assert.equal(malformed.history.available(), false);
  assert.equal(malformed.history.clear(), true);
  assert.equal(malformed.history.available(), true);
  quota.block();
  assert.equal(quota.history.remove('article', '8'), false);
  assert.equal(quota.history.clear(), false);
  assert.equal(browser(undefined, new Map(), 'undefined').history.available(), false);
});

test('keeps at most 400 newest daily entries and ages them out after 90 Vietnam days', () => {
  const ctx = browser();
  const {history} = ctx;
  for (let id = 1; id <= 403; id++) {
    assert.ok(history.save({kind: 'article', id, title: 'Tin'}));
    ctx.advance(1000);
  }
  const rows = history.list();
  assert.equal(rows.length, 400);
  assert.equal(rows[0].id, '403');
  assert.equal(rows.at(-1).id, '4');
  ctx.advance(dayMs * 89);
  assert.equal(history.list().length, 400);
  ctx.advance(dayMs);
  assert.equal(history.list().length, 0);
});
