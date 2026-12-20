const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {test} = require('node:test');
const vm = require('node:vm');

const script = readFileSync(join(__dirname, '../../main/resources/static/site-interactions.js'), 'utf8');
// Representative server-rendered rows. Java tests cover the full catalogue and draft rules.
const topics = [
  ['programming', '0', 'Java|JavaScript'],
  ['gaming', '6', 'game|PUBG']
];

class Control {
  children = [];
  dataset = {};
  attributes = {};
  textContent = '';
  value = '';
  defaultValue = '';
  maxLength = 8000;
  append(child) { this.children.push(child); }
  replaceChildren() { this.children = []; }
  setAttribute(key, value) { this.attributes[key] = String(value); }
  getAttribute(key) { return this.attributes[key]; }
  addEventListener(name, listener) { this['on' + name] = listener; }
  dispatchEvent(event) { this['on' + event.type]?.(); }
  querySelectorAll() { return this.children; }
  get options() { return this.children; }
  get selectedOptions() { return this.children.filter(option => option.value === this.value); }
  focus() { this.focused = true; }
}

function page(view, {appMode = 'normal', libraryStorage = 'goctin.', map = new Map(), blocked = false,
  hash = '', include = '', exclude = '', invalid = false, saved = false,
  layout = null, requested = false, sessionMap = new Map(), url = 'http://localhost:8080/'} = {}) {
  const nodes = {};
  for (const key of ['.site-header', '#viewer', '#viewer-content', '.viewer-bar button', '#type-settings']) {
    nodes[key] = new Control();
  }
  nodes['.site-header'].dataset = {appMode, libraryStorage};
  const ids = view === 'home'
    ? 'interest-setup interest-skip interest-topics interest-terms interest-review open-interest interest-heading interest-search'
    : 'suggestions topic destination keywords include exclude filter-draft-status edit-filters-heading';
  for (const id of ids.split(' ')) nodes['#' + id] = new Control();
  for (const [id, legacyIndex, terms] of topics) {
    const control = new Control();
    control.value = id;
    control.dataset = {legacyIndex, terms};
    control.checked = false;
    nodes[view === 'home' ? '#interest-topics' : '#topic'].append(control);
  }
  if (view === 'home') {
    nodes['#interest-search'].dataset.home = '/';
    nodes['#interest-setup'].dataset.examples = 'Java|trí tuệ nhân tạo|bóng đá';
  } else {
    nodes['#topic'].value = 'programming';
    nodes['#include'].value = nodes['#include'].defaultValue = include;
    nodes['#exclude'].value = nodes['#exclude'].defaultValue = exclude;
    nodes['#destination'].value = 'include';
    nodes['.filter-form'] = new Control();
    nodes['.filter-form'].dataset = {unsavedDraft: String(invalid), draftUrl: '/filters'};
    if (saved) nodes['#filter-saved'] = new Control();
  }
  if (layout) {
    const form = nodes['#feed-layout-form'] = new Control();
    form.dataset = {currentLayout: layout, layoutRequested: String(requested)};
    const button = nodes['active-layout-button'] = new Control();
    form.querySelector = () => button;
  }
  nodes.radios = [true, false, false].map(checked => ({checked, defaultChecked: checked}));
  const document = {
    querySelector: key => nodes[key],
    querySelectorAll: key => key === '#filter-scope input' ? nodes.radios : [],
    documentElement: {style: {setProperty() {}}},
    createElement: () => new Control(), addEventListener() {}
  };
  const localStorage = {
    getItem(key) { if (blocked) throw Error('blocked'); return map.get(key) ?? null; },
    setItem(key, value) { if (blocked) throw Error('blocked'); map.set(key, value); }
  };
  const window = {addEventListener() {}};
  const location = new URL(url);
  if (hash) location.hash = hash;
  location.replace = href => { nodes.redirect = href; };
  const sessionStorage = {
    getItem(key) { return sessionMap.get(key) ?? null; },
    setItem(key, value) { sessionMap.set(key, value); },
    removeItem(key) { sessionMap.delete(key); }
  };
  class Event { constructor(type) { this.type = type; } }
  vm.runInNewContext(script, {document, localStorage, sessionStorage, location, window, URL, URLSearchParams, Event});
  return nodes;
}

