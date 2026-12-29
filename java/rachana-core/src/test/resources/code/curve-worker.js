// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
// The curve panel as an L3 worker bundle (the prototype the L3 contract was measured on): one script, no HTML and no style sheet of its own.
// It runs in a dedicated worker with no DOM; it draws by render(h(...)) and reaches nothing but `drishti` (the SDK prelude).
// The person drags a point; a release emits `point-moved`; "Propose" asks for curve.propose (the host draws the confirmation).
(function () {
  "use strict";
  const { h, render } = drishti;
  const W = 520, H = 200, PAD = 30, LO = 3.0, HI = 5.0;
  let points = [], current = null, label = "Drag a point", asof = "", proposal = null, chartTop = 0;
  const y = (v) => H - PAD - (v - LO) / (HI - LO) * (H - 2 * PAD);
  const v = (py) => LO + (H - PAD - py) / (H - 2 * PAD) * (HI - LO);

  function view() {
    const step = (W - 2 * PAD) / Math.max(1, points.length - 1);
    return h("div", { class: "dr-panel" },
      h("div", { class: "dr-row dr-gap" },
        "As of ", h("span", { class: "dr-strong" }, asof), " · ", h("span", { "aria-live": "polite" }, label), " ",
        h("button", { type: "button", class: "dr-btn dr-btn-primary", disabled: !proposal, on: { click: propose } }, "Propose")),
      h("svg", { width: W, height: H, viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": "USD curve, points can be dragged", class: "dr-chart", ref: "chart" },
        h("polyline", { class: "dr-line", points: points.map((p, i) => `${PAD + i * step},${y(p.value).toFixed(1)}`).join(" ") }),
        points.map((p, i) => h("circle", {
          key: p.tenor, class: current === p ? "dr-pt dr-pt-active" : "dr-pt", cx: PAD + i * step, cy: y(p.value).toFixed(1), r: 7,
          "aria-label": p.tenor, capture: true, prevent: true,
          on: { pointerdown: () => { current = p; render(view()); }, pointermove: move, pointerup: release, pointercancel: release },
        })),
        points.map((p, i) => h("text", { class: "dr-tenor", x: PAD + i * step, y: H - 8, "text-anchor": "middle" }, p.tenor))));
  }
  function move(e) {
    if (!current) { return; }
    current.value = Math.round(Math.min(HI, Math.max(LO, v(e.y - chartTop))) * 100) / 100;
    render(view());
  }
  function release() {
    if (!current) { return; }
    const p = current; current = null;
    label = `${p.tenor}: ${p.value.toFixed(2)}%`;
    proposal = { tenor: p.tenor, value: p.value };
    render(view());
    drishti.emit("point-moved", { tenor: p.tenor, value: p.value });
  }
  function propose() {
    if (!proposal) { return; }
    drishti.request("curve.propose", proposal)
      .then((r) => { label = r && r.done ? "Proposed" : "Not proposed"; render(view()); })
      .catch((e) => { label = "Refused: " + e.message; render(view()); });
  }
  drishti.state.onChange((name, value) => { if (name === "asof") { asof = value; render(view()); } });
  drishti.read("curve").then((r) => {
    points = r.rows.map((row) => ({ tenor: row.tenor, value: row.value }));
    render(view());
    drishti.size(H + 48);
    setTimeout(() => drishti.measure("chart").then((b) => { if (b) { chartTop = b.y; } }), 50);
  });
  drishti.ready();
})();
