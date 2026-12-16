(() => {
  const status = document.querySelector('[data-sync-running="true"]');
  if (!status) return;

  async function refresh() {
    try {
      const response = await fetch(status.dataset.syncUrl, {cache: 'no-store'});
      if (response.ok) {
        const progress = await response.json();
        if (!progress.running) {
          location.reload();
          return;
        }
        if (status.textContent !== progress.message) status.textContent = progress.message;
      }
    } catch { /* Thử lại nếu kết nối loopback tạm gián đoạn. */ }
    setTimeout(refresh, 1500);
  }

  setTimeout(refresh, 1500);
})();
