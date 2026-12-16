(() => {
  'use strict';
  // https://developers.google.com/youtube/iframe_api_reference
  const POLL_MS = 5000;
  const sessions = new WeakMap();
  let apiRequest;

  function youtubeApi() {
    if (typeof window.YT?.Player === 'function') return Promise.resolve(window.YT);
    if (apiRequest) return apiRequest;
    const attempt = new Promise((resolve, reject) => {
      const script = document.createElement('script');
      const previous = window.onYouTubeIframeAPIReady;
      let timeout;
      function finish(ok) {
        clearTimeout(timeout);
        script.onerror = null;
        if (window.onYouTubeIframeAPIReady === ready) {
          if (previous === undefined) delete window.onYouTubeIframeAPIReady;
          else window.onYouTubeIframeAPIReady = previous;
        }
        if (ok) resolve(window.YT);
        else {
          script.remove();
          reject(new Error('YouTube IFrame API unavailable'));
        }
      }
      function ready() {
        finish(typeof window.YT?.Player === 'function');
        try { previous?.call(window); } catch {}
      }
      window.onYouTubeIframeAPIReady = ready;
      script.async = true;
      script.src = 'https://www.youtube.com/iframe_api';
      script.onerror = () => finish(false);
      timeout = setTimeout(() => finish(false), 12000);
      document.head.appendChild(script);
    });
    apiRequest = attempt;
    attempt.catch(() => { if (apiRequest === attempt) apiRequest = undefined; });
    return attempt;
  }

  const noop = () => {};
  function canTrack(iframe, id) {
    const mode = document.querySelector('.site-header')?.dataset.appMode;
    if (mode !== 'normal' && mode !== 'real') return false;
    if (!iframe?.isConnected || iframe.tagName !== 'IFRAME' || typeof id !== 'string' || !/^[A-Za-z0-9_-]{11}$/.test(id)) return false;
    try {
      const url = new URL(iframe.src);
      return url.protocol === 'https:' && !url.port && !url.username && !url.password
        && ['www.youtube-nocookie.com', 'www.youtube.com'].includes(url.hostname)
        && url.pathname === '/embed/' + id && url.searchParams.get('enablejsapi') === '1'
        && url.searchParams.get('origin') === window.location.origin;
    } catch {
      return false;
    }
  }

  function invoke(callback, ...args) {
    try { callback?.(...args); } catch {}
  }

  function matchesVideo(player, id) {
    try {
      const url = new URL(player.getVideoUrl());
      if (!['https:', 'http:'].includes(url.protocol)) return false;
      if (url.hostname === 'youtu.be') return url.pathname === '/' + id;
      if (!['youtube.com', 'www.youtube.com', 'm.youtube.com', 'www.youtube-nocookie.com'].includes(url.hostname)) return false;
      return url.pathname === '/watch' ? url.searchParams.get('v') === id
        : ['/embed/', '/shorts/', '/live/'].some(prefix => url.pathname === prefix + id);
    } catch {
      return false;
    }
  }

  function attach({iframe, id, title, publisher, onStatus} = {}) {
    if (!canTrack(iframe, id)) return noop;
    if (sessions.has(iframe)) return sessions.get(iframe).cleanup;
    let prior;
    try { prior = window.GocTinHistory?.get('video', id); } catch {}
    const finishedBefore = prior?.status === 'completed';
    let resumePoint = prior?.status === 'in_progress' && Number.isFinite(prior.progress)
      ? Math.max(0, prior.progress) : 0;
    let pendingSeek = 0, played = false, finished = false, failed = false, disposed = false;
    let api, player, timer, readyEvent, lastWrite = '';
    const observers = new Set();
    const current = () => !disposed && !failed && iframe.isConnected;
    const stop = () => { clearInterval(timer); timer = undefined; };
    function emit(name, event) {
      for (const observer of observers) invoke(observer[name], event, api);
    }

    function sample(ended = false) {
      if (!current() || !played || !player || !matchesVideo(player, id) || ((finishedBefore || finished) && !ended)) return;
      try {
        const length = player.getDuration();
        const position = player.getCurrentTime();
        if (!Number.isFinite(length) || length <= 0 || !Number.isFinite(position)) return;
        if (resumePoint) {
          // A queued or partially initialized player may temporarily report 0.
          // Don't overwrite the old resume point while resuming.
          if (ended) return;
          const target = resumePoint;
          resumePoint = 0;
          if (target < length && position < target - 1) {
            pendingSeek = target;
            player.seekTo(target, true);
            return;
          }
        }
        if (pendingSeek) {
          if (position < pendingSeek - 1) return;
          pendingSeek = 0;
        }
        const duration = Math.max(1, Math.ceil(length));
        const progress = ended ? duration : Math.floor(Math.min(length, position));
        if (progress <= 0) return;
        const status = ended ? 'completed' : 'in_progress';
        const record = status + ':' + progress + ':' + duration;
        if (record === lastWrite) return;
        const history = window.GocTinHistory;
        if (typeof history?.save !== 'function') return;
        const saved = history.save({kind: 'video', id, title: title || 'Video YouTube',
          publisher: publisher || 'YouTube', url: 'https://www.youtube.com/watch?v=' + id,
          progress, duration, status});
        if (saved) lastWrite = record;
      } catch {}
    }

    function stateChanged(event) {
      if (!current() || event.target !== player) return;
      const states = api.PlayerState;
      const matchingVideo = matchesVideo(player, id);
      if (event.data === states.PLAYING) {
        played = true;
        invoke(onStatus, '');
        if (timer === undefined) timer = setInterval(() => {
          if (iframe.isConnected) sample();
          else cleanup();
        }, POLL_MS);
        sample();
      } else {
        stop();
        if (event.data === states.ENDED && matchingVideo) { sample(true); finished = true; }
        else if (event.data === states.PAUSED || event.data === states.BUFFERING) sample();
      }
      if (matchingVideo) emit('onStateChange', event);
    }

    function show() {
      if (!current() || !player) return;
      try {
        const state = player.getPlayerState();
        if (state === api.PlayerState.PLAYING) stateChanged({target: player, data: state});
      } catch {}
    }
    function hide() { sample(); stop(); }
    function cleanup() {
      if (disposed) return;
      sample();
      disposed = true;
      stop();
      observers.clear();
      sessions.delete(iframe);
      window.removeEventListener('pagehide', hide);
      window.removeEventListener('pageshow', show);
      try { player?.destroy(); } catch {}
    }
    sessions.set(iframe, {
      cleanup,
      observe(observer) {
        observers.add(observer);
        if (readyEvent) invoke(observer.onReady, readyEvent, api);
        return () => observers.delete(observer);
      }
    });
    window.addEventListener('pagehide', hide);
    window.addEventListener('pageshow', show);
    youtubeApi().then(yt => {
      if (!current()) return;
      api = yt;
      try {
        player = new yt.Player(iframe, {events: {
          onReady(event) {
            if (!current()) return;
            player ??= event.target;
            if (event.target !== player) return;
            readyEvent = event;
            emit('onReady', event);
            show();
          },
          onStateChange: stateChanged,
          onError(event) {
            if (!current() || event.target !== player) return;
            failed = true;
            stop();
            invoke(onStatus, 'YouTube không phát được video nhúng. Bạn có thể mở video gốc trên YouTube.');
            emit('onError', event);
          },
          onAutoplayBlocked(event) {
            if (!current() || event.target !== player) return;
            invoke(onStatus, 'Trình duyệt chặn tự phát. Hãy bấm Phát trên video.');
            emit('onAutoplayBlocked', event);
          }
        }});
      } catch {
        invoke(onStatus, 'Chưa lấy được tiến độ từ trình phát YouTube.');
      }
    }, () => {
      if (current()) invoke(onStatus, 'Chưa kết nối được chức năng lưu tiến độ YouTube.');
    });
    return cleanup;
  }

  function observe(iframe, observer) {
    return observer ? sessions.get(iframe)?.observe(observer) ?? noop : noop;
  }

  window.GocTinVideoHistory = Object.freeze({attach, observe, matchesVideo});
})();
