<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary: see LICENSE. -->
# Changelog

Entries are written per release; the regime's unreleased work is listed after the releases it follows.

## Unreleased: language level 1.13

- **Generated references**: `docs/PROBLEM_CODES.md` (every `RCH-` and `RGK-` code, where it is raised and explained) and the kit's
  `TOOL_REFERENCE.md` (every tool, its inputs and answers); every Sutra key has words in the schema. A test fails on a gap.
- **Doc comments**: every public member of the published Java modules and of the Python package says what a reader needs; tests fail on a
  new one without (`internal` packages are not API and are not checked). The same for the GenUI kit
  and every JavaScript export.
- **Fixes for a caller who may not see every name**: `Rachana.fixes(..., mayName)` chooses among the accepted names only, so a fix
  neither writes a refused name nor changes because one exists. An edit ending past the text is never given.
- **Narrowed API** (all experimental, each in `java/api-removals.txt`): the aggregate constructors (`Catalogue.of` is the way in), four
  `Analytic` patterns, the `MapSupport` constructor, `LibraryExports.plain`, `SutraText.blocks`/`indent`/`bumpVersion`, and the empty
  `Tools` class.
- **Packages for JavaScript applications**: `tools/release/spa_packages.py` builds `drishti-rachana-<version>.tgz` and the browser zip that
  the guide [Rachana in a JavaScript SPA](docs/RACHANA_IN_SPA.md) names; a release writes them to attach.
- **A column's `total` that is neither true nor false** (such as `total: sum`) now warns (`RCH-2051`) from level 1.13, with a certain fix
  where the word is plain (`sum`, `yes`, `on`, `"true"` to `true`; `no`, `off`, `none`, `"false"` to `false`). It still draws no total.
- **Certain fixes on compile problems** (SPEC 6.1 `fix`): asked for (`check(..., fix=True)`, a case's `fix: true`), a problem carries the
  text edits that repair it, each applied and compiled again before it is given: misspelt kinds, keys, options, values, formats and
  functions, `=` for `==`, upper-case operators, a missing bracket, a span out of range, a repeated panel id and more. A fix is given only
  where there is one repair: never a lower level, and no guess between names as near. Without the request no answer changes. The GenUI kit's `check_sutra` answers them as `fix.edits`; its Drishti backend asks the server for them.
  A Java host asks with `Rachana.fixes(sutra, file, domain, problems)`, compiled with its own libraries, fragments and formats; `rachana lint
  --fixes` (and `python -m drishti_rachana lint --fixes`) shows them and changes no file.
- **Advice on generated screens** (GenUI kit, warnings `RGK-136` to `RGK-139`): a donut of more than 12 slices, a line whose x is not in
  order, a metric with no `fmt`, a table of more than 20 columns.
- **Nine more fragments for operations and AI work** (`ops` 1.1.0, `ai` 1.1.0; additions only): `ops/sla-figure`, `ops/throughput-chart`,
  `ops/log-tail`, `ops/capacity-bars`, `ops/lineage-graph`, `ops/checklist`, `ai/explanation-tree`, `ai/feedback-bar` and
  `ai/generated-frame`, each with two examples and their ViewModels; a test reads every `ops` and `ai` example in the JavaScript runtime
  against the JVM's answer.
- **The prompt kit** (`spec/1/ai/`), generated from the language: a grammar card, one card per panel kind, the function list, 22 reviewed
  examples by intent, a system block and a fix guide; every panel and example is a conformance case. The GenUI kit serves it as the MCP
  prompt `dashboard` and, to a host with its own MCP surface, as `rachana://spec/1/...` resources.
- **GenUI kit tools `describe_table` and `update_dashboard`**: one table's columns, with row, distinct and empty counts for a board of the
  caller's (never a value); and a published board changed under its own link by a new Sutra or editing operations, checked like a publish,
  all or nothing.
- **Bundled libraries and examples may stay at an older level.** The guard accepts any supported level, 1.2 or later and never newer
  than the newest released one, compared part by part (1.10 after 1.9), instead of requiring the newest.
- **Drishti Elements 5.3.0 vendored** (`js/vendor/drishti-elements/5.3.0/`, the pack of commit `aa0f2231`; every pin moved by `tools/js/vendor_elements.py`): the pack now holds `drishti-inputs-runs` and `drishti-views-drag`, and the rows editor ships as the lazy part `elements/drishti-inputs-forms/drishti_inputs-forms-rows.js`. The Elements 5.3 test reads the pack's libraries.
- **Painter and Elements 5.3**: the Save bar, the progress element and the upload list are loaded from `drishti-inputs-runs`, the rows
  editor from the part `rows` of `drishti-inputs-forms`, and a dragged move is answered to the panel painter (`answerMove`) and drawn once,
  by its drag layer.
- **The page painter draws level 1.13.** Application pages show job progress, forms with upload and rows fields, notices, bulk edit and
  bulk selections, links to other applications, and drag, reorder and move-to (also by keyboard). A table or ladder moves rows by the
  key written on each row, and refuses in words a selection of rows when an action needs fields it cannot read.
- **Evaluation corpus for console screens** (`eval/console_screens/`): five hand-coded console screens as tasks with selector
  adaptors, so a generated application can be judged by the screen's own browser tests. Offline only; no run has been made.
- **Language level 1.13, the specification** (`spec/1/LEVEL-1.13.md`, SPEC 2.21; text only, no compiler or painter change): complete
  applications: jobs (`job:`, the kind `progress`), `secret` inputs fed only by password fields, `upload:` on file fields, server notices
  (`notices:`, the page trigger `notice`), bulk changes (`form.bulk`, `each:`), the field type `rows`, a field's `check:`, drag and drop
  (`move`, `reorder`, `drop`), links between applications; text catalogues planned. Action contracts gain the modes `job` and `upload`,
  the inputs `secret`, `file` and `records` and notice kinds, read narrowed below 1.13. Codes `RCH-2330` to `2339` (`2340` to `2379`
  reserved), generated-path codes `RGK-250` to `254`, transitional schemas, 147 conformance cases and 14 generated-path cases
  (`verified: false`); every earlier case and `FROZEN.sha384` unchanged.
- **A value shown once** (LEVEL-1.13 2.21.3): a write contract may say `once: true` (only with `approval: none` and no `records`
  input; `action-contract.schema.json`): the host shows the value in its own dialog and the page never has it; a code panel naming such a
  contract is `RCH-2186`; a document below 1.13 reads it as a plain write. Level 1.13 is the last level of major 1 (ROADMAP).
- **Language level 1.13 in the compiler, first part** (SPEC 2.21): the compiler builds level 1.13 (`Grammar.LEVELS`, ViewModel contract
  1.13). Contracts read narrowed below 1.13; `secret` inputs fed only by a password field of the same submit (`RCH-2332`); the
  application document's `notices:` (`RCH-2334`), `links:` (`RCH-2339`) and a page's `entry:`; the field type `rows` with its own
  fields, `min`, `max`, `key` and row rules, and the form functions `sum` and `count` over a list (`RCH-2336`); a field's `check:`
  (`RCH-2337`, `RCH-2331`). A view using rows or a check is stamped 1.13 and refused by an older painter (`RCH-5004`). The generated
  `sutra.schema.json` and `rachana.lang.json` carry level 1.13; four hand-written cases corrected (an unquoted `yes`, a profile-only
  `match:`, a fragment parameter without `required`, a panel `key:` that is a function key).
- **Level 1.13 in the compiler: upload** (SPEC 2.21.4): a file field's `upload:`, `multiple` and `accept` (a subset of the
  contract's, the contract's when absent), every file field of an application page names its door, a `file` input takes only a file
  field's value from a door its `from` lists, and an upload contract is never named by `host:`, `action`, `what-if` or `check:`
  (`RCH-2333`); `FormField.upload {action, multiple}` in the view. A `host:` may start a job contract (`contract: {mode: job}`,
  `changes: false` for a job that changes nothing). The fire runtime sends an upload reply's handle and reads its facts.
- **Level 1.13 in the compiler: jobs** (SPEC 2.21.2): the data source `job:` (`scope`, `last`; `RCH-2330`, `RCH-2331`, a second
  source `RCH-2073`) and the panel kind `progress` (`rows` a job entry, `steps`, `cancel`, `on: done | failed | cancelled` with the
  effects a run's end may take, never in a flow's step). A job is never a form's, a flow's or a what-if's action (`RCH-2331`). The view
  carries `Dataset.job {action, scope, last}` and `ProgressData {dataset, steps?, cancel, on?}`, whose lists keep their words and
  expressions for the painter to evaluate over the run; the conformance runner reads `given.jobs` and fires a run's end with the run as `@`.
  The spec's examples write a run's words as the template `${@.words}`.
- **Level 1.13 in the compiler: notices, links, and the last of bulk** (SPEC 2.21.5, 2.21.6, 2.21.10): a page's `on: notice`
  entries `{kind, when?, do}` (`RCH-2334`; an effect that acts for or moves the reader `RCH-2157`), in the view as `ViewModel.on.notice`
  and, for a bind of one notice, only that kind's entries whose `when` holds; `go: { app, page }` and a page link's `app:` to an
  application the application links to (`RCH-2339`; below 1.13 `RCH-2008`), as `EffectView.app` and `RouteRef.app`; an `each:` value
  carries the input's `max`, and the reference runtime sends one record per selected row and refuses a selection above `max`. The
  transitional `sutra-1.13.schema.json` and `viewmodel-1.13.schema.json` are merged into the generated schemas and deleted.
- **Level 1.13 in the compiler: review fixes** (SPEC 2.21.3 to 2.21.10): the secret rule reads an expression the way the binder does,
  so a bracketed or spaced `event . password` and the whole `event` (in a host input, `go` arguments, a fired payload or a template) are
  `RCH-2332`, and the fire runtime never hands a password field to a list that reads the whole event; an `each:` value always carries
  `max` (at most 500), an input without `max` or above 500 and an `each:` outside an action's `do` are `RCH-2335`, and a selected key
  with no row is refused, never sent with empty values; a table or ladder that reorders, drags or is named by an `each:` writes each
  row's key as `Row.key` (`reorder` needs a single-field key, `RCH-2338`); the ViewModel schema's `PageOn.notice` takes the list of a
  1.10 to 1.12 event named `notice`; `checkApp` checks a link to another application against the target the host serves (its page,
  `entry`, the arguments declared and required; `RCH-2339`); a submit list's `notify` and `copy` render words over the sent form
  (`EffectView.textEvent`); the generated schema is as strict as the transitional one was (a `go` mapping, a rows field's bounds and
  inner types, a job entry's keys, an `each:` value, a link's `app`); a typed fragment that calls the host is reported in its own file.
  The GenUI kit decides the generated-path codes `RGK-250` to `254` (uploads, drag lists, the site's bulk limit, `scope: all`, blind
  links) over `spec/1/genui/generated-apps-1-13-cases.json`.
- **Level 1.13 in the compiler: the last review items** (SPEC 2.21.1, 2.21.3, 2.21.6): a table's or grid's `form.action` keeps the
  secret rule as a flow's does (a `secret` input only from the `password` field of its name, a password only to a `secret` input;
  `RCH-2332`); contracts outside the 1.13 shapes are not read (a `records` input without `of` or a whole `max` of 1 to 500, a `file` input
  without `from`, a `secret` input beside an approval, a `once` that is not a boolean), nor a notice kind with a field named `title` or
  `at`; the view carries `PanelView.form.bulkInput`, the records input's name, and the reference runtime sends a bulk save under it. The
  compiler bundles are rebuilt; the every-level bundle check is left for the cut (LEVEL-1.13 2.21.19).
- **The ladder for the kinds Elements 5.3 offers** (LEVEL-1.11 2.19.10): `el.tree` (Core `tree`), `el.tabs` (`tabs`, `layout.tabs`),
  `el.split` (`layout.split`) and `el.accordion` (`layout.sections`) each have a Core equal: refused on the generated path (`RGK-210`) when
  they write only what Core says, accepted when they climb (an org chart or sunburst, a vertical or three-pane split, closeable tabs,
  one-open sections). A split's `persistKey` is the host's (`RCH-2164`). The rows apply once the loaded manifest offers the kinds; the
  kit's ladder and its tests carry them.
- **Level 1.13 in the compiler: drag and drop** (SPEC 2.21.9): `reorder` (table, grid, ladder), `reparent` (a tree with `parent`),
  `drag: { as }` (a panel with a row key) and the triggers `move`, `reorder` and `drop: { accepts, do }`, each checked with the
  `event.` fields it carries (`RCH-2338`; below 1.13 `RCH-2008`). Keys only and in place: the view carries `PanelView.reorder`,
  `.reparent`, `.drag`, `.drop` and the gesture lists in the new `PanelView.on` (schema appended); the reference runtime hands a move or
  a reorder to the host and refuses a drop of a type the panel does not accept. The spec names the Elements 5.3 view events the painter
  expects (`elements-view:move`, `reorder`, `drop`, `move-to`), for the widget library to confirm, and says a table's row key for a drag
  is its data entry's key.
- **Level 1.13 in the compiler: bulk changes** (SPEC 2.21.6): a table's or grid's `form.bulk` (edit: cells; a write contract with one
  records input of `{key, values, version?}`, at most 500; `new:` only beside `action`) and `each:` as a records input's value (a
  `select: multi` panel of the page, the record's fields the input's, never with 1.3's `bulk: true`) (`RCH-2335`, a job `RCH-2331`).
  The view carries `PanelView.form.bulk` and `bulkMax`, and `{each, record}` as written; the reference runtime sends a bulk save and
  refuses one above `bulkMax`. Panel `key:` lines that named a row key in hand-written cases are removed (a panel's `key` is a function key).

## 1.12.0 (2027-01-01): language level 1.12

- **The reserved names list is complete.** `compat/reserved-names.yaml` holds the code panel keys and the bundle and containment codes the
  Drishti profile declares.
- **Drishti Elements 5.1.0 is vendored** (`js/vendor/drishti-elements/5.1.0/`, replacing 5.0.0; the pack of commit
  `2e25b4a5`, a release candidate until the release cut checks its digest against the tagged build). The pack now holds `drishti-sandbox`, so a page
  that loads `drishti-elements.js` has the painter's node builder (`DrishtiNodes`); `tools/js/vendor_elements.py` adds `sandbox` to the libraries
  it packs and copies the page-side modules under `elements/drishti-sandbox/src/` (`drishti_nodes.js`) from the release tree beside the pack, for
  pages that load the node builder by path. Every pin moved with it (poms, Python assets, the command line's site, Studio, the test pages, the
  guides). The painter's Node tests take the node builder from the newest vendored folder, a release candidate's folder name included.
- **One declaration hash** (2.20.6): `CodeDeclarations.hash` hashes the stored form of whatever spelling it is given (`CodeDeclarations.stored(Map)`,
  idempotent), so it and `CheckCode.declarationHash` (now a one-line delegate) can no longer disagree on a host's declaration (kind present,
  `on` absent, lists in any order). Shared vectors `spec/1/l3-contract/declaration-hash-vectors.json` pin the stored form and the hash on the
  JVM (`DeclarationHashVectorsTest`) and in Node (`declaration_hash_vectors.test.mjs`, its own canonical writer; the bundle check once rebuilt).
  `check_code`'s report carries `declaration` and `ladder` (the `RGK-212` decision over its facts, null when the bundle interacts) on the JVM
  and in the tools bundle alike.
  A declaration that is not a code panel's (a key outside the stored form's, `kind` not `code`, a part of the wrong type) is refused
  by `CodeDeclarations.stored` and by `check_code`, never coerced into another's hash.

