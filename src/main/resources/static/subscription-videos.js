(() => {
  const root = document.querySelector('#discover');
  if (!root) return;
  const storage = document.querySelector('.site-header')?.dataset.libraryStorage || 'goctin.';
  const grid = root.querySelector('.clips');
  const status = root.querySelector('[role=status]');
  const order = root.querySelector('#clip-order');
  const channel = root.querySelector('#channel-choice');
  const more = root.querySelector('.load-clips');
  const dialog = document.querySelector('#viewer');
  const content = document.querySelector('#viewer-content');
  const fold = text => text.normalize('NFD').replace(/\p{M}/gu,'').toLowerCase().replaceAll('đ','d').trim();
  const query = fold(root.dataset.query || '');
  const words = (root.dataset.interests || '').split('\n').map(fold).filter(Boolean);
  const compact = () => root.closest('[data-layout=both]') !== null;
  let clips = [], message = '', loading = true, limit, queue = [], playing;
  const unavailable = new Set();
  const preferences = {};
  for (const key of ['later', 'hidden', 'opened']) {
    let ids;
    try { ids = JSON.parse(localStorage.getItem(storage + key)); } catch {}
    preferences[key] = new Set(Array.isArray(ids) ? ids : []);
  }
  function toggle(key, id, enabled) {
    const ids = preferences[key];
    ids.delete(id);
    if (enabled) ids.add(id);
    while (ids.size > 500) ids.delete(ids.values().next().value);
    try { localStorage.setItem(storage + key, JSON.stringify([...ids])); } catch {}
  }
  function node(tag, text, cls = '') {
    const el = document.createElement(tag);
    el.className = cls;
    el.textContent = text;
    return el;
  }
  function button(label, action, cls = 'button--ghost button--small') {
    const el = node('button', label, cls);
    el.type = 'button';
    el.onclick = action;
    return el;
  }
  function ranked() {
    const selected = clips.filter(c => !unavailable.has(c.id) && (!channel.value || c.channel === channel.value)
      && (order.value === 'hidden' ? preferences.hidden.has(c.id) : !preferences.hidden.has(c.id))
      && (order.value !== 'later' || preferences.later.has(c.id))
      && (!query || c.search.includes(query)));
    selected.sort((a,b) => b.time - a.time);
    if (order.value !== 'for-you') return selected;
    // Alternate channels so a busy channel cannot occupy the entire front page.
    const counts = new Map();
    for (const clip of selected) {
      const index = counts.get(clip.channel) || 0;
      counts.set(clip.channel, index + 1);
      clip.rank = index + (preferences.opened.has(clip.id) ? 8 : 0)
        - (words.some(w => clip.search.includes(w)) ? 2 : 0)
        - (preferences.later.has(clip.id) ? 1 : 0);
    }
    return selected.sort((a,b) => a.rank - b.rank || b.time - a.time);
  }
  function saveButton(c) {
    const saved = () => preferences.later.has(c.id);
    const label = () => saved() ? 'Đã lưu' : 'Xem sau';
    const save = button(label(), () => {
      toggle('later', c.id, !saved());
      save.textContent = label();
      save.setAttribute('aria-pressed', saved());
      render();
    });
    save.setAttribute('aria-pressed', saved());
    return save;
  }
  function duration(value) {
    const m = /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(value);
    if (!m) return '';
    const pad = n => (n || '0').padStart(2,'0');
    return (m[1] ? m[1] + ':' + pad(m[2]) : m[2] || '0') + ':' + pad(m[3]);
  }
  function card(c, list) {
    const article = node('article', '', 'clip');
    const start = () => { queue = list.slice(); play(c); };
    const cover = button('', start, 'clip-cover');
    cover.setAttribute('aria-label', 'Phát ' + c.title);
    const img = document.createElement('img');
    img.loading = 'lazy';
    img.referrerPolicy = 'no-referrer';
    img.alt = '';
    img.src = 'https://i.ytimg.com/vi/' + c.id + '/hqdefault.jpg';
    img.onerror = () => img.remove();
    cover.append(img, node('span','▶','clip-play'));
    const time = duration(c.duration);
    if (time) cover.append(node('span', time, 'video-cover__duration'));
    const copy = node('div', '', 'clip-copy');
    const heading = node('h3', '');
    heading.append(button(c.title, start, 'headline'));
    heading.title = c.title;
    const published = c.time ? ' · ' + new Date(c.time).toLocaleDateString('vi-VN') : '';
    const actions = node('div', '', 'actions');
    const hidden = preferences.hidden.has(c.id);
    actions.append(saveButton(c), button(hidden ? 'Hiện lại' : 'Ẩn', () => {
      toggle('hidden', c.id, !hidden);
      render();
    }));
    copy.append(heading, node('p', c.publisher + published, 'muted'), actions);
    article.append(cover, copy);
    return article;
  }
  function render(reset = false) {
    if (reset || !limit) limit = compact() ? 6 : 24;
    const list = ranked();
    grid.replaceChildren(...list.slice(0, limit).map(c => card(c, list)));
    more.hidden = list.length <= limit;
    status.textContent = (loading && !clips.length ? 'Đang tải video từ YouTube…' :
      !list.length ? (query ? 'Không có video khớp tìm kiếm.' : 'Chưa có video trong mục này.') :
      list.length + ' video · ' + (channel.value ? '1 kênh' : new Set(list.map(c => c.channel)).size + ' kênh đăng ký'))
      + (message ? ' ' + message : '');
  }
  more.onclick = () => { limit += compact() ? 6 : 24; render(); };
  order.onchange = channel.onchange = () => render(true);
  document.addEventListener('layoutchange', () => render(true));
  let stopObserving, loopCheck, skipTimer;
  function dispose() {
    clearInterval(loopCheck);
    clearTimeout(skipTimer);
    stopObserving?.();
    stopObserving = undefined;
  }
  dialog.addEventListener('goctin:viewer-dispose', dispose);
  function play(c, skipped = 0) {
    dispose();
    playing = c.id;
    document.dispatchEvent(new CustomEvent('playclip', {detail:c}));
    const frame = content.querySelector('iframe');
    if (!frame) return;
    const next = queue.slice(queue.indexOf(c) + 1).find(item => !unavailable.has(item.id));
    const bar = node('div', '', 'actions queue-controls');
    bar.append(saveButton(c));
    if (next) {
      bar.append(button('Tiếp theo →', () => play(next), 'button--small'));
      const label = node('label', ' Tự phát tiếp');
      const auto = document.createElement('input');
      auto.type = 'checkbox';
      try { auto.checked = localStorage.getItem(storage + 'autoplay') === 'yes'; } catch {}
      auto.onchange = () => {
        try { localStorage.setItem(storage + 'autoplay', auto.checked ? 'yes' : 'no'); } catch {}
      };
      label.prepend(auto);
      bar.append(label);
    }
    const title = node('h2', c.title);
    frame.after(title, node('p', c.publisher, 'muted'), bar);
    if (next) bar.after(node('p', 'Tiếp theo · ' + next.title, 'muted queue-next'));
    const playback = window.GocTinVideoHistory;
    const autoplay = () => bar.querySelector('input')?.checked === true;
    const current = () => frame.isConnected && playing === c.id;
    stopObserving = playback?.observe(frame, {
      onReady(event, yt) {
        if (!current() || !next) return;
        // Some short videos loop without an ENDED event.
        const player = event.target;
        let last = 0;
        loopCheck = setInterval(() => {
          try {
            if (!current() || !autoplay() || !playback.matchesVideo?.(player, c.id)
              || player.getPlayerState() !== yt.PlayerState.PLAYING) {
              last = 0;
              return;
            }
            const time = player.getCurrentTime();
            const length = player.getDuration();
            if (Number.isFinite(time) && Number.isFinite(length) && length > 3 && length <= 185
                && last >= length - 1.2 && time < 1.5) play(next);
            last = Number.isFinite(time) ? time : 0;
          } catch {
            last = 0;
          }
        }, 350);
      },
      onStateChange(e, yt) {
        if (!current() || !playback.matchesVideo?.(e.target, c.id)) return;
        if (e.data === yt.PlayerState.PLAYING) toggle('opened', c.id, true);
        if (e.data === yt.PlayerState.ENDED && next && autoplay()) play(next);
      },
      onError(event) {
        if (!current()) return;
        const blocked = [100,101,150].includes(event.data);
        if (blocked) {
          unavailable.add(c.id);
          render();
        }
        if (blocked && next && skipped < 2 && autoplay()) {
          bar.before(node('p', 'Đang chuyển sang video tiếp theo…', 'notice'));
          skipTimer = setTimeout(() => {
            if (current() && autoplay()) play(next, skipped + 1);
          }, 1600);
        }
      }
    });
  }
  async function load() {
    let delay = 900000;
    try {
      const response = await fetch('/videos/discover');
      if (!response.ok) throw new Error();
      const data = await response.json();
      loading = data.loading;
      message = data.message;
      clips = data.clips.map(c => ({...c, time: Date.parse(c.published) || 0, search: fold(c.title + ' ' + c.publisher)}));
      const previous = channel.value;
      channel.options.length = 1;
      const publishers = new Map(clips.map(c => [c.channel, c.publisher]));
      for (const [id, name] of publishers) channel.add(new Option(name, id));
      if (publishers.has(previous)) channel.value = previous;
      if (loading) delay = 2000;
    } catch {
      loading = false;
      message = 'Không kết nối được. Đang chờ thử lại.';
      delay = 30000;
    }
    render();
    setTimeout(load, delay);
  }
  load();
})();
