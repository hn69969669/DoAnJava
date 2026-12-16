(() => {
  const DAY_MS = 86_400_000;
  const KEEP_DAYS = 90;
  const MAX_ROWS = 400;
  const MAX_PAYLOAD = 1_048_576;
  const MAX_VIDEO_SECONDS = 7 * DAY_MS / 1000;
  const FORMAT = 1;
  const STATUS = new Set(['opened', 'in_progress', 'completed']);
  const SECRET_PARAM = /^(?:access[_-]?token|refresh[_-]?token|id[_-]?token|token|api[_-]?key|key|secret|client[_-]?secret|auth|authorization|password|passwd|session(?:id)?|signature|sig|credential|oauth.*|x-amz-.*)$/i;
  const vietnamDay = new Intl.DateTimeFormat('en', {
    timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit'
  });

  function storageKey() {
    const scope = document.querySelector('.site-header')?.dataset;
    const mode = scope?.appMode === 'real' ? 'normal' : scope?.appMode;
    const library = scope?.libraryStorage;
    if (!['demo', 'normal'].includes(mode) || !/^[A-Za-z0-9._-]{1,120}$/.test(library ?? '')) return null;
    return 'goctin.history.v1:' + mode + ':' + library;
  }

  function dayAt(at) {
    const parts = Object.fromEntries(vietnamDay.formatToParts(at).map(({type, value}) => [type, value]));
    return parts.year + '-' + parts.month + '-' + parts.day;
  }

  function itemId(kind, value) {
    if (kind === 'article' && typeof value === 'number' && Number.isSafeInteger(value)) value = String(value);
    if (typeof value !== 'string') return null;
    if (kind === 'video') return /^[A-Za-z0-9_-]{11}$/.test(value) ? value : null;
    if (kind !== 'article' || !/^[1-9][0-9]{0,18}$/.test(value)) return null;
    return value.length < 19 || value <= '9223372036854775807' ? value : null;
  }

  function text(value, limit) {
    return typeof value === 'string' ? value.trim().replace(/\s+/g, ' ').slice(0, limit) : '';
  }

  function safeUrl(value) {
    if (typeof value !== 'string' || value.length > 1024) return null;
    try {
      const url = new URL(value);
      if (!['http:', 'https:'].includes(url.protocol) || !url.hostname) return null;
      url.username = '';
      url.password = '';
      url.hash = '';
      for (const name of new Set(url.searchParams.keys())) {
        if (SECRET_PARAM.test(name)) url.searchParams.delete(name);
      }
      return url.href.length <= 1024 ? url.href : null;
    } catch {
      return null;
    }
  }

  function finite(value) {
    return typeof value === 'number' && Number.isFinite(value);
  }

  function normalized(input, previous, at) {
    if (!input || typeof input !== 'object') return null;
    const kind = input.kind;
    const id = itemId(kind, input.id);
    const title = text(input.title, 240) || previous?.title;
    if (!id || !title) return null;
    const suppliedProgress = finite(input.progress);
    const duration = kind === 'video' && finite(input.duration) && input.duration > 0
      ? Math.min(input.duration, MAX_VIDEO_SECONDS)
      : previous?.duration ?? null;
    const progress = Math.max(0, Math.min(kind === 'article' ? 1 : duration ?? MAX_VIDEO_SECONDS,
      suppliedProgress ? input.progress : previous?.progress ?? 0));
    // Opening a link is not a fresh playback/scroll sample. Keep an earlier place and status.
    const status = input.status === 'opened' && !suppliedProgress && previous
      ? previous.status
      : STATUS.has(input.status) ? input.status
        : !suppliedProgress && previous ? previous.status
          : progress > 0 ? 'in_progress' : 'opened';
    return {
      kind, id, title,
      publisher: text(input.publisher, 100) || previous?.publisher || '',
      url: safeUrl(input.url) || previous?.url || null,
      progress, duration, status,
      visitedAt: new Date(at).toISOString(),
      day: dayAt(at)
    };
  }

  function load(key, now = Date.now()) {
    if (!key) return null;
    try {
      const raw = window.localStorage.getItem(key);
      if (raw === null) return [];
      if (raw.length > MAX_PAYLOAD) return null;
      const data = JSON.parse(raw);
      if (data?.version !== FORMAT || !Array.isArray(data.entries) || data.entries.length > MAX_ROWS) return null;
      const cutoff = dayAt(now - (KEEP_DAYS - 1) * DAY_MS);
      const byDay = new Map();
      for (const saved of data.entries) {
        if (typeof saved?.visitedAt !== 'string') continue;
        const at = Date.parse(saved.visitedAt);
        if (!Number.isFinite(at) || at > now + DAY_MS) continue;
        const row = normalized(saved, null, at);
        if (!row || row.day < cutoff) continue;
        const instance = row.day + ':' + row.kind + ':' + row.id;
        const earlier = byDay.get(instance);
        if (!earlier || row.visitedAt > earlier.visitedAt) byDay.set(instance, row);
      }
      return [...byDay.values()].sort((a, b) => b.visitedAt.localeCompare(a.visitedAt));
    } catch {
      return null;
    }
  }

  function persist(key, entries) {
    if (!key) return false;
    try {
      const payload = JSON.stringify({version: FORMAT, entries});
      if (payload.length > MAX_PAYLOAD) return false;
      window.localStorage.setItem(key, payload);
      return true;
    } catch {
      return false;
    }
  }

  function list() {
    return load(storageKey()) ?? [];
  }

  function get(kind, id) {
    const valid = itemId(kind, id);
    return valid ? list().find(row => row.kind === kind && row.id === valid) ?? null : null;
  }

  function save(input) {
    const key = storageKey();
    const now = Date.now();
    const rows = load(key, now);
    const id = itemId(input?.kind, input?.id);
    if (!rows || !id) return null;
    const same = row => row.kind === input.kind && row.id === id;
    const entry = normalized(input, rows.find(same), now);
    if (!entry) return null;
    // Replace today's snapshot, not earlier days. The newest match also serves as resume state.
    const daily = rows.filter(row => row.day !== entry.day || !same(row));
    return persist(key, [entry, ...daily].slice(0, MAX_ROWS)) ? entry : null;
  }

  function remove(kind, id, day) {
    const key = storageKey();
    const rows = load(key);
    const valid = itemId(kind, id);
    if (!rows || !valid || (day !== undefined && (typeof day !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(day)))) return false;
    return persist(key, rows.filter(row => row.kind !== kind || row.id !== valid || (day !== undefined && row.day !== day)));
  }

  function clear() {
    const key = storageKey();
    if (!key) return false;
    try {
      window.localStorage.removeItem(key);
      return true;
    } catch {
      return false;
    }
  }

  function available() {
    const key = storageKey();
    if (!load(key)) return false;
    try {
      const probe = key + ':probe';
      window.localStorage.setItem(probe, '');
      window.localStorage.removeItem(probe);
      return true;
    } catch {
      return false;
    }
  }

  window.GocTinHistory = Object.freeze({get, list, save, remove, clear, available});
})();
