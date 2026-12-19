(() => {
  'use strict';
  const ORIGINAL = 'en';
  const VIETNAMESE = 'vi';
  const BILINGUAL = 'both';
  const MAX_SPOKEN = 12000;
  const CHUNK = 190;

  function element(tag, text = '', className = '') {
    const child = document.createElement(tag);
    child.className = className;
    child.textContent = text;
    return child;
  }

  function button(label, action) {
    const control = element('button', label, 'button--small button--ghost');
    control.type = 'button';
    control.onclick = action;
    return control;
  }

  function speechChunks(value) {
    const chars = Array.from(value.replace(/\s+/gu, ' ').trim());
    const truncated = chars.length > MAX_SPOKEN;
    const chunks = [];
    const limit = Math.min(chars.length, MAX_SPOKEN);
    for (let offset = 0; offset < limit;) {
      let end = Math.min(limit, offset + CHUNK);
      if (end < limit) {
        const head = chars.slice(offset, end);
        const boundary = head.lastIndexOf(' ');
        if (boundary >= Math.floor(CHUNK / 2)) end = offset + boundary;
      }
      chunks.push(chars.slice(offset, end).join('').trim());
      offset = end;
    }
    return {chunks: chunks.filter(Boolean), truncated};
  }

  function attachSpeech(host, choices, signal) {
    const status = element('p', '', 'article-languages__status');
    status.setAttribute('role', 'status');
    status.hidden = true;
    const ui = element('div', '', 'article-languages__speech');
    const controls = element('div', '', 'actions article-languages__controls');
    const synth = window.speechSynthesis;
    const Utterance = window.SpeechSynthesisUtterance;
    const available = typeof synth?.speak === 'function' && typeof synth.getVoices === 'function' &&
      typeof synth.cancel === 'function' && typeof Utterance === 'function';
    let current = null;
    let epoch = 0;
    function announce(message) {
      status.textContent = message;
      status.hidden = !message;
    }
    function stop(announceStop = false) {
      const wasPlaying = !!current;
      current = null; // Discard late onend/onerror from a cancelled or replaced utterance.
      epoch++;
      stopButton.disabled = true;
      if (wasPlaying) synth.cancel();
      announce(announceStop && wasPlaying ? 'Đã dừng đọc.' : '');
    }
    const stopButton = button('Dừng đọc', () => stop(true));
    stopButton.disabled = true;
    function voiceFor(lang) {
      const voices = synth.getVoices().filter(voice => voice.lang.toLowerCase().split(/[-_]/u)[0] === lang);
      return voices.find(voice => voice.localService) ?? voices[0];
    }
    function speak(lang, text) {
      if (!available || !text?.trim() || signal.aborted) return;
      stop();
      const voice = voiceFor(lang);
      if (!voice) {
        announce('Không tìm thấy giọng ' + (lang === VIETNAMESE ? 'tiếng Việt' : 'tiếng Anh') +
          ' trên trình duyệt này. Hãy thử bật giọng phù hợp trong cài đặt thiết bị hoặc đổi trình duyệt.');
        return;
      }
      const {chunks, truncated} = speechChunks(text);
      let index = 0;
      const marker = ++epoch;
      const next = () => {
        if (marker !== epoch || signal.aborted) return;
        if (index >= chunks.length) {
          current = null;
          stopButton.disabled = true;
          announce(truncated ? 'Đã đọc 12.000 ký tự đầu.' : 'Đã đọc xong.');
          return;
        }
        try {
          const utterance = new Utterance(chunks[index++]);
          current = utterance;
          utterance.lang = voice.lang;
          utterance.voice = voice;
          utterance.onend = next;
          utterance.onerror = () => {
            if (marker !== epoch || signal.aborted) return;
            stop();
            announce('Không phát được giọng đọc. Bạn có thể thử lại.');
          };
          synth.speak(utterance);
        } catch {
          stop();
          announce('Không phát được giọng đọc. Bạn có thể thử lại.');
        }
      };
      announce('Đang đọc ' + (lang === VIETNAMESE ? 'tiếng Việt' : 'tiếng Anh') + '…');
      stopButton.disabled = false;
      next();
    }
    const playButtons = new Map();
    for (const {label, lang, getText} of choices) {
      const play = button(label, () => speak(lang, getText()));
      playButtons.set(lang, play);
      controls.append(play);
    }
    controls.append(stopButton);
    ui.append(controls,
      element('p', available ? 'Giọng đọc do thiết bị hoặc trình duyệt cung cấp; một số giọng xử lý trực tuyến.'
        : 'Trình duyệt này không hỗ trợ giọng đọc.', 'muted'), status);
    host.append(ui);
    const refresh = () => {
      for (const {lang, getText} of choices) playButtons.get(lang).disabled = !available || !getText()?.trim();
    };
    refresh();
    signal.addEventListener('abort', () => stop(), {once: true});
    window.addEventListener('pagehide', () => stop(), {signal});
    return {refresh, stop};
  }

  function mountEnglish({host, title, excerpt, id, viewer, signal}) {
    const wrap = element('section', '', 'article-languages');
    wrap.setAttribute('aria-label', 'Đọc tin tiếng Anh');
    const controls = element('div', '', 'actions article-languages__controls');
    controls.setAttribute('role', 'group');
    controls.setAttribute('aria-label', 'Ngôn ngữ hiển thị');
    const status = element('p', '', 'article-languages__status notice');
    status.setAttribute('role', 'status');
    status.hidden = true;
    const columns = element('div', '', 'article-languages__columns');
    const enPanel = element('section', '', 'article-languages__version');
    const viPanel = element('section', '', 'article-languages__version');
    enPanel.lang = 'en';
    viPanel.lang = 'vi';
    enPanel.append(element('p', 'English', 'article-languages__label'), element('h2', title));
    if (excerpt) enPanel.append(element('p', excerpt, 'lead'));
    const modes = new Map();
    let chosen = ORIGINAL;
    let translation = null;
    let pending = null;
    let generation = 0;

    function displayMessage(text, provideHelp = false) {
      status.textContent = text;
      if (provideHelp && viewer.dataset.articleHelp) {
        const help = element('a', 'Xem hướng dẫn bật dịch');
        help.href = viewer.dataset.articleHelp + '#doc-bao-tieng-anh';
        status.append(document.createTextNode(' '), help);
      }
      status.hidden = !text;
    }
    function paint(next) {
      chosen = next;
      const viReady = translation !== null;
      const current = viReady ? chosen : ORIGINAL;
      enPanel.hidden = current === VIETNAMESE;
      viPanel.hidden = current === ORIGINAL;
      columns.dataset.layout = current;
      for (const [key, control] of modes) control.setAttribute('aria-pressed', String(key === current));
      speaker.refresh();
    }
    async function choose(next) {
      if (signal.aborted) return;
      speaker.stop();
      paint(next);
      if (next === ORIGINAL) {
        generation++;
        pending?.abort();
        pending = null;
        displayMessage('');
        return;
      }
      if (translation) {
        displayMessage('');
        return;
      }
      if (pending) return;
      const {translationBase, csrfHeader, csrfToken} = viewer.dataset;
      if (!translationBase || !csrfHeader || !csrfToken) {
        displayMessage('Chưa thể gửi yêu cầu dịch an toàn. Hãy tải lại trang rồi thử lại.');
        return;
      }
      const current = new AbortController();
      pending = current;
      const marker = ++generation;
      displayMessage('Đang dịch tiêu đề và tóm tắt RSS… Bản gốc vẫn có thể đọc.');
      try {
        const response = await fetch(translationBase + '/' + encodeURIComponent(id) + '/translation', {
          method: 'POST',
          credentials: 'same-origin',
          headers: {'Accept': 'application/json', [csrfHeader]: csrfToken},
          signal: current.signal
        });
        const result = await response.json().catch(() => null);
        if (marker !== generation || signal.aborted) return;
        if (!response.ok || typeof result?.title !== 'string' || !result.title.trim()) {
          const message = [429, 503].includes(response.status) && typeof result?.message === 'string' && result.message.trim()
            ? result.message.trim().slice(0, 260)
            : response.status === 403 ? 'Phiên làm việc đã hết hạn. Hãy tải lại trang rồi thử dịch.'
              : 'Chưa thể dịch lúc này. Bạn vẫn có thể đọc bản gốc.';
          displayMessage(message, response.status === 503);
          return;
        }
        translation = {title: result.title.trim(), summary: typeof result.summary === 'string' ? result.summary.trim() : ''};
        viPanel.replaceChildren(element('p', 'Tiếng Việt · Bản dịch máy', 'article-languages__label'),
          element('h2', translation.title));
        if (translation.summary) viPanel.append(element('p', translation.summary, 'lead'));
        paint(chosen);
        displayMessage('Đã tải bản dịch máy.');
      } catch {
        if (marker === generation && !signal.aborted) displayMessage('Mất kết nối khi dịch. Bạn vẫn có thể đọc bản gốc.');
      } finally {
        if (marker === generation) pending = null;
      }
    }
    for (const [mode, label] of [[ORIGINAL, 'Tiếng Anh'], [VIETNAMESE, 'Tiếng Việt'], [BILINGUAL, 'Song ngữ']]) {
      const control = button(label, () => choose(mode));
      modes.set(mode, control);
      controls.append(control);
    }
    wrap.append(controls,
      element('p', 'Chỉ gồm tiêu đề và tóm tắt RSS. Mở bài gốc để đọc đầy đủ. Khi bạn chọn dịch, phần chữ này được gửi đến dịch vụ dịch đã cấu hình.', 'muted'),
      status);
    const speaker = attachSpeech(wrap, [
      {lang: ORIGINAL, label: 'Nghe tiếng Anh', getText: () => [title, excerpt].filter(Boolean).join('. ')},
      {lang: VIETNAMESE, label: 'Nghe tiếng Việt', getText: () => translation
        ? [translation.title, translation.summary].filter(Boolean).join('. ') : ''}
    ], signal);
    columns.append(enPanel, viPanel);
    wrap.append(columns);
    host.replaceChildren(wrap);
    signal.addEventListener('abort', () => {
      generation++;
      pending?.abort();
      pending = null;
    }, {once: true});
    paint(ORIGINAL);
  }

  function mountVietnamese(host, getText, signal) {
    attachSpeech(host, [{lang: VIETNAMESE, label: 'Nghe tiếng Việt', getText}], signal);
  }

  window.GocTinArticleLanguages = Object.freeze({mountEnglish, mountVietnamese});
})();
