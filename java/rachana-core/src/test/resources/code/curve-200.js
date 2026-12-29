// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
// Performance bundle of the prototype: a 200-point curve drawn as SVG through the render tree; a drag moves one point and
// re-renders every frame. With ?canvas=1 in the harness, the same 200 points are also drawn into an OffscreenCanvas at the
// worker's own frame rate, and the worker reports the frames it drew.
(function () {
  "use strict";
  const { h, render } = drishti;
  const W = 600, H = 220, N = 200, PAD = 10;
  const pts = Array.from({ length: N }, (_, i) => 100 + 60 * Math.sin(i / 12));
  let current = -1, top = 0, drawn = 0, t0 = 0;
  const x = (i) => PAD + i * (W - 2 * PAD) / (N - 1);
  function view() {
    return h("div", { class: "dr-panel" },
      h("svg", { width: W, height: H, viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": "200 points", ref: "chart" },
        h("polyline", { class: "dr-line", points: pts.map((p, i) => `${x(i).toFixed(1)},${p.toFixed(1)}`).join(" ") }),
        pts.map((p, i) => h("circle", { key: "p" + i, class: i === current ? "dr-pt dr-pt-active" : "dr-pt", cx: x(i).toFixed(1), cy: p.toFixed(1), r: 3,
          "aria-label": "p" + i, capture: true, prevent: true,
          on: { pointerdown: () => { current = i; render(view()); }, pointermove: (e) => { if (current >= 0) { pts[current] = Math.max(4, Math.min(H - 4, e.y - top)); render(view()); } },
                pointerup: () => { current = -1; render(view()); } } }))),
      h("canvas", { width: W, height: 120, alt: "the same points drawn by the worker", class: "dr-canvas", onCanvas: paint }));
  }
  function paint(oc) {
    const ctx = oc.getContext("2d");
    t0 = performance.now();
    const raf = self.requestAnimationFrame ? self.requestAnimationFrame.bind(self) : (f) => setTimeout(() => f(performance.now()), 16);
    (function frame() {
      ctx.clearRect(0, 0, W, 120); ctx.beginPath();
      pts.forEach((p, i) => { const yy = p * 120 / H + Math.sin((drawn + i) / 9) * 3; if (i) { ctx.lineTo(x(i), yy); } else { ctx.moveTo(x(i), yy); } });
      ctx.stroke(); drawn++;
      raf(frame);
    })();
    setInterval(() => postMessage({ t: "harness", kind: "canvas-fps", data: { frames: drawn, seconds: (performance.now() - t0) / 1000 } }), 1000);
  }
  render(view());
  drishti.size(H + 140);
  setTimeout(() => drishti.measure("chart").then((b) => { if (b) { top = b.y; } }), 50);
  drishti.ready();
})();
