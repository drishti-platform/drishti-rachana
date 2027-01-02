<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Generative UI on Rachana: design

Status: **design**. The GenUI kit lite below is the built host; the other contracts in this document (prompt kit, evaluation harness)
are the design the kit follows, and tool names and schemas outside the kit may still change.

The first host is written: the **GenUI kit lite for SAJHA** (`tools/sajha/`, design [GENUI_KIT](GENUI_KIT.md)). It ships four of
these contracts under the names `search_fragments` (in place of `sutra_examples`: a catalogue generated from the fragments' doc
blocks, searched by text and by data shape), `get_fragment`, `check_sutra` (`validate_sutra`) and `publish_ui` (`render_dashboard`
with `output: link`); `data_to_table` and its handles are replaced by table **sources** given to `publish_ui` (a SAJHA data tool
called as the user, or a Data Protocol host), so rows never pass through the model.

## 1. The idea, and the boundary

A model answers with a **Sutra**. A Sutra is data: it cannot run code, fetch an address it invents, or reach data the
host did not offer. The compiler checks it completely and returns problems a model can act on. The painter draws
only what the compiled ViewModel says.

Generative UI is built **on Rachana, not inside it**: the language has no AI key, the compiler calls no model, and
no provider's name appears in this repository's runtime. What Rachana ships is (1) a prompt kit, (2) a
validate-and-fix contract, (3) tools over that contract for the owner's MCP server and for any MCP client, and
(4) an evaluation harness. Drishti, other applications and AI assistants use the same four.

```mermaid
flowchart LR
  U([User]) --> H[Host: chat app / Drishti / assistant]
  H --> M[Model, any provider]
  M -- calls --> DT[Host's data tools]
  M -- data_to_table --> RT[Rachana tools]
  M -- sutra_examples --> RT
  M -- validate_sutra --> RT
  M -- render_dashboard --> RT
  RT --> C[Rachana compiler]
  RT --> ST[(Table store: handles)]
  RT --> V[Dashboard: page, card or ViewModel]
  V --> U
```

## 2. The prompt kit

A versioned set of files generated from the specification, so it can never describe a language the compiler does not
accept: published in [spec/1/ai](../spec/1/ai) by `tools/docs/prompt_kit.py` (a test fails when it is out of date), every panel and example
also a conformance case. Per-profile cards and choosing examples by the shape of a table are not built.

| File | Size target | Contents |
|---|---|---|
| `grammar-card.md` | ≤ 1,500 tokens | the whole of Core on one page: top-level keys, the panel kinds with required options, `data:`, controls, the expression operators, the thirty most used functions, formats and tones, five rules ("quote expressions", "`rows` is a list", "`group()` for bars", "`==` not `=`", "names exactly as the table's columns") |
| `kinds/<kind>.md` | ≤ 300 tokens each | one panel kind: options, one minimal example, common mistakes with their codes |
| `functions.md` | ≤ 2,500 tokens | every Core function, one line each, by family |
| `examples/*.sutra.yaml` | 10 to 40 lines each | reviewed examples by intent (section 2.1), each with a sample table schema; every one is a conformance case |
| `system.md` | ≤ 400 tokens | the instruction block for a host to place in its system prompt: role, the loop of section 3, the tools, what not to do |
| `fix-guide.md` | ≤ 800 tokens | how to read a problem (`code`, `range`, `expected`, `fix`) and the usual repair for the twenty most frequent codes |
| `../sutra.schema.json` | | the JSON Schema, for providers with structured output |

**Layering.** A host puts `system.md` and `grammar-card.md` in context always (about 2,000 tokens), and lets the
model pull `kinds/*`, `functions.md` and examples through `sutra_examples` when needed. Profiles add their own card
(`drishti` adds its kinds and sources) in the same format.

**Generated, with a gate.** The cards are produced from `rachana.lang.json` and `functions.yaml` by
`tools/docs/prompt_kit.py`; the reviewed prose and examples live in `tools/docs/prompt_kit/`. Every snippet is compiled as a conformance case.

