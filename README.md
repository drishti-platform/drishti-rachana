---
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. Drishti Rachana. Proprietary: see LICENSE.
product: Drishti Rachana
summary: A declarative UI platform - describe a screen in a short YAML Sutra, supply data over the Rachana Data Protocol, get a fast, dense, professional screen painted by Drishti Elements.
language: "rachana: 1 (levels 1.0 to 1.12)"
version: 1.13.0
parts: [specification, conformance suite, Java compiler, JavaScript build, Python package, Data Protocol, live tables, server, CLI, Studio, libraries, GenUI kit for SAJHA, Sutra test set]
runtimes: [JVM (Java 25), Node 20+, browsers, Python 3.10+ on V8]
install-order: [tools, Rachana, Lake, Drishti]  # the platform build order
licence: proprietary (LICENSE); specification and conformance suite under LICENSE-SPEC.md
author: Ashutosh Sinha
---

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="brand/drishti_rachana-logo.svg">
    <img src="brand/drishti_rachana-logo-light.svg" alt="Drishti Rachana" width="300">
  </picture>
</p>

# Drishti Rachana

**Describe a screen. Supply the data. Get a fast, professional UI.** Screens become assembly, not writing.

You write a **Sutra**, a short YAML file in the **Rachana** language that says what a screen shows and where each value comes from.
Rachana compiles it with your data into a **ViewModel** (plain JSON: every title, figure, column and row worked out) and paints it with
**Drishti Elements**: grids, charts, maps, pivots, forms and live updates. A Sutra holds no code and no pixels, so it is safe to review,
to keep in version control and to have an AI assistant write.

```yaml
rachana: 1.2
sutra: sales-overview
version: 1
title: { id: "'Sales overview'" }
data:
  sales: { table: sales, key: [region, product, month] }
panels:
  - { id: revenue, kind: metric, label: Revenue, value: "sum($.sales, 'revenue')", fmt: amount0, span: 3 }
  - { id: by-region, kind: hbar, title: Revenue by region, rows: "group($.sales, 'region', 'revenue')", label: label, value: value, span: 9 }
```

## Version 1.13.0

Rachana 1.13.0 (Drishti s16) compiles language levels 1.0 to 1.13, paints with Drishti Elements 5.3.0 and builds on Drishti Tools 1.3.1. New at level 1.13:

- **Long jobs** with progress (`job:`), **file uploads** (`upload:`), **server notices** (`on: notice`) and **links to another application**.
- **Bulk changes** (`form.bulk`), a **rows field** for line items, and **drag and drop** (`reorder`, `reparent`, moves and drops), also by keyboard.
- **A value shown once** (`once: true` on a write contract): a new access token is shown one time and never kept.
- The cases of every released level (1.0 to 1.13) are frozen (`conformance/1/FROZEN.sha384`): a later edit of a released case fails the build.

## What it is made of