test('selected server topics update preview without mutating the native form or storing anything', () => {
  const map = new Map();
  const home = page('home', {map});
  for (const input of home['#interest-topics'].children) {
    input.checked = true;
    input.onchange();
  }
  assert.deepEqual(home['#interest-topics'].children.filter(input => input.checked).map(input => input.value), ['programming', 'gaming']);
  assert.match(home['#interest-review'].textContent, /4 từ khóa/);
  assert.match(home['#interest-search'].children[0].href, /^\/\?q=Java$/);
  assert.equal(map.size, 0);
});

test('converts old indexed bookmarks to a controlled GET and protects rejected form drafts', () => {
  const draft = page('filters', {hash: '#goi-y=0,6,constructor', include: 'JAVA', exclude: 'pubg'});
  const redirect = new URL(draft.redirect);
  assert.equal(redirect.pathname, '/filters');
  assert.deepEqual(redirect.searchParams.getAll('topics'), ['programming', 'gaming']);
  assert.equal(redirect.hash, '#edit-filters-heading');
  assert.equal(draft['#include'].value, 'JAVA');
  assert.equal(draft['#exclude'].value, 'pubg');
  const rejected = page('filters', {hash: '#goi-y=0,6', invalid: true, include: 'keep'});
  assert.equal(rejected['#include'].value, 'keep');
  assert.equal(rejected.redirect, undefined);
  assert.equal(page('filters', {hash: '#goi-y=constructor,101,<script>'}).redirect, undefined);
});

test('suggestions stay client-side until save, do not duplicate other rules, and cope with scope changes', () => {
  const draft = page('filters', {include: 'JAVA', exclude: 'pubg'});
  assert.equal(draft['#keywords'].children[0].getAttribute('aria-pressed'), 'true');
  draft['#topic'].value = 'gaming';
  draft['#topic'].onchange();
  const [game, pubg] = draft['#keywords'].children;
  assert.equal(pubg.disabled, true);
  game.onclick();
  assert.equal(draft['#include'].value, 'JAVA\ngame');
  game.onclick();
  assert.equal(draft['#include'].value, 'JAVA');
  draft.radios[0].checked = false;
  draft.radios[1].checked = true;
  draft.radios[1].onchange();
  assert.match(draft['#filter-draft-status'].textContent, /chưa lưu/);
});

test('skip and successful save suppress future prompts per library and mode; reopen remains possible', () => {
  const map = new Map();
  const home = page('home', {map});
  assert.equal(home['#interest-setup'].hidden, false);
  home['#interest-skip'].onclick();
  const later = page('home', {map});
  assert.equal(later['#interest-setup'].hidden, true);
  later['#open-interest'].onclick();
  assert.equal(later['#interest-setup'].hidden, false);
  assert.equal(page('home', {map, appMode: 'demo'})['#interest-setup'].hidden, false);
  assert.equal(page('home', {map, libraryStorage: 'other.'})['#interest-setup'].hidden, false);
  page('filters', {map, appMode: 'demo', saved: true});
  assert.equal(page('home', {map, appMode: 'demo'})['#interest-setup'].hidden, true);
  const blocked = page('home', {blocked: true});
  blocked['#interest-skip'].onclick();
  assert.equal(blocked['#interest-setup'].hidden, true);
});


test('legacy browser layout restores through a same-origin GET but never overrides a search', () => {
  const map = new Map([['goctin.mode', 'read']]);
  const legacy = page('home', {map, layout: 'both', url: 'http://localhost:8080/?source=12#list'});
  assert.equal(legacy.redirect, 'http://localhost:8080/?source=12&layout=read#list');
  assert.equal(page('home', {map, layout: 'both', url: 'http://localhost:8080/?q=Java'}).redirect, undefined);
  assert.equal(page('home', {map, layout: 'watch', requested: true, url: 'http://localhost:8080/?layout=watch'}).redirect, undefined);
});

test('native layout submission only stores a browser preference and restores keyboard focus after rendering', () => {
  const map = new Map();
  const sessionMap = new Map();
  const before = page('home', {map, sessionMap, layout: 'both'});
  before['#feed-layout-form'].onsubmit({submitter: {value: 'watch'}});
  assert.equal(map.get('goctin.mode'), 'watch');
  assert.equal(before.redirect, undefined, 'native submission must not be intercepted');
  const after = page('home', {map, sessionMap, layout: 'watch', requested: true, url: 'http://localhost:8080/?layout=watch'});
  assert.equal(after['active-layout-button'].focused, true);
  assert.equal(sessionMap.size, 0);
});
