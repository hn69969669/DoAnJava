(() => {
  const $ = selector => document.querySelector(selector);
  const shell = $('.site-header');
  const storage = shell?.dataset.libraryStorage || 'goctin.';
  const demo = shell?.dataset.appMode === 'demo';
  const viewer = $('#viewer');
  const content = $('#viewer-content');
  const fonts = {
    'Hệ thống': '"Segoe UI", system-ui, sans-serif',
    Arial: 'Arial, sans-serif',
    Tahoma: 'Tahoma, sans-serif',
    'Times New Roman': '"Times New Roman", serif'
  };
  const sizes = [14, 16, 18, 20, 22];
  const bookmark = storage + 'return';
  document.addEventListener('submit', event => {
    const form = event.target;
    if (!form.action.includes('/items/') || !form.action.endsWith('/state')) return;
    const card = form.closest('[data-item-id]');
    if (!card) return;
    try {
      sessionStorage.setItem(bookmark, JSON.stringify({id:card.dataset.itemId, field:form.elements.field.value,
        top:card.getBoundingClientRect().top, path:location.pathname}));
    } catch {}
  });
  try {
    const saved = JSON.parse(sessionStorage.getItem(bookmark));
    sessionStorage.removeItem(bookmark);
    if (saved?.path === location.pathname) {
      const cards = [...document.querySelectorAll('[data-item-id]')];
      const card = cards.find(c => c.dataset.itemId === saved.id) || cards.at(-1);
      const form = [...(card?.querySelectorAll('form') || [])].find(f => f.elements.field?.value === saved.field);
      if (card) requestAnimationFrame(() => {
        form?.querySelector('button')?.focus({preventScroll:true});
        window.scrollBy(0, card.getBoundingClientRect().top - saved.top);
      });
    }
  } catch {}
  function preference(key, value) {
    try {
      if (value === undefined) return localStorage.getItem(storage + key);
      localStorage.setItem(storage + key, value);
    } catch { /* Vẫn áp dụng cho trang hiện tại nếu trình duyệt chặn lưu. */ }
  }
  let font = preference('font');
  if (!Object.hasOwn(fonts, font)) font = 'Hệ thống';
  let size = Number(preference('size'));
  if (!sizes.includes(size)) size = 16;
  function applyType() {
    document.documentElement.style.setProperty('--display', fonts[font]);
    document.documentElement.style.fontSize = size + 'px';
  }
  applyType();

  const guide = $('#home-setup');
  if (guide) {
    const toggle = $('#open-setup');
    const key = 'setup.v1';
    function showGuide(open) {
      guide.hidden = !open;
      toggle.setAttribute('aria-expanded', String(open));
      if (open) preference(key, 'seen');
    }
    toggle.hidden = false;
    toggle.onclick = () => {
      showGuide(guide.hidden);
      if (!guide.hidden) $('#setup-title').focus();
    };
    $('#close-setup').onclick = () => {
      showGuide(false);
      toggle.focus();
    };
    showGuide(guide.dataset.first === 'true' && !preference(key));
  }
  const channels = $('#manage-channels');
  if (channels) {
    const revealChannels = () => {
      if (!['#manage-channels', '#youtube-credentials', '#youtube-key-setup'].includes(location.hash)) return;
      channels.open = true;
      $(location.hash)?.scrollIntoView();
    };
    revealChannels();
    window.addEventListener('hashchange', revealChannels);
  }

  const videoLibrary = $('#video-library');
  if (videoLibrary && !location.hash && new URLSearchParams(location.search).has('page')) {
    const revisit = performance.getEntriesByType('navigation')[0]?.type === 'back_forward';
    if (!revisit) videoLibrary.focus();
  }

  function element(tag, text, className = '') {
    const node = document.createElement(tag);
    node.textContent = text;
    node.className = className;
    return node;
  }
  let disposeView = () => {};
  function resetView() {
    viewer.dispatchEvent(new Event('goctin:viewer-dispose'));
    const dispose = disposeView;
    disposeView = () => {};
    dispose();
    content.replaceChildren();
  }
  function open(title) {
    resetView();
    $('#viewer-title').textContent = title;
    if (!viewer.open) viewer.showModal();
    viewer.scrollTop = 0;
  }
  $('.viewer-bar button').onclick = () => viewer.close();
  viewer.addEventListener('close', () => {
    if (!viewer.open) resetView();
  });
  function options(select, labels) {
    for (const label of labels) select.add(new Option(label, label));
  }
  $('#type-settings').onclick = () => {
    open('Tùy chỉnh chữ');
    const family = element('select', '');
    const scale = element('select', '');
    options(family, Object.keys(fonts));
    options(scale, sizes);
    family.value = font;
    scale.value = size;
    const reset = element('button', 'Khôi phục mặc định', 'button--light');
    const fields = element('div', '', 'type-fields');
    for (const [label, control] of [['Phông chữ', family], ['Cỡ chữ (px)', scale]]) {
      const field = element('label', label, 'field');
      field.append(control);
      fields.append(field);
    }
    content.append(fields, element('p', 'Góc Tin • Đọc báo và xem video theo sở thích của bạn.'), reset);
    family.onchange = scale.onchange = () => {
      font = family.value;
      size = Number(scale.value);
      applyType();
      preference('font', font);
      preference('size', size);
    };
    reset.onclick = () => {
      family.value = 'Hệ thống';
      scale.value = 16;
      family.onchange();
    };
  };

  if ($('#source')) $('#source').onchange = event => event.target.form.requestSubmit();
  for (const cover of document.querySelectorAll('.cover img')) {
    const hide = () => cover.parentElement.hidden = true;
    cover.onerror = hide;
    if (cover.complete && !cover.naturalWidth) hide();
  }
  const start = $('.welcome form');
  if (start) start.onsubmit = () => {
    start.querySelector('button').disabled = true;
    start.querySelector('button').textContent = 'Đang tải tin…';
  };
  const modes = document.querySelectorAll('[data-mode]');
  if (modes.length) {
    function choose(mode) {
      $('.reader-layout').dataset.layout = mode;
      document.dispatchEvent(new Event('layoutchange'));
      modes.forEach(button => button.setAttribute('aria-pressed', button.dataset.mode === mode));
    }
    const saved = new URLSearchParams(location.search).get('q') ? 'both' : preference('mode');
    choose(['read', 'watch'].includes(saved) ? saved : 'both');
    for (const button of modes) button.onclick = () => {
      choose(button.dataset.mode);
      preference('mode', button.dataset.mode);
    };
  }

  const topics = {
    'Lập trình': ['Java', 'JavaScript', 'Python', 'RSS', 'mã nguồn mở'],
    'Trí tuệ nhân tạo': ['AI', 'trí tuệ nhân tạo', 'ChatGPT', 'Gemini', 'robot'],
    'Thiết bị': ['điện thoại', 'iPhone', 'Android', 'laptop', 'chip'],
    'An toàn số': ['bảo mật', 'lừa đảo', 'dữ liệu cá nhân', 'mật khẩu'],
    'Khoa học': ['vũ trụ', 'môi trường', 'năng lượng', 'nghiên cứu'],
    'Học tập': ['sinh viên', 'học bổng', 'tuyển sinh', 'khóa học'],
    'Trò chơi': ['game', 'PUBG', 'Liên Quân', 'eSports'],
    'Thể thao': ['thể thao', 'bóng đá', 'bóng chuyền', 'cầu lông'],
    'Kinh tế': ['kinh tế', 'giá vàng', 'thị trường', 'chứng khoán'],
    'Mua sắm': ['khuyến mãi', 'giảm giá', 'quảng cáo', 'ưu đãi']
  };
  const topicNames = Object.keys(topics);
  const interestsKey = 'interests.' + (demo ? 'demo' : 'normal');
  if ($('#filter-saved')) preference(interestsKey, 'done');
  const setup = $('#interest-setup');
  if (setup) {
    const reopen = $('#open-interest');
    const review = $('#interest-review');
    const search = $('#interest-search');
    const selected = new Set();
    function showSetup(visible) {
      setup.hidden = !visible;
      reopen.hidden = visible;
    }
    function updateInterests() {
      const picks = [...selected];
      const words = picks.flatMap(index => topics[topicNames[index]]);
      const examples = words.length ? words : ['Java', 'trí tuệ nhân tạo', 'bóng đá'];
      const remaining = Math.max(0, examples.length - 8);
      $('#interest-terms').textContent = (words.length ? 'Từ khóa gợi ý: ' : 'Ví dụ: ') +
        examples.slice(0, 8).join(', ') + (remaining ? ' và ' + remaining + ' từ khóa khác.' : '.');
      // Carry only predefined topic indices to the editable draft, never saved terms.
      review.hash = picks.length ? 'goi-y=' + picks.join(',') : 'edit-filters-heading';
      review.textContent = words.length ? 'Xem lại ' + words.length + ' từ khóa' : 'Tự chọn từ khóa';
      if (search) {
        search.replaceChildren();
        for (const word of examples.slice(0, 3)) {
          const link = element('a', word);
          link.href = search.dataset.home + '?q=' + encodeURIComponent(word);
          search.append(link);
        }
      }
    }
    topicNames.forEach((name, index) => {
      const chip = element('button', name, 'button--ghost button--small');
      chip.type = 'button';
      chip.setAttribute('aria-pressed', 'false');
      chip.onclick = () => {
        if (!selected.delete(index)) selected.add(index);
        chip.setAttribute('aria-pressed', selected.has(index));
        updateInterests();
      };
      $('#interest-topics').append(chip);
    });
    $('#interest-skip').onclick = () => {
      preference(interestsKey, 'done');
      showSetup(false);
      reopen.focus({ preventScroll: true });
    };
    reopen.onclick = () => {
      showSetup(true);
      $('#interest-heading').focus();
    };
    updateInterests();
    showSetup(preference(interestsKey) !== 'done');
    window.addEventListener('pageshow', event => {
      if (event.persisted && preference(interestsKey) === 'done') showSetup(false);
    });
  }
  const builder = $('#session-builder');
  if (builder) {
    const preview = $('#session-preview');
    preview?.focus();
    builder.addEventListener('input', () => { if (preview) preview.hidden = true; });
    for (const button of builder.querySelectorAll('[data-size]')) {
      button.onclick = () => {
        $('#size').value = button.dataset.size;
        $('#size').dispatchEvent(new Event('input', {bubbles:true}));
      };
    }
  }
  if ($('#suggestions')) {
    const topic = $('#topic');
    const target = $('#destination');
    const chips = $('#keywords');
    const fields = [$('#include'), $('#exclude')];
    const scopes = [...document.querySelectorAll('#filter-scope input')];
    const draft = $('#filter-draft-status');
    const initialHint = draft?.textContent || '';
    const normalize = s => s.trim().toLowerCase().normalize('NFC');
    options(topic, topicNames);
    $('#suggestions').hidden = false;
    function highlight() {
      const terms = $('#' + target.value).value.split('\n').map(normalize);
      for (const chip of chips.children) chip.setAttribute('aria-pressed', terms.includes(normalize(chip.textContent)));
    }
    function edit() {
      highlight();
      const text = fields.some(field => field.value !== field.defaultValue) ||
        scopes.some(scope => scope.checked !== scope.defaultChecked)
        ? 'Có thay đổi chưa lưu. Bấm Lưu và xem thử để áp dụng.' : initialHint;
      if (draft && draft.textContent !== text) draft.textContent = text;
    }
    function render() {
      chips.replaceChildren();
      for (const word of topics[topic.value]) {
        const chip = element('button', word, 'button--ghost button--small');
        chip.type = 'button';
        chip.onclick = () => {
          const input = $('#' + target.value);
          const lines = input.value.split('\n');
          if (chip.getAttribute('aria-pressed') === 'true') {
            input.value = lines.filter(line => normalize(line) !== normalize(word)).join('\n');
          } else {
            input.value = input.value.replace(/\n*$/, '') + (input.value.trim() ? '\n' : '') + word;
          }
          input.dispatchEvent(new Event('input', {bubbles:true}));
        };
        chips.append(chip);
      }
      highlight();
    }
    topic.onchange = render;
    target.onchange = highlight;
    for (const field of fields) field.oninput = edit;
    for (const scope of scopes) scope.onchange = edit;
    const prefix = '#goi-y=';
    if (draft && location.hash.startsWith(prefix) && $('.filter-form').dataset.unsavedDraft !== 'true') {
      const picked = [...new Set(location.hash.slice(prefix.length).split(','))]
        .filter(key => /^\d{1,2}$/.test(key) && topicNames[key])
        .map(key => topicNames[key]);
      if (picked.length) {
        topic.value = picked[0];
        const alreadyUsed = new Set(fields.flatMap(field => field.value.split('\n').map(normalize)));
        const extra = picked.flatMap(name => topics[name]).filter(word => !alreadyUsed.has(normalize(word)));
        if (extra.length) {
          fields[0].value = [fields[0].value.trimEnd(), ...extra].filter(Boolean).join('\n');
          draft.textContent = 'Đã thêm ' + extra.length + ' từ khóa vào bản nháp Muốn xem. Chọn nguồn, sửa từ khóa nếu cần rồi bấm Lưu và xem thử.';
        }
        $('#edit-filters-heading').focus();
        window.history.replaceState(window.history.state, '', '#edit-filters-heading');
      }
    }
    render();
  }

  function safeOriginal(raw) {
    try {
      const url = new URL(raw);
      return ['http:', 'https:'].includes(url.protocol) && !url.username && !url.password ? url.href : '';
    } catch {
      return '';
    }
  }

  function appendOriginal(url, label) {
    if (!url) return;
    const link = element('a', label, 'original');
    link.href = url;
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    content.append(link);
    return link;
  }

  function play(id, title, card, publisher = '') {
    publisher ||= card?.querySelector('.story__publisher')?.textContent.trim() || '';
    open(publisher || 'YouTube');
    if (!demo && id && /^[\w-]{11}$/.test(id)) {
      const url = 'https://www.youtube.com/watch?v=' + id;
      window.GocTinHistory?.save({kind: 'video', id, title, publisher, url});
      const player = document.createElement('iframe');
      player.title = title;
      player.allow = 'autoplay; encrypted-media; picture-in-picture; fullscreen';
      player.referrerPolicy = 'strict-origin-when-cross-origin';
      player.src = 'https://www.youtube-nocookie.com/embed/' + id + '?autoplay=1&playsinline=1&enablejsapi=1&origin=' + encodeURIComponent(location.origin);
      content.append(player);
      appendOriginal(url, 'Mở trên YouTube ↗');
      const status = element('p', '', 'notice');
      status.setAttribute('role', 'status');
      status.hidden = true;
      content.append(status);
      const dispose = window.GocTinVideoHistory?.attach({iframe: player, id, title, publisher, url,
        onStatus(message) {
          if (!player.isConnected || !viewer.open) return;
          status.textContent = message;
          status.hidden = !message;
        }
      });
      if (typeof dispose === 'function') disposeView = dispose;
    } else {
      content.append(element('p', 'Video mô phỏng · Không phát YouTube trong bản demo.', 'notice'));
    }
    if (card) content.append(element('h2', title), element('p', card.querySelector('details p')?.textContent || ''));
  }

  document.addEventListener('playclip', event => {
    const {id, title, publisher} = event.detail;
    play(id, title, null, publisher);
  });

  const quick = $('.quick-video');
  if (quick) quick.onsubmit = event => {
    event.preventDefault();
    const error = quick.querySelector('[role=alert]');
    let url;
    try { url = new URL($('#youtube-url').value.trim()); } catch {}
    if (!url || url.protocol !== 'https:' || url.username || url.password || url.port) {
      error.textContent = 'Hãy dán liên kết HTTPS của một video YouTube.';
      return;
    }
    let id;
    if (url.hostname === 'youtu.be') id = url.pathname.slice(1);
    if (['www.youtube.com', 'youtube.com', 'm.youtube.com', 'www.youtube-nocookie.com'].includes(url.hostname)) {
      id = url.pathname === '/watch' ? url.searchParams.get('v')
        : url.pathname.match(/^\/(?:embed|shorts|live)\/([\w-]{11})\/?$/)?.[1];
    }
    if (!id || !/^[\w-]{11}$/.test(id)) {
      error.textContent = 'Hãy dán liên kết HTTPS của một video YouTube.';
      return;
    }
    error.textContent = '';
    play(id, 'Video YouTube');
  };

  function renderBlock(block) {
    if (block.kind === 'lead') return element('p', block.text, 'lead');
    if (block.kind === 'hls') {
      const video = document.createElement('video');
      const fallback = element('p', 'Trình duyệt không phát được video này. Bạn có thể xem tại liên kết bài gốc bên dưới.', 'notice');
      if (!video.canPlayType('application/vnd.apple.mpegurl')) return fallback;
      video.controls = true;
      video.preload = 'none';
      video.onerror = () => video.replaceWith(fallback);
      video.src = block.src;
      return video;
    }
    if (block.kind !== 'image') return element(block.kind === 'heading' ? 'h3' : 'p', block.text);
    const figure = element('figure', '');
    const photo = document.createElement('img');
    photo.alt = block.text;
    photo.referrerPolicy = 'no-referrer';
    photo.decoding = 'async';
    const unavailable = () => photo.replaceWith(element('small', 'Ảnh không tải được. ' + block.text, 'muted'));
    figure.append(photo);
    if (block.src) {
      photo.onerror = unavailable;
      photo.src = block.src;
    } else unavailable();
    if (block.caption) figure.append(element('figcaption', block.caption));
    return figure;
  }

  function trackArticle(entry, body, finish, signal) {
    const store = window.GocTinHistory;
    if (!store) return () => {};
    let saved = store.get('article', entry.id);
    if (saved?.status === 'completed') {
      finish.textContent = 'Đã đọc xong · Lịch sử';
      finish.disabled = true;
      return () => {};
    }
    finish.disabled = false;
    let timer, observer, pending;
    let lastScroll = viewer.scrollTop;
    let lastIntent = -Infinity;
    let complete = false;
    const endPosition = () => {
      const viewportTop = viewer.getBoundingClientRect().top + viewer.clientTop;
      return Math.max(0, Math.min(viewer.scrollHeight - viewer.clientHeight,
        viewer.scrollTop + body.getBoundingClientRect().bottom - viewportTop - viewer.clientHeight));
    };
    function flush() {
      clearTimeout(timer);
      if (!pending) return;
      const update = pending;
      pending = null;
      saved = store.save({...entry, ...update}) || saved;
      if (update.status === 'completed' && saved?.status === 'completed') {
        complete = true;
        finish.disabled = true;
        finish.textContent = 'Đã đọc xong · Lịch sử';
      } else if (update.status === 'completed') {
        finish.textContent = 'Không lưu được · Thử lại';
      }
    }
    function stopRestoring() {
      observer?.disconnect();
      observer = null;
    }
    function intent(event) {
      if (!event.isTrusted) return;
      if (event.type === 'keydown' && !['ArrowUp', 'ArrowDown', 'PageUp', 'PageDown', 'Home', 'End', ' '].includes(event.key)) return;
      if (event.type === 'keydown' && event.key === ' ' && event.target.closest('button, a, input, select, textarea')) return;
      if (event.type === 'pointerdown' && event.target !== viewer) return;
      stopRestoring();
      lastIntent = performance.now();
    }
    for (const event of ['wheel', 'touchmove', 'keydown', 'pointerdown']) {
      viewer.addEventListener(event, intent, {passive: true, signal});
    }
    if (saved?.status === 'in_progress' && saved.progress > 0 && saved.progress < 1) {
      const progress = saved.progress;
      const restore = () => {
        viewer.scrollTop = Math.round(endPosition() * progress);
        lastScroll = viewer.scrollTop;
      };
      restore();
      // Images can change the reading position after the article response arrives.
      if (typeof ResizeObserver === 'function') {
        observer = new ResizeObserver(restore);
        observer.observe(body);
        observer.observe(viewer);
      }
    }
    viewer.addEventListener('scroll', () => {
      const top = viewer.scrollTop;
      const previous = lastScroll;
      lastScroll = top;
      if (complete || top === previous || performance.now() - lastIntent > 1500) return;
      const end = endPosition();
      if (end < 8) return; // A short article that already fits needs an explicit completion.
      const atEnd = top > previous && top >= end - 2;
      pending = atEnd
        ? {progress: 1, status: 'completed'}
        : {progress: Math.min(0.999, Math.round(1000 * Math.max(0, top / end)) / 1000), status: 'in_progress'};
      if (atEnd) flush();
      else {
        clearTimeout(timer);
        timer = setTimeout(flush, 300);
      }
    }, {passive: true, signal});
    finish.addEventListener('click', () => {
      pending = {progress: 1, status: 'completed'};
      flush();
    }, {signal});
    window.addEventListener('pagehide', flush, {signal});
    return () => {
      stopRestoring();
      flush();
    };
  }

  async function readArticle(entry, card = null) {
    open(entry.publisher || 'Đọc bài');
    const store = window.GocTinHistory;
    if (card) store?.save(entry);
    const request = new AbortController();
    let stopTracking = () => {};
    disposeView = () => {
      request.abort();
      stopTracking();
    };
    const body = element('div', 'Đang tải nội dung…', 'article-body');
    body.setAttribute('aria-live', 'polite');
    let excerpt = card?.querySelector('.story__excerpt')?.textContent.trim() || '';
    let language = card?.dataset.articleLanguage;
    const heading = element('h2', entry.title);
    const lead = element('p', excerpt, 'lead');
    const voiceSlot = element('div', '');
    voiceSlot.hidden = true;
    let spoken = '';
    function enableVietnameseVoice(text) {
      spoken = text;
      if (!voiceSlot.hidden || !spoken || !window.GocTinArticleLanguages) return;
      voiceSlot.hidden = false;
      window.GocTinArticleLanguages.mountVietnamese(voiceSlot, () => spoken, request.signal);
    }
    content.append(heading, lead, voiceSlot, body);
    lead.hidden = !excerpt;
    const actions = element('div', '', 'actions');
    if (card) {
      for (const form of card.querySelectorAll('.story__actions form')) actions.append(form.cloneNode(true));
      const next = card.nextElementSibling?.querySelector('.headline[data-read]');
      if (next) {
        const more = element('button', 'Bài tiếp theo →');
        more.onclick = () => next.click();
        actions.append(more);
      }
    }
    content.append(actions);
    let original = appendOriginal(entry.url, 'Bài gốc ↗');
    const active = () => viewer.open && !request.signal.aborted && content.contains(body);
    const articleBase = viewer.dataset.articleBase || '/items';
    function fallback(text) {
      body.append(element('p', text, 'notice'));
      const retry = element('button', 'Thử lại', 'button--light');
      retry.onclick = () => readArticle(entry, card);
      body.append(retry);
    }
    try {
      // Session and history views may not have the language or current title embedded in the page.
      if (language !== 'en' && language !== 'vi') {
        let metadataResponse;
        try {
          metadataResponse = await fetch(articleBase + '/' + entry.id + '/reader-text', {signal: request.signal});
          const metadata = metadataResponse.ok ? await metadataResponse.json() : null;
          if (!active()) return;
          if (metadata?.language === 'en' || metadata?.language === 'vi') {
            language = metadata.language;
            excerpt = metadata.excerpt?.trim() || excerpt;
            entry = {...entry, title: metadata.title?.trim() || entry.title, publisher: metadata.publisher || entry.publisher};
            const url = !demo && safeOriginal(metadata.originalUrl);
            if (url) {
              entry.url = url;
              if (original) original.href = url;
              else original = appendOriginal(url, 'Bài gốc ↗');
            }
            heading.textContent = entry.title;
            lead.textContent = excerpt;
            lead.hidden = !excerpt;
          }
        } catch (err) {
          if (err.name === 'AbortError' || !active()) return;
          // The legacy body request can still work when optional reader metadata fails.
        }
        if (metadataResponse?.status === 404) {
          body.replaceChildren();
          fallback('Bài không còn khả dụng trong thư viện. Tiến độ trước đó được giữ nguyên.');
          return;
        }
      }
      if (language === 'en') {
        body.removeAttribute('aria-live');
        heading.lang = lead.lang = 'en';
        if (window.GocTinArticleLanguages) {
          window.GocTinArticleLanguages.mountEnglish({host: body, title: entry.title, excerpt, id: entry.id,
            viewer, signal: request.signal});
          heading.remove();
          lead.remove();
        } else {
          body.textContent = 'Đây là trích đoạn RSS. Mở bài gốc để đọc đầy đủ.';
        }
        if (!card) store?.save(entry);
        return;
      }
      if (language === 'vi') enableVietnameseVoice([entry.title, excerpt].filter(Boolean).join('. '));
      const response = await fetch(articleBase + '/' + entry.id + '/body', {signal: request.signal});
      const blocks = response.ok ? await response.json() : [];
      if (!active()) return;
      body.replaceChildren();
      if (response.status === 404) {
        fallback('Bài không còn khả dụng trong thư viện. Tiến độ trước đó được giữ nguyên.');
        return;
      }
      if (!Array.isArray(blocks) || !blocks.length) {
        fallback(excerpt ? 'Chưa tải được nội dung bài. Trên đây là trích đoạn RSS.' : 'Chưa tải được nội dung bài.');
        return;
      }
      if (blocks[0].kind === 'lead' || (excerpt && blocks[0].kind === 'p' && blocks[0].text?.startsWith(excerpt))) lead.remove();
      body.replaceChildren(...blocks.map(renderBlock));
      enableVietnameseVoice([entry.title, lead.isConnected ? excerpt : '', ...blocks
        .filter(block => ['p', 'lead', 'heading'].includes(block.kind)).map(block => block.text)]
        .filter(Boolean).join('. '));
      if (!card) store?.save(entry);
      if (!blocks.some(block => block.kind === 'p' && block.text?.trim())) {
        fallback('Chỉ tải được một phần nội dung. Tiến độ trước đó được giữ nguyên.');
      } else if (store?.available?.() !== false && store) {
        const finish = element('button', 'Đánh dấu đọc xong · Lịch sử', 'button--light');
        finish.type = 'button';
        finish.title = 'Chỉ cập nhật tiến độ trong Lịch sử, không thay đổi trạng thái của Bản tin hay Phiên đọc.';
        actions.prepend(finish);
        stopTracking = trackArticle(entry, body, finish, request.signal);
      }
    } catch (err) {
      if (err.name === 'AbortError' || !active()) return;
      body.replaceChildren();
      fallback(excerpt ? 'Chưa tải được nội dung bài. Trên đây là trích đoạn RSS.' : 'Chưa tải được nội dung bài.');
    }
  }

  document.addEventListener('click', event => {
    const button = event.target.closest('[data-read], [data-watch]');
    const card = button?.closest('article');
    const title = card?.querySelector('h2, h3')?.textContent.trim();
    if (!title) return;
    if (button.hasAttribute('data-watch')) return play(card.dataset.player, title, card);
    const id = card.dataset.itemId || card.dataset.currentId;
    if (!id || !/^[1-9]\d{0,18}$/.test(id)) return;
    readArticle({
      kind: 'article', id, title,
      publisher: card.querySelector('.story__publisher')?.textContent.trim() || '',
      url: safeOriginal(card.querySelector('.original')?.getAttribute('href'))
    }, card);
  });
  document.addEventListener('goctin:resume', event => {
    const entry = event.detail?.entry || event.detail;
    if (!entry) return;
    const id = String(entry.id ?? '');
    if (entry.kind === 'article' && /^[1-9]\d{0,18}$/.test(id)) {
      readArticle({kind: 'article', id, title: entry.title || 'Bài viết', publisher: entry.publisher || '',
        url: safeOriginal(entry.url)});
    } else if (entry.kind === 'video' && /^[\w-]{11}$/.test(id)) {
      play(id, entry.title || 'Video YouTube', null, entry.publisher);
    }
  });
})();
