(function () {
  const sentKeys = window.__amritaPortalSentKeys || (window.__amritaPortalSentKeys = {});
  const inFlight = window.__amritaPortalInFlight || (window.__amritaPortalInFlight = {});
  const pageStartMs = window.__amritaPortalStartMs || (window.__amritaPortalStartMs = Date.now());

  function setStatus(msg) {
    window.__amritaPortalStatus = msg;
    try {
      if (window.AndroidPortalBridge && typeof window.AndroidPortalBridge.onStatus === "function") {
        window.AndroidPortalBridge.onStatus(msg);
      }
    } catch (_) {}
  }

  function deliver(type, data) {
    const key = type + "|" + location.href;
    if (sentKeys[key]) return;
    sentKeys[key] = true;
    const json = JSON.stringify(data);
    // Dual delivery: store for direct evaluateJavascript polling AND call @JavascriptInterface
    window.__amritaReadyPayload = JSON.stringify({ type: type, dataJson: json });
    try {
      if (window.AndroidPortalBridge && typeof window.AndroidPortalBridge.postMessage === "function") {
        window.AndroidPortalBridge.postMessage(type, json);
        return;
      }
    } catch (_) {}
    try { browser.runtime.sendNativeMessage("portal", { type, dataJson: json }); } catch (_) {}
  }

  function currentTermName() {
    const now = new Date();
    const year = now.getFullYear();
    const start = now.getMonth() >= 6 ? year : year - 1;
    return start + "-" + String((start + 1) % 100).padStart(2, "0") +
      (now.getMonth() >= 6 ? " Odd Sem" : " Even Sem");
  }

  function termSelect(doc) {
    return doc.querySelector("select[name*='term' i], select[id*='term' i]") ||
      Array.from(doc.querySelectorAll("select")).find(s =>
        Array.from(s.options).some(o => /20\d{2}|spring|fall|odd|even/i.test(o.textContent || "")));
  }

  function terms(doc) {
    const select = termSelect(doc), names = [], ids = [];
    if (!select) return { names, ids, selected: -1, activeId: "", select: null };
    let selected = -1;
    let activeId = "";
    Array.from(select.options).forEach((o, i) => {
      const val = (o.value || "").trim();
      if (val) {
        if (i === select.selectedIndex) {
          selected = ids.length;
          activeId = val;
        }
        ids.push(val);
        names.push((o.textContent || "").trim());
      }
    });
    if (selected < 0 && ids.length > 0) {
      selected = 0;
      activeId = ids[0];
    }
    return { names, ids, selected, activeId, select };
  }

  function extractAttendanceRows(doc) {
    const tables = Array.from(doc.querySelectorAll(
      "#home_tab table, table[class*='attendance'], .table-responsive table, table.table, table"
    ));
    const seen = new Set();
    for (const table of tables) {
      if (seen.has(table)) continue;
      seen.add(table);
      const trs = Array.from(table.querySelectorAll("tr"));
      const parsed = trs.map(row =>
        Array.from(row.querySelectorAll("th,td")).map(c => (c.innerText || c.textContent || "").trim())
      ).filter(row => {
        if (row.length < 9) return false;
        const totalCell = (row[row.length - 6] || "").trim();
        return /^\d+$/.test(totalCell);
      });
      if (parsed.length) return parsed;
    }
    return [];
  }

  function extractMarksRows(doc) {
    const tables = Array.from(doc.querySelectorAll("table"));
    for (const table of tables) {
      const bodyRows = Array.from(table.querySelectorAll("tbody tr"));
      const candidateTrs = bodyRows.length ? bodyRows : Array.from(table.querySelectorAll("tr")).slice(1);
      const parsed = candidateTrs.map(row =>
        Array.from(row.querySelectorAll("td,th")).map(c => (c.innerText || c.textContent || "").trim())
      ).filter(row => row.length >= 6 && !/^(course|sl\.?\s*no|#)/i.test(row[0] || ""));
      if (parsed.length) return parsed;
    }
    return [];
  }

  function fetchTermHtml(basePath, termId) {
    const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), 3000) : null;
    const url = basePath + "?academic_term_id=" + encodeURIComponent(termId);
    return fetch(url, {
      credentials: "include",
      signal: controller ? controller.signal : undefined
    })
      .then(resp => (resp && resp.ok ? resp.text() : null))
      .catch(() => null)
      .finally(() => { if (timer) clearTimeout(timer); });
  }

  async function fetchAllTermsParallel(basePath, termInfo, currentRows, parserFn) {
    const byTerm = {};
    if (termInfo.activeId) {
      byTerm[termInfo.activeId] = currentRows;
    }
    const otherIds = termInfo.ids.filter(id => id && id !== termInfo.activeId);
    if (!otherIds.length) return byTerm;

    const parser = new DOMParser();
    const allWork = Promise.all(otherIds.map(id =>
      fetchTermHtml(basePath, id).then(html => {
        if (!html) return;
        try {
          const doc = parser.parseFromString(html, "text/html");
          byTerm[id] = parserFn(doc);
        } catch (_) {}
      }).catch(() => {})
    ));
    const deadline = new Promise(resolve => setTimeout(resolve, 3500));
    await Promise.race([allWork, deadline]);
    return byTerm;
  }

  async function attendance() {
    const key = "attendance|" + location.href;
    if (sentKeys[key] || inFlight[key]) return;
    const rows = extractAttendanceRows(document);
    const t = terms(document);
    const elapsed = Date.now() - pageStartMs;
    if (!rows.length) {
      if (t.ids.length > 0 && elapsed > 3000) {
        // Page loaded with term selector but genuinely 0 attendance rows for active term
      } else {
        setStatus("Waiting for attendance table…");
        return;
      }
    }
    inFlight[key] = true;
    try {
      setStatus(t.ids.length > 1
        ? ("Found " + rows.length + " courses — syncing " + t.ids.length + " terms…")
        : ("Found " + rows.length + " courses…"));
      const byTerm = await fetchAllTermsParallel("/client/class-attendance", t, rows, extractAttendanceRows);
      deliver("attendance", {
        rows,
        terms: t.names,
        ids: t.ids,
        sel: t.selected,
        activeId: t.activeId,
        term: currentTermName(),
        byTerm
      });
    } catch (_) {
      deliver("attendance", {
        rows,
        terms: t.names,
        ids: t.ids,
        sel: t.selected,
        activeId: t.activeId,
        term: currentTermName(),
        byTerm: t.activeId ? { [t.activeId]: rows } : {}
      });
    } finally {
      inFlight[key] = false;
    }
  }

  async function marks() {
    const key = "marks|" + location.href;
    if (sentKeys[key] || inFlight[key]) return;
    const rows = extractMarksRows(document);
    const t = terms(document);
    const elapsed = Date.now() - pageStartMs;
    if (!rows.length) {
      if (elapsed < 2500) {
        setStatus("Waiting for marks table…");
        return;
      }
    }
    inFlight[key] = true;
    try {
      setStatus(t.ids.length > 1
        ? ("Reading marks across " + t.ids.length + " terms…")
        : ("Reading marks…"));
      const byTerm = await fetchAllTermsParallel("/client/mark", t, rows, extractMarksRows);
      deliver("marks", {
        rows,
        terms: t.names,
        ids: t.ids,
        sel: t.selected,
        activeId: t.activeId,
        term: currentTermName(),
        byTerm
      });
    } catch (_) {
      deliver("marks", {
        rows,
        terms: t.names,
        ids: t.ids,
        sel: t.selected,
        activeId: t.activeId,
        term: currentTermName(),
        byTerm: t.activeId ? { [t.activeId]: rows } : {}
      });
    } finally {
      inFlight[key] = false;
    }
  }

  function run() {
    const path = (location.pathname || "").toLowerCase();
    if (path.includes("attendance")) attendance();
    else if (path.includes("mark")) marks();
  }

  run();
  if (window.__amritaPortalBridgeInstalled) return;
  window.__amritaPortalBridgeInstalled = true;
  let tries = 0;
  const poll = setInterval(() => { run(); if (++tries > 40) clearInterval(poll); }, 500);
  if (document.documentElement) {
    new MutationObserver(run).observe(document.documentElement, { childList: true, subtree: true });
  }
})();
