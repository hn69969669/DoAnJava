import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import { runInNewContext } from 'node:vm';

const script = readFileSync(new URL('../../main/resources/static/youtube-playback-history.js', import.meta.url), 'utf8');
const id = 'AceD0bEf-0_';
const origin = 'http://127.0.0.1:8080';
const states = {UNSTARTED: -1, ENDED: 0, PLAYING: 1, PAUSED: 2, BUFFERING: 3};
function fixture({previous = null, mode = 'normal'} = {}) {
  const requests = [], players = [], records = [];
  const intervals = new Map(), timeouts = new Map(), listeners = new Map();
  let timer = 0;
  const iframe = {
    isConnected: true,
    tagName: 'IFRAME',
    src: 'https://www.youtube-nocookie.com/embed/' + id
      + '?autoplay=1&enablejsapi=1&origin=' + encodeURIComponent(origin)
  };
  class Player {
    constructor(element, {events}) {
      this.events = events;
      this.state = states.UNSTARTED;
      this.current = 0;
      this.duration = 0;
      this.url = 'https://www.youtube.com/watch?v=' + id;
      this.seeks = [];
      this.destroyed = false;
      this.iframe = element;
      players.push(this);
    }
    getVideoUrl() { return this.url; }
    getCurrentTime() { return this.current; }
    getDuration() { return this.duration; }
    getPlayerState() { return this.state; }
    seekTo(position, allowSeekAhead) { this.seeks.push([position, allowSeekAhead]); }
    destroy() { this.destroyed = true; this.iframe.isConnected = false; }
    ready() { this.events.onReady({target: this}); }
    change(state, current, duration) {
      Object.assign(this, {state, current, duration});
      this.events.onStateChange({target: this, data: state});
    }
    fail(code) { this.events.onError({target: this, data: code}); }
  }
  const window = {
    location: {origin},
    GocTinHistory: {
      get(kind, key) {
        assert.equal(kind, 'video');
        assert.equal(key, id);
        return previous;
      },
      save(record) { records.push({...record}); return record; }
    },
    addEventListener(name, fn) { listeners.set(name, fn); },
    removeEventListener(name) { listeners.delete(name); }
  };
  const document = {
    querySelector() { return {dataset: {appMode: mode}}; },
    createElement(name) { return {name, remove() { this.removed = true; }}; },
    head: {appendChild(node) { requests.push(node); }}
  };
  runInNewContext(script, {
    window, document, URL,
    setInterval(fn) { intervals.set(++timer, fn); return timer; },
    clearInterval(key) { intervals.delete(key); },
    setTimeout(fn) { timeouts.set(++timer, fn); return timer; },
    clearTimeout(key) { timeouts.delete(key); }
  });
  const tracking = window.GocTinVideoHistory;
  return {
    ...tracking, iframe, players, requests, records, intervals, timeouts, listeners,
    open(overrides) { return tracking.attach({iframe, id, title: 'Tiêu đề thử', publisher: 'Kênh thử', ...overrides}); },
    tick() { for (const fn of intervals.values()) fn(); },
    async available() {
      window.YT = {Player, PlayerState: states};
      window.onYouTubeIframeAPIReady?.();
      await Promise.resolve();
    }
  };
}

test('no external API before a real supported click; demo and wrong origins stay offline', () => {
  const demo = fixture({mode: 'demo'});
  demo.open()();
  assert.equal(demo.requests.length, 0);
  const real = fixture();
  assert.equal(real.requests.length, 0);
  real.open({id: 'mock-video'})();
  const wrong = {...real.iframe, src: real.iframe.src.replace(encodeURIComponent(origin), 'https://other.example')};
  real.open({iframe: wrong})();
  assert.equal(real.requests.length, 0);
});

test('stores real playback, pauses, completes, and cleanup never reopens a completed record', async () => {
  const f = fixture();
  const close = f.open();
  assert.equal(f.requests.length, 1);
  assert.equal(f.requests[0].src, 'https://www.youtube.com/iframe_api');
  await f.available();
  const [p] = f.players;
  p.ready();
  p.change(states.PLAYING, 0, 120);
  assert.equal(f.records.length, 0);
  p.current = 6.25;
  f.tick();
  assert.equal(f.records.at(-1).progress, 6);
  assert.equal(f.records.at(-1).status, 'in_progress');
  p.change(states.PAUSED, 8.99, 120);
  assert.equal(f.records.at(-1).progress, 8);
  assert.equal(f.intervals.size, 0);
  p.change(states.PLAYING, 115, 120);
  p.change(states.ENDED, 120, 120);
  const last = f.records.at(-1);
  assert.deepEqual(last, {kind: 'video', id, title: 'Tiêu đề thử', publisher: 'Kênh thử',
    url: 'https://www.youtube.com/watch?v=' + id, progress: 120, duration: 120, status: 'completed'});
  const count = f.records.length;
  close();
  close();
  assert.equal(f.records.length, count);
  assert.equal(f.intervals.size, 0);
  assert.equal(f.listeners.size, 0);
  assert.equal(p.destroyed, true);
});