| Part | What it does | Where |
|---|---|---|
| **Specification** | the language (`rachana: 1`, levels 1.0 to 1.12: the four flow kinds `spans`, `sequence`, `thread` and `board` of 1.3, pages, arguments, groups, documents, overlays and route links of 1.4 ([LEVEL-1.4.md](spec/1/LEVEL-1.4.md)), and the live mapping of a data entry and a grid's `row-model` of 1.5 ([LEVEL-1.5.md](spec/1/LEVEL-1.5.md)), and linked brushing (`interact`) and the page clock of 1.7 ([LEVEL-1.7.md](spec/1/LEVEL-1.7.md)), and, at 1.8 ([LEVEL-1.8.md](spec/1/LEVEL-1.8.md)), a chart figure with its own format, the looks of a chart, a map that drills, a box with outliers, a live chart in buckets and table `steps`; framed streaming of a screen ([STREAMING.md](spec/1/STREAMING.md)), a host rule, and the clearer grid layout words of 1.9 ([LEVEL-1.9.md](spec/1/LEVEL-1.9.md)), applications of several pages with flows, what-if and actions at 1.10 ([LEVEL-1.10.md](spec/1/LEVEL-1.10.md)), Elements components at 1.11 ([LEVEL-1.11.md](spec/1/LEVEL-1.11.md)) and sandboxed code panels at 1.12 ([LEVEL-1.12.md](spec/1/LEVEL-1.12.md)), the expression language Rachana-EL, the function catalogue, formats, the translation rules and the ViewModel schema | [SPEC.md](spec/1/SPEC.md) |
| **Data Protocol** | tables as JSON, Arrow or NDJSON rows; paging, filters, grouping, graph sampling and distinct values; live keyed patches over SSE or WebSocket; an in-process bridge | [PROTOCOL.md](spec/1/PROTOCOL.md) |
| **Conformance suite** | cases in fourteen areas under `conformance/1/` (a Sutra plus data in, the exact expected result out), and a generated split run that streams each `sutra` case in frames and checks it against the whole compile; any runtime that passes them is Rachana | [CONFORMANCE.md](conformance/CONFORMANCE.md) |
| **Compiler** | one reference implementation in Java; built for JavaScript (TeaVM); Python runs that bundle on V8; byte-identical answers everywhere | [DESIGN.md](docs/DESIGN.md), [DEVELOPING.md](docs/DEVELOPING.md) |
| **`<rachana-view>`** | compiles and binds a Sutra in the page and paints it with Drishti Elements | `js/packages/rachana` |
| **Live tables, server, CLI, Studio, SDKs** | tables kept current by key and version with guarded edits and approvals; a server over files, JDBC and REST; `rachana new`, `lint`, `preview`, `build`, `studio`, `lib`, `serve`; a visual editor | [IN_YOUR_APP.md](docs/IN_YOUR_APP.md), [WRITING_SUTRAS.md](docs/WRITING_SUTRAS.md) |
| **Libraries** | typed fragments to assemble screens from: ten libraries, 192 fragments (`core` 46, `finance` 57, six banking and genomics domain libraries, `ops` and `ai`); your own with `rachana lib` | [FRAGMENT_LIBRARIES.md](docs/FRAGMENT_LIBRARIES.md), [libraries/core](libraries/core/README.md) |
| **Sutra test set** | `eval/tasks/*.jsonl`: 396 tasks (a prompt, the data it may use and the answers that count, checked by the compiler and by what the view shows) that measure how well a model writes Sutras with the libraries; the same tasks replay byte for byte without a model | [eval/](eval/rachana_eval.py), [GENUI_AGENT_GUIDE.md](docs/GENUI_AGENT_GUIDE.md) |
| **GenUI kit for SAJHA** | MCP tools: nine to write a screen (`describe_data`, `search_fragments`, `get_fragment`, `check_sutra`, `publish_ui`, `describe_links`, and `begin_ui`, `add_panel`, `end_ui` for framed streaming, a screen drawn panel by panel while the agent writes it, [STREAMING.md](spec/1/STREAMING.md)) that let an agent build a checked, live screen from the libraries, and application tools for levels 1.10 to 1.12; rows never pass through the model | [tools/sajha](tools/sajha/README.md), [GENUI_KIT.md](docs/GENUI_KIT.md) |
| **Flask and SPA guides** | the short customer paths: [Rachana in your Flask app](docs/RACHANA_IN_FLASK.md) (wheel, compile a Sutra, the page, strict CSP) and [Rachana in a JavaScript SPA](docs/RACHANA_IN_SPA.md) (npm or browser zip, render, events); the JavaScript facade is experimental at 1.x | [Flask](docs/RACHANA_IN_FLASK.md), [SPA](docs/RACHANA_IN_SPA.md) |

## Ways to use it

| Mode | For | How |
|---|---|---|
| Static | analysts | Sutras plus CSV, JSON or Arrow files; `rachana build` writes a site that needs no backend |
| Embedded | app developers | `<rachana-view>` plus a Sutra inside any web app, on your own Data Protocol endpoint |
| Python app | Flask and FastAPI teams | `drishti_rachana`: mount Sutras, expose tables, stream changes |
| Server | teams | the Rachana server: Sutras over files, databases and REST, live updates, sign-in, edits with approvals |
| Drishti | enterprises | the Drishti product, built on Rachana |

## Install from the checkout

Rachana is installed from this checkout, or from a wheel or jar file you built from it; never from a package registry. There is no `pip install <name>`, `npm install <name>` or Maven Central step.

| Need | Version | For |
|---|---|---|
| JDK | 25 | the Java build, the compiler, the server, the CLI (`java/mvnw` downloads Maven) |
| Node | 20 or later | the JavaScript packages, Studio, the dev server |
| Python | 3.13 (3.10 is the package's minimum) | the Python SDK, the JavaScript bundle build, the conformance runner and the checks |

```bash
python3 tools/js/build_js.py                       # optional: rebuild the compiler bundles (JDK 25); committed copies are in python/src/drishti_rachana/bundle
cd java && ./mvnw clean verify -DskipTests && cd ..   # the jars (server, library tool)
python3 -m pip install -e 'python[v8,flask]'       # the Python package, editable, from this checkout, into the Python you chose
```

Rachana never makes a virtual environment and never installs anything for you. Every build and test command, the IDE launchers and installing a release tag for another product are in [DEVELOPING.md](docs/DEVELOPING.md).

## Five-minute start

```bash
alias rachana="node $PWD/js/packages/rachana-cli/bin/rachana.js"
rachana new my-dash && cd my-dash
rachana lint                                       # 1 file(s), 0 failing problem(s)
rachana preview sutras/overview.sutra.yaml --data data --port 4400    # open http://localhost:4400
rachana build --out site                           # a static site any web server serves
```

Then [the tutorial](docs/TUTORIAL.md) writes a real dashboard, a library, a live table with approvals and a Python app.

## The documents

| Document | For |
|---|---|
| [TUTORIAL.md](docs/TUTORIAL.md) | four hands-on parts: a dashboard from a CSV file, a typed library, a live table with approvals, a live board in Flask |
| [WRITING_SUTRAS.md](docs/WRITING_SUTRAS.md) | the language (layout, controls, forms, recipes, expressions step by step, an annotated example, common mistakes), libraries and `rachana lib`, Studio |
| [RACHANA_KEYS.md](docs/RACHANA_KEYS.md), [PASSAGE.md](docs/PASSAGE.md) | every Sutra key with its level and meaning (generated); the passage of words the Studio turns into a Sutra |
| [PAGES_AT_LEVEL_1_4.md](docs/PAGES_AT_LEVEL_1_4.md) | writing whole pages at language level 1.4: arguments, the page's chrome, groups, documents, overlays, forms, route links, host kinds, reference links; every example checked with `rachana lint` |
| [FRAGMENT_LIBRARIES.md](docs/FRAGMENT_LIBRARIES.md) | the ten libraries, the `doc` block, recipes, the search ranker and its gates, how SAJHA serves the libraries to agents |
| [PANEL_KINDS.md](docs/PANEL_KINDS.md) | every panel kind: when to use it, when not, what each option does; row groups and totals |
| [IN_YOUR_APP.md](docs/IN_YOUR_APP.md) | Flask and FastAPI integration, the server, live tables and editing, the Data Protocol in use, the CLI and SDKs |
| [examples/README.md](examples/README.md) | the three runnable examples |
| [SPEC.md](spec/1/SPEC.md) | the normative specification, the translation rules, the ViewModel contract |
| [PROTOCOL.md](spec/1/PROTOCOL.md) | the Data Protocol |
| [CONFORMANCE.md](conformance/CONFORMANCE.md) | the case format, the runner contract, known differences |
| [GENUI_KIT.md](docs/GENUI_KIT.md), [GENUI_ARCHITECTURE.md](docs/GENUI_ARCHITECTURE.md), [AI_GENUI.md](docs/AI_GENUI.md), [GENUI_AGENT_GUIDE.md](docs/GENUI_AGENT_GUIDE.md) | the GenUI kit: the control path and the data path, the architecture, the grammar card for a model, the generated catalogue an agent reads; the plug-in itself is [tools/sajha](tools/sajha/README.md) |
| [DESIGN.md](docs/DESIGN.md) | the design as built: Core and profiles, compiler and runtimes, libraries, live tables, the GenUI boundary |
| [DECISIONS.md](docs/DECISIONS.md) | the decisions behind it |
| [ROADMAP.md](docs/ROADMAP.md) | proposals for later language growth |
| [DEVELOPING.md](docs/DEVELOPING.md) | build and test every runtime, the IDE launchers, the tools |
| `libraries/<name>/README.md` | the fragments of each library, with their parameters |
| [CHANGELOG.md](CHANGELOG.md), [LICENSE-SPEC.md](LICENSE-SPEC.md) | what changed when; the licence of the specification |

## Build and run in the IDE

Every launcher is checked in under `run-configs/` at the repository root (`run-configs/*.run.xml`, named `Rachana: <verb> <what>`), with no bash. Open the **repository root** in IntelliJ IDEA or PyCharm (in IntelliJ link `java/pom.xml` in the Maven tool window); both read the same files, and VS Code reads `drishti-rachana.code-workspace`. The launcher groups are IntelliJ-rachana-build, -test, -check, -run and -install, and PyCharm-rachana-test, -check and -run. Prerequisites, the Windows `PKIX path building failed` fix and the launcher table: [DEVELOPING.md](docs/DEVELOPING.md#build-and-run-in-the-ide).

## Where it fits the Drishti platform

Rachana is the second product of the platform build: Drishti Tools, Drishti Rachana, Drishti Lake, Drishti, in that order, each built against the released tag of the one before, never a branch. Only `rachana-server` uses Drishti Tools (`tools-csv`); the other modules use nothing of it. The install steps are in [DEVELOPING.md](docs/DEVELOPING.md).

Rachana paints with [Drishti Elements](https://github.com/drishti-platform/drishti-elements) (vendored under `js/vendor/drishti-elements/`). Drishti, Drishti Rūpaka (which builds reports and its Studio on Rachana's `rachana-brief` module), the engine kit and the GenUI sample take Rachana as a pinned release. The versions that go together are in the index repository's [COMPATIBILITY.md](https://github.com/drishti-platform/drishti-platform/blob/main/COMPATIBILITY.md).

## Versions that go together

The pair a host pins: a Rachana release, the language level it compiles, the newest ViewModel contract it stamps (a view is stamped only with the
contract its content needs; contracts are append-only), and the Drishti Elements painter it vendors (`js/vendor/drishti-elements/<version>/`). The
Elements version a platform release ships with is in the index repository's `COMPATIBILITY.md`.

| Rachana | Language level | ViewModel contract | Elements vendored |
|---|---|---|---|
| 1.1.0 | 1.2 | 1.2 | 3.3.1 |
| 1.2.0 | 1.3 | 1.3 | 3.4.0 |
| 1.3.0 | 1.4 | 1.4 | 3.5.1 |
| 1.4.x | 1.4 | 1.4 | 3.5.1 |
| 1.5.0 | 1.5 | 1.5 | 3.5.1 |
| 1.6.0 | 1.6 | 1.6 | 3.5.1 |
| 1.7.0 | 1.6 | 1.6 | 3.5.1 |
| 1.8.0 | 1.7 | 1.7 | 4.0.1 |
| 1.9.0 | 1.8 | 1.8 | 4.1.0 |
| 1.10.1 | 1.8 | 1.8 | 4.2.1 |
| 1.10.0 | 1.8 | 1.8 | 4.2.0 |
| 1.11.0 | 1.9 | 1.9 | 5.0.0 |
| 1.13.0 | 1.13 | 1.13 | 5.3.0 |
| 1.12.0 | 1.12 | 1.12 | 5.1.0 |

A Sutra of an older level compiles byte for byte in a later release; a painter older than a view's contract refuses it (`RCH-5004`).

## Licence

Author: Ashutosh Sinha. Proprietary, all rights reserved ([LICENSE](LICENSE)). The specification and the conformance suite (`spec/`,
`conformance/`) are under the permissive [LICENSE-SPEC.md](LICENSE-SPEC.md).

## Rachana fragment libraries

Typed fragments, grouped by domain, built and released with Rachana. Each library is a folder here (`<name>.rachana-lib.yaml`,
`fragments/`, `examples/`, `goldens/`, a generated `README.md`).

| Library | Version | Size | What it holds |
|---|---|---|---|
| [core](libraries/core/README.md) | 1.5.0 | 46 fragments; language 1.9 | Generic screens for any domain - figures, records, tables, basic charts, forms, states and history - as typed fragments. |
| [finance](libraries/finance/README.md) | 1.1.1 | 57 fragments; language 1.9 | Trading, P&L, market risk, limits, counterparty and collateral, market data and funds as typed fragments, in generic terms; every figure arrives as data. |
| [market-risk](libraries/market-risk/README.md) | 1.0.0 | 9 fragments; 1 page recipe; language 1.9 | Risk measures through time, by desk and by driver, backtest exceptions and P&L explain, as typed fragments; every figure arrives as data. |
| [credit-risk](libraries/credit-risk/README.md) | 1.0.0 | 10 fragments; 1 page recipe; language 1.9 | Counterparty exposure, concentration, rating quality, impairment stages and loss parameters as typed fragments; every figure arrives as data. |
| [liquidity](libraries/liquidity/README.md) | 1.0.0 | 7 fragments; 1 page recipe; language 1.9 | Liquidity ratios, the buffer and flows behind them, funding gaps and stress survival as typed fragments in generic banking terms; every figure arrives as data. |
| [treasury](libraries/treasury/README.md) | 1.0.0 | 8 fragments; 1 page recipe; language 1.9 | Interest rate gaps, earnings and value sensitivity, balance sheet, margin and funding maturities as typed fragments in generic banking terms; every figure arrives as data. |
| [regulatory](libraries/regulatory/README.md) | 1.0.0 | 8 fragments; 1 page recipe; language 1.9 | Capital ratios, risk-weighted assets, large exposures, limit breaches and regulatory returns as typed fragments in generic banking terms; every figure arrives as data. |
| [genomics](libraries/genomics/README.md) | 1.0.0 | 35 fragments; 6 page recipes; language 1.9 | Variants, genes, cohorts, samples, association results and call-set quality as typed fragments, for research and clinical-research display only; every figure arrives as data. |
| [ops](libraries/ops/README.md) | 1.0.1 | 7 fragments; language 1.9 | Runs, plans, health, problems, approvals and tasks as typed fragments, in generic terms; every figure arrives as data. |
| [ai](libraries/ai/README.md) | 1.0.1 | 5 fragments; language 1.9 | Conversations, calls, evaluations, answers and their sources as typed fragments, with no product or framework named; every figure arrives as data. |

Ten libraries, 192 fragments, 11 of them page recipes. Each fragment has a full `doc:` block, a minimal and a full example on synthetic data and a golden ViewModel; the six domain libraries also carry a `vocabulary.yaml`. How the libraries are found, described and searched, and how SAJHA serves them to agents: [FRAGMENT_LIBRARIES.md](docs/FRAGMENT_LIBRARIES.md).

Build, test, sign and pack: `python3 tools/libraries/build.py [--update-goldens] [LIBRARY ...]` (after `cd java && ./mvnw clean package -DskipTests`;
the jars come from this repository's build, nothing is installed). The check alone, `tools/libraries/LibCheck.java`, also runs
in the Maven build (`LibrariesCheckTest` in rachana-cli). `rachana studio` offers these libraries by default.

### Adding your own

The libraries here are one source among others, never the only one. Drop a library folder or an `.rlib` into a folder and name it:
`rachana lint|build|studio --libs <path>[,<path>]` (`python -m drishti_rachana lint --libs` too), or `RACHANA_LIBS=<path>[:<path>]`, or
`<project>/rachana_libs`. Nothing in Rachana is modified or rebuilt. A name found twice with different contents is refused with a
problem, never silently shadowed (rename or remove one).

## JavaScript packages

The npm workspace of Drishti Rachana's JavaScript packages (Node 20+). How to use them: [IN_YOUR_APP.md](docs/IN_YOUR_APP.md#command-line-and-sdks).

| Package | npm name | What |
|---|---|---|
| `packages/rachana` | `drishti-rachana` | the compiler bundles (`dist/`, built by `python3 tools/js/build_js.py`), the facade, `<rachana-view>`, the tables of a view over the vendored Elements `rdpSource` (the one Data Protocol wire client: HTTP and the in-process bridge; `src/rdp.js`), the static-files host |
| `packages/rachana-cli` | `drishti-rachana-cli` | the `rachana` command: new, lint, preview, build, studio, lib, serve |
| `packages/rachana-studio` | `drishti-rachana-studio` | Rachana Studio ([guide](docs/WRITING_SUTRAS.md#rachana-studio)) |
| `packages/rachana-electron` | `drishti-rachana-electron` | a placeholder for the Electron host SDK (planned; no code yet) |
| `vendor/drishti-elements/<version>/` | (the pinned painter, copied unchanged) | Drishti Elements, with its SHA-384 manifest |

**One compiler.** The JavaScript compiler is generated from the Java reference (`java/rachana-js`, TeaVM) into `packages/rachana/dist`;
nothing in `js/` re-implements the language. The conformance suite proves the generated JavaScript matches the JVM byte for byte.

Tests: `java/mvnw -f js/pom.xml exec:exec@node-tests` (every `packages/*/test/*.test.mjs` through `node --test`), or the IDE launcher
**Rachana JS Node tests**.

## Python package

**Experimental:** every module of `drishti_rachana` may change in a minor release; the stable
contract is the documents it carries (the ViewModel schemas, the Data Protocol, the conformance case format).

Python package for Drishti Rachana; import name `drishti_rachana`: the engine on V8, `lint`, a Data Protocol host, the
Flask and FastAPI adapters, the protocol types and the conformance runner. How to use it: [IN_YOUR_APP.md](docs/IN_YOUR_APP.md#python)
and the tutorial [A live board in Flask](docs/TUTORIAL.md#part-4-a-live-board-in-flask). It holds no language semantics: no parser, operator table or
formatter: compiling, linting and evaluating run the JavaScript bundle on V8 (`drishti_rachana.engine`).

| Module | What it is |
|---|---|
| `drishti_rachana.protocol` | Data Protocol v1 messages as dataclasses with `to_json` / `from_json`: table schema, rows page, query and filter tree, keyed patch, error. Standard library only. |
| `drishti_rachana.conformance` | the runner of [the runner contract](conformance/CONFORMANCE.md#the-runner-contract): loads and validates case files, runs an `Adapter`, compares (FORMAT 6, 7), writes `results/<runtime>.jsonl` and the summary, exit codes 0/1/2/3. `NoneAdapter` marks every case `unsupported` |
| `drishti_rachana.server`, `.rows_forms`, `.subscription`, `.bridge` | `DataHost`: a framework-neutral Data Protocol v1 host as the JVM reference is (schema, rows, query with the filter tree, sort, cursor paging, `group` with totals, keyed patches, declared schemas with `can` enforced, masked columns, key-ordered stable pages). Rows as JSON, as **Arrow IPC** (the official pyarrow, extra `arrow`; `406` when it is not installed or the table does not declare `arrow`) and as **NDJSON**; the SSE change stream (`GET` or `POST /changes`) with **filtered** (`changes.filter`, PROTOCOL 8.2) and **conflated** (`conflate: {everyMs}`, 8.4) subscriptions and gap frames; `Bridge` answers the in-process bridge incl. `sub`/`unsub`/`msg` and `res.arrow`. `drishti_rachana.testhost` serves it with the test adapter of PROTOCOL 15: `python tools/conformance/protocol_check.py --python` runs the `protocol` cases against it as `--reference` does against the JVM |
| `drishti_rachana.assets` | the browser assets of `<rachana-view>`: the element and modules, the vendored Drishti Elements pack, the runtime bundle (and Apache Arrow JS), looked up in a fixed table (package data in a wheel, `js/` in a checkout; no path is joined from the caller) with their media types |
| `drishti_rachana.adapters.flask`, `.fastapi` | `RachanaBlueprint` / `RachanaRouter`: mount Sutras, `@table(..., schema=)`, `@live`; routes `/`, `/page/<name>` (the page with the real `<rachana-view>`), `/sutras/<name>.sutra.yaml`, `/static/...` (its assets), `/data/...` (the Data Protocol, `/data/changes` GET or POST) |
| `python -m drishti_rachana lint` | compile and lint Sutras on V8 (install `python[v8]` from this checkout): `--format text\|json\|sarif`, `--strict`; each Sutra at the level its `rachana:` key declares (SPEC 2.1); exit 0, 1 on errors, 2 usage |
| `drishti_rachana.cli` | `python -m drishti_rachana conformance run` (Python installs no `rachana` program: that name is the Node CLI) |
| `drishti_rachana.engine` | **Rachana without a JVM** (decision W-1): `Rachana()` runs the JavaScript bundle (A15) on V8 through `mini-racer`: `check(sutra)` compiles and lints (each Sutra at its declared level), `evaluate`, `template`, `format`, `view`, `edit`. The answers are the bundle's, byte-identical to the JVM on every conformance case. Extra `v8`; the bundle is built by `python3 tools/js/build_js.py` into `drishti_rachana/bundle/` |

```bash
pip install -e 'python[conformance]'          # PyYAML + jsonschema to read case files
python -m drishti_rachana conformance run --cases conformance/1 # adapter 'none': every case unsupported, exit 0
python -m drishti_rachana conformance run --adapter mypkg.mod:MyAdapter --only 'el/**'

python3 tools/js/build_js.py                  # the bundles, into drishti_rachana/bundle/
pip install -e 'python[v8]'
python -c "from drishti_rachana.engine import Rachana; print(Rachana().check(open('examples/static-sales/overview.sutra.yaml').read()))"
```

Optional extras: `flask`, `fastapi`, `arrow`, `polars`, `conformance`, `test`. Tests: `python -m pytest -q python/tests`. The live-orders board paints in Chromium: `python3 examples/live-orders/paint_check.py` (flask and playwright installed in your Python) (needs the runtime bundle, `python3 tools/js/build_js.py`).

Copyright (c) 2026 Ashutosh Sinha. Proprietary; see `LICENSE` at the repository root.
