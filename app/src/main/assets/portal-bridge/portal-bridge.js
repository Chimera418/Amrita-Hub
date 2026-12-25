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

  const ROLL_RE = /\b[A-Za-z]{2}\.[A-Za-z]{2}\.[A-Za-z0-9]{2,}\d{2,}\b/;
  const ROLL_RE_G = /\b[A-Za-z]{2}\.[A-Za-z]{2}\.[A-Za-z0-9]{2,}\d{2,}\b/g;
  const EMAIL_RE_G = /\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b/g;

  const BLOCKED_NAME_PHRASES = new Set([
    "amrita", "myamrita", "my amrita", "amrita hub", "student portal", "student", "students",
    "amrita vishwa vidyapeetham", "amrita university", "university", "campus", "portal",
    "attendance", "class attendance", "marks", "internal marks", "mark", "feedback",
    "class feedback", "course feedback", "dashboard", "home", "menu", "main menu", "navigation",
    "toggle navigation", "notifications", "notification", "messages", "message", "settings",
    "profile", "my profile", "view profile", "edit profile", "my account", "account", "user",
    "admin", "academics", "academic", "academic term", "semester", "examination", "exams", "exam",
    "courses", "course", "timetable", "time table", "schedule", "fee", "fees", "payment",
    "payments", "hostel", "library", "transport", "help", "support", "logout", "log out",
    "sign out", "login", "log in", "sign in", "reports", "report", "services", "service",
    "more", "downloads", "download", "calendar", "circulars", "circular", "notices", "notice",
    "announcements", "announcement", "placement", "placements", "results", "result", "grade",
    "grades", "registration", "course registration", "od", "duty leave", "medical", "medical leave",
    "leave", "change password", "password", "personal details", "academic details", "details",
    "student details", "student info", "student information", "information", "info", "overview",
    "summary", "search", "filter", "export", "print", "close", "cancel", "submit", "save",
    "edit", "view", "all", "total", "present", "absent", "percentage", "welcome", "hello",
    "contact", "address", "email", "phone", "mobile", "date of birth", "gender", "blood group",
    "nationality", "religion", "category", "admission", "batch", "branch", "section", "program",
    "degree", "department", "faculty", "mentor", "advisor", "parent", "guardian", "father", "mother",
    "coimbatore", "amritapuri", "bengaluru", "bangalore", "chennai", "amaravati", "faridabad",
    "mysuru", "mysore", "kochi", "school of engineering", "school of computing"
  ]);

  const BLOCKED_NAME_SUBSTRINGS = [
    "amrita", "vishwa", "vidyapeetham", "university", "portal", "attendance", "feedback",
    "dashboard", "password", "logout", "sign out", "sign in", "login", "notification",
    "timetable", "registration", "examination", "academic term", "semester", "department",
    "school of", "engineering", "computing", "copyright", "all rights reserved", "loading"
  ];

  function cleanName(s, allowHonorific) {
    let v = (s || "")
      .replace(EMAIL_RE_G, " ")
      .replace(ROLL_RE_G, " ")
      .replace(/\b(?:welcome(?:\s+back)?|hello|hi|dear|logged\s+in\s+as|signed\s+in\s+as|student\s*name|full\s*name|name|roll\s*(?:no\.?|number)|reg(?:ister)?\.?\s*(?:no\.?|number)|logout|log\s*out|sign\s*out|my\s*profile|profile|my\s*account|change\s*password|settings)\b\s*[,:\-!]*/ig, " ")
      .replace(/[^A-Za-z .'\-]/g, " ")
      .replace(/\s+/g, " ")
      .replace(/^[\s.\-']+|[\s\-']+$/g, "")
      .trim();
    if (!v) return "";
    if (!allowHonorific && /^(?:dr|prof|mr|mrs|ms|shri|smt)\.?\s+/i.test(v)) return "";
    const letters = (v.match(/[A-Za-z]/g) || []).length;
    if (letters < 2 || v.length < 2 || v.length > 60) return "";
    const words = v.split(/\s+/).filter(Boolean);
    if (words.length === 0 || words.length > 6) return "";
    const lower = v.toLowerCase();
    if (BLOCKED_NAME_PHRASES.has(lower)) return "";
    if (BLOCKED_NAME_SUBSTRINGS.some(sub => lower.includes(sub))) return "";
    return v;
  }

  function cleanTextWithoutScripts(root) {
    if (!root) return "";
    try {
      const clone = root.cloneNode(true);
      clone.querySelectorAll("script, style, noscript, svg, template").forEach(n => n.remove());
      return clone.textContent || "";
    } catch (_) {
      return root.textContent || "";
    }
  }

  function isInsideDataTable(el) {
    if (!el || !el.closest) return false;
    const tbl = el.closest("table");
    if (!tbl) return false;
    const rows = tbl.querySelectorAll("tr");
    if (rows.length < 2) return false;
    const sample = (rows[0].textContent || "").toLowerCase();
    return /course|subject|faculty|present|absent|duty|exam|component|max\s*mark|obtained/i.test(sample);
  }

  function pickNameFromContainer(el) {
    if (!el) return "";
    // Try child elements first (preserves visual boundaries even when elements are display:none on mobile)
    const nodes = Array.from(el.querySelectorAll("h1, h2, h3, h4, h5, h6, strong, b, span, p, a, div, small, li"));
    for (const node of nodes) {
      if (node.children && node.children.length > 3) continue;
      const raw = (node.textContent || "").trim();
      if (!raw || raw.length > 100) continue;
      for (const line of raw.split(/[\r\n|•]+/)) {
        const c = cleanName(line, false);
        if (c) return c;
      }
    }
    const full = (el.textContent || "").trim();
    if (full && full.length <= 160) {
      for (const line of full.split(/[\r\n|•]+/)) {
        const c = cleanName(line, false);
        if (c) return c;
      }
    }
    return "";
  }

  function extractFromKeyValuePairs(doc) {
    let name = "", roll = "";
    const NAME_KEY_RE = /^(?:student\s*name|full\s*name|candidate\s*name|name)$/i;
    const ROLL_KEY_RE = /^(?:roll\s*(?:no\.?|number)|reg(?:ister|istration)?\.?\s*(?:no\.?|number)|student\s*id|admission\s*(?:no\.?|number))$/i;

    // 1. Table key-value rows (skip course/attendance/marks tables)
    for (const tr of Array.from(doc.querySelectorAll("tr"))) {
      if (isInsideDataTable(tr)) continue;
      const cells = Array.from(tr.querySelectorAll("th, td"));
      if (cells.length < 2 || cells.length > 4) continue;
      for (let i = 0; i < cells.length - 1; i++) {
        const key = (cells[i].textContent || "").replace(/[:\-\s]+$/g, "").trim();
        const val = (cells[i + 1].textContent || "").trim();
        if (!name && NAME_KEY_RE.test(key)) {
          const c = cleanName(val, true);
          if (c) name = c;
        }
        if (!roll && ROLL_KEY_RE.test(key)) {
          const m = val.match(ROLL_RE) || val.match(/\b[A-Za-z0-9.\-]{6,25}\b/);
          if (m) roll = m[0].toUpperCase();
        }
      }
    }

    // 2. Definition lists (dt/dd) and form labels (label + input / sibling)
    for (const lbl of Array.from(doc.querySelectorAll("label, dt, th, strong, b, span, div"))) {
      if (lbl.children && lbl.children.length > 1) continue;
      const key = (lbl.textContent || "").replace(/[:\-\s]+$/g, "").trim();
      if (!key || key.length > 25) continue;
      const isNameKey = NAME_KEY_RE.test(key);
      const isRollKey = ROLL_KEY_RE.test(key);
      if (!isNameKey && !isRollKey) continue;

      const candidates = [];
      const forId = lbl.getAttribute && lbl.getAttribute("for");
      if (forId) {
        const target = doc.getElementById(forId);
        if (target) candidates.push(target.value || target.getAttribute("value") || target.textContent || "");
      }
      if (lbl.nextElementSibling) {
        const sib = lbl.nextElementSibling;
        candidates.push(sib.value || (sib.getAttribute && sib.getAttribute("value")) || sib.textContent || "");
      }
      if (lbl.parentElement && lbl.parentElement.nextElementSibling) {
        const psib = lbl.parentElement.nextElementSibling;
        if ((psib.textContent || "").length < 100) {
          candidates.push(psib.value || (psib.getAttribute && psib.getAttribute("value")) || psib.textContent || "");
        }
      }
      for (const raw of candidates) {
        if (isNameKey && !name) {
          const c = cleanName(raw, true);
          if (c) { name = c; break; }
        }
        if (isRollKey && !roll) {
          const m = (raw || "").match(ROLL_RE);
          if (m) { roll = m[0].toUpperCase(); break; }
        }
      }
    }

    // 3. Direct form inputs
    if (!name) {
      for (const inp of Array.from(doc.querySelectorAll("input[name*='name' i], input[id*='name' i]"))) {
        const idName = ((inp.name || "") + " " + (inp.id || "")).toLowerCase();
        if (/course|faculty|father|mother|parent|guardian|bank|college|school|campus|file|user_?name/i.test(idName)) continue;
        const val = inp.value || inp.getAttribute("value") || "";
        const c = cleanName(val, true);
        if (c) { name = c; break; }
      }
    }

    return { name, roll };
  }

  function extractNearRollElements(doc, roll) {
    if (!roll) return "";
    const rollLower = roll.toLowerCase();
    const candidates = Array.from(doc.querySelectorAll("span, a, p, div, li, small, h1, h2, h3, h4, h5, h6, strong, b, td"));
    const rollEls = candidates.filter(el => {
      if (isInsideDataTable(el)) return false;
      const txt = (el.textContent || "").trim();
      if (!txt || txt.length > 180) return false;
      if (!txt.toLowerCase().includes(rollLower)) return false;
      // Prefer innermost elements containing the roll
      return !Array.from(el.children || []).some(ch => (ch.textContent || "").toLowerCase().includes(rollLower));
    });

    for (const el of rollEls) {
      // 1a. Same element (e.g. "ANEESH KUMAR (CB.EN.U4CSE23001)" or "CB.EN.U4CSE23001 - ANEESH KUMAR")
      for (const line of (el.textContent || "").split(/[\r\n|•]+/)) {
        const c = cleanName(line, false);
        if (c) return c;
      }
      // 1b. Walk up 1..3 ancestor containers (sidebar user panel, navbar user dropdown, profile card)
      let cur = el;
      for (let depth = 0; depth < 3 && cur && cur.parentElement; depth++) {
        cur = cur.parentElement;
        if (cur.tagName === "BODY" || cur.tagName === "HTML" || isInsideDataTable(cur)) break;
        const len = (cur.textContent || "").length;
        if (len > 400) break;
        const c = pickNameFromContainer(cur);
        if (c) return c;
      }
    }
    return "";
  }

  function studentInfo(doc) {
    let name = "", roll = "";
    try {
      const text = cleanTextWithoutScripts(doc.body || doc.documentElement);
      const rollMatch = text.match(ROLL_RE);
      if (rollMatch) roll = rollMatch[0].toUpperCase();
      if (!roll) {
        const htmlMatch = ((doc.documentElement && doc.documentElement.innerHTML) || "").match(ROLL_RE);
        if (htmlMatch) roll = htmlMatch[0].toUpperCase();
      }
      if (!roll) {
        const m = text.match(/(?:Roll\s*(?:No\.?|Number)|Reg(?:ister)?\.?\s*(?:No\.?|Number))\s*[:\-]\s*([A-Za-z0-9.\-]{6,25})/i);
        if (m) roll = m[1].toUpperCase();
      }

      // Strategy 1: Explicit key-value pairs (Name / Student Name rows, labels, inputs)
      const kv = extractFromKeyValuePairs(doc);
      if (kv.name) name = kv.name;
      if (!roll && kv.roll) roll = kv.roll;

      // Strategy 2: DOM proximity to the Roll Number (works even on hidden mobile navbar/sidebar/dropdowns!)
      if (!name && roll) {
        name = extractNearRollElements(doc, roll);
      }

      // Strategy 3: Dedicated user/profile/navbar/sidebar selectors (all matches, using textContent)
      if (!name) {
        const sels = [
          "[class*='student-name' i]", "[id*='student-name' i]", "[id*='studentName' i]", "[class*='student_name' i]", "[id*='student_name' i]",
          "[class*='user-name' i]", "[class*='username' i]", "[class*='profile-name' i]", "[class*='user_name' i]", "[class*='profile_name' i]",
          ".user-panel .info", ".user-header", ".user-details", ".user-info", ".profile-info", ".student-info", ".profile-usertitle-name",
          "header [class*='user' i]", "nav [class*='user' i]", "aside [class*='user' i]", ".navbar [class*='user' i]", ".sidebar [class*='user' i]",
          "header [class*='profile' i]", "nav [class*='profile' i]", "aside [class*='profile' i]", ".navbar [class*='profile' i]", ".sidebar [class*='profile' i]",
          ".navbar .dropdown-menu", "header .dropdown-menu", ".navbar .dropdown-toggle", "header .dropdown-toggle"
        ];
        outer:
        for (const sel of sels) {
          for (const el of Array.from(doc.querySelectorAll(sel))) {
            if (isInsideDataTable(el)) continue;
            const c = pickNameFromContainer(el);
            if (c) { name = c; break outer; }
          }
        }
      }

      // Strategy 4: Avatar image alt/title in header/nav/sidebar/profile
      if (!name) {
        const imgs = Array.from(doc.querySelectorAll(
          "header img, nav img, aside img, .navbar img, .sidebar img, .user-panel img, img[class*='avatar' i], img[class*='profile' i], img[class*='user' i]"
        ));
        for (const img of imgs) {
          for (const attr of ["alt", "title"]) {
            const c = cleanName(img.getAttribute(attr), false);
            if (c) { name = c; break; }
          }
          if (name) break;
        }
      }

      // Strategy 5: Greetings / labeled text / line adjacent to roll number
      if (!name) {
        const gm = text.match(/(?:Welcome(?:\s+back)?|Hello|Hi)\s*[,:\-!]?\s+([A-Za-z][A-Za-z .'\-]{2,55})(?:\s*[\(\[\-\n\r|]|$)/i);
        if (gm) name = cleanName(gm[1], false);
      }
      if (!name) {
        const nm = text.match(/(?:Student\s*Name|Full\s*Name)\s*[:\-]\s*([A-Za-z][A-Za-z .'\-]{2,55})/i);
        if (nm) name = cleanName(nm[1], true);
      }
      if (!name && roll) {
        const lines = text.split(/[\r\n]+/).map(l => l.trim()).filter(Boolean);
        const idx = lines.findIndex(l => l.toUpperCase().includes(roll));
        if (idx >= 0) {
          for (const offset of [0, -1, 1]) {
            const line = lines[idx + offset];
            if (!line) continue;
            const c = cleanName(line, false);
            if (c) { name = c; break; }
          }
        }
      }

      // Strategy 6: Inline script / JSON metadata (e.g. "student_name":"...")
      if (!name) {
        const rawHtml = (doc.documentElement && doc.documentElement.innerHTML) || "";
        const jm = rawHtml.match(/["'](?:student_?name|full_?name|display_?name|user_?name)["']\s*:\s*["']([A-Za-z][A-Za-z .'\-]{2,55})["']/i);
        if (jm) name = cleanName(jm[1], true);
      }
    } catch (_) {}
    return { name, roll };
  }

  function discoverProfilePaths(doc) {
    const paths = [];
    try {
      for (const a of Array.from(doc.querySelectorAll("a[href]"))) {
        const href = (a.getAttribute("href") || "").trim();
        const label = (a.textContent || "").trim().toLowerCase();
        if (!href || href.startsWith("#") || href.startsWith("javascript:") || /logout|signout/i.test(href)) continue;
        if (/profile|student.?info|student.?detail|my.?detail|personal|id.?card/i.test(href) ||
            /^(?:my\s*)?profile$|student\s*profile|personal\s*details/i.test(label)) {
          try {
            const u = new URL(href, location.origin);
            if (u.origin === location.origin && u.pathname && !paths.includes(u.pathname)) {
              paths.push(u.pathname);
            }
          } catch (_) {}
        }
      }
    } catch (_) {}
    return paths;
  }

  async function fetchHtml(path, timeoutMs) {
    const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), timeoutMs || 2500) : null;
    try {
      const resp = await fetch(path, {
        credentials: "include",
        signal: controller ? controller.signal : undefined
      });
      return resp && resp.ok ? await resp.text() : null;
    } catch (_) {
      return null;
    } finally {
      if (timer) clearTimeout(timer);
    }
  }

  async function getStudent() {
    let s = studentInfo(document);
    if (s.name && s.roll) return (window.__amritaStudent = s);

    const parser = new DOMParser();
    const tried = new Set([location.pathname]);
    const queue = [];
    if (!tried.has("/client/index")) queue.push("/client/index");
    for (const p of discoverProfilePaths(document)) {
      if (!tried.has(p) && !queue.includes(p)) queue.push(p);
    }
    for (const fallback of ["/client/profile", "/client/student-profile", "/client/my-profile"]) {
      if (!tried.has(fallback) && !queue.includes(fallback)) queue.push(fallback);
    }

    const inspectPaths = async (paths) => {
      const foundMore = [];
      await Promise.all(paths.map(async (p) => {
        if (tried.has(p)) return;
        tried.add(p);
        const html = await fetchHtml(p, 2500);
        if (!html) return;
        try {
          const doc = parser.parseFromString(html, "text/html");
          const s2 = studentInfo(doc);
          s = { name: s.name || s2.name, roll: s.roll || s2.roll };
          if (!s.name || !s.roll) {
            for (const np of discoverProfilePaths(doc)) {
              if (!tried.has(np) && !foundMore.includes(np)) foundMore.push(np);
            }
          }
        } catch (_) {}
      }));
      return foundMore;
    };

    const more = await inspectPaths(queue.slice(0, 4));
    if ((!s.name || !s.roll) && more.length) {
      await inspectPaths(more.slice(0, 2));
    }
    return (window.__amritaStudent = s);
  }

  function deliver(type, data) {
    const key = type + "|" + location.href;
    if (sentKeys[key]) return;
    sentKeys[key] = true;
    data.student = window.__amritaStudent || studentInfo(document);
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

  /**
   * Attendance > Absent Report (/client/absent-report):
   * Outer table has one row per course, each holding an inner table of dates & periods.
   * Flattens into [{date, course, period, status: "Absent"}] (adapted from ash0729/amrita-attendance, MIT).
   */
  function extractAbsentReportRows(doc) {
    if (!doc) return [];
    const cleanCell = t => String(t || "").replace(/\s+/g, " ").trim().slice(0, 200);
    const outer = Array.from(doc.querySelectorAll("table")).find(
      t => !(t.parentElement && t.parentElement.closest("table")) && t.querySelector("table")
    );
    if (!outer) return [];
    const headRow = Array.from(outer.querySelectorAll("tr")).find(tr => tr.closest("table") === outer);
    const heads = headRow ? Array.from(headRow.children, c => cleanCell(c.innerText || c.textContent).toLowerCase()) : [];
    const courseCol = heads.findIndex(h => h.includes("course"));
    const rows = [];
    outer.querySelectorAll("tr").forEach(tr => {
      if (tr.closest("table") !== outer || rows.length >= 400) return;
      const inner = tr.querySelector("table");
      if (!inner) return;
      const cells = Array.from(tr.children);
      const course = cleanCell((cells[courseCol >= 0 ? courseCol : 2] || cells[0] || {}).innerText || (cells[courseCol >= 0 ? courseCol : 2] || cells[0] || {}).textContent);
      const innerRows = Array.from(inner.querySelectorAll("tr"));
      const ih = innerRows.length ? Array.from(innerRows[0].children, c => cleanCell(c.innerText || c.textContent).toLowerCase()) : [];
      const dc = ih.findIndex(h => h.includes("date"));
      const pc = ih.findIndex(h => h.includes("period") || h.includes("hour"));
      innerRows.slice(1).forEach(r => {
        const c = Array.from(r.children, x => cleanCell(x.innerText || x.textContent));
        const date = c[dc >= 0 ? dc : 1];
        if (date) {
          rows.push({
            date,
            course,
            period: pc >= 0 ? (c[pc] || "") : "",
            status: "Absent",
            odName: ""
          });
        }
      });
    });
    return rows;
  }

  /**
   * Approved ODs (/client/leave-list): extracts approved duty-leave (date, period, odName) entries.
   * Yellow (Approved OD) always overrides Red (Absent) for the same (date, period).
   */
  function extractApprovedOdRows(doc) {
    if (!doc) return [];
    const cleanCell = t => String(t || "").replace(/\s+/g, " ").trim().slice(0, 200);
    const out = [];
    for (const table of Array.from(doc.querySelectorAll("table"))) {
      const trs = Array.from(table.querySelectorAll("tr"));
      if (trs.length < 2) continue;
      const heads = Array.from(trs[0].children, c => cleanCell(c.innerText || c.textContent).toLowerCase());
      const dateCol = heads.findIndex(h => h.includes("date"));
      const periodCol = heads.findIndex(h => h.includes("period") || h.includes("hour") || h.includes("slot"));
      const nameCol = heads.findIndex(h => h.includes("od") || h.includes("leave") || h.includes("reason") || h.includes("name") || h.includes("event"));
      if (dateCol < 0) continue;
      for (const tr of trs.slice(1)) {
        const c = Array.from(tr.children, x => cleanCell(x.innerText || x.textContent));
        const date = c[dateCol] || "";
        if (!date) continue;
        const rawPeriods = periodCol >= 0 ? (c[periodCol] || "") : "";
        const odName = nameCol >= 0 ? (c[nameCol] || "Approved OD") : "Approved OD";
        const periods = rawPeriods.split(/[,;\s]+/).map(s => s.trim()).filter(Boolean);
        if (periods.length) {
          periods.forEach(p => out.push({ date, period: p, odName }));
        } else {
          out.push({ date, period: "", odName });
        }
      }
    }
    return out;
  }

  function mergeAbsentAndOd(absentRows, odRows) {
    const odMap = new Map();
    (odRows || []).forEach(od => {
      const key = (od.date + "|" + (od.period || "")).toLowerCase();
      odMap.set(key, od.odName || "Approved OD");
    });
    return (absentRows || []).map(row => {
      const exactKey = (row.date + "|" + (row.period || "")).toLowerCase();
      const dayKey = (row.date + "|").toLowerCase();
      const odName = odMap.get(exactKey) || odMap.get(dayKey) || "";
      if (odName) {
        return Object.assign({}, row, { status: "OD", odName });
      }
      return row;
    });
  }

  function fetchAbsentAndOd(activeTermId) {
    const parser = new DOMParser();
    const absentUrl = activeTermId
      ? "/client/absent-report?academic_term_id=" + encodeURIComponent(activeTermId)
      : "/client/absent-report";
    const fetchPage = (url) => {
      const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
      const timer = ctrl ? setTimeout(() => ctrl.abort(), 2500) : null;
      return fetch(url, { credentials: "include", signal: ctrl ? ctrl.signal : undefined })
        .then(r => (r && r.ok ? r.text() : null))
        .catch(() => null)
        .finally(() => { if (timer) clearTimeout(timer); });
    };
    return Promise.all([fetchPage(absentUrl), fetchPage("/client/leave-list")])
      .then(([absentHtml, leaveHtml]) => {
        const absentRows = absentHtml ? extractAbsentReportRows(parser.parseFromString(absentHtml, "text/html")) : [];
        const odRows = leaveHtml ? extractApprovedOdRows(parser.parseFromString(leaveHtml, "text/html")) : [];
        return mergeAbsentAndOd(absentRows, odRows);
      })
      .catch(() => []);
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
      const [, byTerm, absentRows] = await Promise.all([
        getStudent(),
        fetchAllTermsParallel("/client/class-attendance", t, rows, extractAttendanceRows),
        fetchAbsentAndOd(t.activeId)
      ]);
      deliver("attendance", {
        rows,
        terms: t.names,
        ids: t.ids,
        sel: t.selected,
        activeId: t.activeId,
        term: currentTermName(),
        byTerm,
        absentRows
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
      const [, byTerm] = await Promise.all([
        getStudent(),
        fetchAllTermsParallel("/client/mark", t, rows, extractMarksRows)
      ]);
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