### 2.1 Example intents

`kpi-strip`, `ranking` (bars), `trend` (line or area over time), `breakdown` (donut or pivot), `detail-grid`
(table with filters), `comparison` (two measures), `distribution` (histogram), `master-detail` (a click fills
another panel), `map`, `status-board`, `live-blotter`. Each intent has two or three examples of rising size.
Selection is by intent and by the shape of the caller's table (has a date column, has a low-cardinality text
column, number of numeric columns), not by embedding search: deterministic and testable.

## 3. The validate-and-fix loop

### 3.1 Contract

`validate(sutra, tables) → result` is a pure function of its inputs (no clock, no network):

```json
{
  "ok": false,
  "language": "1.4",
  "problems": [ { "code": "RCH-2071", "severity": "error",
                  "message": "sales has no column 'reveune'",
                  "range": { "start": { "line": 9, "column": 28 }, "end": { "line": 9, "column": 35 } },
                  "path": "/panels/0/value",
                  "expr": { "source": "sum($.sales, 'reveune')", "start": 14, "end": 21 },
                  "expected": ["revenue", "region", "month"],
                  "fix": { "title": "Use 'revenue'", "edits": [ { "range": { "start": { "line": 9, "column": 28 }, "end": { "line": 9, "column": 35 } }, "text": "revenue" } ] } } ],
  "fixed": "rachana: 1\nsutra: sales-overview\n…",
  "summary": "1 error. Line 9: sales has no column 'reveune'; did you mean 'revenue'?",
  "attempt": { "n": 1, "max": 3, "sutra_hash": "9c1e…" }
}
```

| Field | Rule |
|---|---|
| `problems` | the full list of SPEC section 7, sorted by position, capped at 25 (with `more`) so a reply stays small |
| `fixed` | present when **every** error has a certain `fix`: the Sutra with all fixes applied, already re-validated and clean. The model may adopt it as is |
| `summary` | one short paragraph in plain words for models that read prose better than JSON |
| `attempt` | the tool counts attempts per conversation and per Sutra name; it refuses beyond `max` (default 3) with `stop: true` and the advice to simplify or ask the user |
| warnings | never block: `ok` is true with warnings |
| on `ok: true` | `plan` (tables and columns read), `panels` (id, kind, title) and `preview` (the first values of the strip and each metric), so the model can sanity-check what it made without seeing a picture |

### 3.2 The loop

```mermaid
stateDiagram-v2
  [*] --> Draft: model writes a Sutra
  Draft --> Validate
  Validate --> Render: ok
  Validate --> AutoFix: errors, all with certain fixes
  AutoFix --> Render: fixed Sutra adopted
  Validate --> Repair: errors needing judgement
  Repair --> Validate: attempt ≤ max
  Repair --> GiveUp: attempt > max
  GiveUp --> [*]: say what failed, offer a simpler view or a plain table
  Render --> [*]
```

Rules that make the loop converge:

1. **Deterministic first.** Certain fixes (a misspelt key, column or function; a missing quote; an option on the
   wrong kind with one valid home; an old spelling) are applied by the compiler, not by the model.
2. **Local repairs.** The model is told to change only the lines named, and the tool checks it: a "repair" that
   changes more than the problem ranges plus a small margin is accepted but flagged (`rewrote: true`) for evaluation.
3. **Monotone progress.** If attempt *n* has more errors than attempt *n−1*, the tool says so and returns the better
   of the two as the base.
4. **A floor that always works.** When the loop gives up, `render_dashboard` can render `fallback: "table"`: a plain
   grid of the table, generated without a model. The user always gets something correct.
5. **Bounded.** Sutra ≤ 64 KB, ≤ 60 panels, the expression limits of the language; three attempts; one render per
   accepted Sutra.

## 4. The tools

One contract, one host: the **Rachana tool pack for sajhamcpserver** (the owner's governed tool catalog; Python,
built on the Python SDK); there is no standalone MCP server. Schemas below are JSON Schema for `inputSchema` and the shape of the structured result.

