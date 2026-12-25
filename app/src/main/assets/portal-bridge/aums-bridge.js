/**
 * AUMS Bengaluru (aumsblr.amrita.edu) WebView bridge for Amrita Hub.
 * Adapted from ash0729/amrita-attendance (MIT License) for Android WebView + Bengaluru campus.
 *
 * Hands-free flow after CAS sign-in on /aums/Jsp/Core_Common/index.jsp:
 *   1. Auto-clicks "View Course Registration" -> sweeps every semester's credits sequentially
 *   2. Auto-clicks "View Grades"              -> sweeps every semester's grades, SGPA & CGPA
 *   3. Auto-clicks "View Marks"               -> sweeps every semester's published marks
 *   4. Signals "aums_done" so Amrita Hub automatically returns with all records saved!
 */
(function () {
  'use strict';

  if (window.__amritaAumsBridgeRunning) {
    if (typeof window.__amritaAumsScan === 'function') {
      try { window.__amritaAumsScan(); } catch (_) {}
    }
    return;
  }
  window.__amritaAumsBridgeRunning = true;

  const ALLOWED_HOST = 'aumsblr.amrita.edu';
  const KINDS = {
    '/aums/Jsp/StudentGrade/StudentPerformanceWithSurvey.jsp': 'grades',
    '/aums/Jsp/Marks/ViewPublishedMark.jsp': 'marks',
    '/aums/Jsp/StudentCourseRegistration/RegisteredStudentsReports.jsp': 'registration'
  };
  const REQUIRED = {
    grades: ['Course Code', 'Grade'],
    marks: ['Exam Name'],
    registration: ['Course Code', 'Credits']
  };
  const SEL_ID = 'htmlPageTopContainer_selectStep';
  const CODE_RE = /^(?:\d{2}[A-Z]{2,6}\d{3,4}[A-Z]?|[A-Z]{2,6}\d{3,4})$/;
  const NUM_RE = /^\d{1,3}(\.\d{1,2})?$/;
  const MARK_RE = /^(\d{1,3}(\.\d{1,2})?|NP)$/;
  const GRADE_RE = /^[A-Z][+-]?$|^(P|F|FA|AB|I|W|NP)$/;
  const MAX_NAME = 120;

  const sentFingerprints = window.__amritaAumsSent || (window.__amritaAumsSent = {});
  const collectedKeys = window.__amritaAumsCollected || (window.__amritaAumsCollected = {});
  const queue = window.__amritaAumsQueue || (window.__amritaAumsQueue = []);

  function clean(s) {
    return String(s == null ? '' : s).replace(/\s+/g, ' ').trim();
  }

  function nameOf(s) {
    return clean(s).slice(0, MAX_NAME);
  }

  function normalizeCode(input) {
    if (typeof input !== 'string') return '';
    const code = input.normalize('NFKC').toUpperCase()
      .replace(/[\s\u200B-\u200D\u2060\uFEFF]/g, '')
      .replace(/[*#†∗□]+$/u, '');
    return CODE_RE.test(code) ? code : '';
  }

  function setStatus(msg) {
    try {
      if (window.AndroidPortalBridge && typeof window.AndroidPortalBridge.onStatus === 'function') {
        window.AndroidPortalBridge.onStatus(msg);
      }
    } catch (_) {}
  }

  function emitMessage(type, payloadObj) {
    const json = JSON.stringify(payloadObj);
    let delivered = false;
    try {
      if (window.AndroidPortalBridge && typeof window.AndroidPortalBridge.postMessage === 'function') {
        window.AndroidPortalBridge.postMessage(type, json);
        delivered = true;
      }
    } catch (_) {}
    if (!delivered) {
      queue.push(JSON.stringify({ _type: type, _data: json }));
    }
    return delivered;
  }

  function emitRecord(record) {
    const json = JSON.stringify(record);
    const fp = record.kind + '|' + record.semValue + '|' + json.length;
    if (sentFingerprints[fp] === json) return false;
    sentFingerprints[fp] = json;
    emitMessage('aums_record', record);
    return true;
  }

  // ---- CAS login helper (aumsblr.amrita.edu/cas/login) ----
  function enhanceCasLogin(doc) {
    try {
      if (!doc || !doc.location || !/\/cas\/login/i.test(doc.location.pathname || '')) return;
      if (doc.__amritaCasEnhanced) return;
      const user = doc.querySelector('input[name="username"], input#username, input[name="userid"], input#userid');
      const pass = doc.querySelector('input[name="password"], input#password, input[type="password"]');
      if (!user && !pass) return;
      doc.__amritaCasEnhanced = true;
      const mark = (input, token) => {
        if (!input) return;
        if (!input.getAttribute('autocomplete')) input.setAttribute('autocomplete', token);
        if (!input.getAttribute('autocapitalize')) input.setAttribute('autocapitalize', 'none');
        input.setAttribute('autocorrect', 'off');
        input.setAttribute('spellcheck', 'false');
      };
      mark(user, 'username');
      mark(pass, 'current-password');
      const target = user && !user.value ? user : (pass && !pass.value ? pass : null);
      if (target && !target.disabled && doc.activeElement !== target) {
        try { target.focus({ preventScroll: true }); } catch (_) { target.focus(); }
      }
    } catch (_) {}
  }

  // ---- Pure AUMS table parsers ----
  function normalizeRows(rows) {
    return Array.isArray(rows) ? rows.map(r => (Array.isArray(r) ? r.map(clean) : [])) : [];
  }

  function findHeader(rows, names) {
    for (let r = 0; r < rows.length; r++) {
      if (names.every(n => rows[r].indexOf(n) >= 0)) return { row: r, cells: rows[r] };
    }
    return null;
  }

  function cell(row, i) {
    return i >= 0 ? (row[i] || '') : '';
  }

  function lastNumber(row) {
    for (let i = row.length - 1; i >= 0; i--) {
      if (NUM_RE.test(row[i])) return row[i];
    }
    return null;
  }

  function findCgpa(doc) {
    if (!doc) return null;
    // 1. Original AUMS label pair: <label><span>Current CGPA</span></label> followed by value <label>
    const span = Array.from(doc.querySelectorAll('span')).find(s => /current\s*cgpa/i.test(clean(s.textContent)));
    const label = span && span.closest('label');
    if (label) {
      const labels = Array.from(doc.querySelectorAll('label'));
      const next = labels[labels.indexOf(label) + 1];
      if (next && NUM_RE.test(clean(next.textContent))) return clean(next.textContent);
    }
    // 2. Fallback: adjacent cell / sibling / inline "Current CGPA : 8.45"
    for (const el of Array.from(doc.querySelectorAll('label, td, th, div, span'))) {
      if (el.children && el.children.length > 2) continue;
      const t = clean(el.textContent);
      const inlineMatch = /current\s*cgpa\s*[:\-]?\s*(\d{1,2}(?:\.\d{1,2})?)/i.exec(t);
      if (inlineMatch) return inlineMatch[1];
      if (/^current\s*cgpa\s*[:\-]?$/i.test(t) && el.nextElementSibling) {
        const sib = clean(el.nextElementSibling.textContent);
        if (NUM_RE.test(sib)) return sib;
      }
    }
    return null;
  }

  function parseGrades(rows, cgpaText) {
    const out = { kind: 'grades', courses: [], sgpa: null, cgpa: null };
    const n = normalizeRows(rows);
    const h = findHeader(n, REQUIRED.grades);
    if (h) {
      const codeCol = h.cells.indexOf('Course Code');
      const gradeCol = h.cells.indexOf('Grade');
      const nameCol = h.cells.indexOf('Course Name');
      const termCol = h.cells.indexOf('Academic Term Period');
      const typeCol = h.cells.indexOf('Type');
      for (const row of n.slice(h.row + 1)) {
        const courseCode = normalizeCode(cell(row, codeCol));
        if (courseCode) {
          const g = cell(row, gradeCol);
          out.courses.push({
            code: courseCode,
            name: nameOf(cell(row, nameCol)),
            term: nameOf(cell(row, termCol)),
            type: nameOf(cell(row, typeCol)),
            grade: GRADE_RE.test(g) ? g : ''
          });
        } else if (out.sgpa === null && row.indexOf('SGPA') >= 0) {
          out.sgpa = NUM_RE.test(cell(row, gradeCol)) ? cell(row, gradeCol) : lastNumber(row);
        }
      }
    }
    const cg = clean(cgpaText);
    out.cgpa = NUM_RE.test(cg) && parseFloat(cg) > 0 ? cg : null;
    return out;
  }

  function parseMarks(rows) {
    const out = { kind: 'marks', courses: [], exams: [] };
    const n = normalizeRows(rows);
    const h = findHeader(n, REQUIRED.marks);
    if (!h) return out;
    const codeCols = [];
    h.cells.forEach((name, j) => {
      const code = normalizeCode(name);
      if (code) codeCols.push({ j, code });
    });
    out.courses = codeCols.map(c => c.code);
    const nameCol = h.cells.indexOf('Exam Name');
    const periodCol = h.cells.indexOf('Academic Period');
    const typeCol = h.cells.indexOf('Exam Type');
    for (const row of n.slice(h.row + 1)) {
      const name = nameOf(cell(row, nameCol));
      if (!name) continue;
      const marks = {};
      codeCols.forEach(c => {
        const v = cell(row, c.j);
        if (MARK_RE.test(v)) marks[c.code] = v;
      });
      out.exams.push({
        name,
        period: nameOf(cell(row, periodCol)),
        type: nameOf(cell(row, typeCol)),
        marks
      });
    }
    return out;
  }

  function parseRegistration(rows) {
    const out = { kind: 'registration', courses: [], totalCredits: null };
    const n = normalizeRows(rows);
    const h = findHeader(n, REQUIRED.registration);
    if (!h) return out;
    const codeCol = h.cells.indexOf('Course Code');
    const creditsCol = h.cells.indexOf('Credits');
    const nameCol = h.cells.indexOf('Course Name');
    const typeCol = h.cells.indexOf('Type');
    const categoryCol = h.cells.indexOf('Registration Category');
    const addCol = h.cells.indexOf('Add To Class');
    for (const row of n.slice(h.row + 1)) {
      const courseCode = normalizeCode(cell(row, codeCol));
      if (courseCode) {
        const c = cell(row, creditsCol);
        out.courses.push({
          code: courseCode,
          name: nameOf(cell(row, nameCol)),
          type: nameOf(cell(row, typeCol)),
          category: nameOf(cell(row, categoryCol)),
          addToClass: nameOf(cell(row, addCol)),
          credits: NUM_RE.test(c) ? c : ''
        });
      } else if (row.indexOf('Total Credits') >= 0) {
        const t = cell(row, creditsCol);
        out.totalCredits = NUM_RE.test(t) ? t : lastNumber(row);
      }
    }
    return out;
  }

  function hasData(d) {
    if (!d) return false;
    if (d.kind === 'grades') return d.courses.length > 0 || d.sgpa !== null;
    if (d.kind === 'marks') return d.exams.length > 0;
    return d.courses.length > 0;
  }

  function extractFromDocument(doc, kind) {
    for (const t of doc.querySelectorAll('table[border="1"], table')) {
      const rows = normalizeRows(Array.from(t.rows || [], tr => Array.from(tr.cells || [], c => c.textContent)));
      if (!findHeader(rows, REQUIRED[kind])) continue;
      const data = kind === 'grades'
        ? parseGrades(rows, findCgpa(doc))
        : (kind === 'marks' ? parseMarks(rows) : parseRegistration(rows));
      if (hasData(data)) return data;
    }
    return null;
  }

  function selectEl(doc) {
    return doc.getElementById(SEL_ID) || doc.querySelector('select[name="' + SEL_ID + '"]');
  }

  function getSelection(doc) {
    const sel = selectEl(doc);
    const opt = sel && sel.selectedIndex >= 0 ? sel.options[sel.selectedIndex] : null;
    const semValue = opt ? String(opt.value || '').trim() : '';
    const label = opt ? clean(opt.textContent) : '';
    return { sel, semValue, label, valid: /^\d{1,4}$/.test(semValue) && /^\d{1,2}$/.test(label) };
  }

  function getSemesterOptions(sel) {
    if (!sel) return [];
    return Array.from(sel.options || [])
      .map(o => ({ value: String(o.value || '').trim(), label: clean(o.textContent) }))
      .filter(o => /^\d{1,4}$/.test(o.value) && /^\d{1,2}$/.test(o.label));
  }

  // Sequential POST matching AUMS's formSubmit('<action>') behavior
  async function postSemester(win, sel, value) {
    const form = sel && (sel.form || sel.closest('form'));
    if (!form) return null;
    const body = new URLSearchParams();
    for (const [k, v] of new FormData(form)) {
      if (typeof v === 'string') body.append(k, v);
    }
    body.set(sel.name || SEL_ID, value);
    const step = /formSubmit\(\s*['"]([^'"]+)['"]/.exec(sel.getAttribute('onchange') || '');
    const actionField = Array.from(form.elements).find(
      x => x.name && /(^|_)action$/.test(x.name) && x.type === 'hidden'
    );
    if (step && actionField) body.set(actionField.name, step[1]);

    const actionUrl = (form.getAttribute('action') || win.location.pathname);
    const absUrl = new URL(actionUrl, win.location.href).href;
    const res = await win.fetch(absUrl, {
      method: 'POST',
      body: body.toString(),
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' }
    });
    if (!res.ok) return null;
    return res.text();
  }

  async function collectAllSemesters(win, doc, kind) {
    const sel = selectEl(doc);
    if (!sel) return 0;
    const options = getSemesterOptions(sel);
    if (!options.length) return 0;

    const current = getSelection(doc);
    const collectKey = kind + '|' + options.map(o => o.value).join(',');
    if (collectedKeys[collectKey]) return 0;
    collectedKeys[collectKey] = true;

    let saved = 0;
    if (current.valid) {
      const currentData = extractFromDocument(doc, kind);
      if (currentData) {
        emitRecord({
          type: 'aumsRecord',
          kind,
          semValue: current.semValue,
          semLabel: current.label,
          data: currentData
        });
        saved++;
      }
    }

    const todo = options.filter(o => !(current.valid && o.value === current.semValue));
    if (!todo.length) return saved;

    const labelName = kind === 'registration' ? 'credits' : kind;
    let done = 0;
    setStatus('AUMS: Syncing ' + labelName + ' (0/' + todo.length + ')…');

    // Strictly sequential (concurrency = 1): AUMS JSP stores per-session screen state.
    for (const opt of todo) {
      try {
        const html = await postSemester(win, sel, opt.value);
        if (html) {
          const parsedDoc = new DOMParser().parseFromString(html, 'text/html');
          const data = extractFromDocument(parsedDoc, kind);
          if (data) {
            emitRecord({
              type: 'aumsRecord',
              kind,
              semValue: opt.value,
              semLabel: opt.label,
              data
            });
            saved++;
          }
        }
      } catch (_) {}
      done++;
      setStatus('AUMS: Syncing ' + labelName + ' (' + done + '/' + todo.length + ')…');
    }
    return saved;
  }

  // ---- Frame finder & hands-free sidebar auto-navigator ----
  function findFrameWithKind(win, targetKind) {
    try {
      if (!win || !win.location || win.location.hostname !== ALLOWED_HOST) return null;
      const path = win.location.pathname || '';
      if (KINDS[path] === targetKind && win.document && selectEl(win.document)) {
        return win;
      }
      const frames = win.frames;
      if (frames && frames.length) {
        for (let i = 0; i < frames.length; i++) {
          const hit = findFrameWithKind(frames[i], targetKind);
          if (hit) return hit;
        }
      }
    } catch (_) {}
    return null;
  }

  function findSidebarLink(labels) {
    const anchors = Array.from(document.querySelectorAll('a'));
    const lowerTargets = labels.map(l => l.toLowerCase());
    for (const target of lowerTargets) {
      const exact = anchors.find(a => clean(a.textContent).toLowerCase() === target);
      if (exact) return exact;
    }
    for (const target of lowerTargets) {
      const partial = anchors.find(a => clean(a.textContent).toLowerCase().includes(target));
      if (partial) return partial;
    }
    return null;
  }

  function waitForFrameKind(targetKind, timeoutMs) {
    return new Promise(resolve => {
      const start = Date.now();
      const check = () => {
        const hit = findFrameWithKind(window, targetKind);
        if (hit) return resolve(hit);
        if (Date.now() - start >= timeoutMs) return resolve(null);
        setTimeout(check, 350);
      };
      check();
    });
  }

  async function runAutoPipeline() {
    if (window.__amritaAumsPipelineStarted) return;
    const isShell = /\/aums\/Jsp\/Core_Common\/index\.jsp/i.test(location.pathname || '');
    if (!isShell) return;

    // Wait until AUMS sidebar links exist
    const hasMenu = findSidebarLink(['View Grades', 'View Marks', 'View Course Registration']);
    if (!hasMenu) return;

    window.__amritaAumsPipelineStarted = true;
    const steps = [
      { kind: 'registration', title: 'Registration (Credits)', labels: ['View Course Registration', 'Course Registration'] },
      { kind: 'grades', title: 'Grades & CGPA', labels: ['View Grades'] },
      { kind: 'marks', title: 'Published Marks', labels: ['View Marks'] }
    ];

    let totalSaved = 0;
    for (let i = 0; i < steps.length; i++) {
      const step = steps[i];
      const link = findSidebarLink(step.labels);
      if (!link) continue;
      setStatus('AUMS (' + (i + 1) + '/' + steps.length + '): Opening ' + step.title + '…');
      try { link.click(); } catch (_) {}
      const frameWin = await waitForFrameKind(step.kind, 12000);
      if (frameWin && frameWin.document) {
        totalSaved += await collectAllSemesters(frameWin, frameWin.document, step.kind);
      }
    }

    setStatus(totalSaved > 0
      ? ('AUMS: Synced ' + totalSaved + ' records — returning…')
      : 'AUMS: Sync complete — tap Done');
    if (totalSaved > 0) {
      emitMessage('aums_done', { totalSaved });
    }
  }

  function inspectWindow(win) {
    try {
      if (!win || !win.location || win.location.hostname !== ALLOWED_HOST) return;
      const doc = win.document;
      if (!doc) return;

      enhanceCasLogin(doc);

      if (win === window) {
        runAutoPipeline();
      }

      // Also capture if user manually opened any of the 3 pages
      if (!window.__amritaAumsPipelineStarted) {
        const path = win.location.pathname || '';
        if (Object.prototype.hasOwnProperty.call(KINDS, path)) {
          collectAllSemesters(win, doc, KINDS[path]);
        }
        const frames = win.frames;
        if (frames && frames.length) {
          for (let i = 0; i < frames.length; i++) {
            try { inspectWindow(frames[i]); } catch (_) {}
          }
        }
      }
    } catch (_) {}
  }

  function scanAll() {
    inspectWindow(window);
  }

  window.__amritaAumsScan = scanAll;
  scanAll();
  setInterval(scanAll, 1000);
})();
