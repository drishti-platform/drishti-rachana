<!-- Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../LICENSE-SPEC.md. -->
# The Rachana specification, `rachana: 1`: language level 1.10, applications

**Draft.** Not in force: no runtime reads level 1.10 yet, and every name, code and shape here may change before the level ships. The section
"Draft notes" at the end is removed before release.

**Normative once released.** This file is part of [the Rachana specification](SPEC.md): section 2.18 of its document model, kept in a file of
its own so that each file stays readable. Every convention, section number and code of SPEC.md holds here; "2.8 item 4" names a section of
SPEC.md, "2.11.5" a section of [LEVEL-1.4.md](LEVEL-1.4.md), "2.18.x" a section of this file. Its examples as files, with the answer each
must give, are in [vectors/1.10-draft/](vectors/1.10-draft/).

### 2.18 Level 1.10: applications [since 1.10]

Level 1.10 lets a set of Sutras be **one working application**: several pages, the navigation between them, values the pages share, events
one page sends another, wizards and workflows whose status the server keeps, tables and grids that send changes, and what-if screens whose
answers the server computes. It adds no code and no second way to draw: every page is still a Sutra, painted by the one painter.

**The split that every item keeps** (2.11): the host owns its chrome, its addresses and every decision; a Sutra and an application document
only **ask**. The server computes, checks and stores; the painter draws, holds what the reader types until it is sent, and hands every effect
that leaves the page to its host. Nothing in this level lets a document write a figure, reach a table it was not given, or run a host action
the host did not offer.

**What is new.** One document kind (the application document, 2.18.1); one top-level key of a Sutra (`app:`, 2.18.2) and one of a page of
an application (`on:`, 2.18.4); the six effects the effect list reserved since 1.2 (`go`, `submit`, `refresh`, `fire`, `export`, `copy`,
2.18.3); one panel kind (`flow`, 2.18.5); keys added to existing constructs (a route link's `page`, 2.18.3.1; a form rule's `when` and a
field's `when`, 2.18.6; a form's `action` and `optimistic`, and `form:` on a `grid`, 2.18.7; a data entry's `what-if`, 2.18.8); and the codes
`RCH-2140`..`2154` (2.18.13). Every name of this section has `since: 1.10`.

**Nothing here changes a Sutra of level 1.0 to 1.9**: the same text gives the same compile result, byte for byte (7.2 rule 2; the reading
proof is 2.18.14). A name of this section in a Sutra that declares a lower level is `RCH-2008` with the usual words (2.1 rule 4), with one
exception kept for the conformance suite's sake: the six effects of 2.18.3 stay `RCH-2023` below 1.10 with the words they have today ("the
effect 'go' comes with a later step of the effect list"), because the suite pins that answer (`problem/state`).

**One way per job.** Where an earlier level already says a thing, this level reuses it and says so: an overlay is still the dialog of a
page (2.11.5); a selection is still `select` and `row-click` with state (2.8, 1.3); a form's draft, its rules and its answer are still the
form's (2.8 item 5, 2.11.13, `FormAnswer`); a row's buttons are still `row-actions` (2.11.10); a host action is still `host:` (2.8 item 4),
now checked against the action's published contract (2.18.9); a page's arguments are still `args:` (2.11.1); live data is still level 1.5's
live entries.

#### 2.18.1 The application document [since 1.10]

An **application document** is one YAML document in a file named `<name>.app.yaml`. Its header key is `app:` in the place of `sutra:` (as a
fragment's is `fragment:`, 2.5), so the kind of a file is read from its header, never from its name alone. It describes what the application
is made of and what it asks of the host; it holds no panel.

```yaml
rachana: 1.10
app: limit-breaches
version: 1
title: Limit breaches
doc: { summary: "Find a limit breach, look into it, propose an action and have it approved." }
requires: [ limits.read ]
start: list
pages:
  list:    { sutra: breach-list@1, title: Breaches }
  detail:  { sutra: breach-detail@1, title: Breach }
  act:     { sutra: breach-action@1, title: Propose an action, requires: limits.propose }
  approve: { sutra: breach-approval@1, title: Approvals, requires: limits.approve }
nav:
  - { label: Work, entries: [ { page: list }, { page: approve, label: "Waiting for me" } ] }
state:
  desk: { type: text, remember: user, doc: "The desk the reader works on" }
events:
  breach-changed: { id: text, status: text }
actions: [ limits.propose-action, limits.approve, limits.reject ]
```

**Grammar.** The keys, in any order after `rachana:`:

| Key | Req. | Type | Default | Meaning |
|---|---|---|---|---|
| `rachana` | yes | `1.10` or later | | the level (2.1 rule 4); an application document below 1.10 is `RCH-2008` |
| `app` | yes | text matching `[a-z][a-z0-9-]{1,63}` | | the application's name (`RCH-2020`); `name@version` identifies it |
| `version` | | integer 1..2³¹−1 | `1` | as a Sutra's |
| `title` | | template over the application's state | the name | what the host's chrome calls it |
| `doc` | | mapping | | the doc block (2.9); `summary` required for an application a library or a pack ships (`RCH-2055`) |
| `requires` | | list (≤ 8) of permission names | `[]` | what a reader must hold, every one, to open the application at all (2.8 item 8: a dotted name) |
| `pages` | yes | mapping id → page (1 to 40) | | the pages (below) |
| `start` | | a page id | the first page written | the page the application opens on |
| `nav` | | list (≤ 12) of sections or entries | every page, in written order | the navigation the host draws in its own chrome (below) |
| `state` | | mapping id → `{type, default?, remember?, doc?}` (≤ 40) | `{}` | values every page of the application shares (below) |
| `events` | | mapping name → payload (≤ 16) | `{}` | the events a page may send the others (2.18.3.4) |
| `actions` | | list (≤ 64) of action names | `[]` | the action contracts the application uses (2.18.9); a page names no other |
| `libraries` | | list of `name@major` | `[]` | as a Sutra's (2.5); the pages' own `libraries:` must be among them |

A page is `{ sutra, title?, args?, requires?, icon? }`: `sutra` the page's Sutra as `name@version` (resolved by the host's resolver, as a
fragment is, never by an address); `title` a template over the application's state (default: the page Sutra's `page.title`, then its title);
`args` fixed values of the page's own arguments, a mapping name → literal (the page reads them as `args.<name>`, 2.11.1, and a link cannot
change them); `requires` one permission (a reader without it does not see the page in the navigation, and a request for it is refused,
`RCH-5001`); `icon` an icon name (2.11.7). A page id is written as a state id is (2.8 item 1).

A **nav entry** is `{ page, label?, icon?, args?, when? }`: `label` a template (default: the page's title), `args` values for the page's
arguments as expressions over the application's state, `when` an expression over the application's state (false: the entry is left out). A
**nav section** is `{ label, icon?, entries }` with 1 to 12 entries and no section inside it. Every expression and template of an application document reads only
the application's state, as `app.state.<id>` (no `$`, control, row or argument: `RCH-2101`). A page no entry names is still a page of the
application (a detail page reached by `go`); the host decides how it draws the navigation (a rail, tabs, a menu) and its addresses.

**Application state.** `state:` has the shape of a Sutra's (2.8 item 1) plus `remember`: `session` (default: kept while the reader's
sign-in lasts, across the application's pages) or `user` (kept for the reader by the host's view-state store, across sign-ins). An id is
read in every page as `app.state.<id>` and written by the effects of 2.8 item 4 naming `app.state.<id>` as their state (2.18.2). The ids of
the application's state and of a page's own `state:` are separate names (`state.<id>` and `app.state.<id>`), so one never hides the other.