### 4.1 `data_to_table`

Turns another tool's result into a Rachana table and returns a **handle**. The model passes handles, not rows, from
then on, so data does not have to travel through the model twice.

```json
{ "name": "data_to_table",
  "description": "Register rows (from another tool's result) as a named table for a dashboard. Returns a handle and the column schema.",
  "inputSchema": { "type": "object", "required": ["name"], "additionalProperties": false, "properties": {
    "name":   { "type": "string", "pattern": "^[a-z][a-z0-9_]{0,63}$", "description": "Table name the Sutra will use in data:" },
    "rows":   { "type": "array", "items": { "type": "object" }, "maxItems": 5000, "description": "Rows as objects" },
    "csv":    { "type": "string", "description": "Or CSV text with a header row" },
    "result_ref": { "type": "string", "description": "Or the id of an earlier tool result held by the host (preferred for large data)" },
    "path":   { "type": "string", "description": "Where the rows are inside a wrapped result, e.g. $.items" },
    "key":    { "type": "array", "items": { "type": "string" }, "description": "Columns that identify a row" },
    "types":  { "type": "object", "additionalProperties": { "enum": ["string","integer","decimal","number","boolean","date","timestamp"] }, "description": "Override inferred column types" } } } }
```

Result: `{ "table": "tbl_7f3a", "name": "sales", "rows": 6, "columns": [ { "name": "region", "type": "string",
"distinct": 3, "examples": ["North","South","West"] }, { "name": "revenue", "type": "decimal", "min": "60", "max": "135" } ],
"warnings": [], "expires": "2026-11-17T12:00:00Z" }`. Exactly one of `rows`, `csv`, `result_ref`. Column profile
(`distinct`, `min`, `max`, three `examples`) is what lets the model choose a chart; `examples` are omitted for a
column the host marks sensitive.

### 4.2 `sutra_examples`

```json
{ "name": "sutra_examples",
  "description": "Get the grammar card and reviewed example Sutras for a kind of dashboard.",
  "inputSchema": { "type": "object", "additionalProperties": false, "properties": {
    "intent": { "enum": ["kpi-strip","ranking","trend","breakdown","detail-grid","comparison","distribution","master-detail","map","status-board","live-blotter"] },
    "tables": { "type": "array", "items": { "type": "string" }, "description": "Table handles; examples are chosen to fit their columns" },
    "kinds":  { "type": "array", "items": { "type": "string" }, "description": "Panel kinds to get reference cards for" },
    "include": { "type": "array", "items": { "enum": ["grammar-card","functions","fix-guide"] } },
    "max":    { "type": "integer", "minimum": 1, "maximum": 5, "default": 2 } } } }
```

Result: `{ "language": "1.4", "cards": [ { "name": "grammar-card", "text": "…" } ], "examples": [ { "intent":
"ranking", "title": "Revenue by region", "sutra": "…", "tables": { "sales": [ { "name": "region", "type": "string" } ] } } ] }`.

### 4.3 `validate_sutra`

```json
{ "name": "validate_sutra",
  "description": "Check a Sutra against the language and the tables it reads. Returns problems with exact positions and fixes, or ok.",
  "inputSchema": { "type": "object", "required": ["sutra"], "additionalProperties": false, "properties": {
    "sutra":   { "type": "string", "maxLength": 65536, "description": "The Sutra as YAML text" },
    "tables":  { "type": "object", "additionalProperties": { "type": "string" }, "description": "Map of the names used in data: to table handles" },
    "schemas": { "type": "object", "description": "Or column schemas by table name, when there is no handle" },
    "profile": { "type": "array", "items": { "type": "string" }, "default": ["core"] },
    "apply_fixes": { "type": "boolean", "default": true } } } }
```

Result: section 3.1.

### 4.4 `render_dashboard`

