(() => {
  // Signal a completed connection change, never send a token, channel or account identifier.
  if (typeof BroadcastChannel !== 'undefined') {
    const connection = new BroadcastChannel('goctin.youtube.connection');
    connection.onmessage = event => {
      if (event.data === 'changed') location.reload();
    };
    if (document.querySelector('#youtube-personal')?.dataset.accountChanged === 'true') {
      connection.postMessage('changed');
    }
  }
  window.addEventListener('pageshow', event => { if (event.persisted) location.reload(); });
  const root = document.querySelector('#discover');
  if (!root) return;
  const storage = document.querySelector('.site-header')?.dataset.libraryStorage || 'goctin.';
  const dialog = document.querySelector('#viewer');
  const content = document.querySelector('#viewer-content');
  const unavailable = new Set();
  let queue = [], playing, timer, request;
  const panel = () => root.querySelector('.clip-panel');
  function ids(key) {
    try {
      const values = JSON.parse(localStorage.getItem(storage + key));
      if (Array.isArray(values)) return [...new Set(values.filter(id => typeof id === 'string' && /^[a-zA-Z0-9_-]{11}$/.test(id)))].slice(-500);
    } catch {}
    return [];
  }
  function markOpened(id) {
    const opened = new Set(ids('opened'));
    opened.delete(id);
    opened.add(id);
    try { localStorage.setItem(storage + 'opened', JSON.stringify([...opened].slice(-500))); } catch {}
  }
  function schedule(delay) {
    clearTimeout(timer);
    timer = setTimeout(() => refresh(), delay);
  }
  function prepare() {
    const form = root.querySelector('.legacy-clips');
    if (form) {
      const later = ids('later'), hidden = ids('hidden');
      form.elements.namedItem('later').value = later.join(',');
      form.elements.namedItem('hidden').value = hidden.join(',');
      form.toggleAttribute('hidden', !later.length && !hidden.length);
    }
    schedule(panel().dataset.loading === 'true' ? 2500 : 900000);
  }
  function fail() {
    const status = root.querySelector('[role=status]');
    status.textContent = 'Không cập nhật được danh sách. ';
    status.append(button('Thử lại', () => refresh()));
    schedule(30000);
  }
  async function refresh(more = false) {
    request?.abort();
    const current = request = new AbortController();
    const timeout = setTimeout(() => current.abort(), 12000);
    const params = new URLSearchParams(new FormData(root.querySelector('.clip-filters')));
    params.set('limit', Math.min(5000, Number(panel().dataset.limit) + (more ? 24 : 0)));
    try {
      const response = await fetch('/videos/choices?' + params, {
        signal: current.signal, cache: 'no-store', headers: {'X-Opened-Videos': ids('opened').join(',')}
      });
      if (!response.ok) throw Error();
      const next = new DOMParser().parseFromString(await response.text(), 'text/html').querySelector('.clip-panel');
      if (!next) throw Error();
      if (request !== current) return;
      if (panel().dataset.ticket && panel().dataset.ticket !== next.dataset.ticket) {
        if (dialog.open) dialog.close();
        queue = [];
        unavailable.clear();
      }
      panel().replaceWith(next);
      prepare();
    } catch {
      if (request === current) fail();
    } finally { clearTimeout(timeout); }
  }
  root.addEventListener('change', event => {
    if (event.target.matches('.clip-filters select')) refresh();
  });
  root.addEventListener('click', event => {
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    if (event.target.closest('.load-clips')) {
      event.preventDefault();
      refresh(true);
      return;
    }
    const link = event.target.closest('[data-play]');
    if (!link || typeof dialog?.showModal !== 'function') return;
    event.preventDefault();
    queue = [...root.querySelectorAll('.clip')].map(card => ({
      id: card.dataset.clipId, publisher: card.dataset.publisher, title: card.querySelector('h3').textContent.trim(),
      form: card.querySelector('.clip-actions')
    }));
    play(queue.find(c => c.id === link.closest('.clip').dataset.clipId));
  });
  async function submitChoice(form, submitter) {
    const data = new FormData(form);
    data.set('action', submitter.value);
    submitter.disabled = true;
    try {
      const response = await fetch(form.getAttribute('action'), {method:'POST', body:new URLSearchParams(data),
        signal: AbortSignal.timeout(12000)});
      if (!response.ok || !response.redirected) throw Error();
      const page = new DOMParser().parseFromString(await response.text(), 'text/html');
      if (page.querySelector('.clip-panel')?.dataset.ticket !== form.elements.ticket.value) {
        location.reload();
        return;
      }
      if (submitter.hasAttribute('aria-pressed')) {
        const saved = submitter.value === 'save';
        submitter.value = saved ? 'remove' : 'save';
        submitter.textContent = saved ? 'Bỏ lưu' : 'Xem sau';
        submitter.setAttribute('aria-pressed', saved);
      }
      await refresh();
    } catch {
      fail();
      if (dialog.open) content.append(node('p','Chưa xác nhận được thay đổi. Hãy tải lại danh sách.', 'notice'));
    } finally { submitter.disabled = false; }
  }
  root.addEventListener('submit', event => {
    if (!event.target.matches('.clip-actions') || !event.submitter) return;
    event.preventDefault();
    submitChoice(event.target, event.submitter);
  });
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
  function saveButton(c) {
    const action = c.form.querySelector('[aria-pressed]').cloneNode(true);
    action.type = 'button';
    action.onclick = () => submitChoice(c.form, action);
    return action;
  }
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
        if (e.data === yt.PlayerState.PLAYING) markOpened(c.id);
        if (e.data === yt.PlayerState.ENDED && next && autoplay()) play(next);
      },
      onError(event) {
        if (!current()) return;
        const blocked = [100,101,150].includes(event.data);
        if (blocked) {
          unavailable.add(c.id);
          bar.before(node('p', 'Video bị chặn nhúng. Hãy mở trên YouTube.', 'notice'));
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
  prepare();
  if (ids('opened').length) refresh();
})();