test('resume waits for real play and seek telemetry; no startup zero reset', async () => {
  const f = fixture({previous: {status: 'in_progress', progress: 39, duration: 100}});
  const close = f.open();
  await f.available();
  const [p] = f.players;
  p.ready();
  assert.equal(p.seeks.length, 0);
  p.change(states.PLAYING, 0, 0);
  assert.equal(f.records.length, 0);
  p.duration = 100;
  f.tick();
  assert.deepEqual(p.seeks, [[39, true]]);
  p.current = 4;
  f.tick();
  assert.equal(f.records.length, 0);
  p.current = 40;
  f.tick();
  assert.equal(f.records.at(-1).progress, 40);
  p.change(states.PAUSED, 21, 100);
  assert.equal(f.records.at(-1).progress, 21); // moving back deliberately is a valid new place
  close();
});

test('same frame uses one player and observers receive current and late onReady', async () => {
  const f = fixture();
  const close = f.open();
  assert.equal(f.open(), close);
  const events = [];
  const unobserve = f.observe(f.iframe, {
    onReady(event, YT) { events.push(event.target); assert.equal(YT.PlayerState.PLAYING, 1); },
    onStateChange(event) { events.push(event.data); }
  });
  await f.available();
  const [p] = f.players;
  p.ready();
  f.observe(f.iframe, {onReady(event) { events.push(event.target); }});
  assert.equal(f.players.length, 1);
  assert.equal(f.requests.length, 1);
  p.change(states.PLAYING, 1, 30);
  assert.deepEqual(events, [p, p, states.PLAYING]);
  unobserve();
  p.change(states.PAUSED, 2, 30);
  assert.equal(events.length, 3);
  close();
});

test('unavailable video neither marks watched nor changes previous progress', async () => {
  const f = fixture({previous: {status: 'in_progress', progress: 25}});
  const notices = [];
  const close = f.open({onStatus: text => notices.push(text)});
  await f.available();
  const [p] = f.players;
  p.ready();
  p.fail(150);
  p.change(states.ENDED, 70, 70);
  assert.equal(f.records.length, 0);
  assert.equal(f.intervals.size, 0);
  assert.match(notices[0], /không phát được/u);
  close();
});

test('a closed iframe is never attached later; script failures allow a new attempt', async () => {
  const f = fixture();
  const close = f.open();
  close();
  await f.available();
  assert.equal(f.players.length, 0);
  const failed = fixture();
  const notices = [];
  failed.open({onStatus: text => notices.push(text)})();
  failed.requests[0].onerror();
  await Promise.resolve();
  await Promise.resolve();
  assert.equal(notices.length, 0);
  failed.open();
  assert.equal(failed.requests.length, 2);
  assert.equal(failed.requests[0].removed, true);
  await failed.available();
  assert.equal(failed.players.length, 1);
});

test('player already playing when the API becomes ready uses measured position', async () => {
  const f = fixture({previous: {status: 'completed', progress: 120}});
  f.open();
  await f.available();
  const [p] = f.players;
  Object.assign(p, {state: states.PLAYING, current: 11, duration: 120});
  p.ready();
  assert.equal(f.records.length, 0); // rewatching doesn't downgrade completed history
  assert.equal(f.intervals.size, 1);
  p.change(states.ENDED, 120, 120);
  assert.equal(f.records.at(-1).status, 'completed');
});

test('cleanup removes orphan polling when the iframe is removed without a close event', async () => {
  const f = fixture();
  f.open();
  await f.available();
  const [p] = f.players;
  p.ready();
  p.change(states.PLAYING, 8, 80);
  f.iframe.isConnected = false;
  f.tick();
  assert.equal(f.intervals.size, 0);
  assert.equal(f.listeners.size, 0);
  assert.equal(p.destroyed, true);
});

test('a related YouTube video playing inside the same iframe cannot overwrite progress', async () => {
  const f = fixture();
  f.open();
  await f.available();
  const [p] = f.players;
  p.ready();
  p.change(states.PLAYING, 9, 90);
  assert.equal(f.records.at(-1).progress, 9);
  p.url = 'https://www.youtube.com/watch?v=anOther-idX';
  p.change(states.PLAYING, 5, 60);
  p.current = 8;
  f.tick();
  p.change(states.ENDED, 60, 60);
  assert.equal(f.records.length, 1);
  assert.equal(f.records[0].progress, 9);
  assert.equal(f.records[0].status, 'in_progress');
  p.url = 'https://www.youtube.com/watch?v=' + id;
  p.change(states.PLAYING, 10, 90);
  assert.equal(f.records.at(-1).progress, 10);
});