- **Code panels and output taint, hardened.** `checkApp`: a page link (`link: {page, args}`) and a nav entry's `args` carry output taint into the
  page they open as a `go` does, and the cross-page taint runs to a true fixpoint (no 16-round stop; a 40-page chain test). `check_code`:
  hostile nests (patterns, `new`, `**`) are refused as `RCH-2190`, `+` and class chains are walked without recursion, a stack error is a
  refusal, never a 500; a barred name counts as declared only at the top level (a local or parameter `self` is the bundle's own); text is
  refused only where it is a key (a computed member, a pattern key, an `Object.*` / `Reflect.*` argument): names, not data; `with` and a
  hashbang are `RCH-2190`. `RGK-212` never refuses what the check cannot see: props that are not an object literal, spread props, a
  computed prop name and `drishti.h` passed as a value set `facts.interactive`; `inputEvents` sorted; the ladder's words are a nudge
  ("or say in why what is needed"). The painter mounts a code panel only with a stored version of 16 to 60 lower-case hex digits from
  the host's `codeVersion` (never the view's integer); without one the panel is its `alt`. `render-vocabulary-1.json`: the `_comment`
  only (contract 1.0 minor; vocabulary 1 unchanged), pinned by `RenderVocabularyHashTest` (the specification file and the class-path
  copy against one SHA-256). Output taint: a code panel's own `on` lists, `@<panel>` of a code panel, and an element panel whose props or
  binds read a tainted name (laundering: its `event.*`, bind writes and `@<panel>` are tainted) reach every sink; a host kind's options
  are walked to any depth; an action with no contract the host knows is `RCH-2186`. Elements manifests: an `x-` key outside the format
  refuses the file; a closed detail is closed all the way down (a nested open object leaves the kind out; a recursive `$ref` is fine).
  The painter's element panel hears only its own node's events (a nested element's bubbling event writes no bind). Conformance: kind
  `bundle` (FORMAT 5.18) with each of `RCH-2190`..`2196` passing and refused (contract I19); the bundle codes under their own heading in
  2.20.12 and `rachana.lang.json` (GA D5); five 1.11/1.12 cases corrected (tabs of two panels, a host without the profile, the
  effect's path). The 2.19.2 example grid and the four cases that read `event.context.coords.<field>` start as a pivot (`pivot:`), so a
  drill-through cell has members (a flat grid's `coords` is empty). A page without Drishti Elements' node builder (`DrishtiNodes` of
  drishti-sandbox) gets one `rachana-view:error` (`RACHANA_NO_NODES`) before the view reads anything; IN_YOUR_APP.md names
  `drishti_nodes.js` for every page. The painter's markup guard reads every folder under `src/` against Elements' sink list widened
  (`document.write`, `DOMParser`, `srcdoc`, `createContextualFragment`, `setHTMLUnsafe`, a raw `setAttribute(`, code from text).
- **The GenUI kit's application tools** (`tools/sajha/docs/TOOLS.md`, the application tools): `get_language`, `search_elements`,
  `get_element`, `describe_actions`, `describe_app`, `search_examples`, `check_sutra` for application folders, `preview_app`,
  `inspect_app`, `diff_app`, `propose_app`, and for driving `drive_app`, `test_app`, `request_promotion`, on both backends with the same
  answers; card gating by the layers a deployment allows; AI-off refusal; no row in any answer. Framed streaming now runs on the Drishti
  backend too (the server assembles). New kit codes `RGK-215` to `RGK-219`.
- **The application tools, corrected**: the kit's compile hands pages to the compiler under its names
  (`<name>.v<N>.sutra.yaml`, as the server's compiler) and gives every problem back under the folder's, so a valid application compiles on V8
  (it was refused `RCH-2141`); an engine failure is a problem (`RCH-2001`), never a pass. The standalone store keeps previews and drafts per
  author and never overwrites a decided version; a draft sent again with another `base` is rebased (the second draft made before an
  approval no longer dead-ends); the base and visibility rules are the server's (approvers hold `genui:approve`; an approved version needs
  what it requires); a per-person cap with previews making room, and `AppStore.delete` for the host. Application pages get `RGK-130`,
  `RGK-134` and `RGK-135` (an application's `link: {page, args}` route allowed). Any malformed YAML is `RCH-2001` (depth 40, no list keys,
  dates stay text, large numbers). Kept versions are read with the check's limits and an unreadable one is said, not a crash. Honest
  answers: `stored: false` with `exists_note` for content already decided, a scenario with nothing judged is not a pass, an expression the
  runner cannot read is not sent and not judged, the server's `options` are read; the driven reader holds the caller's permissions only.
  Names reach the Drishti paths only through the one segment check; the line diff is bounded.
- **The application tools, further corrections**: a state or control set from an expression the drive runner cannot read is unknown, never
  true (what depends on it is not judged); `RGK-212` is `check_code`'s own `ladder` (no Python copy of the rule); the generated-path cases
  moved to `spec/1/genui/generated-layers-cases.json`, on the class path of rachana-core, so the kit and a Drishti server run one file; the
  render vocabulary is the contract's 7bb7da52; the kalpana-data fixes merged in.
- **The GenUI kit's build loop, kit half** (`tools/sajha/docs/TOOLS.md`, "The build loop"): `put_brief`, `plan_app`, `get_work_order` and
  `score_run` on the standalone backend, with the application brief (`brief: 3`, the draft application part of Design Brief 3,
  `schemas/build/app-brief-3.schema.json`) and plan (`app-plan: 1`, draft, `schemas/build/app-plan-1.schema.json`) as names and words only. A shippable brief waits for a person's approval in the host's screen (no
  tool approves); a plan is checked whole (pages, contracts offered, archetypes from the library or `needs-mockup`, acceptance coverage,
  the ladder, a skeleton of stub pages through the application check) and frozen or not at all; a work order is one page's slice of the
  plan; rounds and budgets end a run as `incomplete`; the score row leaves unmeasured columns empty. A brief with `reference:` is an
  evaluation task and its person's `propose_app` refuses it (kept in memory only: lost at a restart, not yet a guarantee). A freeze says
  `skeleton_proven`; `score_run` answers `complete: not-judged` until the kit sees check results; approvals are audited. Every answer carries `next`. The Drishti backend answers `RGK-275` until the
  server's half. New kit codes `RGK-260` to `RGK-275`.
- **GenUI kit fixes**: a page control with only `kind`, `id` and `label` (a search box) is no longer read as a hand-written link
  (`RGK-135`); a scenario's or a driven session's `action:` step also finds the page's tools (`page: tools:`), not only actions of panels; `dryRun` is
  not judged when nothing was sent; the runner reads the empty list `[]`; a work order's language card says the application's level.
- **The drive runner reads an effect's `when:`**: a comparison `==` or `!=` of two values it reads (`null` is empty), or one value it
  reads; a false `when` skips the effect, and one it cannot read skips it with "not judged" (a write so skipped makes the outcome not
  judged). A click on a panel whose `rows` are an expression it cannot read (a tree table built with `map`) is not judged, and so are the
  overlay and state assertions after it, instead of failing as a click on a panel with no rows.
- **The Kit's tool-call log** (`tools/sajha/docs/TOOLS.md`, "The tool-call log"): off as shipped; with the `call_log_folder` setting each tool
  call adds one JSON line (tool, start, milliseconds, outcome code, byte counts, request id) and never an argument value, a row, a file
  body, a prompt or a token; a canary test proves it for success, refusal, error and timeout.
- **`check_code`: the static check of a code panel's bundle** (`spec/1/LEVEL-1.12.md` 2.20.5; L3 contract 6.4). One implementation in Core
  (`com.ash.drishtiplatform.rachana.code.CheckCode`): a Drishti server calls it on the JVM, the tools bundle exports it (`checkCode`),
  `drishti_rachana.engine.Rachana.check_code` and both backends of the GenUI kit call that. The script is parsed by a parser of classic
  scripts that runs nothing, with its scopes resolved, and checked against the panel's stored declaration and the contract's
  `render-vocabulary-1.json` (read from the file, no second list). Codes `RCH-2190`..`2196` under their own heading `bundleCodes` in
  `spec/1/language-tables.yaml`; each problem has its line and column. A pass names the bundle by its hash; the report also lists what the
  bundle does (the input events it hears, `capture`, `canvas`, `measure`: the facts the ladder refusal `RGK-212` is decided from) and what the
  check could not see.
- **The declaration hash goes through the one canonical writer** (`app.CodeDeclarations`, 2.20.6): `CheckCode.declarationHash` builds a
  panel's stored form from its map (absent parts empty, state lists and actions sorted, keys sorted by code point) and hashes it, so the
  compiler, the tools bundle and the server's store write the same bytes. The report's facts name the input events `inputEvents`.
- **Kalpana Kit data sources: SQL and REST tables from one file** (`drishti_rachana.sources`, `docs/KALPANA_FIRST_HOUR.md`). `kalpana-data.yaml` declares
  sources (any DB-API 2.0 driver the bank installs, imported by name; REST over `GET` with the standard library) and tables (declared columns only,
  `key`, words, units, masks, a row rule over the caller's claims, limits). `DataHost` serves them through the protocol: the query tree becomes one
  parametrised `SELECT` (filter, sort, columns, paging, `group`, `distinct` pushed down; anything else `rdp.query.unsupported`); REST answers go
  through the host's own evaluator and are refused over the cap, never cut. Read only in five layers (no SQL from a request, an author's `select:`
  wrapped and checked, a read-only session where the driver can say so and every read rolled back, `GET` only, every write `405
  rdp.write.unsupported`). The reader's own rights by default; a service-account table needs a row rule or `everyone: true`. Limits refuse with
  `rdp.limit.rows`, `rdp.limit.time`, `rdp.limit.rate`. One audit line per read without a value. `DataHost.set_caller` names the caller from the
  request's headers; `python -m drishti_rachana data introspect | check | query | describe`. The Kit's setting `data_sources` loads the file and
  describe_data answers its tables (refused with `backend: drishti`). `==`/`!=` against an empty value answer as SPEC 4.6 says (empty equals
  empty) in the Python host and in SQL; Postgres reads start with `SET TRANSACTION READ ONLY`; `headers` is a reserved claim name; a host
  with no `audit` function gets the read line in the log. `starts_with`, `ends_with` and `contains` never match an empty cell, in Python
  and in SQL. A file holding `Authorization`, `Cookie`, a password in a connect string or user information in `proxy` or `base-url` is
  refused. The REST byte limit holds across pages and counts the bytes the service sent. In caller mode a request without a forwarded header is
  refused, never read with a `token-env`. An empty or blank claim matches no row. A malformed filter still gets its read line. On SQL Server
  `[` in a `contains` or distinct search is literal. Proof: the protocol cases run against SQLite tables and answer as the
  in-memory host. Example: `examples/kalpana-data`.
- **`form.save.stamp` (drishti profile): the server writes who approved, when, and the status an approval gives.** `stamp: {by, at,
  status: {field, value}}` names the record's fields; when the last approval releases a change, the host sets `by` to the approvers,
  `at` to the time of the last approval and `status.field` to `status.value` (text). It needs `approval: one` or `two`; no form field may
  bind a stamped field (`RCH-2058`), and the keys are in the Sutra schema.

### Language level 1.10

**Applications (`spec/1/LEVEL-1.10.md`), checked.**

- **Every expression of 1.10 is checked** (`RCH-2101`, one check, `SutraExpressions`): a page's `on:` lists, a what-if's inputs and preview, a
  page tool's effects and menu, a flow's key, step labels, `when`, `next` and `back`, effect arguments, copy text, an export's name, a form field's
  and a form rule's `when`, and the navigation of an application. Conformance: `problem/level-1-10-expressions`.
- **`event.<field>` is typed by the event**: a field the event does not declare, or any field on `enter`, is `RCH-2145`; `event` is a reserved
  field id (`RCH-2151`). A grid form's key need not be a field (`RCH-2058` stays for other forms). `RouteRef.page` is written last.
- **The view carries a form's 1.10 keys** (`PanelView.form`: a field's `when` and `shown`, a rule's `when`, `action`, `optimistic`); a flow's key is
  never null. A page `on:` list's words come from `AppKeys`.
- **The screen operation `view` takes `event` and `flows`**: a host binds an event, or a flow's step and draft, without `fire`.
- **Fix hints**: `number()` names `value(x)`; `rowKey` on a table names a grid.
- **No level is ordered as text** (`LevelOrderGuardTest`, Java, JavaScript, Python); the one it found, in the library gates, is fixed.

**Painted in the browser (levels 1.11 and 1.12).**

- **Element panels** (`el.<name>`, contract 1.11) are drawn as their custom element with the view's options, each data place filled from its
  dataset, two-way binds written back to the state on the bind's event, and `on` lists run with the event's detail. The view's elements pin is
  compared with the loaded Elements release first; on a difference the panel shows its alt and why.
- **Code panels** (`kind: code`, contract 1.12) are mounted through the sandbox host library by names, with the page's state store and the
  panel's own `on` lists; where the sandbox is off or unhealthy the panel shows its alt, its why and the reason.
- **An event and a flow's draft are bound with the screen operation `view`** (`event`, `flows`): the page no longer uses `fire` to hear an
  event, and a flow's draft no longer opens the screen again.

**Painted in the browser (level 1.10).**

- **Pages of an application are painted in the browser.** `<rachana-view>` paints a ViewModel of contract 1.10: the effects `go`, `submit`,
  `refresh`, `fire` and `export` go to the page's host in the order the list gives them (what follows a `submit` runs only once the answer is
  sent), `copy` puts the text on the clipboard, a page's `on.enter` runs once after the first bind, and an event runs only the list of the
  bind that hears it. Page links ask the host for their address and go through its `go`.
- **Flows in steps.** A flow panel is drawn as a stepper with one step at a time and the form's own fields; the step's checks and the next
  step come from the runtime, the status and the draft from the server; a read-only status shows every step's values and no send.
- **Edited tables and grids send change requests.** One request per row to the action the form names; the server's values stand while the
  change travels (unless `optimistic`), and pending, waiting-for-approval and refused rows are said on the panel.
- **Scenario and preview marks.** A panel that reads a what-if entry is marked as a scenario; a preview evaluated by the runtime is marked
  as such and replaced by the server's answer.
- **A navigation model for the host's chrome** (`navModel`), from the application's AppView.

## 1.11.0 (2026-12-30): language level 1.9

**The release of language level 1.9 and Drishti Elements 5.0.0.** A Sutra written for 1.8 compiles to the same result, byte for byte. The fragment
libraries are written for 1.9, and a Sutra uses fragments of its own level or below: a Sutra that uses a library fragment declares `rachana: 1.9`
(below it the use is `RCH-2008`). Raising the level line is the only change such a Sutra needs; one that writes an earlier grid word gets the
warning `RCH-2049` naming the new key. The painter is Elements 5.0.0, whose grid takes clearer option names; the compiler writes only those, so a
compiled page raises no "earlier spelling" line in the browser console.

- **Drishti Elements 5.0.0 is vendored** (`js/vendor/drishti-elements/5.0.0/`, replacing 4.2.1; the pack of commit `00b27953`, a release candidate
  until the release cut), with Elements' `LICENSE` and `THIRD-PARTY-NOTICES.txt` beside it. Every pin moved with it: the poms, the Python assets and
  their wheel mapping, the command line's site, Studio, the test pages and the guides.
- **One step vendors an Elements release** (`tools/js/vendor_elements.py --elements <checkout> --version <v>`): the pack Rachana reads, Elements'
  `LICENSE` and `THIRD-PARTY-NOTICES.txt` beside it, every pin of the version moved (the poms, the Python assets, the command line, the tests and
  the guides) and the row of `js/vendor/README.md` rewritten with the commit, the command and the pack's SHA-384.
- **Documentation checked against the code:** language level 1.9 and Java 25 in the README, library versions, the server jar's name and how the conformance cases are run.
- **Studio starts on Elements 5.0.0, and the browser checks build at level 1.9.** Studio no longer passes `label` to the designer shell (Elements 5.0
  keeps that name as a read-only default, so a host value stopped the page before it was ready); the title still names Studio. The paint check's
  added Sutra, which uses `core/ranked-bars@1`, declares the level of the example's own Sutras (`RCH-2008` below 1.9), and the catalogue test reads
  each fragment's level from its file.
- **More BI product names on the guard's list** (`config/names-not-used.txt`).
- **Language level 1.9: clearer names for seven grid layout words** (SPEC 2.17, `spec/1/LEVEL-1.9.md`): `showWhen`, `fixedPlace` and `fixedPin` on a column;
  `filterRow`, `statusItems`, `sidePanel` and `grandTotalAt` on a grid or live panel. The earlier spellings stay valid at every level: a Sutra of 1.0 to 1.8
  compiles as before, byte for byte; at 1.9 an earlier spelling is the warning `RCH-2049` naming the new key, both spellings written is `RCH-2050`, and a new
  name below 1.9 is `RCH-2008`. ViewModel contract 1.9 carries the new names for a Sutra of 1.9; a painter of contract 1.7 or 1.8 gets the names of 1.7
  (`Contract19`), the same view a Sutra of 1.8 gives. The seven pairs have one home, `GridKeys.RENAMED_19`. Conformance: `sutra/level-1-9/grid-names` and
  `problem/level-1-9-grid-names`; the cases of 1.7 are unchanged.
- **A guard keeps other companies' product names out.** `config/names-not-used.txt` lists them; the commit gate (`guard names-not-used`) fails on any of them in a tracked file or a file name. Vendored folders and released changelog sections are not read.
- **Other BI product names are out of the text.** The slicer hint and the function descriptions describe the behaviour; the names are added to the guard's list.

## 1.10.1 (2026-12-29): language level 1.8

- **Elements 4.2.1 vendored** (`js/vendor/drishti-elements/4.2.1`, the same libraries as before): a chart category the reader may not see is drawn as the mask, a bar thinner than a pixel can be clicked, and a slow live answer is no longer cancelled by the next tick. `drishti.elements.version` and every page that loads the pack name it.

## 1.10.0 (2026-12-19): language level 1.8

**Needs Java 25.** Every Java part of Rachana (the compiler, the data and live hosts, the server, the Java command line) is built for Java 25 and no longer runs on Java 21. The JavaScript bundles,
the Python package and the painted page do not need Java.

The language level stays 1.8 and the ViewModel contract is unchanged: a Sutra written for 1.9.0 compiles to the same result.

### New

- **A fragment card in Rachana Studio.** Choosing a fragment shows what it is for ("Use it when"), its tags, a small preview painted from its reference view, its parameters as a form, and the YAML that Insert
  will write. One search box covers names, descriptions, use cases, tags and keywords. A table parameter takes "Only rows where" filters. After Insert a line says whether the Sutra still compiles, and each
  problem is a click to its line. Every fragment of the shipped libraries inserts and compiles without an error.
- **An AI answer can decline or ask back.** A model that answers through Rachana's answer schema may say that it cannot answer (`DECLINED:`) or ask a question (`ASK:`) instead of drawing panels.
  `AnswerSchema` (Java, experimental: `build`, `fragment`, `read`) builds the schema from the fragments and tables you offer and reads the answer; the tools bundle has the same reader as `answerRead`.
- **The evaluation can test a local or small model.** `--model direct` asks for one schema-held answer per attempt and sends the compiler's problems back after a refusal; `--card` gives the model a prompt card
  (`eval/cards/sutra-direct.md`), `--shots` examples from the matching fragments, `--extra` further request fields. A local server needs no key. A timed run reports seconds (p50, p95) and tokens per second.

### Changed

- **Drishti Elements 4.2.0** (from 4.1.0), in the folder `vendor/drishti-elements/4.2.0`. Every chart is drawn by one path, several updates of one panel in a row draw it once with the newest, and a map names
  the places it cannot show.
- **Drishti Tools 1.3.0** (`rachana-server`) and **Apache Arrow Java 20.0.0** (`rachana-data`, from 19.0.0).
- The compiler bundles are rebuilt with TeaVM 0.17.1. Their results are unchanged: every conformance case gives the same bytes as before, at every language level. Each is about 3 KB larger (Brotli).
- For contributors: JUnit 6.1.3; the build and its tools need a Java 25 JDK; a build no longer rewrites the committed bundles without their licence line.

### When you upgrade from 1.9.0

1. Run the Java parts on Java 25.
2. Change the Elements folder in your pages from `vendor/drishti-elements/4.1.0/` to `vendor/drishti-elements/4.2.0/` (the script and the style sheet). With the Python package, take it from
   `drishti_rachana.assets.ELEMENTS_VERSION`.
3. If your project pins Drishti Tools or Apache Arrow Java beside Rachana, move them to 1.3.0 and 20.0.0.

Your Sutras, fragments and data services need no change. No public Java API was removed.

## 1.9.0 (2026-12-15): language level 1.8

- **A drill map's shade may carry region codes (SPEC 2.16.2; i11a A3b follow-up).** With `drill`, an item of `shade` may be an ISO 3166-2 code (`AU-NSW`): drawn when the map is zoomed to its country, never at the world level. No new key, no new field (`ShadeItem.code` is a string; language and contract stay 1.8); the cut for a painter of contract 1.7 drops those items with `drill`. Test: `Contract18Test`.
- **A gap no longer loses the rows that arrived while the snapshot was read again (Java `LiveTable.gap`).** The rows the stream sent while a gap re-read the snapshot were queued and never applied; `gap()` now applies them as `open()` does (they are part of the new epoch's first state; if the re-read fails they reach the readers as usual). Test: `LiveTablesTest.aRowThatArrivesWhileAGapReadsTheSnapshotAgainIsNotLost`.
- **`McpStream.patches()` never repeats a quiet read without a pause (Python).** A read that asked the server to hold the answer (`wait_ms`) is the only one that may follow at once; with no waiter free, or a server that answers a long poll at once with nothing, the loop sleeps the feed's interval. It was a busy loop. Test: `test_patches_never_repeats_a_quiet_read_without_a_pause`.

- **Table steps, language level 1.8 (SPEC 2.16.6).** A table entry takes `steps:` (1 to 32 steps: `where add columns group join latest sort limit append pivot unpivot`); Rachana does no maths: it writes the steps as a plan of the frame contract of Drishti Math (plan format v1, canonical JSON, `table.TableSteps`) and sends it in the Data Protocol query document as `frame: { plan, sources }` (PROTOCOL 6.7, `can: frame`, limit `frameSteps` 32). The entry's `where` is the first filter, the entry's `limit` applies to the steps' answer, a panel's `where` over such an entry stays local. Refusals `RCH-2008`, `RCH-2023`, `RCH-2029` (read), `RCH-2070`, `RCH-2071`, `RCH-2074` (plan, reported with `entry` and `step`). A Sutra without `steps` gives the same plan as before. `RowQuery` and the Python host validate and refuse `frame` without running it. Cases: `conformance/1/steps/`, `conformance/1/protocol/frame.yaml` (`needs: [frame]`).

- **The Sutra test set.** `eval/tasks/*.jsonl`: 64 seed, 239 fragment (one per library example, made by `eval/gen/make_fragment_tasks.py`), 53 hard and 40 ending tasks, with fixtures for the library examples and 15 hand tables, several accepted answers per task and 99 held-out tasks (frozen, with a leak guard that also refuses a k-shot of the same fragment). A required number or date of a gold is stated in its question (`--lint-questions`), the `reads` assertion sees the binds, filters and sorts of a data table and leaves out optional columns, and the sort-and-filter tasks reject a draft without the filter, the sort or the take. The runner scores C1, C3, M, D, Q, worst, zero bars and T per run (one JSON score line), takes a generator model that yields drafts or an ending (`ASK:` or `DECLINED:`) and is sent the check's problems, refuses a draft at another level than its task, and adds `compare`. The tests open no socket. Every task is at level 1.8; the mock recording is made again. See AI_GENUI 6.

- **The compiler keeps the libraries it built.** A check, view, patch, fire, plan or stream step that sends the same library files as an earlier one (`files`, FORMAT 5.7) no longer verifies and reads them again: the libraries of the last eight distinct sets are kept for the life of the process, matched by exact content, so a changed file is always verified and read afresh. No answer changes. Measured on the Node bundle (a check of `alert-banner` with core sent): 787 ms before (machine busy, load average about 12), 17 ms after; with core and finance 811 ms before, 25 ms after; the 64-task mock run 2 min 37 s before, 10 s after.
- **`ewma` and `winsorize` are promoted for the Drishti profile** (`spec/1/reserved.yaml` `promoted.drishti`): Drishti's engine supplies them through Drishti Math until Core defines them with the same meaning (SPEC 4.15, 5.11). No language level, no contract level.
- **The two JavaScript bundles carry the licence header.** `tools/js/build_js.py` writes a one-line copyright comment on top of `rachana.runtime.js` and `rachana.tools.js` after the TeaVM build (before the sizes, hashes and SHA256SUMS are taken); the bundles in the Python package are regenerated by it (no other byte changes; both stay under the size guard).
- **`tools/gates.yaml` (the gate list of this repository).** The generators with their `--check` lines, the tier-0 commit checks, the guards, and the merge and batch commands the gates and the drill chain run, in one file read by `quick.py` of the index repository (`python3 quick.py commit`, `merge`, `batch`, `doctor`, `list`). No suite is new; the file only names them.
- **Language 1.8, a chart figure with its own format (SPEC 2.16; i11a K8).** A figure of a chart's `y`, and of a combo's `secondary` (SPEC 2.16.1a), may be written `{ field, fmt }`; its `fmt` wins over the panel's `fmt` for that figure and reaches the view as `Measure.fmt` (no new contract). `RCH-2008` below 1.8, `RCH-2029` for a wrong item. Names alone read as before at every level, and the default level becomes 1.8. Cases: `sutra/level-1-8/chart-fmt`, `problem/level-1-8-chart-fmt`, `sutra/level-1-8/chart-fmt-secondary`, `problem/level-1-8-chart-fmt-secondary`. Elements (axis, label and tooltip per series) and Rupaka (`ChartWords` writes `fmt` per figure instead of refusing differing formats) follow.
- **Every bundled library, fragment and example Sutra is written at 1.8** (the newest-level rule; their `MANIFEST.sha384`, fragment catalogue and signed packs regenerated); the example-compat tests read each example at 1.8 against 1.7 (and 1.7 against 1.6 where 1.6 can read it). The refused-but-valid ratchet of `schema_cases.py` is 302 (three semantic refusals of 2.16 and 2.16.2 added).
- **Language 1.8 and ViewModel contract 1.8, four keys for the painters (SPEC 2.16.2 to 2.16.5; i11a A3b K9 to K11).** A map's `drill: true` (`GeoMap.drill`: a click on a shaded country zooms to it and draws a crumb back; the world map only, `RCH-2023` with `region`); a box chart's `outliers: <list field>` and `count: <number field>` (`DataChart.outliers`, `.count`: the server works both out, the count is drawn in the tooltip only; box only); a live chart's `bucket: <duration>` (`DataChart.bucketMs`: needs `last`, no wider than its narrowest window, `RCH-2023` / `RCH-2012`; the server buckets the time `x` and combines with `agg` on every re-ask, the painter never adds up). Contract 1.8 exists now: stamped only when a document uses a word, cut for a painter of 1.7 (`Contract18`), never refused. Below 1.8 the keys are `RCH-2008`, a wrong shape `RCH-2029`. Cases: `sutra/level-1-8/{map-drill,box-outliers-count,chart-bucket}`, `problem/level-1-8-{map-drill,box-outliers-count,chart-bucket}`. Elements (`Map.drill`, box outliers and count, `bucketMs`) and Rupaka (MAP, BOX and LIVE_CHART leave the old painter) follow.

- **Language 1.8 and ViewModel contract 1.8, the looks of a chart (SPEC 2.16.7; i11 A4b).** A chart takes `labelDensity` (1 to 100), `labelPosition` (`outside`, `inside`, `centre`), `labelStyle` (`percent`, `value`, `name`, `name-percent`; pie, donut, funnel), `valueAxis { min, max, log, gridlines, show }`, `categoryAxis { rotate, show }`, `legend` (`bottom`, `top`, `right`, `none`) and `tones` (a figure or a value of `by` to a tone word, never a hex colour: the theme owns colour); `split` may be a mapping `{ field, columns, max, sharedAxis }`. The view carries them as `DataChart.labelDensity`, `labelPosition`, `labelStyle`, `legend`, `valueAxis`, `categoryAxis`, `tones` and `multiples` (`split` stays the field, so a painter of 1.7 still draws the small multiples); a painter of contract 1.7 gets the chart without the looks. `RCH-2008` below 1.8, `RCH-2029` a wrong shape, `RCH-2011` an unknown key of a mapping, `RCH-2023` a look on a type that does not draw it or on a chart that follows a live table (`last`). A chart that writes none of them gives the same view as at 1.7, byte for byte.

## 1.8.0 (2026-12-12)

- **Elements 4.0.1 release pack** (`--with-uses`, the same library list as before, cut from the Elements 4.0.1 tree; release sha256 of the full one-file pack `8ba034ec547a2f6d253dae2d34d21d95e672b245b36ab10fc21399789bba9657`): the chart report draws the server's `labels` and `smooth`, the pivot draws `subtotalsAt: bottom` and the tree's `toneBy`, the cell words (bar, heat, icon, tone) of a matrix; the designer graph's classes no longer collide with the grid's heading rows; every pin updated.
- **Language 1.7, chart `labels` and `smooth` (SPEC 2.15.8).** `labels: true` writes `DataChart.labels` (each mark shows its figure; the painter owns where), `smooth: true` writes `DataChart.smooth` (curved line series: `line`, `area`, `combo`; `RCH-2023` on another type). A non-boolean is `RCH-2029`, below 1.7 `RCH-2008`. Conformance: `chart-labels-smooth`.
- **Language 1.7, keys17d: the grid's plain layout words (SPEC 2.15.11).** A grid or live column takes `group`, `columnGroupShow`, `movable`, `lockPosition`, `lockPinned`, `tooltipField`, `headerTooltip`; the panel takes `rowNumbers`, `floatingFilters`, `pinRows`, `statusPanels`, `sideBar`, `groupFooters`, `grandTotalRow`, `dir`; the pivot takes `columnTotals`. Each is the Elements grid's own word, additive (`RCH-2008` below 1.7; a contract 1.6 painter gets the fields cut); none computes, applies a rule or writes. ViewModel `Grid`, `GridColumn`, `GridPivot` carry the fields.
- **Canvas parity, row 5 fixes: the rules editor's cards collapse, the short form shows only when the panel has it.** The Studio pins Elements 4.0.0-dev.e697c7c (pack re-cut with `--with-uses`) and gives the Format pane the panel's `format` (`formatSections` env), so `format.conditional` is drawn only for a panel that already has short-form rules; cards show header, summary and preview and open only while edited or added; chip text in the colour-per-value preview reads by contrast.
- **Canvas parity, row 5: conditional formats have a rules editor.** The Format pane draws a chart, table or matrix's `format.rules` and `format.conditional` with Elements' rules editor (the lazy part `drishti-designer-rules`, in the re-cut pack `4.0.0-dev.45ae43c`) instead of JSON text: a card per rule (a rule on a measure, a colour scale, icons, a colour per value), Add a rule, move, remove, the words of what is wrong. It offers the panel's measures and fields (`formatSections(family, type, env)`); the value in and out is the list the key already holds, written by the same `setFormat` command, one command per change. No new key. Row 5 leaves the parity gaps (`EXPECTED_GAPS` is 9, 11, 15).
- **Canvas parity, row 5: conditional formats have a rules editor.** The Format pane draws a chart, table or matrix's `format.rules` and `format.conditional` with Elements' rules editor (the lazy part `drishti-designer-rules`, in the re-cut pack `4.0.0-dev.c31f08d7`) instead of JSON text: a card per rule (a rule on a measure, a colour scale, icons, a colour per value), Add a rule, move, remove, the words of what is wrong. It offers the panel's measures and fields (`formatSections(family, type, env)`); the value in and out is the list the key already holds, written by the same `setFormat` command, one command per change. No new key. Row 5 leaves the parity gaps (`EXPECTED_GAPS` is 9, 11, 15).
- **Language 1.7: the items of `tests` are typed (SPEC 2.15.12; parity row 11).** The analytic profile's `tests` (1.6, items any mapping) takes at 1.7 the report's own words: `name`, `panel` (the report's `visual`) or `measure`, `by`, `filters`, `date`, `row`, `column`, `expect` (a number, `[low, high]` or `{ min, max }`), `tolerance`, `role`. An unknown key or a value of the wrong shape is `RCH-2029`, no target `RCH-2022`, both `RCH-2023`, a panel the Sutra lacks `RCH-2304`; a Sutra below 1.7 keeps any mapping. Rachana only checks; the host runs. `SutraKey.Context.level()` (optional, default null) tells a key's reader the level. The conformance runtimes answer the profile `analytic` for a case that names it. Cases: `problem/level-1-7-tests`.
- **Canvas parity, rows 1 and 10: the Fields pane and the YAML pane know the model.** The offer may carry, per column, `label` (the model's display name), `description`, `folder`, `hidden` and `key`, and `perspectives` (`{name, title, fields, measures}`). Fields lists the measures first, shows display names and descriptions, files columns in their folders, opens a date into its parts (year to day), shows the model's hierarchies, leaves hidden columns out and searches names, display names and descriptions; a Perspective choice writes the document's `perspective:` (producer `setPerspective`, one command, undoable) and the tree keeps only that perspective's fields and measures. Inside a well (or a `field:` / `by:`) the Advanced YAML pane suggests the same fields and measures. Row 5's rule editor stays a gap (an Elements control).
- Studio, C3 row 15 and row 9: open items are tabs (each open Sutra keeps its own text, undo history, selection and read-only state; a changed tab is marked and asks before it closes; the last one stays); + New offers Report, Board, Theme, Table and Model through the optional host method `create(kind, opts)` (a report opens as a new tab; the other kinds answer in words with a link to their page). The page's note now says the rows each question returned and its time (`marks[].rows`, `marks[].ms`, additive) and PERF lint reads that time.
- **Canvas parity, rows 2 and 13: proofs.** The Add button of every field of the Fields tree (the drop without a mouse) is proven in the browser check; the writer's undo depth of 200 (more than the old designer's 100) is proven in node. Both gaps closed in `parity_rows.json`.
- **rachana-brief: its static word tables are unmodifiable.** `RmkCodes.ALL`, `Kinds.BY_WORD`, `Words.VISUALS`, `Describe.CANVAS_KEYS`, `SutraYaml.WORDS` are built once and wrapped read-only, so a module that carries the jar passes the conformance check C12 (two people at once).
- **Language 1.7, the cell words (SPEC 2.15.10, 2.15.10a, 2.15.9).** A pivot figure (`values[]`) writes its own `tone`, `icon` (agg none), `bar` and `heat` into `Cell.tone`, `.icon`, `.bar` and `.level` (the bar and the scale over the leaf cells of that figure; a non-boolean is `RCH-2029`, `icon` and a templated `tone` without agg none are `RCH-2023`); `subtotalsAt: top | bottom` (`Pivot.subtotalsAt`); `tree.toneBy` for the sunburst and icicle modes (`Tree.toneBy`); `metric.valueIcon`, an expression (`Cell.icon` of the value; `icon` stays the panel's header icon on every kind). `Rachana.at(level)` now knows the format names of its level. Conformance: `matrix-cells`, `tree-tone`, `metric-icon`, `level-1-7-matrix-cells`.
- **Canvas parity, row 25: a read-only item and Save a copy.** When the host's `open` answers `readOnly` (a shipped sample), Studio says so in words, the Save button is off, the writer refuses every change in words (the one `edit` path) and the text pane is locked; a new header action Save a copy calls `host.save(path, text, {copy: true})`, and the host answers the NEW item's `path`, which the document is from then on and which is writable. The fake host takes `seed.readOnly` and `copy`.
- **Canvas parity, row 11 (the design lint): A11Y, LAYOUT, PERF.** `rachana_studio_lint.js` reads the document and adds warnings under the compiler's problems in the Problems dock (each on its panel's line; a click goes to the panel): a data panel with no title, label or alt, an image with no alt, a chosen colour that does not read against the theme background (WCAG, at least 3), two panels of one page that overlap on the placed grid, and a panel the host took over a second to draw (`ms` on its ViewModel panel). `data-problems` still counts the compiler's problems; `data-lint` counts the warnings. The expected-value checks (`tests:`) are not built (they need the server).
- **Canvas parity, row 3: rename an id and follow it.** The Properties pane's first section names the selected panel (and its page) and renames it with one producer, `renameId`: it follows a page's phone and tablet lists (`order`, `hide`, `wide`, `span`), a brush's `interact.to` targets, a panel's `tooltip` and `drill-to.page` (when a page is renamed). Any other place that still says the old id (an effect's target, a `$.id` row) stops the rename in words, with its path; a taken or badly written id is refused; one command, one undo.
- **Canvas parity, row 4: Drill.** Under Fields, the panel's `hierarchy` (a choice from the offer's `hierarchies`, or a typed name when the host lists none) and `drill-to` (a page of the Sutra and the field it carries) are edited by one producer, `setDrill`; a page that is not in the Sutra is refused in words. Additive: the offer may answer `hierarchies` (names or `{name, levels}`).
- **Canvas parity, row 18: Move to the model and DRS-9154.** A report-only measure refuses a name the model already has (`DRS-9154: '<name>' is a measure of the model: a report's own measure takes another name`; the model's measures are the offer's columns of role measure), before anything is written. When the host's `offer` answers `modelHref` (the model's page), each report measure has a Move to the model link to it. Additive: an optional key of an answer, no new method.
- **Studio test: the start page's starter Sutra compiles.** `test/start_starter.test.mjs` runs Rachana's own compiler (the analytic profile, host level) over the exact text Rupaka's start page writes for a new report; it needs `version`, which the starter now has.
- **Canvas parity, row 26: the start page of drafts (Rupaka's home) is proven.** The parity table may name a proof in Rupaka's checkout (`rupaka:<path>`); it is looked up when `RUPAKA_HOME` names the checkout (the gates set it) and listed as not looked up otherwise. No M row is without a proof now.
- **Canvas parity, row 14: Propose after reopen.** `host.open` may answer `proposed: true` for an item that already waits for its reviewer; Studio takes it (it used to reset it, so a reopened proposed item offered Propose again). The button only shows the state: a save is still decided by the host, and its refusal is said in words. Proof: two more steps of the row.
- **Canvas parity, row 14: Propose with a note (four eyes).** A Propose button (Publish where the host's `open` says `reviewRequired: false`) is in the header: it asks to save unsaved changes first, then Elements' own Propose dialog asks the note for the reviewer, then `host.propose(path, text, note)` files it; the button then waits ("Already proposed"). A host without `propose` shows the button off, with the reason. No new port method (`propose` was optional already); `open` may answer `reviewRequired`.
- **Canvas parity, row 8: the old designer's arrow keys.** On the page, Shift+arrow resizes the selected panel by one column or row and Left or Right alone moves it one place earlier or later (Up and Down alone still select the neighbour; Alt+arrows as before); each is one command. Proof in `parity_rows.json` (the row's gap is closed).
- **The canvas S8 prep: the parity table as a test.** `test/parity_rows.json` holds the 28 rows of the canvas parity table (C3 section 6) with the tests that prove each (file and exact test words, looked up in the files) and, for every row the old designer did that the canvas does not yet prove, the gap in words; `test/parity.test.mjs` fails when a named proof disappears, when an M row has neither a proof nor a gap, or when the list of M rows with gaps changes (it only shrinks). `PARITY_REPORT=1` prints the gaps. The old designer is removed only when no M row has a gap.
- **The canvas S7 (the phone half).** A phone shows one of Passage and Page through a two-button switch in the tools bar, and Fields and Properties are bottom sheets opened from the tools bar (one at a time; Escape closes); the passage pane ends in a sticky bar that counts the open questions and inferred rows and takes the focus to them. Tablet drawers, F6 and the arrangements A, B and C are as before. The Page section of Properties also edits a page's `phone:` and `tablet:` display (`order`, `hide`, `span`, `wide`; `default` and `summary` for the phone): the panels in their order with Earlier and Later, hide, wide and span per panel, one command per click, the panel ids checked against the page (`RCH-2310`). `studio_check.py` now walks every theme (Simple, Simple Dark, light, blue, green, crimson, terminal, wallstreet) at 390, 768 and 1440 (no overflow, every pane's text reads with contrast of 3 or more; `STUDIO_SHOTS=<dir>` also saves one picture each), and a keyboard-only run (F6, type, Tab, Enter) composes a panel and selects it, with a check that every button, field and select in the panes has a name.
- **The canvas S6, the Passage pane (the UI half).** Describe in words (a box, Compose and Describe buttons), the Plan table (a mark per row: bound, inferred with a dashed border and a Confirm button, question), Questions with up to three candidates each, paragraph and panel selection both ways, and "keep mine / take the passage" for a panel changed on the canvas and in the passage. Everything goes through `host.passage(op, args)` (`read`, `compose`, `answer`, `describe`): strict form only, there is no free-prose control. The answer's `ops` (the yaml-write names) or its `text` are applied as ONE `writer.change` ("Compose passage") with `base` = the text that was sent and its SHA-256 `textDigest`; an error from any op, or a document that moved, is no command and the words are shown. With no pipeline (a host without `passage`, or one answering state `none`) the pane says so in words and draws no input, Plan or Questions. `panelHash` and `sha256` (`rachana_studio_passage.js`) are the Java side's `PanelHash` and `Canon`: a panel read back from the text hashes to the `doc.passage.body` the composer wrote. Tests: node (the seven composer ops vectors through Elements' real yaml-write; one command, one undo; panel hashes equal) and `studio_check.py` on a fake pipeline.
- **The canvas S5, Properties: the pane that edits the selected panel, the page and the document, every change one command of the one Sutra writer.** Sections: Visual (the picker lists the host's `visuals`; changing it asks before it drops wells or format keys the new visual does not take), Wells (chips per well with add, remove and reorder; a field-parameter well is shown and left to Advanced), Top N and sort (`limit` 1 to 100000, `sort: {by, desc}`), Format (generated from the visual's format family: the host's `formatSchemas` through Elements' `formatSections`, `formatValues` and `formatChange`; JSON-valued settings are held as text), Filters at the three levels (document, page, panel; the seventeen operators of 1.7), Controls (id, kind, label, field, scope, page, default; at most 12), Interactions (document `interact` and `selection`, page and panel `interact`), Page (title, layout, tooltip, drill-target) and report-only Measures (`measures:`, with Try it: the measure is added to a copy of the text and checked and previewed by the host, nothing is written). Every producer patches only the key it touches through the yaml-write primitives; an inline `{ }` target is refused in words naming Advanced. No key outside Sutra 1.7 is written (a node test reads every key it writes against `docs/rachana-keys.json` and SPEC LEVEL-1.6). `StudioHost` gains the optional methods `visuals(ctx)` and `formatSchemas(ctx)` (a stated absence when missing). Tests: node, table-driven over the eight format families (schema to form to Sutra to valid against the schema and back to the original bytes), and `studio_check.py` edits one panel end to end.
- **The canvas S4, the rest: panels resize by their edges, fragments go where the canvas puts a panel.** (1) The selected panel on the page has a frame with three handles (right, bottom, corner): a drag snaps to whole columns and rows (`dragResize`, `rachana_studio_drag.js`: `span` 1 to 12 and `height` 1 to 24, from the grid the painter laid out) and is the same `resize` command as the buttons and the keys: one command, the selection kept, undo gives the bytes back. A panel written in flow style `{ ... }` is refused in words that name Advanced (the choice for 4d: the person's text is never rewritten behind a drag; nothing is converted). (2) A fragment from the palette goes after the selected panel, or to the end of the page being edited (`pages[n].panels`), as `insertItemText` at a list and an index (`insertUse(..., at)`, `writer.insertFragment(frag, values, tables, at)`), and the new panel is selected; with nothing selected and no pages it is still the end of `panels:`.
- **The canvas S4: panels move, resize, duplicate, delete and are added on the page, by key and by button; the compiler can say where a panel was written.** (1) `Panel.srcLine` and the ViewModel's optional `PanelView.srcLine` (design time, preview only: the line, in the Sutra text, of the item that made the panel, the `use:` item for a fragment's panel; absent when unknown, never 0; not a Sutra key, nothing a written file can say). It is stamped only by a design build (`LiveScreen.design(true)`, `ViewBuilder.withDesign()`, the case's `given.design: true`), off by default, so a served ViewModel and every golden are byte for byte what they were; one new conformance file (`sutra/design-src-line.yaml`) holds the design golden and the same Sutra without the option. (2) Studio: the writer's selection is a list and history keeps the selection before and after each command (undo puts both back); structural commands (`move`, `duplicate`, `remove`, `addPanel`, `addPage`, `resize`, `place` with snap and push-down) answer `{text, select}` through the one write path and work on nested panels (tabs, groups); `insertUse` writes through Elements' `insertItem`; `lineMap` walks tabs, groups and overlays; the `use:` heuristic of `pathOfPanel` is gone. Keys: Alt+Arrows move and resize, Alt+Shift+Up/Down height, Ctrl+D duplicate, Delete remove, Up/Down select the neighbour. Elements pinned to the dev pack carrying the patch primitives.
- **Linked brushing and the page clock: language level 1.7 (SPEC 2.15, LEVEL-1.7.md; ViewModel contract 1.7; release 1.8.0 carries language 1.7, as release 1.7.0 carried 1.6; a Sutra of level 1.0 to 1.6 compiles byte for byte as before, and a Sutra of 1.7 that writes none of the names gives the same view as at 1.6)**: the key `interact` at the top of a Sutra and on a page of the analytic profile (`filter`, `highlight` or `none`; absent is none; linking is opt-in per page, and with `filter` or `highlight` every panel joins the one group unless it says `interact: none`); on a panel `interact: none` or `{ brush: pick | x, by: [fields], group: <name>, as: filter | highlight, to: { <panel id>: filter | highlight | none } }`; and a data entry's `as-of: follow | fixed | <date>` (the page clock the entry follows; an entry without it follows). The compiler writes the one resolved mapping as `PanelView.interact` (`{as, brush?, by?, group?, to?, combine?}`), the clock as `PanelView.asOf` and the base entry of the panel's rows as `PanelView.entry` on each panel that carries either, and the entry's `asOf` into the data plan; a view that carries any is stamped contract 1.7, and a painter of 1.6 gets them cut, never refused (`Contract17`). Refusals in words: `RCH-2008` below 1.7; `RCH-2012` an unknown `brush`, `as` or `to` mode, a bad `group`, an empty `by`, a panel word that is not `none`, a mapping at the top, a bad `as-of`, and **a panel mapping on a page that does not say `interact: filter` or `highlight`** (including `interact: none`; `interact: none` on a panel of such a page is allowed and writes nothing); `RCH-2011` an unknown key of the mapping; `RCH-2304` a `to` that names no panel; `RCH-2029` a `by` that names a field the panel's rows lack (checked against the entry's declared `fields`, its written rows, or, for a panel with `wells`, its field wells; never against the panel's `columns`; the rows of a host table are the host's). Conformance `sutra/level-1-7/interact`, `problem/level-1-7-interact`, `plan/level-1-7-as-of`. `Grammar.LEVELS` gains 1.7 (`DEFAULT_LEVEL` 1.7).
- **One way to link panels (GL1, SPEC 2.15.5)**: at level 1.7 and above `interact` absorbs the analytic profile's `interacts` (a panel; `RCH-2312`, with the words `interact: none`) and a page's `interactions` (`RCH-2311`, with the words `interact: { to: { ... } }` on the source panel); below 1.7 both compile exactly as before. One resolver (`InteractLinks` for the lowering, the parser's pass for the view) gives source, target and mode per page; the `select.<panel>` slots of the lowering read it. Opt-in changes the analytic default at 1.7: a page without `interact` gets no `select.<panel>` slots (a Sutra raised from 1.6 writes `interact: filter`). `selection: single | crossfilter` stays and says how brushes combine; the compiler writes `combine: "single"` in each joined panel's mapping only when the Sutra says `single`.
- **Every library, example and Sutra writer is at the newest language level (1.7; owner rule)**: the ten bundled libraries (manifests, every fragment and example) and the shipped examples are written for `rachana: 1.7`; every golden ViewModel and every library gate (LG1 to LG8) is as before, byte for byte. `tools/conformance/spec_files.py` takes the newest level from the compiler (`LangFiles latest`), no longer a literal. Tests: `js/packages/rachana/test/level17.test.mjs` (the keys through the bundle, and every shipped example that uses no library reads the same at 1.7 as at 1.6), `python/tests/test_level_1_7.py` (the V8 path), `InteractKeysTest`, `InteractLinksTest` and `Contract17Test` (Java).
- **The fold at language level 1.7 (G4 gate; SPEC 2.14.5, 2.14.7, 2.15.4, 2.15.6; a Sutra below 1.7 compiles byte for byte as before)**: (1) **order by kind**: the lowered query of a Sutra of 1.7 or later gains `"order": "rank" | "none"`; with no `sort` the host orders by a date axis first, else, for `rank`, by the first measure descending, else asks no order; `none` is the panel kinds `table`, `grid`, `pivot`, `histogram`, `map` and a `chart` of type `box`, `heatmap` or `histogram` (a plan below 1.7 has no `order`; the host keeps the 1.6 rule for it); (2) **a control of one page**: the analytic profile's control key `page: <page id>` (`RCH-2308` for a bad id and with `scope: report`, `RCH-2304` for a page the Sutra does not hold, `RCH-2008` below 1.7): the `ctl.<id>` slot goes only to that page's panels, `ControlView.page` carries it (contract 1.7, cut for a painter of 1.6, never refused), so a painter shows the control on its page only; (3) **a host kind's panel in a linked page** (2.15.6): it takes a brush by default and gives one only when its own `interact` writes `by` (the resolver of GL1 R2, no new key; a host kind is no longer left out of the resolved mapping); (4) the one-way refusals `RCH-2312` (`interacts`) and `RCH-2311` (page `interactions`) hold for a host kind's panel too (test `FoldLevel17Test`); (5) the text of the `steps` clause of 2.14.7: a `top` filter ranks inside the other filters, those the host moves to `having` included. Tests: `FoldLevel17Test`, `Contract17Test`; the generated spec files, key reference, fragment catalogue and the JavaScript bundles are regenerated (conformance 1.2 to 1.7 unchanged: the analytic profile is not in the conformance runner).
- **Two keys for the live screens (language 1.7, SPEC 2.15.8a; ViewModel contract 1.7; the files of 1.0 to 1.6 and a Sutra that writes neither key are byte for byte as before)**: (1) **`last` on a `chart` panel**, `last: { choices: [30s, 1m, 5m], default: 1m }` (one to six durations as `live.every` writes them, strictly ascending; `default` one of them, the first when left out): the time windows a reader may choose for a chart that follows a live table (`rows: $.<live entry>`, `x` a date or time field). The chart's dataset follows the entry as a live panel's does (`live` with the entry's `tail` capped at 5,000 as its window, no rows), the plan reads the table a window at a time, and `DataChart.last = {choicesMs, defaultMs}`. The word is `last`, never `window` (`window` counts rows). `line` and `area` take none (`RCH-2011`); `RCH-2008` below 1.7, `RCH-2023` when `rows` is not a live entry, `RCH-2029` when `x` is not a date or time field, `RCH-2012` for a bad, unordered, empty, more than six or default-less choice. (2) **`pivot` on kinds `live` and `grid`**, `true` or `{ fields, rows, columns, values, chart, heat }` read by the one `PivotSpec`; it lowers to `Grid.pivot`, which gains optional `fields`, `chart` and `heat`. A live panel pivots the window it follows (at most 5,000 rows), never the whole table; `filters`, `mode`, `totals`, a field the rows lack, more than four levels and more than six values are `RCH-2031`. Classes `ChartLast`, `GridPivots`; conformance `sutra/level-1-7/chart-last` (5), `grid-pivot` (3), `live-pivot` (2), `problem/level-1-7-chart-last` (10), `level-1-7-live-pivot` (5), `plan/level-1-7-chart-last` (1) in Java, Node and Python; schemas, language file, key reference, fragment catalogue, API surface, FROZEN and the bundles regenerated.
- Version 1.8.0 everywhere (poms, Facade, conformance runner, npm packages, Python package, uv.lock); the runtime and tools bundles and `SHA256SUMS` rebuilt with `tools/js/build_js.py`; the key reference, the fragment catalogue and the generated spec files regenerated.

### Also in 1.8.0: expression budgets, Studio and the passage pipeline

- **Counted expression budgets (RCH-011, SPEC 4.12; in progress until slice S4 lands).** Every evaluation counts steps, cells, text and call depth against bounds of 1,000,000 / 1,000,000 / 1,000,000 / 64 and fails with `RCH-2103` naming the bound passed; the error is never caught by `iferror`, `is_error`, `??`, a template or a default, and a panel or control that goes over fails alone. Merged: S1 steps (`ElBudget`, `Charged`, every catch site passes the budget through) and S2 cells, text and depth (conformance `el/budgets`, 38 cases). Under way: S3 the four lowering settings (`rachana.max-steps`, `max-cells`, `max-text`, `max-call-depth`), the per-call and shared budget, `used` in the three facades, the panel and control rule and the let's own budget; S4 the rest of the cases (`conformance/pending/el/budgets-s4.yaml`: 59 expression and 8 view cases, a `budget` key on `sutra` cases) on Java, JavaScript and Python, and the bind-time check (at most 3% slower).
  - *Note added later:* RCH-011 was finished in this same release, 1.8.0 (the settings, the shared budget, `used` in the facades, the panel and control rule and all the cases); "in progress" above is out of date.
- **Docs: Studio's canvas and the passage pane.** WRITING_SUTRAS (Rachana Studio): the five panes, the three arrangements, the phone and tablet tiers, the keyboard, Properties, the design warnings, and the Passage flow (Describe, Plan, Questions, Confirm, keep mine / take the passage) with the refusals RMK-808, 810, 813 and 814; PASSAGE.md lists every `RMK-` code; the expression budgets (RCH-011, counted steps, cells, text and depth) in the language chapter.
- **The strict passage pipeline, step P1 (W8c; new module `rachana-brief`, JVM only, no model and no HTTP client; docs/PASSAGE.md).** Design Brief 2, Binding Plan 1 and Offer 2 as typed values with JSON schemas, canonical JSON (keys sorted, no floats) and SHA-256 digests; the `RMK-` code registry (`RmkCodes`; 8xx are the strict reader's); the closed `period` list written out from `RelativeDates` and checked against it; the strict reader of a passage (`<name>.brief.md`: `#` page, `##` section, `- word: phrase`, front matter without a `layout` key), offer-aware with the longest offered name winning, where a tie or an unknown name is a question with up to three candidates and never a guess; conformance vectors (`vectors/strict`) and a freeze snapshot (`freeze/names.txt`, names only grow); `BriefModuleGuardTest` (the reader imports no binder, Offer, plan, AI or HTTP client).
- **The strict passage pipeline, step P2 (W8c; `rachana-brief`: `bind`, `compose`, `answer`).** The binder (a Brief 2 against an Offer gives a Binding Plan and a report: exact only from the file, a single-model default, fragment parameters and a period are inferred by rule and open a row to confirm, a tie or an unknown name stays a question) and its guard (RMK-501 for any id the Offer does not have; every inferred, question or unbound entry has an open row). The composer writes analytic-profile Sutra values (language 1.7) with the passage as `doc.passage` and a hash of each panel body; the whole text only for an empty document or "take the passage", otherwise ONE list of yaml-write ops (`setKey`, `removeKey`, `insertItem`, `removeItem`, `moveItem`, paths like `pages[0].panels`) that the host applies as one `writer.change`. A panel changed on the canvas is a conflict (keep mine / take the passage, RMK-810); a stale `textDigest` is refused in words (RMK-808). Answer states: ready, review, questions, refused. Tests: zero bindings outside the Offer over randomly altered plans, zero silent inferred entries, the same bytes twice, every vector composes into a Sutra the real compiler reads, ops equal the whole text (`vectors/ops`).
- **The strict passage pipeline, step P3 (W8c; `Describe`).** A panel written as the strict line that composes back to the same panel (fixed templates, no model; the line is re-read, bound and composed and is the answer only when the body hash is equal), with its paragraph digest; a panel the grammar cannot say or a name the Offer no longer has is a stated absence (RMK-812). `PassageService.describe(text, offer)` over a whole text. A patch now moves a panel when its paragraph moves to another page (a conflict when the canvas changed it) and emits `moveItem` for reordered paragraphs; a dropped page keeps its panels. Vectors `vectors/ops` for each. A name offered by two models (Population) is that model's when the passage's front matter names one model (`Vocabulary.scopedTo`); it is a tie, a question, only when both or no model is named. Eval tasks t1-16, t1-17, t5-06. The ops vectors carry `conflicts` and `whole`; the Studio node test applies the eleven through Elements yaml-write.
- **Rachana Studio's canvas shell (i10b canvas S1)**: Studio is rebuilt on Drishti Elements' `DesignerShell` with one layout model for the three arrangements: A (passage and page as tabs), B (passage beside the page, the default) and C (the command line); the same panes in each: Fields (the tables on offer as a tree, then the fragments), Passage (describe in words, Plan, Questions: empty until the passage pipeline exists), Page (the live `<rachana-view>`, select only: a click on a panel shows what is written about it in Properties), Properties (the facts of the selection and the fragment form), Advanced (the Sutra text with the compiler bundle's problems, and the changes). Which panes show where is Elements' `layoutFor`: on a tablet Fields and Properties are drawers, on a phone every pane is stacked; F6 and Shift+F6 go round the panes. A `StudioHost` port (`studio_host.js`, `STUDIO_HOST_PORT = 1`: libraries, offer(ctx), list, open (with an opaque `version`, `migrated?`), save (with the version), check, preview(text, ctx) answering `{sutra}` or `{viewModel, marks?}`, suggest, propose, addData answering `{added[]}`, passage) is defined, with the static-files host and a fake host; Studio asks only its host and refuses a host of another port number in words. `startStudio` answers `{open, refreshOffer, addData, destroy}` and puts its keys on its root. On a tablet at most one drawer is open, and Escape closes it. `python3 tools/js/build_studio.py` builds ONE bundle `js/packages/rachana-studio/bundle/drishti_rachana-studio.js` (`window.Drishti.rachanaStudio`) for classic-script hosts; the standalone Studio page loads it too. Drishti Elements is re-vendored as `js/vendor/drishti-elements/3.9.0-dev.3197af9` (with `drishti-designer`; a pack of drishti-elements at `ba9a5f4` (`i10/develop` `07e73f2` plus the canvas S2 branch): dev packs are labelled `X.Y.Z-dev.<sha7>`, never carry a `+`, and `ElementsPinGuardTest` and `tools/release/release.py` refuse one at a release) in place of 3.5.1; the fire-vector test now also finds the panels of overlays.
- **The matrix words of the pivot panel (language 1.7, SPEC 2.15.10; ViewModel contract 1.7; additive, a Sutra of level 1.0 to 1.6 compiles byte for byte as before).** `values` (1 to 8 figures in a cell, each `{ field, label, fmt }`), `across` as a list of 0 to 2 fields, `agg: none` with `totalsFrom` (the server worked every figure out and gives every subtotal and total as rows: the binder adds nothing up, no pivot engine is asked), `stepped`, `valuesOn: columns | rows`, `rowSubtotals`, `columnSubtotals`. The ChartBinder pivot is one path for the 1.6 pivot and the matrix. New: `model.MatrixKeys`, `Pivot.stepped`, `.valuesOn`, `.measures`, `.columnPaths`, `PivotRow.rowTotals`, a build for a painter of contract 1.6 cuts them (the first figure of each column), `RCH-2008`/`2022`/`2023`/`2029` for the words, schema and language files, key reference, API surface, bundles and conformance (`sutra/level-1-7/matrix`, `problem/level-1-7-matrix`).
- **The report words of language 1.7 (SPEC 2.15.9; ViewModel contract 1.7; additive, a Sutra of level 1.0 to 1.6 compiles byte for byte as before).** One field or one word each, the server writes the figure and the tone: a metric's `goodWhen` (the delta's tone, `ok` or `bad`) and `spark` (`Metric.spark`), a table or ladder column's `bar` (`Cell.bar`), `heat` (`Cell.level`) and `icon` (`Cell.icon`), a table's `totalFrom` (fills `Table.total` from the engine's row), a gauge's `min`, `show` and `tone` (`Gauge.min`, `Gauge.tone`) and a histogram of bins the server computed (`from`, `to`, `count`). New: `model.Keys17`, `bind.ColumnLooks`, `RCH-2008`/`2012`/`2022`/`2023`/`2029` for the words, the ViewModel schema, language and schema files, key reference, fragment catalogue, API surface, bundles and conformance (`sutra/level-1-7/report-keys`, `problem/level-1-7-report-keys`, `format/report-formats`); a build for a painter of contract 1.6 cuts the new fields. Formats `amount`, `share` and `pct` with the new format fields `maxDecimals` and `scaleUpTo` (the vendored pack's `data/formats.yaml` carries them until the next Elements pack is vendored).
- **Sort by a field parameter (language 1.7, analytic profile).** A sort's `by` takes `{ param: <field-parameter control id> }` as a well does: `RCH-2308` for a control that is not a field parameter, `RCH-2304` for an unknown one, `RCH-2008` below 1.7; the lowered query carries the `field-parameter` slot. A host kind's wells already took `{ param }`. `by` is one name or one `{ param }`, never a list.
- **`ToneWords.nearest(hex)` (reusable, Rachana core, also `toneWord` in the bundles).** The tone word nearest to a hex colour by CIE ΔE*ab on Lab, against the default theme's tone colours of Drishti Elements' token sheet, generated into the class by `tools/tones/gen_tones.py` (no colour is typed by hand); vectors in `spec/1/vectors/tone-words.yaml`. The migrator's use of it (a rule's hex colour to a tone word) is the next step in Rūpaka.

- **Vyuha V-R4 (RCH-001, RCH-007, RCH-013)**: the seven protocol suites that were `verified: false` (`asof`, `distinct`, `graph`, `links`, `masks`, `noninterference`, `noninterference-graph`) are `verified: true`: `protocol_check.py --live` passes all 193 cases, `--reference` and `--python` pass every case they support, none failing or pending. README "Versions that go together" is the pair table Rachana / language level / ViewModel contract / Elements vendored (RCH-007). RCH-013 additions are already in `ops/approval-queue` (the `decide` event carries the row's `hash` unchanged) and `ai/eval-scorecard` (`coverage` and `simulated` columns), with goldens.

- **Rachana Studio's canvas shell (i10b canvas S1)**: Studio is rebuilt on Drishti Elements' `DesignerShell` with one layout model for the three arrangements: A (passage and page as tabs), B (passage beside the page, the default) and C (the command line); the same panes in each: Fields (the tables on offer as a tree, then the fragments), Passage (describe in words, Plan, Questions: empty until the passage pipeline exists), Page (the live `<rachana-view>`, select only: a click on a panel shows what is written about it in Properties), Properties (the facts of the selection and the fragment form), Advanced (the Sutra text with the compiler bundle's problems, and the changes). Which panes show where is Elements' `layoutFor`: on a tablet Fields and Properties are drawers, on a phone every pane is stacked; F6 and Shift+F6 go round the panes. A `StudioHost` port (`studio_host.js`, `STUDIO_HOST_PORT = 1`: libraries, offer(ctx), list, open (with an opaque `version`, `migrated?`), save (with the version), check, preview(text, ctx) answering `{sutra}` or `{viewModel, marks?}`, suggest, propose, addData answering `{added[]}`, passage) is defined, with the static-files host and a fake host; Studio asks only its host and refuses a host of another port number in words. `startStudio` answers `{open, refreshOffer, addData, destroy}` and puts its keys on its root. On a tablet at most one drawer is open, and Escape closes it. `python3 tools/js/build_studio.py` builds ONE bundle `js/packages/rachana-studio/bundle/drishti_rachana-studio.js` (`window.Drishti.rachanaStudio`) for classic-script hosts; the standalone Studio page loads it too. Drishti Elements is re-vendored as `js/vendor/drishti-elements/3.9.0-dev.ba9a5f4` (with `drishti-designer`; a pack of drishti-elements at `ba9a5f4` (`i10/develop` `07e73f2` plus the canvas S2 branch): dev packs are labelled `X.Y.Z-dev.<sha7>`, never carry a `+`, and `ElementsPinGuardTest` and `tools/release/release.py` refuse one at a release) in place of 3.5.1; the fire-vector test now also finds the panels of overlays.

- **Rachana Studio, one Sutra writer (i10b canvas S2)**: every change to the document is one command on Elements' `CommandStack` (`SutraWriter.edit`, `rachana_studio_writer.js`): a fragment inserted from the palette and the Advanced text are the same path (the Advanced editor is Elements' `YamlPane` over the writer's text; `editor.setValue` is no longer a write path). Undo and Redo (header buttons, Ctrl+Z / Ctrl+Y / Ctrl+Shift+Z) give the text back byte for byte, comments and key order included; typing merges into one step. The selection is a YAML path (`panels[2]`) on the writer's one parse; a panel a fragment made selects its `use:` item; the Page, Properties and the Advanced lines follow it, and the mark on the page is the painter's own `selected` attribute (nothing is written into its shadow root). One debounce serves the Check and the Page, each answer with its own sequence number (a late answer never paints over a newer one); a text that does not read keeps the last good page and says why. The Check's problems are listed in a Problems dock (a click goes to the panel, or to the line); discarding unsaved changes is asked on the shell's own dialog (`DesignerShell.confirm`), not `window.confirm`. The `version` of a document is carried through open and save. Elements dev pack `3.9.0-dev.3197af9`.
- **Rachana Studio on a painting host (i10b canvas S3)**: the document's insert keeps its bytes (CRLF, a missing final newline, a BOM) and a CRLF text makes no phantom command; `edit` refuses a moved base and `writer.change(label, producer, args)` runs every producer (S2 read C1-C4). The analytic profile's panels (`pages[n].panels[m]`) are paths, lines and facts like a top-level `panels:` item. A host that answers `{viewModel, marks}` (Rūpaka's) is painted by Elements' painter: each panel may carry `srcLine` (the line of the item that made it) and Studio selects `pathAt(line)`; a panel the host could not draw says why (`error`); the marks are said in words under the page (masked, partial: first N of M, no access, stale). `preview(text, ctx, {signal})` aborts a superseded request, and a host says `previewDelay` (default 300 ms). `save` may answer `{path}`: the host wrote a NEW item (an old report is never rewritten in place), and Studio carries on with that item; an opened old report shows a worded banner. The `StudioHost` port number stays 1.

- **Chart types and keys of language 1.7 (SPEC 2.15.8; ViewModel contract 1.7; additive, a Sutra of level 1.0 to 1.6 compiles byte for byte as before).** The `chart` panel gains the types `combo` (bars on the first axis, `secondary` lines on the second), `funnel`, `box` (five server figures) and `calendar`, and the keys `secondary`, `split` (small multiples), `highlight`, `toneBy` and `selected`; each key names a field of the rows, so a painter adds nothing up. `DataChart` carries them; a build for a painter that speaks 1.6 cuts them (bars of the first figure). New: `model.ChartKeys`, `RCH-2008`/`2022`/`2023`/`2029` for the words; the viewmodel schema, the language and schema files, the key reference, the bundles and the conformance cases (`sutra/level-1-7/chart`, `problem/level-1-7-chart`) follow. **The key is `toneBy`, not `tone`** (the field of each mark's tone word; `tone` stays a tone word on every other panel, the root schema's `tone` enum is as before and a `tone` on a chart is `RCH-2023`; `DataChart.toneBy`). SPEC 2.15.8 now also says what a `bar` or `combo` with both `highlight` and `selected` draws, the limits of `box` (five figures, no count or outliers) and `calendar` (one continuous range), and that under `agg` a combined mark takes `toneBy` and `selected` of its first row and `highlight` summed as its `y`. Parity note: the report `box` shows count and outliers, so `box` stays on Rupaka's `OldPainter` list (`paintedBy old:BOX`) until `outliers` and `count` land (or the owner waives it).

- **`OrderedPick` aggregate (`first` / `last` by an order) in `agg.Catalogue`.** Two inputs (value, order), mergeable, a `SqlAggregate`; equal orders give the smaller value, null order or value ignored. Not an EL function: Rachana's `first(list)` / `last(list)` stay the list's ends.
- **`SqlAggregate` split (experimental API).** `sqlState`, `fromSql` and `sqlStateMergeable` leave `agg.Aggregate` for the new sub-interface `agg.SqlAggregate extends Aggregate`. The built-ins with a SQL form implement it; `Final.function`, `Product`, and the text aggregates (`mode`, `string_agg`, `mode_multi`) that never had one are plain `Aggregate`s. A caller that needs the SQL form checks `instanceof SqlAggregate`. No behaviour change.

## 1.7.0 (2026-12-11)

- **Every library and every Sutra writer is at the newest language level (1.6; owner rule 2026-12-10)**: the ten bundled libraries (`core`, `finance`, `ops`, `ai`, `market-risk`, `credit-risk`, `liquidity`, `regulatory`, `treasury`, `genomics`: manifests, `needs.language`, every fragment and example) are written for `rachana: 1.6`, so a Sutra of the newest level mixes any of them (a Sutra of 1.4 or later uses fragments of its own level and below, a Sutra below 1.4 its own level only). Raising a fragment from 1.3 to 1.6 changes four things, and each is handled in the fragment so that every golden ViewModel is byte for byte as before: a `timeline` keeps the producer's order from 1.4 (`core/event-timeline` sorts `rows` by `date`, the order of the lower levels); a key whose whole value is an optional parameter left out is left out from 1.4, not written null (the guarded `value` and `bind` of `core/distribution`, `finance/addon-breakdown`, `instrument-header`, `pnl-tiles`, `var-path`, `var-tiles` and `what-if-shocks` read `if(is_blank(arg.x), null, arg.x)`); format names that no table knows are errors from 1.4, not advisories; control labels with `${...}` are rendered from 1.4. Levels 1.5 and 1.6 add names only. The gallery writes its index Sutra at the newest level and the SAJHA example takes the level of the fragments it uses; both read it from Rachana, never a literal. Guard: `python/tests/test_writers_no_level_literal.py` (no writer holds a level literal; every library is at the newest level). The JavaScript and Python bundles are rebuilt (conformance: 0 errors, 0 verified failing at 1.2 to 1.6, runtime = tools).

- **The analytic profile of Sutra: pages, wells, filters and the lowering to model queries (language level 1.6, SPEC 2.14, LEVEL-1.6.md; additive; a Sutra of level 1.0 to 1.5 compiles byte for byte as before)**: a host profile named `analytic` (`AnalyticProfile.profile()`, `com.ash.drishtiplatform.rachana.analytic`) for a Sutra that reads a semantic model. A host without it answers `RCH-2060`, naming the profile; below 1.6 each name is `RCH-2008`. Document keys `model`, `links`, `perspective`, `measures`, `theme`, `dates`, `as-of`, `selection`, `filters`, `bookmarks`, `tablet`, `tests`, `board`, `statement` and `pages:` (a list of up to 30 pages, exclusive with `panels:`, each with its own `filters`, `layout`, `tooltip`, `drill-target`, `interactions`, `phone` and `tablet`); panel keys `wells`, `filters`, `hierarchy`, `drill-to`, `interacts`, `tooltip`, `format`, `at`, `model`, `alt` (and `sort` and `limit` in their query meaning on a panel with wells); chart types `combo`, `funnel`, `box`, `calendar`; control kind `relative-date` and control keys `field`, `style`, `scope`, `sync`, `field-parameter`, `windows`; effects `goto-page` and `apply-bookmark`. Each panel with `wells` lowers to one model query (the model query `mq: 1`, `2` with a perspective) in the data plan's new `queries`, with the run-time bindings as `slots`; the Sutra's text is never rewritten (`Lowering`). Codes `RCH-2300` to `RCH-2312`. The language level list gains 1.6, so `Grammar.DEFAULT_LEVEL` is 1.6; `spec/1/analytic.schema.json` is the schema of a host with the profile; the report format's eight display schemas move to `spec/1/analytic-format/` (checking `format:` against them comes with the painter proof).
- Version 1.7.0 everywhere (poms, Facade, conformance runner, npm packages, Python package, uv.lock); the runtime and tools bundles and `SHA256SUMS` rebuilt with `tools/js/build_js.py` (runtime sha256 `721819c0e13e`, tools sha256 `de0e6db204a5`; conformance on both bundles at every level 1.2 to 1.6: 0 errors, 0 verified failing, runtime = tools).

**Part of Drishti i10a, the structure release (2026-12-11).** The extension API, Drishti AI, the platform engines and Rūpaka are products of their own, the server is carved into capability jars, and every Maven coordinate is `com.ash.drishtiplatform.<product>`. The versions that go together (the index repository's `COMPATIBILITY.md`, row `i10a`):

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10a | `v2.9.11.i_10a` |
| Drishti API | 0.9.0 | `v0.9.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.2.0 | `v0.2.0` |
| Rachana | 1.7.0 | `v1.7.0` |
| Drishti Elements | 3.8.1 | `v3.8.1` |
| Drishti Lake | 0.9.5 | `v0.9.5` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.2.2 | `v1.2.2` |
| Drishti Rūpaka | 0.9.0 | `v0.9.0` |
| Drishti Banking | 1.1.0 | `v1.1.0` |
| Drishti Risk | 0.2.5 | `v0.2.5` |
| Drishti Genomics | 0.1.2 | `v0.1.2` |

Known items of i10a (all products): some Python tools tests that start a JVM are load-sensitive (they pass alone); the Rūpaka standalone host is not in i10a (Rūpaka 0.9.0 is the `rupaka` module);
twelve framework mechanisms are covered only through Banking's tests; the Analytics engine is off by default until measured; the cluster Net tests are parked for Drill B (the final i10).

Upgrade: take the i10a tags with `python clone_all.py --release i10a` and `build_all.py` of the index repository; the steps are in the framework's [Deployment and QA guide](https://github.com/drishti-platform/drishti/blob/v2.9.11.i_10a/docs/DEPLOYMENT_AND_QA_GUIDE.md) (section 4.1) and, on Windows, [WINDOWS_DEPLOYMENT_i10a.md](https://github.com/drishti-platform/drishti/blob/v2.9.11.i_10a/docs/WINDOWS_DEPLOYMENT_i10a.md).

- **A host kind's panel takes the profile's panel keys (SPEC 2.14.6)**: with the `analytic` profile loaded, a panel of a host kind (`<module>.<name>`) may write `wells`, `filters`, `format`, `at`, `sort`, `limit`, `hierarchy`, `drill-to`, `interacts`, `tooltip` and `model`; its wells may be any well of 2.14.3 (the host checks what they name). Without the profile such a key is `RCH-2011` as before. This lets a module's visual (a Python or Vega-Lite chart, an entity view) carry its report keys as written.

## 1.6.1 (2026-12-07)

- **Fixed: a resume could keep a row the uninterrupted stream removed.** A restricted reader's (a scope, masks) replay after
  `after=` was restated against the rows as they are now, starting from the rows the reader sees now, so the `remove` of a row the
  reader held at `after` and that left later was never sent. The engine now keeps, beside each frame of an audience's numbering,
  whether the audience held each key it touches, and a resumed subscription starts from what the reader held at `after`
  (`Subscription.heldAt`); a row outside the reader's scope at both ends is still never told (PROTOCOL 8.3 item 3, 9.1).
  `ResumeEqualsUninterruptedTest`: three deterministic cases and 300 random change logs, every resume position, three readers.
- **Fixed: a deletion did not keep older versions out.** A live table forgot a key's version once its row left, so a change at an
  older version arriving later brought the row back. A key that leaves (a deletion, or a version that stops holding the condition)
  keeps its version as a tomb, in the stream and in every replay; a deletion older than the row held is dropped. A stream that knows
  its deletions' versions says so with `LiveStream.Listener.delete(key, version, position)` (a default method: existing streams are
  unchanged and tomb at the row's own version). PROTOCOL 16.
- **Data Protocol hosts: `group` at depth, `distinct`, unknown forms (W30).** The JVM host (`ProtocolHost` over `RowQuery`) already passed
  `group` with any number of `by` columns and `distinct` whole to the table that declares them, and refused an unknown query field with
  `rdp.query.invalid`; the Python host (`DataHost`) passed both but ignored an unknown field. It now refuses it as the JVM host does
  (PROTOCOL 6). The JVM host refused `sort` on a grouped answer's value (`sort` by `rev`, an aggregate) as an unknown column of the table;
  it now sorts by the grouped answer's columns as the Python host does (PROTOCOL 6.3; `shape` and `schema` stay the GET parameters that shape the answer). PROTOCOL 6.3 says that `by` is the levels and 6
  says that a form the document does not list is refused. A test on each host: `groupAtDepthAndDistinctPassThroughTheHost` (JVM),
  `test_group_at_depth_and_distinct_pass_through_the_host` (Python).
- **Tombs are bounded**: `LiveTables.Options.tombs` (default 100,000 per table; `withTombs`), the eldest departure evicted and counted (`tombsEvicted`, with `tombs`, in the table's statistics); `rowVersion` must rise per key across a deletion (PROTOCOL 16, DESIGN 1.3). The query schema (`filter.json`) refuses fields outside PROTOCOL 6; the Python host refuses `shape` and `schema` in a POST body as the JVM host does.
- **A module seam for figures under construction**: `com.ash.drishtiplatform.rachana.model.FigureMarks` (core; `Mark`, `Place`; `of`, `and`, `apply(Sutra)`). A host builds the marks from its modules' declarations (per Sutra kind: binds of strip items and columns, panel ids; shown as "Under construction" in tone `uc`, or hidden) and applies them to a Sutra when it matches it; Rachana names no module. The algorithm is the one a host had to carry itself, now in one place (`FigureMarksTest`). Painters are unchanged (tone `uc` is the chip they already draw).
- **The Python host needed no resume fix.** `DataHost.subscribe` never replays a filtered reader's backlog (`recovered: false`, the reader
  reads the rows again), and has no record versions, so neither defect above can arise; `tests/test_resume_equals_uninterrupted.py`
  (100 seeds, every resume position, three readers) keeps it so.
- Version 1.6.1 everywhere; bundles and `SHA256SUMS` rebuilt.

## 1.6.0 (2026-12-07)

- **Framed streaming: the host's rules at every frame, streams closed, the split run**: the host's own rules apply at every frame, not only at the end: the GenUI kit runs its generated-Sutra rules (`checker.kit_check`, the one rule set of `check_sutra` and `publish_ui`) on the head before anything is opened, on the head with each panel before the assembler takes it, and on the assembled Sutra before the end; a refused frame sends no op (`RGK-110`, `RGK-111`, `RGK-120`, `RGK-135` and the rest are now refused at their own call). Core takes a host's problems with a call (`StreamAssembler.panel(frame, hostProblems, nowMs)`, `end(hostProblems, nowMs)`; the bundles' `host`; FORMAT 5.16 frames `host`): an error refuses the frame as the check would, counted in the attempts. `begin_ui`, `add_panel` and `end_ui` go through the configured backend like the other six tools (the Drishti backend refuses them in words, `RGK-194`). A finished stream is closed at once (the bundle frees its assembler and rows; `rachana.stream('count')`, `drishti_rachana.stream.open_streams`). `begin` answers the plan's `accepted`; text after the end is `RCH-5041` once and a finished stream keeps its state; `matched` is the equality itself (`sameView`); a dataset is given once (the painter keeps the rows of a name it has) and a differing one is said at the end; a frame sent again must bring the panels it drew (`RCH-5045`); the panel limit counts the panels drawn and a panel reads at most 20 datasets (`StreamLimits.PAINTER_DATASETS`, `RCH-5042`); a host's limits only lower Rachana's; a `use:` frame without `as:` is named by its reference (`StreamAssembler.readFrame` added). The kit's timer and a begin on a board being opened are deterministic. **The generated split run**: the conformance runner streams every `sutra` case in frames seven ways (tool calls with and without a plan, documents whole, by line and in pieces of 1, 7 and 64 characters) on the JVM and both bundles and checks each against the whole compile (195 equal, 13 counted as not streamable as written, 0 differing); 5 new stream cases. Copyright lines on the nine `spec/1/vectors/mcp-streams` vectors.

- **How a live entry is shown: language level 1.5, ViewModel contract 1.6, Data Protocol feed status (SPEC 2.13, LEVEL-1.5.md; additive; levels 1.2 to 1.4 and their output are byte for byte the same)**: a data entry's `live:` is `true` or a mapping of `every` (the least time between paints, sent to the host as `conflate.everyMs`), `flash` (`changes` or `none`), `tail` (rows kept of an appending table) and `stale-after` (the host's to act on; it is in the data plan, not the view). The view's `LiveRef` gains `everyMs`, `tail` and `flash`, and `Dataset` gains `feed` (`{state: live | waiting | stale | off, since?, reason?}`, set by the host); a painter of contract 1.5 gets them cut, never refused. The Data Protocol gains the message kind `status` on a stream (`can: changes.status`, PROTOCOL 8.7). New problem uses of existing codes: `RCH-2008` (a mapping below 1.5), `RCH-2011`, `RCH-2012`. Conformance: `sutra/level-1-5/live-keys`, `problem/level-1-5-live-keys`, `plan/level-1-5-live-keys`. A Sutra still names a live table and nothing else: no tool, topic, address or argument.
- **A grid's row model: the panel key `row-model:` (language level 1.5, SPEC 2.13.3, LEVEL-1.5.md; ViewModel contract 1.6; additive; a Sutra without the key gives the same view as before, byte for byte)**: on a `grid` panel only, one of `columnar` (the default), `client` or `auto`; it compiles to `Grid.rowModel`, which a painter maps to the Elements option `rowModel`. `rows:` is untouched; rows held by the server are the entry's `mode: server`, a live table's window is `live:`, so `server` and `window` are not words of the key. `RCH-2008` below 1.5; `RCH-2011` on a `tree`, a `table` with `children`, a `live` panel or any other kind; `RCH-2012` for another word and for a grid that reads an entry held by the server. A view that carries it is stamped contract 1.6, and a painter of 1.5 gets it cut, never refused (`Contract16`). Grammar, `sutra.schema.json`, `rachana.lang.json` (the key's `since` is 1.5), the compiler, the bundles, `docs/RACHANA_KEYS.md` and `rachana-keys.json` regenerated; conformance `sutra/level-1-5/row-model` (5) and `problem/level-1-5-row-model` (8).
- **Framed streaming: a screen written while it is drawn (spec/1/STREAMING.md; a host rule, no language change; `rachana-core` `com.ash.drishtiplatform.rachana.stream`, FORMAT 5.16)**: a stream is a head (a Sutra without `panels:`), an optional plan and one document per panel, in two carriers that give the same ops (tool calls `begin_ui` / `add_panel` / `end_ui`, and `---` separated YAML documents); nothing is ever read half written. The head is frozen once it passes the ordinary check; a panel is drawn when it compiles against the head and the panels before it, is refused with its problems and mended by sending it again (three attempts), or is held until the panel it names has arrived. The painter is sent `paint` (a host action), `skeleton`, `panel-add`, `panel-replace`, `error` and `done` (the Elements stream ops). At the end the assembled Sutra is compiled whole and the streamed view is made equal to it. Limits: 60 panels, 32,768 / 16,384 / 65,536 characters (head, panel, whole), 30 s quiet, 5 min, 3 attempts, always inside the painter's. New codes `RCH-5040` to `RCH-5046`. The library API: `StreamAssembler` (`begin`, `plan`, `panel`, `end`, `tick`, `feed`, `finish`, `streamedView`, `view`, `assembled`, `sameView`), `StreamLimits`, `StreamCompilers`, `StreamStep`; the same through the bundles as `rachana.stream(op, request)` and the wrappers `StreamAssembler` of `drishti-rachana` (JavaScript) and `drishti_rachana.stream` (Python). New case kind `stream` (22 cases in `conformance/1/stream/`), unit tests in the three runtimes, the GenUI agent guide 4a.
- **GenUI kit 0.4.0: framed streaming on the tool pack (`streaming/frames`)**: the tools `begin_ui`, `add_panel` and `end_ui` (`tools/sajha`, `drishti_rachana_genui/framed.py`) over Core's `StreamAssembler` (`drishti_rachana.stream`). One assembler per board and caller (`boards.STORE.streams`, nothing global); the problems are the call's answer, the ops go to the board's readers (Server-Sent Events `stream`, with a catch-up for a late reader) and to host sinks (`framed.add_sink`); `end_ui` compiles whole once and, with the kit's own rules passed, settles the board. Limits are settings (`stream_head_chars`, `stream_panel_chars`, `stream_quiet_seconds`, `stream_total_seconds`, with `max_panels` and `max_attempts`), a timer ends a quiet stream. Kit codes `RGK-195` to `RGK-198`. Tests on a double of the bundle's stream calls, and on the real bundle once built (`test_stream_real.py`). Docs: `docs/TOOLS.md`.
- **The fragment reference and the GenUI catalogue are generated from the libraries**: `tools/docs/fragment_catalogue.py` writes `docs/fragments/<library>.md` (every fragment: what it is, parameters with type, default and allowed values, a Sutra example, where it is used, picture) and `docs/fragment-catalogue.json` (kinds, keys, fragments, constraints, examples for agents); `docs/GENUI_AGENT_GUIDE.md`; a test fails when a file is stale
- **The key reference is generated from the grammar**: `tools/docs/rachana_keys.py` writes `docs/RACHANA_KEYS.md` (every key with its level, type, allowed values, default and when to use it; the keys with no description are listed as thin) and `docs/rachana-keys.json` (the same tables for an agent catalogue); `--check` fails when either is stale.

- **Live tables from SAJHA streaming tools (lane stream/r1; additive; no grammar change)**: a SAJHA streaming tool (a bounded event log read with a cursor through ordinary `tools/call`s) is one more feed behind a live table, with no second live path and no `topic` source type. Spec: `docs/DESIGN.md` live tables section 10 (mapping, who holds the subscription, reading and back-off, feed state, as-of, entitlements, the order in which a composer picks a source: SAJHA streaming tool, then Data Protocol live table, then snapshot) and the shared vectors `spec/1/vectors/mcp-streams/` (recorded transcripts and the patches they must give). Python: `drishti_rachana.live.mcp_stream` (`McpStream`, `FeedSet`, `rank_sources`, `from_rpc`) over a `call_tool(name, arguments)` client, with `drishti_rachana.live.fake_stream` (a stand-in SAJHA and a scripted client) for tests. Tool pack 0.4.0 (`tools/sajha`): `describe_data` 0.3.0 lists allowed feeds as live tables first, in source order; `publish_ui` 0.2.0 takes `{stream, arguments?}` (settings `stream_tools`, `max_stream_tables`; codes `RGK-190` to `RGK-193`), reads the state view once as the user, and the board says "as of hh:mm:ss, not following"; `check_sutra` and `publish_ui` report progress. Rachana 1.6 keys for live entries (`live.every`, `flash`, `tail`, `stale-after`) are not part of this.

## 1.5.0 (2026-12-05)

- **Landmarks, a submit for the controls, a table's caption and its declared row actions at level 1.4 (i9d lane gaps-final; SPEC 2.11.22; additive, level 1.4 only; the 1.2 and 1.3 files and output are byte for byte the same; ViewModel contract 1.5)**: closes the grammar gaps of Drishti's shadow pages. (1) **`landmark: { role, label }`** on any panel (`navigation`, `region`, `form`, `search`; the label a template), kept as `PanelView.landmark`; (2) **`submit: { label }`** (or a list of `{ label, controls: [ids] }`, one button per group of controls) at the top of a Sutra, beside `controls:`: the controls apply on a button and on Enter, not live (`ViewModel.submit`, a list of `{label, controls?}`); (3) a panel's **`code`** is a template at 1.4 (a count: `"${count($.items)}"`); (4) **`caption`** on a `table` or `ladder` (`Table.caption`) and **`Table.rowActions`**, true when the panel declares `row-actions` and no row shows any (no rows, or none the viewer may see), so a painter draws the Actions header of an empty table; a painter of contract 1.4 is refused a table that declares row actions and is given the rest cut. `Grammar.LEVEL_KEYS` and `PanelKind.OPTION_SINCE` carry the levels; `ViewRecords`, `ViewModelSchemaText`, the Sutra and ViewModel schemas regenerated or written; conformance `sutra/level-1-4/landmarks-submit-captions` (8 cases) and `problem/level-1-4-landmarks-submit-captions` (7); bundles rebuilt (conformance in Java and Node at 1.2, 1.3 and 1.4: 2901 cases each, 0 failing)
- **Starting values and a text control at level 1.4 (i9d lane domain-libs; SPEC 2.11.21; additive, level 1.4 only; the 1.2 and 1.3 files and output are byte for byte the same; ViewModel contract 1.5)**: closes the grammar gaps of Drishti's real-shadow pages (terminal search, personal reports, sign-in, help section). (1) **`kind: text`**, a typed line of text that is not a search box (`ControlKind.TEXT`; a view with one speaks contract 1.5); (2) **a control's `initial`**, an expression over the screen (record, `args`, state; never a control, `RCH-2034`) for the starting value, used where `default` stood when it fits the kind and below a value the request carries (`ControlResolver`); (3) **a control's `label` is a template** at 1.4 (`Search ${$.section.name}`); (4) **a form panel field's `initial`** (`Binder.form`; refused on a password and in a table's form, `RCH-2058`); (5) `core/entry-form@1` takes `default`, `initial`, `placeholder` and `pattern` per field and, at 1.4, the password, checklist, radio and code types. `Control` gains the component `initial` (the old constructor stays); `LangFiles` and the schema carry the `text` kind and the `initial` keys (since 1.4); conformance `sutra/level-1-4/controls-and-form-starts` (5 cases) and `problem/level-1-4-controls-and-form-starts` (4); bundles rebuilt
- **Guides for level 1.4 and the fragment libraries (i9d docs lane)**: `docs/PAGES_AT_LEVEL_1_4.md` (every level 1.4 construct as a Sutra that `rachana lint` accepts) and `docs/FRAGMENT_LIBRARIES.md` (the ten libraries, the doc block, recipes, the ranker and its gates, and how SAJHA serves the libraries).

- **Extensions keep `$` keys; shared RGK-135 check cases; `core/page-state` takes `actions` (i9d consolidation)**: Core `Extensions.of` returns an `Extensions` before its empty check, so a Sutra holding only `$` keys keeps them (found by Drishti's H2); the RGK-135 check cases in `tools/sajha/tests/fixtures/check_cases.json` are kept identical with Drishti's; `core/page-state@1` gains the optional parameter `actions` (type `actions`, level 1.4, at most four buttons such as Open the lens, drawn as the alert's actions), with its `questions`, `combines-with`, an example and its golden; core stays 1.5.0 (unreleased).
- **GenUI entity links, lane L-kit (i9d; `tools/sajha`, plugin 0.3.0)**: `describe_data` 0.2.0 states each column's `ref: {kind, id?}` from the same table registry the data host uses (additive; standalone `register_table(..., ref=)`, Drishti per reader). New tool `describe_links` returns the data host's link map, exactly the document of `GET {base}/links`, from one backend function for both backends (standalone `drishti_rachana_genui.links`: `register_link`, `set_base`; Drishti: the server's own map, setting `drishti.protocol`, default `/rdp/v1`); the standalone board server serves it at `/links` and `/b/<id>/links` with `ETag` and `304`. New `check_sutra` rule `RGK-135`: a `link(...)` call, a link mapping with a `kind`, an `href` that is not a literal http(s)/mailto/anchor address and an address built from a column are refused: the model writes no kind and no address, links come only from `ref` columns; literal external https links are untouched. Tests (`test_links_kit.py`, 22) run against the fake Drishti, including a reader who may open trades only and a host that moved its pages.
- **GenUI entity links, lane L-map (i9d; additive, Data Protocol v1 section 14)**: the Data Protocol gains an optional **link map**, `GET {base}/links` (`spec/1/data-protocol/links.json`, PROTOCOL 4.1): `{links: 1, version, base, signIn?, kinds: {kind: {address, title?}}}`, the address a template of `{base}`, `{id}`, `{kind}` only; `version` is a content hash and the `ETag`, `Cache-Control: private, max-age=300`, `304` for a matching `If-None-Match`; per reader (a kind the reader may not open is absent); named in the base document as `links`. A table column may say `ref: {kind, id?}` (PROTOCOL 2). Both hosts publish it (`DataHost.set_links`, `ProtocolHost.links`; conformance cases `protocol/links`, addition `links`); the Python adapters pass request headers and send response headers; `<rachana-view>` ships the one resolver (`js/packages/rachana/src/links.js`): the map through the data client, ETag cache, template fill with URL-encoding, addresses accepted only under the map's `base`, no address for a kind the map lacks, `signIn` passed through, `LinkView.from` reserved; it feeds `links.href` (the host's `linkResolver` is asked first); new event `rachana-view:links`, method `refreshLinks()`. The fake Drishti of the kit serves a map and a `ref` schema per reader. Docs: IN_YOUR_APP "Publishing links to your pages", GenUI guide 5b.
- **Domain libraries brought to the new authoring standard (i9d lane domain-libs)**: `market-risk`, `credit-risk`, `liquidity`, `regulatory`, `treasury` and `genomics` (66 fragments, 11 recipes) at language level 1.4. Every fragment has `questions` (3 to 8, none repeated; the "Example question" lines left `use-when`), `combines-with` (partners with a short `how`; `see-also` keeps the alternatives) and `status: stable`. The 11 page Sutras are now recipes, typed fragments with `doc.kind: recipe` whose slots `see-also` their suggested fragments (market-risk/desk-risk-page, credit-risk/counterparty-360-page, liquidity/liquidity-overview-page, regulatory/capital-overview-page, treasury/alm-overview-page and genomics/gene-overview-page, variant-detail-page, cohort-overview-page, cohort-compare-page, qc-report-page, association-study-page); each example now uses its recipe, and a page's arguments, empty state and freshness badge stay in the Sutra. Tiles that carried `when` copies per state (risk-measures-tiles 32 panels to 8, liquidity-ratio-tiles, capital-ratio-tiles, callset-qc-tiles) use tone templates; state words are clean (Shortfall, Below trigger, Not covered, Overdue, Concentrated, Beyond the threshold, Runs out, Gap, Loss beyond the limit, Red, Amber) with a tone template per column or field (a `grid` column keeps `tone: status`: the grid paints its tone on the client); the genomics fragments drop their hand-made panel-id prefixes (a page names each use with `as:`); markers of the two genomics histograms read `if(is_blank(x), null, x)` because an optional parameter that is left out now leaves its key out at 1.4. Each `vocabulary.yaml` is in the ranker's format (`terms: {term: {synonyms, columns, doc}}`) with the over-general synonyms (book, unit, group, margin, spread, high, low, effect) removed because a synonym reads as its term in every library. Data contracts (column names) are unchanged. Gates LG10 and LG11 pass over all libraries; LibCheck: 0 failures; `finance/var-histogram` gained keywords for "loss distribution behind the VaR". Search evaluation (`eval/search/run_search_eval.py --all-libs`): 237 lines before 97% top-3, 91% first; after 98% top-3, 96% first on the same lines, and 98% / 97% over 249 with 12 new page-shaped lines (all pass); two documented gaps remain `known`. The kit tests run against the four general libraries (their ranking cases were written for them) and the risk mash-up example is composed from core and finance only. `libraries/core/PROPOSALS.md`: two proposals, a letter-per-cell matrix and a chromosome-aware axis with reference lines (not built).

- **Domain libraries merged into one line (i9d)**: `market-risk`, `credit-risk`, `liquidity`, `regulatory`, `treasury` and `genomics` on one branch. Page recipes (whole-page Sutras) have ONE home, `libraries/<name>/examples/`, where LibCheck compiles them and writes their goldens and the library pack carries them; the former `examples/pages/` folder and its hand-synced copies are gone. The cross-library `see-also` links are restored (regulatory to market-risk and credit-risk, market-risk and credit-risk to regulatory and liquidity). One search-evaluation runner, `eval/search/run_search_eval.py`, runs every library's file (`--all-libs` enables all libraries together) and reports per-library rates and cross-domain confusions.

- **Libraries `market-risk` 1.0.0 (8 fragments) and `credit-risk` 1.0.0 (9 fragments), banking lane A (i9d)**: risk measure tiles, VaR trend, breakdown by desk with the diversification benefit and change waterfall, backtest exceptions, P&L explain, risk-factor movers and standardised capital; counterparty exposure, exposure breakdown, rating distribution and migration, PD/LGD/EAD, impairment stages, watch list, ECL movement and NPL trend. Each has a minimal and a full example on synthetic data, a golden recorded by the tool, a `vocabulary.yaml` per library and its questions in `eval/search/`; all 17 are level 1.3 except `watchlist-table` (1.4); raising every header to 1.4 leaves all goldens byte-equal. Two page recipes, `examples/pages/desk-risk-page.sutra.yaml` and `counterparty-360-page.sutra.yaml` (level 1.4, page arguments, a needs-data state), are also compiled and recorded as examples of the libraries. Findings: the doc schema refuses `questions`, `combines-with` and `kind: recipe` (questions are written as "Example question:" in `use-when`); a fragment cannot pass a mapped table parameter on to an inner fragment (RCH-2116), so a page cannot itself be a fragment and recipes are Sutras that `search_fragments` does not list.

- **Banking libraries, balance sheet (i9d lane Banking B)**: three new libraries at 1.0.0, each fragment with a full doc block, a minimal and a full example on synthetic data, a golden recorded by the tool and a retrieval line in `eval/search/`: `liquidity` (liquidity-ratio-tiles, lcr-breakdown-table, liquidity-gap-ladder, survival-horizon-chart, funding-sources-table, early-warning-table; page recipe `liquidity-overview-page`), `regulatory` (capital-ratio-tiles, large-exposure-table, limit-breach-list at level 1.4, rwa-breakdown-table, capital-requirement-waterfall, rwa-movement-waterfall, limit-usage-heatmap; page recipe `capital-overview-page`) and `treasury` (repricing-gap-ladder, nii-scenario-table, eve-scenario-bars, balance-sheet-tree, nim-trend-chart, ftp-margin-table, funding-maturity-bars; page recipe `alm-overview-page`). A `vocabulary.yaml` beside each manifest; `eval/search/run_search_eval.py` runs the retrieval lines (73 pass).

- **Library genomics 1.0.0 (i9d lane, branch i9d/lib-genomics)**: a new library `genomics` of 29 fragments in four categories (variants, genes, cohorts, clinical-qc) for research and clinical-research display only (no advice wording, no identity columns, `research-use-note` closes every page, synthetic data), at language level 1.3, each with a full doc block, a minimal and a full example, a golden from the tool and a passing library gate (LG1 to LG5, LG8); `vocabulary.yaml` (30 terms); six page recipes under `examples/pages/` (`kind: recipe` is refused at this level) with goldens; retrieval evaluation `eval/search/genomics.jsonl` with `genomics_eval.py` (107 of 114 in the first three, 7 documented gaps). No compiler, spec or core change.
- **Library core 1.5.0: five page fragments for language level 1.4 (i9d lane C1)**: `core/page-state` (not found, denied, module off, needs data, needs arguments, under construction; one `alert`), `core/record-list` (a table with `row-actions`, a cell's `sub` and status chips), `core/article` (`prose` with a table of contents), `core/nav-tiles` (a `group` with `each` of link tiles, one route link each) and `core/pager` (Previous and Next as route links that change the `page` argument). Each has a doc block, an example on synthetic data, a golden and tests (`CoreLevel14FragmentsTest`); they are written for `rachana: 1.4` (the older fragments stay at 1.3). Row actions and links are passed in a parameter of the type `emits` (the one structure type that copies a list whole) until the language has a type of its own; an icon cannot be chosen per tile (icons and route names are literals, 2.11.7, 2.11.8). `dialog-form` and `settings-form` wait for part B (overlays, form field types): the library has no way to mark a planned fragment, so they are not in this release of the library.
- **Reference links: the plan reads a label column's id (i9d lane level-14; SPEC R-LINK; additive, level 1.4 only; 1.2 and 1.3 are byte identical)**: when a panel reads a column with `ref: {kind, id: <column>}` and the plan names its columns, `DataPlan` adds the `id` column to `query.columns`, so a fragment that binds only the label keeps its link (the data client asks for the columns the plan names). Conformance `plan/plan-reference-ids-1-4` (3 cases).
- **GenUI entity links, lane L-core: reference links (i9d; LEVEL-1.4 2.11.20, SPEC R-LINK; additive, level 1.4 only; the 1.2 and 1.3 files and output are byte for byte the same)**: a column the data host marks with `ref: {kind, id?}` (PROTOCOL 2, lane L-map) is read, in a Sutra of level 1.4 or later, as the link value of R-LINK: the id from the cell or from the sibling column `ref.id` names, the cell's text as the label. The reference travels with the value as a mask does (`com.ash.drishtiplatform.rachana.el.Reference`, a scalar node that is its value to every computation): through `@.col`, record and list literals, `map`, `sort`, `take`, `drop`, `unique`, `[?...]` filters, `first`, `last`, `let`, `if`, `??`, a fragment's column renames, and the `label` of `group(...)` by a reference key; comparisons, sort and group keys, text functions, formats, payloads and filters see its text only. The binder places it as a link (`Values.placed`): a cell of any panel, a scatter point's label, a pivot head get `LinkView {kind, id, mnemonic}` with no fragment edit, also from fragments of a lower level. A masked cell, a masked id column, an empty cell and a `ref` without `kind` give no link. `TableSchema.Column.ref` (`TableSchema.Ref`), `TableSchema.decode(row, refs)`, `DataRecord.value(..., refs)` added; `LinkView.from` reserved in the text. Conformance `sutra/level-1-4/references` (9 cases: map and a fragment rename, a direct rename, id and label columns, sort/take/filter/let/if, group, computed text, no kind, masks, a 1.3 Sutra unchanged). Bundles rebuilt.
- **Language and library gaps of Drishti's real-shadow test closed (i9d lane level-14; SPEC 2.11.8, 2.11.14, 2.11.19; additive, level 1.4 only; the 1.2 and 1.3 files and output are byte for byte the same)**: (1) **a route link in a table or ladder cell**: a column's `link` takes `{ route, args?, target?, anchor? }` where it took `true` (`link: true` is the entity link, unchanged), its arguments expressions and its anchor a template read with `@` the row, checked as every route link (`RCH-2136`, `RCH-2011`; `RCH-2138` on a `kv`, `grid` or `live` column); the compile result is `Cell.route` (a `RouteRef`, contract 1.5, left out for an empty cell and for a painter of contract 1.4, as `sub` is), `Column` gains `route`, `RowReads` counts its arguments, `sutra.schema.json` and `viewmodel.schema.json` follow; (2) **route addresses with a fragment**: `anchor` on every route link (a template, a leading `#` accepted and dropped) and `route:name?arg=value#place` in a prose address; `RouteRef.anchor` (contract 1.5) is the text without the `#`, the host builds the whole address; (3) **a host panel kind from a Sutra**: checked, nothing new to add: a declared host kind (2.11.14) is placed by writing its dotted name as `kind`, so a tool surface is placed once its module's manifest is registered; Core declares none by design; SPEC 2.11.14 now says so, an undeclared kind is `RCH-2021` and a generated Sutra is refused one (`RGK-134`), each already under conformance; (4) **`string(v)`, `join(list, sep?)` and `string_agg(list, field?, sep, distinct?)`** in the Core function set at level 1.4 with the same text in Java and in the JavaScript bundles (`functions.yaml`, SPEC 2.11.19; `string_agg` answered since 1.0 as the engine's aggregate and is Core's from 1.4, `language-tables.yaml` `coreSince`; below 1.4 `string` and `join` are reserved names as `plural` is, `reserved.yaml`). Conformance `sutra/level-1-4/cell-links`, `sutra/level-1-4/functions` and `problem/level-1-4-c`; bundles rebuilt (TeaVM; conformance in Java and Node at 1.2, 1.3 and 1.4: 2862 cases each, 0 errors, 0 verified failing, runtime = tools); `rachana.lang.json`, `sutra.schema.json` regenerated; `compat/promotions.yaml` promotes `string_agg` at 1.4, `api-surface.txt` additions only.
- **One icon table: the closed set of icon names grows from 89 to 177 and names its Bootstrap Icons id (i9d lane icons; additive, level 1.4's files)**: `spec/1/icons.yaml` is the one table, `<Rachana name>: <Bootstrap Icons id>` (Bootstrap Icons, MIT); `tools/icons/gen_icons.py` writes it into `Icons.java` (`NAMES`, the new `IDS` and `id(name)`), and `LangFiles` into `rachana.lang.json` (`icons`, and the new `iconIds` name-to-id map) and the schema's icon enums; Drishti Elements keeps a verbatim copy (`tools/icons/rachana-icons.yaml`) and draws the ids. The first 89 names are unchanged and keep working; the 88 new ones are semantic, not Bootstrap ids: the chrome (`dashboard`, `history`, `module`, `live`, `sort-ascending`, `fullscreen`, `drag`, `plugin`, `package`, `timer`), risk, limits and markets (`limit`, `breach`, `exposure`, `counterparty`, `bank`, `trade`, `portfolio`, `scenario`, `stress`, `trend-up`, `trend-down`, `currency`, `price`, `risk`, `audit`, `approve`), reports (`report`, `document`, `spreadsheet`, `pdf`, `policy`, `business-date`) and genomics (`gene`, `variant`, `sample`, `sequence`, `genome`, `cohort`, `assay`, `lab`, `pathway`, `phenotype`). Languages at 1.2 and 1.3 are unchanged (no `icons` there); a name that is later renamed gets an alias that refuses at level 1.5 only. Tests: `LangFilesTest` (Icons.java is the table, no duplicates, the 89 names still known, and with `DRISHTI_ELEMENTS` set Elements' copy is the same bytes); the JSON Schema and the language file regenerated; conformance in Java and Node at 1.2, 1.3 and 1.4.
- **Three host seams on Core's `ViewBuilder` (i9d lane R-seam; design i9d-host-level-14, option a: Drishti's view pipeline delegates compile and bind to Core)**: (1) `new ViewBuilder(el, formats, binder, tables, dates, budget, wire)` binds wired panels through the host's own `ScreenWire` (its augment hook, such as an engine's figures on a panel's sourced entity, and its `TableRows`); null is Core's own wire. (2) `Request.withLinked(entities, pending, refused)` (`Request.Linked`) carries the entities the host already resolved (its profile's links within its budget): Core fetches no panel source the host resolved, merges the rest with the host's (the host's first), masks them for the viewer as its own, writes the host's pending ones as pending and its refused ones as "no access". (3) `ViewBuilder.withBinds(BindRunner)`, with `BindRunner.on(Executor)`, binds a view's panels on the host's pool, the answers in the Sutra's order; each bind carries the Sutra's `let` and functions and the mask notes onto its thread, so the view is the serial one byte for byte; Core's default stays `BindRunner.SERIAL` (lazy panels and overlays bound on the calling thread either way). API additions only (`java/api-surface.txt`: `BindRunner`, `Request.Linked`, `Request.linked()`, `Request.withLinked`, the 15-component `Request`, the `ViewBuilder` constructor with a wire, `withBinds`); every existing constructor and caller unchanged; a host that uses none of them gets the same view, and the 1.2, 1.3 and 1.4 conformance answers are unchanged. Tests `bind/HostSeamsTest`.
- **Data plan column push-down counts every row-reading site (i9d lane level-14)**: the plan's `query.columns` of a table or ladder missed a column read only by a column's `sub`, its `label` or `tone` template, a row action's `when`, words and effects, or the options `highlight`, `children`, `crumb`, `root` and any option template, so `regulatory/limit-breach-list` showed an empty level and owner; `table/RowReads` now walks each such expression (a field of the row is a column; a lambda keeps `@`; `map`, `group`, `sort` and `reduce` elements and filter predicates read their own elements, not the row) and a site it cannot name (a bare `@`, `^`, an unknown form) reads every column. The same bug existed below 1.4 for `highlight`, `children`, `crumb` and `root` (no 1.2 or 1.3 conformance case reads a column only there, so every 1.2 and 1.3 answer is unchanged). Cases `plan/plan-sub-and-templates-1-4`. API addition only: `Template.expressions()`.
- **Fragment authoring and discovery at level 1.4 (i9d lane level-14; SPEC 2.11.18; the friction the first domain libraries hit)**: `arg.max-af` names parameter `max-af` (its later parts are no bare columns); a hyphenated column is read as `@['variant-id']`, and `@.variant-id` over a column of that name is `RCH-2121` with that fix; an `enum` parameter reads as `arg.x`; rows through `if(c, A, B)` (one branch may be `[]`) and `let(n = A, body)` keep the caller's column mapping, for panels and for `group`/`map`; the second and later uses of one fragment are named `<fragment>-<k>` (a panel id two fragments bring keeps `RCH-2024`, now with the `as:` hint); a column's, a status field's and a metric's `label` and `tone` may be templates (a tone only when the words are a tone name), replacing `when` variants and the words-based `status` tone; an unknown `fmt` is `RCH-2020` with the nearest name at 1.4 and an advisory below. All at level 1.4 only: 1.2 and 1.3 give the same ViewModels. Doc keys `questions`, `combines-with`, `status`, `replaced-by` and `kind` (`recipe`: a page template whose slots name their fragments) in the doc schema and the doc lint; a library's `vocabulary.yaml`; the kit's one ranker uses questions (with a bonus for a close question), the vocabulary (synonyms read as terms, domain words weigh more in their library) and a threshold (off-domain questions return nothing), leaves out draft and deprecated fragments, puts a recipe first for a page and returns `combines-with`; `search_fragments` takes `kind`; the gates LG10 (own questions in the first three, within the library) and LG11 (near-duplicates told apart) in `drishti_rachana_genui.gates`; finance `limit-table`, `limit-gauge` and `exposure-profile` carry questions and partners. Cases `sutra/level-1-4/authoring`, `problem/level-1-4-authoring`, `problem/formats-advisory`. Library build: `LibCheck` fails an example whose ViewModel holds a panel error (a capability its host lacks, "this host has no ...", excepted) and takes `--library`, which `tools/libraries/build.py` passes, so a build of several libraries checks and writes each library's goldens once, in any order. Checked and not changed: `grid` row-click (Elements 3.5.1 raises it for table and ladder only); a column named `total` beside `total: true`.
- **Fragments at level 1.4 (i9d lane R2, for lane C1; SPEC 2.11.17)**: a Sutra of level 1.4 uses fragments of any level up to its own (the 1.3 core and finance fragments beside the 1.4 ones), each keeping its level's meaning (a 1.3 fragment's timeline keeps its order by date; its panels carry their level); a Sutra of 1.2 or 1.3 keeps the rule of its level (`RCH-2008`, words unchanged). Typed fragments of 1.4 take the parameter types `actions` (placed as `actions` or `row-actions`) and `links` (an alert's `links`), checked as lists (`RCH-2116`) and then as the key they fill; every key whose whole value is an optional parameter left out is left out (not only the fixed list of 1.3), so `title`, `icon`, `links`, `heading`, `hint` and `row-actions` are optional; an `icon` may be a template (`"${@.icon}"`), rendered at bind time and kept only when it is an icon name. Cases `sutra/level-1-4/fragments`, two more in `problem/level-1-4-b` and `problem/levels-1-4-b`; the 1.2 and 1.3 language files and conformance answers unchanged.
- **Language level 1.4, part B, built (i9d lane R2; ViewModel contract 1.5 complete)**: `page:` (SPEC 2.11.2: title, breadcrumb, section, notices with `when` and `dismiss`, head tools with menus, the chrome mode; `ViewModel.page` `PageView`; the request decides the mode with `Request.withChrome`, and `bare`, `embed` and `print` carry no breadcrumb, section or tools); `overlays:` (2.11.5: dialogs and drawers, `ViewModel.overlays` `OverlayView`, their panels written without data until a request names the overlay with `Request.withOverlay`, none in a print or historical view) with the effects `open` and `close` (`EffectView` `overlay`) and `RCH-2132`; the form fields of 1.4 (2.11.13: `password` never written into a view and handed to the host only, `checklist`, `radio`, `file` with `accept`, `code` with `language`, `hidden` whose value is the server's) and the one answer of a sent form, `FormAnswer` (`outcome`, `problems`, `effects`, the host's `notice` and `go`; `ScreenWire.Submitted.answer`); host kinds from a module's kind manifest (2.11.14: `HostKind`, `Profile.Builder.hostKind`, `Grammar.withHostKinds`; `PanelView.kind` `host` with `HostPanel {kind, options, alt, on}`); `requires` answered by the host with a reason (2.11.15: `Masker.denied`, `ActionView.disabled`, `effects: []`, left out without words); `brand.name` (2.11.16, `Request.withBrand`); `RCH-2130` for `page`, `args` or `overlays` in a fragment, a block or a library file. A painter of contract 1.4 is refused overlays, a host kind and a disabled action and gets no `page`. The GenUI kit refuses `page:` (`RGK-131`), a chrome mode (`RGK-132`), `overlays:` and `open`/`close` (`RGK-133`) and a host kind (`RGK-134`). Spec text written first for the form fields, host kinds, `requires` and `brand.name`; every 2.11 section and 2.12 now `[since 1.4]`; `viewmodel.schema.json`, `rachana.lang.json` and `sutra.schema.json` regenerated (the 1.2 and 1.3 language files are byte for byte the same); conformance `sutra/level-1-4/page`, `overlays`, `requires`, `forms-and-host-kinds`, `fire/level-1-4`, `problem/level-1-4-b`, `problem/levels-1-4-b` and the case fields `given.chrome`, `overlay`, `brand`, `reasons`, `hostKinds` and a fire step's `answer`.
- **Language level 1.4, part A, built (i9d lane R1; ViewModel contract 1.5)**: `args:` (typed page arguments, `args.<id>`, `ViewModel.args`, a required one not given builds `pageState` `needs-args`), `group` with `each` (inner ids `<id>/<n>`, four deep, 500 panels), `prose` (Markdown parsed on the server into blocks and spans, never HTML; links to http, https, mailto, `#anchor` and `route:`; images by handle through the host's `ImageResolver`), `image`, `alert` (the compiler's tone), `icon` on a panel, an action and a tab (Core's icon set, `rachana.lang.json` `icons`), route links (`RouteRef`), `row-actions` on table and ladder (`Row.actions`), a column's `sub` (`Cell.sub`), `plural()` (still a reserved name below 1.4), the table `search` flag pinned, and a timeline of level 1.4 in the producer's order with `moreLabel`. A painter of contract 1.4 is refused the four kinds, `pageState` and row actions and gets no `icon`, `sub`, `moreLabel` or `args`. New codes RCH-2131 and RCH-2133 to RCH-2138. `rachana.lang.json` and `sutra.schema.json` are generated at 1.4 (the 1.3 files are unchanged byte for byte), `viewmodel.schema.json` is at `x-contract` 1.5. Every 1.2 and 1.3 conformance case gives the same answer as before; cases `sutra/level-1-4/*`, `problem/level-1-4`, `problem/levels-1-4`.
- **Level 1.4 spec, part A completed and split (i9d lane R1)**: `spec/1/SPEC.md` sections 2.11 and 2.12 move to `spec/1/LEVEL-1.4.md` (SPEC.md keeps a pointer; the 2,500-line cap), each 2.11 section now carries its own `[planned]` mark, and three constructs are specified: `row-actions:` on `table` and `ladder` (2.11.10: actions read once per row, `when` per row, `Row.actions`), a column's `sub` (2.11.11: a second line, `Cell.sub`) and `plural(n, one, other?)` (2.11.12). New codes `RCH-2137` (a row action that cannot stand) and `RCH-2138` (`sub` on a column that takes none); contract 1.5 lists `Row.actions` and `Cell.sub`.
- **Language level 1.4 and ViewModel contract 1.5 specified ahead of the build (i9d lane L0; text only, nothing compiles it yet)**: `spec/1/SPEC.md` 2.11 defines `args:`, the `page:` block (title, breadcrumb, section, notices, head tools, chrome mode), `group` with `each`, `prose` (Markdown parsed by the server to blocks, never HTML), `overlays:` with the effects `open` and `close`, the kind `alert` and `core/page-state`, `icon:` and the kind `image`, route links, the table search rule (on unless `search: false`; the compiler writes it), the timeline's producer order with "N earlier events not shown", and the reserved key `messages`; 2.12 says what a generated Sutra may use (`RGK-131` page, `RGK-132` chrome mode, `RGK-133` overlays, `RGK-134` host kind). New compiler codes `RCH-2130`..`2136`. Additive: no Sutra of level 1.0 to 1.3 changes meaning.

## 1.4.3 (2026-12-05, released in 1.5.0)

- **Retrieval: the two held-out misses of 1.4.2 fixed at their cause (vocabulary), no ranker change**: "which survey respondents are unusual compared with the rest" never reached `core/distribution` or `core/scatter-plot` (neither doc block said unusual, atypical or anomalous; `compared` pulled `core/compare-ab`, `core/period-compare` and `finance/curve-compare`) and "walk the org chart from the director down to team leads" never reached `core/tree-table` (its doc block spoke of hierarchy and parent links, never of an organisation chart, reporting lines or a manager). The doc blocks gained a use-when sentence and keywords in those words (`distribution`, `scatter-plot`, `tree-table`; manifest hashes updated, `exports` unchanged). The two questions moved to `eval/heldout/tuned.yaml` (in-sample now, kept at 100% by a test) and two fresh questions replaced them in the held-out set, which scores 25 of 25 on its first run with the new mix; the 1.4.2 figure (23 of 25) stands as measured. Tuning set: 64 of 64 on replay, retrieval@3 100% of 64 needs, unchanged.

- **Follow-ups of the i9c Rachana gate (R-L1 to R-L5)**:
  - R-L1: a library test (`tools/sajha/tests/test_doc_blocks.py`) holds that a fragment whose text calls an aggregate (`sum(`, `avg(`, `count(`, `min(`, `max(`, `group(`) or sets `agg:` / `totals:` declares `doc.aggregates`; Drishti's non-additive refusal trusts that mark. Four `finance` fragments combined figures without it and now declare it: `depth-ladder` (best bid, best ask), `price-history` (high, low), `stress-table` (worst scenario) and `curve-compare` (the base curve's value per tenor); manifest hashes updated.
  - R-L2: the Drishti backend sends the token over `https` or loopback `http` only and follows no redirect (since 1.4.1); now held by tests of the scheme check (`ftp`, `file`, look-alike hosts, bare `//`) and of the redirect handler.
  - R-L3: `LiveTables.screen(name, libraries)` writes the level the resolved `core` library declares for `core/live-table` and `core/held-changes` (`LiveScreens.level`), not the newest language level, so a later level never makes the screen fail `RCH-2008`; without libraries it still writes the newest level.
  - R-L4: `get_fragment` on the Drishti backend answers `found: false` with the error when the name search fails with a status other than 200 or 404 (it returned the bare error); `RGK-113` no longer reads a `$.word` inside a quoted literal (prose) as a data reference.
  - R-L5: the three docs examples that use a `core` fragment at `rachana: 1.2` (`WRITING_SUTRAS.md`, `TUTORIAL.md`, `GENUI_ARCHITECTURE.md`) are written at 1.3; the tutorial no longer names a level for the scaffolded Sutra.

## 1.4.1 (2026-12-03)

- **The Drishti backend of the GenUI kit no longer lets a model choose the request path (gate finding M6)**: `table`, fragment `id` and `board` are checked against their allowed shape (names `^[A-Za-z0-9_.-]{1,128}$` without `..`, boards `^[A-Za-z0-9_-]{8,64}$`, fragment ids `[library/]name[@n]`) and percent-encoded as one segment; anything else is refused locally with `RGK-182` before any request (`..`, `/`, encoded slashes, absolute URLs, query and fragment characters). The three tool schemas carry the same patterns. The HTTP opener follows no redirect (urllib would resend `Authorization` to another host), and a non-https `drishti.url` is refused with `RGK-183` unless it is loopback. The kit already sends `note` on publish; the server side of it is Drishti's.

## 1.4.2 (2026-12-03)

- **Retrieval quality (i9c lane GR3)**: the five questions the first held-out set missed (1.4.0) were rotated into the tuning set as tasks (`policy-draft-vs-approved`, `model-answer-and-sources`, `exposure-against-ceiling`, `portfolio-swing-drivers`, `controls-breaching`; four new fixtures) and fixed in the doc blocks of the fragments that should have been found (`core/version-diff`, `core/exceptions-list`, `ai/answer-card`, `ai/citation-list`, `finance/limit-gauge`, `limit-table`, `pnl-waterfall`, `pnl-tiles`: a use-when sentence and keywords in a user's words). The ranker had two class-wide faults, fixed as rules with a test: words were matched only after stripping a plural `s` (`breaching`/`breach`, `quoted`/`quote` never met; one light stem now serves both sides) and pronouns and question words (`their`, `they`, `which`, `how`) scored against any doc that happened to say them. No question is special-cased. Tuning set 64 of 64 pass (replay re-recorded), retrieval@3 100% of 64 needs. Libraries `core` 1.4.1, `finance` 1.1.1, `ai` 1.0.1 (manifests rebuilt, gates pass).
- **Ranking cases shared with Drishti (`tools/sajha/tests/fixtures/ranking_cases.json`, run by `tests/test_ranking_cases.py`)**: the four earlier ranking and shape cases plus ten new ones for the stem (quote/quoted, breach/breaching/breaches), the stop words (their, which) and the words kept (who, when), in the shape of Drishti's `genui/ranking_cases.json`, so that its Java ranker (`GenUiCatalogue`) is held equal to the kit's.
- **Held-out set, second edition (`eval/heldout/retrieval.yaml`)**: 25 new questions (finance, risk, operations, health, retail, public sector, people, AI) written from fragment names and summaries only; **retrieval@3 92.0% (23 of 25)**, measured once, not tuned to (the figure stands as measured; no keyword or rule was changed afterwards). Misses: "which survey respondents are unusual compared with the rest" (core/distribution, scatter-plot) and "walk the org chart from the director down to team leads" (core/tree-table). The first edition's 17 other questions are in-sample now (100%); they are not reported as held-out.

## 1.4.0 (2026-12-03)

**Breaking for Sutras written at level 1.2 that use `core@` or `finance@` fragments: move them to `rachana: 1.3` (see Migration).** The language itself is unchanged; 1.3 only adds names.

### Migration

A Sutra uses fragments of its own level only (`RCH-2008` otherwise). `libraries/core` (1.4.0) and `libraries/finance` (1.1.0) are now level 1.3, so a Sutra at `rachana: 1.2` that names a `core@1` or `finance@1` fragment no longer compiles against the bundled libraries. To move it:
1. Change the header line `rachana: 1.2` to `rachana: 1.3` in that Sutra, and in every fragment or Sutra file of yours that it uses (one Sutra cannot mix levels, so a module's own fragments it uses move with it).
2. Change nothing else: 1.3 adds the kinds `spans`, `sequence`, `thread`, `board`, `load: visible`, `select: multi` and `bulk: true`; no 1.2 text changes meaning.
3. Where a project pins libraries (`rachana.lock`), lock `core` 1.4.0 and `finance` 1.1.0 again (`rachana lib lock`); `ops` is 1.0.1.
4. Compile once: `rachana check` (or your host's check) names any file still at 1.2 with `RCH-2008`.
Sutras that use no `core@` or `finance@` fragment, and fragments of your own libraries that name none, need no change.

- **Libraries core and finance are written for level 1.3; the catalogue shows each fragment's level (i9c, GR2 follow-up)**: every fragment and example of `libraries/core` and `libraries/finance` is `rachana: 1.3` and their manifests need language 1.3, so a Sutra can mix core, finance, ops and ai fragments (a Sutra uses fragments of its own level only: core at 1.2 beside ops at 1.3 could not compile). `search_fragments` and `get_fragment` carry `level`. `LiveScreens` writes its Sutra at the newest level; library tests, the CLI tests and the example moved to 1.3. Conformance 0 failing at 1.2 and 1.3. `ops/problem-list` and `core/exceptions-list` sort and highlight a `critical` severity above `high` (`ops/approval-queue` highlights it); the doc blocks of `core/ranked-bars`, `series-line`, `measure-table` and `pivot-table` gain the words and the use-when sentence a question uses ; the ranker's name weight rose from 3.0 to 5.0 (`catalogue.py`) so a question that names a fragment finds it, and the doc schema gained `panel-id`.
- **`check_sutra` resolves tables and columns inside a source expression (RGK-112, new RGK-113)**: `from: "sort($.t, @.X, true)"` or a filter source is checked against the table's columns (mapped columns and the `@.COLUMN` the expression reads; a `map(...)` source builds its own rows and is not judged), and a `$.name` that no `data:` entry declares is refused (`RGK-113`, with the declared names). Shared cases: `tools/sajha/tests/fixtures/check_cases.json` (16), run by `tests/test_check_cases.py`; Drishti's `GenUiCheck` reads the same file.
- **Evaluation set re-run** (mock, offline replay): 59 of 59 pass after the level, check and doc fixes above; `eval/replays/mock.jsonl` re-recorded because the mock's drafts changed legitimately (the level markers and the drafts that tripped the gaps are gone, one repaired draft added).
- **GenUI evaluation set and runner (i9c lane GE; `eval/`)** (retrieval@3 of the main set is in-sample: four fragments' doc blocks were given words taken from its questions after the first run; the honest figure is the held-out set below): 59 tasks (a question in plain words, the tables in hand, the drafts the mock model plays, assertions over the ViewModel) across market risk, counterparty and collateral, portfolio and trading, sales, operations, project, people, public sector, life sciences, health, energy, news, governance, AI quality and five declines; synthetic tables only (`make_fixtures.py`, seeded, 49 fixtures). `rachana_eval.py run` drives the kit's real tools (`search_fragments`, `check_sutra`, at most 3 attempts, the plain-table floor) with a model plug-in (the mock: no network, no key, same answers every time) and builds each ViewModel with the tools bundle on Node (`node/engine.mjs`); `--record` keeps the transcripts, `replay` re-verifies them offline and notices a changed task. It reports first-try validity, validity within 3, fulfilment, fallbacks, retrieval@3, the problem-code histogram and every failure. The runner's own cases are `eval/tests/test_runner.py` (13). First run with the mock: 55 of 59 pass; the four failures and six retrieval misses are findings, listed in the report, not hidden.
- **`DocBlockLint` from the bundle; the Python twin deleted (i9c lane GR2)**: the tools bundle exports `docLint({text, file?, kind?, severity?})` (RCH-2093, the compiler's own rule) and `drishti_rachana.engine.Rachana.doc_lint` calls it; the GenUI kit (`checker.doc_lint`, the catalogue's doc problems, a board's own doc warnings) asks the bundle, and `drishti_rachana_genui/doclint.py` is gone: one checker, one owner. The twin's cases moved to `js/packages/rachana/test/doc_lint.test.mjs` (a thin doc at its places, sample row and example against the parameters, a screen's doc, aggregates, every shipped fragment clean). Without V8 the kit reports no doc problems (RGK-150 already says the compiler is missing). Bundles rebuilt (`build_js.py`: conformance 2719 cases at 1.2 and 1.3, 0 verified failing).
- **Doc schema: `aggregates:` (i9c lane GR2)**: a doc block may list the figures a fragment sums, averages or otherwise combines itself, `aggregates: [{ function: sum|average|count|min|max|choice, of: rows.value, in-words }]`, so that a host (Drishti's GD2) can refuse a fragment that would add up a non-additive measure. `DocSchema` (the source) and `DocBlockLint` know it; `spec/1/sutra.schema.json` and `tools/sajha/schemas/doc.schema.json` regenerated from it; 19 fragments of `core` and `finance` that aggregate are marked (manifests rewritten).
- **GenUI kit: two backends and `describe_data` (i9c lane GR1; `tools/sajha`, plugin 0.2.0)**: the kit's tools sit behind a `Backend` protocol (`drishti_rachana_genui/backends`); today's code moved unchanged in behaviour to `backends/standalone.py`; new `backends/drishti.py` speaks HTTP to a Drishti server's `/api/v1/genui` endpoint set with the user's own token (`RACHANA_GENUI_DRISHTI_TOKEN`, never a setting; no model inside; model-written rows refused, `RGK-173`). Settings `backend` (`standalone` | `drishti`) and `drishti.url`; fifth tool `describe_data` (names, types, masked flags, synthetic sample row; never data). `tests/test_backend_contract.py` runs one case file against both backends, Drishti as a fake HTTP server answering the recorded shapes in `tests/fixtures/drishti_shapes.json`.
- **Held-out retrieval set (`eval/heldout/retrieval.yaml`, `rachana_eval.py heldout`)**: 22 questions in fresh domains and phrasings, written from fragment names only, text only, frozen and never used for tuning; reported on its own: **retrieval@3 77.3% (17 of 22)** at this commit (misses: a policy-text comparison, "what did the model say and which documents did it quote", exposure against a ceiling, a portfolio swing and its drivers, controls breaching thresholds). No keyword was tuned to it. When a miss is fixed by a keyword, that question moves to the tuning set and a new one replaces it.
- **Library versions follow their content**: `core` 1.4.0, `finance` 1.1.0, `ops` 1.0.1 (level 1.3, `aggregates`, `critical`; manifests rewritten).
- **Fixes found by the gate**: `search_fragments` had lost its class name (`SearchFragmentsTool`, as its schema says; a test now loads every tool by the class its schema names); `check_sutra` no longer judges `group(...)` sources or the inside of a nested filter (RGK-112 false errors; four new shared cases, 16 in all); the Drishti backend turns an error body that is a string (a 401 from a sign-in filter or proxy) into a problem instead of raising `TypeError`.

## 1.3.0 (2026-12-01)

- **Data Protocol v1 additions for large graphs and pick lists (RCH-014; words, step R0)**: `can` gains `sample`, `around` and `distinct`; a graph is two tables (`<name>.nodes`, `<name>.edges`) whose schema documents may carry `graph`; `sample` `{top, by, keep?}` answers every kept edge then the heaviest of the rest and carries `hidden` (the reader's own count of edges not sent); `around` `{node, hops?, dir?}` reads the neighbourhood (an unknown or hidden node: empty, 200); `distinct` `{col, limit?, search?, counts?}` lists values with `more`. Schemas `filter.json`, `page.json`, `schema.json`; Arrow metadata `rachana.hidden`, `rachana.more`; case words `graph-sample`, `distinct`. PROTOCOL 6.5, 6.6.
- **Language level 1.3 and ViewModel contract 1.4 (RCH-008, RCH-009; words, step R0)**: the kinds `spans`, `sequence`, `thread` and `board`, panel `load: visible`, `select: multi` and action `bulk: true` (SPEC 2.3 "Since 1.3", "Contract 1.4").
- **The reference hosts build RCH-014** (lane R1): `can: sample, around, distinct` in the Java host (`RowQuery`, `GraphQuery`) and the Python host (`graph_query.py`); `hidden` and `more` in JSON, NDJSON and Arrow metadata (`rachana.hidden`, `rachana.more`); a live table declares `graph: {role, pair, source?, target?, weight?}` and then can sample, around and distinct (and answers them over the reader's own rows). Cases (new files only): `protocol/graph` (14), `protocol/distinct` (9), `protocol/noninterference-graph` (4: two readers, one hidden edge: the shapes are identical and `hidden` counts only the reader's own edges); `needs: graph-sample | distinct`. All 190 `protocol` cases pass on the reference (live one included), Python and live hosts; every pending list is empty.
- **Language level 1.3 and ViewModel contract 1.4: four flow kinds** (lane R2; RCH-008): `spans` (a tree, a Gantt chart or a timeline of spans), `sequence` (messages between participants along time or order), `thread` (messages in conversations; a list field `labels`) and `board` (cards in columns and lanes; `counts` from the host). They are dataset kinds like `grid`: the panel's data names a dataset and its fields (`SpansData`, `SequenceData`, `ThreadData`, `BoardData`), never rows; `participants` and `counts` name a second `data:` entry (a second dataset). The Sutra's option names `rowKey`, `category`, `card`, `stages` and `message` fill the record's `id`, `kind`, `title`, `columns` and `body`, which a panel's own keys take. A field the rows lack is `RCH-2029` at bind; level 1.2 is `RCH-2008`. `Grammar.LEVELS` is `1.2` and `1.3` (the default of the tools is 1.3, a Sutra reads at its own level); `Request.forPainter("1.3")` refuses (`RCH-5004`) a view with one of the kinds. The stamp is `1.4` only when a document uses one of them (or `load`, `select`, a bulk action). Java `ViewModelSchema` equals `spec/1/viewmodel.schema.json` (91 definitions); `spec/1/rachana.lang.json` and `sutra.schema.json` regenerated at 1.3. Cases: `sutra/binder/flow-kinds` (7), `problem/flow-kinds` (8), `problem/levels-1-3` (5).
- **`load: visible`, `select: multi`, `bulk: true`** (lane R3; RCH-009 rest; level 1.3, contract 1.4): a panel with `load: visible` is written without data (`PanelView.load`) in a build that names no panels and filled by a bind request that names it (`panels=<id>`); `select: multi` on `table`, `grid` and `live` panels (`PanelView.select`); `bulk: true` on an action (`ActionView.bulk`) makes the painter send the selected row keys as `keys`; a bulk action on a panel without `select: multi` is `RCH-2023`. A painter of 1.3 gets the view without `load` and `select`, and is refused (`RCH-5004`) a bulk action.
- **Private libraries** (lane R4; RCH-012): the proof that a third publisher's key in a host's trust list resolves `use: acme/note@1` from a local folder of `.rlib` files and `rachana.lock` with no network, is refused (`RCH-2113`) without the key and when unsigned under `require-signed` (`PrivateLibraryTest`); DESIGN "Private libraries" and a WRITING_SUTRAS example. The host settings `libraries.trusted-publishers` and `libraries.require-signed` are read by the JVM server (the only host that reads them): Ed25519 verification moved to Core (`Ed25519Verifier`, `java.security`; the tools delegate), `TrustSettings` reads the two settings, and the standalone server's config takes `libraries: { paths, trusted-publishers, require-signed }` and refuses a library the trust list does not accept (`RCH-2113`; `LibraryTrustTest`). The bundled libraries (`core`, `finance`, `ops`, `ai`) are part of the product and are never checked against the trust list, so `use: core/...` compiles under any setting; `require-signed: true` with no `trusted-publishers` refuses every private library ("require-signed is on but no trusted publishers are configured"), it never accepts a self-signed one. Example: `libraries: { paths: [/opt/rachana/libs], trusted-publishers: [ed25519:9f3c...], require-signed: true }`.
- **Libraries `ops` (7 fragments) and `ai` (5)** (lane R5; RCH-013; language 1.3): `ops/job-runs`, `run-timeline` (spans), `plan-gantt` (spans), `health-board`, `problem-list`, `approval-queue` (a `decide` event carrying the row's `hash` unchanged) and `task-board` (board); `ai/transcript` (thread), `call-log`, `eval-scorecard` (optional `coverage` and `simulated` columns), `answer-card`, `citation-list`. No product, vendor or agent-framework word; two examples and a golden each; `rachana lib gate` LG1 to LG5 and LG8 pass. The fragment's `needs.language` is the level its file declares; the tools read the library at the newest level.
- **The Sutra schema knows level 1.3** (`spec/1/sutra.schema.json`): the four flow kinds are closed shapes (`propertyNames`) with typed options (fields, tones, stages, statuses, participants, counts), `select` is allowed on `table`, `grid` and `live` only, a `bulk` action needs `select: multi`, and a name of level 1.3 in a Sutra that does not declare 1.3 is refused; the 14 conformance cases the schema accepted but the compiler refused are refused by the schema too (`schema_cases` ratchet unchanged at 196). The library gallery builds fragment pages at the library's own level.
- **Elements 3.5.1 vendored whole; the painter vectors run (RCH-004; lane R6)**: the pack ships the lazy parts (`drishti_tree-sequence`, `drishti_views-threads`, `drishti_views-board`, `drishti_inputs-approval`, the chart geo and report parts), the workers and `fixtures/fire_cases.json`. `js/packages/rachana/test/fire_vectors.test.mjs` replays the 32 `fire` cases through the painter's state logic (Elements' `StateStore`, `resolveFire`, `resolveWire`) and fails when the vectors and `conformance/1/fire` name different cases; `runners/flow_browser.py` (in the browser lane) paints a `sequence`, a `thread` and a `board` panel from the vendored pack's lazy parts.
- **One Data Protocol wire client: Drishti Elements' `rdpSource` (RCH-006; lane R6)**: Drishti Elements 3.5.1 (tag `v3.5.1`, ViewModel contract 1.4) is vendored under `js/vendor/drishti-elements/3.5.1` by `python3 tools/elements/cli.py pack --libs core,views,events,chart,grid,graph,tree,data --data --label 3.5.1` on the tag (the pack list `drishti-elements-pack.json` holds each file's SHA-384). `js/packages/rachana/src/data_client.js` is **deleted**: `<rachana-view>`, `screen.js`, `screen_host.js` (the worker) and the painter's live tables read, page, follow, window and write only through `rdpSource` (`src/rdp.js` keeps one source per table, `RdpTables`, and `liveTables`; it holds no HTTP, Arrow, NDJSON, SSE or bridge code). A worker imports the pack named by the new `elements` attribute (default: the page's `drishti-elements` script tag) to get `rdpSource`; without a pack address the view binds on the main thread. A plain read is Elements' `GET rows` (PROTOCOL 4): `StaticHost` answers it. The JavaScript exports `DataClient`, `DataError`, `BridgeChannel`, `pageRows`, `arrowPage`, `ndjsonPage` and `ulid` are gone (Elements' `RdpError`, `rdpArrowPage`, `rdpNdjsonPage`, `ulid`); `test/one_wire.test.mjs` fails when `tableFromIPC` or `EventSource` appears outside the vendor folder or `data_client.js` returns. The 1.2.0 line about the Data Protocol client of `<rachana-view>` is superseded by this one.
- Not in 1.3.0, moved to 1.3.1: counted evaluation budgets (RCH-011, step R7).
- Version 1.3.0 (poms, Facade, conformance runner, npm packages, Python package, uv.lock); the runtime and tools bundles are rebuilt.

## 1.2.0 (2026-12-01)

- **Library `core` 1.3.0** (was shipped as 1.2.0 with seven screen fragments in v1.1.2; the head changes `data-table`, `record-card`, `tabbed-views` and `tree-table`, so it is a new version): 41 fragments, MANIFEST rebuilt. A use that pins `core` 1.2.0 still resolves the v1.1.2 text from that release.
- **Fixed: the Arrow page dropped the protocol additions** (`arrowPage` of `js/packages/rachana/src/data_client.js`): `<name>$reason` (a mask's reason), `rachana.at` (`version.at`), `rachana.historical` and `rachana.notices` are now read, as PROTOCOL 3.2 and 5.2 say; `test/arrow_page.test.mjs`.
- **`<rachana-view>` binds in a Web Worker, on Drishti Elements 3.4** (lane R4; RCH-006, RCH-003): the `worker` attribute moves the runtime bundle, the Data Protocol client and the plan, decode, bind and diff work into a module Worker (`src/view_worker.js`, `screen_host.js`; the page's end is `worker_screen.js`), so a host page's main thread only paints; the painter and its live panels stay on the page. It is optional and falls back to the main thread, with the same ViewModel, when Workers are missing, the page's `fetch` is wrapped (the static-files host) or the host gave its own, or `form="arrow"`; a Sutra's own problem is raised the same either way. **`as-of`** (attribute and `asOf` property): an ISO time or the host's opaque position goes in every query (`asOf`), the view is `historical` (stamped on the ViewModel as `asOf` and `historical`), a live subscription with it is refused by name (`rdp.asof.live`) and a write is refused (`rdp.write.forbidden`). **`registerKind`** passes a host's own panel kind to the painter. The vendored pack is Elements 3.4.0 (`js/vendor/drishti-elements/3.4.0`, drishti-elements `i9/elements-3.4-fix` at 338dace, made with the repository's pack tool; made again if the v3.4.0 tag lands on other content). Tests: `worker_conformance.test.mjs` (a real worker_threads Worker against the main-thread Screen), `runners/worker_browser.py` (main, worker and no-Worker fallback paint one ViewModel). `data_client.js` stays the transport of the runtime: Elements 3.4.0's `rdpSource` now carries Arrow and NDJSON pages, the bridge and filtered, conflated and windowed follow (`drishti_rdp-wire.js`), so `data_client.js` is a second copy of that wire; moving `<rachana-view>` onto `rdpSource` and deleting it is carried to Rachana 1.3 (both are checked against the same protocol cases).
- **The specification licence is in force** (owner, 2026-11-28): `LICENSE-SPEC.md` no longer says "draft"; the licensor is unchanged and the runtime stays proprietary (`LICENSE`). The header lines of `spec/` and the generators drop "(draft, not yet in force)"; conformance case files keep their header (a case is added, never edited) and the licence says that line does not change its terms. DECISIONS D14 records it.
- **Data Protocol v1 is approved** (owner, 2026-11-28; DECISIONS D33), with four additions under section 14 folded in: **a mask's reason** (`{"$masked": true, "reason": "<word>"}`, the column's `maskReason`, the host's `maskReasons` in the base document and the bridge `welcome`, Arrow `<name>$reason`; PROTOCOL 3.2); **notices** on rows and query answers, derived from the reader's rights and the request, never from rows (`notices: [{id, text, tone?}]`, Arrow `rachana.notices`; 11); **reading as of a time or a position** (`asOf` as a date, a timestamp or an opaque host position; `can: asof`; `version.at` on every answer of such a table; `historical: true`; today's rights; `410 rdp.asof.unavailable`; a subscription with `asOf` is `422 rdp.asof.live`; 6.4); **noninterference** (a numbering of the change stream per reader, so a hidden row's change is no message, gap or empty patch; counts, cursors and refusals over the reader's rows; 9.1). Schemas: `schema.json`, `page.json`, `filter.json`, `error.json`, `bridge.json`.
- **ViewModel contract 1.3** (`spec/1/viewmodel.schema.json`, SPEC "Contract 1.3"): `Masked` (a dataset value's mask with its reason), `Cell.masked`, `maskReasons`, `asOf` (`AsOf`: date, instant, position) and `historical` on the ViewModel, `PanelView.notices` (`Notice`). Every addition is optional and left out when unused; no golden changes (the compiler writes them from the host's facts: see the next entry).
- **The compiler writes ViewModel contract 1.3** (lane R2): a masked value that has a reason keeps it (`Node.masked(reason)`, `Node.maskReason()`; `TableSchema` carries a column's `maskReason` and a cell's `{"$masked": true, "reason"}`) and the binder writes `Cell.masked` and the dataset's `{"$masked": true, "reason"}`; the build's `Masker` gives the host's `maskReasons`, a panel's `notices(panelId)` and `permits(permission)`; `ViewBuilder.Request.withReading` (`Reading(position, historical)`) writes `asOf` (the request's date and instant, the host's position) and `historical`; `Request.forPainter("1.2")` builds for a painter below 1.3: reasons and the point read are left out, and a view that would carry notices is refused (`RachanaException`, new code `RCH-5004`), never cut. The stamp is `1.3` exactly when one of the additions is in the document, so every earlier golden is byte for byte unchanged (no golden changed). `LiveScreen` and the conformance runner take the same as `given.maskReasons`, `notices`, `reading`, `painter`, `permissions`.
- **The Java `ViewModelSchema` is the published schema** (`spec/1/viewmodel.schema.json`): the records `Masked`, `Notice`, `AsOf` and the components of 1.3 are generated into it, and the 1.2 shapes the Java records hold as maps (`ActionView`, `EffectView`, a point's `on`, a surface's `ev`/`set`/`on`, a form's `values`, the order of the panel kinds and of `PanelData`) are now the specification's, so every one of the 80 definitions is structurally equal (`ViewModelSchemaMatchesSpecTest`, the rule of `compare_viewmodel_schema.py`).
- **Panel `requires:`** (SPEC 2.8 item 8): a permission the host answers; a reader without it gets no trace of the panel (not in the view, not in the keys, an event naming it is `RCH-5001`). A use may carry it like `when`.
- **State in the address** (SPEC 2.8 item 1): `url: true` is accepted on a screen's own state (`state[].url` is `true`; the host writes the value as `state.<id>=...`); at most 8 per screen (`RCH-2012`), not on a fragment's private state (`RCH-2023`), `url` is a boolean (`RCH-2029`); `remember: user` still waits for the view-state document.
- **`profile-keys: pass`** (SPEC 2.3, D-R1): a fragment's first panel with this key lets a use carry the host profile's panel keys (`pivot` in Drishti); they go on that panel and the grammar the host loaded validates them (`RCH-2023` for an unknown one); without the mark a use still takes only its own keys (`RCH-2048`).
- **Conformance** (compiler): `sutra/contract-1-3` (11 cases), `sutra/fragments-profile-keys` (3), `problem/state-address-and-requires` (5).
- **Conformance**: `protocol/masks`, `protocol/asof`, `protocol/noninterference` (16 cases). A protocol case names the additions it needs (`needs`: `asof`, `mask-reason`, `notices`, `reader-numbering`); `protocol_check.py` reports it `pending` for a reference host whose entry in `tools/conformance/protocol_pending.yaml` lists one of them (`--pending` for a host of your own), and the release tool refuses while any list is non-empty. The checker reads `<name>$reason`, `rachana.at`, `rachana.historical` and `rachana.notices` from Arrow answers. The reference, Python and live hosts pass every case they run; the four cases the hosts already meet are verified. Schema examples for every addition (`tools/conformance/schema_examples.yaml`) run in the schema guard.
- **No Rust in Rachana** (owner, 2026-11-28; DECISIONS D34). The GenUI kit's MCP tools stay the sajhamcpserver plugin (`tools/sajha/`); `describe_table`, `update_dashboard` and a Sutra check against the host's table schemas without data are listed for it (ROADMAP 3).
- **The reference hosts build the Data Protocol v1 additions** (lane R1; every entry of `tools/conformance/protocol_pending.yaml` is gone, so all 164 `protocol` cases run and pass on the reference, Python and live hosts). **`asOf`**: a table that declares `asof` keeps its history (`MemoryHost`, `DataHost`) and answers a date, an instant, a position or a snapshot version; `version.at` on every answer, `historical: true`, `410 rdp.asof.unavailable`, `422 rdp.query.unsupported` (`asof`) for a table without the capability, `422 rdp.asof.live` for a subscription (HTTP body, bridge `sub`) that carries it. **Mask reasons and notices**: `TableProvider.maskReasons()` and `notices()` (Java), the base document's `maskReasons`, `{"$masked": true, "reason"}` kept by `TableSchema.decode`, Arrow `<name>$reason` (Dictionary) and `rachana.at`, `rachana.historical`, `rachana.notices` written and read by `ArrowRows` and the Python Arrow writer, `ReaderView.maskReasons` and `ReaderView.notices` for a live table's reader (the 7-argument constructor stays). **Fixed (RCH-002): a live table's change of a row a reader cannot see was sent to that reader as an empty patch** (and left a hole in a filtered stream's numbering): each audience now has its own `seq` (`LiveTable.ReaderStream`), advanced only by a change that carries something for it, its answers' `version` and its `after` positions are in that numbering, and it has its own replay log. Two cases of `live/readers` that expected the empty patch are corrected (`patches-reach-only-the-readers-whose-rows-they-are`, `a-windowed-readers-total-counts-their-rows-only`).
- **`rachana conformance protocol`** (Node CLI): the protocol cases against any host (`--base`, `--with-live`, `--pending`), or a reference host it starts (`--reference`, `--python`, `--live`); it hands over to `tools/conformance/protocol_check.py`, the one checker, which now also sends a fixture's `maskReasons` and `notices`.
- **Library `core` 1.2.0: the panel keys of a table, a tree, a record card and a tabbed view are parameters** (lane R3). `core/data-table` gains optional `more-label` (words or a template for the rows the limit left out), `children` (a row function giving child rows, so the table expands as a tree), `expand` (levels open, 99 for every level), `highlight` (a row condition), `emits` (the events a click raises, written as a panel writes them), `form`, `phone` (a tier, or a tier with rows, columns and sort) and `pivot`; `core/tree-table` gains `key`, `code`, `when`, `span`, `phone` and `id`; `core/record-card` makes `facts` optional (the card then lists the record's own fields in their order) and gains `phone`; `core/tabbed-views` takes up to 16 panels in `body` (was 6) and an optional `tab-when` (a function over each part: only the tabs it keeps are shown). Every parameter is optional and a use that leaves it out is unchanged: no existing golden or example changes.
- **Compiler** (`TypedFragment`): four new name types, `emits`, `form`, `phone` and `pivot`, whose value at the use (a list, a mapping, or a tier) is copied whole into the panel's key of the same name, and checked as that key is checked once the panel is expanded; the keys `columns`, `moreLabel`, `phone`, `children`, `expand`, `highlight`, `emits`, `form` join the keys left out of a panel when the fragment writes them as a whole optional parameter the use does not give; `moreLabel` takes a `text` parameter as its words (a template as its expression). Conformance `sutra/fragments-panel-structures` (4 cases).
- Version 1.2.0 (poms, Facade, conformance runner, npm packages, Python package, uv.lock); the runtime and tools bundles are rebuilt.

## v1.1.2 (2026-11-28)

Library release: no language change, no compiler change, every golden and conformance case that existed is unchanged.

- **Library `core` 1.2.0: seven screen fragments.** Each is composed from existing panel kinds, with a doc block, an example and a golden: `core/kpi-strip` (up to eight headline figures, each with its change, a caption, an optional sparkline from a history table, and a command it raises on a click as `open0` to `open7`), `core/tile-grid` (up to nine tiles with label, figure, change and caption, under a heading made of its `title`), `core/exceptions-list` (what needs attention, most severe first, a row raises `open` with its command, a `high` row highlighted), `core/change-feed` (what changed since a reference time: before, after, change, the drivers in a sentence, a command that explains it; `since` is a `text` parameter with `dynamic: true`, so it takes plain words, a template such as `${first($.meta).SINCE}`, or nothing), `core/use-bar-table` (a measure against its limit with the share used as a bar and a state, the fullest first), `core/calendar-list` (the next dated items) and `core/headline-rail` (the newest headlines in a narrow column). The conformance FROZEN hash of `sutra/fragments-panel-keys` is corrected, the `headline-rail` text reads date, the `tile-grid` example writes two decimals. A figure's or a tile's label is read from the data (it is the panel's title, which is a template). Conformance: `sutra/fragments-screen` (one case per fragment, with a host's own column names mapped by `columns:`); `CoreScreenFragmentsTest` (the same uses against the library itself).
- Version 1.1.2 (poms, Facade, Python package, npm packages, plugin dependency); the runtime and tools bundles and the committed copies are rebuilt.

## v1.1.1 (2026-11-28)

- **Core fragments take the panel keys a screen needs** (library `core` 1.1.0, language unchanged): `core/data-table` gains optional `key` (F1 to F12), `code`, `empty`, `when`, `span` and `where` (a function over the row: `lambda r: r.AMT_USD > 0`); `core/record-card` gains `title`, `key`, `code`, `when` and `span`, and its head is optional (`name`, `subtitle` and `status` may each be missing; with a `title` it is a plain record view, the headless record list); the new `core/tabbed-views` is a tabs panel over a list (`each`, a `tab-title` function, `layout`, and a `body` slot holding the panels every tab shows, `@` being the tab's record). `source:` and `waits:` stay what a use already carries (`use:` takes `source`, `when`, `waits`); `pivot` is a host profile feature and not a Core parameter. Every earlier use compiles to the same ViewModel (the goldens are unchanged); the new fragment has an example and a golden; the other uses are proved in `CoreFragmentParamsTest` and `sutra/fragments-panel-keys`.
- **A use of `core/data-table`, `core/record-card` or `core/tabbed-views` may keep its own panel id** (library `core` 1.1.0): the optional parameter `id` names the fragment's first panel exactly (`as: holidays` with `id: holidays` gives the panel `holidays`, not `holidays-table`), so function keys, `maskedPanels`, events and `panel:` links keep working on a converted screen; the fragment's other panels stay `<as>-<id>` (record-card's status panel is `<as>-state`). A fragment of any library opts in by marking one `id` parameter `panel-id: true` (a new parameter key, DESIGN 5); only a value the use itself gives counts, and every other fragment, including one whose panel id is a `%{id}` parameter, keeps `<as>-<id>` exactly as before . A use that does not give it compiles to the same ViewModel as before (the goldens are unchanged). Conformance: `sutra/fragments-panel-keys` (one more case); `CoreFragmentParamsTest`.
- **Compiler** (`TypedFragment`): a panel key of `key`, `code`, `empty`, `when`, `where`, `span`, `height`, `pivot` or `waits` that a fragment writes as a whole `arg.x`, `%{x}` or `arg.f(@)` of an optional parameter the use leaves out is left out of the panel (it was written as the text `null`); a slot placed inside a panel's own `panels:` list (a tabs panel) is filled with the use's panels. Conformance: `sutra/fragments-panel-keys.yaml` (three cases).
- **The GenUI kit's MCP tools ship only as a sajhamcpserver plugin** (owner, 2026-11-28): the `js/packages/rachana-mcp` placeholder and the "generic Rachana MCP server" are retired (DECISIONS D31 withdrawn, ROADMAP and AI_GENUI reworded). Version 1.1.1 (poms, Facade, Python package, npm packages, plugin dependency).
- **Fixed: the examples did not run from a zip of the platform.** `pip install -e python` failed (`python/README.md` was missing), and the browser runtime bundle (`rachana.runtime.js`) and the compiler bundle (`rachana.tools.js`) were git-ignored build output, so the live-orders page was blank (404) and the `rachana` command stopped with "missing". Both bundles and `SHA256SUMS` are now committed in `python/src/drishti_rachana/bundle/` (the `rachana` command falls back to them when `dist/` is not built); a page whose bundle is missing says so. A README in each example (`live-orders`, `static-sales`, `server-demo`), `examples/live-orders/requirements.txt`, `flask_app.py [port]`, `rachana dev` now serves a page that paints (the static-files host was installed for `data/` beside `/page/<name>`, so the static-sales dev page stayed blank), the server jar takes its runtime bundle from the committed folder (a build from a zip had none in the jar), and `python/tests/test_examples.py` (both apps in process: page, bundle, data answer 200; both bundles match their recorded hash).

## v1.1.0 (2026-11-22)

- **The doc block is part of the language** (SPEC 2.9): `$defs/doc` of `sutra.schema.json` (summary, description, category, tags, use-when, avoid-when, data {table, in-words, sample-row}, example, see-also, keywords, and the earlier docstring keys), `docLine`, `docOf`, and the typed fragment file with its parameter, column and slot; the Sutra's and a panel's `doc` refer to them (a panel takes `doc:`; a parameter's, slot's or event's doc may be a block). New lint **`RCH-2093`** (`DocBlockLint`): a missing or thin doc block, field by field, placed, with its JSON Pointer; library gate LG3 fails on it; guard `LibraryDocBlocksTest`. Every fragment of `libraries/core` and `libraries/finance` carries the new fields (MANIFEST.sha384 rewritten). The spec files are LangFiles' output for 1.2. **A Sutra's and a panel's `doc` take the loose form** (`docLoose`, `docLooseOf`: an object, nothing required, other keys allowed, no length limit: exactly what 1.0.1 accepted), so no Sutra that 1.0.1 accepted is refused by the schema; the strict `doc` is the typed fragment file's and a library fragment's, and thinness is the lint `RCH-2093`, never a schema refusal (`schema_cases.py` holds three cases). **For library authors: library gate LG3 now fails a library whose fragments lack the new doc fields** (summary, description, use-when, data, example and the rest), so a library built for 1.0.x needs its doc blocks before it passes the gate; a Sutra without a doc block is unaffected (the lint is a warning by default).
- **GenUI kit lite for SAJHA** (`tools/sajha/`): the plugin with `search_fragments`, `get_fragment`, `check_sutra`, `publish_ui`; the catalogue from doc blocks (text and data-shape search); the check (kit rules `RGK-1xx`, then the compiler on V8; check tokens); rows fetched by the kit as the user, never through the model; boards pushed over SSE to a pure-JS page with `<rachana-view>` (strict CSP, no CDN); audit hooks; the risk mash-up example; README, guide, tool contracts; pytest. Design: `docs/GENUI_KIT.md`.
- **Two customer guides**: `docs/RACHANA_IN_FLASK.md` (wheel, compile a Sutra on the server, the page, a strict Content-Security-Policy) and `docs/RACHANA_IN_SPA.md` (npm package or browser zip, `<rachana-view>`, events, strict CSP; ES modules only, no type declarations yet). Python 3.10 or later (tested on 3.11 and 3.13).
- **`Rachana.close()`** (Python): frees the V8 isolate; also registered at interpreter exit, because a live isolate kept the interpreter from exiting on Python 3.13.
- **The plugin zip is reproducible**: `tools/sajha/package.py` builds it from the tree (INSTALL.md is `tools/sajha/INSTALL.md`; links that leave the kit's folder are reduced to text). The board server has no sign-in of its own: a board's link is the access (stated in INSTALL.md, the kit README and `GENUI_KIT.md`).

## v1.0.1 (2026-11-22)

Patch: the published Sutra schema only (no language change, no case changed, no API change). A Sutra the 1.2 compiler accepts did not validate against `spec/1/sutra.schema.json`.

- **Fixed: `spec/1/sutra.schema.json` (and `Rachana.schema()`, the schema every editor reads) lacked constructs the 1.2 grammar accepts.** The file is generated from the grammar by `RachanaSchema`, which wrote Core's keys by hand and took only a profile's keys from `Grammar`; the keys a later level brings (`Grammar.LEVEL_KEYS`) were never written into it. Now in the schema: the top-level `data`, `libraries`, `let`, `functions` and `state`; a panel's `on` and `actions` and a control's `on` (effects by trigger); the panel option `form` for every kind; a use's `as`, `slots`, `on` and its wiring keys; a panel or a use anywhere panels are listed (a `use` item is no longer refused); a tab's `body` without an `id`; `point-click`, `submit` and `cancel` as an event's `on`; the pivot `mode`; an expression option given as a number or true/false (a gauge's `max`); a table `limit` given as an expression (`ctl.top`); a library `use` of the form `lib@1/fragment@1`. The per-kind rules now apply only to a panel that names its kind (they applied to a panel without one, so every kind's required options were demanded of a `use`).
- **Guard: the schema cannot drift again.** `tools/conformance/schema_cases.py` validates every Sutra of the conformance cases that is not expected to fail, and every Sutra of `examples/` and `libraries/`, against the published schema (351 Sutras); `SchemaCasesGuardTest` (rachana-guards) runs it in `./mvnw verify` (skipped, with the reason printed, on a machine without python3, PyYAML and jsonschema). A Sutra that compiles and does not validate fails the build. The Drishti profile's constructs are left out (the schema is Core's); three places where the compiler ignores a value are listed in the script with the reason (the list only shrinks).
- **Fixed (patch gate): the schema was looser than the compiler in two places.** `rows`, `each`, `nodes`, `edges`, `source` and `children` are text only again (`rows: 5` is refused, as RCH-2029 does), and a table `limit` is a whole number of 1 or more or text holding `ctl.` (`limit: -5`, `0` and `many` are refused again). `schema_cases.py` now also proves the other direction: `MUST_REFUSE` names conformance cases the compiler refuses and the schema must refuse; the number of refused cases that validate (semantic problems) may not grow past a committed ceiling (194), nor may `LENIENT` (3).

## v1.0.0 (2026-11-21)

- **Level retirement: one language level, 1.2** (owner decision UP-0). `rachana: 1` and `rachana: 1.2` are 1.2; a Sutra or fragment that declares 1.0 or 1.1 is refused (`RCH-2009`) with "use rachana 0.12 upgrade". `Grammar.LEVEL` is the one level (`LEVELS` holds it alone, `MAJOR_ONLY` is it), every compiler, printer, format table and checker defaults to it, and the 1.0 and 1.1 readings are gone: the replay of level 1.0 (`compat/levels`, `moved-cases.yaml`, `level-switches.yaml`, `tools/regime/levels.py`, `LevelReplayTest`), the frozen 1.0 language files, the per-level cases and the 1.0 printer forms. `spec/1/rachana.lang.json` and `sutra.schema.json` are generated at 1.2.
- **`rachana upgrade` is removed from 1.0.0** (the Java `Upgrade`, `UpgradeCommand`, `UpgradeRule`, the Node and Python commands, `docs/guides/UPGRADE.md`, `compat/upgrade`). It lives in Rachana 0.12.0: run `rachana upgrade` from 0.12 on a Sutra written at 1.0 or 1.1, then use 1.0.0.
- **Corpus re-recorded at 1.2** (`compat/customers/drishti/2.9.11.i7b`, 481 Sutras, none with a problem): the Sutras are Drishti's own, upgraded to 1.2; the documents are compiled by Core (`tools/regime/CorpusCompileCore.java`, `corpus_export.py`). The reference's recorded binds ended with level 1.0 and are not recorded again (Core is the one implementation; the conformance suite holds the binder).
- **Fixed**: from level 1.1 the regular-expression functions ran on the default table, so an instance's own caps (`RachanaOptions.withRegexLimits`) did not hold; they run on the instance's.
- **Function catalogue examples** write a condition on an aggregate as `calc(sum(x), where = ...)`, the only form the language reads at 1.2.
- **Elements 3.3.1** (release commit 20661f0) vendored: `js/vendor/drishti-elements/3.3.1/` (SHA-384 manifest), the server pom, Python assets, Studio and docs name it.
- **Cases pinned to levels 1.0 and 1.1 are removed** (the level-declaration suites are rewritten for the one level; `until:` cases and the 1.0-only syntax and number cases are gone; `FROZEN.sha384` rewritten).
- **API removals** (logged in `java/api-removals.txt`): `tools.Upgrade*`, `Grammar.LEVEL_1_0` (now `Grammar.LEVEL`), `Printer.print(Expr, boolean)`.
- **`LiveTables.undeclare(name)`** (G4 gate): a host that releases a table it made (Drishti: a search pushed out of its live sources) takes the declaration out, so its spec no longer stays in the engine. Idempotent (answers whether it was declared); the table's tray, edit switch and open table go with it; every open subscription of it (and of its tray) ends with one `gap` frame `recoverable: false, expired: true` (the bridge passes `expired` on); a later read, write or subscription is `404 rdp.table.unknown` with `expired: true`, never a row held before, until the name is declared again (PROTOCOL 16, `error.json`, `patch.json`). A replaced declaration now also drops its cached edit form. Test: `UndeclareAndReusedIdTest`.
- **A reused change id with other content is refused** (G4 gate): a repeated write id was answered from `ChangeSink.prior(id)`, which carries no content, so the same id with a different change was answered as the first change. New SPI `ChangeSink.priorDigest(id)` (default `null`) gives the `Change.digest()` (new: SHA-256 of the canonical `table`, `op`, `key`, `basedOn`, `set`, `from`, `reason`; numbers by value) the sink kept with its first answer; `Outbox` gives it from its journal; the guard also keeps it in its own memory for a sink that keeps none. Same id and content: the same answer; other content: `409 rdp.write.conflict` with `reused: true`, audited `write-reused` (the host's audit sees it), never passed to the sink. Tests: `UndeclareAndReusedIdTest` (through the Data Protocol write path, also after an outbox restart), conformance `protocol/write#a-reused-change-id-with-other-content-is-refused`.
- **One level and the whole text at every parse entry point** (G4 gate F25, a silent wrong result): `MeasureFunctions` (a BI model's `functions:`) parsed at the retired level 1.0 with no end-of-input check, so `net(x) if c else 0` expanded to `net(x)`'s body alone and `net(x) total rubbish )(` was accepted; `CheckedMode.parse(text)`, `CheckedMode.require` (checked at 1.2, returned a tree read at 1.0), `FormRules`/`FormExpr` and `Parser`'s one-argument entries defaulted to 1.0 too. Now every entry goes through the one parse (`Parser.parseWithSpans(src, limits, table, macros)`), at `Grammar.LEVEL`, and a token after a complete expression is `RCH-2101` `unexpected '<token>'` at that token (its end included). The level-1.0 lexer and parser branches are gone; `ElCompiler` and `CheckedMode` refuse a level other than 1.2. `MeasureFunctions` expands calls anywhere in the tree (records, lists, slices, forms, lambdas, `??`, `**`; a `let` or lambda name is not taken for a parameter), refuses a call by name, and words a problem at its place (the token, or the call whose function is at fault: the cause is an `ElException`). `Json.read` also refuses text after the value (it dropped it). SPEC 4.1 rule 6 (one level, the whole text) and 4.10 rule 9 (measure functions); FORMAT 5.2: an `expr` or `expr-error` case may carry `functions`; 15 cases `el/measure-functions`. API removals: `ElSource` (the removed `rachana upgrade`'s reader, no caller), `Checker.check(..., boolean)`.
- **The last unverified case flipped**: `protocol/write#a-reused-change-id-with-other-content-is-refused` (read and run by the G4 gate); no case below `conformance/1/` is unverified.

## v0.12.0 (2026-11-21)

- **IDE launchers follow the platform standard**: one `run-configs/` at the repository root, every launcher named `Rachana: <verb> <what>` (IntelliJ folder `Rachana`), the same names as the VS Code tasks and launches; missing launchers added; the check `python/tests/test_launchers.py` (a test) keeps names, files and workspace in step.

- **`ProtocolHost.keys` is public**: a host that mounts the Data Protocol on its own routes (Drishti's Spring mount of a windowed
  stream's `POST /changes/{sub}/window`) reads a window's keys as the host does, a bare value as a one-part key, instead of copying the
  reader (G4 pass 3, live tables LV5). Case: `ProtocolHostTest.keysAreReadAsTheProtocolSendsThem`.
- **`rachana-server` reads and writes CSV with Drishti Tools (owner decision O6)**: the server's own RFC 4180 parser and writer are
  replaced by `tools-csv` 1.1.0 (`CsvReader`, `CsvWriter`; `drishti.tools.version` in `java/pom.xml`); Core and every other module
  stay free of Tools (`DependencyAllowListTest` allows `com.ash.drishtiplatform.tools:tools-csv` in `rachana-server` only). The install order is now
  Drishti Tools → Rachana → Lake → Drishti. The table writer writes LF line ends and no formula guard (the file is the table's own
  source and is read back as written). A CSV that holds only its header now keeps that column order when the first row is added
  (the old header read returned no names).
- **The same bytes on every run (G3 gate F1)**: a ViewModel's `layout.split` and `layout.sections` were written from `Map.of`, so
  their key order changed from one JVM run to the next and differed on Node; the server's home page listed Sutras from `Map.copyOf`
  (another order at every start), and the pending tables, a table source's column types, the bundle's `levels()` answer, the live
  reference server's answers and an audit event's fields had the same flaw. Every main source of every module now builds its fixed
  maps and sets with `com.ash.drishtiplatform.rachana.model.Ordered` (`map`, `set`, `copy`, `copySet`: in the order written, unmodifiable, no nulls,
  no duplicate keys), its working ones as `LinkedHashMap`/`LinkedHashSet`, and walks a concurrent map sorted. The guard
  `OrderedCollectionsGuardTest` (rachana-guards) refuses multi-key `Map.of`, `Map.ofEntries`, multi-item `Set.of`, `Map.copyOf`,
  `Set.copyOf`, `HashMap`, `HashSet`, the collectors that make them and an unsorted walk over a `ConcurrentHashMap` or
  `IdentityHashMap` in any main source (it replaces the narrower ViewModel-only guard). New cases `sutra/binder/layout` (areas with a
  split, tabs, sticky, phone, tablet; a flow grid with sections) and a server test of the home page with several Sutras over three
  starts; the conformance lane runs the JVM a second time at the newest level and compares the bytes.
- **A fragment of another level is refused (G3 gate F2, owner decision O1)**: the compiler accepted a fragment's `rachana:` key and
  expanded the fragment at the level of the Sutra using it, so a 1.0 fragment's `0.1 + 0.2` silently became exact inside a 1.2
  Sutra. A use of a fragment or block whose level (its key; none is 1.0) is not the Sutra's is now `RCH-2008` naming both levels and
  `rachana upgrade` (SPEC 2.1 rule 4). The conformance cases' fragments declare the level of the Sutras that use them (90 keys raised;
  the synthetic `demo` library's manifests and pins follow: `6f945cc7…` → `e5087749…`); cases `problem/level-declaration` (another,
  a missing and a later level refused; the same level read) and `sutra/level-declaration` (1.0 keeps doubles, 1.2 is exact, each
  through a fragment of its own level).

- **Duplicate leftovers (i7b audit S10, D6)**: `Signatures.Signature` loses its `legacy` component and `signatures.yaml` its four `del:` lines
  (DEL's names for functions; DEL is folded away and nothing read them; logged in `java/api-removals.txt`). The deprecated function
  spellings (`startsWith`, `oneOf`, `matchesCase`, `days`, `today` ...) are part of the frozen level 1.0 (SPEC 5.10, 7.2 rule 3: read, never
  offered, warning `RCH-2090`), so `conformance/1/el/coverage-old-spellings.yaml` stays as that baseline; they leave with level 1.0 at G4.
  `docs/design/SPEC.md` and `docs/design/DATA_PROTOCOL.md` keep decisions only (the specification is `spec/1/`); links to them corrected.
- **Product documentation**: the README describes the built product (parts, ways to use it, build, install order Rachana → tools →
  Lake → Drishti from release tags, IDE support) with front matter. One guide per major feature under `docs/guides/` (the language at
  level 1.2 with fragments as functions, libraries and `rachana lib`, the Data Protocol, live tables with editing and approvals, the
  server, Studio, the command line and SDKs, `rachana upgrade`) and four tutorials under `docs/tutorials/` (first dashboard, a library,
  live edits with approvals, a Flask live board), each run against the build. The planning pages `docs/OVERVIEW.md`, `MODES.md`,
  `ROADMAP.md`, `AI.md` and `ARCHITECTURE.md` are removed (the designs stay in `docs/design/`); module and example READMEs describe
  what is built.

- **Known duplicates folded** (i7b G3, I7B_DUPLICATES Q1 to Q3): the library manifest's exports and the `list` format write their
  JSON strings through `Json.quote` (a control character other than tab, newline and return is now written `\b`, `\f` or `\u00XX`;
  no committed file holds one); `median`/`percentile` share `Holistics.OfValues` with the other holistic functions, `count` and `nmiss`
  one count base, `stderr`/`cv`/`skewness`/`kurtosis` and `product` one encoder of a state of doubles (state bytes and numbers
  unchanged; API lines of the inherited members logged in `java/api-removals.txt`); the live-table declaration and the Data Protocol
  filter use `Checker.distance`; the form and state browser runners share `runners/static_page.py`.

- **Library doc texts are no longer cut at a comma; the 1.0.0 libraries' content hashes change** (G4, lead decision: no customers
  yet). An unquoted text in a fragment's flow mapping ends at its first comma: `delta: { type: number, optional: true, doc: The change
  against a reference, written beside the figure }` is the doc "The change against a reference" and a key "written beside the figure",
  and `rachana lib build` carried exactly that into the manifest (`core/key-figure`'s `delta`, and 45 more parameter and column docs
  across the two libraries). The cause is fixed where it starts: a parameter declaration takes only its keys (`type`, `doc`, `default`, `required`,
  `optional`, `columns`, `contract`, `min`, `max`, `options`, `pattern`, `max-rows`, `live`, `key`, `window`, `dynamic`, `of`) and a
  column only `type`, `doc`, `optional`; any other is `RCH-2048`, and a key with spaces says to quote the text (LIBRARIES.md 4.2 rule
  7). The 46 docs are quoted in the fragment files; the manifests, READMEs and `MANIFEST.sha384` of `core` and `finance` are rebuilt
  (`rachana lib build`, gates LG1-LG5 and LG8 pass, the gallery paints). `FragmentDocTextTest`: a cut doc is refused with the fix; a
  quoted doc with commas, colons, double and single quotes, `#`, a backslash, accents, CJK and an emoji goes through the manifest
  writer and back unchanged, and the manifest is not stale. Content hashes (SHA-384 of the canonical archive, signature left out):
  `core@1.0.0` `6736932f…5857fa7b1` → `f77b54a5…1610d2501`, `finance@1.0.0` `cc79698c…c23a30e68` → `87bd4ca2…178cc9c20`; a host
  that pinned them (a `rachana.lock`) pins the new ones.

- **`Final`'s state is public API, so a host keeps no copy** (G4 binder pass R-2). `com.ash.drishtiplatform.rachana.agg.Final` gains `encode()`,
  `decode(byte[])` and `isEncoded(byte[])` (the tag test Core's own holistic states use too), marked `[experimental]` in
  `java/api-surface.txt` (additions only). Drishti's `bicompute.functions.Final` (a copy kept because these were package-private) can be
  deleted: its once-per-parent figures and native measures store and read Core's bytes. `FinalTest`.

- **SPEC 9 items 11 and 12** (G4 binder pass, lead decisions): `and` is the canonical form from level 1.2 and a formula written with `and`
  stays as written (P10: nothing to migrate); `geomean`'s state and `skewness_pop`'s figure may differ in the last place from Drishti's
  retired kernel, and Core's kernel is authoritative (8.3h). Item 7 notes the 1.1 catalogue check. Upgrade rule `SAME_AT_EVERY_LEVEL`
  covers both.

- **The served ViewModel schema names the 1.2 `form` kind's data record** (G4 binder pass R-1; contract 1.2, append-only, CG4).
  `ViewModelSchema.DATA_BY_KIND` had no entry for `form`, so the schema Core serves (`ViewModelSchema.build()`, the text a host's schema
  test validates against) gave a form panel's `data` no record; it is now `FormPanel`, in the published order (after `chart`, before
  `live`), so the generated kind rules equal `spec/1/viewmodel.schema.json`'s, which already held it (the contract file is unchanged).
  `ViewCodeGeneratedTest` holds every panel kind to its data record. Elements' pinned copy of the contract file already has the record;
  the next Elements sync re-pins it with this release's file (no change expected).

- **Literal arguments checked against the function catalogue, the one place** (G4 binder pass P14; SPEC 4.10 rule 2). From level
  1.1 an expression's literal arguments are checked against `functions.yaml` when it compiles (`CatalogueArgs`), wherever a function
  has no check of its own words: a text outside its parameter's `enum` (`group(..., 'decade')`), a parameter typed `boolean-literal`,
  `integer-literal`, `number-literal` or `string-literal` given something else (`rank(agg, desc = 'sideways')`, `lag(agg, 1.5, order)`,
  `measure($.x)`), and an engine function's keyword-only parameter given by place (`rank(sum(x), 'sideways')`, which compiled before).
  Each is `RCH-2101` at the argument. Level 1.0 is frozen and keeps the reference's acceptance; the audit found every other enumerated
  text argument (`pad`, `datedif`, `yearfrac`, `intck`, `shift_date`, `fillmissing`, `interp1`) already held by its own check, which keeps
  its words. Suite `el/catalogue-arguments-1-1` (11 cases, verified); upgrade rule `CATALOGUE_ARGUMENTS` (nothing to rewrite: at 1.0 these
  are refused when they run).

- **Stack guard: Rachana never crashes on a deep input** (G4 binder pass P15). The depth bound (SPEC 4.12, 200 levels) refuses a deep
  expression with `RCH-2101` before any stack ends on a normal thread, but a host thread with less stack (Drishti's profile test thread)
  overflowed while still inside the bound: `coalesce(` 300 deep was a `StackOverflowError` there and `RCH-2101` on the reference. The
  parser, the checker, the printer and the binder now run again, from the start, on a thread of Core's own with the stack the bounds
  need (`internal.Deep`; the Sutra declarations in force carried over), so the answer is the bound's own refusal, the same text and
  place on every thread; only past that thread's stack is it the walk's refusal at the place reached. The JavaScript bundles replace
  `Deep` (an engine has no second thread): an exhausted stack (`RangeError`, `InternalError`) is the refusal at once. `ElLimitsTest`
  runs the deep case on 64, 128 and 256 KB stacks at levels 1.0 and 1.2. Drishti can drop its known difference
  `el/limits#call-chain-past-the-depth`.

- **Elements 3.2.0 vendored** (drishti-elements commit 787f97d, label `3.2.0`): `js/vendor/drishti-elements/3.2.0/` replaces the `3.2.0-dev+a40ca7e` folder (SHA-384 manifest; `ELEMENTS_VERSION`, the server pom, the Python assets, Studio and the docs name it); the pack's `data/formats.yaml` and `world-regions.yaml` are the bundled ones.

- **`rachana upgrade` reads and writes a fragment's level as a Sutra's** (Gate 2 review 10.5; SPEC 2.1 rule 4). A fragment's own
  `rachana:` key is its level (`1` / `1.0` is 1.0, `1.N` is 1.N); a fragment without the key is 1.0 and gains `rachana: <to>` as its
  first key. The tool upgrades a level-1.0 fragment and writes the new level into its key; a file already at the target level is left
  untouched (exit 0). `--from` is gone (`Upgrade.upgrade(file, text, to, table)`). Before, a fragment's key was never read or written:
  a second run refused a fragment the first had rewritten (exit 1), and a third rewrote a valid 1.2 `sum(range(1, 4))` to
  `sum(span(1, 4))` (exit 0). The three runs are regression tests (`UpgradeTest`), with fragments at 1.0, at 1.2 and undeclared. The
  corpus proof is rerun: the 42 fragments now end at `rachana: 1.2` (520 files changed, 520 declarations); everything else in the
  report is identical.

- **The expression language's aggregates follow the host's on decimals** (lead decision L-3; SPEC 4.16 rule 7, PROTOCOL 3.1;
  conformance/1/VERIFIED.md). From level 1.1 `avg` over integers and decimals is the exact sum divided as `/` divides (decimal128, 34
  digits half to even, no trailing zeros: `avg([1, 2, 2])` → `1.666666666666666666666666666666667`), the digits a host gives for a
  decimal column; `min(list)` and `max(list)` give the exact element. A double among the elements keeps the double aggregate; `median`,
  `percentile` and the statistics stay real-number aggregates (as the host's `median` and `percentile`); `sum` of nothing was already
  `0`. Level 1.0 unchanged. 12 cases added (`el/numbers-exact`), the same bytes on the JVM, both JS bundles and the Python V8 engine.

- **The spec-gap code fixes CF-1 to CF-5 and the host aggregates decided** (conformance/1/VERIFIED.md, the third pass). A `table`
  entry whose table the host does not have is a failed entry: each panel that reads it is `error: "RCH-2070 the host has no table
  '<t>' (data '<e>')"` with `empty: true`, never read as no rows (`LiveScreen.missing`, called by `TableClient.load` and the JS `Screen` on `rdp.table.unknown`; the JS bundles' screen
  operation `missing`; a view built without a host is unchanged); the case
  `sutra/data#missing-table-reads-as-no-rows` is replaced by `#a-missing-table-fails-its-panels`. Checked mode joins the types of a
  value chosen among several in any order (SPEC 4.14 rule 1: `?:`, `??`, `switch`, `if`, `coalesce`, `least`, `greatest`; `switch`,
  `if` and `coalesce` values that do not fit are `RCH-9127`) and accepts a timestamp text ending in `Z` or `±hh:mm`; these change
  checked mode at level 1.0 in corners no case pinned before (listed in VERIFIED.md). The Python host's decimal `sum` has the digits of
  the values it adds and `min`/`max` give the cell as held (PROTOCOL 3.1). A table paged from its source no longer lists `group` in
  `can`. **Decided** (PROTOCOL 3.1, 6.3): `sum` over no value is `0` (`"0"` for a decimal) on every runtime (the Python host gave
  `null`); `avg` of a decimal column is the exact sum divided to 34 digits half to even, trailing zeros dropped, the same digits
  everywhere (the JVM host gave 16 digits, the Python host rounded to the column's scale). 16 cases added; the 12 cases of
  `el/aggregates-host-values` verified on an independent review against SPEC 5.1; no case of the suite is unverified.

- **A Sutra declares its language level in its `rachana:` key** (owner, 2026-11-21; SPEC 2.1 rule 4): `rachana: 1` (or `1.0`) is level
  1.0, `rachana: 1.2` is 1.2. A host reads each Sutra at the level it declares, at most its own (`Grammar.declaredAt`,
  `Declarations.atLevel`, `SutraParser.declaredLevel`, `Sutra.level()`): a host of 1.2 reads a `rachana: 1` Sutra exactly as a host of
  1.0. A level above the host's is `RCH-2008`, an unknown minor `RCH-2009` naming the host's newest. The key is the one place: `--level`
  is gone from `lint`, `build` and `preview` (Node and Python), `<rachana-view level>` is gone, the server refuses `project.level`;
  `rachana new` writes the newest level. Level-1.1 and 1.2 conformance cases, the libraries' and the examples' Sutras declare their
  level. One switch (`Grammar.MAJOR_ONLY`) retires levels 1.0 and 1.1 later. Suites `problem/level-declaration`, `sutra/level-declaration`.
- **`rachana upgrade`** (`java/rachana-tools` `Upgrade`, `UpgradeRule`, `UpgradeCommand`; Node `rachana upgrade`, `python -m
  drishti_rachana upgrade` and `java ... Main upgrade` run it): a level-1.0 Sutra or fragment rewritten for a later level with the same
  meaning: `range(list, field)` becomes `span`, a named argument takes the catalogue's name, the file declares `rachana: 1.2`; exact
  arithmetic, number-like text of Java's grammar, `standardize`, texts beyond U+FFFF and run-time regular expressions are flagged; a
  bare `lambda` blocks the file. Only rewritten words change (comments, layout, quoting kept; checked by reading the file again);
  idempotent; dry run by default, `--diff`, `--write`, `--report`, `--rules`. The rule list is complete against the documents
  (`UpgradeRulesTest`: 373 differences); 14 verified cases (`compat/upgrade/cases.yaml`, each bound at both levels on one host).
  **Proof** (`UpgradeCorpusTest`, report `compat/upgrade/drishti-compat-corpus-2.9.11.i7a.report.json`): the 478 Sutras and 42
  fragments of the Drishti corpus upgraded to 1.2 compile to the recorded documents and bind to the recorded ViewModels byte for byte
  (stamp aside); 0 refused, 0 blocked; 18 review and 6 info flags, none of which changed a recorded view.
- **Ready for a host's move onto Core (G4 rehearsal, pass 2)**: aggregates over a host's nodes give the figure (the rehearsal's P4: the
  0 came from the host test's own oracle, which read only its node type) and are never a silent 0: a value Core cannot read is
  `RCH-2102` at every level, a first argument that is not a list from level 1.1 (level 1.0 as recorded); a host scalar without
  `value()` is read through its accessors. `NodeFactory` (`Node.nodes()`): lists and records an expression builds come out in the
  host's node type. `Rachana.formats()` is live (`Formats.live`, `reload`). `Printer.print(e, level)`: 1.0 writes `&&`, `where = `
  (unchanged); 1.1 and later Python's `and`, `or`, `not`, `a if c else b`, `where=`. A Sutra's record components are its JSON
  (`domain`, `match` in their places; `extensions` lists only profile data). `Rachana.at(level, options, profiles...)`. A profile
  function (or grouping) with a Core name is refused with the reason. Conformance: `el/aggregates-host-values`, the host-node fixture
  (`JvmRuntime --host-nodes`, `HostNodeConformanceTest`).
- **The grid's edit UI for live tables (LIVE_TABLES 8.1)**: the vendored Elements pack is re-packed with the grid's live-mode edit (the table's
  `write` columns and rules, cells and beside modes, one write per row with a ULID, a pending mark until the patch, 409/422/403/405/404 shown, the
  held-changes tray decided in cells, the paused banner and "N new"); `liveTables(client)` answers `schema()` beside `page`, `follow` and `write`;
  `LiveReferenceServer` takes `--static <dir>` (a page and its table on one origin); the runner `runners/live_edit_browser.py` (in the browser lane)
  paints an editable live table and edits a cell against the reference host.

- **Live tables, the screen and four eyes (L9, L10 file writers; experimental)**: the live panel takes `edit: none | cells | beside`
  (language 1.2; contract 1.2 `LiveRef.edit`); core library fragments `core/live-table@1` and `core/held-changes@1`;
  `LiveTables.screen(name)` gives the Sutra a declaration needs. The approvers' tray: `Authoriser.approves`/`mayDecide`,
  `ChangeSink.holds`; an approver's `<name>.changes` lists others' held changes in scope and decides one by writing `state`
  (`released`/`rejected`); suite `protocol/approve` (10, unverified). `rachana-server`: file-table writers (CSV, JSON, JSON lines:
  atomic replace, visible journal, each change id applied once), `edits.hold` and `access.tables.<name>.approve`.

- **G2 golden fixes**: a problem inside a fragment file carries `file` and `path` (SPEC 6.1); one program is named `rachana` (the Node
  CLI; Python runs as `python -m drishti_rachana`, no console script); a size guard on both bundles (`tools/js/bundle-size-guard.json`,
  Brotli 11, measured + 5%, changed deliberately with a reason); the vendored Elements pack says the version of its folder; the
  default-level rule stated (SPEC 7.2) (the project-level `level:` of `rachana.yaml` it added is superseded the same day: the Sutra's `rachana:` key declares the level); level 1.0's
  UTF-16 text order stated (SPEC 4.7, 4.13); `FROZEN.sha384` lists every case file.

- **Live tables, the edit path (L7, L8 client, L10 writes; experimental)**: writes are Data Protocol v1 additions under `can: write`
  (`POST {base}/tables/{name}/write`, bridge `write`): a change `{id, op, key, basedOn, set, from?, reason?}` is answered `{change,
  state: applied | queued | held | refused, message, version?}`; refusals `405 rdp.write.unsupported`, `403 rdp.write.forbidden`
  (audited), `404` for a row outside the reader's scope, `409 rdp.write.conflict` with `current {version, by, at}`, `422
  rdp.write.invalid` with `fields [{column, rule, message}]` from the declaration's form rules (Core's checker). The host's
  `ChangeSink` takes checked changes (Drishti binds its write-back, LT-8); `Outbox` + `FileOutboxStore` give exactly-once for hosts
  without one; `held` and `release`/`reject` are the host's decisions; the tray `<name>.changes` lists the caller's pending changes.
  `TableClient.write`, `DataClient.write`, the `<rachana-view>` edit hook. `rachana-server`: the CSRF token on writes (beside its Host and Origin checks),
  `access.tables.<name>.edit`, `edits:`, `tables.<name>.write` (JDBC, change id journal table). Suite `protocol/write` (20, unverified).

- **Fragment column rename knows the scope of `@`** (decision L-21, bug fix): in the `emits` payloads and the `on:` effects of a
  `pivot` or `surface` panel, `@` is the clicked cell `{row, path, column, value}` or point `{x, y, z}`, so its fields are never
  renamed (before, a fragment's local column named `row`, `column`, `value`, `x`, `y` or `z` mapped by the caller renamed the payload
  field, a silent wrong read); a local column read there is `RCH-2121`. `FragmentColumns.markRow`. Cases `fire/fragment-marks`,
  `problem/fragment-marks`.
- **The conformance runner binds pivots**: `CasePivots`, a small pivot engine (sum, count, avg, min, max with subtotals and totals) in
  the runner every runtime shares (JVM, both bundles, Python on V8), handed to `LiveScreen.pivots`; pivot-cell clicks run as `fire`
  cases (`fire/pivot-cells`), not only in JUnit.
- **Elements pack re-vendored `3.2.0-dev+2f21158`** (Elements g2/integration with g3/one-escape): one `escapeHtml` in drishti-core (& < > " ') replaces six hand-written copies, one of which left out the double quote; references moved.
- **Elements pack re-vendored `3.2.0-dev+b466b87`** (Elements g2/integration 6972989 with g3/surface-click): the surface heatmap's tooltip no longer asks for ECharts' arrow, whose inline
  style a strict CSP refused (found by Elements' new Chromium test that clicks a surface point, heatmap and 3D); references moved.
- **Elements pack 3.2.0-dev+6972989** vendored (the painter's `requires` fails closed: a button naming a permission is enabled only when the host's `allowed` answers `true`; G2 gate F10, O8); the server refuses `auth: users` on a non-loopback bind unless `server.behind-tls-proxy: true` (F17); a test run leaves no temporary folder (`tools/gate/tmp_leaks.py`, F16).
- **G2 gate fixes (B)**: `./mvnw verify` runs what G2 built (`tools/gate/verify_lanes.py`, four executions of `rachana-guards`, nothing skipped):
  conformance at every language level on the JVM and on the Node bundle with identical bytes, the protocol cases on the JVM reference, the
  Python host and the live server, the Python SDK tests (the case reader takes the `fire` and `live` kinds), and a Chromium lane
  (`<rachana-view>` live, forms, state, a built site, the Studio); `-DskipTests` leaves them out, `rachana-guards` honours it. The two
  `arrow` expectations of the live declaration cases (F5). The static-files host evaluates through the runtime bundle's `query` (Core's
  `RowQuery`), with no filter evaluator of its own (F6). The server answers only its own `Host` names (bind address, `localhost`,
  `server.origins`) in every auth mode, and a link in `static/` cannot leave it (F8). `levels.py` refuses a deleted recorded case that
  is not a listed withdrawal (F9). One default language level, `Grammar.DEFAULT_LEVEL`, handed out by the bundles' `levels()` (F12;
  guard `DefaultLevelGuardTest`). One Elements pin (`ElementsPinGuardTest`). The reference server serves a path with a `+`.
- **finance library on the new formats and events**: rates default to `pct4` (curve-table, curve-overview, term-structure,
  curve-compare, fixing-ladder, leg-table), changes and spreads to `bp1` (fixing-ladder; curve-compare's new `spread-fmt`), discount
  factors to `df4`, prices to `price4` (depth-ladder, fx-scenario-chart, trade-ticket, fills-summary); the two trees take `fmt`
  (risk-hierarchy-tree keeps its share used in `pct0` through a column); correlation-matrix, scenario-matrix, sensitivity-heatmap and
  vol-surface raise `cell` on a click (their catalogue events). Goldens rewritten (22), gate green, gallery pages paint. Elements
  pack `3.2.0-dev+6b4a3b2` (pivot cells and surface points as marks).
- **Events on pivot cells and surface points** (level 1.2, contract 1.2 appended): `pivot` and `surface` fire `point-click`. A pivot
  cell with a figure is a mark, `@` the cell `{row, path?, column, value}`; a surface point is `{x, y, z}`; `#index` the place row by
  row. `Cell.ev`, `set`, `on` (a pivot's cells) and `Surface.ev`, `set`, `on` (lists beside `z`); `ev` only on a panel that emits on
  point-click. A click fires the panel's event with the payload read over the rebound mark (`ScreenWire`), `Fire` finds the mark by its
  place, the painter draws the cells and points as clickable marks. Cases `fire/surface-points`, `PointCellsTest` (a host's pivot engine).
- **Gate 2 fixes A (compiler and engine)**:
  - **F4 / O7, the `check` and `grammar` kinds run**: the 49 frozen cases no runtime answered are answered on the JVM, both JavaScript
    bundles (facade `checked`, `grammar`; the tools bundle's harness) and Python on V8. Corrected cases that had never run: checked
    mode reports every problem (`el/check#check-mtm-n`, `#check-status-in-1-2`: two each); `expected` of SPEC 6.1 is deferred
    (`el/examples/check#unknown-name-did-you-mean`). `grammar/reserved`: the seven refusals level 1.1 reads (`|>`, `??`, spread, `{}`,
    comments, digit separators, `??` in a template part) carry `until: "1.0"`, each with a level 1.1 twin that is accepted
    (`pipe-refused` was wrong at 1.1: it passed only because `f` is no function).
  - **F7 / O4, problems carry `path`, a full `range` and severity** (SPEC 6.1): `SutraProblem` is `(code, severity, message, location,
    path, range)` (the three-argument constructor stays); the parser places every problem of the file it read (`parse.ProblemPlaces`:
    the node's JSON Pointer and start and end with line, column and UTF-16 offset), live-table declarations too; advisories are
    `warning`. Conformance answers carry them from level 1.1 (level 1.0 keeps its recorded shape, so its replay is identical). From
    level 1.1 a duplicate panel id is reported at the id (`/panels/<n>/id`). `doc`, `fix` on compile problems and `expected` are
    deferred to a later minor (SPEC 6.1 says so). `path` restored in `problem/examples/problem` (`-l11`, `profile-key-without-the-profile`).
  - **O6, `-x ^ y` refused at level 1.1** (`RCH-2101`, the message names `-(x ^ n)` and `(-x) ^ n`); `-x ** n` keeps Python's rule and
    the checked-mode hint `RCH-2091`; level 1.0 has no infix `^`. Cases `el/sign-power-1-1`; DECISIONS EL1-2 amended.
  - **O5, `range` rename**: complete since lane B (`span` at 1.1); the SPEC's list of pending pivot names says so.
  - **F11 / O9, CG5 over all seven modules, removals logged, stability marked**: `ApiSurfaceTest` reads rachana-api, -core, -tools,
    -data, -live, -server and -cli (Arrow's jars from rachana-data's `runtime-classpath.txt`); each baseline line is `[stable]` (the
    entry surface of gate 2 section 4) or `[experimental]`. The write flag refuses to drop a line (or demote a stable one) unless
    `java/api-removals.txt` logs it with a date and a reason; a released `java/api-surface-<minor>.txt` (copied at the tag) is checked on
    every run and never written. README, the Python SDK and the JavaScript package say what is experimental.

- **Tree formats, promoted formats, hyphenated column names** (level 1.2): a `tree` takes `fmt`, the format of every measure whose
  column names none (a column's own `fmt` still wins; `fmt` at 1.1 is `RCH-2008`). Core bundles `pct4`, `bp1`, `df4` and `price4`
  from level 1.2: reserved Drishti names promoted in `compat/promotions.yaml` with Drishti's definitions unchanged
  (`ReservedNamesTest` prints probe values with both tables; below 1.2 Core alone does not know them). The format table is
  level-gated (`Formats.atLevel`, `since` per entry; a pack's or site's name holds at every level), in the JVM and both bundles; the
  Elements pack now carries the table (`3.2.0-dev+2b87fcd`, `pack --data`; `drishti.elements.version` names the pack folder and
  `2.4.0/` is gone). A `{ from, columns }` mapping takes a caller column such as `mtm-usd`: `@.amount` and a `bind` read
  `@['mtm-usd']`, a fragment's own `@['bid-size']` is renamed too; such a name in a field-name option is `RCH-2121`, never a minus.
  Cases: `format/promoted`, `sutra/binder/tree-formats`, `problem/tree-format-level`, `sutra/fragments-hyphens`,
  `problem/fragments-hyphens`.
- **The corpus's bind proof binds real data** (gate finding F2, owner decision O2): the recorder (`tools/regime/corpus_binds.py`,
  `CorpusBind.java`) now makes its synthetic data from each Sutra as the reference parsed it (fragments and blocks expanded: rows for
  timelines, charts' named fields, field-lists, histograms, graphs) and gives the reference a **recording source router** (one source
  plugin serving every kind: linked documents, wired `source:`s, map lookups, control lookups), the record's links and the host's
  pivot engine; every answer is a host call in `binds/<file>.json` (`source.fetch`, `source.search`, `source.freshness`,
  `pivot.cells`, `pivot.key`). Core's replay answers its `TableProvider` and `PivotEngine` from the same recording
  (`CoreBinds.tables`, `CoreBinds.pivots`; the links panel replays its items). Before: 463 of 478 bound, 454 compared, 24 listed,
  65% of data panels empty (1,312 of 1,447 tables, 788 of 863 line charts, every timeline and links panel). Now: **478 of 478
  bind on the reference and are identical on Core, none listed**; 3 of 5,569 data panels empty (0.1%: panels waiting for a
  selection), 6 of 400 links panels empty (the record names no entity), every panel kind filled somewhere.
  `corpus_binds.py --report` prints the count by kind.
- **Corpus binds no longer flaky**: `CustomerCorpusTest.recordedBindsReplay…` flipped between "differs" and "listed but identical now"
  because both the reference (i7a) and Core wrote some objects from `Map.of`, whose key order is drawn afresh in every JVM run. Core now
  writes a form's `rules`, `steps` and a field's `options` (and a problem's `at`, a grouped query's columns) in declaration order, and a
  guard (`ScreenWireOrderTest`) refuses a multi-key `Map.of` in the ViewModel writers. The replay compares the objects the reference
  scrambled (a wire's `emits`/`children`, a form's `rules`/`steps`/`options`) in sorted key order (`CoreBinds.unscrambled`), so the nine
  Sutras listed only for key order are now compared, not listed; 20 runs in a row identical.
- **Painter: forms, actions, control changes**: the vendored Elements pack re-packed from drishti-elements d1db672 (folder `3.2.0-dev+d1db672`): the
  `form` panel (drishti-inputs' Form), panel `actions:` buttons and a control's `on.change`. `<rachana-view>` answers the painter's `check` hook with the
  runtime's own `fire` (`Screen.check`: a form's rules run in the bundle, never in the page) and sends a control's change through `Screen.controls`;
  `runners/form_browser.py` (Chromium): a submit that breaks a rule shows the message and sets no state, one that passes sets state and hands the order to
  the host, an action button fires. **The Node suite cannot skip quietly any more**: `rachana-js` is a module of every reactor build (before `rachana-guards`;
  the `js` profile stays, empty) and copies the bundles to `js/packages/rachana/dist`; `tools/js/node_tests.mjs` fails when the bundles are missing or any test
  was skipped (`-Drachana.node.skip=true` still leaves the run out).

- **Node tests in the build**: the Node suite (`js/packages/*/test`, 33 tests) now runs in the Maven reactor: `rachana-guards` runs
  `node tools/js/node_tests.mjs js/packages/*/test` in its `test` phase (exec-maven-plugin; `-Dnode=<path>` names Node, `-Drachana.node.skip=true`
  leaves it out), so `./mvnw verify` fails when they do. Fixed: the CLI tests named an old Elements pack folder (they use `ELEMENTS_VERSION`
  now), the Studio test did not count the bundled `finance` library, and the `liveTables` follow answer has `ready` (resolves when the host
  opened the subscription): a change made before that is a gap for a window (PROTOCOL 16), which made the windowed follow test flaky.

- **IDE launchers**: IntelliJ Java programs (`Rachana CLI (lib)`, `Rachana reference server`, `Rachana server serve|check (server-demo)`, `Rachana server hash-password`), Maven launchers for the JavaScript side (`js/pom.xml`, exec-maven-plugin: runtime bundle, Node tests, Studio, dev server; no bash, so IntelliJ Community on Windows runs them), PyCharm configurations (`python/run-configs/`) and `drishti-rachana.code-workspace` for VS Code; the server example `examples/server-demo` (CSV and JSON tables, a users file with the development-only user `dev`); [java/README, Build and run in the IDE](java/README.md#build-and-run-in-the-ide).

- **Kinds batch** (level 1.2, contract 1.2 appended; SPEC 2.3, VIEWMODEL; API additions only):
  - **the `live` panel kind**: a grid over a live host table read a window at a time (`rows: $.<table entry>`, `window`, `top`,
    `sort`, `group`, `bars`); the dataset carries its fields and `live` (`table`, `window`, `top`, the conditions as one filter tree),
    never rows; the plan reads such a table one window at a time; `<rachana-view>` hands the painter `options.tables` (`liveTables`:
    one page, a windowed follow in seq order, the window moved, a gap). Cases `sutra/binder/live`, `problem/live`, `plan/live`.
  - **cell bars**: `bars` on `grid` (level-gated: `RCH-2008` below 1.2, `PanelKind.since(option)`) and `live` (`GridColumn.bar`).
  - **several series on a `line`**: `layers` (fields of wide rows, each with its `mark` line, bar, area or point, `tone` and `axis`) and
    `by` (one series per value of a field of long rows, missing points null, `Series.ev` per series on a panel that emits on
    point-click). Cases `sutra/binder/series`, `problem/series`, `problem/levels#line-layers-need-level-1-2`.
  - **`treemap`** (cells sized by a figure, nested by `group`, toned by the sign of `color`; `point-click` cells with `ev` and `set`) and
    **`bullet`** (one figure on a band against a `limit` or between `lower` and `upper`, warning zones within `warnAt`). Case
    `sutra/binder/treemap-bullet`; problems in `problem/series`. `control.Fire` reads a treemap's `cells`.
  - **`finance` library: seven more fragments** the batch unblocks, each with a minimal and a full example, a golden ViewModel and a
    gallery page (`rachana lib gate finance` green): `live-blotter` (a live panel: the table read a window at a time, new rows on top),
    `depth-ladder` (a grid with cell bars and the touch), `curve-compare` (curves split by name, the spreads to a base), `backtest-chart`
    (P&L bars against the VaR on the loss side, exceptions marked), `performance-chart` (rebased portfolio and benchmark, the drawdown),
    `concentration-treemap`, `limit-band` (a two-sided bullet). `order-ticket` and `what-if-shocks` are lane A8's (forms and effects).
  - The vendored Elements pack is re-packed from drishti-elements f8b8619 (folder `3.2.0-dev+f8b8619`, replacing `3.2.0-dev+824d83b`):
    the live kind through `options.tables`, cell bars, series marks with a right axis and a legend, treemap and bullet panels, the
    `point` event with a mark's row.

- **Server, second step**: live tables answer Arrow pages (`can` gains `arrow`; the one `ArrowRows` of rachana-data); `*.live.yaml` declarations in the project
  folder (or its `live/` folder) are served, each `snapshot` naming a configured table (a declaration that does not is listed with the pending tables);
  a JDBC table pushes the table's condition into its query (`FilterSql`: bound values only, column names from the table's own columns, anything that is
  not exactly the same meaning left to the engine, which filters again). The frozen case `protocol/examples/bridge#bridge-rows-request-answered-once` is
  withdrawn (it sorted a table that does not declare `sort`; `protocol/host#bridge-rows-of-a-sortable-table` is the corrected case), so `protocol_check`
  passes in every mode. The ViewModel schema's `x-contract` is the highest minor it defines (now `1.2`; a document's own `contract` stays the smallest
  that describes it), checked by `ContractAppendOnlyTest`.

- **Elements pack re-packed from drishti-elements 824d83b** (folder `3.2.0-dev+824d83b`, SHA-384 manifest): the hbar donut fires `bar-click` like the bar form,
  and the panel charts' tooltips are DOM elements, so no chart needs `'unsafe-inline'` for styles; `runners/state_browser.py` still passes.
- **The painter's state and effects in `<rachana-view>`** (Elements 3.2.0-dev+824d83b, contract 1.2): a click on a mark that writes state sends the state
  back (`Screen.setState`, the bundle's `plan` and `view` operations now take `state`), the view is built again and the painter draws only the panels
  the changed states' `reads` name; `notify` and `host` effects go to the page's `host` property of `<rachana-view>` (`{notify, run}`), never run by
  Elements. The vendored pack is re-packed from drishti-elements 282ee8a (folder `3.2.0-dev+824d83b`, SHA-384 manifest); `runners/state_browser.py` clicks
  a bar in Chromium and checks the dependent panels.
- **The standalone server, step 1** (`java/rachana-server`; COMPILER_AND_RUNTIMES 10, MODES 4): one JVM process (the JDK's HTTP
  server on virtual threads, no framework) serving a project folder: its Sutras as pages (`/v/<sutra>`, `<rachana-view>` live over the
  Data Protocol; checked at load and on change, `/problems`), the libraries of `rachana_libs/`, `libraries:` and the jar, the page assets
  from the jar (the element, the runtime, the vendored Elements pack). Tables come from files (CSV, JSON, JSON lines, Arrow), a JDBC
  query (one `select`, `:name` parameters bound through a prepared statement, a read-only connection rolled back after each read, the
  operator's driver jars) or a REST JSON address (`path`, secret headers from the environment), and are kept live by `rachana-live`
  (a polling diff per `refresh`) behind a fail-closed `Authoriser` (roles per table and per Sutra, masked columns, a refused table answered
  as unknown). Sign-in by a users file (PBKDF2-SHA-256 salted hashes, `hash-password`) or a trusted reverse proxy's header; sessions
  (HttpOnly, SameSite=Lax), CSRF tokens on sign-in and sign-out and an origin check on every `POST`, a sign-in throttle, a strict
  Content-Security-Policy, loopback by default (`auth.mode: none` only there). One checked configuration file
  (`rachana-server.example.yaml` shows every key): every problem at once, explicit paths only (absolute, `${config}`, `${project}`), no secret
  in the file or the logs (structured JSON lines). `java -jar rachana-server-<version>-all.jar serve|check|hash-password`, and
  `rachana serve` in the Node CLI. Tests over HTTP and in Chromium (sign in, the view paints, a changed file arrives live).
- **One HTTP binding of the Data Protocol on the JVM**: `ProtocolHttp` (rows as JSON, Arrow or NDJSON, the minimal SSE stream, windowed
  streams) taken out of `ReferenceServer`, which serves through it as the standalone server does.
- Guards: nothing depends on `rachana-server`, which depends on `rachana-live` alone; Core requires no HTTP server, HTTP client or JDBC;
  the bundled libraries and the Elements pack are the repository's. The dependency allow-list admits a JDBC driver (H2) in the server's
  tests only.

### Also in 0.12.0: the JavaScript data client and the last conformance cases

- **The last unverified conformance cases closed (the spec-gap pass)**: 24 decisions (`SG-1` to `SG-24`, `conformance/1/VERIFIED.md`)
  written into the specification: SPEC 2.2 and 2.4 (`data` is a key of 1.1, a data name is a field name, `as: record` is the first
  row, a table the host does not have fails its panels), 4.2 and 4.16 (a decimal cell prints the digits the host sent), 4.10 (real-number
  results and the tolerance), 4.14 "Checked mode in detail" (the join of types, the 36 functions typed, `in`, literal parameters);
  PROTOCOL 3.1 (the text of a decimal and of its aggregates), 4 and 6.2 (a capability not declared is refused), 7 (what the runtime
  writes), 8.4 (a conflated `remove` stays), 10.1 (the `fields` of `rdp.write.invalid`), 15 (the adapter's clock, source, writer, audit
  events), 16 (a live table's `can`, a table paged from its source, a repeated change id answers the change as it stands, the tray,
  four eyes); FORMAT 5.2, 5.9 (the frames of a step), 5.10 (the plan document); VIEWMODEL (frame header). 51 cases flipped to
  verified (three `el/determinism` cases first given a tolerance in place of their text); one left (`sutra/data#missing-table-reads-as-no-rows`),
  with five code fixes listed for a builder lane (`CF-1` to `CF-5`). `FROZEN.sha384` regenerated (pre-release).
- **F13, the binder comparison over the customer corpus** (lane A10): `compat/customers/drishti/2.9.11.i7a/binds/` holds, per shipped Sutra (478), a recording (`<file>.json`: a synthetic record made from the Sutra's own paths, the business date, and the answers of the host's own panel binders, `provenance` and `links`) and the i7a reference binder's ViewModel (`<file>.view.json`) or why it could not bind (`<file>.error.txt`); written by `tools/regime/corpus_binds.py` with `CorpusBind.java` over Drishti's engine jars at `v2.9.11.i_7a` (a scratch clone, read only). `CustomerCorpusTest` replays every recording through a `RecordedHost` into Core's binder (`CoreBinds`) and compares byte for byte: 445 identical; 33 listed in `tools/split/known-differences.txt` with their reasons (the reference's `Map.of` key order, its null source router, the host's pivot engine); no Core bug found. VERSION.json `binds`, manifest rewritten.
- **A control's `change` trigger and a Screen test harness** (I1, level 1.2, lane A10): `on: { change: [effects] }` on a control, the one effect model (the effects of a panel's list, evaluated over the screen; `event` the new value read whole; `event.<name>`, `set: <control>` and any other trigger refused, `RCH-2012`/`RCH-2023`; state names checked, `RCH-2020`); carried as `ControlView.on` (contract 1.2 appended; the stamp follows); `ScreenWire.change` runs them for a host; `Fire.change` and the conformance step `{ control, trigger: change, value }` (FORMAT 5.15, case schema); `Binder.controlOn`, `Fire.runEvent`; `ViewBuilder.screen(Request)`, the screen `build` binds, so `ScreenWire`'s paths have JUnit coverage of their own (`ScreenHarness`, `ScreenWireTest`: submit, cancel, change, row-click events, children, downstream). Cases fire/change, problem/control-change; SPEC 2.8 item 7, VIEWMODEL. API additions only.
- **Form fragments** (lane A9): `core/entry-form` and `core/stepped-form` (fields as `list<record>` placed whole, rules, submit/cancel events carrying `values`), `finance/order-ticket` (side, quantity, type, limit price, time in force; checks before send; `submit {order}`) and `finance/what-if-shocks` (shocks as a form beside the caller's mapped sensitivities; `change {shocks}`; the estimate is the host's); examples, goldens, gallery pages; differences from the catalogue in `libraries/README.md`. A use's `on:` now takes any built effect (`toggle`, `clear`, `notify`, `host`, with `when`), its `event.<name>` reads put in as the payload's expression; a form panel emits on `submit`/`cancel` with payload `event` (the sent values); a fragment's `actions:` never name a host action (`RCH-2117`). The gallery reads examples with YAML 1.2 booleans (`on:` stays a key).
- **The standalone form panel and panel buttons** (I1, SUTRA_EXPANSION 3.6, level 1.2, lane A9): `kind: form` (its `form:` the panel itself, `initial:` starting values over state and controls, `submitLabel`, `cancelLabel`); `on: { submit, cancel }` whose effects run only after the form's own checks pass and read the sent values as `event.<field>` (`EffectView.event`, `withEvent`); `ScreenWire.submit` (checks, then runs the effects; `Submitted`); `actions:` buttons on any panel (`{id?, label, tone?, confirm?, requires?, do}`, `PanelView.actions`, `ActionView`); `Fire` presses buttons (`action`) and sends forms (`values`, refusals `RCH-5003`); contract 1.2 appended (`FormPanel`, `ActionView`); cases fire/forms, fire/actions, problem/actions-forms; SPEC 2.8 items 5 and 6, VIEWMODEL, FORMAT 5.15.
- **Language files generated from Rachana's own tables** (lane A9): `rachana-tools` `LangFiles <level> <out dir>` writes `rachana.lang.json` and `sutra.schema.json` of a level from the parsers' key sets (`parse.KeyTables`), `PanelKind`, `ControlKind`, `Functions` + `functions.yaml`, `Formats`, `Tones`, `RachanaSchema` at the level, and the new `spec/1/language-tables.yaml` (problem codes with `since` and `raisedBy`, the Drishti profile's functions, the released wording); a name of a later level is left out of an earlier level's files. Level 1.0 reproduces `compat/levels/1.0` byte for byte (`LangFilesTest`, which also fails on a problem code the sources raise that the table lacks). `tools/regime/levels.py write` writes a level's two files this way (and copies them to `spec/1`); `tools/conformance/spec_files.py` checks `spec/1` against the newest level; `LangDump.java` and the reference jars are no longer needed. `spec/1` still holds level 1.0 (levels 1.1 and 1.2 are written at release).
- **The four old unverified `examples` cases settled**: `problems-in-position-order-l11` (code: from level 1.1 a panel refused for its kind still holds its id, so the duplicate is reported, SPEC 6.1; verified, expectation without `path`), `profile-key-without-the-profile` (code and case: from level 1.1 a Core instance answers `match`/`domain` with `RCH-2060`, SPEC 2.2; the case runs with `given: { profiles: [] }`, `since: "1.1"`), and `edit/examples/edit` (both cases withdrawn: placeholder operations, pinned by `edit/ops`). Level 1.0 replay unchanged; the three listed in `compat/levels/moved-cases.yaml`.
- **Trees and drill tables write state** (I1, level 1.2, lane A8): every node of a table with `children:` or `levels:` carries its row-click `set` / `on`, `@` the node at its level; a fire counts the rows depth first. Cases `fire/trees`.
- **The general effect list** (I1, level 1.2, lane A8): beside `set`, the effects `toggle: <boolean state>`, `clear: <state>` (its default stands), `notify: <template>` (`tone:`) and `host: <action>` (`with:`; the host's own action, handed over and never run by Rachana; a typed fragment naming one is `RCH-2117`), and `when:` on any effect (false leaves it out for that mark); a list with more than plain state writes is carried as the mark's `on` (contract 1.2 appended: `on` on `Row`, `Bar`, `Point`, `Step`, `Event`, `Candle`, `Metric`, `Gauge`, `Fields`, `Chart.on`; `EffectView`); `Fire` runs set/toggle/clear and hands notify/host over; `LiveScreen.state` with null forgets a value. Cases `fire/effects`, `problem/state#the-general-effects-checked`, `problem/fragments-state#a-fragment-never-calls-the-host`. Not yet: panel `actions:` (buttons), `go`/`fire`/`refresh`/`export`/`copy`, control `change`.
- **`finance` library 1.0.0** (`libraries/finance/`): 48 typed fragments in seven categories (market data 11, trading 9, P&L 4, market risk 10, limits 2, counterparty and collateral 9, funds 3), each with a minimal and a full example that map caller columns (`from:` / `columns:`), a golden ViewModel, a generated README and a gallery page; `rachana lib gate finance` and `LibrariesCheckTest` pass. Synthetic data only. Not built, waiting for compiler features: `curve-compare`, `backtest-chart`, `performance-chart` (multi-series chart grammar, marks), `concentration-treemap`, `limit-band` (treemap and bullet kinds), `live-blotter`, `depth-ladder` (live windowed table, cell bars), `order-ticket`, `what-if-shocks` (state and effects). Events are declared where the panel can raise them (table and bar clicks, and `point-click` on lines, areas, candles, waterfalls and timelines); pivot cells and surface points have none yet. Column names use underscores (`pay_date`), formats are Core's. `vol-surface` takes one row per expiry and named strike columns (the surface kind has fixed columns). The gallery now accepts category ids with hyphens.
- **Vendored Elements pack with the grid, graph and tree bundles**: `js/vendor/drishti-elements/3.2.0-dev+475232e/` is re-packed from the same commit with `--libs core,views,events,chart,grid,graph,tree` (SHA-384 manifest kept), so core's `network-graph`, `tree-table` and tables no longer request files the pack lacks; the library gallery paint test no longer tolerates any failed request.
- **`point-click` writes state** (I1, level 1.2, lane A8): `on: { point-click: [ { set: { state, to } } ] }` on `line`, `area`, `scatter`, `waterfall`, `timeline`, `candlestick` (`@` the mark's row, `#index` its place before `where`) and `metric`, `gauge`, `kv`, `status` (one mark, the panel's context); contract 1.2 appended: `set` on `Point`, `Step`, `Event`, `Candle`, `Metric`, `Gauge`, `Fields`, `Chart.set` beside `x`; cases `fire/points`, `problem/state#point-click-only-on-its-marks`; SPEC 2.8, VIEWMODEL.
- **Conformance kind `fire`** (FORMAT 5.15, lane A8): a case fires triggers on marks as a painter does (`steps: [{panel, trigger, mark?, values?}]`) and checks per step the screen's `state`, the `effects` run, the refusals (`problems`, `RCH-5001`) and `at` into the ViewModel after it; Core's `control.Fire` (marks by trigger: rows depth first, bars, points/steps/events/candles/x positions, the one mark of a figure or record); JVM, both JS bundles and the Python runner; cases `fire/clicks`.
- **Library quality gates and gallery**: `rachana lib gate <lib> [--strict]` (one implementation, `LibraryGates` over `LibraryTool`, run by `LibrariesCheckTest` on every bundled library and by `tools/libraries/build.py`) reports LG1 valid, LG2 frozen goldens, LG3 definition of done, LG4 level replay (`RCH-2008` one level below), LG5 interface append-only and LG8 budgets; `rachana lib freeze <lib>` records the released baseline (`FROZEN.sha384`, `released/*.interface.json`). Notes, not failures: a second example per fragment (`--strict` fails it), edge tests, live/window cases, accessibility summaries and table samples are not built; LG6, LG7 and LG9 run in release. `lib build` writes each fragment's full interface (doc, parameters, contract, slots, events, budget, needs) into `exports`, checked for staleness. `tools/libraries/build.py --gallery` builds the library gallery with Rachana itself (`gallery.py`: a Sutra per fragment over the manifest, the live example and its source; `gallery_check.py`: Chromium paint test). `rachana preview` resolves libraries as `build` does. The tools bundle checks expressions at the Sutra's language level.
- **Studio on the new Drishti Elements widgets**: the vendored pack is now `js/vendor/drishti-elements/3.2.0-dev+475232e/` (packed from drishti-elements commit 475232e, SHA-384 manifest kept). Studio's frame is `SplitPane` (palette | preview | a vertical split of source, properties and changes), the palette a `NavList` grouped by library, the column mapping the `columnmap` form field; `<rachana-view complete>` asks the painter to complete the view, so the console no longer warns that `ref` is missing. No hand-rolled widget is left in Studio.
- **`rachana build` sites load libraries in the browser**: a page that uses `use:` gets the files of the libraries it names (project, `--libs`, `RACHANA_LIBS`, bundled) copied to `rachana_libs/<library>/` and a `libraries/<page>.libraries.json` manifest that `<rachana-view libraries="...">` reads (a Sutra with `libraries:` builds at `--level 1.2`); tested in Node and by the Chromium `paint_check.py`.
- **Fragment libraries moved into this repository** (owner decision, L-12 superseded): `libraries/<name>/` by domain, `libraries/README.md`
  the index, `tools/libraries/` the build and check (`build.py`, `LibCheck.java`; the jars come from this repository's own build);
  `LibrariesCheckTest` runs the check in `./mvnw verify` (and proves an external folder and an `.rlib` beside bundled `core`); Studio, `lint` and `build` (`--libs`, `RACHANA_LIBS`) and the Python `lint` take extra library paths beside the bundled ones; a same-name conflict is refused (`LibraryResolver.first` too). The old repository's history is merged in.
  **core 1.0.0** (baseline LB1, language level 1.2): 28 typed fragments (figures, records, tables, charts, states, history) with examples
  and ViewModel snapshots, and `compare-ab` (lane A6: two records field by field over a `list<record{field, label, fmt?}>`, the
  differences highlighted, `only-different`); not built: `entry-form`, `stepped-form` (no standalone form panel yet). Differences from the catalogue are listed in `libraries/core/README.md`.

- **Rachana Studio, first slice** (`js/packages/rachana-studio`, `rachana studio <folder> [--libs ...]`; decision MK-1): three panes (the fragments of the
  project's libraries, the live `<rachana-view>`, the Sutra source with its live problems, the parameter form of the chosen fragment and the
  unsaved changes) under a command bar; the form inserts a `use:` block with a column mapping; local save. The AI prompt is a disabled
  placeholder. Built from Drishti Elements 3.1.0 widgets only; `<rachana-view>` takes a `files` property (the libraries). Vendored js-yaml 4.1.0.

### Nested stateful fragments, the rest of the effect list (G2 lane A7)

- **Nested uses are instances of the outer use** (SPEC 2.5; LIBRARIES 7.2): a use named `x` inside a fragment used as `a`
  is `a-x` (ids `a-x-<id>`, private state `a-x.<name>`, events `@a-x.<event>`); before, two uses of a fragment holding a
  stateful use collided. The outer fragment reads only the inner use's outputs, and the screen no nested instance
  (`RCH-2117`). Cases `sutra/fragments-nested-state` (2), `problem/fragments-nested-state` (3).
- **State name parameters** (LIBRARIES 4.2, 6.3; SPEC 2.5): `{ type: state, of: text }` hands a fragment one name of the
  screen's state; the fragment writes only it, as `set: { state: "%{into}" }` (`RCH-2048` elsewhere); the name must be held
  and of type `of` (`RCH-2116`); `selection` parameters wait for I2 (`RCH-2023`). Cases `sutra/fragments-state-params` (1),
  `problem/fragments-state-params` (4).
- **`submit` and `cancel` join I1's closed trigger list** (for the standalone form panel; its effects run only once the
  form's rules pass); refused (`RCH-2023`) until that panel is built. At 1.2 an emits trigger message no longer calls
  `point-click` later (`problem/wiring#emits-on-tick` now `until: "1.1"`, its 1.2 answer a new case); case files take
  `until:` (FORMAT 4, the runner skips a case above it).

### Typed fragments, the gaps the core library found (G2 lane A6)

- **Renames over derived rows** (L-21, never silent): a panel whose `rows` is the table parameter filtered, sorted, limited or piped
  (`take(sort(arg.rows, lambda r: -r.amount), arg.top)`, `arg.rows[?@.amount > 0] |> sort(...)`) has its field-name options and
  `bind`s renamed to the caller's columns (they were left as written, with the advisory `RCH-2120`); over `map(arg.rows, {k: ...})`
  the panel reads the fixed names; a local column named over rows derived any other way is `RCH-2121`. `FragmentColumns.rowsOf`
  (API addition). Suites `sutra/fragments-gaps`, `problem/fragments-gaps`.
- **`list<record{...}>` and written-out records**: a `list<T>`, `record{f: T, ...}` or `list<record{...}>` parameter may be written
  at the use as YAML (a list, a mapping), checked item by item and field by field (`RCH-2116`; `max`/`min` count the items); as a
  whole value it is placed as written (`fields: arg.fields`), in an expression it is the EL literal. A text literal inside a fragment
  is now quoted with a backslash escape (was a doubled quote, which Rachana-EL does not read).
- **Dynamic text parameters**: `type: text, dynamic: true` takes a template at the use (`"Limit used ${fmt(..., 'pct0')}"`), read in
  the caller's context: the template as a whole value, `concat(...)` of its parts inside an expression; `@`, `^`, `#index` refused.
  A plain `text` keeps its text as written. `FragmentColumns.templateParts` (API addition).
- **Events beyond rows and bars** (I1 `point-click`, level 1.2): `emits: [{ on: point-click }]` on `line`, `area`, `scatter`,
  `waterfall`, `timeline`, `candlestick` (each mark a row of `rows`; its `ev` the row before `where`) and on `metric`, `gauge`, `kv`,
  `status` (the panel one mark, `ev` "0", the payload read in the panel's context); `RCH-2057` on other kinds. Contract 1.2 appended:
  `ev` on `Point`, `Step`, `Event`, `Candle`, `Metric`, `Gauge`, `Fields`, `Chart.ev` beside `x`; the stamp is 1.2 when one is
  present. A fragment can now return events from its charts and figures. `Wiring.POINT_CLICK`, `POINT_KINDS`, `ONE_MARK`,
  `Wiring.fires`, the records' `ev` (API additions; old constructors kept). Not yet: `on: { point-click: [ set ... ] }` (the effect
  list's trigger table, lane A5's `Effects.BUILT`), graph nodes, the painter's side (Elements).

### Screen state and the effect list's set (G2 lane A5)

- **S1 + I1 (first step), level 1.2** (SPEC 2.8; decision S1-OPEN): a Sutra's `state:` (typed `text`, `number`, `boolean`,
  `date`, `list`; a default; at most 40 with fragments' private state; `url` and `remember` refused until S4), read as
  `state.<id>` (`Expr.State`, parsed only while a Sutra that holds state is in force; an undeclared id does not compile), and
  a panel's `on:` (`row-click` on tables and ladders, `bar-click` on hbars) with the effect `set`: `{ state, to }` evaluated
  per row (`Row.set`, `Bar.set`), or `set: <control>` (with `field:`), which is the panel's `on-select`. The bind request
  carries `StateValues` beside `ControlValues` (`state.<id>=...`; `ViewBuilder.Request.withState`, `LiveScreen.state`), and
  the ViewModel lists `state[] {id, value, url, reads}` (contract 1.2, `ViewModel.NEWEST`; an older painter ignores it).
  Fragments: private `state:` held as `<as>.<name>` (a stateful fragment needs `as:`, `RCH-2115`), `outputs:` read by the
  screen as `state.<as>.<name>`, never written (`RCH-2117`); a use's `on:` takes an effect list that writes the screen's
  state from the event's payload (`event.<name>`). Cases `sutra/state` (6), `problem/state` (9), `sutra/fragments-state`
  (2), `problem/fragments-state` (4); conformance `given.state`. Not yet: the painter side (Elements lane), the other
  triggers and effects, `state` name parameters (LIBRARIES 6.3), S4.

### Named arguments by the catalogue; stable wire keys; Sutra let and functions, library functions (G2 lane A4)

- **X41 + S2 + X42, level 1.2** (SPEC 2.7): a Sutra's `let:` (named values, each reading the ones before it, no current
  row, evaluated once per bind) and `functions:` (pure: a body reads only its parameters and other functions; no recursion;
  named and piped calls), and a library's functions (manifest `functions:` and `functions/*.yaml`, called `<lib>.<f>(...)`
  from the Sutra and from the library's fragments). Inlined by the parser while the Sutra's `Declarations` are in force
  (`Declarations.within`, opened by `SutraExpressions.check`, `ViewBuilder.build`, `ScreenWire.event`/`children`,
  `DataRecord.record`, `DataPlan.plan`, `ControlResolver.resolve`); compiled expressions are cached per declarations.
  `Sutra.declarations()`, `Library.functions()`. Cases `sutra/declarations` (2), `problem/declarations` (7); the lib case
  that refused functions now checks a library function with a Core name. Not yet: `examples` run as tests (X43).

- **The function catalogue is the one source of Core's parameter names** (lead's decision): `spec/1/functions.yaml` is built into
  the jar and both bundles (`rachana/el/functions.yaml`); `CoreParams` reads names, repeatable parameters and `role: column` from
  it (`FragmentColumns.COLUMN_PARAMS` too). From level 1.1 named arguments bind by those names (`avg($.p, field = 'x')`; the old
  kernel names `x, where` are refused; a repeatable parameter only by place). Level 1.0 unchanged. `CoreParamsTest` guards that
  every implemented function has a catalogue entry and vice versa; `el/named-arguments-1-1` (10 cases). Bundles grow by the
  catalogue (Brotli runtime 463 KB, tools 483 KB).
- **Deterministic ViewModel bytes**: an event's `wire.emits` keys (`name`, `on`) and a child group's keys in declaration order (were
  `Map.of`'s, varying from run to run); the same for a plan's `&&` filter and the chart binder's engine view. `ScreenWireOrderTest`.
- **L-21, never silent over derived rows** (library finding): `difference` and `intersect` keep their first list's rows (`union` when
  both lists are one table's), so a filter's `@.<column>` over them is renamed; a filter over rows the mapping cannot follow
  (`map(arg.rows, @)[?@.amount > 0]`) is `RCH-2121`, never a silent read of nothing. Cases sutra +1, problem +1.

### Live tables, read side (G2 lane L, LIVE_TABLES L1 to L6)

- **L11 (G2 half), conformance**: the live test adapter `LiveReferenceServer` (`rachana-live`: `/_test/live` loads a declaration and
  its source's rows, `/_test/as` acts as a reader with a view, `/_test/stream` changes the source and pushes the stream, `/_test/upkeep`
  moves the clock, `/_test/audit` reads the events; PROTOCOL 15), run by `protocol_check.py --live`; a fixture with a `declaration`
  (FORMAT 5.12, `case.schema.json`) runs only there (other hosts: unsupported; the Python host skips it, LT-14). Suites
  `protocol/window` 12, `protocol/narrow` 6, `live/merge` 9, `live/resync` 5, `live/retention` 5, `live/overlay` 11, `live/readers` 11,
  all unverified, all green on the reference; the ported-case mapping table is LIVE_TABLES 9.1.
- **Windows in the minimal SSE form and the clients**: `POST /changes` takes `window: {keys, top}`, answers `subd` first and is moved by
  `POST /changes/{sub}/window` (only the stream's own caller: else `rdp.table.unknown`); a gap ends it. `TableClient.follow(…, window,
  top, …)` and `TableClient.window`; JavaScript `DataClient.follow(…, {window})` and `DataClient.window` over HTTP and the bridge (`win`,
  a window's `gap` routed). `ReferenceServer` gains `actAs`, `testPath`, `reset`, `onReset` (one bridge channel per caller);
  `ProtocolHost.remove`. API additions only.
- **Paging without O(offset)**: a paged table orders by the whole sort list (`dir`, `nulls`), then the key values; its cursor is keyset
  (the last row sent, found by binary search in the kept index and the live side: rows changing before it neither repeat nor skip),
  and an offset is placed by counting the live side and the shadowed positions.
- **Declarations in Studio and lint**: the tools bundle's `live(request)` checks a `.live.yaml` (`{ok, problems, schema}`, FORMAT 5.14);
  `rachana lint` lints `*.live.yaml` beside Sutras (the Drishti profile's keys with `--profiles core,drishti`). The runtime bundle stays
  without the checker.
- The four unverified JVM `examples` cases that fail at level 1.2 (`edit/examples/edit#set-a-title-keeps-comments`,
  `#remove-a-required-key-is-refused`, `problem/examples/problem#problems-in-position-order-l11`, `#profile-key-without-the-profile`)
  fail the same on fc74ffd, before the live tables work: not caused by it.

- **L3 to L6, the engine** (new JVM module `rachana-live`, never in Core or the bundles: `LiveModuleGuardTest`): `LiveTables` is a
  Data Protocol provider over `SnapshotSource` (whole, columns, query tiers) and `LiveStream`; merge by key and record version
  (`KeyedRows.versionOrder`), new epoch on a gap, paused streams, retention, `PollingDiff`; `StoreOverlay` pages columns-tier sources
  through kept indexes merged with the live side; `narrow` and heavy columns; `Subscription` gains key windows (`top`, `total`,
  coalescing, capacity gap), redaction and a lookup-based offer, and the bridge `win`; `Authoriser`/`ReaderView`/`AuditSink` keep every
  page, total and patch to the reader (fail closed). `LiveTablesTest` ports the liveset scenarios (merge, snapshot race, burst, paged
  window, newest-first top, retention, merged pages, two audiences).
- **L1, the declaration** (`rachana-core`): `LiveTableSpec` reads and checks `<name>.live.yaml` (`rachana: 1`, `live-table:`, snapshot,
  stream, `where` pushed down as a filter tree, key, version, `changed-by`, `changed-at`, columns with `width`, `fmt`, `heavy`, order,
  grouping, subtotals, `narrow`, `retention`, `tray`, `edit:` as a Core form with `reason`), every problem at once in position order;
  `LiveTableSpec.of` for a host's default declarations in code; `schema()` answers the Data Protocol schema document. New codes
  `RCH-2080` (edit needs a key and a version), `2081` (not editable), `2082` (heavy column where a list needs it), `2083` (retention).
  PROTOCOL section 16 (schema fields, windowed subscriptions, patch `total`/`top`, `narrow`, writes, `win`/`write` bridge messages,
  five error codes) and the JSON schemas; section 14 now says writes travel only under `can: write`. Conformance kind `live`
  (FORMAT 5.14) with `live/declaration` (9 cases, unverified; JVM and the tools bundle agree). API surface: additions only.
- **L2, one protocol host over providers** (`rachana-data`): `ProtocolHost` answers the routes of PROTOCOL 4 and the bridge of 12 over
  any number of `TableProvider`s (a table is answered by the first provider that has it; the listing is every provider's) and checks
  every query document (`RowQuery.validate`) before a provider sees it. `RowQuery` is the one evaluation of a query document over rows
  held in memory (filter as Rachana-EL, sort, cursor and offset, group). `MemoryHost` is now a provider (its own `handle` and `bridge`
  delegate to its `protocol()`); `ReferenceServer` serves `host().protocol()`, so other providers can be added to it. A caller object
  (opaque) travels from the transport to the provider. No behaviour change: protocol cases 54 of 55 as before (the frozen
  `examples/bridge` sort case).

### Python SDK parity with the JVM data host (G2)

- **Arrow IPC and NDJSON** from `DataHost` (`drishti_rachana.rows_forms`): `Accept: application/vnd.apache.arrow.stream` (official pyarrow, optional extra `drishti-rachana[arrow]`; `406` + `rdp.query.unsupported` when it is not installed or the table does not declare `arrow`, as the JVM) and `application/x-ndjson`, by the rules of PROTOCOL 3.1, 3.2, 5.2 (metadata, masked `<name>$masked`, big integers, decimals), 5.3; a reader that also accepts JSON or `*/*` gets JSON.
- **Filtered and conflated subscriptions** (`drishti_rachana.subscription`, port of `Subscription.java`): `changes.filter` restates each patch (`remove` / `update`, an empty patch keeps the numbering), `conflate: {everyMs}` merges by key with `first` and `seq`; `GET` or `POST /changes` (`table`, `after`, `filter`, `conflate`); an unresumable position (and any filtered stream not at the table's position) is one `gap` frame with `recoverable: false`. The bridge moved from the test host to `drishti_rachana.bridge` (`sub`, `unsub`, `msg`, `res.arrow`).
- **`protocol_check.py --python` runs every `protocol` case** (the `--python` skips of `protocol/forms` and `protocol/live` are gone): 55 cases, 54 pass; the one failure is the frozen `bridge-rows-request-answered-once`, which the JVM reference fails the same way.
- **The adapters serve the real `<rachana-view>`**: `drishti_rachana.assets` serves the element and its modules, the vendored Drishti Elements 3.1.0 pack and the runtime bundle (and Apache Arrow JS) under `<mount>/static/...` with correct media types, as package data of the wheel (`pyproject.toml` force-include) or from `js/` in a checkout; the placeholder `DEFAULT_VIEW_SCRIPT` and `view_script=` are deleted. `@table(..., schema=)` declares `arrow`. The FastAPI change stream no longer fails on an async table function (the first read ran inside the event loop). `examples/live-orders/paint_check.py` (Chromium): paints, changes while open, no console error.

### CLI and Python SDK, second pass (G2)

- **Language level for `lint` / `check`**: the bundle's `check` already read `since` (as `open` does), so no facade change; `rachana lint`,
  `python -m drishti_rachana lint` and `Rachana.check(level=)` take `--level` / `level` (default **1.1**; `1.2` for typed fragments and
  libraries). `examples/static-sales` and `live-orders` lint clean at 1.1 and 1.2 (controls read `options:`, not `from:`; `regions` is
  a `table:`).
- **`rachana build` / `preview` use the real `<rachana-view>`**: the element, its modules, the vendored Elements pack and the runtime
  bundle are copied into the site; `static_files_host.js` answers the Data Protocol in the page from `data/` (static-files mode); the
  warning and the TODO are gone. Tests: node (`build` of static-sales), `test/paint_check.py` (Chromium: every page
  paints, no console error). 
- **Python `DataHost` and the JVM reference answer the same `protocol` cases**: `drishti_rachana.testhost` (the PROTOCOL 15 test
  adapter over the standard library) and `protocol_check.py --python`; the host first passed 39 of the 40 cases it ran (superseded by the parity entry above; the one failing case is the
  frozen example that sorts a table without `can: sort`, which the JVM reference fails the same way). The host now enforces `can` (`rdp.query.unsupported` with `operation`), checks filter columns
  (`rdp.column.unknown`) and operations (`rdp.query.invalid`), refuses masked columns (`rdp.forbidden`), orders by the key last with
  empty values last, compares decimals exactly, answers `group` (count, sum, min, max, avg, distinct, totals) and sends `t: msg` frames
  and `gap` with `recoverable: false` when there is no replay. `python/tests/test_protocol_cases.py` runs the cases.
- The three `test_conformance.py` failures could not be reproduced on `g2/integration` (6 pass, 26 in the package); two stale
  expectations in `test_server_adapters.py` were corrected to the spec.

### Fragments are functions: column texts reach the mapping (decision L-21 rule 3, lead), level 1.2 (G2 lane A3)

- **Column parameters** (SPEC 2.5, `functions.yaml`): every Core parameter whose argument names a column of the list's rows is
  marked `role: "column"` (`field` of `sum`, `count`, `avg`, `median`, `variance`, `stddev`, `variance_pop`, `stddev_pop`,
  `distinct`, `percentile`, `span`; `key` and `aggregate` of `group`; `b` and `c` of `wavg`); `roles_since: "1.2"` says when roles
  arrived, so `levels.py write` and `LevelReplayTest` write a level before it without them (level 1.0's file is unchanged).
  `functions.schema.json` describes both keys.
- **Renamed at compile time like `@.col`** (`com.ash.drishtiplatform.rachana.el.FragmentColumns`, used by `TypedFragment.bind` before the
  arguments are put in): the text of a column parameter over a table parameter (`sum(arg.rows, 'amount')`), `@.<column>` where
  `@` is a row of the table (a panel that reads it, a filter `arg.rows[?...]`, the per-element argument of `map`, `sort`, `reduce`,
  `group`), a lambda element's field (`lambda r: r.amount`), the field of `first`/`last`/an index of the rows, and the same inside a
  template's `${...}`; the pipe and `sort`/`take`/`drop`/`unique` keep the table's rows. The spelling is kept; only the names change.
  `RCH-2120` now also counts these reads.
- **`RCH-2121`** (error): a column parameter over the table given a computed text, a text naming a local column over a list that is
  not the table, a column the table does not declare, or a bare name that is a local column; the message names the local column and
  says to write `@.<name>` or the column as text.
- **`fn` parameters** (LIBRARIES 4.2, X13 lambdas of lane B): a value parameter of type `fn(T, ...) -> U` (one name or more;
  `any` allowed in it) takes a lambda written at the use in the user's context (`score: "lambda x: x / 1000"`, or a lambda
  `default`); the count of names and a body free of `@`, `^`, `#index` are checked (`RCH-2116`); inside, `arg.f(x)` becomes
  `let(fn_f = <lambda>, ... fn_f(x) ...)` around the expression (around each `${...}` in a template) and `arg.f` passed whole
  to `map`/`sort`/`reduce`/`group` becomes the lambda. Cases: `sutra/fragments-calls` (+2), `problem/fragments-calls` (+4).
- **`rachana lib contracts` and `rachana lib check-host`** (LIBRARIES 5.2, 22; `java/rachana-cli` `Main` over `LibraryTool`, the
  one implementation; the npm launcher passes them through): `contracts <dir|rlib> [--json]` lists each published contract
  (title, grain, key, columns with type and required/optional) and the fragments (`name@N`) whose table parameters name it;
  `check-host <dir|rlib> --base <url> [--table CONTRACT=TABLE]... [--json]` reads each table's schema from a Data Protocol host
  (`GET <base>/tables/<name>`, the JDK's HTTP client) and reports every column `ok`, `type`, `missing`, `absent` (optional),
  `masked` or the table `no-table`, the rows of `ops/contract-fit`; exit 1 when a column breaks a fragment or the host does not
  answer. `LibraryTool.contracts`, `checkHost`, `report`; `Library.majors(fragment)`; `TypedFragment.fits` public. MainTest.
- **Conformance**: `sutra/fragments-calls` (+2: every renamed form, identity), `problem/fragments-calls` (+4: one per refusal),
  verified; the `sutra` kind now builds the view at the case's level (it built at 1.0, so 1.1 syntax in a 1.2 case did not
  read). `FragmentColumnsTest` checks the Java table of column parameters equals the role marks. API additions only
  (`FragmentColumns`, `SutraExpressions.expressionOptions(String)`, `TypedFragment.COLUMN_TEXT`).

### Fragments are functions (decision L-21, owner 2026-11-21), level 1.2 (G2 lane A2)

- **Binding like a call** (SPEC 2.5, LIBRARIES 5 to 7, DECISIONS L-21): a table parameter names its local columns or a
  published contract (`contract: <name>`; `contracts/<name>.json` in a library, `Library.contract`, or served by the host,
  `FragmentResolver.contract`); the use binds it as `rows: $.t` (identity) or `{ from, columns: { <local>: <caller> } }`,
  renamed at compile time in the panels that read it (field options, `bind`, `@.<column>`). With the caller's columns known
  (`data:` `fields` or written rows) problems name both sides: `RCH-2114` unknown local column, `RCH-2115` required column
  missing, `RCH-2116` unknown caller column or type misfit; `RCH-2120` advisory for a mapping never read (severity warning,
  `Sutra.advisories()`). Every typed fragment is hermetic (`RCH-2117`).
- **Instances and return values**: `as:` scopes ids (`<as>-<id>`); `emits: [{name, payload, doc}]` declared and checked
  against the inner panel that raises it; the screen reads `@<as>.<event>.<field>`; `on: {<event>: {set, field}}` sets a
  control from the event's row (`on-select`). `TypedFragment.bind`, `TypedFragment.Caller`, `SutraBlocks.Calls`.
- **Resolvers for the carriers** (LIBRARIES 10, 11.2): `LibraryResolver.classpath(ClassLoader)` reads
  `META-INF/rachana/libs/<name>/` by its `MANIFEST.sha384` (index `META-INF/rachana/libraries`);
  `LibraryResolver.packages(roots)` reads npm packages declaring `"rachana": {"library", "folder"}` and Python distributions
  declaring the entry point group `rachana.libraries`, as data (nothing is run). Same bytes, same SHA-384 as the folder.
- **Compile result records library hashes**: `Sutra.libraries()` (`UsedLibrary`: name, exact version, SHA-384), from
  `LibrarySet.fragments(..., Consumer<Library>)`; the `problem` case output carries `libraries` (FORMAT 5.8, schema).
- **Conformance**: `sutra/fragments-calls` (6), `problem/fragments-calls` (11), verified; JVM and both JavaScript bundles
  agree at 1.0, 1.1, 1.2; level-1.0 replay and the customer corpus unchanged. API additions only (`api-surface.txt`).

### IntelliJ launchers and installing a release

- **Build launchers**: `java/run-configs/` holds four IntelliJ Maven configurations in the folder **Rachana** (build all, test, install release for a release tag only, JS bundles), the build guide is [java/README](java/README.md#build-in-intellij-idea), and a release is installed into `~/.m2` for Drishti from its tag only (decision R-1).

### Rachana-EL level 1.1: the syntax batch and exact numbers (lane B: EL phase 1)

- **Syntax at language level 1.1** (SPEC 4.17, EBNF part D; EL_EXPANSION X6, X7, X11 to X14; DECISIONS PY1 to PY8): record literals
  `{a: 1, 'k-2': x, ...r}` and list spread `[...a, b]`; Python slices `t[a:b:c]` and `range(start, stop, step)` (end-exclusive; `..` stays
  reserved; `range` is only the sequence at 1.1, the aggregate max − min is `span`, EL1-1); the pipe `x |> f(a)`; `a ?? b`; `a if c else b`; lambdas `lambda x: …`,
  second class (map, sort, reduce, group, `let`; no recursion; `=>` stays reserved); `**` and infix `^` (right-associative, `-2 ** 2` is
  `-4`); comments `/* … */`; digit separators `1_000_000`. Reserved names are refused by name at 1.1.
- **Numbers built at 1.1** (SPEC 4.16, X2, XD3): literals without an exponent are exact integers and decimals (34 digits), `+ - * %`
  exact, `/` half-even to 34 digits, a double on either side a double, overflow of the integer part `RCH-2102`; `sum` exact over
  integers and decimals. **Texts by code point** at 1.1 (SPEC 4.13, XD4): `left`, `right`, `mid`, `find`, `search`, `pad`, ordering,
  `sort`, `least`, `greatest`. The N5 level-1.1 variants: problem messages `expression '<source>': …` with the token's end,
  `standardize` a number, a refused pattern at evaluation `RCH-2102`.
- **Level 1.0 unchanged**: the replay of `compat/levels/1.0` is identical; the level is the compiler's (`ElCompiler(…, level)`,
  `Rachana.language`). API additions only (`Expr.Op`, `Minus`, `Power`, `Coalesce`, `RecordLit`, `Pair`, `Spread`, `Slice`,
  `Lambda`, `FnRef`, `LocalCall`; `Printer.print(e, v11)`; level-aware `CheckedMode.check`/`parse` and `Checker.check`;
  `ElException.end()`). The checker types `??`, `**` and the exact operators (X8, first part). `FilterTree` reads level 1.1 trees.
- **Conformance**: `el/syntax-1-1` (114 cases) and `el/syntax-at-1-0` (13), verified; `el/numbers-exact`, `el/text-code-points`,
  `el/reserved` and `el/messages-level-1-1` verified, their cases that failed at 1.0 moved to `since: "1.1"` (9 reserved-token
  cases withdrawn: 1.1 defines the tokens; two `**` message cases withdrawn: PY6). `tools/regime/levels.py check` skips a recorded
  case that moved to a later level or was withdrawn only when `compat/levels/moved-cases.yaml` lists it (EL1-4, below). JVM, both JavaScript bundles
  and the Python V8 engine agree.

### The EL1 decisions built (DECISIONS "EL1 decisions taken")

- **EL1-1**: at level 1.1 `range(...)` is only Python's sequence (the dispatch on the first argument is gone); the aggregate max − min is
  `span(list, field?)` (functions.yaml, `since: "1.1"`; Core's `range` kernel); a list or a text written as `range`'s argument does not
  compile (`RCH-2101`), one met at evaluation is `RCH-2102`, both naming `span`; a masked argument masks. Level 1.0 keeps the `range`
  aggregate and has no `span`. Cases in `el/syntax-1-1` and `el/syntax-at-1-0`.
- **EL1-4**: `compat/levels/moved-cases.yaml` lists every recorded 1.0 case that moved to a later level (46, with `since`) or was withdrawn
  (9, with the reason); `tools/regime/levels.py check` skips only those and fails on any other difference and on a wrong entry
  (`levels.py compare`, tested by `LevelReplayTest`). A level's `functions.yaml` is spec/1's less the entries of a later `since`.
- **EL1-2**: checked mode at 1.1 warns `RCH-2091` on `-x ** n` or `-x ^ n` without parentheses (`-(x ** n)` by Python's rule, `(-x) ^ n`
  in Excel), with both spellings as the fix (SPEC 4.17, 6.2).

### `data:` and the Data Protocol; `<rachana-view>` (lane C: SPLIT_PLAN steps 15 and 16, B1 to B3)

- **`data:`** at language level 1.1 (SPEC 2.4, D10): entries `{ table }`, `{ url }` (or an address), `{ rows }`, `{ record }`, each a
  field of `$`; `key`, `fields`, `as`, `where` (reads controls), `limit`, `refresh`, `live`, `mode`, `format`, `path`. Problems
  `RCH-2073` (not exactly one source, a bad name), `RCH-2072` (live without a key), `RCH-2011`, `RCH-2012`. At level 1.0 `data` stays an
  unknown key (`RCH-2011`): the level-1.0 replay is identical.
- **Core, `com.ash.drishtiplatform.rachana.table`** (one implementation; the JavaScript bundles are the same code): `TableSchema` (cells decoded by type:
  decimals exact, big integers, masked), `KeyedRows` (patches in the order of PROTOCOL 8.1; keys compared as JSON text; append windows),
  `FilterTree` (a row condition as the protocol's filter tree with controls and constants folded; a received tree checked and spelt as
  the Rachana-EL condition of the same meaning), `DataPlan` (the plan document: per table the query, the readers and what stays local;
  a panel's `where` is pushed down only for the table's sole reader; `RCH-2070`, `RCH-2071`), `DataRecord`, `LiveScreen`; `ViewDiff`
  (ViewModel frames: `strip`, `panel`, `rows` patches).
- **`java/rachana-data`**: `MemoryHost` (the protocol transport-free: schema, rows, query with filter, sort with the key as tie-breaker,
  cursor paging, grouping with exact decimal totals, the change log, gaps, the bridge), `ReferenceServer` (JDK HTTP server, the minimal
  SSE stream, the test adapter of PROTOCOL 15, static files for a page), `TableClient` (the JVM client: the plan's queries, paging, the
  stream into a `LiveScreen`).
- **JavaScript** (`js/packages/rachana/src`): the bundles export `patch`, `plan` and `screen(op, request)`; `DataClient` (transport only:
  fetch, cursor paging, the SSE stream or a host's `subscribe` hook, the origin allow-list), `Screen`, and `<rachana-view>` painting with
  `<elements-view>` from Drishti Elements 3.1.0, vendored (`js/vendor/drishti-elements/3.1.0`, the release's `pack` of core, views and
  events, with its SHA-384 manifest).
- **Conformance**: the runner answers the kinds `patch` and `plan` (`steps` compared per step); new cases `sutra/data` (9),
  `problem/data` (8), `plan/plan` (8), `patch/patch` (5), `protocol/host` (10); the frozen example `plan/examples/plan` corrected as its
  note said (`select` is not a control kind). `tools/conformance/protocol_check.py --reference` runs the 40 protocol cases on the
  reference server: 39 pass; `protocol/examples/bridge#bridge-rows-request-answered-once` sorts a table that does not declare `sort`,
  which PROTOCOL 4 refuses (unverified; `protocol/host#bridge-rows-of-a-sortable-table` is the corrected case). JVM and JavaScript agree
  on all 2,160 cases at levels 1.0 and 1.1; budgets: runtime 379 KB, tools 399 KB Brotli. Tests: Core `TablesTest`, `MemoryHostTest`,
  `TableClientTest` (JVM end to end), `js/packages/rachana/test/data_client.test.mjs` (Node end to end),
  `runners/view_browser.py` (`<rachana-view>` live in Chromium).
- Not yet (lane C2 below builds the protocol's rest and checked mode over table schemas): exact decimal arithmetic in aggregates (the
  decimals item, X2).

### The Data Protocol completed: row forms, bridge subscriptions, conflation, filters (lane C2)

- **Arrow IPC and NDJSON** (PROTOCOL 5.2, 5.3, 12). `java/rachana-data`: `ArrowRows` writes a page as an Arrow IPC stream and reads one
  back with the official Apache Arrow Java library (19.0.0, `arrow-vector` with the `arrow-memory-unsafe` allocator; allowed in this
  module only, Core stays free of it; a JVM that runs it opens `java.nio` to `org.apache.arrow.memory.core`), types by PROTOCOL 3.1,
  masked cells as `<name>$masked`, the protocol facts as schema metadata (`rachana.totals` and `rachana.schema` added); `NdjsonRows`
  (header, then one line per row). The reference server answers both (Arrow only for tables declaring `arrow`, else `406`); the bridge
  answers `accept: arrow` with `res.arrow` (base64). `TableClient.read(table, query, Form)`. JavaScript: `arrowPage` (the vendored
  Apache Arrow JS 21.1.0, `js/vendor/apache-arrow`, the same file Drishti Elements vendors), `ndjsonPage`, `DataClient({form, arrow})`,
  `<rachana-view form="arrow|ndjson">`. Every form gives the same rows (`RowFormsTest`, `data_client.test.mjs`). Cases
  `protocol/forms` (7); `protocol_check.py` compares Arrow and NDJSON answers as the JSON page they stand for (Arrow with pyarrow).
- **Subscriptions** (PROTOCOL 8.2 to 8.4, 12). `MemoryHost.subscribe(table, after, filter, everyMs, sink)` gives a `Subscription`:
  the backlog then live frames in seq order; **filtered** (`changes.filter`): each patch restated for the rows the reader sees (a row
  that stops matching is a `remove`, one that starts an `update` with every field, an untouched patch an empty one so the numbering has
  no holes; resumable only from the current position, else `recovered: false`); **conflated** (`everyMs`): one message per window,
  merged by key (`Subscription.merge`: later remove cancels, later fields win, `reset` restarts), carrying `first` and `seq`. The
  bridge: `MemoryHost.bridge(push)` opens a channel (`sub` answered by `res {recovered, version}`, `msg` with the `sub` id, `unsub`);
  the reference server's SSE stream runs on a subscription and takes `POST /changes {table, after, filter?, conflate?}`; the test
  adapter gains `GET /_test/bridge/out` (PROTOCOL 15). `TableClient.follow(..., filter, everyMs, ...)`, and a gap now stops the follow.
  JavaScript: `BridgeChannel` (requests, `res.arrow`, `sub`/`msg`) behind `DataClient({bridge})`, `follow(..., {filter, everyMs})`;
  `Screen` follows a table read through a pushed-down filter with a filtered subscription where the table offers one, and takes a
  conflated message's `first`. Specification additions: PROTOCOL 8.2 (the POST form), 8.4 (`first`), 12 (`sub.conflate`, `msg.sub`,
  `msg.first`, the `sub` answer), 15; `bridge.json`, `patch.json`. Cases `protocol/live` (8); tests `SubscriptionTest`, the Node bridge
  test.
- **Chart panels in `<rachana-view>`**: the vendored Elements 3.1.0 pack now has `drishti-chart` (with `drishti-inputs`, Apache
  ECharts in the script, and its run-time files under `vendor/`), packed from the `v3.1.0` tag with its SHA-384 manifest. The browser
  test's Sutra has a line panel; `runners/view_browser.py` passes in Chromium 156, Firefox 157 and WebKit 27.2 (Playwright 1.64.0).
- **Checked mode over table schemas** (SPEC 4.14, EL_EXPANSION X8 where it touches tables), from level 1.2: `DataPlan.plan(...,
  level)` reads each row condition over a table (the entry's `where`, a reading panel's `where`) against the table's column types and
  masks (`TableFields`): `RCH-9127` for a type refusal (no implicit casts, no text arithmetic), `RCH-9161` for a filter on a masked
  column, each problem with `entry`, `panel`, `where`; an unknown column stays `RCH-2071`; controls are values. Levels 1.0 and 1.1 are
  unchanged. `LiveScreen` and the conformance runner pass the level. Cases `plan/checked` (5); `TablesTest`.

### The `rachana` command and the Python SDK basics (G2, CLI and SDK lane)

- **CLI (Node, `js/packages/rachana-cli`)**: `rachana new` (starter project), `lint` (compile and problems; `--format text|json|sarif`,
  `--strict`; exit 0 / 1 errors / 2 usage), `build` (lints, then a static site: pages, Sutras, data files, protocol index,
  runtime bundle), `preview` and `dev` (local server). `lib build|sign|keygen|pack|verify|lock` is the Java `LibraryTool` behind
  `com.ash.drishtiplatform.rachana.cli.Main` (the jar launcher; the Node launcher spawns it: one implementation). Not yet: the painter step of
  `build` and `preview` (`<rachana-view>` is on g2/data), live reload, `fix`, `fmt`, `explain`.
- **Python SDK**: `python -m drishti_rachana lint` / `rachana lint` on V8 (`drishti-rachana[v8]`), same output formats and exit
  codes; `drishti_rachana.server.DataHost`, a minimal Data Protocol v1 host (JSON; schema, rows, query filter tree, cursor paging,
  keyed patches, SSE changes); `RachanaBlueprint` (Flask) and `RachanaRouter` (FastAPI) replace the stubs; the live-orders example
  uses them. Reuse of lane C's server shapes is pending the g2/data merge; the host follows DATA_PROTOCOL.md directly.

### Language level 1.2: typed fragments (C1) and libraries (X42), pulled forward by decision L-19

- **Typed fragments** (SPEC 2.5, LIBRARIES 4): `TypedFragment`; a fragment whose `params:` are declarations with a `type` is
  checked at each use: value parameters (an expression in the user's context, read as `arg.<name>`; literals checked against
  the type and `min`/`max`; `text` taken as written), table parameters (`columns`, `optional`, `when-bound`), name parameters
  as checked tokens (`%{name}` only for those; `id`, `format`, `tone`, `icon`, `variant`, `area`, `palette`, `key`, `enum`,
  `columns`), `slots` of panels. Problems `RCH-2114`..`2118`; a typed use below level 1.2 is `RCH-2008`. The text form is
  untouched: every Drishti fragment expands to the same bytes (CG3, 478 Sutras, byte-identical; level-1.0 replay identical).
- **Libraries** (SPEC 2.5, LIBRARIES 3, 7, 9 to 12; package `com.ash.drishtiplatform.rachana.lib`): the top-level key `libraries:` (level 1.2;
  `RCH-2008` below), `use: <library>/<fragment>@N` and the long form `<library>@M/<fragment>@N`; `LibraryResolver` (memory,
  folder `rachana_libs/<name>/`, a folder of `.rlib` files, `first` of several, a conflict refused) and `LibrarySet` (resolver +
  `rachana.lock` + trust; libraries cached by content hash; dependencies loaded, cycles and depth 4 checked); the
  `FragmentResolver` hook keeps its signature, served through an adapter (`LibrarySet.fragments`). `Library.load` checks the
  file-type rule, the manifest, `MANIFEST.sha384`, `exports` staleness, the uses inside a library and the scope of a public
  library's typed fragments (`RCH-2117`). `LibraryLock` reads and writes the lock. `Rlib`: the deterministic `.rlib`
  (sorted, stored, fixed time) and `Sha384` in plain Java, so the JVM and the JavaScript build compute one identity.
  `Grammar.withFragments`, `Grammar.withLibraries`, `Rachana.libraries`. Codes `RCH-2110`..`2113`.
- **Tools** (`rachana-tools`): `LibraryTool` (`build`: exports and hashes; `sign`; `pack`; `verify`; `lockEntry`) and `Ed25519`
  (the JDK's Ed25519; a `SignatureVerifier` for JVM hosts; keys are plain `ed25519:<hex>`). `LibraryToolTest`.
- **Conformance**: the new kind `lib` (FORMAT 5.13, schema); `files` now read by the runtimes for `sutra` and `problem` cases
  (fragment files, `rachana_libs/`, `rachana.lock`); `sutra/fragments-typed` (5), `problem/fragments-typed` (18),
  `lib/libraries` (7), all verified on the JVM; the JVM and both JavaScript bundles answer every case byte-identically at
  1.0, 1.1 and 1.2 (`build_js.py` now checks level 1.2; runtime 383,760 B, tools 404,588 B Brotli, within the budgets).
- API baseline: additions only. Not yet: `as:`, `emits`/`on:`, private state, `let`, outputs, `fn` parameters, column mapping
  `{from, columns}`, library functions (X41), the classpath and package resolvers, the `rachana lib` commands of the CLI, the
  generated `rachana.lang.json`/`sutra.schema.json` at level 1.2.

## v0.11.0 (2026-11-21): the JavaScript build, ViewModel contract 1.1 and the G1 gate

### ViewModel contract 1.1 and language level 1.1 (datasets; grid, tree, chart)

- **Contract 1.1**, appended to 1.0 (SUTRA_EXPANSION 6.3; VIEWMODEL "Contract 1.1"): `datasets` (`Dataset`, `DataField`,
  `ArrowRef`, `PagesRef`, `ServerRef`: inline `values` or `rows`, `name`, Arrow, REST pages, a server-side row model; raw values
  formatted by the painter, masked as `{"$masked": true}`), the panel kinds `grid` (`Grid`, `GridColumn`, `SortKey`, `GridPivot`),
  `tree` (`Tree`) and `chart` (`DataChart`, `Measure`), map `points` (`GeoPoint`, bubbles), and the patch op `rows` (reset, remove,
  update, add by key). Every addition is left out when unused; the **stamp is the smallest minor that describes the document**
  (`1.1` only with datasets, a dataset kind or map points), so every existing ViewModel keeps its bytes (the level-1.0 replay is
  identical; Drishti stays at level 1.0). `spec/1/released/viewmodel-1.0.schema.json` written (`freeze.py --contract 1.0`, the contract v0.9.0
  released): CG4 now checks the current schema contains it. `spec/1/viewmodel.schema.json` gains 13 definitions (`x-since: "1.1"`),
  structurally equal to the records' generated schema (`compare_viewmodel_schema.py`, which now ignores `x-since`).
- **Language level 1.1** (SPEC 2.3, 7.2 rule 6): the kinds `grid`, `tree` and `chart` put their rows into the view's datasets
  (`DatasetBinder`; options `dataset`, `rowKey`, `group`, `sort`, `limit`, `search`, `empty`; `node`, `parent`, `path`, `label`,
  `mode`, `open`; `x`, `y`, `by`, `agg`, `stack`, `type`, `horizontal`, `xLabel`, `yLabel`, `bins`, `top`, `fmt`). Levels are real
  in the grammar: `Grammar.atLevel`, `Rachana.language(level)`; every instance starts at 1.0, where the new kinds are not offered
  (`RCH-2021`'s list unchanged) and using one is `RCH-2008`. A conformance case runs at the level of its `since`.
- Conformance: `sutra/binder/datasets` (6 cases, since 1.1, verified on the JVM), `problem/levels` (1 case, since 1.0; a known
  difference from the reference, which has no level 1.1). the customer corpus (478 Sutras) byte-identical on Core; JVM and the JavaScript build agree on all 2,130 cases at levels 1.0 and
  1.1; 0 verified failing; `levels.py check`: level 1.0 identical. API baseline: additions only (view records, `Grammar` levels,
  `PanelKind.since/at`, `BindContext.datasets`, `Rachana.language`). `DatasetPanelsTest`. The generated `rachana.lang.json` and
  `sutra.schema.json` still describe level 1.0 (generated from the reference's tables); SPEC lists the 1.1 names.
### G1 re-check, R1: the runtime bundle

- **R1, the runtime bundle built at `52e112f` was broken** (named formats not applied, `round`, `shift_date`, `b.ni is not a
  function`; Node stopped on a null read). Root cause in TeaVM 0.16.0, not in the merge: the precise dependency analysis merges
  type-set domains (`Transition.mergeDomains`) in an order that varies between runs, and some orders lose types: no `Boolean`
  reached `Plain.asBoolean`, so `booleanValue()` stayed a virtual call with no implementation emitted. The merge only changed the
  order. Fix: a second patched TeaVM file, `PreciseDependencyAnalyzer` (`java/rachana-js/src/build/java`, Apache-2.0, marked
  "Drishti Rachana patch"): no domain merging. The bundles are now the same on every build (three builds, two heap sizes).
- **The build checks both bundles**: `tools/js/build_js.py` runs the conformance suite in Node on the runtime and tools bundles
  at levels 1.0 and 1.1 after every build (`--check-only` runs the check alone) and fails on any error or verified failing case,
  or when the runtime answers a case differently from the tools bundle (the runtime leaves out only the 43 `edit` cases). The Node
  runner counts a case that throws as that case's error instead of stopping.
- Results: both bundles 0 errors, 0 verified failing at 1.0 and 1.1; the runtime's 1,954 (1.0) and 2,006 (1.1) answers and the
  tools bundle's 1,997 and 2,049 are byte-identical to the JVM's. `./mvnw clean verify` (JDK 21): 912 tests, 0 failures, 0 skipped.
- Bundle SHA-256 (P1-3): `rachana.runtime.js` `45bbfa4a6e99b34627bd86f75d1bcaaf744e4f583630e6de6ddd2fb47388269e` (1,412,427
  bytes; Brotli 366,858), `rachana.tools.js` `e25dfc97e2b1dbbcc8d756097691fb25ad40b402420078fed0fc33f55c4cfb9e` (1,511,248
  bytes; Brotli 387,940).

### G1 gate fixes

Findings of the i7b gate 1 review (Drishti `docs/plans/I7B_GATE_1_REVIEW.md`).

- **F4, the block library per instance (A6)**: `parse.BlockLibrary` holds what `SutraBlocks` kept in static fields (the library,
  its problems, warnings and clashes, the UI kit folder, the modules' contributed sections). A host makes one per instance and hands
  it to its profile (`Entities.addTo(profile, kinds, blocks)`, or `Profile.Builder.fragments`); two instances never share blocks.
  `SutraBlocks` keeps the stateless half (`read`, `expand(..., resolver)`, `sizes(..., resolver)`, `packOf`, `flow`, `isUse`).
  Core alone resolves no block (`FragmentResolver.none()`, was the static folder library). API: removed the static `SutraBlocks.load`,
  `kit`, `fromKit`, `library`, `blocks`, `find`, `problems`, `warnings`, `clashes`, `contribute`, `withdraw`, `contributedUses`,
  `expand(3 args)`, `sizes(1 arg)`, `SutraBlocks.Contribution` (now `BlockLibrary.Contribution`), `FragmentResolver.folders()`;
  changed `BlockUses.of(text)` to `of(text, resolver)`; added `BlockLibrary`, `FragmentResolver.none()`, `Entities.addTo(…, blocks)`,
  `Entities.match(kinds, sections)` (DRISHTI_MIGRATION_TODO 8.3i).
- **F1, the customer corpus on Core (CG3)**: `CustomerCorpusTest` compiles the 478 Sutras of `compat/customers/drishti/2.9.11.i7a`
  on Core (`CoreRuntime`: one instance with the conformance suite's `drishti` profile, `conformance.Cases.profile`, and its own
  `BlockLibrary`), by default; every document is byte-identical to the recorded `compiled/`, and the test checks that all 478 were
  compared. A runtime that cannot run fails the test (it was skipped). The reference bridge runs only with
  `-Drachana.compat.runtime=bridge`. The Drishti profile's formats are not loaded: no format enters these documents. Not yet: the
  corpus's recorded ViewModels (`binds/`, F13), before G4.
- **F2, one regex budget per call**: `SafeRegex.replaceAll` draws every match on one `maxSteps` budget (it was one budget per match,
  so a pattern that rescans the value for each match cost the value's length times the budget: 0.6 to 1.7 s for one call on 8 KB).
  The review's three 8 KB cases now stop at `RCH-4011` within one budget (`SafeRegexBudgetTest`). `find` and `extract` were already
  one scan. A `regex_replace` over many matches can now reach the budget where it did not.
- **F3, a form field's `pattern` on `SafeRegex`** (one regex engine, DECISIONS G1-1): matched against the whole value by the new
  `SafeRegex.matches` (linear time; a value over the input cap is refused, never cut); look-around, back-references and the rest
  of what `SafeRegex` does not offer are refused at lint (`RCH-2058`, SafeRegex's words in brackets). No shipped Drishti Sutra
  (repository and the i7a corpus) has a form pattern. `internal.RegexText` deleted (Core and the JavaScript build).
- **F9**: `el/determinism#d-m01-a` expects Core's `exp(1)` (`2.7182818284590455`); its known-differences reason corrected.
  Level 1.0 re-recorded for this case and `problem/forms#pattern-not-a-regex` only (DECISIONS G1-2, for the owner); conformance
  `--jvm`: 2,123 cases, pass 1,938, fail 58 (all unverified, F8), 0 verified failing.

### The JavaScript build

Step A15. Not tagged: the tag waits for the owner (G1 gate).

- `java/rachana-js` (Maven profile `js`) builds `rachana.runtime.js` and `rachana.tools.js` with TeaVM 0.16.0 through its tool
  API; `tools/js/build_js.py` copies them into `js/packages/rachana/dist/` and the Python package and prints their sizes and
  SHA-256. **Rule (P1-3): the release notes of every release record both bundles' SHA-256.** At `28d01bf`: runtime
  `d0ced04fc29dd911c30aa11c8b8fd75b9952d8f4081e3e28cd01a52c5139d1bb` (361 KB Brotli), tools
  `b012b4111a5efb11a6c9a14eb6b6cd965a347e1bd1382da27524532d4a23c0cd` (381 KB Brotli); two clean builds give the same bytes.
- The view package reads no record by reflection: generated writers (`ViewRecords`) and the schema text generated at build time
  (`ViewModelSchemaText`), checked fresh by a test; ViewModel bytes unchanged (conformance, and 331 corpus Sutras built both ways).
- Runtimes agree: every conformance case byte-identical to the JVM in Node, Chromium, Firefox, WebKit and Python on V8
  (`--node`, `runners/run_browsers.py`, `python -m drishti_rachana.engine`); `conformance.Cases` is the one harness, no I/O.
- Python on V8 (W-1): `drishti_rachana.engine.Rachana` compiles and lints, evaluates, formats, builds views and edits (extra `v8`).
- Core: `exp`, `ln`, `log10` and the trigonometric functions through `CoreMath` (six fdlibm functions added); `NumberText.toDouble`,
  `CoreDecimal.round`, `internal.Bits`, `internal.RegexText`; the guard refuses `Math::`, `doubleValue()` and `BigDecimal.round`
  elsewhere. Three JVM results move by one unit in the last place (level 1.0 re-recorded, D15-4).
- One TeaVM file patched (`StatementRenderer`, Apache-2.0): its printer dropped the parentheses of `a * (b / c)` (D15-2).
- Re-measure (P1_RESULTS section 11): T1, T5 to T10 pass; T2 and T4 miss, for the owner (D15-5, D15-6).

## v0.10.0 (2026-11-21): the untangling

Steps A1 to A8b, A13, A14 and A7b are in (the binder moved and behind hooks, its API, Core's canonical writer, form expressions in
Rachana-EL). Not tagged: the tag waits for the owner (G1 gate). Proof: `./mvnw clean verify` green on JDK 21; conformance
`--jvm` 2,095 of 2,123 identical to the reference, the 28 differences each listed in `tools/split/known-differences.txt`, 0 verified
failing. API baseline changes since v0.9.0 to note: the binder packages (`bind`, `view`, `control`, `wire`), `Rachana.binder`/`views`,
`ViewBuilder`, `el.FormRules`, `RCH-5001`/`RCH-5002`, and the planned removals listed in the entries below.

- **A7b, form expressions in Rachana-EL**: `and`, `or` and `not` are Rachana-EL operators (DECISIONS PY1; `not` reads below the
  comparisons, as in Python); a form's rules, hints and `=` defaults are read by Rachana-EL's parser and evaluated by the `form`
  profile (`el/FormRules`): exact decimals with their written scale, `/` to 16 digits, `+` joining a text, empty values, three-valued
  `and`/`or`, a rule that cannot be told holds. `FormExpr` keeps its API; its own lexer and parser are gone. Every answer equals the old
  evaluator's (`FormRulesTest`, the old one kept in the tests); changed: the words of a syntax error, Rachana-EL's spellings read too,
  `_` separators taken out by the profile (DECISIONS A7b-1 to A7b-4, for review). Conformance: `el/python-words` (6 cases, unverified,
  known: the reference refuses the words); 2,095 of 2,123 identical to the reference, 28 known, 0 verified failing. The reference's
  `sutra` program is now `RefBridgeSutra.java` (the engine class path changes other kinds' answers). API: `el.FormRules`.
- **A14, the binder's API, writer and cases**: `rachana.binder(hooks, pivots)` and `rachana.views(hooks, pivots, tables, dates,
  budget)`: `ViewBuilder`, Core's view pipeline (controls, the date, panel sources through the `TableProvider`, map lookups, `when`,
  wired panels, strip, title, keys, controls and selects, screen grid, phone; a host's reference, mnemonic, provenance and timings left
  unset). `ViewJson` is the canonical writer: the conformance `sutra` kind (`JvmRuntime`, and the reference bridge over the host's
  engine) writes whole ViewModels with it, and the 5 views of the new `sutra/binder/panels` suite (harvested from the host's panel
  tests: chart kinds, drill levels and a timeline, tabs with a tree table, metrics, strip/keys/controls/selects) are byte-identical to
  the reference's Jackson output (verified). The driver checks `at` (JSON Pointers into the ViewModel). `patch` cases wait for `data:`
  (B1). The level replay (CG2) compares the cases a level recorded: cases added later and `unsupported` ones now answered are reported,
  not differences (3 sutra examples are now answered). Conformance: 2,112 of 2,117 identical to the reference, 5 known (the 2 of A1;
  3 Core-only Sutra examples the reference cannot read); 0 verified failing (one unverified example, `metric-over-a-list`, fails: its
  `sum($.sales, 'revenue')` is not a Core aggregate; the example `control-value-reaches-a-template` named a control kind `select` that
  does not exist, now `dropdown`). API baseline: `Rachana.binder`, `Rachana.views`, `ViewBuilder` and its `Request`.
- **A9, the aggregate kernel in Core**: the state and maths of the aggregates SPEC 5.7 and 5.8 list, and the list functions over
  them, moved here with their history from Drishti `c6bc1d1bc` (git filter-repo, `tools/split/a9-paths.txt`): `Builtins`, `Moments`,
  `MoreAggregates`, `Holistics`, `Comoments`, `Final`, `ListAggregates`, `ListAnalytics`, `ListGrouping`, now
  `com.ash.drishtiplatform.rachana.agg` (exported). Core's own contract `Aggregate` (start, add a columnar `Batch`, merge, finish, encode and decode
  with the engine's bytes, SQL state) and `Kind`; `Catalogue.of(name, …)` gives an aggregate by name; `CoreAggregates` is the first
  provider of every function table, so `sum`, `count`, `avg`, `min`, `max`, `median`, `percentile`, `distinct`, `wavg`, the variance
  family, the 32 statistics, the list analytics and `group(...)`'s grouping are computed by Core (the catalogue says `R`, source
  `Rachana Core`). What only a host computes stays with it and is refused in Core alone with the reason: the `_once` family,
  `measure`, `cell`, a model's measure-level functions (decision N7); the sketches and the `AggFunction` shells stay in the engine.
  The moved maths uses Core's own classes (A5's guard covers `agg/`; `CoreMath.hypot` added, equal to `StrictMath.hypot`). Results:
  16 aggregate cases that the reference refused now pass, seven determinism probes expect Core's values, and refusals that list
  the known functions now name the aggregates (56 known differences in all, 0 verified failing; 1,924 cases pass); level 1.0 written
  again (37 results). 855 unit tests (the moved `RachanaAggregatesTest`, `RachanaStatisticsTest`, `RachanaListAnalyticsTest`).
- **A13, the binder behind hooks**: the binder and its neighbours (Drishti's engine `bind`, `view`, `control`, `wire`, and the live
  `Frame` and `Patch` records) moved here with their history (84 commits, `tools/split/a13-paths.txt`) into
  `com.ash.drishtiplatform.rachana.{bind,view,control,wire}`, and every host type behind a hook: `LinkResolver` (which kind an id names, a kind's
  code), `TableProvider` (list, search, fetch, freshness; `computedId`), `Masker` (the viewer's masks and kinds), `PanelBinder` per
  profile kind (`links`, `provenance`), `PivotEngine` (a pivot panel's cells), `BusinessDays` (a request's business date and calendar),
  a label function; `BindHooks` holds them (`BindHooks.core()`: Core alone). Core's own `EntityRef`, `Entity` (with `Origin`),
  `EntityHit`, `AsOf`, `SourceFailures`, `Layout`, `PivotLimits`, `RelativeDates`. `BindContext` carries a `host` object Core never
  reads. The ViewModel records carry Core's `@Include` (Jackson's rules); `ViewJson` is Core's canonical writer (records in field order,
  the rules applied) and `MaskCount` and `ViewModelSchema` read it; the map cache is Core's `TtlCache` (no Caffeine). New codes
  `RCH-5001` (bad request) and `RCH-5002` (forbidden). Changed answers (for review): a panel too deep to evaluate names "the expression
  depth limit"; the ViewModel schema's `$id` is this specification's address. Host words in Core: still 2 files. Conformance
  byte-identical (2,110 of 2,112 identical to the reference, the 2 known; 0 verified failing); `BindHooksTest` and the 5 moved unit
  tests; the API baseline gains the four packages (104 types).
- **A5, the same bytes on every runtime**: Core no longer asks the JDK for anything whose answer differs between runtimes. Its
  own classes do it: `CoreMath` (an fdlibm port of `exp`, `log`, `log10`, `log1p`, `expm1`, `pow`, `tanh`, `atan2`, `sin`, `rint`
  and the saturating casts; equal to `StrictMath` on Java 21 bit for bit), `NumberText` (Core's one door between doubles and text;
  on the JVM Java's shortest round-trip printing and correctly rounded reading; the JavaScript build swaps in a same-named class),
  `CoreText` (upper and lower case, with the expansions and the final sigma, white space, strip and reversal by code point, from
  Java 21's Unicode 15.0 tables carried in Core), `CoreDecimal.sqrt` (whole-number arithmetic; equal to `BigDecimal.sqrt`), and
  `DateText` (English month and day names, and the `date` format's pattern printed by Core). `text(v, code)` prints Excel number
  codes with Core's own printer (`java.text` left Core; equal to the `DecimalFormat` it replaces for every code in its grammar,
  and two quoted texts side by side no longer print a stray quote). `String.format` is gone. The regular-expression budget is a
  count of steps, not a clock: `SafeRegex.Limits(maxPattern, maxProgram, maxInput, maxSteps)` (default 20 million steps) replaces
  `timeoutNanos` (planned; API baseline rewritten). The `date` format's `MMM` no longer follows the JVM's default locale, and
  `WorldRegions` no longer upper-cases with it. A guard (`CoreDeterminismGuardTest`) refuses these JDK calls anywhere else in Core,
  the binder moved by A13 included (its case mapping, strip, `rint` and number reading now go through Core's classes).
  Results: 17 conformance results move in the last place, all in the P2-1 list (`norm_s_dist`, `f_dist`, `binom_dist`,
  `hypgeom_dist`, `gamma_dist`, `npv`, `irr`, `mirr`, `rate`, `log`, `fisher`), listed in `tools/split/known-differences.txt`;
  the two determinism probes among them now expect Core's value; every other result is byte-identical (2,093 of 2,112 identical to
  the reference, the 19 known; 0 verified failing). Language level 1.0 (`compat/levels/1.0`, not yet released) was written again
  by `levels.py write 1.0`: 18 results (the 17, and `fisher_inv`, which had been recorded on Java 25) and the `fisher(0.5)` example.
  New tests: `CoreTextTest`, `CoreDecimalTest`, `DateTextTest`, `NumberCodeTest`, `SafeRegexBudgetTest`, the guard; 822 unit tests.
- **A7, the model and parser split along the Core/profile line**: each instance has a `Grammar` (`rachana.grammar()`, its parser
  `rachana.parser()`, its schema `rachana.schema(formats)`): Core's keys and kinds plus what its profiles add. A profile adds top-level
  keys (`SutraKey`: reader, the panels it brings, schema fragment), brings the profile panel kinds (`links`, `provenance`), the `kind`
  source form, `form.save` and a fragment resolver (`FragmentResolver`; Core's default is the folder library). What a profile key
  reads is kept in `Sutra.extensions()`; `match()` and `domain()` read it. `Entities.addTo(profile)` holds the entity additions
  (`match`, `domain`, `links`, `provenance`, kind sources, `form.save`) until the host's profile module takes them; Core alone reads a
  Sutra with none of them and refuses them (`RCH-2011`, `RCH-2021`, `RCH-2010`, `RCH-2058`); `setMatch` is refused without the `match`
  key. `new SutraParser()`, `new OpApplier()` and the editors' no-argument constructors are Core's grammar alone; the others take the
  instance's parser. Core `SutraStore` (`name@version`, newest wins, listeners). Removed (planned):
  `RachanaSchema.build(formats, kinds)`, now `build(formats, grammar)`; the schema's `$id` is `urn:rachana:schema:sutra:1`. Host words
  left in Core: 2 files (the limit messages' setting names, which change conformance words, and `signatures.yaml`). Conformance
  byte-identical to before (2,110 of 2,112 identical to the reference, the 2 known; 0 verified failing); `GrammarTest` new.
- **A6, registries per instance**: `Rachana.with(options, profiles…)` builds one instance (its own `FunctionTable`, compiler and
  cache, format table); `Profile.core()` and `Profile.named(name).functions(…).formats(…).calendars(…).build()`. Nothing is
  process-wide: `Functions.register` and `Calendars.use` are gone, providers are no longer found by `ServiceLoader` (a profile hands
  them over), and two instances in one JVM never see each other's functions, calendars or patterns. A profile cannot redefine a Core
  name (refused when the instance is built), nor can two providers give one name. `RachanaOptions.regexLimits` now reaches the text
  functions, per instance. A host whose functions come and go rebuilds and swaps its instance. The static `Functions` methods read
  the Core table (`FunctionTable.core()`). Conformance results byte-identical to before A6 (2,110 of 2,112 identical to the reference,
  the 2 known; 0 verified failing); 840 unit tests (`RachanaInstanceTest` new).
- **A1, errors**: `RachanaException` (code, words; message is the code and the words) and `RachanaCode` replace the host's exception
  and error codes; every code is `RCH-` with the number it always had (problems, editing refusals, evaluation and syntax errors,
  checked-mode refusals). A host maps them to its own by the number at its edge. The accepted options in an editing refusal are
  named sorted (they were in an unordered set's order, which changed between runs).
- **A8a, A8b, Core's own YAML and JSON**: `PositionalYamlReader` is now Core's own reader (no library, no regular expressions):
  the same tree, types, positions, issues and error texts as before (`tools/yaml-diff`: 168,923 inputs, every Drishti and
  Rachana YAML file, case texts, edge inputs and mutations; `PositionalYamlReaderTest` on 1,113 recorded vectors). New: an
  anchor or alias is an issue (`RCH-2033` in a Sutra). `Json` reads and writes JSON. Jackson and SnakeYAML leave the build.
  API: `PositionalYamlReader.read` throws the unchecked `YamlSyntaxException` (message, line, column) instead of an
  `IOException`; `Ops.parse` takes a plain JSON value and `Ops.toJson` returns maps and lists; `Signatures.parse` takes a
  plain value; `PNode.plain()` added. Conformance results byte-identical before and after.
- **A2, the value interface**: `com.ash.drishtiplatform.rachana.api.Node` (zero dependencies): kind, fields, elements, scalar value, masked and
  missing, path navigation, and Rachana's own nodes behind `Node.of`; the evaluator, the formats and the checker read only `Node`, so a
  host passes its own document type by implementing it (`ForeignNodeTest`), never by copying. The host's `DataNode`, `NodeType`,
  `PathWalker` left `hostcompat`; `ListValues` and `IdText` are now `com.ash.drishtiplatform.rachana.format`'s own.
- **A3, small dependencies out**: `SafeRegex` (the linear-time regular expressions) and `BusinessCalendar` are Core's own
  (`com.ash.drishtiplatform.rachana.el`); the date functions read business days through the `Calendars` hook (Core's calendars unless a host
  installs its resolver); the compiler's cache is Core's own LRU, so **Caffeine is gone**; the regular-expression caps are read
  from `rachana.regex.*` (they were the host's setting names). The temporary `hostcompat` package is gone.
- **A4, settings**: `RachanaOptions`, every setting of Core in one value (expression cache size and limits, the site and profile
  format files, the regular-expression caps), with `compiler()` and `formats()`; Core reads no system property any more (the
  regular-expression caps are plain defaults until A6 hands the options to each instance). Spring never moved.
- `tools/split/compare_results.py` and `known-differences.txt`: the proof of each split step against the reference bridge.

## v0.9.0 (2026-11-19): the compiler moves here

- **The compiler, with its history** (split step A10): Drishti's `compute/drishti-rachana` (and its earlier paths) at Drishti
  `main` `c6bc1d1bc`, less the profile part, extracted with `git filter-repo` from a fresh clone under a reviewed path allow-list
  (`tools/split/a10-paths.txt`), 138 commits kept; packages renamed `com.ash.drishtiplatform.framework.rachana` → `com.ash.drishtiplatform.rachana`; into
  `java/rachana-core`. Behaviour is unchanged.
- `rachana-core` builds and tests alone (JDK 21, a named module): 783 unit tests. The host types it still names are held in
  `com.ash.drishtiplatform.rachana.hostcompat`, and Jackson and Caffeine are allowed, each until a named step ([java/SPLIT_EXEMPTIONS.md](java/SPLIT_EXEMPTIONS.md)).
- `rachana-conformance`: `JvmRuntime`, the conformance runtime over this code; `rachana_conformance.py --jvm` runs it. Over all
  2,112 cases its results are **byte-identical** to the reference bridge over Drishti's jars of the same commit: 1,908 pass,
  74 unverified failing (recorded), 130 unsupported, **0 verified failing**.
- The format table and world regions come from the pinned Drishti Elements `2.4.0` data (`js/vendor/drishti-elements/2.4.0/data`).
- Guards: split exemptions and the host types read from `SPLIT_EXEMPTIONS.md` and fail when stale; host words in `rachana-core`
  counted and may only go down.
- Changes to the moved code, all without a change of behaviour: `Formats` no longer implements the host's Spring reload hook;
  `Signatures` reads its own module's resource first.

### Also in 0.9.0: the compatibility regime

- The customer-corpus export (`tools/regime/corpus_export.py`, `CorpusCompile.java`) and `compat/customers/drishti/2.9.11.i7a/`.
- `java/rachana-compat`: `CustomerCorpusTest` (CG3), `RecordedHost`, `FrozenCasesTest` (CG1), `ContractAppendOnlyTest` (CG4),
  `ReservedNamesTest` (CG6).
- **CG5 and CG2 skeletons**: `java/api-surface.txt` (1,661 lines: the public and protected API of `rachana-api` and `rachana-core`)
  with `ApiSurfaceTest`; `compat/levels/1.0/` (results of the JVM runtime at level 1.0 and the four generated definition files),
  `tools/regime/levels.py` (`write` once, `check` replays) and `LevelReplayTest`.
- `conformance/1/FROZEN.sha384` (pre-release), `compat/reserved-names.yaml`, `compat/promotions.yaml`, `compat/level-switches.yaml`.
- `tools/gate/drishti_gate.py` (CG8, dry run), `compat/forward-vectors/FILES.md` (CG7).
