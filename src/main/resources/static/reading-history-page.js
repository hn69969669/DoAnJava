(() => {
  "use strict";

  const ZONE = "Asia/Ho_Chi_Minh";
  const STATUS = new Set(["opened", "in_progress", "completed"]);
  const HOSTS = new Set([
    "vnexpress.net", "www.vnexpress.net", "thanhnien.vn", "www.thanhnien.vn",
    "dantri.com.vn", "www.dantri.com.vn", "nhandan.vn", "www.nhandan.vn"
  ]);
  const dayFormat = new Intl.DateTimeFormat("vi-VN", {
    timeZone: ZONE, weekday: "long", day: "numeric", month: "numeric", year: "numeric"
  });
  const dayParts = new Intl.DateTimeFormat("en-CA", {
    timeZone: ZONE, year: "numeric", month: "2-digit", day: "2-digit"
  });
  const clock = new Intl.DateTimeFormat("vi-VN", {
    timeZone: ZONE, hour: "2-digit", minute: "2-digit", hourCycle: "h23"
  });

  function localDay(date) {
    const parts = dayParts.formatToParts(date);
    const value = name => parts.find(part => part.type === name)?.value;
    return [value("year"), value("month"), value("day")].join("-");
  }

  function usableUrl(kind, id, value) {
    if (kind === "video") return "https://www.youtube.com/watch?v=" + id;
    if (typeof value !== "string" || value.length > 2048) return "";
    try {
      const url = new URL(value);
      if (url.protocol !== "https:" || url.username || url.password || !HOSTS.has(url.hostname)) return "";
      url.search = "";
      url.hash = "";
      return url.href;
    } catch (_) {
      return "";
    }
  }

  function clean(row) {
    if (!row || !STATUS.has(row.status)) return null;
    const { kind } = row;
    const id = String(row.id ?? "");
    if (!(kind === "article" && /^[1-9][0-9]{0,18}$/.test(id))
        && !(kind === "video" && /^[A-Za-z0-9_-]{11}$/.test(id))) return null;
    const visited = typeof row.visitedAt === "string" ? new Date(row.visitedAt) : null;
    if (!visited || !Number.isFinite(visited.valueOf())) return null;
    const finite = value => typeof value === "number" && Number.isFinite(value) && value >= 0;
    const duration = kind === "video" && finite(row.duration) ? row.duration : 0;
    const progress = finite(row.progress)
      ? Math.min(row.progress, kind === "article" ? 1 : duration || row.progress) : 0;
    const text = value => typeof value === "string" ? value.trim().slice(0, 600) : "";
    const day = localDay(visited);
    return {
      kind, id, day, progress, duration, status: row.status,
      visitedAt: visited.toISOString(),
      title: text(row.title) || (kind === "article" ? "Bài báo không có tiêu đề" : "Video không có tiêu đề"),
      publisher: text(row.publisher), url: usableUrl(kind, id, row.url)
    };
  }

  function durationText(seconds) {
    const whole = Math.floor(seconds);
    const hours = Math.floor(whole / 3600);
    const minutes = Math.floor(whole / 60) % 60;
    const remainder = String(whole % 60).padStart(2, "0");
    return hours ? hours + ":" + String(minutes).padStart(2, "0") + ":" + remainder : minutes + ":" + remainder;
  }

  function progressText(row) {
    if (row.status === "opened") return row.kind === "article" ? "Đã mở, chưa ghi nhận vị trí đọc" : "Đã mở, chưa ghi nhận thời điểm xem";
    if (row.kind === "article") {
      const percent = Math.min(99, Math.floor(row.progress * 100));
      if (row.status === "completed") return "Hoàn tất phần đọc";
      return percent > 0 ? "Đang đọc · khoảng " + percent + "%" : "Đang đọc · chưa xác định phần trăm";
    }
    if (row.status === "completed") return "Trình phát đã tới cuối video";
    if (row.progress > 0) {
      return "Đang xem · " + durationText(row.progress) + (row.duration ? " / " + durationText(row.duration) : "");
    }
    return "Đang xem · chưa có mốc phát";
  }

  function node(tag, name, text) {
    const el = document.createElement(tag);
    if (name) el.className = name;
    if (text) el.textContent = text;
    return el;
  }

  function action(label, classes, onClick) {
    const button = node("button", classes, label);
    button.type = "button";
    button.addEventListener("click", onClick);
    return button;
  }

  function init() {
    if (!document.querySelector("[data-history-page]")) return;
    const $ = id => document.getElementById("history-" + id);
    const view = $("content"), fallback = $("fallback"), toolbar = $("toolbar"), results = $("results");
    const heading = $("heading"), count = $("count"), feedback = $("feedback");
    const kindFilter = $("kind"), stageFilter = $("stage");
    let rendered = "";

    function showUnavailable() {
      view.hidden = true;
      fallback.textContent = "Không đọc được lịch sử. Hãy kiểm tra quyền lưu dữ liệu của trình duyệt rồi tải lại trang.";
      fallback.hidden = false;
    }

    function remove(row) {
      const label = row ? "mục này trong ngày " + dayFormat.format(new Date(row.day + "T12:00:00+07:00"))
        : "toàn bộ lịch sử của hồ sơ và chế độ đang mở";
      if (!window.confirm("Xóa " + label + "? Hành động này không xóa dữ liệu bài báo, video hay mục Đọc sau.")) return;
      const store = window.GocTinHistory;
      let success = false;
      try {
        success = row ? store.remove(row.kind, row.id, row.day) : store.clear();
      } catch (_) { /* A denied or full storage must not be reported as a successful delete. */ }
      if (success && !row) {
        kindFilter.value = "all";
        stageFilter.value = "all";
      }
      render();
      if (!view.hidden) {
        feedback.textContent = success ? (row ? "Đã xóa mục khỏi lịch sử." : "Đã xóa lịch sử của hồ sơ và chế độ đang mở.")
          : "Không thể xóa lịch sử. Vui lòng kiểm tra cài đặt lưu dữ liệu của trình duyệt.";
        heading.focus();
      }
    }

    function rowCard(row) {
      const card = node("article", "panel history-row");
      const copy = node("div", "history-row__copy");
      const details = node("p", "history-row__details");
      details.append(node("span", "tag", row.kind === "article" ? "Bài báo" : "Video"));
      const time = node("time", "", clock.format(new Date(row.visitedAt)));
      time.dateTime = row.visitedAt;
      details.append(time);
      if (row.publisher) details.append(node("span", "muted", row.publisher));
      copy.append(details, node("h4", "", row.title));
      const status = progressText(row);
      const state = node("p", "history-row__progress");
      state.append(node("span", "", status));
      if (row.status === "in_progress" && row.progress > 0 && (row.kind === "article" || row.duration > 0)) {
        const bar = node("progress");
        bar.max = row.kind === "article" ? 1 : row.duration;
        bar.value = row.progress;
        bar.setAttribute("aria-label", row.kind === "article" ? "Vị trí đọc gần nhất" : "Thời điểm xem gần nhất");
        state.append(bar);
      }
      copy.append(state);
      const actions = node("div", "actions");
      const label = row.status !== "in_progress" ? "Mở lại" : (row.kind === "article" ? "Đọc tiếp" : "Xem tiếp");
      const resume = action(label, "button--light", () => {
        document.dispatchEvent(new CustomEvent("goctin:resume", { detail: { ...row } }));
      });
      resume.setAttribute("aria-label", label + ": " + row.title);
      const erase = action("Xóa mục", "button--ghost", () => remove(row));
      erase.setAttribute("aria-label", "Xóa khỏi lịch sử: " + row.title);
      actions.append(resume, erase);
      card.append(copy, actions);
      return card;
    }

    function render() {
      const store = window.GocTinHistory;
      let rows;
      try {
        if (!store || !store.available()) return showUnavailable();
        rows = store.list();
        if (!Array.isArray(rows)) return showUnavailable();
      } catch (_) {
        return showUnavailable();
      }
      fallback.hidden = true;
      view.hidden = false;
      const cleaned = rows.map(clean).filter(Boolean).sort((a, b) => b.visitedAt.localeCompare(a.visitedAt));
      const selected = cleaned.filter(row =>
        (kindFilter.value === "all" || kindFilter.value === row.kind)
        && (stageFilter.value === "all" || stageFilter.value === row.status)
      );
      toolbar.hidden = cleaned.length === 0;
      $("empty").hidden = cleaned.length !== 0;
      $("no-results").hidden = cleaned.length === 0 || selected.length !== 0;
      const summary = !cleaned.length ? "0 mục" : selected.length + " / " + cleaned.length + " mục";
      if (count.textContent !== summary) count.textContent = summary;
      const signature = JSON.stringify(selected);
      if (rendered === signature) return;
      rendered = signature;
      const groups = new Map();
      for (const row of selected) {
        if (!groups.has(row.day)) groups.set(row.day, []);
        groups.get(row.day).push(row);
      }
      const fragment = document.createDocumentFragment();
      for (const [day, entries] of groups) {
        const section = node("section", "history-day");
        const title = node("h3");
        const dayLabel = node("time", "", dayFormat.format(new Date(day + "T12:00:00+07:00")));
        dayLabel.dateTime = day;
        title.id = "history-day-" + day;
        title.append(dayLabel);
        section.setAttribute("aria-labelledby", title.id);
        const list = node("ul");
        for (const row of entries) {
          const item = node("li");
          item.append(rowCard(row));
          list.append(item);
        }
        section.append(title, list);
        fragment.append(section);
      }
      results.replaceChildren(fragment);
    }

    for (const select of [kindFilter, stageFilter]) {
      select.addEventListener("change", () => {
        feedback.textContent = "";
        render();
      });
    }
    $("reset-filters").addEventListener("click", () => {
      kindFilter.value = "all";
      stageFilter.value = "all";
      render();
      kindFilter.focus();
    });
    $("clear").addEventListener("click", () => remove(null));
    const scope = document.querySelector(".site-header")?.dataset;
    const mode = scope?.appMode === "real" ? "normal" : scope?.appMode;
    const key = "goctin.history.v1:" + mode + ":" + scope?.libraryStorage;
    window.addEventListener("storage", event => {
      if (event.key === key || event.key === null) render();
    });
    window.addEventListener("pageshow", render);
    document.getElementById("viewer")?.addEventListener("close", render);
    render();
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init, { once: true });
  else init();
})();