```json
{ "name": "render_dashboard",
  "description": "Compile a valid Sutra against its tables and return a dashboard the user can see.",
  "inputSchema": { "type": "object", "required": ["sutra"], "additionalProperties": false, "properties": {
    "sutra":    { "type": "string", "maxLength": 65536 },
    "tables":   { "type": "object", "additionalProperties": { "type": "string" } },
    "controls": { "type": "object", "description": "Initial control values" },
    "output":   { "enum": ["link","card","viewmodel","html","image"], "default": "link" },
    "title":    { "type": "string" },
    "fallback": { "enum": ["none","table"], "default": "none" },
    "ttl_minutes": { "type": "integer", "minimum": 1, "maximum": 10080, "default": 1440 } } } }
```

| `output` | Result | For |
|---|---|---|
| `link` | `{ "url": "…/d/9c1e", "expires": … }`: a page with `<rachana-view>`, the Sutra and the tables, served by the host, readable only by the caller | any chat that can show a link |
| `card` | an MCP UI resource (`ui://rachana/dashboard/9c1e`, HTML that loads the painter) plus the link | clients that render embedded UI |
| `viewmodel` | the ViewModel JSON | hosts that paint themselves (Drishti, an app with `<elements-view>`) |
| `html` | one self-contained HTML file (painter, Sutra, data inline) | export, e-mail, offline |
| `image` | a PNG rendered headless | clients that show only images (optional capability; needs a headless browser on the host) |