**The bind and the host.** The host reads the application document through its `AppResolver` (memory, a folder, a library or a pack; never
the network), checks it, and builds its navigation from it **per reader**: a page whose `requires` the reader lacks is not offered, a nav
entry whose `when` is false is left out, and an application whose `requires` the reader lacks is not offered at all. The host keeps the
application state per reader (per sign-in for `session`) and hands the values the page reads to each bind, as `app.state.<id>=<text>`
(beside `state.<id>`, 2.8 item 3); a value that does not fit its type is ignored and the default stands.

**Compile result.** `compileApp` gives an `AppView` (contract 1.10) for the host's shell: `{name, version, title, start, pages: [AppPage {id,
sutra, title, args?, requires?, icon?}], nav: [NavSection {label?, icon?, entries: [NavEntry {page, label, icon?, args?}]}], state:
[AppStateDecl {id, type, default?, remember}], events: [{name, payload}], actions: [names]}`, texts rendered for the reader and every entry the
reader may not use already left out. A page's own compile result is a `ViewModel` as always (2.18.2).

**The whole-application check.** `checkApp` reads the application document **and every page it names** and answers the problems of each
in one list (each problem's `path` starts with the file it is in). Beyond each file's own checks it holds: every page resolves (`RCH-2141`);
every page's Sutra declares `app:` with this application's name, at the application's level (`RCH-2141`); each page's fixed `args` are
arguments the page declares, of their types (`RCH-2141`); every `go` and page link names a page of the application with arguments the target
page declares and the types they have, and gives every argument the target requires that the application does not fix (`RCH-2144`); every
event a page listens to is one some page fires (warning `RCH-2145`); every action a page names is in `actions:` (`RCH-2154`).

**Errors.** `RCH-2140` an application document that cannot stand: a key of a screen (`panels`, `controls`, `data`, `strip`, `layout`,
`overlays`, `page`, `args`, `let`, `functions`, `keys`, `phone`, `refresh`) in it, no `pages`, more than 40 pages, a `start` that is not a
page, or `app:` and `sutra:` in one file. `RCH-2141` a page entry that cannot stand (its `sutra` is not `name@version`, it does not resolve,
a key it does not take). `RCH-2142` a nav entry or section that cannot stand (a page it names is not one, a section inside a section, more
entries than allowed). `RCH-2143` application state that cannot stand (a `remember` word outside `session` and `user`; the shape rules of 2.8
item 1 keep their codes: `RCH-2023` a type, `RCH-2020` a default, `RCH-2012` more than 40). `RCH-2130` `app:` as a header in a fragment, a
block or a library's fragment file. `RCH-2024` a page id or event name written twice; `RCH-2011` an unknown key.

#### 2.18.2 A page of an application: `app:` in a Sutra [since 1.10]

**Grammar.** A Sutra's top-level `app: <name>` says it is a page of the application of that name. It is the only place membership is
written: an application document lists its pages, and each page names its application, and `checkApp` holds the two together (2.18.1).

**What it opens.** In a Sutra that declares `app:` and only there:

1. `app.state.<id>` reads the application's state in any expression (a field named `app` is then read as `$.app` or `@.app`, as for
   `state`, 2.8 item 2); an id the application does not hold does not compile (`RCH-2101`, naming the ids it holds). A function's body and a
   typed fragment may not read it (`RCH-2101`, `RCH-2117`), as for `state`.
2. The effects `set`, `toggle` and `clear` (2.8 item 4) take `app.state.<id>` where they take a state id: `set: { state: app.state.desk, to:
   "@.desk" }`. A state the application does not hold is `RCH-2020`, as for a screen's.
3. The effects `go` and `fire` (2.18.3), a route link's `page` (2.18.3.1) and the page's `on:` (2.18.4).
4. `host:` names only actions in the application's `actions:` (2.18.9).

The page is otherwise an ordinary Sutra: it keeps its `args:`, `page:`, `state:`, `overlays:`, controls and panels with every rule of its
level. The compile reads the application document through the host's `AppResolver` to check the first four items; a page compiled where no
resolver answers for its application is `RCH-2140` ("this page belongs to the application 'limit-breaches', which this host does not have").

**Compile result.** `ViewModel.app`: `AppRef {name, version, page}` (contract 1.10), `page` the page's id in the application. The application
state the page reads is listed in `ViewModel.state` beside its own, each with the id `app.state.<id>` and `remember` (`StateView.remember`,
contract 1.10; absent for the page's own state); `reads` as before.

**Errors.** `RCH-2140` `go`, `fire`, a page link, a page's `on:` or `app.state` in a Sutra that declares no `app:` ("'go' opens a page of an
application: this Sutra declares no app: (a page of the host is opened by a route link)"); `RCH-2140` an application that does not resolve;
`RCH-2020` `app:` that is not a name; `RCH-2130` `app:` in a fragment, a block or a library file (a page belongs to an application, a fragment
does not).

#### 2.18.3 The six effects [since 1.10]

Level 1.2 reserved them in the closed list of the effect list (2.8 item 4); level 1.10 builds them. Each is one mapping of the list, takes
`when:` as every effect but `set: <control>` does, and is evaluated where the list is (a row's, a mark's, a form's, an action's, a control's,
a page's `on:`). Each reaches the view as an `EffectView` whose `do` is the effect's name (contract 1.10). A painter **runs none of them
itself** except `copy`: it hands `go`, `submit`, `refresh`, `fire` and `export` to its host, which decides, exactly as it hands `host:`.

##### 2.18.3.1 `go`: open a page of the application

```yaml
on: { row-click: [ { set: { state: app.state.desk, to: "@.desk" } }, { go: detail, args: { id: "@.id" } } ] }
```

`go: <page>` names a page of the application (2.18.1); `args:` maps the target page's argument names to expressions (read as the list's
other values are: `@` the row for a row's list, `event` for a form's); `target:` is `same` (default) or `new` (a new tab or window, where the
host has one). The host opens the page with those arguments, keeps them in the address under names of its own, and writes the application
state the page reads into its bind; the current page's own state and overlays end with it. An argument that is masked or fails is left out;
the target page then treats it as not given (2.11.1: its default, or `needs-args`).

**A page link in a cell** (master–detail made linkable): a route link (2.11.8) takes `page:` where it takes `route:`, with the same `args`,
`target` and `anchor`: `{ label: Breach, bind: "@.id", link: { page: detail, args: { id: "@.id" } } }`. It is accepted at every site a route
link is (a column of a `table` or `ladder`, a breadcrumb entry, an `alert` link, an `image`, a prose address `page:detail?id=7`). `route` and
`page` are never both written (`RCH-2136`).

**Compile result.** `EffectView {do: go, page, args?, target?}`, the arguments evaluated to text; a page link is `RouteRef {page, args?,
target?, anchor?}` (`RouteRef.page`, contract 1.10). The host turns the page into its address.

**Errors.** `RCH-2144` a page the application does not have (the message names those it has), an argument that is not a name with an
expression, a `target` word outside its list (`RCH-2029`), a page link with both `route` and `page` (`RCH-2136`); `RCH-2140` outside a page
of an application. Arguments the target page does not declare, or one of the wrong type, are found by `checkApp` (`RCH-2144`), since the
target page is another file.

##### 2.18.3.2 `submit`: send a form or a flow from elsewhere

`submit: <panel>` names a `form` panel or a `flow` panel (2.18.5) of the same page, or of an overlay of the page: it acts as the panel's own
submit button (a head tool "Save" over a long form). The panel's checks run first; a refused form runs nothing and its problems are shown at
the form (2.8 item 5); a sent one runs the panel's own `submit` list and its `FormAnswer` comes back as always (2.11.13). A list that holds
`submit` runs the effects after it only once the answer's `outcome` is `sent`. A flow is sent only from its last shown step (2.18.5).

**Compile result.** `EffectView {do: submit, panel}`. **Errors.** `RCH-2146` a panel that is not a form or a flow of the page (the message
names those it has), a `submit` in the list of the panel it names (it would send itself again), or a `submit` in a typed fragment.

##### 2.18.3.3 `refresh`: read data again

`refresh: page` reads every data entry and panel of the page again; `refresh: { panels: [ids] }` the named panels (each with the entries it
reads), `refresh: { data: [names] }` the named `data:` entries and every panel that reads them. The host asks its server again with the same
bind (state, arguments and controls as they stand); nothing is computed in the painter. A live entry (1.5) needs no refresh and is left
alone. A list that holds `refresh` after a `submit` reads the data after the answer, so a sent change shows as the server keeps it.

**Compile result.** `EffectView {do: refresh, scope, names?}`: `scope` `page`, `panels` or `data`. **Errors.** `RCH-2147` a panel or entry
the page does not have (the message names them), an empty list, a shape other than these three.

##### 2.18.3.4 `fire`: send an application event

`fire: <event>` with `with: { <field>: <expression> }` sends an event the application declares in `events:` (2.18.1) to every page of the
application that is open for the reader, this one included; a page listens to it in its `on:` (2.18.4). A payload is a record of the fields
`events:` declares, each `text`, `number`, `boolean`, `date` or `list` (as state types, 2.8 item 1); every field is given (an expression that
fails or is masked gives an empty value); no other field is given. An event carries values the page already holds, never rows: at most 16
fields and 4 KB of text once evaluated (a longer payload is not sent, and the host says so in its log). An event is a notice between pages of
one reader's screen, not a message to the server or to another reader.

**Compile result.** `EffectView {do: fire, name, payload}`, the payload evaluated. **Errors.** `RCH-2145` an event the application does not
declare (the message names those it declares), a field it does not declare, a declared field not given, a field type outside the list;
`RCH-2140` outside a page of an application.

##### 2.18.3.5 `export`: the server writes a file of a panel

`export: { panel: <id>, format: csv | xlsx | pdf, name?: <template> }` asks the host for a file of a panel's data **as the server holds it**
for the reader (masks, row rules and the panel's `where` applied by the server), never of what the painter shows; `name` is the file's name
without its ending (default: the page's title and the date). A panel that reads a what-if entry (2.18.8) exports its scenario figures with
the scenario mark in the file's head; a preview (2.18.8) is never exported. The host decides whether the reader may export at all
(`requires` on the action that holds the effect answers it as always).

**Compile result.** `EffectView {do: export, panel, format, fileName?}`, `fileName` the `name` rendered. **Errors.** `RCH-2148` a panel the page does not have, a panel kind with
no data (`markdown`, `prose`, `image`, `alert`, `group`, a host kind), a `format` word outside its list.

##### 2.18.3.6 `copy`: put words on the reader's clipboard

`copy: <template>` renders the template over the list's context (a row's, the screen's) and the painter writes the text to the reader's
clipboard on the reader's own gesture (a click, a key); the template's result is at most 10,000 characters (longer is cut and the painter says
so). It is the one effect a painter runs itself. Rows of a panel are exported, not copied (2.18.3.5).

**Compile result.** `EffectView {do: copy, text}`. **Errors.** `RCH-2148` a value that is not a template (a mapping, a list); a template is
checked as every template (`RCH-2101`).

#### 2.18.4 A page's `on:`: entering the page and hearing an event [since 1.10]

**Grammar.** A page of an application (2.18.2) takes a top-level `on:` mapping a trigger to an effect list (2.8 item 4). The triggers are
`enter` (the page has been opened and its first bind painted; `event` is empty) and the name of every event the application declares
(`event.<field>` reads the payload). A page hears its own `fire`. The effects are those of 2.8 item 4 and 2.18.3, evaluated over the screen
(no row); `set: <control>` is `RCH-2012`.

```yaml
on:
  breach-changed: [ { refresh: { data: [ breaches ] }, when: "event.status != 'draft'" } ]
  enter: [ { set: { state: app.state.desk, to: "args.desk" }, when: "args.desk != ''" } ]
