<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Console screens: five screens as an evaluation corpus

Five hand-coded screens of the Drishti console, each as a task for a generated application plus a selector adaptor that lets the screen's own browser
tests drive the generated one. **Offline only:** no screen is replaced, switched or edited, and a generated look-alike is never shipped.

| File | What |
|---|---|
| `tasks.jsonl` | one task per screen: the ask, tables (names and types, never rows), action contracts (`published: false` = not yet a contract), the ids the adaptor relies on, features, scenario, line weights, `expected_by_reading` (a judgment of the share reachable at level 1.12), known gaps |
| `adaptors/` | hand selector to generated selector, the console tests that drive the screen, and what has no counterpart |
| `screens.py` | loader and checks (`validate_set`) |

## What is reported

Three numbers per screen (`screens.score`): whether it **counts**; **tests passed / listed**; **features with a passing test / asked**. Later targets
use the last two. `expected_by_reading` is printed beside the measured figures, never instead of them. Every row says **ids given in the task**: the
model is told the panel, control and action names, which a real brief does not do.

A screen counts when the generated application is checked whole, passes the screen's listed tests through its adaptor, passes the layout walk, the
accessibility check and the phone run, and needed no hand edit. A feature without a test is not measured, never passed.

Before a run, `preflight` compares each task's tables with what the test stack offers: a screen whose tables are not offered is "not runnable", not 0.

In an adaptor, `gaps` is what an application should have and cannot (it fails); `outside` is the console shell's or another screen's (excluded and
listed, never a failure or a pass); `differs` is done the application's way. `Unmapped` is a defect of the adaptor, fixed before any score is read.
Index = screens that count / screens, also weighted by `weight` lines.

The adaptors were written by reading the tests and the painter's DOM writer (Elements 5.1 sources); the run proves or corrects them. The runner that
wraps a browser page with an adaptor, serves the generated application against the tests' stand-in data, and rewrites `wait_for_function`
predicates to start from `JS_ROOT` belongs to the run and is not here yet.

This task shape is a third document beside the brief and the plan. It is for the baseline on the toolchain that has no brief only: a later step writes the
corpus as Design Brief 3 with `reference:`, and these files are retired then, not extended.
