/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The Passage pane (S6, the UI half): the words of the page, the Plan the passage was bound to, the Questions still open, and what changed on the canvas.
// Everything goes through `host.passage(op, args)` (read | compose | answer | describe); strict form only, no free-prose control exists. The answer's `ops` (or its
// `text`) are applied as ONE `writer.change` ("Compose passage") with `base` = the text that was sent; an error from any op is no command and its words are shown.
// With no pipeline (a host with no `passage`, or one that answers state "none") the pane says so in words (the hint) and draws no Plan and no Questions; the input is ALWAYS drawn, so a passage can be typed on a blank draft.
import { composeProducer, sha256 } from "./rachana_studio_passage.js";

const MARK = { exact: ["bound", "✓", "bound to a name the model offers"], inferred: ["inferred", "~", "inferred: confirm it or choose another"], question: ["question", "?", "a name with more than one meaning: answer the question"],
  unbound: ["question", "?", "no name found: answer the question"], "left-out": ["left", "-", "left out of the page"] };
const FALLBACK = "Composing a dashboard from a description arrives in the next release; build on the canvas or in Advanced.";

/** The paragraphs of a passage the canvas shows: the lines below the front matter that are not blank and not headings. */
export function paragraphsOf(passage) {
  const lines = String(passage || "").split(/\r?\n/); let i = 0;
  if (lines[0] === "---") { i = lines.indexOf("---", 1) + 1; if (i === 0) i = 0; }
  return lines.slice(i).map((text, n) => ({ text, n })).filter((l) => l.text.trim() && !/^#{1,6}\s/.test(l.text));
}
/** The panels the passage made (they carry `doc.passage`), in reading order: their YAML paths. */
export function composedPaths(doc) {
  const out = [];
  const walk = (list, base) => (Array.isArray(list) ? list : []).forEach((p, i) => { if (p && p.doc && p.doc.passage) out.push(`${base}[${i}]`); });
  walk(doc && doc.panels, "panels");
  ((doc && doc.pages) || []).forEach((pg, n) => walk(pg && pg.panels, `pages[${n}].panels`));
  return out;
}

/**
 * @param {{h: function, host: Object, supports: function, absent: function, writer: Object, select: function(string|null), toast: function(string), digest?: function}} c
 * @returns {{el: HTMLElement[], load: function(): Promise<void>, mark: function(string|null), state: Object}}
 */
export function buildPassage(c) {
  const { h, host, writer } = c, digest = c.digest || sha256;
  const st = { state: "none", passage: "", answer: null, answers: [], confirm: new Set(), takeIds: new Set(), kept: new Set(), busy: false, words: "", selected: null, paragraph: null };
  const note = h("p", { cls: "rs-note", attrs: { role: "status" }, data: { rs: "passage-note" }, text: "" });
  const input = h("textarea", { cls: "di-field", attrs: { rows: "4", placeholder: "Describe the page in words, one line each: - bar: Revenue by Region", "aria-label": "Describe the page in words" }, data: { rs: "ai" } });
  const compose = h("button", { cls: "di-btn", text: "Compose", attrs: { type: "button" }, data: { rs: "compose" } });
  const describe = h("button", { cls: "di-btn", text: "Describe this page", attrs: { type: "button", title: "Write the panels of this page as lines" }, data: { rs: "describe" } });
  const actions = h("div", { cls: "rs-actions" }, [compose, describe]);
  const words = h("div", { cls: "rs-paragraphs", attrs: { role: "list", "aria-label": "Paragraphs of the passage" }, data: { rs: "paragraphs" } });
  const plan = h("div", { data: { rs: "plan" } }), questions = h("div", { data: { rs: "questions" } }), changed = h("div", { data: { rs: "changed" } });
  const qbar = h("button", { cls: "di-btn rs-qbar", attrs: { type: "button", hidden: "" }, data: { rs: "questions-bar" } });
  const qhead = h("h3", { text: "Questions" });
  qbar.addEventListener("click", () => { questions.scrollIntoView && questions.scrollIntoView({ block: "nearest" }); const first = questions.querySelector("button"); if (first) first.focus(); });
  const sections = [h("h3", { text: "Describe in words" }), input, actions, note, words, h("h3", { text: "Plan" }), plan, qhead, questions, changed, qbar];
  const has = () => c.supports(host, "passage");
  const say = (t) => { note.textContent = t || ""; };

  function draw() {
    const live = st.state !== "none";
    input.hidden = false; actions.hidden = false; words.hidden = !live;               // the input is always there: the state "none" only changes the hint
    compose.disabled = describe.disabled = !has();                                     // a host with no `passage` cannot compose: the buttons wait, the words can still be typed
    sections.forEach((s) => { if (/^H3$/i.test(s.tagName) && s !== sections[0]) s.hidden = !live; });
    plan.hidden = questions.hidden = changed.hidden = !live;
    const open = live && st.answer ? (((st.answer.questions) || []).length + ((st.answer.report) || []).filter((r) => r.open && r.state === "inferred").length) : 0;
    qbar.hidden = !open; qbar.textContent = open ? `${open} open ${open === 1 ? "question" : "questions"}: answer` : "";   // sticky at the foot of the pane on a phone (CSS)
    if (!live) { plan.textContent = questions.textContent = changed.textContent = words.textContent = ""; say(st.words || FALLBACK); return; }
    drawWords(); drawPlan(); drawQuestions(); drawChanged();
    describe.disabled = compose.disabled = st.busy || !has();
  }
  function drawWords() {
    words.textContent = "";
    const paras = paragraphsOf(input.value), paths = composedPaths(writer.parse.doc);
    paras.forEach((p, i) => {
      const path = paths[i] || null, row = h("div", { cls: "rs-para", attrs: { role: "listitem", tabindex: "0", ...(st.paragraph === i ? { "aria-current": "true" } : {}) }, data: { rs: "paragraph", n: String(i), ...(path ? { panel: path } : {}) }, text: p.text });
      const go = () => { st.paragraph = i; if (path) c.select(path); drawWords(); };
      row.addEventListener("click", go);
      row.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); go(); } });
      words.append(row);
    });
  }
  function drawPlan() {
    plan.textContent = "";
    const a = st.answer, rows = (a && a.report) || [], entries = (a && a.plan && a.plan.entries) || [];
    if (!a) { plan.append(h("p", { cls: "rs-note", text: "No plan yet." })); return; }
    const body = h("tbody");
    const by = new Map(rows.map((r) => [`${r.intent}|${r.subject}`, r]));
    (entries.length ? entries : rows).forEach((e) => {
      const row = by.get(`${e.intent}|${e.subject}`), state = (row && row.state) || e.state, m = MARK[state] || MARK.question, open = row && row.open;
      const tr = h("tr", { cls: `rs-plan-${m[0]}`, data: { rs: "plan-row", state: m[0], intent: e.intent, subject: e.subject } }, [
        h("td", { cls: "rs-mark", attrs: { title: m[2], "aria-label": m[2] }, text: m[1] }), h("td", { text: e.subject }), h("td", { text: e.chosen || (row && row.message) || "" })]);
      if (state === "inferred" && open) {
        const ok = h("button", { cls: "di-btn rs-chip-btn", text: "Confirm", attrs: { type: "button", "aria-label": `Confirm ${e.subject}` }, data: { rs: "confirm" } });
        ok.addEventListener("click", () => { st.confirm.add(`${e.intent}|${e.subject}`); recompose(); });
        tr.append(h("td", {}, [ok]));
      }
      body.append(tr);
    });
    plan.append(h("table", { cls: "rs-table", attrs: { "aria-label": "Plan" } }, [h("thead", {}, [h("tr", {}, [h("th", { text: "" }), h("th", { text: "Subject" }), h("th", { text: "Bound to" })])]), body]));
    if (a.state === "ready") plan.append(h("p", { cls: "rs-note", text: "Every name is bound; nothing is open." }));
  }
  function drawQuestions() {
    questions.textContent = "";
    const qs = (st.answer && st.answer.questions) || [];
    if (!qs.length) { questions.append(h("p", { cls: "rs-note", text: "No questions." })); return; }
    qs.forEach((q) => {
      const box = h("section", { cls: "rs-question", data: { rs: "question", id: q.id } }, [h("p", { text: q.why || `${q.intent}: ${q.subject}` })]);
      (q.candidates || []).forEach((cd) => {
        const b = h("button", { cls: "di-btn", text: cd.name, attrs: { type: "button", title: cd.evidence || "" }, data: { rs: "candidate", id: cd.id } });
        b.addEventListener("click", () => { st.answers = st.answers.filter((x) => x.question !== q.id).concat([{ question: q.id, choose: cd.id }]); recompose(); });
        box.append(b);
      });
      const none = h("button", { cls: "di-btn", text: "Leave open", attrs: { type: "button" } });
      none.addEventListener("click", () => { st.answers = st.answers.filter((x) => x.question !== q.id).concat([{ question: q.id, choose: "none" }]); recompose(); });
      box.append(none);
      questions.append(box);
    });
  }
  function drawChanged() {
    changed.textContent = "";
    ((st.answer && st.answer.conflicts) || []).filter((x) => !st.kept.has(x.panel)).forEach((x) => {
      const keep = h("button", { cls: "di-btn", text: "Keep mine", attrs: { type: "button" }, data: { rs: "keep" } }), take = h("button", { cls: "di-btn", text: "Take the passage", attrs: { type: "button" }, data: { rs: "take" } });
      keep.addEventListener("click", () => { st.kept.add(x.panel); drawChanged(); });
      take.addEventListener("click", () => { st.takeIds.add(x.panel); recompose(); });
      changed.append(h("section", { cls: "rs-changed", data: { rs: "conflict", panel: x.panel } }, [h("p", { text: `${x.panel}: ${x.message || "changed on the canvas"}` }), keep, take]));
    });
  }

  /** One request to the host over the document as it is now; the answer is applied as ONE command, or not at all. */
  async function request(op) {
    if (st.busy) return;
    const sent = writer.text; st.busy = true; say("Composing..."); draw();
    try {
      const args = { passage: input.value, text: sent, textDigest: await digest(sent), answers: st.answers, confirm: [...st.confirm], takeIds: [...st.takeIds] };
      const a = await host.passage(op, args);
      if (!a || typeof a !== "object") { say("The passage service did not answer."); return; }
      st.answer = a;
      if (a.state === "refused") { say(a.message || "The passage was refused."); return; }
      if (a.ops !== undefined || a.text !== undefined) {
        if (a.textDigest && a.textDigest !== args.textDigest) { say("The document changed since the passage was composed; compose again."); return; }
        const r = writer.change("Compose passage", composeProducer(writer.deps), { ops: a.ops, text: a.text, base: sent });
        if (r.error) { say(r.error); return; }
      }
      say(a.message || ({ ready: "Composed. Every name is bound.", review: "Composed. Review the inferred choices and the questions.", questions: "Composed without the lines that still have an open name." }[a.state] || ""));
    } catch (e) { say(`The passage service failed: ${e.message || e}`); }
    finally { st.busy = false; draw(); }
  }
  const recompose = () => request("answer");
  compose.addEventListener("click", () => { st.answers = []; st.confirm.clear(); st.takeIds.clear(); st.kept.clear(); request("compose"); });
  input.addEventListener("input", () => { drawWords(); });
  describe.addEventListener("click", async () => {
    try {
      const r = await host.passage("describe", { text: writer.text });
      if (r && typeof r.passage === "string") { input.value = r.passage; st.paragraph = null; drawWords(); say(r.message || "The panels of this page, as lines."); } else say((r && (r.message || r.words)) || "Nothing to describe.");
    } catch (e) { say(`The passage service failed: ${e.message || e}`); }
  });

  return {
    el: sections, state: st,
    async load() {
      if (!has()) { const a = c.absent("passage"); st.state = "none"; st.words = a.words; draw(); return; }
      try {
        const r = await host.passage("read", {});
        st.state = (r && r.state) || "none"; st.words = (r && r.words) || ""; st.passage = (r && r.passage) || "";
        if (r && typeof r.passage === "string") input.value = r.passage;
        if (r && r.answer) st.answer = r.answer;
      } catch (e) { st.state = "none"; st.words = `The passage service is not available: ${e.message || e}`; }
      draw();
    },
    /** The selected panel path (or null): the paragraph made it is marked. */
    mark(path) {
      const i = path ? composedPaths(writer.parse.doc).indexOf(path) : -1;
      st.paragraph = i >= 0 ? i : null; st.selected = path || null; if (st.state !== "none") drawWords();
    },
    redraw() { if (st.state !== "none") { drawWords(); } }
  };
}