```

**Compile result.** `ViewModel.on` (contract 1.10): trigger to `[EffectView]`. **Errors.** `RCH-2145` a trigger that is neither `enter` nor
an event the application declares; `RCH-2140` `on:` at the top of a Sutra that declares no `app:` (below 1.10, or without `app:`, the key is
`RCH-2011` as before).

#### 2.18.5 Flows: the panel kind `flow` [since 1.10]

A **flow** is a form in steps that a reader walks through, with a draft the server keeps and a status the server owns: a wizard, a request,
an approval. It is one form: one set of fields, one draft, one send, one `FormAnswer`; its steps divide it. A form of one step is a `form`
panel (2.8 item 5): a flow of one step is refused, so each job has one construct.

```yaml
- id: propose
  kind: flow
  flow:
    action: limits.propose-action
    key: "args.id"
    steps:
      - id: what
        label: What happened
        fields:
          - { id: cause, label: Cause, type: enum, options: [ market-move, new-trade, limit-change, data-error ], required: true }
          - { id: note, label: Note, type: textarea, max-length: 2000 }
      - id: action
        label: Action
        fields:
          - { id: kind, label: Action, type: radio, options: [ reduce, hedge, raise-limit ], required: true }
          - { id: new_limit, label: New limit, type: money, currency: USD, when: "kind == 'raise-limit'", required: true }
        rules:
          - { rule: "kind != 'raise-limit' || new_limit > $.breach.limit", message: "A new limit is above the current one", fields: [ new_limit ] }
      - id: review
        label: Review
        panels:
          - { id: summary, kind: kv, fields: [ { label: Cause, bind: "flow.values.cause" }, { label: Action, bind: "flow.values.kind" } ] }
  submitLabel: Send for approval
  on:
    submit: [ { fire: breach-changed, with: { id: "args.id", status: "'submitted'" } }, { go: detail, args: { id: "args.id" } } ]