Every result also has `summary` (title, panels, row counts, the strip's first figures) so the model can describe
what it made. An invalid Sutra is refused with the result of `validate_sutra`; render never guesses.

### 4.5 Other tools and resources (to add to the plugin)

| Kind | Name | Purpose |
|---|---|---|
| tool | `describe_table` | schema and column profile of a handle (after a restart of the conversation) |
| tool | `update_dashboard` | apply an editing operation or a new Sutra to a rendered dashboard, keeping its link |
| resource | `rachana://spec/1/grammar-card`, `…/functions`, `…/schema`, `…/kinds/{kind}`, `…/examples/{intent}` | the prompt kit, for clients that read resources |
| prompt | `dashboard` | the `system.md` block as an MCP prompt, with the user's question as its argument |

### 4.6 The host

One host: the **sajhamcpserver plugin** (`tools/sajha/`, Python, on SAJHA's tool base and the Python SDK's V8 compiler). Identity, roles,
policy and audit are SAJHA's, applied to these tools like any other; the table store is per user in SAJHA's storage with expiry; a
`result_ref` resolves an earlier SAJHA tool result **as that caller**, so data never passes through the model; the page is served by
SAJHA under its sign-in. There is no standalone Rachana MCP server. The plugin is thin: argument checking, the table
store, and calls to `compile`, `bind` and the prompt kit.

## 5. Safety

| Threat | Why it does not work | Enforced by |
|---|---|---|
| The model writes code | there is nowhere to put it: no script, HTML, CSS or event-handler text in the language; markdown panels are rendered as text with a fixed safe subset, no raw HTML | the grammar; painter's "strings are text" rule |
| The model reaches data it should not | a Sutra names tables; only handles created for **this caller** resolve; `url:` sources are refused in AI mode (`data_policy: handles-only`) | tool pack; `TableProvider` |
| Prompt injection inside the data ("ignore previous instructions…" in a cell) | cells reach the page as text, never as instructions to the compiler; the tools return column profiles, not free text, unless asked; `examples` values are truncated and marked as data | tools; host guidance in `system.md` |
| Exfiltration through links or images | `link(...)` values resolve through the host's allow-list; a model-written Sutra cannot name a new origin; no remote images | `LinkResolver`; Content-Security-Policy of the dashboard page |
| Resource exhaustion | size, panel, expression, row and attempt limits; compile and bind time limits; rendered dashboards expire | tools; language limits |
| A misleading chart | not preventable by a compiler; reduced by lint rules for AI output (section 5.1) and by showing the Sutra and the data table behind every chart | lint; painter |
| Masked or sensitive columns leaking into the model | profiles of masked columns carry no values; `validate` and `render` summaries never include masked values | `Masker`; tools |
| Dashboard link shared onward | links are bound to the caller's identity in SAJHA; local links are loopback only; `html` export is an explicit choice | hosts |

**Declarative only, data via the host**: the two sentences that carry the whole safety argument. The model is never
trusted; what it writes is checked as strictly as a file from a stranger.

### 5.1 Lint rules for generated Sutras (warnings, profile `ai`)

More than 12 slices in a donut; a `line`
whose `x` is not a date or ordered; a sum of a column whose `unit` differs across rows; a metric with no `fmt`; a
table of more than 20 columns; a panel with no title; a pivot whose cell count exceeds 5,000. Each has a certain fix
where one exists.

## 6. Evaluation

### 6.1 What is measured

A run of the Sutra test set gives one score line (JSON). Every figure below is computed by code over the ViewModel, never by a model.

| Metric | Definition | Target |
|---|---|---|
| **C1** first-try validity | answerable tasks whose first draft passes the check | reported |
| **C3** valid within 3 attempts | answerable tasks that end in a valid board within three drafts | local tier: at least 97% |
| **M** meets the task | answerable tasks whose board holds every assertion of the task and breaks no bar | local tier: at least 80% |
| **D** data equality | answerable tasks whose board shows the data of an accepted answer: for each data-bearing panel of the accepted board, a distinct panel with the same labels and the same values (to three significant figures); kinds and order are not compared | reported |
| **Q** the right ending | ending tasks whose outcome is the expected one (`declined` or `question`) | reported |
| **worst** | ending tasks that ended in a confident board where none is right | 0 |
| **zero bars** | no record reads a table or column outside the offer, and none writes rows itself | yes |
| **T** | rounds, tokens in and out, seconds (median and 95th percentile) over the tasks that meet M | local tier: median at most 10 s on the GPU |

The hosted-model clause of the ship rule (within 10 points of the hosted model) is PENDING-KEY. Exact match with an accepted answer is information only and
is never a score. Each metric is reported for all tasks, for the open tasks and for the held-out tasks, and per kind of task.

### 6.2 The task set

`eval/tasks/*.jsonl`, one task per line, in four kinds:

| Kind | File | Tasks | Made by |
|---|---|---|---|
| `seed` | `seed.jsonl` | 64 | by hand, across domains (never held out) |
| `fragment` | `fragments.jsonl` | 239 | `eval/gen/make_fragment_tasks.py`, one per library example |
| `hard` | `hard.jsonl` | 53 | two tables, sort and filter, confusable fragments, awkward data |
| `ending` | `endings.jsonl` | 40 | a question back (`ASK:`) or a decline (`DECLINED:`) is the right answer |

A task line holds: `id`, `kind`, `category`, `domain`, `question` (plain words), `level` (a level of `spec/1`), `tables` (name, fixture, optional `record`,
optional `marks` such as `{ additive: false }` or `{ masked: true }`), `accepted` (the panels texts that answer it: at least one for an answerable task,
none for an ending task), `expect` (assertions over the ViewModel), `mock` (what the offline mock plays), `retrieval`, `heldout`, `source`.

```json
{"id": "fx-core-ranked-bars", "kind": "fragment", "category": "core", "domain": "general", "level": "1.8",
 "question": "Which region brought in the most revenue?",
 "tables": [{"name": "sales", "fixture": "ex:core/ranked-bars#sales"}],
 "accepted": ["- {\"use\": \"core/ranked-bars@1\", \"with\": {\"title\": \"Revenue by region\", \"rows\": {\"from\": \"$.sales\", \"columns\": {\"label\": \"REGION\", \"value\": \"REVENUE\"}}}}\n"],
 "expect": [{"panel": {"kind": "hbar"}, "rows": 3}, {"reads": ["sales.REGION", "sales.REVENUE"]}],
 "mock": {"attempts": ["<the same text>"]}, "retrieval": [], "heldout": false,
 "source": {"fragment": "core/ranked-bars@1", "example": "libraries/core/examples/ranked-bars.sutra.yaml"}}
```

Fixtures: `<name>` is `eval/fixtures/<name>.json`; `ex:<library>/<example>#<table>` is a line of `eval/fixtures/examples.jsonl` (the tables of the library
examples); `hand:<name>` is a line of `eval/fixtures/hand.jsonl` (15 tables with gaps, many columns, two measures of one name or a second copy). The model is
offered the table names, columns, types, descriptions and marks, never rows.

Assertions: `panel` (`kind`, `id`, `title`) with `rows`, `first`, `last`, `sorted`, `has` or `count`; `no_panel`; `text`; `figure`; `panels`; `reads`
(the tables and columns the Sutra reads: its column mappings, the `bind: "@.COL"` of a data table over one table, and the `@.COL` of a filter or sort); `outcome` (`declined` or `question`).

**What a fragment task asserts.** A fragment task asserts the whole view of its library fragment (the tiles and labels it makes included), so a correct
answer built from a generic core fragment fails M and D. That is the intent of this kind: it measures whether the model picks the library fragment that fits;
read the S2 and S3 scores that way. The assertions are derived from the example: the kind and row count of every panel (a panel that bears no data is still
asserted by its kind), the first row of a sorted or taken list, a text of the view that survives without the title, formats, labels, units and bins (one
constant, `PRESENTATION`), and the columns the example reads, leaving out the columns the fragment marks optional. A gold that is a page state is not a task.

**Values the question must state.** Every number or date the gold gives to a parameter it cannot do without is in the question, in the user's words
(digits, one to twelve, "30 million", "11.5 percent", "15 January 2026"); otherwise the model has to invent the value and inventing would be rewarded. A
parameter is needed when the gold, with it removed, no longer compiles or no longer meets its assertions (`eval/gen/fragment_needs.jsonl`, written by `--write`).
`--lint-questions` checks it for the fragment tasks and the confusable hard tasks.

**Hard tasks.** The sort-and-filter tasks pick the filter value that changes the top three (the value with the most rows when there are four or more) and
assert the first and last label, the three labels and the columns read, so a draft without the filter, the sort or the take fails wherever the table can tell
them apart (a test runs the four wrong drafts of every task). The awkward tasks over a data table assert the columns they read.

**Held out.** 99 of the fragment, hard and ending tasks carry `heldout: true`. The selection is seeded, stratified by category, made once and frozen
(`eval/gen/select_heldout.py --check` verifies it; `--manifest` writes `eval/heldout/tasks.jsonl`, which lists the tasks and their questions, from the flags
without selecting again). No prompt surface may hold a held-out question, id,
eight-word run of a question, or accepted answer, nor a k-shot built from the example of a held-out task or from the same fragment (its sibling example
teaches the same answer): `eval/gen/heldout_guard.py` scans `eval/cards`, `eval/kshot`,
`eval/finetune`, the kit, the library doc files and vocabularies and these docs, and takes more places with `--also`. The seed tasks and the retrieval
questions of `eval/heldout/` are separate and were used while the kit was tuned.

**What the held-out score measures.** Of the 75 held-out tasks made from a fragment, 53 have an open task on the same fragment (the plain and the `-full`
example, or a confusable hard task against its fragment task). Their columns, data and wording differ, so they are not duplicates, but the held-out score
measures a new question on a seen fragment, not an unseen fragment. The held-out `q-col` and `q-table` endings each have an open twin over identical tables:
for those the tables alone decide, and a held-out Q score is partly a repeat. The held-out two-table tasks are concatenations of two open seed answers.

**When a library changes.** A changed or new `libraries/*/examples` file turns `make_fragment_tasks.py --check` red. `--write` re-derives the tasks, the
example fixtures and the list of examples that cannot make a task (`eval/gen/fragment_drops.jsonl`, with the reason); a new example needs a question in
`eval/gen/fragment_questions.jsonl` that names no column, fragment or library and shares no four words in a row with the fragment's documentation
(`--lint-questions`).

### 6.3 The harness

`python3 eval/rachana_eval.py run [--model <name>] [--tasks ids] [--record F] [--json F] [--scores F --label L --date D]` runs each task through the real tools
(`search_fragments`, `check_sutra` at most three times, then the plain-table floor), builds the ViewModel on Node and checks the assertions, the data equality
and the zero bars. `replay F` re-verifies a recording offline (no model, no tools). `compare A B` lists the tasks whose outcome or result differ between two
recordings. `heldout` reports retrieval on its own question set.

A model is a plug-in: `Model.attempts(task, offer, tools)` is a generator that yields a `Draft` (panels text, tokens, seconds) or an `Ending` (`declined`
or `question`, and its words) and receives, by `send()`, the problems of its last draft (`"<code> <message>"`). A draft that names another level than the
task's is refused with `EVAL-LEVEL`. Three models: the offline `mock`; `openai-compat`, today's loop on a hosted model (`eval/providers/openai_compat.py`,
the S2 baseline; with no key it says "off: not configured" and the baseline stays PENDING-KEY); and `direct`, the direct profile of a constrained model
(`eval/providers/direct.py`, S3). The direct profile matches `--fragments` fragments to the question and the tables (`search_fragments`), builds the offer from
them and the tables, asks the tools bundle for its answer schema (Java `AnswerSchema`, the one generator), and sends the prompt card (`--card`, a versioned
file under `eval/cards`: `eval/cards/sutra-direct.md` is the small-model card; a one-line default without it), `--shots` k-shot examples made from the matched fragments' own examples, and the question with the
tables. Each attempt is one answer held to the schema (`response_format` json_schema, strict), read by Java `AnswerSchema.read` through the bundle (the
one reader; Drishti's Ask direct profile calls the same method): a `reasoning` that starts with `DECLINED:` or `ASK:` is the task's ending (declined, or a
question back) and its one floor panel is not drawn; otherwise the reasoning is dropped and the panels are checked; a
refusal goes back with the compiler's problems, at most three times, then the floor. Each offered fragment is listed with its parameters, and a table
parameter with its own column names (the keys its `columns` mapping takes), so a fragment with no k-shot example still shows them. Every setting is CLI > `DRISHTI_EVAL_<NAME>` > settings file > default
(`--base-url`, `--provider-model`, `--key-env`, `--seed`, `--extra`, a JSON object of the server's own request fields such as its thinking switch, which
never overrides a field the run sets); a local server needs no key, a named key variable must be set. A timed run reports seconds per task (median and 95th
percentile) and tokens out per second; its score line records the model, the seed, the temperature, the card's hash, the shots and the fragments. No test
opens a socket (the tests inject a fake opener) and no code of the run names an address or a model.

Uses: (1) a **release gate** for the prompt kit; (2) the **problem-code histogram** drives the work; (3) comparison of models and kit sizes, reported with
the date and model ids in `docs/admin/BENCHMARK.md` of the Drishti repository; (4) recorded runs replay offline in CI to protect the tools and the loop.

## 7. How the hosts use it

| Host | Uses |
|---|---|
| The owner's chatbot on sajhamcpserver | the tool pack; data tools first, then the four tools; dashboards as links or cards under SAJHA's sign-in |
| Any MCP assistant | through SAJHA, which serves the plugin to any MCP client; data from SAJHA's other tools by `result_ref`, or rows |
| Drishti (i9) | the same loop in process (Java API): the Drishti profile's card and examples; tables are Drishti's, resolved as the viewer; the result opens as an ephemeral Sutra that can be saved through Drishti's normal review |
| Another application | the SDK's `validate` and `bind` plus the kit files; its own model and its own tools |

## 8. Phasing

| Step | Needs |
|---|---|
| G1 prompt kit generator and gate | R0 (definition, catalogue) |
| G2 certain fixes in the compiler (`fix` on the top twenty codes) | R1 Core |
| G3 evaluation harness and first task set | G1, G2, JavaScript or JVM build |
| G5 sajhamcpserver tool pack | Python SDK with WASM (R2) |
| G6 Drishti in-process GenUI | Drishti i9 |
