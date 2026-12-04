<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Drishti GenUI Sample

A standalone, full-featured sample of **generative UI**: you ask a risk or banking question, a (mock) agent assembles a **Sutra** (a Rachana
screen description) with five MCP tools, checks it, publishes it, and the page **paints a working dashboard**: charts, tables, drop-down
filters, drills, a live monitor, written explanations. Everything is synthetic. No model, no network, no Drishti server: FastAPI, plain
JavaScript, and the vendored Rachana and Drishti Elements libraries.

```
question --> mock agent (planner) --JSON-RPC--> mock MCP server (/mcp)
                                                 describe_data, search_fragments, get_fragment, check_sutra, publish_ui
                                                      |  publishes a BOARD: the Sutra + where its tables are read from
board page / <rachana-view> <--SSE-- board store     |
      |  compiles + paints the Sutra (vendored Rachana bundle + Elements painter)
      +--- Data Protocol (/rdp/data) ---> backend views: every figure is computed here, per filter, by the server
```

The page computes nothing: a drop-down is a Sutra **control**; its value is sent to the backend as a filter and every table is answered
again. A click on a bar sets a control the same way (cross-filtering). Rows never pass through the agent: `publish_ui` is given table
**sources**, and the page reads the rows itself.

## Run

```bash
pip install -r requirements.txt     # fastapi, uvicorn, pyyaml, jsonschema (already there? skip it)
python run.py                       # http://127.0.0.1:8765/     --port 9000, --host, --compiler v8|browser|auto
```

Settings are in `config.yaml` (product name, host, port, the mock business date, the seed, `compiler.server`); `GENUI_APP_PORT`,
`GENUI_APP_HOST`, `GENUI_APP_AS_OF`, `GENUI_APP_COMPILER_SERVER` override them. The product name and every name on the page come from the config.

## What it shows: the ladder

The start page lists the examples as numbered cards, from one number to a full page. Click one, or type the question in your own words.

| # | Level | Question | What you get | Rachana |
|---|---|---|---|---|
| 1 | One number | What's the firm's 1-day 99% VaR today? | one KPI with its change on the day (`core/key-figure`) | 1.3 |
| 2 | A table | Show me the trades and positions with search and sort | searchable, sortable trade table (`core/data-table`) | 1.3 |
| 3 | A chart | Show VaR history for the last 250 days | one line chart (`core/series-line`) | 1.3 |
| 4 | KPIs, chart, table | How did each desk do today? P&L and top movers | P&L metrics, a bar per desk, a movers table | 1.3 |
| 5 | Drop-down filters | Give me a VaR dashboard I can filter by entity, desk, book, asset class and date | five dropdowns re-answer metrics, trend, ES/VaR by desk, limit use | 1.3 |
| 6 | Cross-filtering | Explore counterparty exposure by rating, sector and country | click a bar to filter the others, heat map, counterparty table | 1.3 |
| 7 | Tabs, drill, actions | Which limits are breached? Let me drill down and act on them | a tab per desk, firm-desk-book drill, acknowledge / raise actions, alert | 1.4 |
| 8 | A card per desk | Give me a card per desk with a status and a commentary | `group` with `each`, `prose`, `alert` | 1.4 |
| 9 | Live monitor | Monitor intraday P&L and limits live | desk monitor ticking over SSE, status chips, filters | 1.3 |
| 10 | A full explain page | Why did the Rates desk VaR jump yesterday? | KPIs, written explanation, bridge, contributors, scenario histogram, risk-factor heat map, trade timeline | 1.4 |
| bonus | Counterparty 360 | Counterparty 360 for ACME Bank | card, PFE profile, collateral, limits, ratings, news (many fragments) | 1.3 |
| bonus | Backtesting | How is the VaR model performing? Show backtesting and stress | exceptions, traffic-light zone, stress table | 1.3 |

Refinements keep working on the same screen: *now only EMEA*, *only the Rates desk*, *show 2026-12-02*, *reset all filters*; the board
repaints in place (a new version over SSE). Questions the agent does not match get a "what I can do" screen.

The **Agent trace** tab shows every tool call with its JSON-RPC request and result, and what the agent said between calls. The **Sutra** tab
shows the source (copy it). **Settings** shows and switches where `check_sutra` compiles, the theme (light, dark, others from the Elements
tokens) and the host actions you triggered (Acknowledge and Raise record a line; nothing else happens).

## The mock MCP server (`app/mcp.py`)

JSON-RPC 2.0 at `POST /mcp`: `initialize`, `ping`, `tools/list`, `tools/call` (batches and notifications too). The five tools are the Rachana
GenUI kit's, with the kit's contracts (`vendor/rachana/kit/schemas/*.json`) and the kit's code behind them (catalogue, checker, boards);
only the data is mocked: `describe_data` answers the bank's tables, `publish_ui` takes `{protocol, table}` sources for `/rdp/data`.

```bash
curl -s localhost:8765/mcp -H 'content-type: application/json' -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'
```

## The mock agent (`app/planner.py`, `app/recipes.py`)