```

**Grammar.** `kind: flow` requires `flow:` (`RCH-2022`) and accepts the common panel keys, `submitLabel`, `cancelLabel`, `initial` (as a form
panel's, 2.8 item 5) and `on:`. `flow:` is:

| Key | Req. | Type | Meaning |
|---|---|---|---|
| `steps` | yes | list (2 to 12) of steps | in order |
| `action` | | an action name (2.18.9) | the action contract the sent flow goes to; without it the flow raises `submit` for its `on:` only, as a form panel does |
| `key` | | expression over the screen | what the flow is about (a breach's id): the draft and the status are kept per flow, key and reader; without it one draft per flow and reader |
| `rules` | | list of form rules (2.18.6) | rules across steps, checked at the send |
| `readonly-when` | | list of status words | the statuses in which the reader sees the values and cannot change them (default `[submitted, approved, rejected]`) |

A **step** is `{ id, label, when?, fields?, panels?, rules?, next?, back? }`: `id` unique in the flow (`RCH-2024`); `label` a template; `when`
an expression over the screen and the values typed so far (`flow.values.<field>`; false: the step is skipped and its fields are neither asked
nor sent, their values dropped); `fields` form fields (2.11.13 and RACHANA_REFERENCE 10, the same shape as a form's, ids unique across the
whole flow); `panels` panels shown in the step (no `flow` or `form` inside, no `live`); a step has `fields`, `panels` or both (`RCH-2149`);
`rules` form rules checked when the reader leaves the step forward; `next` and `back` effect lists run when the reader leaves the step forward
(after its rules pass) or back. The last step has no `next`: its forward button is the send (`submitLabel`).

**Reading.** Inside a flow panel (its steps' templates, `when`s, rules and panels, and its `on:` lists) `flow.values.<field>` is the value typed
so far, `flow.step` the current step's id, `flow.status` the status the server gives (below) and `flow.key` the key's value. A field id is read
bare inside a rule, as in a form's rules. Outside its panel `flow` is a field name as before.

**The draft.** What the reader types is the form's draft (2.8 item 5): the painter holds it, the host keeps it on its server per flow, key and
reader (as a form's draft is kept), and the bind gives it back, so a reader who leaves and comes back finds the step and the values. A step's
`rules` and each field's own checks run when the reader leaves the step forward; every rule of every shown step and the flow's `rules` run
again at the send, and **the server checks everything again** (2.18.6): the painter's checks only spare the reader a round trip.

**The status.** The server owns it: `draft` (nothing sent), `submitted` (sent and accepted), `approved`, `rejected` (decided by a person, on
another page or by the host's own approvals), and nothing in a Sutra writes it (`RCH-2150`). The host gives it with the draft at each bind,
and with the answer to a send (`FormAnswer.status`). In a status of `readonly-when` the flow shows every shown step's values read only, with
the status, and offers no send. A send goes to `action` through the host's front door for writes (2.18.9): the person's rights, reasons and
approvals apply there, never in the painter.

**Triggers.** `submit` (after the send is accepted: `outcome: sent`), `cancel` (the reader leaves without sending; the draft stays unless the
list holds `clear-draft: true` on the trigger, below) and `step` (the reader arrived at a step; `event` is its id). `on: { cancel: { clear-draft:
true, do: [ … ] } }` is the one other form a trigger takes here: the draft is thrown away, then the effects run.

**Compile result.** `PanelView.kind` `flow`; `PanelView.data`: `FlowPanel {action?, key?, status, step, steps: [FlowStep {id, label, shown,
fields?: [FormField], panels?: [PanelView], next?, back?}], values, readonly, problems?, submitLabel?, cancelLabel?, on?}` (contract 1.10):
`status` from the host (`draft` when it gives none), `step` the current step (the draft's, else the first shown), `shown` false for a skipped
step, `values` the draft as a form's `FormPanel.values` (a password `null`), `readonly` true in a status of `readonly-when`, a step's panels
bound as a form's are. A painter draws the steps (a stepper and one step at a time), never decides which steps are shown (`shown` says so; it
reads again after each step through `ScreenWire.submit` with the draft) and sends through its host.

**Errors.** `RCH-2149` a flow that cannot stand: fewer than 2 or more than 12 steps, a step with neither fields nor panels, `next` on the last
step, a field id written in two steps, a `flow` or `form` inside a step, `readonly-when` with a word outside the four. `RCH-2150` a `set`,
`toggle` or `clear` naming `flow.status` or `flow.step` (the server keeps them; a reader moves between steps only with the flow's own buttons).
`RCH-2154` an `action` that is not in the application's `actions:` or not a write contract. `RCH-2022` no `flow:` or no `steps`. A flow is a
panel of the screen or of an overlay: not inside a tab, a group with `each` or another step (`RCH-2023`).

#### 2.18.6 Cross-field rules [since 1.10]

Cross-field rules exist since 1.0: a form's `rules:` (`{rule, message, severity, fields}`, an expression over the fields that must hold,
RACHANA_REFERENCE 10). Level 1.10 keeps that construct and its meaning, and adds three things to it, so there is still one place a form says
what must hold together:

1. **A rule reads the screen.** At 1.10 a rule's expression may read, beside the fields, `args.`, `state.`, `app.state.`, `ctl.`, a `let`
   and the record (`$`) as the form was bound: `rule: "amount <= $.limits.headroom"`. It reads no row (`@`, `^`, `#index`: `RCH-2101`).
2. **`when:` on a rule**: an expression over the same names; false (or failing or masked) leaves the rule out. A rule that names a field
   whose step is skipped, or a field whose own `when` is false, is left out too.
3. **`when:` on a field** (a form's and a flow's): an expression over the fields and the screen; false hides the field, which is then
   neither checked nor sent. A `required` field is required only while shown.

**The server is the judge.** The painter evaluates rules as the reader types and says each failing one in its words; the host's server
evaluates them **again** on every send, over the values it received and the bind it holds (the screen values at bind time, never values the
painter claims), and answers with the one `FormAnswer` (2.11.13): a rule of severity `error` that fails makes the outcome `refused` and nothing
runs. A hidden field's value and a field shown only by a `when` the server finds false are dropped before the check, whatever the painter sent.

**Compile result.** `FormRule.when` and `FormField.when` (contract 1.10) as compiled expressions, and `FormField.shown` (the field's `when`
over the bound values); rules over the screen are evaluated for the bound values and carried as today. **Errors.** `RCH-2151` a rule's
`fields` naming a field the form or flow does not have, a rule or a `when` that reads a row, a `when` on a `hidden` field; expressions as
always (`RCH-2101`).

#### 2.18.7 Editable tables and grids: `form:` with an action [since 1.10]

A table that people edit has been a `table` with `form:` since 1.0: `edit: cells` (typing in the cells) or `edit: beside` (a form beside the
table), `new: drawer` (a guided New), the fields binding the record's columns, drafts, rules (RACHANA_REFERENCE 10). Level 1.10 keeps it and
adds what a full application needs: where an edited row goes, the same on a `grid`, and how a change is drawn while it travels.

| Key of `form:` | Type | Default | Meaning |
|---|---|---|---|
| `action` | an action name (2.18.9) | | the write contract that receives each edited or new record: the host sends `{key, values, version?}` through its front door for writes |
| `optimistic` | boolean | `false` | `false`: a sent cell shows *pending* and keeps the value the server last gave until the answer comes; `true`: the painter shows the typed value at once, marked pending, and puts back the server's value if the change is refused |

- **On a `grid`** (2.3, 1.1) `form:` is accepted from 1.10 with the same keys as on a `table`; `edit: cells` edits the grid's cells,
  `edit: beside` opens the form beside it. The grid's `rowKey` is the record's key (`form.key`, when written, must be the same field,
  `RCH-2152`). Its columns stay the grid's; a field binds a column by its field name.
- **Columns.** The fields of `form:` are the columns people may change; every other column stays read only. A field the reader may not change
  (the host's write rights, `editable-by`, `readonly`) is shown locked with its reason, as today.
- **Every change is a change request.** The painter never writes a figure it was not given back: it sends, the host's server decides through
  its front door for writes (the person's rights, masks, reasons, approvals, the record's version), and the answer is the one `FormAnswer`
  (2.11.13): `sent` with the server's own values for the row (a following bind carries them), `refused` with the problems shown at the
  cells. A change that waits for an approval shows as *pending approval* until the server's data says otherwise. `optimistic: true` changes
  only the drawing while a change travels, never what is kept.
- **Without `action`** the form raises its `submit` action for the host exactly as before (2.5; the `drishti` profile's `form.save` keeps its
  meaning), so a Sutra of level 1.0 to 1.9 is unchanged.
- **`live`** keeps its own `edit` word (`cells`, `beside`; 1.2): a live table's edit path is the table's own guarded write (PROTOCOL 16), which
  already is its contract; `form:` is not accepted on `live` (`RCH-2023`, as before).

**Compile result.** `FormPanel.action`, `FormPanel.optimistic` (contract 1.10, `optimistic` written only when `true`), on a table's and a
grid's form; `Grid.form` (contract 1.10) as `Table.form`. **Errors.** `RCH-2152` an `action` on a `form` panel or a flow (a form panel sends
with its `on: submit`, a flow with `flow.action`), `optimistic` that is not a boolean or written without `action`, a grid's `form.key` that is
not its `rowKey`; `RCH-2154` an action that is not in the application's `actions:` or not a write contract.

#### 2.18.8 What-if: a data entry the server computes from the reader's inputs [since 1.10]

