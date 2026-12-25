/**
 * AUMS Bengaluru (aumsblr.amrita.edu) WebView bridge for Amrita Hub.
 * Adapted from ash0729/amrita-attendance (MIT License) for Android WebView + Bengaluru campus.
 *
 * Capabilities:
 * - CAS login autofill hint & focus helper (never reads/stores passwords or auto-submits)
 * - Same-origin iframe-aware scanner for Grades, Registration (Credits), and Published Marks
 * - Sequential all-semester collector (ALL_CONCURRENCY = 1) using AUMS formSubmit hidden action
 * - Dual-delivery bridge (AndroidPortalBridge.postMessage + window.__amritaAumsQueue polling)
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

  function emitRecord(record) {
    const json = JSON.stringify(record);
    const fp = record.kind + '|' + record.semValue + '|' + json.length;
    if (sentFingerprints[fp] === json) return false;
    sentFingerprints[fp] = json;

    let delivered = false;
    try {
      if (window.AndroidPortalBridge && typeof window.AndroidPortalBridge.postMessage === 'function') {
        window.AndroidPortalBridge.postMessage('aums_record', json);
        delivered = true;
      }
    } catch (_) {}
    if (!delivered) {
      queue.push(json);
    }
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
    const span = Array.from(doc.querySelectorAll('span')).find(s => clean(s.textContent) === 'Current CGPA');
    const label = span && span.closest('label');
    if (!label) return null;
    const labels = Array.from(doc.querySelectorAll('label'));
    const next = labels[labels.indexOf(label) + 1];
    return next ? clean(next.textContent) : null;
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
    if (!sel) return;
    const options = getSemesterOptions(sel);
    if (options.length < 2) return;

    const current = getSelection(doc);
    const collectKey = kind + '|' + options.map(o => o.value).join(',');
    if (collectedKeys[collectKey]) return;
    collectedKeys[collectKey] = true;

    const todo = options.filter(o => !(current.valid && o.value === current.semValue));
    if (!todo.length) return;

    const labelName = kind === 'registration' ? 'credits' : kind;
    let done = 0;
    let saved = 0;
    setStatus('AUMS: Reading all ' + labelName + ' (0/' + todo.length + ')…');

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
      setStatus('AUMS: Reading ' + labelName + ' (' + done + '/' + todo.length + ')…');
    }

    if (saved > 0) {
      setStatus('AUMS: Synced ' + saved + ' ' + labelName + ' semester' + (saved === 1 ? '' : 's') + ' — tap Done when ready');
    }
  }

  function makeSelectMobileFriendly(doc) {
    try {
      if (doc.getElementById('amrita-hub-aums-css')) return;
      const s = doc.createElement('style');
      s.id = 'amrita-hub-aums-css';
      s.textContent =
        '#htmlPageTopContainer_selectStep#htmlPageTopContainer_selectStep {' +
        '  display: block !important; position: static !important; width: 100% !important;' +
        '  min-height: 44px !important; opacity: 1 !important; clip: auto !important;' +
        '  clip-path: none !important; overflow: visible !important; font-size: 16px !important;' +
        '  padding: 8px 10px !important; background: #fff !important; color: #111 !important;' +
        '  border: 1px solid #cbd5e1 !important; border-radius: 8px !important;' +
        '}' +
        '#htmlPageTopContainer_selectStep + .select2-container { display: none !important; }';
      (doc.head || doc.documentElement).appendChild(s);
    } catch (_) {}
  }

  function inspectWindow(win) {
    try {
      if (!win || !win.location || win.location.hostname !== ALLOWED_HOST) return;
      const doc = win.document;
      if (!doc) return;

      enhanceCasLogin(doc);

      const path = win.location.pathname || '';
      if (Object.prototype.hasOwnProperty.call(KINDS, path)) {
        const kind = KINDS[path];
        makeSelectMobileFriendly(doc);
        const selInfo = getSelection(doc);
        if (selInfo.valid) {
          const data = extractFromDocument(doc, kind);
          if (data) {
            const sent = emitRecord({
              type: 'aumsRecord',
              kind,
              semValue: selInfo.semValue,
              semLabel: selInfo.label,
              data
            });
            if (sent) {
              setStatus('AUMS: Captured Sem ' + selInfo.label + ' ' + kind);
            }
          }
        }
        // Automatically sweep every semester in the picker sequentially
        collectAllSemesters(win, doc, kind);
      }

      // Recurse into same-origin iframes / frames (AUMS Core_Common loads JSPs in frames)
      const frames = win.frames;
      if (frames && frames.length) {
        for (let i = 0; i < frames.length; i++) {
          try {
            inspectWindow(frames[i]);
          } catch (_) {}
        }
      }
    } catch (_) {}
  }

  function scanAll() {
    inspectWindow(window);
  }

  window.__amritaAumsScan = scanAll;
  scanAll();
  setInterval(scanAll, 1200);
})();
