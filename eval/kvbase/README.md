<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# KV-BASE: five console screens as an evaluation corpus

Five hand-coded screens of the Drishti console, each as a task for a generated application plus a selector adaptor that lets the screen's own browser
tests drive the generated one. **Offline only:** no screen is replaced, switched or edited, and a generated look-alike is never shipped.

| File | What |
|---|---|
| `tasks.jsonl` | one task per screen: the ask, tables (names and types, never rows), action contracts (`published: false` = not yet a contract), the ids the adaptor relies on, features, scenario, line weights, the expected share at level 1.12, known gaps |
| `adaptors/` | hand selector to generated selector, the console tests that drive the screen, and what has no counterpart |
| `kvbase.py` | loader and checks (`validate_set`) |

A screen **counts** when the generated application is checked whole, passes the screen's browser tests through its adaptor, passes the layout walk,
the accessibility check and the phone run, and needed no hand edit. A `Gap` is a failed expectation, never a skip; `Unmapped` is a defect of the
adaptor to fix before the score is read. Index = screens that count / screens, also weighted by `weight` lines.

The adaptors were written by reading the tests and the painter; the run proves or corrects them. The runner that wraps a browser page with an adaptor
belongs to the run and is not here yet. A test's `wait_for_function` predicates use `document.querySelector`, which does not reach the painter's
shadow root: the runner rewrites them to start from `JS_ROOT`.
