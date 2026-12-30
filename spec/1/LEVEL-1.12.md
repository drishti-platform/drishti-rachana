<!-- Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../LICENSE-SPEC.md. -->
# The Rachana specification, `rachana: 1`: language level 1.12, the `code` profile (code panels)

**Normative.** This file is part of [the Rachana specification](SPEC.md): section 2.20 of its document model, kept in a file of its own so
that each file stays readable. Every convention, section number and code of SPEC.md holds here; "2.18.x" names a section of
[LEVEL-1.10.md](LEVEL-1.10.md), "2.19.x" one of [LEVEL-1.11.md](LEVEL-1.11.md), "2.20.x" one of this file. It is written against the
**GenUI L3 contract 1.0**, which is binding and which this level may not widen: its four machine files are copied byte for byte into
[l3-contract/](l3-contract/) (`declaration-1.schema.json`, `messages-1.schema.json`, `http-1.schema.json`, `render-vocabulary-1.json`) and
"contract 6.2" names a section of that contract. Its own machine forms are [sutra-1.12.schema.json](sutra-1.12.schema.json) and
[viewmodel-1.12.schema.json](viewmodel-1.12.schema.json) (2.20.10); its cases are the level 1.12 suites of `conformance/1/` (2.20.12).

### 2.20 Level 1.12: the `code` profile [since 1.12]

Level 1.12 adds one **host profile**, named `code`, with one panel kind: **`kind: code`**, a panel of a page of an application whose content
is drawn by a generated script (the **bundle**) running in a dedicated worker inside a sandboxed frame on another site. The Sutra declares
everything the bundle may touch (what it reads, the state it reads and writes, the events it sends, the actions it may ask for), and wires
the panel to the rest of the application with ordinary effect lists, so that a reviewer reads the whole capability in the Sutra. The bundle
draws through the closed render vocabulary of the contract and asks through its bridge; the server decides every read and request from the
**stored declaration** (2.20.6), never from the message. This level adds no code to Rachana: it adds the declaration and its checks.

- **A host without the profile** answers `RCH-2060` with words that name it ("'code' is a kind of the profile 'code' (a panel drawn by
  generated code in the sandbox); this host has not loaded it"), for a Sutra that declares 1.12 or later.
- **A host with the profile, a Sutra below 1.12**: `kind: code` is `RCH-2008` with the usual words (2.1 rule 4).
- **Nothing here changes a Sutra of level 1.0 to 1.11**: the same text gives the same compile result, byte for byte (the reading proof is
  2.20.11). Every name of this section has `since: 1.12` and the profile `code`.

**Who turns it on.** The host loads the profile only where it may offer code panels: in Drishti, `drishti.genui.layers` holds `code`, the
sandbox origins are set and the sandbox reports healthy (contract section 8). A layer that is off is absent from the language card the
tools hand the model (2.20.8) and from the compile (`RCH-2060`). Rachana only reports which profiles a document uses.

**The ladder.** A code panel is the escape hatch, never the product: Core first, then an offered element (2.19), then code. A code panel
writes why no element serves (`why:`, required, kept in the audit and shown to the reviewer), and the generated path refuses one where Core
or an offered element covers the need (`RGK-212`, 2.20.9).

#### 2.20.1 A code panel [since 1.12]

```yaml
rachana: 1.12
sutra: curve-page
version: 1
app: curves
title: { id: "'Curve'" }
state:
  picked: { type: text }
  bump:   { type: number }
data:
  curve: { table: curve_points, key: TENOR }
panels:
  - id: curve-editor
    kind: code
    title: Curve editor
    bundle: "sha256:3f1c0d2a9b8e7f6a5d4c3b2a1908f7e6d5c4b3a29180f7e6d5c4b3a291807f6e"
    why: "Drag points of a curve with the pointer; no element and no Core kind offers it"
    alt: "Curve editor: the points of the curve as a table below"
    reads: { points: curve }
    state: { in: [ picked ], out: [ bump ] }
    emits: { point-moved: { tenor: text, value: number } }
    actions: [ curves.propose-shift ]
    on:
      point-moved: [ { set: { state: picked, to: "event.tenor" } }, { refresh: { data: [ curve ] } } ]
```

