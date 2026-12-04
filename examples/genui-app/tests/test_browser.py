# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""One browser test (Playwright): open the app, ask three questions, check the panels paint, the dropdown re-answers from the backend,
the page itself compiled for check_sutra (compiler.server = browser), and there are no console errors and no CSP violations."""
import re
import time

import pytest

playwright = pytest.importorskip("playwright.sync_api", reason="playwright is not installed")

DEEP_TEXT = """(() => { const out = []; const walk = (root) => { for (const n of root.childNodes) {
  if (n.nodeType === 3) { const t = n.textContent.trim(); if (t) out.push(t); }
  else if (n.nodeType === 1) { if (n.tagName === 'STYLE' || n.tagName === 'SCRIPT') continue; if (n.shadowRoot) walk(n.shadowRoot); walk(n); } } };
  const v = document.getElementById('view'); walk(v); return out.join(' | '); })()"""


def deep(page):
    return page.evaluate(DEEP_TEXT)


def wait_for_text(page, pattern, timeout=25):
    end = time.time() + timeout
    text = ""
    while time.time() < end:
        text = deep(page)
        if re.search(pattern, text):
            return text
        time.sleep(0.4)
    raise AssertionError(f"no text matching {pattern!r} in the painted answer: {text[:600]}")


def ask(page, question):
    page.fill("#q", question)
    page.click("#ask-btn")
    page.wait_for_selector("#busy", state="hidden", timeout=60000)
    page.wait_for_selector("#result:not([hidden])")


def test_ask_three_questions_and_the_panels_paint(served):
    from conftest import HAVE_NODE  # noqa: F401
    errors, csp = [], []
    with playwright.sync_playwright() as p:
        browser = p.chromium.launch()
        page = browser.new_page(viewport={"width": 1400, "height": 1000})
        page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
        page.on("pageerror", lambda e: errors.append(str(e)))
        page.add_init_script("document.addEventListener('securitypolicyviolation', e => console.error('CSP ' + e.violatedDirective + ' ' + e.blockedURI));")
        page.goto(served)
        page.wait_for_selector("#ladder .card", timeout=15000)
        assert page.locator("#ladder .card").count() >= 10
        assert "compiler: browser" in page.inner_text("#compiler-chip")          # the mode the server runs in is shown
        page.wait_for_function("document.getElementById('compiler-chip').textContent.length > 0")

        ask(page, "What's the firm's 1-day 99% VaR today?")                     # level 1: one number
        text = wait_for_text(page, r"\d{2},\d{3},\d{3}")
        assert "VaR 99%" in text
        assert page.inner_text("#r-level").startswith("Level 1")

        ask(page, "Give me a VaR dashboard I can filter by entity, desk, book, asset class and date")   # level 5: dropdown filters
        text = wait_for_text(page, r"VaR against limit by desk")
        assert "Legal entity" in text and "Business date" in text and "Limit utilisation by book" in text
        page.locator("[role=combobox][aria-label='Desk']").click()
        page.locator("[role=option]", has_text="Rates").first.click()
        filtered = wait_for_text(page, r"Rates", timeout=25)
        end = time.time() + 20
        while time.time() < end and "FX" in deep(page).split("VaR against limit by desk")[-1][:300]:
            time.sleep(0.4)                                                    # the backend answers the filter: the other desks are gone
        assert "FX" not in deep(page).split("VaR against limit by desk")[-1][:300]

        ask(page, "Why did the Rates desk VaR jump yesterday?")                  # level 10: a full page (1.4 kinds)
        text = wait_for_text(page, r"Biggest contributors to VaR")
        assert "Why VaR" in text and "Scenario P&L" in text

        page.click("#tab-sutra")
        assert page.inner_text("#sutra-src").startswith("rachana: 1.4")
        page.click("#tab-trace")
        trace = page.inner_text("#trace")
        assert "describe_data" in trace and "search_fragments" in trace and "check_sutra" in trace and "publish_ui" in trace
        assert "the page compiled on the vendored Rachana bundle" in trace         # compiler.server = browser: the verdict came from this page
        browser.close()
    assert not errors, errors
