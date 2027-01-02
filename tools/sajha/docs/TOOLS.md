<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# The GenUI kit's tools

The authority is each tool's definition in [`../schemas/`](../schemas) (SAJHA's tool format: `name`, `description`, `annotations`,
`inputSchema`, `outputSchema`, `metadata`). Every output schema that carries a fragment's doc refers to **one** definition,
`{"$ref": "#/$defs/doc"}`, the `doc` of [spec/1/sutra.schema.json](../../../spec/1/sutra.schema.json) (copied to
`schemas/doc.schema.json` and inlined when the tool loads, so a client receives a schema that stands alone). An agent therefore gets
typed, documented fields in every result. Every tool, its inputs and its answers are listed in [TOOL_REFERENCE.md](TOOL_REFERENCE.md)
(generated); this page says how they are used.

Tables are described everywhere as `{name: {columns: [{name, type}], as?: "rows" | "record"}}`: names and types, **never rows**.

## search_fragments (read-only)

Finds fragments by text (the request's words against name, keywords, summary, use-when, tags, category, description; rarer words
weigh more) **and** by data shape (each table parameter of a fragment against your tables: compatible types, name affinity, coverage
of its required columns; a record table's fields against its value parameters). Deterministic: no embeddings, no model.

```json
{"query": "limit utilisation", "tables": {"limit_use": {"columns": [{"name": "LIMIT_NAME", "type": "text"},
  {"name": "LIMIT_USD", "type": "number"}, {"name": "USED_USD", "type": "number"}, {"name": "OWNER", "type": "text"}]}}}
```
```json
{"results": [{"id": "finance/limit-table@1", "library": "finance", "name": "limit-table", "major": 1,
  "doc": {"summary": "Many limits at once - name, limit, used, headroom and the share used, ...", "use-when": ["..."],
          "avoid-when": ["One limit deserves a panel with history: use finance/limit-gauge."],
          "data": {"table": "rows", "in-words": "One row per limit: name, limit, used and optionally owner.",
                   "sample-row": {"name": "Rates Desk", "limit": 2500000, "used": 1850000, "owner": "Market Risk"}},
          "example": {"use": "finance/limit-table@1", "with": {"rows": {"from": "$.limits", "columns": {"...": "..."}}}},
          "see-also": ["finance/limit-gauge", "finance/risk-hierarchy-tree"], "keywords": ["limits", "utilisation", "..."]},
  "shape": {"tables": {"rows": {"required": true, "columns": {"name": {"type": "text"}, "...": {}}}}, "values": {}},
  "fit": {"coverage": 1.0, "tables": {"rows": {"table": "limit_use", "coverage": 1.0,
          "mapping": {"name": "LIMIT_NAME", "limit": "LIMIT_USD", "used": "USED_USD", "owner": "OWNER"}, "missing": []}}},
  "use": {"use": "finance/limit-table@1", "with": {"rows": {"from": "$.limit_use", "columns": {"name": "LIMIT_NAME",
          "limit": "LIMIT_USD", "used": "USED_USD", "owner": "OWNER"}}}},
  "score": 21.9, "matched": ["keywords:limit", "keywords:utilisation"]}], "count": 1, "categories": ["charts", "..."]}
```

`caution` appears when the request uses words of a fragment's `avoid-when`.

## get_fragment (read-only)

`{"id": "finance/limit-table@1"}` (or `library/name`, or a bare `name` one library has) answers the whole interface: `doc`,
`params` (each with `type`, `required`/`optional`/`default`, `doc`, and a table's `columns`), `slots`, `emits`, `shape`, `use`
(mapped to `tables` when given), `libraries_line` (`finance@1`), `source` (the fragment file) and `example_sutra` (the library's
example on synthetic data). Not found: `{"found": false, "nearest": [...]}`.

## describe_data (read-only)

`{"query": "limits"}` or `{"table": "limit_use"}` answers the tables this user may read: name, title, contract in words, columns with
type, unit, masked and additive flags, a synthetic sample row and `source`. A column that holds ids of a kind carries
`ref: {kind, id?}`, stated by the data host from the same table registry it serves rows from (standalone: `register_table(..., ref=
{"TRADE_ID": {"kind": "trade"}})`; Drishti: the table's schema, per reader). The field is additive; a column without it is not a link.
`id` names the sibling column that holds the id when this column is its label. The model only reads it: it writes no kind.

With `RACHANA_GENUI_STREAM_TOOLS` set and SAJHA 8.22.0 or later with streams on, each allowed SAJHA streaming tool is listed as a live
table: `{name, feed: "sajha-stream", source-kind: "sajha-stream", live: true, key, columns, source: {stream, arguments?}, key-arguments?}`. Tables are
listed in the order to prefer them: `sajha-stream`, then `live-table`, then `snapshot` (every table carries `source-kind`). Describing never opens a
stream.

With `data_sources` set (`RACHANA_GENUI_DATA_SOURCES`: a `kalpana-data.yaml` of SQL and REST tables, standalone backend only), the tables of that
file that are on are listed too, answered from the file: name, title, words, columns (type, unit, scale, label, fmt, masked), `key`, `can` and
`limits`, and `source: {protocol, table}` for `publish_ui`. Never a row, a sample, a distinct value or a count. Each read of such a table is one
audit event `rachana.genui.read` (caller, source, table, columns, the filter's shape without literals, rows, milliseconds, auth mode, service
account, result). Guide: [KALPANA_FIRST_HOUR.md](../../../docs/KALPANA_FIRST_HOUR.md).

## describe_links (read-only)

No inputs. Answers the **link map** of the data host, the same document as `GET {base}/links` of the Data Protocol
(`spec/1/data-protocol/links.json`): `{links: 1, version, base, signIn, kinds: {kind: {address, title}}}`, where `address` is a template of
`{base}`, `{kind}` and `{id}` only. It is for hosts that reach the data only through MCP and for debugging; it is **not** part of
`describe_data`, because the model has no use for addresses. Both backends answer it from one function: standalone from the kinds the
application declared with `drishti_rachana_genui.links.register_link(kind, address, title)` (the base is the board server's address, or
`links.set_base`), Drishti from the server's own map (the setting `drishti.protocol`, default `/rdp/v1`, names the Data Protocol base).
Per reader: a kind this user may not open is absent. Errors are answers: `RGK-180` no token or URL, `RGK-181` unreachable, `RGK-182`
a malformed `drishti.protocol`, Drishti's own `DRS-` codes.

## check_sutra (read-only; counts attempts)

`{"sutra": "<YAML>", "tables": {...}}` answers `{ok, problems, summary, plan, attempt, stop?, engine, sutra_hash, check_token?}`.

* `problems`: SPEC 6.1's shape: `code`, `severity`, `message`, `range.start` (line, column), `path` (JSON Pointer), `expected`
  (valid names, nearest first). At most 25, sorted by position, `more` beyond.
* `plan`: the tables, fragments and libraries the Sutra reads.
* A compiler problem that has a certain repair carries `fix: {edits: [{range, text}]}`: apply the edits (last first) and check again.
* `attempt`: per user and Sutra name; beyond `max` (3) the answer has `stop: true` and `RGK-140` first.
* `engine`: `v8` (the compiler ran, RCH codes), `unavailable` (the V8 extra is missing: `RGK-150`), `not-run` (the kit's own errors
  came first).
* `check_token`: present when `ok`; binds this exact text.

Kit codes (a host's, SPEC 6.2): `RGK-101` too large · `RGK-102` not a Sutra · `RGK-103` too many panels · `RGK-110` a source an agent
may not write (`url:`, a long `rows:`) · `RGK-111` table not offered · `RGK-112` column not in the table (mapped, or read inside a sort or filter source) · `RGK-113` `$.name` no data entry declares · `RGK-120` library not
listed, allowed or installed · `RGK-121` fragment not in the catalogue · `RGK-130` markup or script text · `RGK-131` a `page:` block · `RGK-132` a chrome mode (`page.chrome`) · `RGK-133` `overlays:` or an `open` or `close` effect · `RGK-134` a panel kind that is not Core's (a host kind) · `RGK-135` a link, kind or address the model wrote by hand (`link(...)`, a link mapping with a `kind`, an `href` that is not a literal http(s), mailto or `#` address, an address built from a column): links come only from a column's `ref` · `RGK-136` to `RGK-139` (warnings) a donut of more than 12 slices, a line whose x is not in order, a metric with no `fmt`, a table of more than 20 columns · `RGK-140` too many attempts
· `RGK-150` compiler unavailable. Compiler codes: SPEC 6.2 (`RCH-2071` unknown column, `RCH-2114`..`2118` fragment uses, `RCH-2101`
expressions, ...). The board's own doc block is linted as a warning (`RCH-2093`).

## publish_ui (writes a board)

```json
{"sutra": "<the text that passed>", "check_token": "<from check_sutra>", "title": "Risk mash-up",
 "tables": {"var_by_desk": {"tool": "risk_query", "arguments": {"view": "var_by_desk", "as_of": "2026-11-20"}, "path": "rows"},
            "firm_risk":   {"tool": "risk_query", "arguments": {"view": "firm_risk"}, "path": "rows"}}}
```
```json
{"published": true, "board": "Xz...Ag", "version": 1, "url": "http://risk-genui.example:8765/b/Xz...Ag", "expires_minutes": 1440,
 "tables": {"var_by_desk": {"rows": 6}, "firm_risk": {"rows": 1}}, "fragments": ["finance/var-tiles@1", "core/ranked-bars@1"],
 "summary": "Board Xz...Ag v1: 2 fragments over var_by_desk (6 rows), firm_risk (1 rows)"}
```

A table source is exactly one of `{tool, arguments?, path?}` (a data tool on the allow-list, called as the user), `{protocol,
table?}` (a Data Protocol host on the allow-list; the page reads it), `{stream, arguments?}` (a SAJHA streaming tool on `RACHANA_GENUI_STREAM_TOOLS`:
its state view is read once, as the user; the board says "as of hh:mm:ss, not following", and the result's `tables.<name>.stream` says so too) or
`{rows}` (at most 200 rows the agent wrote). Stream refusals: `RGK-190` not on the allow-list, `RGK-191` too many stream tables, `RGK-192` the feed
has more keys than one answer holds, `RGK-193` the stream could not be read. Refusals come as
`{"published": false, "error": {code, message, table?}}`: `RGK-170` no passing check for this text · `RGK-171` the Sutra does not
fit the tables as fetched (with `problems`) · `RGK-172` board unknown or expired (someone else's is answered the same way) · `RGK-160`/`161` data tool missing
or failed · `RGK-162` data tool not allowed · `RGK-163` no list of rows at `path` · `RGK-164` too many rows · `RGK-165` origin not
allowed · `RGK-166` too many tables · `RGK-167` mixed hand-overs. `board: <id>` publishes a new version of an existing board: its
open pages repaint.

## describe_table (read-only)

`{"table": "limit_use", "board": "<id>"?}` answers `{found, name, title, in-words, columns: [{name, type, ref?, distinct?, empty?}], rows?}`.
It adds to `describe_data` only counts: `describe_data` gives the names and types of every table, never a row; `describe_table` gives one
table's names and types and, with `board` (one of the caller's own that reads the table), adds the row count and, per column, the number of distinct and of empty values.
**Counts only**: no value of any row is answered. An unknown table answers `{found: false, tables: [...]}`. On the Drishti backend the
columns are Drishti's and no counts are given.

## update_dashboard (writes a board)

Use it for a change to a board that is already published: it starts from the board's own Sutra (so an editing operation is enough), keeps
the rows already fetched and checks the result itself. Use `publish_ui` with `board` when you have a new, checked Sutra with its
`check_token` and want the tables fetched again.

`{"board": "<id>", "operations": [{"op": "set-option", "panel": "limits", "option": "span", "value": 12}]}` changes a published board under
its own link; its open pages repaint. Give **one** of `sutra` (the whole new text) or `operations` (the compiler's editing operations,
applied in order), and or `tables` (new sources, as `publish_ui` takes them; omitted, the rows already fetched are kept) or `title`. The
result is checked like a publish, and a refusal changes nothing. The answer holds the new `sutra`, so a later edit starts from it.
Refusals: `RGK-171` the result does not pass the check (with `problems`) · `RGK-172` board unknown or expired (someone else's is answered the same way), or being
streamed · `RGK-175` nothing to change, or both `sutra` and `operations` · `RGK-176` an operation was refused · `RGK-177` operations are not
taken for a Drishti board (send a whole new Sutra as `sutra`).

## begin_ui, add_panel, end_ui (framed streaming; write a board)

The screen is drawn while the agent writes it (spec/1/STREAMING.md). A stream is whole documents, never half of one: `begin_ui` sends the
head, each `add_panel` one panel, `end_ui` ends it. The three tools are served by `drishti_rachana_genui.framed` over Core's `StreamAssembler`
(`drishti_rachana.stream`, the bundle on V8; no streaming logic in the kit). Nothing changes in the Sutra, the fragments or the checks.

```json
{"head": {"rachana": "1.5", "sutra": "limits-board", "version": 1, "libraries": ["finance@1"], "data": {"limit_use": {"table": "limit_use"}}},
 "plan": [{"id": "limits", "title": "Limits"}], "tables": {"limit_use": {"tool": "risk_limits", "path": "rows"}}}
```
`begin_ui` answers `{board, streaming, accepted, state, problems, url}`. The head is a Sutra **without `panels:`** (send `rachana` as text); it is
frozen once it passes the check and the kit's own rules; a head they refuse opens nothing (no board, no op) and is answered with its problems
and `RGK-198`. `tables` are sources as for `publish_ui` (rows are fetched by the kit, never by the model). Then
`add_panel {board, panel}` answers `{accepted, state, problems, held}`: a refused panel changes nothing, its problems name its `place`, `path`
and `expected`, and sending it again with the same `id` replaces the one drawn (three refusals and it is given up; the stream goes on).
`end_ui {board}` compiles the assembled Sutra whole once and answers `{matched, replaced, published, board, version, url, summary, assembled,
problems}`; with the kit's own rules (RGK) passed it settles the board as a normal version. An end the rules refuse answers `accepted: false`
with `RGK-198`, and the readers get `error` then `done`.

- **The kit's rules at every frame.** The generated-Sutra rules of `check_sutra` and `publish_ui` (one rule set, `checker.kit_check`:
  `RGK-101` to `RGK-135`) run on the head before anything is opened, on the head with each panel before the assembler takes it, and on the
  assembled Sutra before the end. A panel they refuse is refused as the compiler's check refuses one (its problems with its `place`, counted in
  the attempts) and nothing of it reaches a reader or a sink (spec/1/STREAMING.md 2).
- **Backends.** The three tools go through the configured backend like the others. `standalone` assembles in the kit; `drishti` streams on
  the server (`POST /api/v1/genui/streams`, `/streams/{board}/panels`, `/streams/{board}/end`): the server assembles with the same
  `StreamAssembler`, compiles every frame as the caller with its own check, answers the problems (never an op), and the end stores the
  caller's board as `POST /boards` does. A Drishti server without the stream routes answers `RGK-194` (compose the whole Sutra,
  `check_sutra`, then `publish_ui`); with AI off on the server nothing new is streamed (`RGK-215`).

- **Session-scoped.** One stream is one assembler under its board's id and its caller; another caller is refused (`RGK-195`), and a second
  stream on an open board is refused (`RGK-196`). The streams are held by `boards.STORE.streams`, beside the boards.
- **Where the ops go.** The problems are the answer to the agent. The ops (`paint`, `skeleton`, `panel-add`/`panel-replace` with `datasets`,
  `error` with `place`, `done`) go to the board's readers as events `stream` of `GET /b/<id>/events` (a reader who opens the page late gets the
  ops so far, `catch-up: true`) and to the sinks a host adds with `framed.add_sink(fn(board_id, ops, step))`. A stream that ends (done, failed,
  timed out) is closed at once: the bundle frees its assembler and the rows it was given. The settled board then arrives as
  the usual event `board`. The standalone page (`spa/`) shows the progress; painting each panel as it arrives is the host's painter
  (Drishti Elements, as the GenUI sample does).
- **Rows of a table the page reads itself.** A host that holds them says them with `framed.set_row_source(fn(name, source) -> rows | None)`: the panel then travels with its dataset, and the board still reads the table itself when it settles.
- **Limits** (settings; the assembler lowers Rachana's by them and never passes them, so never the painter's): `max_panels` 60 (panels drawn,
  each panel of a `use:` counted), `max_attempts` 3, `stream_head_chars` 32768, `stream_panel_chars`
  16384, `max_sutra_bytes` 65536, `stream_quiet_seconds` 30, `stream_total_seconds` 300. A quiet agent ends the stream (`RCH-5043`: `error`
  and `done`) by the kit's timer.
- **Codes.** `RCH-5040` to `RCH-5046` are the assembler's (spec 6). The kit's: `RGK-194` the Drishti server has no stream routes (older than the tools), `RGK-195` no open stream (ended, expired or not yours), `RGK-196`
  a stream is already open on the board, `RGK-197` the compiler on V8 has no streaming (a bundle older than drishti-rachana 1.6.0: use
  `check_sutra` and `publish_ui`), `RGK-198` the head (at `begin_ui`) or the assembled Sutra (at `end_ui`) fails the kit's own rules.
- Tables whose rows the page reads from a Data Protocol host (`{protocol, table}`) stream their panels without datasets; rows held by the kit
  (a data tool or inline rows) travel with the panel.

## The application tools (language levels 1.10 to 1.12)

An application is a folder: `<name>.app.yaml`, its pages (`pages/*.sutra.yaml`), its scenarios (`tests/*.scenario.yaml`) and `app.lock`
(written by the check). Every tool answers as the caller, on both backends alike (the standalone backend in the kit, the Drishti backend
through `/api/v1/genui/...`), and **no answer carries a row**: names, shapes, counts and problems only. Agent-facing errors carry `RCH-` or
`RGK-` codes and a `fix.hint`.

| Tool | Reads or writes | What it answers |
|---|---|---|
| `get_language` | reads | the card: the levels, the layers usable for the caller now (a layer that is off is absent), the offered Elements kinds, the ladder, the limits, the kit codes, whether AI is on |
| `search_elements`, `get_element` | reads | the offered `el.*` kinds (props by class, events, binds, data, alt, the option schema); a kind not offered names its Core construct |
| `describe_actions` | reads | the actions the caller may use: name, words, mode, typed input, `dryRun: true` |
| `describe_app` | reads | the shell, the routes, the rules of an application folder |
| `search_examples` | reads | golden applications by words and family, gated by the caller's layers |
| `check_sutra` with `files` | reads | the folder checked as the caller: problems, `capability`, `version` (content hash), `lock`; `compiled` is stated with `compiled_note` (a check, not an approval) |
| `preview_app` | reads | the check and a headless smoke answer (painting, layout and console are said `not-run`); never shared: the standalone backend keeps it for its author only until it expires, the Drishti backend keeps nothing; content already decided answers that version; refused with AI off (`RGK-215`) |
| `inspect_app` | reads | pages, routes, navigation, state names and types, panels, binds, events, effects of a stored version (a version that no longer reads as a whole application answers `ok: false` with its problems) |
| `diff_app` | reads | the line and capability diff of two versions |
| `propose_app` | writes a draft | stores the checked folder as the caller's draft, the server's rule on both backends: a new name takes no `base`; once a version is approved a draft names a `base` the caller can see (a stale one is refused when a person proposes it); the same content sent again with another `base` rebases the caller's own draft. Content already proposed or approved is never overwritten: the answer is that version with `stored: false` and `exists_note`. Proposing is a person's step: the answer says `proposed: false` and who does it next. No tool deletes: removing a draft is the host's own screen (standalone: `appstore.STORE.delete`, author only, never a decided version; Drishti: the Drafts screen) |
| `drive_app` | needs `genui:drive` | opens a version as a driven session over synthetic rows from the contracts' samples; writes are dry runs of the checks only; a write whose input is an expression the runner cannot read is not sent and not judged. An effect's `when:` is read when it compares two values the runner reads (`==`, `!=`, `null`); a `when` it cannot read, and a click on rows given by an expression, are not judged. The reader holds the caller's permissions (standalone: the card's; Drishti: the server card's `permissions`, none when the server does not say) until a step says `as: a reader with/without ...` |
| `test_app` | needs `genui:drive` | runs the folder's scenarios: `pass`, `fail` or `not-judged` per expectation (`not-judged` never counts as passed; a scenario with nothing judged is not a pass and says `judged: false`) |
| `request_promotion` | Drishti only | asks that an approved version be promoted into a module; the export is a person's (`RGK-218` on the standalone backend) |

Gating: the layers come from `layers` (standalone) or the server's `drishti.genui.layers`; `elements` needs an offered kind, `code` a
sandbox origin and `genui:code`. Kit codes: `RGK-210` the ladder (a Core kind says it), `RGK-211` an element kind not offered here, `RGK-212` a
code panel whose bundle draws without interaction, `RGK-213` a code panel without `why:` or a checked bundle,
`RGK-214` a layer not on the card, `RGK-215` AI off, `RGK-216` the token lacks `genui:drive`, `RGK-217` no such application or version
(or a stale or unseen `base`, or content another person already decided), `RGK-218` promotion needs a Drishti server, `RGK-219` a scenario that cannot run. Application pages answer the lone Sutra's text and link
rules too: `RGK-130` markup, `RGK-134` a host kind, `RGK-135` a link written by hand (`link: {page, args}` is an application's route).
Any file that does not read as YAML (syntax, aliases, repeated or list keys, nesting past 40, a number too large) is `RCH-2001`; dates stay text.

## The build loop (put_brief, plan_app, get_work_order, score_run)

An application is built in a fixed order, and the order lives in the tools, not in the agent that drives them: every answer carries
`next`, the lawful next steps, each with `tool` (empty when a person acts), `by` (`agent` or `person`) and `words`.

```
put_brief ─► [a person approves the brief] ─► plan_app ─► frozen plan ─► get_work_order (one a page) ─► check_sutra(files) ─► …
                                                 └─► problems (the planner again, at most 3) │ needs-mockup (a person picks)
```

The folder's reasons are two files beside the application: `brief.yaml` (`brief: 3`, [`schemas/build/app-brief-3.schema.json`](../schemas/build/app-brief-3.schema.json))
and `plan.yaml` (`app-plan: 1`, [`schemas/build/app-plan-1.schema.json`](../schemas/build/app-plan-1.schema.json)). **Both formats are drafts**: the
brief is the application part of Design Brief 3, and one Design Brief 3 schema (Design Brief 2 unchanged plus this part) will replace the
kit's file; the plan's marker is `app-plan`, so it is never mistaken for a Binding Plan (`plan: 1`). Both are **names and words only**: no
row, no value, no secret (`RGK-110`); a problem names the rule and the place, never the value sent.

| Tool | Reads or writes | What it answers |
|---|---|---|
| `put_brief {folder, brief}` | writes the folder's brief | the brief checked (schema `RGK-260`; limits `RGK-261`: 40 pages, 60 intents a page, 40 acceptance sentences, 300 characters a sentence; data and actions offered to you, `RGK-111`, `RGK-203`: what is not offered goes under `findings`) and stored with its `digest`. `approved` and `shippable` stay false: **a person reads the brief and approves it in the host's screen**; no tool approves, and a sent brief has no key that could say so. The same brief again keeps its approval and plan; a changed brief voids both (`voids`) |
| `plan_app {folder, plan, app}` | freezes the folder's plan | needs the approved brief (`RGK-263`) and its digest in `plan.brief` (`RGK-265`). `app` is the application document's text. Checks: exactly the brief's pages, which are the document's pages; the document's actions are the plan's; every contract offered to you; every page's archetype from the library (`RGK-267`; `archetypes` lists them) or `null` with `mockup:` (status `needs-mockup`, `RGK-268`: a person picks from mock-ups); what a page reads, does, hears, fires, goes to and keeps in state is in the plan and the brief (`RGK-264`); its arguments are the brief's; every acceptance sentence covered (`RGK-269`); its layer on your card, a code page with `why` (`RGK-271`); then the **skeleton** (the document and one stub page a plan page, arguments and tables but no panel, titled by the page id) passes the application check (`RGK-274`). A freeze says `skeleton_proven`: true only when the compiler of application levels compiled the skeleton; false is the host's checks only, and `next` then asks for a compile on an engine before the first work order. A plan with problems freezes nothing; after 3 such plans the planning ends (`RGK-272`). A new freeze names what it voids |
| `get_work_order {folder, page, role}` | reads, counts a round | the frozen plan's slice for one page: file and sutra, archetype (its signature when the archetypes library is in the catalogue), layer, intents, the columns of its tables (name, type, words, label, mask, ref; never a row), its actions' inputs, its arguments, state, events, pages and overlays it may name, the acceptance sentences it covers, the application document (`app_file`), the language card up to its layer, the rules and the budget left. A page not in the plan is `RGK-270` (outside the plan; until `check_sutra` reads the plan, that is checked for the page name only); no frozen plan `RGK-273`. `role`: `page` (6 rounds), then `repair` (3, from the compiler's messages only), then `escalate` (1, the planner); then the page has failed and the application is incomplete (`RGK-272`, also at 400 calls or 30 minutes after the freeze: wall time since the freeze, not model time) |
| `score_run {folder, run}` | reads | the run's row (`columns`, `row`, `tsv`, `header`) for the evaluation's `kalpana-runs.tsv`: run, date, toolchain, task, layer, pages, rounds per page (median, max), repaired pages, escalations, containment refusals, wall seconds. The kit does not see check results yet, so `complete` is `not-judged` (or false when no plan is frozen or a page spent every round, listed in `out_of_rounds`). The columns the kit does not measure (`not_measured`: models, counts, failed pages, first-pass rate, scenarios, accessibility, phone, tokens, hand edits, rewrite-page operations) are empty, never a guessed number; whether an evaluation task counts is the evaluation runner's judgement |

**Evaluation tasks.** A brief with `reference: {screen, tests}` names a hand-built screen whose behaviour is the target of an evaluation. It
needs no approval, plans, gets work orders and scores, and `propose_app` refuses its application (`RGK-262`) for the person who keeps such a
brief. **This is not yet a guarantee**: the mark lives in the kit's memory, so it is lost at a restart or when the folder is evicted (64 a
person), and an application proposed without `put_brief` carries no mark; until the folder check reads `brief.yaml` itself, use it for
standalone and evaluation work only. Clearing `reference:` is a person's decision.

**Approval is the host's.** `build.STORE.approve_brief(owner, folder, digest, approver)` is for the host's own screen: the person whose folder it
is approves the exact brief they read (a changed brief is `RGK-265`; a brief with `reference:` needs and takes none); every approval and
every refused approval is an audit event (`approve-brief`). A changed brief keeps the calls already spent (the budget never starts again). The budgets are
`build.BUDGETS` (plan rounds 3, page rounds 6, repair rounds 3, escalations 1, calls 400, deadline 30 minutes). Every call goes through the
kit's one tool path, so the tool-call log covers the four tools (never a brief's text). Folders are kept in memory per process and per
person (64 a person) and are lost at a restart. **Standalone backend only for now**: the Drishti backend answers `RGK-275` until the server keeps build folders.

## Progress

`check_sutra` reports three steps (safety rules, compile and doc lint) and `publish_ui` one per table fetched ("table limit_use fetched: 8 rows"), as
SAJHA `report_progress` notifications. A client sees them when it sent a progress token and the answer is a stream; REST is buffered. Outside SAJHA
the steps go to `drishti_rachana_genui.base.set_progress_sink(fn)` (none by default).

## The tool-call log

Off as shipped. With `call_log_folder` set (`RACHANA_GENUI_CALL_LOG_FOLDER`, or `call_log_folder` in the config file) every tool call adds one
JSON line to `rachana-genui-calls-<YYYY-MM-DD>.jsonl` (UTC day) in that folder; the Kit makes no other path and no default folder:

```json
{"at": "2026-12-29T14:02:11Z", "bytes_in": 812, "bytes_out": 2304, "ms": 41, "outcome": "ok", "request": "4bf92f3577b34da6a3ce929d0e0e4736", "tool": "check_sutra"}
```

`at` is when the call started, `ms` how long it took, `bytes_in` and `bytes_out` the sizes of the arguments and the answer as JSON, and
`request` SAJHA's trace id of the request (a new id per call outside SAJHA). `outcome` is `ok`, `not-ok` (an answer with `ok: false`),
the code of an error answer (`RGK-170`, `RCH-2141`), `refused` (an error answer whose code is not of that shape), `error` (an exception)
or `timeout`. Nothing else is written: never an argument value, a row, a file body, a prompt, a brief, a token or an exception's message.
Writing the log never fails a call. It sits beside the audit events (`audit_file`, what the Kit decided) and SAJHA's own tool-call audit
(who called).

## The board server

`GET /b/<id>` (the page, strict CSP) · `/b/<id>/events` (SSE: `event: board`, data `{type, id, version, title, sutra, protocol,
libraries, tables: {name: {rows} | {table}}, updated}`) · `/b/<id>/board.json` · `/libraries/<name>.json` (the library's files as
`<rachana-view>`'s `files` property takes them) · `/static/...` (the wheel's assets) · `/spa/app.js`, `/spa/app.css` · `/links` and `/b/<id>/links` (the link map of the standalone backend, with `ETag` and `304`; the same document as `describe_links`) · `/healthz`.