**Grammar.** A panel `kind: code` takes these keys and no other (`RCH-2180`, `expected` naming them):

| Key | Req. | Type | Meaning | Stored as (contract 6.1) |
|---|---|---|---|---|
| `id` | yes | text matching `[a-z][a-z0-9-]{0,39}` (narrower than a Core id: the contract's) | the panel | `id` |
| `kind` | yes | `code` | | `kind` |
| `bundle` | yes | `sha256:` and 64 lower-case hex digits | the one script, named by the SHA-256 of its bytes (contract 6.3) | `bundle` |
| `why` | yes | plain text, 10 to 300 characters (not a template) | why no Core kind and no element serves | `why` |
| `alt` | yes | plain text, 3 to 300 characters (not a template) | the text alternative: drawn on every refusal or stop, read by assistive technology, printed | `alt` |
| `reads` | | mapping local name (`[a-z][a-z0-9-]{0,39}`) → `data:` entry id, at most 8 | what `drishti.read(name)` may read (2.20.3) | `reads` (`{}` when absent) |
| `state` | | `{in?, out?}`: lists of state ids, `in` at most 16, `out` at most 8 | what `drishti.state.get` may read (`in` and `out`) and `set` may write (`out`) (2.20.3) | `state {in, out}` (`[]` each when absent) |
| `emits` | | mapping event (`[a-z][a-z0-9-]{0,39}`) → `{field: text \| number \| boolean \| date}`, at most 8 events of at most 12 fields | what `drishti.emit` may send (2.20.3) | `emits` (`{}` when absent) |
| `actions` | | list of action names, at most 4 | what `drishti.request` may ask for (2.20.3) | `actions` (`[]` when absent) |
| `on` | | mapping emitted event → effect list | the wiring (2.20.3) | `on` (left out when absent) |
| `title`, `description`, `area`, `order`, `section`, `span`, `height`, `collapsible`, `when`, `requires` | | as for every panel (2.3, 2.8 item 8) | the panel's frame and place; `height` is grid rows, the painter's slot (the frame's own height stays between the host's `minHeight` and `maxHeight`, set by the bundle's `size`) | not stored |

On a code panel the keys `emits` and `actions` have the meanings above; the common panel key `emits` (wiring) and a header's `actions`
(buttons, 2.8 item 6) are not offered on it. The keys `key`, `code`, `icon`, `phone`, `refresh`, `props`, `data`, `bind` and every Core kind
option are refused (`RCH-2180`).

#### 2.20.2 Where a code panel may sit [since 1.12]

1. **Only in a page of an application** (2.18.2): the host mounts it by application, version, page and panel, and its `actions` and `on`
   are checked against the application. In a Sutra that declares no `app:`: `RCH-2180`.
2. At the **top level** of the page's `panels` (a panel the page's `layout.tabs` shows as a tab included: contract 6.2 rule 1's "tab") and
   in a **`group` without `each`** (with the keys a panel in a group takes, 2.11.3). **Not** in an overlay, the panels of a flow step, a
   `group` with `each` or a `tabs` panel (both repeat their panels per element), a fragment (one place to review a code panel: the page), or
   another code panel (it holds no panels): `RCH-2180`.
3. At most **three** code panels in a page, counted after `when` is ignored (the language limit, contract O13; a site's
   `drishti.genui.code.panels-per-page` lowers it for the host, and the host library counts again at run time): the fourth and every later
   one is `RCH-2189`.

#### 2.20.3 The declaration and its checks [since 1.12]

Each part names what the page already holds; nothing in a declaration creates a table, a state, an event or an action.

- **`reads`** (`RCH-2183`): each value is the id of an entry of the page's `data:` (2.4) whose source is a server `table:` (the bridge reads it
  a page of rows at a time, through the services every screen uses: rights, row rules, masks). An entry that is `rows:`, `record:`, `url:`, a
  live table or a `what-if` is refused, as is an id the page does not have, a local name that does not match its pattern, or more than 8.
- **`state`** (`RCH-2184`): each id is a state of the page (2.8) or of the application (2.18.1), named by its bare id; an id that both hold
  is refused as ambiguous. Its type is `text`, `number`, `boolean`, `date` or `list` (contract 5, the bridge's types). An id in both `in`
  and `out` is refused (write it once, in `out`: an `out` id is readable too); so is an id written twice in one list, or more than allowed.
- **`emits`** (`RCH-2185`): event names match `[a-z][a-z0-9-]{0,39}`; each field's type is `text`, `number`, `boolean` or `date`; at most 8
  events and 12 fields an event. An emitted event is the panel's own trigger, not an application event (2.18.3.4).
- **`actions`** (`RCH-2186`): each name is in the application's `actions:` (2.18.9) and is a contract of mode `write` (a `compute` contract is
  a what-if entry's, 2.18.8); at most 4, none twice. The bundle may only ask: the host draws the confirmation with the server's words, on a
  real gesture of the person, and the server checks the input again (contract 4.2, 5).
- **`on`** (`RCH-2187`): each key is an event of `emits`; each effect is **`set`, `refresh` or `fire`** (contract 6.2 rule 3) with the rules
  of its level (2.8 item 4, 2.18.3.3, 2.18.3.4), and a `when`; `event.<field>` reads the emitted detail, typed as `emits` declares it (an
  undeclared field, `event` alone, or any other effect: `RCH-2187`). Every other gesture (go, submit, host, export, copy, notify, open, close,
  toggle, clear) is the page's, wired to Core panels the reader sees.

#### 2.20.4 Output taint (contract 6.2 rule 4, case W9) [since 1.12]

Whatever the bundle produces is **tainted**: it may feed the page's own logic and the server's checked paths, never leave through an address.

**Tainted values.** Every `state.out` id of a code panel (the state itself, wherever it is read); every `event.<field>` in a code panel's
`on:`; and, transitively: a state that a `set` writes from a tainted value; a `let` (2.7) that reads a tainted value; an application state
written from a tainted value in any page (by `checkApp`, 2.18.1); a `fire` payload field filled from a tainted value, and therefore that
event's `event.<field>` in every page that hears it (by `checkApp`). An expression or a template is tainted when it reads a tainted name.

**Where a tainted value may go:** `set`, `fire`, `refresh`; a data entry's arguments and `where` (the server reads them as filters); the
input of a `host:` action (the server validates it); `go` to a page of the application and its `args`; a title, a label, a cell, a `notify`
and every other plain text and value a Core panel or an element panel shows.

**Sinks it may never reach** (`RCH-2188`, at the sink): a route link (2.11.8) or its arguments, on a column, a cell or a breadcrumb; a
picture's handle or source (2.11.7); an option of a module's host kind (2.11.14: the compiler cannot know which of its options is an address);
the text of a `prose` or `markdown` panel (a painter turns Markdown into links); the text of `copy` (2.18.3.6); the file name of `export`
(2.18.3.5); and any target or address a later level adds unless that level says otherwise. (An element's `x-host` places are never written at
all, 2.19.3.)

`checkApp` reports a sink reached through another page once, in the file of the sink, with the path of the sink.

#### 2.20.5 What the bundle may do [since 1.12, informative]

The bundle is one classic worker script (contract 6.3) that uses the `drishti` object only (contract 3): `h`, `render`, `measure`, `focus`,
`ready`, `size`, `read`, `state`, `emit`, `request`. The hygiene check of a bundle, `check_code`, refuses what contract 6.4 lists and answers
the codes `RCH-2190`..`2199`; it is one implementation both backends call, and it reads the declaration this level stores. Those codes are a
bundle's, not a Sutra's: they never appear in a compile's problem list. A host publishes a bundle only with a `check_code` pass for the
panel's stored declaration.

#### 2.20.6 The stored form [since 1.12]

The compile gives, beside the view, the **stored form** of each code panel: the object of `l3-contract/declaration-1.schema.json` ›
`codePanel`, which the server stores, compares, hashes for approval and serves; the review's capability diff is the diff of this form. Two
spellings of one panel store the same bytes:

1. Keys absent in the Sutra are written empty: `reads: {}`, `state: {in: [], out: []}`, `emits: {}`, `actions: []`; `on` is left out
   when the Sutra writes none; `height` is never written by this level.
2. The layout keys (`title`, `span`, `height`, …) are not stored.
3. The `state` lists and `actions` are sorted by code point (their order means nothing); mapping keys are sorted by code point at every
   depth; the effect lists of `on` keep their written order.
4. Each effect of `on` is stored as the effect's mapping as written, with its expressions and templates as written.
5. The bytes are the canonical JSON of FORMAT 8 (keys in the order of rule 3, no space, UTF-8, numbers in FORMAT 9's form); the
   **declaration hash** is `sha256:` and the lower-case hex SHA-256 of those bytes.

A declaration with a key outside the schema is refused, never ignored (`RCH-2180`, contract I23). Conformance: a `problem` case expects
`declarations`, the stored form by panel id (CONFORMANCE 5.8).

#### 2.20.7 Compile result: ViewModel contract 1.12 [since 1.12]

A code panel is a host kind's panel in the view (2.11.14): `PanelView.kind` is `host` and `PanelView.data` is `HostPanel {kind: "code",
options: {}, alt, on?}`, `alt` as written and `on` its effect lists (the event's detail filled in when it fires, as for an element). Appended
to contract 1.11 by the same rules (`x-since: "1.12"`):

| Field | Where | What |
|---|---|---|
| `HostPanel.why` | after `bind` | the panel's `why`, for the host's bar ("What it may do") |

Its place is `PanelView.span` and `PanelView.height` as for every panel. **The view never carries** the bundle's text, the frame's address or
token (they exist only in the `mount` answer of the server, contract 2 rule 2), the declaration's `reads`, `state`, `emits` or `actions` (the
host library learns them from the same answer), or any row the bundle reads. The painter mounts the panel with `DrishtiSandbox.mount(box,
{app, version, page, panel, store, effects})` from `ViewModel.app` and the panel's id, hands it the page's state store, and runs the panel's
`on` list when the host library calls `effects(event, detail)` (contract 2 rule 6).

**Older painters.** A build for a painter of contract 1.11 or below cuts `HostPanel.why`; such a painter has no kind registered under
`code` and draws `alt` as muted words (2.11.14). Nothing runs.

#### 2.20.8 The language card [since 1.12]

The tools' `get_language` card lists the `code` profile (the kind, its keys, the bridge, the limits) only when the host would load it for
this person: the layer is on, the sandbox is available (`status.ok`) and the person holds `genui:code` (contract addendum A1). Otherwise the
card leaves the profile out entirely; it never shows it as "off".

#### 2.20.9 Generated Sutras: the ladder and the refusals [since 1.12]

A generated page of an application may hold a code panel only through the host's own check, which adds to 2.12.1 and 2.19.10:

| Code | Refusal | At |
|---|---|---|
| `RGK-212` | **the ladder**: a code panel where Core or an offered element covers the need. Decided from the bundle's `check_code` report: a bundle that lists no input event (`on` in `h` props), no `capture`, no `canvas` and no `measure` draws without interaction, and is refused with the Core construct its `reads` suggest (one `rows` read: `table` or `grid`; several, or none: Core panels or an element) | the panel's `bundle` |
| `RGK-213` | a code panel in a generated page whose author does not hold `genui:code` | the panel's `kind` |
| `RGK-214` | the `code` layer switched off for this person, or the sandbox not available (as 2.19.10) | the panel's `kind` |

Every other rule of the generated path holds: `RGK-203` for an action not offered to the person, `RGK-202` for the site's limits (code
panels a page and an application), and a generated code panel is ephemeral and seen only by its author until a person with `code-approver`
approves it (four eyes always; contract addendum A1).

#### 2.20.10 The machine forms [since 1.12]

| File | Normative for |
|---|---|
| [sutra-1.12.schema.json](sutra-1.12.schema.json) | a code panel as written (2.20.1) |
| [viewmodel-1.12.schema.json](viewmodel-1.12.schema.json) | contract 1.12's addition (2.20.7) |
| [l3-contract/declaration-1.schema.json](l3-contract/declaration-1.schema.json) | the stored form (2.20.6), byte for byte the contract's; a guard compares the four contract files by hash with the contract's own copies |

The first two are transitional, as for 1.10 and 1.11. Rachana-EL is unchanged; 4.3 gains the row "`event.<field>`: in a code panel's
`on:` (2.20.3), the field `emits` declares".

#### 2.20.11 Why no earlier Sutra changes meaning (the reading proof) [since 1.12]

| Addition | What an earlier document holds there | Why its meaning cannot change |
|---|---|---|
| a panel `kind: code` | refused (`RCH-2021`: no Core kind, no host kind and no `el.*` kind is named `code`) | read only with the profile at 1.12; below 1.12 `RCH-2008`; the `expected` lists of `RCH-2021` at lower levels do not change |
| the keys `bundle`, `why`, `reads`, `state`, `alt` on a panel | refused on every Core kind (`RCH-2023`), on a host kind (`RCH-2011`) and on an element panel (`RCH-2160`) | taken only on a code panel |
| `emits` and `actions` on a code panel | the common key `emits` and header `actions` on every other panel | only a code panel reads them with the meanings of 2.20.1; on every other panel they keep theirs |
| the common key `code` (a header tag) | unchanged | a code panel does not take it; the word `code` as a key keeps its meaning on every other panel |
| output taint (2.20.4) | no earlier Sutra has a code panel, so nothing in it is tainted | the rule refuses only documents that hold a code panel |
| codes `RCH-2180`..`2199` | unused (6.2) | new codes; no code changes meaning |

**Against reserved.yaml.** No token and no function: nothing leaves `tokens` or `names`, `defined` gains nothing. **Against 1.11.** An element
panel never sits inside a code panel and a code panel never inside an element (neither holds panels); `el.*` kinds inside a code panel are
not designed (s15-plan 7.1).

#### 2.20.12 Codes and conformance [since 1.12]

The range `RCH-2180`..`2199` is the `code` profile (6.2 gains the row): `2180`..`2189` the compile's, `2190`..`2199` `check_code`'s
(contract 6.4; `2197`..`2199` reserved there). Each code has one meaning.

| Code | Meaning |
|---|---|
| `RCH-2180` | a code panel that cannot stand or sits where it may not: a key it does not take, a Sutra that is not a page of an application, an overlay, a flow step, a `group` with `each`, a `tabs` panel, a fragment (2.20.1, 2.20.2, 2.20.6) |
| `RCH-2181` | `bundle` missing or not `sha256:` and 64 lower-case hex digits (2.20.1) |
| `RCH-2182` | `why` or `alt` missing, not plain text, or outside its length (2.20.1) |
| `RCH-2183` | `reads` that cannot stand (2.20.3) |
| `RCH-2184` | `state` that cannot stand (2.20.3) |
| `RCH-2185` | `emits` that cannot stand (2.20.3) |
| `RCH-2186` | `actions` that cannot stand (2.20.3) |
| `RCH-2187` | `on` that cannot stand: a trigger not emitted, an effect other than `set`, `refresh`, `fire`, an `event.<field>` not declared (2.20.3) |
| `RCH-2188` | a tainted value at a sink (2.20.4) |
| `RCH-2189` | more code panels in the page than allowed (2.20.2) |

**One node, one code.** A code panel refused where it sits (`RCH-2180`) is not checked further; a declaration part refused as a whole is not
checked inside. Every other code named here keeps its meaning (`RCH-2008`, `2012`, `2021`, `2060`, `2101`, `2145`, `2147`, `2154`).

**Conformance.** The cases are in `conformance/1/`, each file `since: "1.12"` and `profile: [core, code]` (a host without the profile is a
`core` case). A case gives the application and its action contracts as the 1.10 cases do (`files`: `<name>.app.yaml`, `actions.yaml`):

| Suite | What it pins |
|---|---|
| `problem/level-1-12-code` | the keys, the declaration parts and their refusals, placement, the panel limit (2.20.1–2.20.3) |
| `problem/level-1-12-taint` | every sink of 2.20.4, directly, through a `set` chain and through a `let`; the places a tainted value may go |
| `problem/level-1-12-stored` | the stored form: `declarations` by panel id; two spellings, one form (2.20.6, contract I21) |
| `problem/level-1-12-levels` | `kind: code` below 1.12 (`RCH-2008`), the code panel's keys on a Core kind (2.20, 2.20.11) |
| `problem/level-1-12-no-profile` | a host without the profile (`RCH-2060`); a `core` case |
| `sutra/level-1-12/code` | the view of a code panel: `HostPanel {kind: code, options: {}, alt, on, why}`, nothing of the bundle (2.20.7) |

The generated-path refusals (`RGK-212`..`214`) are in `spec/1/genui/generated-layers-cases.json`, shared by the kit and a Drishti server; `RGK-212` is the `ladder` of `check_code`'s report. Cross-page taint
(through an application event or application state) is `checkApp`'s and is pinned by the `app` cases when the compiler records them (open
question 9).

#### 2.20.13 Open questions for gate GA

Each with the recommendation this text follows today.

1. **Application state in `state:`.** The contract's id pattern has no dot, so `app.state.desk` cannot be written; this text names
   application state by its bare id and refuses an id both page and application hold. *Recommendation:* keep for 1.12; if the ambiguity
   rule proves awkward, a contract minor allows the prefix `app.` in the pattern.
2. **`height`.** The contract's stored `height` (pixels, 60–2000) collides with the common panel key `height` (grid rows). *Recommendation:*
   the Sutra never writes the stored `height` at 1.12 (the server answers `mount` with its default and the bundle sets `size`); the common
   key keeps its meaning. GA may name a surface key (`frame-height`) later if authors ask.
3. **`emits` and `actions` change meaning on a code panel** (the common `emits` is wiring; a header's `actions` are buttons). They are the
   contract's names. *Recommendation:* keep the contract's names; a code panel takes neither common meaning (2.20.1).
4. **`reads` only from server `table:` entries.** *Recommendation:* keep (the bridge reads through the server's services; literal rows can be
   handed to Core panels, and a live table to a `live` panel).
5. **A code panel in a fragment** is refused. *Recommendation:* keep for 1.12 (the reviewer reads one page; a library cannot pin a bundle).
6. **The taint rule narrows "text Core panels show"** for `prose` and `markdown` text (contract 6.2 rule 4 allows text): a Markdown link
   built from a tainted value would be an address. *Recommendation:* treat them as sinks (stricter than the contract, so no contract change);
   GA confirms.
7. **Every option of a 1.4 host kind is a sink.** *Recommendation:* keep (conservative) until host kind manifests mark their address options,
   as Elements does with `x-host`.
8. **`RGK-212` is decided from `check_code`'s report** (no input, no canvas, no measuring). *Recommendation:* adopt, and the bundle checker reports those
   four facts; the generation evaluation reports how often it fires on the golden L3 application.
9. **Cross-page taint** (application state, events) is `checkApp`'s. *Recommendation:* `checkApp` carries it; the `app` cases for it are
   written with the compiler (the compiler build of this level), since an `app` case's expected answer depends on the order `checkApp` reports in.
10. **check_code codes in language-tables.yaml.** `RCH-2190`..`2196` are a bundle's, not a Sutra's. *Recommendation:* the bundle checker build lists them under
    their own heading (`bundleCodes`) so ProblemCodesTest sees them; this level lists `2180`..`2189` only.
11. **Canonical JSON for the declaration hash** (2.20.6 rule 5) uses FORMAT 8. *Recommendation:* the server store hashes the same bytes (one helper in
    Java used by both); GB checks it.
12. **`alt` and `why` are plain text**, not templates: a reviewed capability must not change with data. *Recommendation:* keep.
13. **The panel limit counts code panels written, `when` ignored.** *Recommendation:* keep (a static count the reviewer can see; the host
    library counts mounts again at run time).
14. **"A tab" in contract 6.2 rule 1.** A Core `tabs` panel always repeats its panels per element of `each`, so it is a repeated panel; the
    only static tab is a panel the page's `layout.tabs` shows. *Recommendation:* read the contract's "tab" as `layout.tabs` (2.20.2); GA
    confirms, and the lead corrects the contract's wording in one line if wanted.
