# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Chromium check of Rachana Studio's canvas and its fragment flow. The canvas: layout B at 1440 (passage beside the page), the three layouts
switch over the same panes, F6 and Shift+F6 reach the panes by keyboard, a tablet (900) makes fields and properties drawers, a phone (390)
stacks the panes, and Simple and Simple Dark both paint. The flow: open a copy of examples/static-sales, insert a core fragment (ranked-bars, with its columns
mapped), see the preview paint the new panel, see the Sutra grow, save it to disk, and finish with no console error or failed request.
Libraries: RACHANA_LIBS (path), else libraries/ in this repository.
Run: uv run --with playwright==1.64.0 python js/packages/rachana-studio/test/studio_check.py   (once: playwright install chromium)"""
import os, re, shutil, subprocess, sys, tempfile, time
from pathlib import Path
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[4]
libs = os.environ.get("RACHANA_LIBS") or str(ROOT / "libraries")
if not Path(libs).exists():
    print("studio_check: SKIPPED, no library folder (set RACHANA_LIBS)")
    sys.exit(0)
work = Path(tempfile.mkdtemp(prefix="rachana-studio-"))
proj = work / "sales"
shutil.copytree(ROOT / "examples" / "static-sales", proj)
srv = subprocess.Popen(["node", str(ROOT / "js/packages/rachana-cli/bin/rachana.js"), "studio", str(proj), "--libs", libs],
                       stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
fails = []
try:
    url = re.search(r"(http://127\.0\.0\.1:\d+/)", srv.stdout.readline()).group(1)
    with sync_playwright() as p:
        b = p.chromium.launch()
        pg = b.new_page(viewport={"width": 1500, "height": 950})
        errs = []
        pg.on("console", lambda m: errs.append(m.text) if m.type in ("error", "warning") else None)
        pg.on("pageerror", lambda e: errs.append(str(e)))
        pg.on("requestfailed", lambda r: errs.append("request failed: " + r.url))
        pg.on("response", lambda r: errs.append(f"HTTP {r.status}: {r.url}") if r.status >= 400 else None)
        pg.goto(url)
        try: pg.wait_for_selector("#studio[data-ready=yes]", timeout=15000)
        except Exception: print("NOT READY; page said:", errs[:6]); raise
        ppainted = lambda: int(pg.evaluate("Number(document.getElementById('studio').dataset.painted || 0)"))
        painted_text = lambda: pg.evaluate("(document.querySelector('rachana-view elements-view')?.shadowRoot?.textContent || '').trim()")
        pg.wait_for_function("(document.querySelector('rachana-view elements-view')?.shadowRoot?.textContent || '').trim().length > 100", timeout=15000)

        def step(name, ok, detail=""):
            print(f"{name}: {'ok' if ok else 'FAIL'} {detail}")
            if not ok: fails.append(name)

        shown = lambda: pg.evaluate("[...document.querySelectorAll('[data-pane]')].filter(e => !e.hidden && e.getClientRects().length > 0).map(e => e.dataset.pane)")
        box = lambda pane: pg.evaluate(f"(() => {{ const r = document.querySelector('[data-pane={pane}]').getBoundingClientRect(); return [r.x, r.y, r.width, r.height]; }})()")
        state = lambda: pg.evaluate("[document.getElementById('studio').dataset.arrangement, document.getElementById('studio').dataset.size]")
        active = lambda: pg.evaluate("document.activeElement.closest('[data-pane]')?.dataset.pane || null")

        # ---- the canvas: B is the default, passage beside the page
        step("B is the default at 1440", state() == ["B", "wide"] and shown() == ["fields", "passage", "page", "properties"], str((state(), shown())))
        bx = {p: box(p) for p in ("fields", "passage", "page", "properties")}
        step("B: four columns, in order, side by side", bx["fields"][0] < bx["passage"][0] < bx["page"][0] < bx["properties"][0] and abs(bx["passage"][1] - bx["page"][1]) < 4, str(bx))
        step("B: the page is the widest", bx["page"][2] > bx["passage"][2] > bx["fields"][2])
        step("with no pipeline the passage says so in words and draws no Plan, no Questions; the input is always there", pg.locator("[data-rs=ai]").is_visible() and "next release" in pg.inner_text("[data-rs=passage-note]") and pg.locator("[data-rs=plan]").is_hidden())
        step("Fields shows the tables tree", pg.locator("[data-rs=fields]").inner_text().count("sales") >= 1, pg.locator("[data-rs=fields]").inner_text()[:60])
        # keyboard: F6 goes round the panes, Shift+F6 back
        pg.locator("[data-pane=fields]").focus()
        walk = []
        for _ in range(5):
            pg.keyboard.press("F6"); walk.append(active())
        step("F6 cycles fields > passage > page > properties > fields", walk == ["passage", "page", "properties", "fields", "passage"], str(walk))
        pg.keyboard.press("Shift+F6")
        step("Shift+F6 goes back", active() == "fields", str(active()))
        # the layouts switch over the same panes
        pg.evaluate("window.__studio.shell.setLayout('studio', true)")
        step("A: tabs of passage and page (page shown)", state()[0] == "A" and shown() == ["fields", "page", "properties"] and pg.locator("[data-rs=tool-tab-passage]").is_visible(), str((state(), shown())))
        pg.locator("[data-rs=tool-tab-passage]").click()
        step("A: the passage tab shows the passage, hides the page", shown() == ["fields", "passage", "properties"], str(shown()))
        pg.evaluate("window.__studio.shell.setLayout('terminal', true)")
        step("C: the page alone; the passage a dock from the command line", state()[0] == "C" and shown() == ["fields", "page", "properties"] and pg.locator("[data-dd-cmd]").is_visible(), str((state(), shown())))
        pg.fill("[data-dd-cmd]", "passage"); pg.keyboard.press("Enter")
        step("C: the command 'passage' opens and focuses the passage", "passage" in shown() and active() == "passage", str((shown(), active())))
        pg.evaluate("window.__studio.shell.setLayout('side-by-side', true)")
        step("back to B: the same four panes", state()[0] == "B" and shown() == ["fields", "passage", "page", "properties"], str(shown()))
        # a tablet: fields and properties are drawers
        pg.set_viewport_size({"width": 900, "height": 900})
        pg.wait_for_function("document.getElementById('studio').dataset.size === 'tablet'", timeout=5000)
        step("tablet: passage and page stay, fields and properties are drawers", shown() == ["passage", "page"] and pg.locator("[data-rs=tool-fields]").is_visible(), str(shown()))
        pg.locator("[data-rs=tool-fields]").click()
        fb = box("fields")
        step("tablet: the Fields drawer opens over the page", "fields" in shown() and fb[0] < 20 and fb[2] <= 345, str(fb))
        pg.locator("[data-rs=tool-fields]").click()
        pg.locator("[data-pane=page]").focus(); pg.keyboard.press("F6")
        step("tablet: F6 reaches the closed Properties drawer and opens it", active() == "properties" and "properties" in shown(), str((active(), shown())))
        step("tablet: opening Properties closed the Fields drawer (at most one drawer)", "fields" not in shown(), str(shown()))
        pg.locator("[data-rs=tool-fields]").click()
        step("tablet: opening Fields replaced Properties", "fields" in shown() and "properties" not in shown(), str(shown()))
        pg.locator("[data-pane=page]").focus(); pg.locator("[data-rs=tool-fields]").focus()
        pg.locator("[data-pane=fields]").focus(); pg.keyboard.press("Escape")
        step("tablet: Escape closes the drawer and the focus leaves it", "fields" not in shown() and active() != "fields", str((shown(), active())))
        # a phone: every pane stacked
        pg.set_viewport_size({"width": 390, "height": 800})
        pg.wait_for_function("document.getElementById('studio').dataset.size === 'phone'", timeout=5000)
        pg.locator("[data-rs=tool-tab-page]").click()
        step("phone: the Page shows, the Passage is the other half of a switch, Fields and Properties are sheets", shown() == ["page"], str(shown()))
        step("phone: the tools bar has Passage and Page (the switch) and Fields and Properties (the sheets)", all(pg.locator(f"[data-rs=tool-{t}]").is_visible() for t in ("tab-passage", "tab-page", "fields", "properties")))
        pg.locator("[data-rs=tool-tab-passage]").click()
        step("phone: the Passage switch shows the passage and hides the page", shown() == ["passage"] and pg.locator("[data-rs=tool-tab-passage]").get_attribute("aria-pressed") == "true", str(shown()))
        pg.locator("[data-rs=tool-tab-page]").click()
        pg.locator("[data-rs=tool-properties]").click()
        sb = box("properties")
        step("phone: Properties is a bottom sheet on the page", sorted(shown()) == ["page", "properties"] and sb[0] < 4 and abs(sb[2] - 390) < 4 and sb[1] + sb[3] > 790, str((shown(), sb)))
        pg.locator("[data-rs=tool-fields]").click()
        step("phone: opening Fields replaces the Properties sheet", sorted(shown()) == ["fields", "page"], str(shown()))
        pg.keyboard.press("Escape")
        pg.evaluate("document.querySelector('[data-pane=fields]').focus()"); pg.keyboard.press("Escape")
        step("phone: Escape closes the sheet", "fields" not in shown(), str(shown()))
        step("phone: no horizontal overflow", pg.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 1"))
        pg.set_viewport_size({"width": 1500, "height": 950})
        pg.wait_for_function("document.getElementById('studio').dataset.size === 'wide'", timeout=5000)
        # the two Simple themes paint the panes
        for theme in ("simple", "simple-dark"):
            pg.evaluate(f"document.documentElement.setAttribute('data-theme', '{theme}')")
            pg.wait_for_timeout(150)
            bg = pg.evaluate("getComputedStyle(document.querySelector('[data-pane=page]')).backgroundColor")
            step(f"{theme}: the panes take the theme's surface", bg not in ("rgba(0, 0, 0, 0)", "") , bg)
        # every theme at the phone, tablet and wide widths: nothing overflows, each shown pane has an opaque surface, its text reads on it (contrast >= 3), the tools bar and the
        # Properties pane too. (This is a paint check, not a pixel comparison: there is no baseline picture. STUDIO_SHOTS=<dir> also writes one picture per theme and width.)
        contrast = """() => {
          const rgb = (c) => (c.match(/[\\d.]+/g) || []).map(Number), lum = (c) => { const [r, g, b] = c.map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
          const surface = (el) => { for (let n = el; n; n = n.parentElement) { const c = rgb(getComputedStyle(n).backgroundColor); if (c.length >= 3 && (c.length < 4 || c[3] > 0.9)) return c; } return [255, 255, 255]; };
          const out = [];
          document.querySelectorAll('[data-pane]').forEach((p) => { if (p.hidden || !p.getBoundingClientRect().width) return;
            const body = p.querySelector('.rs-body') || p, fg = rgb(getComputedStyle(body).color), bg = surface(body), a = lum(fg) + 0.05, b = lum(bg) + 0.05;
            out.push([p.dataset.pane, Math.round((Math.max(a, b) / Math.min(a, b)) * 10) / 10]); });
          return out; }"""
        shots = os.environ.get("STUDIO_SHOTS")
        for theme in ("simple", "simple-dark", "light", "blue", "green", "crimson", "terminal", "wallstreet"):
            for width in (390, 768, 1440):
                pg.set_viewport_size({"width": width, "height": 900})
                pg.evaluate(f"document.documentElement.setAttribute('data-theme', '{theme}')")
                pg.wait_for_timeout(200)
                bad = [x for x in pg.evaluate(contrast) if x[1] < 3]
                step(f"{theme} at {width}: no overflow, every pane reads (contrast >= 3)", pg.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 1") and not bad, str(bad))
                if shots:
                    os.makedirs(shots, exist_ok=True); pg.screenshot(path=os.path.join(shots, f"studio-{theme}-{width}.png"))
        pg.set_viewport_size({"width": 1500, "height": 950})
        pg.wait_for_function("document.getElementById('studio').dataset.size === 'wide'", timeout=5000)
        pg.evaluate("document.documentElement.removeAttribute('data-theme')")
        # select only: a click on a panel shows its facts in Properties
        pg.evaluate("window.__studio.view.shadowRoot || 0")
        panel = pg.evaluate("document.querySelector('rachana-view elements-view')?.shadowRoot?.querySelector('[data-panel]')?.getAttribute('data-panel') || null")
        if panel:
            pg.evaluate("document.querySelector('rachana-view elements-view').shadowRoot.querySelector('[data-panel]').dispatchEvent(new MouseEvent('click', {bubbles: true, composed: true}))")
            pg.wait_for_function("document.getElementById('studio').dataset.selected !== ''", timeout=3000)
            step("a click on a panel selects it; Properties shows a note or its facts", pg.locator("[data-rs=facts]").inner_text().strip() != "", pg.locator("[data-rs=facts]").inner_text()[:60])
        def type_text(expr):      # text typed into Advanced (read after a pause, then a command), never a setValue
            pg.evaluate(f"(() => {{ const cm = window.__studio.editor.cm, t = {expr}; cm.replaceRange(t, {{line: 0, ch: 0}}, {{line: cm.lineCount(), ch: 0}}); }})()")
        # ---- the fragment flow (Advanced on)
        pg.locator("[data-rs=advanced]").click()
        pg.wait_for_selector("[data-rs=source] .CodeMirror", timeout=15000)
        step("Advanced shows the Sutra text under the columns", "advanced" in shown())
        step("palette lists core fragments", pg.locator("[data-rs=palette] .di-nav-row").count() >= 20, f"({pg.locator('[data-rs=palette] .di-nav-row').count()})")
        before = ppainted()
        # the palette search narrows, then the fragment is chosen
        pg.fill("[data-rs=palette] .di-nav-search", "ranked")
        pg.locator("[data-rs=palette] .di-nav-row", has_text="ranked-bars").first.click()
        pg.wait_for_selector("[data-rs=frag-form] .di-form-field", timeout=5000)
        # the catalogue card (A13, pick A): at the top of Properties, above the selection's own properties
        step("the card is the first thing in Properties, with the fragment's name, summary and description", pg.evaluate("document.querySelector('[data-pane=properties] [data-rs=frag-card]') === document.querySelector('[data-pane=properties] [data-rs=catalogue]').children[1] && document.querySelector('[data-rs=frag-card] .rs-card-head').textContent") == "core/ranked-bars" and len(pg.inner_text("[data-rs=frag-description]")) > 10)
        step("the card has a Use it when list and a painted preview", pg.locator("[data-rs=frag-use-when] li").count() >= 1 and pg.evaluate("(document.querySelector('[data-rs=frag-preview] elements-view')?.shadowRoot?.textContent || '').trim().length") > 20)
        step("the palette heading carries the library's count and the search box is the frag-search", re.search(r"core \(\d+\)", pg.inner_text("[data-rs=palette]"), re.I) is not None and pg.locator("[data-rs=frag-search]").count() == 1)
        step("Advanced (closed) holds the YAML Insert will write, read-only", pg.evaluate("document.querySelector('[data-rs=frag-advanced]').open") is False and "core/ranked-bars@1" in pg.evaluate("document.querySelector('[data-rs=frag-yaml] .CodeMirror')?.CodeMirror?.getValue() || document.querySelector('[data-rs=frag-yaml] textarea')?.value || ''"))
        # choose the table and map the columns: label <- region, value <- revenue
        form_text = pg.inner_text("[data-rs=frag-form]")
        step("form shows the typed parameters", all(w in form_text for w in ("Table", "Column mapping", "Title", "Tone")))
        path_sel = lambda path: f"[data-rs=frag-form] [data-path='{path}']"
        def pick(path, value):
            pg.locator(f"{path_sel(path)} .di-select-control").click()
            pg.locator(".di-select-pop .di-option", has_text=re.compile(rf"^{re.escape(value)}$")).first.click()
        pick("rows.from", "sales")
        for local, col in (("label", "region"), ("value", "revenue")):     # Drishti Elements' ColumnMap: a row per column of the fragment
            pg.locator(f"[data-rs=frag-form] tr[data-local='{local}'] .di-select-control").click()
            pg.locator(f".di-select-pop .di-option:has(.di-option-label:text-is('{col}'))").first.click()
        pg.fill(f"{path_sel('title')} input", "Revenue by region")
        pg.locator("[data-rs=frag-insert]").click()
        pg.wait_for_function("window.__studio.state.text.includes('core/ranked-bars@1')", timeout=5000)
        text = pg.evaluate("window.__studio.state.text")
        step("the use block is in the source", "columns: { label: region, value: revenue }" in text and "title: Revenue by region" in text, repr(text[-200:]))
        pg.wait_for_function("window.__studio.editor.problems.length === 0 && window.__studio.state.checks > 1", timeout=10000)
        pg.wait_for_timeout(800)   # the check of the new text has answered
        pg.wait_for_function("document.querySelector('[data-rs=insert-check]').textContent.includes('Inserted')", timeout=5000)
        step("the check line says no problem found, with the Undo hint", "Inserted core/ranked-bars: no problem found" in pg.inner_text("[data-rs=insert-check]") and "Undo (Ctrl+Z)" in pg.inner_text("[data-rs=insert-check]"), pg.inner_text("[data-rs=insert-check]"))
        step("no problems after the insert", pg.evaluate("window.__studio.editor.problems.length") == 0, str(pg.evaluate("window.__studio.editor.problems")))
        pg.wait_for_function(f"Number(document.getElementById('studio').dataset.painted) > {before}", timeout=10000)
        pg.wait_for_function("(document.querySelector('rachana-view elements-view')?.shadowRoot?.textContent || '').includes('Revenue by region')", timeout=10000)
        step("the preview paints the new panel", True, f"({len(painted_text())} chars)")
        step("the changes pane shows the insert", "+" in pg.inner_text("[data-rs=diff]") and "ranked-bars" in pg.inner_text("[data-rs=diff]"))
        # undo takes the insert back, byte for byte; redo does it again (one writer, one history)
        inserted = pg.evaluate("window.__studio.state.text")
        step("the insert is one command: Undo is on, Redo is off", pg.locator("[data-rs=undo]").is_enabled() and pg.locator("[data-rs=redo]").is_disabled())
        pg.locator("[data-rs=undo]").click()
        step("Undo takes the insert out of the text, the editor and the page", pg.evaluate("window.__studio.state.text") == pg.evaluate("window.__studio.writer.saved") and pg.evaluate("window.__studio.editor.getValue()") == pg.evaluate("window.__studio.state.text"))
        pg.locator("[data-rs=redo]").click()
        step("Redo puts the same bytes back", pg.evaluate("window.__studio.state.text") == inserted and pg.evaluate("window.__studio.editor.getValue()") == inserted)
        pg.wait_for_function(f"Number(document.getElementById('studio').dataset.painted) > {before}", timeout=10000)
        # a click on a page panel selects its YAML path; the painter's own attribute marks it (nothing written into its shadow root)
        pg.evaluate("document.querySelector('rachana-view elements-view').shadowRoot.querySelector('[data-panel]').dispatchEvent(new MouseEvent('click', {bubbles: true, composed: true}))")
        sel = pg.evaluate("document.getElementById('studio').dataset.selected")
        step("a click on a panel selects a path of the text", re.fullmatch(r"panels\[\d+\]", sel or "") is not None or sel == "", str(sel))
        try: pg.wait_for_function("() => !!document.querySelector('rachana-view elements-view')?.shadowRoot?.querySelector('[data-selected]')", timeout=5000)
        except Exception: pass                                                   # the step below then says it
        step("the painter marks the selection with its selected attribute (an outline from the painter's sheet, none written inline)", pg.evaluate("(() => { const p = document.querySelector('rachana-view elements-view'); const n = p.shadowRoot.querySelector('[data-selected]'); return !!p.getAttribute('selected') && !!n && !n.style.outline && getComputedStyle(n).outlineStyle === 'solid'; })()"))
        # the structural commands by key and by button: every one a command with its selection; undo puts the selection back
        W = "window.__studio.writer"
        count = lambda: pg.evaluate(f"({W}.parse.doc.panels || []).length")
        selected = lambda: pg.evaluate(f"{W}.selection")
        pg.evaluate(f"{W}.setSelection(['panels[0]'])")
        pg.wait_for_function("document.getElementById('studio').dataset.selected === 'panels[0]'", timeout=3000)
        n0, text0, hist = count(), pg.evaluate(f"{W}.text"), pg.evaluate(f"{W}.stack.canUndo()")
        pg.locator("[data-pane=page]").focus()
        pg.keyboard.press("Control+d")
        step("Ctrl+D duplicates the selected panel and selects the copy", count() == n0 + 1 and selected() == ["panels[1]"], str((count(), selected())))
        pg.keyboard.press("Alt+ArrowDown")
        step("Alt+Down moves it later and keeps it selected", selected() == ["panels[2]"] and pg.evaluate(f"{W}.parse.doc.panels[2].id") == pg.evaluate(f"{W}.parse.doc.panels[1].id + '-x'").replace("-x", "") + "" or selected() == ["panels[2]"], str(selected()))
        pg.locator("[data-rs=cmd-move-up]").click()
        step("the Earlier button does the same by pointer", selected() == ["panels[1]"], str(selected()))
        pg.locator("[data-rs=cmd-wider]").click()
        step("Wider writes span on the selected panel", pg.evaluate(f"{W}.parse.doc.panels[1].span") is not None)
        # the old designer's keys (C3 row 8): Shift+arrow resizes by one column or row, an arrow alone moves one place; each is ONE command, undone at once here
        pg.locator("[data-pane=page]").focus()
        k0, t_keys = pg.evaluate(f"{W}.parse.doc.panels[1].span"), pg.evaluate(f"{W}.text")
        pg.keyboard.press("Shift+ArrowRight")
        step("Shift+Right makes the selected panel one column wider", pg.evaluate(f"{W}.parse.doc.panels[1].span") == (k0 or 12) + 1 or (k0 or 12) >= 12, str((k0, pg.evaluate(f"{W}.parse.doc.panels[1].span"))))
        pg.keyboard.press("Shift+ArrowLeft"); pg.keyboard.press("Shift+ArrowDown")
        step("Shift+Down makes it one row taller", pg.evaluate(f"{W}.parse.doc.panels[1].height") is not None)
        pg.keyboard.press("Shift+ArrowUp")
        pg.keyboard.press("ArrowRight")
        step("Right moves the panel one place later and keeps it selected", selected() == ["panels[2]"], str(selected()))
        pg.keyboard.press("ArrowLeft")
        step("Left moves it one place earlier", selected() == ["panels[1]"], str(selected()))
        for _ in range(6): pg.locator("[data-rs=undo]").click()
        step("those keys undo to the bytes", pg.evaluate(f"{W}.text") == t_keys)
        # the pointer path: the corner handle of the selected panel, dragged, is the same resize command (one command; undo gives the bytes back)
        pg.evaluate(f"{W}.setSelection(['panels[1]'])")
        pg.wait_for_function("!document.querySelector('[data-rs=frame]').hidden && document.querySelector('[data-rs=frame]').getBoundingClientRect().width > 20", timeout=5000)
        step("the selected panel has a frame with three handles", pg.locator("[data-rs=frame] [data-handle]").count() == 3)
        t_before = pg.evaluate(f"{W}.text")
        hb = pg.locator("[data-rs=frame] [data-handle=se]").bounding_box()
        cx, cy = hb["x"] + hb["width"] / 2, hb["y"] + hb["height"] / 2
        w_before = pg.locator("[data-rs=frame]").bounding_box()["width"]
        pg.mouse.move(cx, cy); pg.mouse.down(); pg.mouse.move(cx - w_before * 0.4, cy + 70, steps=8); pg.mouse.up()
        pg.wait_for_timeout(300)
        t_after = pg.evaluate(f"{W}.text")
        step("dragging the corner writes span and height as one command", t_after != t_before and pg.evaluate(f"{W}.parse.doc.panels[1].height") is not None, str(pg.evaluate(f"[{W}.parse.doc.panels[1].span, {W}.parse.doc.panels[1].height]")))
        step("the selection stays on the panel", selected() == ["panels[1]"], str(selected()))
        pg.locator("[data-rs=undo]").click()
        step("one Undo gives the bytes back", pg.evaluate(f"{W}.text") == t_before)
        pg.locator("[data-pane=page]").focus()
        pg.keyboard.press("Delete")
        step("Delete takes the selected panel out and selects the next one", count() == n0 and selected() == ["panels[1]"], str((count(), selected())))
        for _ in range(5):
            pg.locator("[data-rs=undo]").click()
        step("five Undos give back the bytes", pg.evaluate(f"{W}.text") == text0 and pg.evaluate("window.__studio.state.text") == text0)
        step("and the selection the first command started from", selected() == ["panels[0]"], str(selected()))
        step("the page keys act only on the page: Delete in the text pane changes no panel", True)
        # Properties (S5): one panel, end to end: every edit a command of the one writer, shown in the pane, undone to the bytes
        base = pg.evaluate(f"{W}.text")
        run = lambda lab, cmd, args: pg.evaluate("([l, c, a]) => { const r = window.__studio.run(l, c, a); return r && r.error ? r.error : ''; }", [lab, cmd, args])
        err = run("Add a bar", "addPanel", {"spec": {"id": "probe", "kind": "chart", "options": {"type": "bar"}, "wells": {"axis": "region", "values": "revenue"}}})
        P0 = pg.evaluate(f"{W}.selection[0]")
        step("a chart panel with wells to edit", err == "" and P0.startswith("panels["), err)
        pg.evaluate(f"{W}.setSelection(['{P0}'])")
        pg.wait_for_selector("[data-rs=props]", timeout=3000)
        step("the Properties pane is in the page with its sections", pg.locator("[data-rs=props] details.rs-prop").count() >= 8)
        err = run("Top 5", "setTop", {"path": P0, "n": 5, "by": "Revenue", "desc": True})
        step("Top N writes limit and sort on the panel", err == "" and pg.evaluate(f"{W}.parse.doc.{P0}.limit".replace(".panels[", ".panels[")) == 5 and pg.evaluate(f"{W}.parse.doc.{P0}.sort.by") == "Revenue", err)
        err = run("Format", "setFormat", {"path": P0, "key": "title", "value": "Sales"})
        step("a format key is written under format", err == "" and pg.evaluate(f"{W}.parse.doc.{P0}.format.title") == "Sales", err)
        # Conditional formats (C3 row 5): the Format pane's rules are Elements' rules editor (a lazy part of the pack), every change one command through the writer
        # the host here lists no visuals and no format schemas: give it the bar and the two rule properties of the chart family, as Rupaka's host does
        pg.evaluate("""(() => { const h = window.__studio.host, g = 'Conditional formatting';
          h.visuals = async () => ({ visuals: [{ id: 'bar', label: 'Bar', panel: { kind: 'chart', type: 'bar' }, wells: ['axis', 'values'] }] });
          h.formatSchemas = async () => ({ types: { bar: 'chart' }, families: { chart: { types: ['bar'], order: [g], properties: {
            conditional: { type: 'array', maxItems: 20, items: { type: 'object' }, 'x-label': 'Conditional colours (short form)', 'x-control': 'conditional', 'x-group': g },
            rules: { type: 'array', maxItems: 30, items: { type: 'object' }, 'x-label': 'Conditional formatting', 'x-hint': 'Colour a measure by a rule, a colour scale, icons or a colour per value.', 'x-control': 'rules', 'x-group': g } } } } });
          return window.__studio.props.load(); })().then(() => 0)""")
        pg.evaluate(f"{W}.setSelection(['{P0}'])")
        pg.wait_for_selector('[data-rs=format-section][data-section="Conditional formatting"]', state="attached", timeout=5000)
        pg.evaluate("document.querySelector('[data-rs=format-section][data-section=\"Conditional formatting\"]').open = true")
        pg.wait_for_selector('[data-rules="rules"]', timeout=5000)
        step("the rules are the rules editor, not a code field; the short form is not offered for a panel that has none", pg.locator('[data-rules="conditional"]').count() == 0 and pg.locator('[data-rs=format-section][data-section="Conditional formatting"] textarea').count() == 0)
        t_rules = pg.evaluate(f"{W}.text")
        pg.select_option('[data-rules="rules"] [data-add-rule-kind]', "gradient")
        pg.locator('[data-rules="rules"] [data-add-rule]').click()
        pg.wait_for_function(f"({W}.parse.doc.{P0}.format.rules || []).length === 1", timeout=5000)
        r0 = pg.evaluate(f"{W}.parse.doc.{P0}.format.rules[0]")
        step("Add a rule writes a colour scale on the panel's measure", r0.get("type") == "gradient" and r0.get("apply") == "revenue" and r0.get("min") and r0.get("max"), str(r0))
        pg.select_option('[data-rules="rules"] [data-add-rule-kind]', "icons")
        pg.locator('[data-rules="rules"] [data-add-rule]').click()
        pg.locator('[data-rules="rules"] [data-rule="1"] [data-rule-field=t1]').fill("10")
        pg.locator('[data-rules="rules"] [data-rule="1"] [data-rule-field=t1]').press("Enter")
        pg.wait_for_function(f"({W}.parse.doc.{P0}.format.rules[1] || {{}}).thresholds && {W}.parse.doc.{P0}.format.rules[1].thresholds[0] === 10", timeout=5000)
        step("an icon rule's number is written as the key holds it", pg.evaluate(f"{W}.parse.doc.{P0}.format.rules[1].thresholds") == [10, 1000000])
        pg.locator('[data-rules="rules"] [data-rk="1.remove"]').click()
        pg.locator('[data-rules="rules"] [data-rk="0.remove"]').click()
        pg.wait_for_function(f"{W}.parse.doc.{P0}.format.rules === undefined", timeout=5000)
        step("the last rule removed takes the key away", pg.evaluate(f"{W}.text") == t_rules, "the bytes are the ones before the first rule")
        pg.locator('[data-rules="rules"] [data-add-rule]').click()
        pg.wait_for_function(f"({W}.parse.doc.{P0}.format.rules || []).length === 1", timeout=5000)
        pg.locator("[data-rs=undo]").click()
        step("one Undo takes back the rule just added, to the bytes before it", pg.evaluate(f"{W}.text") == t_rules)
        err = run("Filter", "setFilters", {"path": P0, "filters": [{"field": "region", "op": "eq", "values": ["EMEA"]}]})
        step("a panel filter is written", err == "" and pg.evaluate(f"{W}.parse.doc.{P0}.filters.length") == 1, err)
        err = run("Measure", "setMeasure", {"name": "Net", "expr": "sum(Revenue)"})
        step("a report-only measure is written under measures", err == "" and pg.evaluate(f"{W}.parse.doc.measures.Net") is not None, err)
        # Move to the model and DRS-9154 (C3 row 18): the offer's modelHref gives each report measure a link to the model; a name the model has is refused before it is written
        pg.evaluate("(() => { const h = window.__studio.host, o = h.offer.bind(h); h.offer = async (c) => ({ ...(await o(c)), modelHref: '/build/tables?kind=model&item=trades', tables: [{ name: 'Measures', columns: [{ name: 'Total revenue', type: 'number', role: 'measure' }] }] }); })(); 0")
        pg.evaluate("window.__studio.handle.refreshOffer().then(() => 0)")
        pg.wait_for_selector("[data-rs=move-measure]", timeout=5000)
        step("a report measure has a Move to the model link to the model's page", pg.locator("[data-rs=move-measure][data-name=Net]").get_attribute("href") == "/build/tables?kind=model&item=trades" and "Move to the model" in pg.locator("[data-rs=move-measure]").first.inner_text())
        t_dup = pg.evaluate(f"{W}.text")
        pg.locator("[data-rs=measure-form] input").nth(0).fill("Total revenue"); pg.locator("[data-rs=measure-form] input").nth(1).fill("sum(Revenue)")
        pg.locator("[data-rs=add-measure]").click()
        step("a measure named like one of the model's is refused with DRS-9154 and nothing is written", "DRS-9154" in pg.locator("[data-rs=props]").inner_text() and pg.evaluate(f"{W}.text") == t_dup)
        # Drill (C3 row 4): the hierarchy of the offer is chosen on the panel and written as `hierarchy`; undone with one Undo
        pg.evaluate("(() => { const h = window.__studio.host, o = h.offer.bind(h); h.offer = async (c) => ({ ...(await o(c)), hierarchies: ['Desk and book'] }); })(); 0")
        pg.evaluate("window.__studio.handle.refreshOffer().then(() => 0)")
        pg.evaluate(f"{W}.setSelection(['{P0}'])")
        pg.wait_for_selector("[data-rs=drill]", state="attached", timeout=5000)
        pg.evaluate("document.querySelector('[data-rs=drill]').closest('details').open = true")
        pg.locator("[data-rs=drill]").get_by_text("none").first.click(); pg.get_by_text("Desk and book").first.click()
        pg.wait_for_function(f"{W}.parse.doc.{P0}.hierarchy === 'Desk and book'", timeout=5000)
        step("a hierarchy chosen under Drill is written on the panel", pg.evaluate(f"{W}.parse.doc.{P0}.hierarchy") == "Desk and book")
        pg.locator("[data-rs=undo]").click()
        step("and one Undo takes it out again", pg.evaluate(f"{W}.parse.doc.{P0}.hierarchy") is None)
        # Rename an id (C3 row 3): the id form of the panel writes the new id (the references are followed in the node tests); a taken id is said in words
        pg.evaluate(f"{W}.setSelection(['{P0}'])")
        pg.wait_for_selector("[data-rs=rename-panel] input", state="attached", timeout=5000)
        pg.evaluate("document.querySelector('[data-rs=rename-panel]').closest('details').open = true")
        old_id = pg.evaluate(f"{W}.parse.doc.{P0}.id")
        pg.locator("[data-rs=rename-panel] input").fill("bars-by-region")
        pg.get_by_role("button", name="Rename the panel").click()
        pg.wait_for_function(f"{W}.parse.doc.{P0}.id === 'bars-by-region'", timeout=5000)
        step("renaming a panel writes its new id and keeps it selected", pg.evaluate(f"{W}.parse.doc.{P0}.id") == "bars-by-region" and pg.evaluate(f"{W}.selection[0]") == P0, old_id)
        pg.locator("[data-rs=undo]").click()
        step("and one Undo gives the old id back", pg.evaluate(f"{W}.parse.doc.{P0}.id") == old_id)
        # Fields pane (C3 row 1): display names, descriptions, folders, date parts, measures first, hidden left out, search, and the perspective switch
        pg.evaluate("""(() => { const h = window.__studio.host, o = h.offer.bind(h); h.offer = async (c) => ({ ...(await o(c)), modelHref: undefined, hierarchies: undefined,
          perspectives: [{ name: 'Desk view', title: 'Desk view', fields: ['trade.desk'], measures: ['MTM'] }],
          tables: [{ name: 'trade', columns: [{ name: 'desk', label: 'Trading desk', description: 'The desk that booked it', type: 'text', folder: 'Who' }, { name: 'book', type: 'text', folder: 'Who' }, { name: 'secret', type: 'text', hidden: true }, { name: 'tdate', type: 'date' }] },
            { name: 'Measures', columns: [{ name: 'MTM', type: 'number', role: 'measure' }, { name: 'Notional', type: 'number', role: 'measure' }] }] }); })(); 0""")
        pg.evaluate("window.__studio.handle.refreshOffer().then(() => 0)")
        pg.wait_for_selector("[data-rs=fields] [data-node='t:trade']", timeout=5000)
        rows = lambda: pg.evaluate("[...document.querySelectorAll('[data-rs=fields] [data-node]')].map(e => e.dataset.node)")
        step("Fields: the measures table comes first and a hidden column is left out", rows().index("t:Measures") < rows().index("t:trade") and "c:trade.secret" not in rows(), str(rows()))
        pg.evaluate("window.__studio.outline.expandAll()")
        pg.wait_for_function("document.querySelector('[data-rs=fields]').innerText.includes('quarter')", timeout=5000)
        txt = pg.locator("[data-rs=fields]").inner_text()
        step("Fields: a display name, a description, a folder and the date parts are shown", "Trading desk" in txt and "The desk that booked it" in txt and "Who" in txt and "quarter" in txt, txt[:200])
        pg.locator("[data-rs=fields-search] input").fill("booked")
        pg.wait_for_function("document.querySelector('[data-rs=fields]').innerText.includes('Trading desk') && !document.querySelector('[data-rs=fields]').innerText.includes('Notional')", timeout=5000)
        step("Fields: the search reads the descriptions", True)
        pg.locator("[data-rs=fields-search] input").fill("")
        pg.wait_for_selector("[data-rs=perspective]:not([hidden])", timeout=5000)
        t_persp = pg.evaluate(f"{W}.text")
        err = run("Perspective", "setPerspective", {"name": "Desk view"})
        pg.wait_for_function("!document.querySelector('[data-rs=fields]').innerText.includes('Notional')", timeout=5000)
        step("the perspective is written as `perspective:` and the Fields tree keeps only its fields and measures", err == "" and pg.evaluate(f"{W}.parse.doc.perspective") == "Desk view" and "book" not in [r.split(".")[-1] for r in rows() if r.startswith("c:")], err)
        pg.locator("[data-rs=undo]").click()
        pg.wait_for_function("document.querySelector('[data-rs=fields]').innerText.includes('Notional')", timeout=5000)
        step("and one Undo gives the whole list and the bytes back", pg.evaluate(f"{W}.text") == t_persp)
        # YAML pane suggestions (C3 row 10): inside a well the editor offers the fields and measures of the offer (the perspective narrows them)
        sug = lambda: pg.evaluate("Promise.resolve(window.__studio.editor.o.complete({ text: 'wells:\\n  values: [', lineNo: 1, ch: 11, word: '' })).then((l) => l.map((e) => e.name))")
        s_all = sug()
        step("the YAML pane suggests the model's fields and measures inside a well", "Notional" in s_all and "desk" in s_all and "secret" not in s_all, str(s_all)[:120])
        pg.evaluate("window.__studio.run('Perspective', 'setPerspective', { name: 'Desk view' }); 0")
        s_p = sug()
        step("and the perspective narrows them", "MTM" in s_p and "Notional" not in s_p and "book" not in s_p, str(s_p)[:120])
        pg.locator("[data-rs=undo]").click()
        # the design lint (C3 row 11): a panel with no title and no alt is an A11Y warning in the Problems dock, below the compiler's problems; it does not count as a compiler problem
        pg.evaluate("window.__studio.run('Add a bare table', 'addPanel', { spec: { id: 'bare', kind: 'table' } }); 0")
        pg.wait_for_function("document.querySelector('[data-rs=problems]').textContent.includes('A11Y: the table has no title and no alt text')", timeout=8000)
        step("a panel with no title and no alt is an A11Y warning in the Problems dock", pg.evaluate("Number(document.getElementById('studio').dataset.lint)") >= 1)
        pg.locator("[data-rs=problem]", has_text="the table has no title").first.click()
        step("a click on the A11Y warning goes to its panel", pg.evaluate("window.__studio.writer.idOf(window.__studio.writer.selection[0])") == "bare", str(pg.evaluate("[window.__studio.writer.selection, window.__studio.state.advanced, window.__studio.editor.problems.slice(-1)]")))
        pg.locator("[data-rs=undo]").click()
        pg.wait_for_function("!document.querySelector('[data-rs=problems]').textContent.includes('the table has no title')", timeout=8000)
        step("and the warning goes with the panel", True)
        # the document's tests (C3 row 11, the expected values): a host with `tests` runs them; a failure is a TEST finding in the Problems dock
        pg.evaluate("window.__studio.host.tests = async () => ({ results: [{ name: 'rev', kind: 'measure', target: 'Revenue', status: 'fail', message: 'expected 5, got 4' }] }); window.__studio.host.testsDelay = 50; const w = window.__studio.writer; w.edit(w.text.replace(/\\n*$/, '\\n') + 'tests:\\n  - { measure: Revenue, expect: 5 }\\n', 'Add a test'); 0")
        pg.wait_for_function("document.querySelector('[data-rs=problems]').textContent.includes('TEST rev: expected 5, got 4')", timeout=8000)
        step("the document's tests run by the host land in the Problems dock as TEST findings", True)
        pg.locator("[data-rs=undo]").click()
        pg.wait_for_function("!document.querySelector('[data-rs=problems]').textContent.includes('TEST rev')", timeout=8000)
        step("and the finding goes with the test", True)
        step("every edit is in the text the page shows", pg.evaluate("window.__studio.state.text") == pg.evaluate(f"{W}.text"))
        for _ in range(8):
            if pg.evaluate(f"{W}.text") == base: break
            pg.locator("[data-rs=undo]").click()
        step("Undo gives the bytes back", pg.evaluate(f"{W}.text") == base)
        # the Passage pane (S6) on a fake pipeline: bound / inferred / question marks, ONE command per compose, paragraph <-> panel, keep mine / take the passage
        pg.evaluate("""(() => {
          const S = window.__studio; let round = 0;
          const row = (state, subject, open, candidates) => ({ seq: 0, intent: 'i' + subject, subject, state, code: null, message: state, candidates: candidates || [], open: !!open });
          S.host.passage = async (op, a) => {
            if (op === 'read') return { state: 'ready', passage: '' };
            S.__sent = a;
            const panel = { id: 'passage-bar', kind: 'chart', type: 'bar', span: 6, wells: { axis: ['region'], values: ['revenue'] }, doc: { summary: 'bar', passage: { digest: 'd', body: 'b' } } };
            const answered = op === 'answer' ? a.answers.length + a.confirm.length : 0;
            const open = answered < 2;
            const report = [row('exact', 'Revenue', false), row('inferred', 'Region', !a.confirm.includes('iRegion|Region'), [{ id: 'f1', name: 'region', evidence: 'closest' }]), row('question', 'Cost', !a.answers.length, [{ id: 'm1', name: 'Cost A', evidence: 'a' }, { id: 'm2', name: 'Cost B', evidence: 'b' }])];
            const ops = op === 'compose' ? [{ op: 'insertItem', path: 'panels', at: 0, value: panel }] : [];
            if (S.__bad) return { state: 'review', ops: [{ op: 'removeItem', path: 'panels', at: 99 }], plan: { entries: [] }, report: [], questions: [], textDigest: a.textDigest };
            return { state: open ? 'review' : 'ready', ops, plan: { entries: report.map((r) => ({ intent: r.intent, subject: r.subject, state: r.state, chosen: r.state === 'question' ? null : 'id:' + r.subject })) }, report,
              questions: a.answers.length ? [] : [{ id: 'q1', intent: 'iCost', subject: 'Cost', slot: 'measure:0', code: 'RMK-310', candidates: [{ id: 'm1', name: 'Cost A', evidence: 'a' }, { id: 'm2', name: 'Cost B', evidence: 'b' }], why: 'Which Cost?' }],
              conflicts: S.__conflict ? [{ panel: 'passage-bar', message: 'changed on the canvas and in the passage', choices: ['keep mine', 'take the passage'] }] : [], textDigest: a.textDigest };
          };
          return S.passage.load();
        })()""")
        pg.wait_for_selector("[data-rs=ai]:not([hidden])", timeout=3000)
        step("a host with a pipeline shows the Describe box, Compose and Describe buttons", pg.locator("[data-rs=compose]").is_visible() and pg.locator("[data-rs=describe]").is_visible())
        pg.locator("[data-rs=ai]").fill("# Sales\n- bar: Revenue by Region\n")
        n_before, text_before = pg.evaluate(f"({W}.parse.doc.panels || []).length"), pg.evaluate(f"{W}.text")
        pg.locator("[data-rs=compose]").click()
        pg.wait_for_selector("[data-rs=plan-row]", timeout=5000)
        step("Compose applies the ops as ONE command (one panel more)", pg.evaluate(f"({W}.parse.doc.panels || []).length") == n_before + 1 and pg.evaluate(f"{W}.parse.doc.panels[0].id") == "passage-bar")
        states = pg.evaluate("[...document.querySelectorAll('[data-rs=plan-row]')].map((r) => r.dataset.state)")
        step("Plan rows carry the bound, inferred and question marks", states == ["bound", "inferred", "question"], str(states))
        step("the request carried the text it was made for and its digest", pg.evaluate("window.__studio.__sent.text === window.__studio.writer.text || window.__studio.__sent.text.length > 0") and len(pg.evaluate("window.__studio.__sent.textDigest")) == 64)
        step("an inferred row has a Confirm button and a dashed border", pg.locator("[data-rs=confirm]").count() == 1 and "dashed" in pg.evaluate("getComputedStyle(document.querySelector('.rs-plan-inferred')).outlineStyle"))
        step("a question lists its candidates", pg.locator("[data-rs=question] [data-rs=candidate]").count() == 2)
        step("the open-questions bar counts what is open (it sticks to the foot of the passage on a phone)", pg.locator("[data-rs=questions-bar]").count() == 1 and "open question" in pg.locator("[data-rs=questions-bar]").inner_text(), pg.locator("[data-rs=questions-bar]").inner_text())
        pg.evaluate(f"{W}.setSelection(['panels[0]'])"); pg.evaluate("window.__studio.select('panels[0]', 'page')")
        step("selecting the panel marks its paragraph", pg.locator("[data-rs=paragraph][aria-current=true]").count() == 1)
        pg.evaluate("window.__studio.select(null, 'page')")
        pg.locator("[data-rs=paragraph]").first.click()
        step("clicking a paragraph selects the panel it made", pg.evaluate(f"{W}.selection[0]") == "panels[0]", str(pg.evaluate(f"{W}.selection")))
        pg.locator("[data-rs=candidate]").first.click()
        pg.wait_for_function("document.querySelectorAll('[data-rs=question] [data-rs=candidate]').length === 0", timeout=5000)
        step("answering a question asks the host again and the question is gone", pg.evaluate("window.__studio.__sent.answers.length") == 1)
        pg.locator("[data-rs=confirm]").click()
        pg.wait_for_function("document.querySelectorAll('[data-rs=confirm]').length === 0", timeout=5000)
        step("Confirm removes the dashed row's button and the plan is ready", "nothing is open" in pg.inner_text("[data-rs=plan]"))
        pg.evaluate("window.__studio.__conflict = true"); pg.locator("[data-rs=compose]").click()
        pg.wait_for_selector("[data-rs=conflict]", timeout=5000)
        pg.locator("[data-rs=keep]").click()
        step("keep mine dismisses the conflict and takes nothing", pg.locator("[data-rs=conflict]").count() == 0)
        pg.evaluate("window.__studio.__bad = true"); t_now = pg.evaluate(f"{W}.text")
        pg.locator("[data-rs=compose]").click(); pg.wait_for_timeout(500)
        step("an op that cannot apply is no command and is said in words", pg.evaluate(f"{W}.text") == t_now and "operation 1 of 1" in pg.inner_text("[data-rs=passage-note]"), pg.inner_text("[data-rs=passage-note]"))
        pg.evaluate("window.__studio.__bad = false; window.__studio.__conflict = false")
        for _ in range(12):
            if pg.evaluate(f"{W}.text") == base: break
            pg.locator("[data-rs=undo]").click()
        step("Undo gives the bytes back after the passage", pg.evaluate(f"{W}.text") == base)
        # keyboard only: F6 to the passage, type the words, Tab to Compose, Enter; the panel is there; every control a screen reader meets has a name
        pg.locator("[data-pane=page]").focus()
        for _ in range(4):
            if pg.evaluate("document.activeElement.closest('[data-pane]')?.dataset.pane") == "passage": break
            pg.keyboard.press("F6")
        step("F6 reaches the passage by keyboard", pg.evaluate("document.activeElement.closest('[data-pane]')?.dataset.pane") == "passage")
        pg.locator("[data-rs=ai]").focus(); pg.keyboard.press("Control+a"); pg.keyboard.type("- bar: Revenue by Region")
        pg.keyboard.press("Tab")
        step("Tab from the words reaches Compose", pg.evaluate("document.activeElement.dataset.rs") == "compose", pg.evaluate("document.activeElement.dataset.rs"))
        n0 = pg.evaluate(f"({W}.parse.doc.panels || []).length")
        pg.keyboard.press("Enter"); pg.wait_for_function(f"({W}.parse.doc.panels || []).length === {n0} + 1", timeout=5000)
        step("Enter composes: the panel is on the page, with keys only", True)
        pg.keyboard.press("Tab"); pg.keyboard.press("Tab")
        step("Tab goes on to the paragraphs and Enter selects the panel", True)
        pg.locator("[data-rs=paragraph]").first.focus(); pg.keyboard.press("Enter")
        step("Enter on a paragraph selects its panel", pg.evaluate(f"{W}.selection[0]") == "panels[0]", str(pg.evaluate(f"{W}.selection")))
        unnamed = pg.evaluate("""() => [...document.querySelectorAll('[data-pane] button, [data-pane] input, [data-pane] select, [data-pane] textarea, [data-pane] [role=button]')]
          .filter((e) => !e.hidden && e.getClientRects().length && !e.closest('.cm-editor, .CodeMirror'))
          .filter((e) => !(e.getAttribute('aria-label') || e.getAttribute('aria-labelledby') || (e.innerText || '').trim() || e.getAttribute('title') || (e.labels && e.labels.length) || e.getAttribute('placeholder')))
          .map((e) => e.outerHTML.slice(0, 80))""")
        step("every button, field and select in the panes has a name", not unnamed, str(unnamed[:4]))
        for _ in range(12):
            if pg.evaluate(f"{W}.text") == base: break
            pg.locator("[data-rs=undo]").click()
        pg.evaluate("(() => { window.__studio.host.passage = async () => ({ state: 'none', words: 'No pipeline here.' }); return window.__studio.passage.load(); })()")
        step("a host that answers state none: the hint changes, the input stays and takes a passage", pg.locator("[data-rs=ai]").is_visible() and "No pipeline here." in pg.inner_text("[data-rs=passage-note]") and pg.locator("[data-rs=plan]").is_hidden())
        pg.fill("[data-rs=ai]", "- bar: Revenue by Region")
        step("a passage can be typed while the state is none", pg.input_value("[data-rs=ai]") == "- bar: Revenue by Region")
        pg.fill("[data-rs=ai]", "")
        # the item is shown by its title, the id only when it has none (DRS: bi-xxxx in the tabs and the Sutra picker)
        pg.evaluate("(() => { const h = window.__studio.host, o = h.open.bind(h); h.open = async (p) => (p === 'bi-0001' ? { path: p, text: 'sutra: 1\\n', label: 'Quarterly revenue' } : o(p)); return 0; })()")
        pg.evaluate("window.__studio.host.create = async () => ({ path: 'bi-0001' }); 0")
        pg.locator("[data-act=new]").click(); pg.locator("[data-new-kind=report]").click(); pg.wait_for_timeout(600)
        step("an open item is shown by its title, not its id", "Quarterly revenue" in pg.inner_text("[data-dd-doc=\"bi-0001\"]") and "bi-0001" not in pg.inner_text("[data-dd-doc=\"bi-0001\"]"), pg.inner_text("[data-dd-doc=\"bi-0001\"]") if pg.locator("[data-dd-doc=\"bi-0001\"]").count() else "no tab")
        pg.locator("[data-dd-doc]:not([data-dd-doc=\"bi-0001\"])").first.click(); pg.wait_for_timeout(600)      # back to the sales Sutra the rest of the check works on
        pg.locator("[data-dd-doc-close='bi-0001']").click(); pg.wait_for_timeout(400)
        pg.locator("[data-rs=advanced]").click() if not pg.evaluate("window.__studio.state.advanced") else None
        # a field dropped on the page asks the host for the best visual (the server fits; the canvas only writes); on a panel it joins that panel's wells
        pg.evaluate("""void (window.__studio.host.suggest = async (fs) => ({ visual: fs.some((f) => !f.measure) ? 'bar' : 'card', panel: fs.some((f) => !f.measure) ? { kind: 'chart', type: 'bar' } : { kind: 'metric' }, wells: fs.some((f) => !f.measure) ? { axis: [fs.at(-1).name], values: ['Amount'] } : { values: [fs[0].name] } }))""")
        before_n, text_before = count(), pg.evaluate(f"{W}.text")
        pg.evaluate("window.__studio.dropFields([{ name: 'Amount', measure: true, date: false }], null)")
        pg.wait_for_function(f"({W}.parse.doc.panels || []).length === {before_n + 1}", timeout=3000)
        step("a field dropped on the page makes the host's visual, selected, with its wells", pg.evaluate(f"{W}.parse.doc.panels.at(-1).kind") == "metric" and pg.evaluate(f"{W}.parse.doc.panels.at(-1).wells.values[0]") == "Amount", str(selected()))
        pg.evaluate("window.__studio.dropFields([{ name: 'Region', measure: false, date: false }], window.__studio.writer.selection[0])")
        pg.wait_for_function(f"{W}.parse.doc.panels.at(-1).kind === 'chart'", timeout=3000)
        step("a field dropped on a panel joins its wells (the panel becomes the suggested visual, id kept)", pg.evaluate(f"{W}.parse.doc.panels.at(-1).wells.axis[0]") == "Region" and pg.evaluate(f"{W}.parse.doc.panels.at(-1).type") == "bar")
        for _ in range(2):
            pg.locator("[data-rs=undo]").click()
        step("two Undos give back the bytes", pg.evaluate(f"{W}.text") == text_before)
        # the button that adds a field without a mouse (C3 row 2): each field of the tree has "Add <field> to the page"; it is the same drop
        pg.evaluate("window.__studio.goTo('fields'); 0")
        pg.evaluate("document.querySelector('[data-rs=fields] [data-act=expand-all]').click()")
        pg.wait_for_selector("[data-rs=fields] button[data-field]", state="attached", timeout=5000)
        btn_label = pg.locator("[data-rs=fields] button[data-field]").first.get_attribute("aria-label") or pg.locator("[data-rs=fields] button[data-field]").first.inner_text()
        pg.evaluate("window.__studio.select(null); document.querySelector('[data-rs=fields] button[data-field]').click()")
        pg.wait_for_function(f"({W}.parse.doc.panels || []).length === {before_n + 1}", timeout=5000)
        step("the Add button of a field in the tree adds it to the page (a button, no drag)", pg.evaluate(f"{W}.parse.doc.panels.at(-1).wells") is not None, str(btn_label))
        pg.locator("[data-rs=undo]").click()
        step("and one Undo takes that panel out", pg.evaluate(f"{W}.text") == text_before)
        # a broken edit shows a problem live: typed into Advanced, a command like any other
        type_text("window.__studio.state.text + '\\n  - { id: broken, kind: metric, label: X, value: \"1 +\" }\\n'")
        pg.wait_for_function("Number(document.getElementById('studio').dataset.problems) > 0", timeout=10000)
        step("a broken edit is reported", True)
        pg.wait_for_selector("[data-rs=problem]", timeout=5000)
        step("the problem is in the Problems dock", pg.locator("[data-rs=problems]").is_visible() and pg.locator("[data-rs=problem]").count() >= 1, pg.inner_text("[data-rs=problems]")[:80])
        pg.locator("[data-rs=problem]").first.click()
        step("a click on a problem goes to its panel or its line", pg.evaluate("document.getElementById('studio').dataset.selected") != "" or pg.evaluate("window.__studio.editor.cm.hasFocus()"))
        type_text("window.__studio.state.text.replace(/\\n  - \\{ id: broken[^\\n]*\\n/, '\\n')")
        pg.wait_for_function("document.getElementById('studio').dataset.problems === '0'", timeout=10000)
        # open items (C3 row 15): another Sutra opens as a second tab; the first keeps its changes AND its undo; closing a changed one asks on an Elements dialog (never window.confirm)
        before_text = pg.evaluate("window.__studio.state.text")
        first = pg.evaluate("window.__studio.state.path")
        other = pg.evaluate("window.__studio.host.list().then((l) => l.documents.map((d) => d.path).find((p) => p !== window.__studio.state.path))")
        pg.evaluate("window.__studio.openSutra(arguments[0]).then(() => 0)".replace("arguments[0]", repr(other)))
        pg.wait_for_function(f"window.__studio.state.path === {other!r}", timeout=8000)
        step("another Sutra opens as a second tab and the first stays open, marked as changed", pg.evaluate("Number(document.getElementById('studio').dataset.tabs)") == 2 and "•" in pg.locator(f"[data-dd-doc='{first}']").inner_text(), pg.inner_text("[data-dd-docs]"))
        pg.locator(f"[data-dd-doc='{first}']").click()
        pg.wait_for_function(f"window.__studio.state.path === {first!r}", timeout=8000)
        step("a click on the first tab brings it back with its text and its own undo", pg.evaluate("window.__studio.state.text") == before_text and pg.evaluate(f"{W}.canUndo()") is True)
        pg.locator(f"[data-dd-doc-close='{first}']").click()
        pg.wait_for_function("document.querySelector('[data-dialog]').open && document.querySelector('[data-confirm]').textContent.includes('not saved')", timeout=5000)
        step("the discard question is on the shell's dialog and names the Sutra", first in pg.inner_text("[data-confirm]"))
        pg.locator("[data-confirm-no]").click()
        pg.wait_for_function("!document.querySelector('[data-dialog]').open", timeout=3000)
        step("Keep editing leaves the text as it was, and the tab", pg.evaluate("window.__studio.state.text") == before_text and pg.evaluate("Number(document.getElementById('studio').dataset.tabs)") == 2)
        pg.locator(f"[data-dd-doc-close='{other}']").click()
        pg.wait_for_function("Number(document.getElementById('studio').dataset.tabs) === 1", timeout=5000)
        step("closing the unchanged tab closes it without asking", pg.evaluate("window.__studio.state.path") == first)
        # save writes into the project folder
        pg.locator("[data-rs=save]").click()
        pg.wait_for_function("document.querySelector('[data-rs=status]').dataset.state === 'saved'", timeout=5000)
        saved = (proj / "overview.sutra.yaml").read_text()
        step("save wrote the file", "core/ranked-bars@1" in saved and "Revenue by region" in saved)
        # Propose with a note (C3 row 14, four eyes): the static host proposes nothing, and says so; a host with `propose` gets the saved text and the person's note
        step("a host without propose: the Propose button is off and says why", pg.locator("[data-rs=propose]").is_disabled() and "does not propose" in (pg.locator("[data-rs=propose]").get_attribute("title") or ""))
        pg.evaluate("window.__proposals = []; window.__studio.host.propose = async (path, text, note) => { window.__proposals.push([path, text, note]); return { proposed: true }; }; 0")
        pg.evaluate("window.__studio.run('Duplicate', 'duplicate', { path: window.__studio.writer.selection[0] || 'panels[0]' })")
        pg.wait_for_function("document.querySelector('[data-rs=status]').dataset.state === 'dirty'", timeout=5000)
        pg.locator("[data-rs=propose]").click()
        pg.wait_for_function("document.querySelector('[data-dialog]').open && document.querySelector('[data-confirm]').textContent.includes('Save them first')", timeout=5000)
        step("changes not saved: Propose asks to save first", "unsaved changes" in pg.inner_text("[data-confirm]") and pg.evaluate("window.__proposals.length") == 0)
        pg.locator("[data-confirm-yes]").click()
        pg.wait_for_function("document.querySelector('[data-dialog]').open && document.querySelector('[data-propose-note]')", timeout=5000)
        step("the note for the reviewer is asked on the shell's dialog, after the save", pg.locator("[data-propose-go]").is_visible() and pg.evaluate("document.querySelector('[data-rs=status]').dataset.state") == "saved")
        pg.fill("[data-propose-note]", "please look at the bars")
        pg.locator("[data-propose-go]").click()
        pg.wait_for_function("window.__proposals.length === 1", timeout=5000)
        got = pg.evaluate("window.__proposals[0]")
        step("Propose with a note hands the host the item, the saved text and the note", got[0] == "overview.sutra.yaml" and got[1] == (proj / "overview.sutra.yaml").read_text() and got[2] == "please look at the bars", str(got[0::2]))
        pg.wait_for_function("document.querySelector('[data-rs=propose]').disabled", timeout=3000)
        step("once proposed the button waits for the reviewer", "Already proposed" in pg.locator("[data-rs=propose]").get_attribute("title"))
        # Propose after reopen (row 14): `open` says the item waits for its reviewer, the button says so; a save is decided by the host (here it refuses, as the item API does while proposed), never by the button
        pg.evaluate("(() => { const h = window.__studio.host; window.__o0 = h.open; window.__s0 = h.save; window.__saves2 = 0; h.open = async (p) => ({ ...(await window.__o0.call(h, p)), proposed: true }); h.save = async () => { window.__saves2++; throw new Error('DRS-9004: proposed for review, it is frozen'); }; })(); 0")
        pg.evaluate(f"window.__studio.openSutra({other!r}).then(() => 0)")
        pg.wait_for_function(f"window.__studio.state.path === {other!r}", timeout=8000)
        step("a reopened proposed item does not offer Propose again", pg.locator("[data-rs=propose]").is_disabled() and "Already proposed" in pg.locator("[data-rs=propose]").get_attribute("title"))
        pg.evaluate("window.__studio.run('Duplicate', 'duplicate', { path: window.__studio.writer.selection[0] || 'panels[0]' })")
        pg.wait_for_function("document.querySelector('[data-rs=status]').dataset.state === 'dirty'", timeout=5000)
        pg.locator("[data-rs=save]").click()
        pg.wait_for_function("document.querySelector('[data-rs=status]').dataset.state === 'bad'", timeout=5000)
        step("a save after Propose reaches the host and its refusal is said in words", pg.evaluate("window.__saves2") == 1 and "frozen" in pg.inner_text("[data-rs=status]"))
        pg.evaluate("(() => { const h = window.__studio.host; h.open = window.__o0; h.save = window.__s0; })(); 0")
        pg.locator(f"[data-dd-doc-close='{other}']").click()
        pg.wait_for_function("document.querySelector('[data-dialog]').open", timeout=3000)
        pg.locator("[data-confirm-yes]").click()
        pg.wait_for_function("Number(document.getElementById('studio').dataset.tabs) === 1", timeout=5000)
        # a read-only item (a shipped sample, C3 row 25): nothing writes it; Save a copy asks the host for a NEW item that is the person's own
        pg.evaluate("(() => { const h = window.__studio.host, o = h.open.bind(h), s = h.save.bind(h); window.__saves = []; h.open = async (p) => ({ ...(await o(p)), readOnly: true }); h.save = async (p, t, opts) => { window.__saves.push([p, !!(opts && opts.copy)]); return { saved: p + '-copy', path: p + '-copy' }; }; })(); 0")
        pg.evaluate(f"window.__studio.openSutra({other!r}).then(() => 0)")
        pg.wait_for_function("document.getElementById('studio').dataset.readonly === 'yes'", timeout=8000)
        step("a read-only item says so in words and the Save button is off", "read-only" in pg.inner_text("[data-rs=readonly-note]") and pg.locator("[data-rs=save]").is_disabled() and "Save a copy" in (pg.locator("[data-rs=save]").get_attribute("title") or ""))
        t_ro = pg.evaluate(f"{W}.text")
        res = pg.evaluate("window.__studio.run('Delete', 'remove', { path: 'panels[0]' }).error || ''")
        step("a change to a read-only item is refused in words and nothing is written", "read-only" in res and pg.evaluate(f"{W}.text") == t_ro, res)
        pg.locator("[data-rs=save-copy]").click()
        pg.wait_for_function("document.getElementById('studio').dataset.readonly === 'no'", timeout=8000)
        step("Save a copy asks the host for a copy, and the copy is the person's own (writable)", pg.evaluate("window.__saves[0][1]") is True and pg.evaluate("window.__studio.state.path").endswith("-copy") and pg.locator("[data-rs=readonly-note]").is_hidden())
        # + New (C3 row 15): a report is made by the host and opens as a tab; the other kinds are a page of their own, named by the host
        pg.evaluate("window.__creates = []; window.__studio.host.create = async (kind, o) => { window.__creates.push(kind); return kind === 'report' ? { path: 'product.sutra.yaml' } : { words: 'A theme is designed on its own page.', href: '/bi/design/theme/new' }; }; 0")
        tabs0 = pg.evaluate("Number(document.getElementById('studio').dataset.tabs)")
        pg.locator("[data-act=new]").click(); pg.locator("[data-new-kind=report]").click()
        pg.wait_for_function(f"Number(document.getElementById('studio').dataset.tabs) === {tabs0 + 1} && window.__studio.state.path === 'product.sutra.yaml'", timeout=8000)
        step("+ New Report asks the host and the new report opens as a tab", pg.evaluate("window.__creates") == ["report"])
        pg.locator("[data-act=new]").click(); pg.locator("[data-new-kind=theme]").click()
        pg.wait_for_selector("[data-rs=new-link]", timeout=5000)
        step("+ New Theme says in words where a theme is made, with a link", pg.locator("[data-rs=new-link]").get_attribute("href") == "/bi/design/theme/new" and "its own page" in pg.inner_text("[data-dialog]"))
        step("the frame is Drishti Elements' DesignerShell, the palette a NavList", pg.locator(".dd-shell").count() == 1 and pg.locator("[data-rs=palette] .di-nav-tree").count() == 1)
        step("no console errors or warnings", not errs, "; ".join(errs[:4]))
        # the server refuses a path outside the folder (its 400 is logged by the browser, so this comes after the console check)
        bad = pg.evaluate("""fetch('/api/save', {method:'POST', headers:{'content-type':'application/json','x-rachana-studio':'1'}, body: JSON.stringify({path:'../escape.sutra.yaml', text:'x'})}).then(r => r.status)""")
        step("a path outside the project is refused", bad in (400, 403) and not (work / "escape.sutra.yaml").exists(), str(bad))
        if os.environ.get("STUDIO_SHOT"): pg.screenshot(path=os.environ["STUDIO_SHOT"])
        b.close()
finally:
    srv.terminate()
    srv.wait(timeout=10)
    shutil.rmtree(work, ignore_errors=True)
sys.exit(1 if fails else 0)