A **what-if entry** is a `data:` entry (2.4) whose rows or record a server computation gives from inputs the reader sets: a shock to a curve,
a hedge size, a scenario's weights. The answer is a **scenario**, never an official figure: it is marked as such wherever it is drawn and
exported, and it is never stored, compared with a limit or sent to an action as a figure.

```yaml
controls:
  - { id: shock, kind: segmented, label: Parallel shift (bp), options: [ "-50", "-25", "0", "25", "50" ], default: "0" }
state: { hedge: { type: number, default: 0 } }
data:
  pnl:
    what-if: risk.shock-pnl
    inputs: { shift_bp: "value(ctl.shock)", hedge: "state.hedge", book: "args.book" }
    as: rows
    preview: { pnl: "@.pnl_base + @.dv01 * input.shift_bp * -1" }
panels:
  - { id: by-desk, kind: chart, rows: "$.pnl", x: desk, y: pnl, type: bar, fmt: amount0 }
```

**Grammar.** An entry with `what-if:` takes no other source (`table`, `url`, `rows`, `record`; `RCH-2073`) and accepts:

| Key | Req. | Type | Meaning |
|---|---|---|---|
| `what-if` | yes | an action name (2.18.9) | a contract of mode `compute`: the computation, its typed inputs and the columns it answers |
| `inputs` | yes | mapping input → expression over the screen (no row) | the inputs; each is one the contract declares, every required one given, literal values checked against its type |
| `as` | | `rows` (default) or `record` | the answer's shape, as a `table` or a `record` entry is read |
| `preview` | | mapping column → expression | a quick estimate drawn while the server computes (below) |
| `every` | | milliseconds 200..10,000 | the least time between two computations while the reader moves an input (default 500) |
| `fields`, `key` | | as for a `table` entry | the answer's columns and key, checked against the contract's output where it gives one |

**The answer.** The host asks its server for the computation with the evaluated inputs, as the reader, at the bind and whenever an input's
value changes (no sooner than `every`); the server answers rows (or a record) that the panels read as `$.<entry>` like any entry's. Inputs
travel; rows never travel from the painter. A failed computation is the panels' failed state (6.4), with the server's words.