No model. `planner.answer(question)`: (1) deterministic intent matching (weighted regular expressions + word overlap with the example
question); (2) parameters from the words (legal entity or region, desk, book, date, counterparty, rating, sector, country, status, top N);
(3) the same sequence a model would run, each call through the MCP handler and recorded:
`describe_data` -> `search_fragments` per need (with the table shapes) -> `get_fragment` -> assemble the Sutra -> `check_sutra` -> repair
from the problems' `expected` names and check again -> `publish_ui`. Some first drafts carry a deliberate slip (a wrong column or table name) so
the trace shows a failed check and the repair.

**Add an example:** (1) add a view (a computed table) in `app/views.py` with `@view(name, title, columns, dims)`; (2) write a recipe in
`app/recipes.py`: build a `Draft` (controls, data entries with `d.where()`, panels, `b.frag(...)` for fragments from the catalogue), add an
`Example(...)` to `EXAMPLES` with a question, patterns and the tables it needs; (3) `pytest` checks it passes `check_sutra`, compiles and publishes.

**Use a real model instead:** keep `/mcp`, the boards, `/rdp` and the page; replace `planner.answer` with a model that is given `tools/list`
and calls `tools/call` on the same endpoint (any MCP client works), then returns `{board: {id, ...}, sutra, trace}` from `/api/ask`. The tools
refuse what they should (RGK codes) and say which names were expected, so a model repairs the same way the mock does.

## Where the compiler runs

The Sutra compiler is the vendored Rachana JavaScript bundle (TeaVM build). The **browser** always compiles and paints with it. For the
mock MCP's `check_sutra`, **one setting** (`compiler.server` in `config.yaml`, `GENUI_APP_COMPILER_SERVER`, `--compiler`, or Settings):

| Mode | Behaviour |
|---|---|
| `v8` (default) | the bundle runs on V8 through `mini-racer`, as the kit's `drishti_rachana.engine` does. Without `mini-racer` the app still starts, prints `mini-racer not installed: run \`pip install mini-racer\` to compile on the server; falling back to the browser check`, and uses the browser mode |
| `browser` | the server runs only the kit's safety rules (RGK). The open page compiles the Sutra on the vendored bundle and posts the verdict to `/api/compiler/result`; the agent trace shows it and the `check_token` follows from it. With no page open the check is the RGK rules alone (RGK-150 warning) |
| `auto` | `v8` when `mini-racer` is importable, else `browser` |

The header chip shows the mode in use; Settings switches it at run time. Nothing is installed for you.

## Level 1.4 and the painter

Examples 7, 8 and 10 are written at Rachana 1.4 (`group` with `each`, `prose`, `alert`, `row-actions`, a cell's `sub`, tabs, `icon`). The
compiler (vendored) builds them to the specification. The vendored **Drishti Elements 3.6.0-dev painter does not draw some of the 1.4 kinds
yet**: `alert`, `prose` and `group` are drawn by a small stopgap, `static/stopgap-kinds.js` (through Elements' `registerKind`; delete it when
the painter draws them), and a table's `row-actions` and `sub` are **declared in the Sutra but not drawn yet**; the same table offers the same
actions as bulk actions on a multi-selection (`select: multi`), which the painter draws. The library fragments are at level 1.3, and a Sutra uses
fragments of its own level only, so examples that use fragments are written at 1.3. The painter's validator writes console *warnings* for the
kinds it does not know; the page has no console errors.

## Vendored libraries (`vendor/`)

Everything the page loads comes from this folder (no CDN): see [vendor/VENDOR.md](vendor/VENDOR.md) (each item, source, commit, licence).
`vendor/refresh.py --rachana <checkout> --elements <checkout>` re-vendors them mechanically.

## Tests

```bash
pytest                        # from this folder
```

`tests/`: each example's question produces a Sutra that passes `check_sutra`, compiles and publishes; the MCP JSON-RPC contract; the data
endpoints (filters computed on the server, live ticks); both compiler modes (`v8` tests skip with a reason when `mini-racer` is missing; the
`browser` mode runs with a stand-in page); the guard (no reference to Drishti server code or URLs outside `vendor/`, no CDN, no inline script,
headers, size cap); and one Playwright test that opens the app, asks three questions, checks the panels paint, the dropdown re-filters and
there are no console errors or CSP violations. Node.js (used by the tests to stand in for the page's compile) and Playwright with a browser are
needed by those tests only; the application itself needs neither.

Security of the page: strict Content-Security-Policy (`script-src 'self'`, no inline script, no `eval`), every string from the server set with `textContent`.

## Layout

```
run.py  config.yaml  requirements.txt  pytest.ini  LICENSE  README.md
app/        main.py (routes) mcp.py (JSON-RPC) planner.py (agent) recipes.py (examples) sutra.py (Sutra builder) views.py (computed tables, Data Protocol host)
            mockdata.py (synthetic, seeded) compiler.py (v8 / browser / auto) config.py
static/     index.html app.js app.css board.html board.js board-page.js compile-agent.js stopgap-kinds.js
vendor/     drishti-elements/<version>/  rachana/{js,python,kit,libraries,spec}  VENDOR.md  VERSIONS.json  refresh.py
tests/      pytest suite
```
