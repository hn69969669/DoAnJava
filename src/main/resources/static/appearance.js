(() => {
  const root = document.documentElement;
  const header = document.currentScript?.closest('.site-header') || document.querySelector('.site-header');
  const library = header?.dataset.libraryStorage || 'goctin.';
  const mode = (header?.dataset.appearanceMode || header?.dataset.appMode) === 'demo' ? 'demo' : 'normal';
  const key = library + 'appearance.' + mode;
  const presets = [
    ['system', 'Theo hệ thống', 'Tự theo chế độ sáng hoặc tối của thiết bị.'],
    ['light', 'Sáng', 'Nền trắng xanh, dễ đọc vào ban ngày.'],
    ['dark', 'Tối', 'Nền xanh đen, ít chói khi đọc ban đêm.'],
    ['paper', 'Giấy ấm', 'Nền màu kem, dịu mắt khi đọc lâu.']
  ];
  const valid = new Set(presets.map(([value]) => value));
  const colors = typeof matchMedia === 'function' ? matchMedia('(prefers-color-scheme: dark)') : null;
  const modalSupported = typeof HTMLDialogElement !== 'undefined' &&
    typeof HTMLDialogElement.prototype.showModal === 'function';
  let selected = 'system';
  let dialog;
  let status;
  let returnFocus;
  let storageUnavailable = false;
  const controls = new Map();

  function read() {
    try { return localStorage.getItem(key); }
    catch { storageUnavailable = true; return null; }
  }
  function apply(value) {
    selected = valid.has(value) ? value : 'system';
    root.dataset.gocAppearance = selected;
    root.dataset.gocTheme = selected === 'system' ? (colors?.matches ? 'dark' : 'light') : selected;
    if (controls.has(selected)) controls.get(selected).checked = true;
  }
  function persist() {
    try {
      localStorage.setItem(key, selected);
      storageUnavailable = false;
    } catch { storageUnavailable = true; }
    if (status) {
      status.textContent = storageUnavailable ?
        'Trình duyệt không cho lưu. Giao diện vừa chọn chỉ áp dụng trên trang này.' : '';
    }
  }
  apply(read());
  if (colors?.addEventListener) colors.addEventListener('change', () => {
    if (selected === 'system') apply('system');
  });
  else if (colors?.addListener) colors.addListener(() => {
    if (selected === 'system') apply('system');
  });
  window.addEventListener('storage', event => {
    if (event.key === key || event.key === null) apply(read());
  });

  function create(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text) node.textContent = text;
    return node;
  }
  function buildDialog() {
    const modal = create('dialog', 'goc-appearance');
    modal.id = 'goc-appearance';
    modal.setAttribute('aria-labelledby', 'goc-appearance-title');
    modal.setAttribute('aria-describedby', 'goc-appearance-intro');
    const title = create('h2', '', 'Tùy chỉnh giao diện');
    title.id = 'goc-appearance-title';
    const close = create('button', 'button--ghost', 'Đóng');
    close.type = 'button';
    close.addEventListener('click', () => modal.close());
    const top = create('div', 'goc-appearance__top');
    top.append(title, close);

    const body = create('div', 'goc-appearance__body');
    const intro = create('p', 'muted',
      'Đổi màu toàn bộ Góc Tin. Lựa chọn được lưu trong trình duyệt của hồ sơ này và không thay đổi phông hoặc cỡ chữ.');
    intro.id = 'goc-appearance-intro';
    const fieldset = create('fieldset', 'goc-appearance__fieldset');
    fieldset.append(create('legend', '', 'Chủ đề màu'));
    const choices = create('div', 'goc-appearance__choices');
    for (const [value, name, detail] of presets) {
      const label = create('label', 'goc-appearance__choice');
      const input = create('input');
      input.type = 'radio';
      input.name = 'goc-appearance-choice';
      input.value = value;
      input.id = 'goc-appearance-' + value;
      input.setAttribute('aria-labelledby', input.id + '-label');
      input.setAttribute('aria-describedby', input.id + '-detail');
      input.addEventListener('change', () => {
        if (input.checked) {
          apply(value);
          persist();
        }
      });
      const sample = create('span', 'goc-appearance__sample');
      sample.dataset.appearanceSample = value;
      sample.setAttribute('aria-hidden', 'true');
      sample.append(create('i'), create('i'), create('i'));
      const copy = create('span', 'goc-appearance__copy');
      const labelText = create('strong', '', name);
      labelText.id = input.id + '-label';
      const detailText = create('small', '', detail);
      detailText.id = input.id + '-detail';
      copy.append(labelText, detailText);
      label.append(input, sample, copy);
      choices.append(label);
      controls.set(value, input);
    }
    fieldset.append(choices);
    status = create('p', 'goc-appearance__status');
    status.setAttribute('role', 'status');
    body.append(intro, fieldset, status);
    modal.append(top, body);
    modal.addEventListener('close', () => {
      if (modal.open) return;
      const target = returnFocus;
      returnFocus = null;
      if (target?.isConnected) target.focus({ preventScroll: true });
    });
    document.body.append(modal);
    return modal;
  }
  function open(trigger) {
    if (!modalSupported || !document.body) return false;
    dialog ||= buildDialog();
    if (dialog.open) return true;
    returnFocus = trigger instanceof HTMLElement ? trigger : document.activeElement;
    controls.get(selected).checked = true;
    status.textContent = storageUnavailable ?
      'Trình duyệt không cho lưu. Giao diện vừa chọn chỉ áp dụng trên trang này.' : '';
    dialog.showModal();
    dialog.scrollTop = 0;
    controls.get(selected).focus();
    return true;
  }
  if (modalSupported) {
    document.addEventListener('click', event => {
      const trigger = event.target instanceof Element ? event.target.closest('[data-open-appearance]') : null;
      if (trigger && open(trigger)) event.preventDefault();
    });
    const reveal = () => document.querySelectorAll('[data-open-appearance]').forEach(button => {
      button.hidden = false;
      button.setAttribute('aria-haspopup', 'dialog');
    });
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', reveal, { once: true });
    else reveal();
  }
  window.GocTinAppearance = Object.freeze({ open });
})();