**The preview.** `preview` maps an answer column to an expression the **painter** evaluates, while a new answer is on its way, over the last
answer's row (`@`) and the new inputs (`input.<name>`); it reads nothing else (`$`, `ctl.`, `state.`, `args.`: `RCH-2153`) and calls only Core
functions (and the maths functions of the host's offered libraries). Previewed values are drawn with the **preview mark** and replaced by the
server's answer as soon as it comes; they are never exported, printed, kept, compared with a limit or handed to an effect. A painter that
cannot evaluate a preview waits for the answer.

**Marks.** Every panel that reads a what-if entry, directly or through a `let`, is a scenario panel: `PanelView.scenario: true` (contract
1.10), drawn by the painter with the scenario mark (the host's words, by default "Scenario: not an official figure"); while a preview stands,
its dataset carries `preview: true`. An `export` of such a panel writes the scenario mark in the file (2.18.3.5); `print` keeps the mark.

**Compile result.** `Dataset.whatIf` (contract 1.10): `{action, inputs: {name: value}, every, preview?: {column: <expression text>}}`, the
inputs evaluated for the bind; the rows of the answer as for any entry. **Errors.** `RCH-2153` a `what-if` that is not a contract of mode
`compute` the host offers, an input the contract does not declare, a required input not given, a literal input of the wrong type, a preview
column the answer does not have, a preview that reads outside `@` and `input.`, an `every` outside its bounds; `RCH-2073` a second source in
the entry. A what-if entry may not be `live` (`RCH-2073`).

The reserved function names of the what-if family (`what_if`, `goal_seek`, `sensitivity`, `grid`; reserved.yaml X37) stay reserved: the key
`what-if` is a key of a data entry, not a call, and a later level may define those functions over the same contracts.

#### 2.18.9 Action contracts as a Sutra sees them [since 1.10]

An **action contract** is what a module or pack of the host publishes for each action it offers: the action's name (a dotted name), its
inputs and their types, the permission it needs, the words of its confirmation, its approval policy and its audit name. The host's own
manifest format declares it (the host's business); a Sutra and an application see a contract through the host's `ActionResolver` in this
shape:

| Field | Type | Meaning |
|---|---|---|
| `name` | dotted name | what `host:`, `flow.action`, `form.action` and `what-if` write |
| `mode` | `write` or `compute` | `write`: changes something, through the host's front door for writes; `compute`: answers rows or a record and changes nothing (2.18.8) |
| `label` | text | what a reader calls it |
| `input` | mapping name → `{type, required?, values?, min?, max?, doc?}` | the inputs: `type` `text`, `integer`, `number`, `boolean`, `date`, `list` (of text) or `record` (a form's values) |
| `output` | `{as: rows\|record, fields: {name: type}}` | `compute` only: what the answer holds |
| `requires` | permission name | what the reader must hold; answered at the bind as 2.11.15 (disabled with the host's words, or left out) |
| `confirm` | text | `write` only: the words the host's confirmation shows, filled in by the server from the inputs |
| `approval` | `none`, `four-eyes` or a policy name | `write` only: who must decide before the change takes effect |

**Naming one.** A page of an application names a contract only if the application lists it in `actions:` (`RCH-2154`). `host: <name>` with
`with:` is how a Sutra invokes a write contract (2.8 item 4; no second effect): the `with:` names are the contract's inputs, every required
input is given, a literal is checked against its type, `values`, `min` and `max` (`RCH-2154`), and an expression is checked by the server when
the action runs. A Sutra that declares no `app:` keeps `host:` exactly as 1.2 defines it: the host's own action, checked by the host when it
runs, and checked against a contract only where the host's resolver has one of that name.

**The confirmation and the gesture.** For a write contract the **host** draws the confirmation, with the server's summary of the change (the
contract's `confirm` filled in), and runs the action only on a real gesture of the reader on that confirmation. A Sutra's own `confirm:` on
the action that holds the effect is shown as the question's first line; it never replaces the server's words, and an action without one
still asks. The change then goes through the host's front door for writes: rights, masks, reasons and the contract's `approval`.

**Compile result.** `EffectView.contract` (contract 1.10): `{mode, approval?}` on a `host` effect whose action is a contract, so a painter
knows the host will ask; `ActionView.disabled` as 2.11.15 when the reader lacks the contract's `requires`.

**Errors.** `RCH-2154` an action not in the application's `actions:`, a name no contract has where the host gave its contracts to the compile
(`expected` names the nearest), an input the contract does not declare, a required input not given, a literal of the wrong type, a `compute`
contract named by `host:`, `form.action` or `flow.action` (a contract named by `what-if` is checked by 2.18.8, `RCH-2153`). Without a resolver the host checks the
same when the action runs and answers with the same code.

#### 2.18.10 Master–detail: no new construct [since 1.10]

A list with a detail is written with what earlier levels hold: a `table`, `grid` or `ladder` whose `row-click` (or `select`, 1.3) writes state
and opens an overlay (2.11.5) in the page, or goes to a detail page with arguments (2.18.3.1), or a page link in the cell. The detail page reads
`args.<id>` (2.11.1) and its data entries filter on it. Level 1.10 adds only `go` and the page link, which make the detail linkable; it adds
no master–detail key.

#### 2.18.11 The machine forms: schema and grammar fragments [since 1.10]

The JSON Schema fragments below are merged into `sutra.schema.json` (and a new `app.schema.json`) when the level ships; until then they are
normative for this draft. Shared definitions (`effectList`, `panel`, `formField`, `formRule`) are those of `sutra.schema.json`.

```json
{
  "$id": "app.schema.json",
  "type": "object",
  "required": ["rachana", "app", "pages"],
  "additionalProperties": false,
  "properties": {
    "rachana": { "anyOf": [ { "type": "number" }, { "type": "string", "pattern": "^1\\.(1[0-9]|[2-9][0-9])$" } ] },
    "app": { "type": "string", "pattern": "^[a-z][a-z0-9-]{1,63}$" },
    "version": { "type": "integer", "minimum": 1 },
    "title": { "type": "string" },
    "doc": { "$ref": "sutra.schema.json#/$defs/doc" },
    "requires": { "type": "array", "maxItems": 8, "items": { "$ref": "#/$defs/permission" } },
    "start": { "$ref": "#/$defs/id" },
    "pages": { "type": "object", "minProperties": 1, "maxProperties": 40, "propertyNames": { "$ref": "#/$defs/id" },
      "additionalProperties": { "$ref": "#/$defs/page" } },
    "nav": { "type": "array", "maxItems": 12, "items": { "anyOf": [ { "$ref": "#/$defs/navEntry" }, { "$ref": "#/$defs/navSection" } ] } },
    "state": { "type": "object", "maxProperties": 40, "propertyNames": { "$ref": "#/$defs/id" },
      "additionalProperties": { "$ref": "#/$defs/appState" } },
    "events": { "type": "object", "maxProperties": 16, "additionalProperties": { "type": "object", "maxProperties": 16,
      "additionalProperties": { "enum": ["text", "number", "boolean", "date", "list"] } } },
    "actions": { "type": "array", "maxItems": 64, "uniqueItems": true, "items": { "$ref": "#/$defs/permission" } },
    "libraries": { "type": "array", "items": { "type": "string", "pattern": "^[a-z][a-z0-9-]*@[0-9]+$" } }
  },
  "$defs": {
    "id": { "type": "string", "pattern": "^[A-Za-z][A-Za-z0-9_]{0,31}$" },
    "permission": { "type": "string", "pattern": "^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)+$" },
    "page": { "type": "object", "required": ["sutra"], "additionalProperties": false, "properties": {
      "sutra": { "type": "string", "pattern": "^[a-z][a-z0-9-]{1,63}@[0-9]+$" }, "title": { "type": "string" },
      "args": { "type": "object" }, "requires": { "$ref": "#/$defs/permission" }, "icon": { "type": "string" } } },
    "navEntry": { "type": "object", "required": ["page"], "additionalProperties": false, "properties": {
      "page": { "$ref": "#/$defs/id" }, "label": { "type": "string" }, "icon": { "type": "string" },
      "args": { "type": "object", "additionalProperties": { "type": "string" } }, "when": { "type": "string" } } },
    "navSection": { "type": "object", "required": ["label", "entries"], "additionalProperties": false, "properties": {
      "label": { "type": "string" }, "icon": { "type": "string" },
      "entries": { "type": "array", "minItems": 1, "maxItems": 12, "items": { "$ref": "#/$defs/navEntry" } } } },
    "appState": { "type": "object", "required": ["type"], "additionalProperties": false, "properties": {
      "type": { "enum": ["text", "number", "boolean", "date", "list"] }, "default": {},
      "remember": { "enum": ["session", "user"] }, "doc": { "type": "string" } } }
  }
}
```

```json
{
  "$comment": "Level 1.10 additions to sutra.schema.json: the effects, a page's on:, the flow kind, form keys, a what-if entry.",
  "effect.go":      { "type": "object", "required": ["go"], "additionalProperties": false, "properties": { "go": { "type": "string" },
                      "args": { "type": "object", "additionalProperties": { "type": "string" } }, "target": { "enum": ["same", "new"] }, "when": { "type": "string" } } },
  "effect.submit":  { "type": "object", "required": ["submit"], "additionalProperties": false, "properties": { "submit": { "type": "string" }, "when": { "type": "string" } } },
  "effect.refresh": { "type": "object", "required": ["refresh"], "additionalProperties": false, "properties": { "when": { "type": "string" },
                      "refresh": { "anyOf": [ { "const": "page" },
                        { "type": "object", "additionalProperties": false, "minProperties": 1, "maxProperties": 1, "properties": {
                          "panels": { "type": "array", "minItems": 1, "items": { "type": "string" } },
                          "data": { "type": "array", "minItems": 1, "items": { "type": "string" } } } } ] } } },
  "effect.fire":    { "type": "object", "required": ["fire"], "additionalProperties": false, "properties": { "fire": { "type": "string" },
                      "with": { "type": "object", "additionalProperties": { "type": "string" } }, "when": { "type": "string" } } },
  "effect.export":  { "type": "object", "required": ["export"], "additionalProperties": false, "properties": { "when": { "type": "string" },
                      "export": { "type": "object", "required": ["panel", "format"], "additionalProperties": false, "properties": {
                        "panel": { "type": "string" }, "format": { "enum": ["csv", "xlsx", "pdf"] }, "name": { "type": "string" } } } } },
  "effect.copy":    { "type": "object", "required": ["copy"], "additionalProperties": false, "properties": { "copy": { "type": "string" }, "when": { "type": "string" } } },
  "sutra.app":      { "type": "string", "pattern": "^[a-z][a-z0-9-]{1,63}$" },
  "sutra.on":       { "type": "object", "propertyNames": { "pattern": "^[a-z][a-z0-9-]*$" }, "additionalProperties": { "$ref": "#/$defs/effectList" } },
  "routeLink.page": { "type": "string" },
  "panel.flow":     { "type": "object", "required": ["steps"], "additionalProperties": false, "properties": {
                      "action": { "type": "string" }, "key": { "type": "string" },
                      "rules": { "type": "array", "items": { "$ref": "#/$defs/formRule" } },
                      "readonly-when": { "type": "array", "items": { "enum": ["draft", "submitted", "approved", "rejected"] } },
                      "steps": { "type": "array", "minItems": 2, "maxItems": 12, "items": { "type": "object", "required": ["id", "label"],
                        "additionalProperties": false, "properties": { "id": { "type": "string" }, "label": { "type": "string" },
                          "when": { "type": "string" }, "fields": { "type": "array", "items": { "$ref": "#/$defs/formField" } },
                          "panels": { "type": "array", "items": { "$ref": "#/$defs/panel" } },
                          "rules": { "type": "array", "items": { "$ref": "#/$defs/formRule" } },
                          "next": { "$ref": "#/$defs/effectList" }, "back": { "$ref": "#/$defs/effectList" } } } } } },
  "form.action":    { "type": "string" },
  "form.optimistic":{ "type": "boolean" },
  "formRule.when":  { "type": "string" },
  "formField.when": { "type": "string" },
  "data.what-if":   { "type": "object", "required": ["what-if", "inputs"], "properties": {
                      "what-if": { "type": "string" }, "inputs": { "type": "object", "additionalProperties": { "type": ["string", "number", "boolean"] } },
                      "as": { "enum": ["rows", "record"] }, "every": { "type": "integer", "minimum": 200, "maximum": 10000 },
                      "preview": { "type": "object", "additionalProperties": { "type": "string" } } } }
}
```

**Rachana-EL.** Level 1.10 adds **no token and no syntax**: [rachana-el.ebnf](rachana-el.ebnf) is unchanged. The new names an expression
reads are paths over names, parsed by Part B as every `state.<id>` and `args.<id>` is, and recognised by the checker only in their scope
(4.3). Written in the grammar's notation, for reading only:

```ebnf
(* Part E (level 1.10, informative): names an expression reads in their scope; parsed as Part B's name paths.       *)
app-state-ref = "app", ".", "state", ".", identifier ;            (* a page of an application (2.18.2)              *)
flow-ref      = "flow", ".", ( "step" | "status" | "key"
                             | "values", ".", identifier ) ;      (* inside a flow panel (2.18.5)                   *)
input-ref     = "input", ".", identifier ;                        (* inside a what-if entry's preview (2.18.8)      *)
(* Outside its scope each first name is an ordinary field name, as before: app.x, flow.y and input.z read @ or $.    *)
```

The context table of 4.3 gains three rows at this level: `app.state.<id>` (a page of an application; empty when not set), `flow.<name>`
(inside a flow panel; outside it a field) and `input.<name>` (inside a preview; nowhere else).

#### 2.18.12 ViewModel contract 1.10 [since 1.10]

| Field | Where | What |
|---|---|---|
| `ViewModel.app` | after `page` | `AppRef {name, version, page}` (2.18.2) |
| `ViewModel.on` | after `overlays` | trigger to `[EffectView]`: `enter` and the application's events (2.18.4) |
| `StateView.remember` | after `url` | `session` or `user` for an application state (`app.state.<id>`); absent for a page's own |
| `EffectView.do` | | adds `go`, `submit`, `refresh`, `fire`, `export`, `copy` (2.18.3) |
| `EffectView.page`, `args`, `target` | `go` | the page, its arguments as text, `same` or `new` |
| `EffectView.panel` | `submit`, `export` | the panel's id |
| `EffectView.scope`, `names` | `refresh` | `page`, `panels` or `data`; the names |
| `EffectView.name`, `payload` | `fire` | the event and its evaluated payload |
| `EffectView.format`, `fileName` | `export` | the format; the file's name rendered (the Sutra's `name`) |
| `EffectView.text` | `copy` | the rendered text (the field `notify` already uses) |
| `EffectView.contract` | `host` | `{mode, approval?}` when the action is a contract (2.18.9) |
| `RouteRef.page` | after `route` | a page of the application (2.18.3.1) |
| `PanelView.kind` `flow`, `FlowPanel`, `FlowStep` | | 2.18.5 |
| `FormAnswer.status` | after `go` | a flow's status after the send (2.18.5) |
| `FormPanel.action`, `FormPanel.optimistic`; `Grid.form` | | 2.18.7 |
| `FormRule.when`, `FormField.when`, `FormField.shown` | | 2.18.6 |
| `PanelView.scenario` | after `landmark` | `true` for a panel that reads a what-if entry (2.18.8) |
| `Dataset.whatIf`, `Dataset.preview` | after `live` | 2.18.8 |
| `AppView` and its parts | `compileApp` | 2.18.1; not part of a page's `ViewModel` |

**Older painters.** A build for a painter of contract 1.9 or below **refuses** a view that carries a 1.10 effect, a flow, a form with
`action` or a what-if dataset (`RCH-5004`): an action, a step or a scenario mark the reader cannot see is not cut silently. It cuts `app`,
`StateView.remember` and `RouteRef.page` (a page link then draws as its text alone, as a route link does for a painter of 1.4). A view of a
page that uses none of these is the view of 1.9.

#### 2.18.13 Codes of level 1.10 [since 1.10]

The range `RCH-2140`..`2159` is the applications family (6.2 gains the row); `2155`..`2159` are reserved.

| Code | Meaning |
|---|---|
| `RCH-2140` | an application document that cannot stand, or an application construct in a Sutra that is not a page of an application, or an application that does not resolve (2.18.1, 2.18.2) |
| `RCH-2141` | a page entry that cannot stand or does not resolve, or a page that does not belong to the application that lists it (2.18.1) |
| `RCH-2142` | a nav entry or section that cannot stand (2.18.1) |
| `RCH-2143` | application state that cannot stand: `remember` (2.18.1) |
| `RCH-2144` | a `go` or page link that cannot reach its page with those arguments (2.18.3.1) |
| `RCH-2145` | an event that is not declared, a payload that does not fit, a page trigger that is not one (2.18.3.4, 2.18.4); a warning for an event heard and never fired |
| `RCH-2146` | a `submit` that names no form or flow of the page (2.18.3.2) |
| `RCH-2147` | a `refresh` that names what the page does not have (2.18.3.3) |
| `RCH-2148` | an `export` or a `copy` that cannot stand (2.18.3.5, 2.18.3.6) |
| `RCH-2149` | a flow that cannot stand (2.18.5) |
| `RCH-2150` | a Sutra that writes what the server owns: `flow.status`, `flow.step` (2.18.5) |
| `RCH-2151` | a cross-field rule or a field's `when` that cannot stand (2.18.6) |
| `RCH-2152` | a form's `action` or `optimistic` that cannot stand (2.18.7) |
| `RCH-2153` | a what-if entry that cannot stand (2.18.8) |
| `RCH-2154` | an action contract named where it is not offered, or with inputs that do not fit it (2.18.9) |

Every other code named in this section keeps its meaning (`RCH-2008`, `2011`, `2012`, `2020`, `2022`, `2023`, `2024`, `2029`, `2073`, `2101`,
`2117`, `2130`, `2136`, `5001`, `5004`).

#### 2.18.14 Why no earlier Sutra changes meaning (the reading proof) [since 1.10]

7.2 rule 2 asks that every valid Sutra of level 1.0 to 1.9 keep its compile result byte for byte. Each addition, read against what an earlier
document can hold:

| Addition | What an earlier document holds there | Why its meaning cannot change |
|---|---|---|
| the application document (`<name>.app.yaml`, header `app:`) | nothing: a file without `sutra:` or `fragment:` is not a Sutra (`RCH-2010`) | it is a new kind of file, read only at 1.10 and above; no earlier Sutra is one |
| `app:` at the top of a Sutra | refused (`RCH-2011`, unknown key) | no valid earlier Sutra writes it; below 1.10 it stays refused (`RCH-2008`) |
| `on:` at the top of a Sutra | refused (`RCH-2011`) | as above, and only in a page of an application |
| the effects `go`, `submit`, `refresh`, `fire`, `export`, `copy` | refused at every level (`RCH-2023`, 2.8 item 4; pinned by `problem/state`) | no valid earlier Sutra writes one; below 1.10 the same `RCH-2023` and words stay |
| `app.state.<id>` | a path over a field named `app` | read as the application's state only in a Sutra of 1.10 that declares `app:`; elsewhere, and at every lower level, a field path as before |
| `flow.<name>` | a path over a field named `flow` | read so only inside a `flow` panel, a kind no earlier Sutra has (`RCH-2021`) |
| `input.<name>` | a path over a field named `input` | read so only inside a what-if entry's `preview`, a key no earlier entry has |
| panel kind `flow` | refused (`RCH-2021`) | new kind; below 1.10 `RCH-2008` |
| a route link's `page` | refused (`RCH-2136`, a link of the wrong shape) | no valid earlier link writes it |
| `form.action`, `form.optimistic` | refused (`RCH-2011` in `form:`) | without them a form raises `submit` exactly as before (2.18.7) |
| `form:` on a `grid` | refused (`RCH-2023`) | below 1.10 it stays refused (`RCH-2008`) |
| a form rule's `when`, a field's `when` | refused (`RCH-2011`) | a rule or field without `when` is checked exactly as before |
| a form rule reading the screen (`args.`, `state.`, `ctl.`, `$`) | at 1.0 to 1.9 such a name in a rule is read as a field of the form (bare name) or is empty | widened only in a Sutra that declares 1.10: a rule of a lower level is read at its level (2.1 rule 4) |
| a data entry's `what-if`, `inputs`, `preview`, `every` | refused (`RCH-2073`, an entry with no source; `RCH-2011`) | new keys; no valid earlier entry has them |
| codes `RCH-2140`..`2159` | unused (6.2) | new codes; no code changes meaning |

**Against reserved.yaml.** Level 1.10 defines no Rachana-EL token and no function, so nothing leaves `tokens` or `names`. The words it adds
are YAML keys and effect names (`app`, `on`, `go`, `submit`, `refresh`, `fire`, `export`, `copy`, `flow`, `what-if`, `inputs`, `preview`,
`every`, `action`, `optimistic`, `readonly-when`) and three scoped names (`app.state`, `flow`, `input`): none is a reserved token, and none is a
reserved function name called as a function. The nearest reserved names (`what_if`, `grid`, `select`, `selection`, `viewer`) stay reserved
and are not called by anything here. The reserved top-level key `messages` (2.11.9) is untouched.

**Against the profiles.** The `analytic` profile's `pages:`, `goto-page` and `apply-bookmark` (2.14) are pages of one analytic Sutra and keep
their meaning; `go` opens a page of an application, a different scope. The `drishti` profile's `form.save` keeps its meaning where a form has
no `action` (2.18.7).

#### 2.18.15 Conformance [since 1.10]

The draft's vectors are files in [vectors/1.10-draft/](vectors/1.10-draft/): `valid/` (documents that compile, each with the view fields it
must give), `invalid/` (each with the code and the path of its first problem), `apps/` (the application documents the vectors name) and
`example/` (a complete application of four pages: a list, a detail, a wizard and an approval, with the action contracts it uses). The index
`vectors/1.10-draft/index.yaml` lists every vector, its section and its expected answer. When the level ships they become conformance suites
`sutra/level-1-10/*`, `problem/level-1-10-*` and `fire/level-1-10`, run on every runtime.

---

## Draft notes (removed before release)

### A. Generated documents: the rules of 2.12 that widen at 1.10

Today a generated Sutra is a body only (2.12; the kit's `RGK-101`..`198`). An application needs more; each widening below is a rule, not an
exception, and applies only to a document that comes in as **an application** (the kit's application path: an application document plus its
pages, checked whole by `checkApp` and the kit's rules). A single generated body keeps every rule of 2.12 unchanged.

| Today | At 1.10, in a generated application | Why it is safe |
|---|---|---|
| `RGK-131` a `page:` block refused | a page may write `page.title`, `page.breadcrumb` (page links of its own application only) and `page.notices`; `page.tools` only with effects of this list; `page.section` stays refused | the host still owns the chrome; these are asks the host may ignore |
| `RGK-132` a chrome mode refused | unchanged | the host decides its chrome |
| `RGK-133` `overlays:`, `open`, `close` refused | allowed in a page of the application, at most 4 overlays a page | an overlay draws inside the page's own box; it opens nothing over the host |
| `RGK-134` a host kind refused | unchanged at 1.10; level 1.11 (the `elements` profile) makes it "a kind not offered" | – |
| `RGK-135` a link or address written by hand | `go` and page links to pages of the same application allowed; route links still only to routes the host offered | a page of the application is known to the checker; no address is written |
| `RGK-103` too many panels | per page: 60 panels; per application: 12 pages (site settings, the design's limits) | – |
| `RGK-140` too many attempts (3 per Sutra) | 3 checks per page, 24 rounds per application | – |
| `host:` effects (not checked by the kit today) | only action contracts offered to this person (`describe_actions`), named in the application's `actions:` | a model invokes nothing the person was not offered; the host's confirmation and front door still decide |
| `RGK-110` rows written by the model | unchanged (at most 200 constant rows; never official rows) | – |
| ephemeral, author only, 24 h | unchanged for the application; saving or sharing is a proposal a person decides | – |

### B. Proposed `RGK-2xx`: application and ladder refusals of the kit

| Code | Refusal | Level |
|---|---|---|
| `RGK-201` | an application construct (`app:`, `go`, `fire`, a page's `on:`) in a generated body that is not part of an application | 1.10 |
| `RGK-202` | an application over the site's limits: pages, panels a page, overlays a page, rounds | 1.10 |
| `RGK-203` | a `host:`, `flow.action` or `form.action` naming an action contract not offered to this person | 1.10 |
| `RGK-204` | a write without a contract: an editable form or a flow without `action`, a `host:` that is not a contract | 1.10 |
| `RGK-205` | `optimistic: true` in a generated form (the server's answer paints) | 1.10 |
| `RGK-206` | a `what-if` computation not offered to this person, or a `preview` over the site's expression budget | 1.10 |
| `RGK-207` | `remember: user` in a generated application's state before the application is approved (an ephemeral application keeps nothing across sign-ins) | 1.10 |
| `RGK-208` | an `export` in a generated page where the site turned exports off for generated applications | 1.10 |
| `RGK-210` | ladder: an Elements kind where a Core kind or an offered fragment covers the request's shape (`expected` names it) | 1.11 |
| `RGK-211` | ladder: an Elements kind not offered (manifest without `genui: offered`, or not `stable`) | 1.11 |
| `RGK-212` | ladder: a code panel where an offered element covers it (`expected` names it) | 1.12 |
| `RGK-213` | ladder: a code panel without `why:` | 1.12 |
| `RGK-214` | a layer the site or the person has off (`sutra`, `elements`, `code`) | 1.11, 1.12 |

### C. Open questions for the gate (recommendation first)

1. **File name of the application document.** The design's artifact names it `app.sutra.yaml`; this draft says `<name>.app.yaml` with header
   `app:`, so that a `.sutra.yaml` file stays one screen (2.1 rule 1). *Recommend `<name>.app.yaml`; the artifact folder holds
   `<name>.app.yaml` and `pages/*.sutra.yaml`.*
2. **Membership written twice** (the application lists its pages, each page writes `app:`). *Recommend keeping both*: a page alone can be
   checked (its `go`, state and actions), and `checkApp` holds them together; a page used by two applications is a fragment instead.
3. **A page's own `remember:`** (2.8 item 1 still refuses `remember: user` on a page's state). *Recommend leaving it refused*: shared and
   remembered values live in the application's state; one place.
4. **`edit` as a panel key versus `form.action`.** The design wrote `edit:` on a table and a grid. A table already edits through
   `form:` with `edit: cells | beside`; a new panel key would be a second way. *Recommend `form.action` + `form.optimistic` and `form:` on a
   grid, as written here.*
5. **`live` and contracts.** A live table writes through its own guarded write path (PROTOCOL 16). *Recommend no `form.action` on `live` at
   1.10*; revisit if a module needs a live table whose writes go to a different contract.
6. **A flow's status words.** Four words, closed. *Recommend closed at 1.10* (a host needing more statuses keeps them in its own data and
   shows them with a `status` panel), and open set (4.15 rule 3) for painters, so a later level may add words.
7. **Who may decide a flow.** Approval is the contract's `approval` and the host's approvals; the approval page is an ordinary page with
   `host: limits.approve`. *Recommend no `approve:` construct in Rachana*: the decision is a write contract like any other.
8. **`fire` across readers.** Events reach only the same reader's open pages. *Recommend keeping it so*; changes other readers make reach a
   page through live entries (1.5) or `refresh`, never through events.
9. **`copy` of rows.** Copy is text only; rows go through `export` (the server writes them). *Recommend keeping it so*, to keep one path for
   data leaving the page.
10. **A Sutra's `confirm:` on an action that calls a write contract.** *Recommend shown as the first line of the host's confirmation, never
    replacing the server's words* (2.18.9); alternative: a warning code. The host's own confirmation is the gate either way.
11. **Preview functions.** A preview may call Core functions and the host's offered maths libraries. *Recommend Core plus the libraries
    the page names in `libraries:`*, so a preview is reproducible from the files alone.
12. **The `analytic` profile's `goto-page`.** *Recommend leaving it* (a page of one analytic Sutra); a later level may lower it onto `go`
    when analytic pages become application pages.
13. **Event payload size** (16 fields, 4 KB). *Recommend as written*; events carry ids and words, not data.
14. **Limits** (40 pages, 12 nav entries, 40 application state values, 16 events, 64 actions per application). These are language limits;
    the generated limits (12 pages, 60 panels a page) are site settings below them. *Recommend as written.*
