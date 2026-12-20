const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {test} = require('node:test');
const vm = require('node:vm');

const script = readFileSync(join(__dirname, '../../main/resources/static/article-languages.js'), 'utf8');

class Node {
  children = [];
  attributes = {};
  dataset = {};
  hidden = false;
  disabled = false;
  #text = '';
  constructor(tag) { this.tag = tag; }
  set textContent(text) { this.#text = String(text); this.children = []; }
  get textContent() { return this.#text + this.children.map(node => node.textContent).join(''); }
  setAttribute(name, value) { this.attributes[name] = value; }
  append(...children) { this.children.push(...children); }
  replaceChildren(...children) { this.children = children; }
}
function fixture({voices, result = {title: '<img src=x>', summary: 'Tin mới'}, status = 200, fetcher, noSpeech} = {}) {
  const controller = new AbortController();
  const host = new Node('div');
  const viewer = {dataset: {translationBase: '/api/articles', articleHelp: '/huong-dan',
    csrfHeader: 'X-CSRF-TOKEN', csrfToken: 'fixture-token'}};
  const pending = [];
  const spoken = [];
  let cancels = 0;
  const document = {
    createElement(tag) { return new Node(tag); },
    createTextNode(text) { const node = new Node('#text'); node.textContent = text; return node; }
  };
  class Utterance { constructor(text) { this.text = text; } }
  const window = {
    speechSynthesis: noSpeech ? undefined : {
      getVoices: () => voices ?? [{lang: 'en-GB', localService: false}, {lang: 'en-US', localService: true},
        {lang: 'vi-VN', localService: true}],
      speak: entry => spoken.push(entry), cancel: () => cancels++
    },
    SpeechSynthesisUtterance: Utterance, addEventListener() {}
  };
  async function fetch(url, opts) {
    pending.push({url, opts});
    return fetcher ? fetcher(opts) : {ok: status === 200, status, json: async () => result};
  }
  vm.runInNewContext(script, {document, window, AbortController, fetch});
  const module = window.GocTinArticleLanguages;
  function english(excerpt = 'RSS summary.') {
    module.mountEnglish({host, title: 'Original headline', excerpt, id: '41', viewer, signal: controller.signal});
  }
  function find(predicate, node = host) {
    if (predicate(node)) return node;
    for (const child of node.children) {
      const result = find(predicate, child);
      if (result) return result;
    }
  }
  const button = label => find(node => node.tag === 'button' && node.textContent === label);
  const panel = lang => find(node => node.tag === 'section' && node.lang === lang);
  return {english, module, host, controller, viewer, spoken, pending, button, panel, find, get cancels() { return cancels; }};
}

test('original is visible without sending data; POST is CSRF-protected and bilingual renders plain text', async () => {
  const page = fixture();
  page.english();
  assert.equal(page.pending.length, 0);
  assert.equal(page.panel('en').hidden, false);
  assert.equal(page.panel('vi').hidden, true);
  assert.equal(page.button('Nghe tiếng Việt').disabled, true);
  await page.button('Song ngữ').onclick();
  assert.equal(page.pending.length, 1);
  assert.equal(page.pending[0].url, '/api/articles/41/translation');
  assert.equal(page.pending[0].opts.method, 'POST');
  assert.equal(page.pending[0].opts.headers['X-CSRF-TOKEN'], 'fixture-token');
  assert.equal(page.pending[0].opts.body, undefined);
  assert.equal(page.panel('en').hidden, false);
  assert.equal(page.panel('vi').hidden, false);
  assert.match(page.panel('vi').textContent, /<img src=x>.*Tin mới/);
  assert.equal(page.find(node => node.tag === 'img'), undefined);
  await page.button('Tiếng Việt').onclick();
  assert.equal(page.panel('en').hidden, true);
  assert.equal(page.button('Tiếng Việt').attributes['aria-pressed'], 'true');
  assert.equal(page.button('Nghe tiếng Việt').disabled, false);
  await page.button('Tiếng Anh').onclick();
  assert.equal(page.panel('en').hidden, false);
  assert.equal(page.panel('vi').hidden, true);
  assert.equal(page.pending.length, 1);
});

test('failed or unavailable translation preserves the original and exposes the setup guide', async () => {
  const page = fixture({status: 503, result: {message: 'Chưa được cấu hình.'}});
  page.english();
  await page.button('Tiếng Việt').onclick();
  assert.equal(page.panel('en').hidden, false);
  assert.equal(page.panel('vi').hidden, true);
  assert.equal(page.button('Tiếng Anh').attributes['aria-pressed'], 'true');
  assert.match(page.host.textContent, /Chưa được cấu hình/);
  assert.equal(page.find(node => node.tag === 'a').href, '/huong-dan#doc-bao-tieng-anh');
  assert.equal(page.button('Nghe tiếng Việt').disabled, true);
});

test('changing to English during translation aborts the request and ignores its late result', async () => {
  let respond;
  const page = fixture({fetcher: () => new Promise(resolve => { respond = resolve; })});
  page.english();
  const fetching = page.button('Tiếng Việt').onclick();
  await page.button('Tiếng Anh').onclick();
  assert.equal(page.pending[0].opts.signal.aborted, true);
  respond({ok: true, json: async () => ({title: 'Late result'})});
  await fetching;
  assert.doesNotMatch(page.host.textContent, /Late result/);
  assert.equal(page.panel('vi').hidden, true);
});

test('speech prefers a matching local voice, chunks long text and stops on dismissal', () => {
  const page = fixture();
  page.english('long RSS summary '.repeat(50));
  assert.equal(page.spoken.length, 0);
  page.button('Nghe tiếng Anh').onclick();
  const first = page.spoken[0];
  assert.equal(first.voice.lang, 'en-US');
  assert.ok(Array.from(first.text).length <= 190);
  first.onend();
  assert.equal(page.spoken.length, 2);
  page.controller.abort();
  assert.equal(page.cancels, 1);
  page.spoken[1].onend();
  assert.equal(page.spoken.length, 2);
});

test('Vietnamese audio never falls back to an English voice; unsupported browser remains readable', async () => {
  const page = fixture({voices: [{lang: 'en-US', localService: true}]});
  page.english();
  await page.button('Tiếng Việt').onclick();
  page.button('Nghe tiếng Việt').onclick();
  assert.equal(page.spoken.length, 0);
  assert.match(page.host.textContent, /Không tìm thấy giọng tiếng Việt/);
  const unsupported = fixture({noSpeech: true});
  unsupported.english();
  assert.equal(unsupported.button('Nghe tiếng Anh').disabled, true);
  assert.equal(unsupported.panel('en').hidden, false);
});

test('Vietnamese article speaks only after the user clicks and uses a Vietnamese voice', () => {
  const page = fixture();
  page.module.mountVietnamese(page.host, () => 'Đoạn tin tiếng Việt.', page.controller.signal);
  assert.equal(page.spoken.length, 0);
  page.button('Nghe tiếng Việt').onclick();
  assert.equal(page.spoken[0].voice.lang, 'vi-VN');
  page.button('Dừng đọc').onclick();
  assert.equal(page.cancels, 1);
  assert.equal(page.button('Dừng đọc').disabled, true);
});


const integration = readFileSync(join(__dirname, '../../main/resources/static/site-interactions.js'), 'utf8');
function integratedReader(articleLanguage, {metadataLanguage = 'en', statuses = [200], session = false,
    demo = false, fetcher, responseId = '41'} = {}) {
  const handlers = {};
  const calls = [];
  const mounts = [];
  const saved = [];
  const requests = [];
  const viewerEvents = {};
  const nodes = {};
  const shell = new Node('header');
  shell.dataset = {libraryStorage: 'goctin.', appMode: demo ? 'demo' : 'normal'};
  const reader = new Node('dialog');
  const readerBody = new Node('div');
  Object.assign(reader, {
    dataset: {articleBase: '/items'}, open: false,
    showModal() { this.open = true; }, dispatchEvent() {},
    close() { this.open = false; viewerEvents.close?.(); },
    addEventListener(name, handler) { viewerEvents[name] = handler; }
  });
  readerBody.contains = child => readerBody.children.includes(child);
  const document = {
    documentElement: {style: {setProperty() {}}},
    querySelector: key => nodes[key] ?? null,
    querySelectorAll: () => [],
    addEventListener: (name, handler) => { handlers[name] = handler; },
    createElement(tag) {
      const node = new Node(tag);
      node.removeAttribute = key => { delete node.attributes[key]; };
      node.remove = () => { readerBody.children = readerBody.children.filter(child => child !== node); };
      node.replaceChildren = (...children) => { node.textContent = ''; node.children = children; };
      node.querySelectorAll = () => node.children.filter(child => ['p', 'h3'].includes(child.localName));
      node.querySelector = () => node.querySelectorAll()[0];
      Object.defineProperty(node, 'isConnected', {get: () => readerBody.contains(node)});
      return node;
    }
  };
  for (const selector of ['#viewer-title', '.viewer-bar button', '#type-settings']) {
    nodes[selector] = new Node('div');
  }
  Object.assign(nodes, {'.site-header': shell, '#viewer': reader, '#viewer-content': readerBody});
  const window = {
    addEventListener() {},
    GocTinHistory: {save: entry => saved.push(entry), available: () => false},
    GocTinArticleLanguages: {mountEnglish: options => mounts.push(options), mountVietnamese: (slot, getText) => mounts.push({getText})}
  };
  const paragraph = new Node('p');
  paragraph.localName = 'p';
  paragraph.textContent = 'Đoạn đã xác minh.';
  paragraph.attributes = [{name: 'style'}];
  paragraph.removeAttribute = name => { paragraph.attributes = paragraph.attributes.filter(a => a.name !== name); };
  const unexpected = {localName: 'aside', removed: false, remove() { this.removed = true; }};
  const body = {
    dataset: {excerpt: 'true'},
    querySelectorAll: selector => selector === '*' && metadataLanguage === 'vi' ? [paragraph, unexpected] : [],
    get childNodes() {
      return metadataLanguage === 'vi' ? [paragraph, ...(unexpected.removed ? [] : [unexpected])] : [];
    },
    get childElementCount() { return this.childNodes.length; }
  };
  const members = {
    '[data-reader-title]': {textContent: 'Current title'},
    '[data-reader-excerpt]': {textContent: 'Current feed summary'},
    '[data-reader-publisher]': {textContent: 'Current publisher'},
    '[data-reader-original]': {getAttribute: () => 'https://example.org/current-rss'},
    '.article-body': body
  };
  class DOMParser {
    parseFromString(html, mime) {
      assert.equal(html, 'reader fixture');
      assert.equal(mime, 'text/html');
      return {querySelector: selector => selector === '[data-reader-id]' ? {
        dataset: {readerId: responseId, articleLanguage: metadataLanguage},
        querySelector: key => members[key]
      } : null};
    }
  }
  async function fetch(url, options) {
    calls.push(url);
    requests.push(options);
    if (url.endsWith('/reader-fragment')) {
      const status = statuses[Math.min(calls.length - 1, statuses.length - 1)];
      const response = {ok: status === 200, status, text: async () => 'reader fixture'};
      return fetcher ? fetcher(response) : response;
    }
    if (articleLanguage === 'vi' && url.endsWith('/body')) return {ok: false, status: 502};
    throw Error('Unexpected separate article request: ' + url);
  }
  vm.runInNewContext(integration, {document, localStorage: {getItem() {}, setItem() {}}, window,
    AbortController, DOMParser, Event, fetch, URL});
  function openCard() {
    const contents = {
      'h2, h3': {textContent: articleLanguage === 'vi' ? 'Bài gốc tiếng Việt' : 'Original English'},
      '.story__excerpt': {textContent: articleLanguage === 'vi' ? 'Trích đoạn báo Việt' : 'Original feed summary'},
      '.story__publisher': {textContent: 'Original publisher'},
      '.original': {getAttribute: () => 'https://example.org/english-rss'}
    };
    const card = {
      dataset: {...(session ? {currentId: '41'} : {itemId: '41'}), articleLanguage},
      querySelector: key => contents[key], querySelectorAll: () => []
    };
    const button = {closest: () => card, hasAttribute: key => key === 'data-read'};
    handlers.click({target: {closest: () => button}});
  }
  function resume() {
    handlers['goctin:resume']({detail: {kind: 'article', id: '41', title: 'Stored title', url: ''}});
  }
  return {openCard, resume, mounts, calls, saved, requests, paragraph, unexpected,
    close: () => reader.close(), body: readerBody,
    retry: () => readerBody.children.find(node => node.attributes['aria-live'])?.children.find(node => node.tag === 'button'),
    title: () => nodes['#viewer-title'].textContent};
}

test('an English article card enters the RSS reader with no scraping request', () => {
  const page = integratedReader('en');
  page.openCard();
  assert.deepEqual(page.calls, []);
  assert.equal(page.mounts[0].title, 'Original English');
  assert.equal(page.mounts[0].excerpt, 'Original feed summary');
  assert.equal(page.saved[0].title, 'Original English');
});

test('English history resume gets current RSS metadata in one response without a body request', async () => {
  const page = integratedReader();
  page.resume();
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(page.calls, ['/items/41/reader-fragment']);
  assert.equal(page.requests[0].mode, 'same-origin');
  assert.equal(page.requests[0].redirect, 'error');
  assert.equal(page.title(), 'Current publisher');
  assert.equal(page.mounts[0].title, 'Current title');
  assert.equal(page.mounts[0].excerpt, 'Current feed summary');
  assert.equal(page.saved[0].url, 'https://example.org/current-rss');
});


test('Vietnamese session reads one server fragment, speaks verified text and drops unsupported markup', async () => {
  const page = integratedReader(undefined, {metadataLanguage: 'vi', session: true});
  page.openCard();
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(page.calls, ['/items/41/reader-fragment']);
  assert.equal(page.saved.length, 1);
  assert.equal(page.saved[0].title, 'Current title');
  assert.equal(page.title(), 'Current publisher');
  assert.equal(page.mounts[0].getText(), 'Current title. Current feed summary. Đoạn đã xác minh.');
  assert.equal(page.unexpected.removed, true);
  assert.deepEqual(page.paragraph.attributes, []);
});

test('missing article leaves history unchanged and retry is an explicit new fragment request', async () => {
  const page = integratedReader(undefined, {metadataLanguage: 'vi', session: true, statuses: [404, 200]});
  page.openCard();
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(page.calls, ['/items/41/reader-fragment']);
  assert.equal(page.saved.length, 0);
  assert.match(page.body.textContent, /không còn khả dụng.*Tiến độ trước đó được giữ nguyên/);
  assert.equal(page.retry().textContent, 'Thử lại');
  page.retry().onclick();
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(page.calls, ['/items/41/reader-fragment', '/items/41/reader-fragment']);
  assert.equal(page.saved.length, 1);
});

test('closing before the response resolves aborts and does not change history or mount stale text', async () => {
  let respond;
  const page = integratedReader(undefined, {metadataLanguage: 'vi',
    fetcher: response => new Promise(resolve => { respond = () => resolve(response); })});
  page.resume();
  page.close();
  assert.equal(page.requests[0].signal.aborted, true);
  respond();
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(page.saved.length, 0);
  assert.equal(page.mounts.length, 0);
  assert.equal(page.body.textContent, '');
});

test('demo strips public URLs and rejects mismatched article snapshots', async () => {
  const demo = integratedReader(undefined, {demo: true});
  demo.resume();
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(demo.saved[0].url, '');
  const mismatch = integratedReader(undefined, {responseId: '42'});
  mismatch.resume();
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(mismatch.saved.length, 0);
  assert.equal(mismatch.mounts.length, 0);
  assert.equal(mismatch.retry().textContent, 'Thử lại');
});

test('rate limiting shows the safe server message with original text still visible', async () => {
  const page = fixture({status: 429, result: {message: 'Đang có nhiều yêu cầu. Hãy thử lại sau.'}});
  page.english();
  await page.button('Tiếng Việt').onclick();
  assert.match(page.host.textContent, /Đang có nhiều yêu cầu/);
  assert.equal(page.panel('en').hidden, false);
  assert.equal(page.panel('vi').hidden, true);
});

test('Vietnamese RSS summary remains speakable if the full article cannot load', async () => {
  const page = integratedReader('vi');
  page.openCard();
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(page.calls, ['/items/41/body']);
  assert.equal(page.mounts[0].getText(), 'Bài gốc tiếng Việt. Trích đoạn báo Việt');
});
