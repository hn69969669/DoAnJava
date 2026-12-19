const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {test} = require('node:test');
const vm = require('node:vm');

const script = readFileSync(join(__dirname, '../../main/resources/static/site-interactions.js'), 'utf8');

// Minimal DOM for the actual site script. HTTP tests cover the rendered Thymeleaf forms.
class Control {
  children = [];
  dataset = {};
  attributes = {};
  textContent = '';
  value = '';
  defaultValue = '';
  append(child) { this.children.push(child); }
  replaceChildren() { this.children = []; }
  setAttribute(key, value) { this.attributes[key] = String(value); }
  getAttribute(key) { return this.attributes[key]; }
  addEventListener() {}
  add(option) {
    if (!this.children.length) this.value = option.value;
    this.append(option);
  }
  focus() { this.focused = true; }
}

function page(view, {appMode = 'normal', libraryStorage = 'goctin.', map = new Map(), blocked = false,
  hash = '', include = '', exclude = '', invalid = false, saved = false} = {}) {
  const nodes = {};
  for (const key of ['.site-header', '#viewer', '#viewer-content', '.viewer-bar button', '#type-settings']) {
    nodes[key] = new Control();
  }
  nodes['.site-header'].dataset = {appMode, libraryStorage};
  const ids = view === 'home'
    ? 'interest-setup interest-skip interest-topics interest-terms interest-review open-interest interest-heading interest-search'
    : 'suggestions topic destination keywords include exclude filter-draft-status edit-filters-heading';
  for (const id of ids.split(' ')) nodes['#' + id] = new Control();
  if (view === 'home') {
    nodes['#interest-search'].dataset.home = '/';
  } else {
    nodes['#include'].value = nodes['#include'].defaultValue = include;
    nodes['#exclude'].value = nodes['#exclude'].defaultValue = exclude;
    nodes['#destination'].value = 'include';
    nodes['.filter-form'] = new Control();
    nodes['.filter-form'].dataset.unsavedDraft = String(invalid);
    if (saved) nodes['#filter-saved'] = new Control();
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
  const window = {addEventListener() {}, history: {replaceState(_, title, href) { nodes.href = href; }}};
  class Option { constructor(text, value) { this.value = value; } }
  vm.runInNewContext(script, {document, localStorage, location: {hash}, window, Option});
  return nodes;
}

test('topic chips create a draft, not saved rules, preserving existing terms and exclusions', () => {
  const map = new Map();
  const home = page('home', {map});
  const buttons = home['#interest-topics'].children;
  for (const name of ['Lập trình', 'Trò chơi']) buttons.find(b => b.textContent === name).onclick();
  const hash = '#' + home['#interest-review'].hash;
  assert.match(home['#interest-search'].children[0].href, /^\/\?q=.+/);
  const draft = page('filters', {hash, map, include: 'JAVA', exclude: 'pubg'});
  const phrases = draft['#include'].value.toLowerCase().split('\n');
  assert.equal(phrases.filter(term => term === 'java').length, 1);
  assert.ok(phrases.includes('python') && phrases.includes('game'));
  assert.ok(!phrases.includes('pubg'));
  assert.equal(draft['#exclude'].value, 'pubg');
  assert.equal(draft.href, '#edit-filters-heading');
  assert.equal(map.size, 0);
  assert.equal(page('filters', {hash, invalid: true, include: 'keep'})['#include'].value, 'keep');
  assert.equal(page('filters', {hash: '#goi-y=constructor,101,<script>'})['#include'].value, '');
});

test('the complete suggestion set fits the rule limit and changing only the scope marks a draft', () => {
  const home = page('home');
  for (const chip of home['#interest-topics'].children) chip.onclick();
  const draft = page('filters', {hash: '#' + home['#interest-review'].hash});
  const count = draft['#include'].value.split('\n').length;
  assert.ok(count > 1 && count <= 50);
  const fresh = page('filters');
  fresh.radios[0].checked = false;
  fresh.radios[1].checked = true;
  fresh.radios[1].onchange();
  assert.match(fresh['#filter-draft-status'].textContent, /chưa lưu/);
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
