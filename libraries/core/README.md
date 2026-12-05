<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: core
version: 1.5.0
summary: Generic screens for any domain - figures, records, tables, basic charts, forms, states and history - as typed fragments.
fragments: 46
language: "1.3"
licence: proprietary (see LICENSE)
---

# Core library

Generic screens for any domain - figures, records, tables, basic charts, forms, states and history - as typed fragments.

46 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Figures

### `core/gauge-figure@1`

A value against a maximum as a gauge.

| Parameter | Kind | Notes |
|---|---|---|
| `value` | number | required. The amount used |
| `max` | number | required. The maximum the gauge runs to |
| `label` | text | default 'Used'. What the gauge measures |
| `fmt` | format | default 'pct0'. How the figure is written |

Example: `examples/gauge-figure.sutra.yaml`.

### `core/key-figure@1`

One headline number, large, with its label and a caption.

| Parameter | Kind | Notes |
|---|---|---|
| `value` | number | required. The figure |
| `label` | text | default 'Value'. What the figure is |
| `fmt` | format | default 'amount2'. How the figure is written |
| `caption` | text | optional. A line under the figure |
| `delta` | number | optional. The change against a reference, written beside the figure |
| `delta-fmt` | format | default 'signed2'. How the change is written |
| `tone` | enum | default 'accent'. How the figure is toned: by its sign, or one fixed tone |

Example: `examples/key-figure.sutra.yaml`.

### `core/kpi-strip@1`

A row of up to eight headline figures, each with its change against a reference and an optional sparkline.

| Parameter | Kind | Notes |
|---|---|---|
| `items` | list<record{label: text, value: number, delta: number?, caption: text?, open: text?}> | required. The figures in order: { label, value, delta, caption, open }; open is the command a click on the figure raises (open0 ... open7), empty: the figure is not clickable |
| `history` | table(label, date, value) | optional. One row per figure and day, for the sparklines |
| `fmt` | format | default 'amount0'. How the figures are written |
| `delta-fmt` | format | default 'signed0'. How the changes are written |
| `tone` | enum | default 'accent'. How the figures are toned |

Events: `open0`, `open1`, `open2`, `open3`, `open4`, `open5`, `open6`, `open7`

Example: `examples/kpi-strip.sutra.yaml`.

### `core/period-compare@1`

One measure now against the same measure in a reference period, with the change.

| Parameter | Kind | Notes |
|---|---|---|
| `now` | number | required. The measure now |
| `then` | number | required. The same measure in the reference period |
| `label` | text | default 'Now'. What the measure is |
| `then-label` | text | default 'Before'. What the reference period is called |
| `fmt` | format | default 'amount0'. How the measure is written |
| `delta-fmt` | format | default 'signed0'. How the change is written |
| `delta-tone` | enum | default 'sign'. How the change is toned: sign (up is good) or a fixed tone |

Example: `examples/period-compare.sutra.yaml`.

### `core/status-badges@1`

A short row of named states, each toned by its value.

| Parameter | Kind | Notes |
|---|---|---|
| `fields` | columns | required. The states: a list of { label, bind } where bind reads the caller's own data |

Example: `examples/status-badges.sutra.yaml`.

### `core/tile-grid@1`

Up to nine small tiles, each a label, a figure, a change and a tone: results, market moves, counts.

| Parameter | Kind | Notes |
|---|---|---|
| `tiles` | list<record{label: text, value: number, delta: number?, caption: text?}> | required. The tiles in order: { label, value, delta, caption } |
| `title` | text | default 'Tiles'. The grid's title |
| `fmt` | format | default 'amount0'. How the figures are written |
| `delta-fmt` | format | default 'signed0'. How the changes are written |
| `tone` | enum | default 'sign'. How a tile is toned |

Example: `examples/tile-grid.sutra.yaml`.

## Records

### `core/article@1`

A document written in Markdown, with a table of contents of its headings.

| Parameter | Kind | Notes |
|---|---|---|
| `text` | text | required. The document in Markdown |
| `toc` | boolean | default True. Whether a table of contents of the headings is shown |
| `level` | integer | default 2. The heading level a single # is drawn at |
| `title` | text | default ''. The panel's title |
| `when` | boolean | optional. A condition: the article is left out where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `id` | id | optional. The panel's own id, exactly as written; <as>-article when not given |

Example: `examples/article.sutra.yaml`.

### `core/field-list@1`

The facts of one record as label and value.

| Parameter | Kind | Notes |
|---|---|---|
| `record` | record{} | required. The record whose facts are shown |
| `fields` | columns | required. The facts: a list of { label, bind: "@.field", fmt } |
| `title` | text | default 'Facts'. The panel's title |

Example: `examples/field-list.sutra.yaml`.

### `core/nav-tiles@1`

A set of link tiles, each a title, a line of words and a link to a page; for landing and hub pages.

| Parameter | Kind | Notes |
|---|---|---|
| `tiles` | list<record{title: text, text: text, route: text}> | required. One tile per item, in order: { title, text, route }; route is a page of the host as a route address (admin.users, help.article?name=formats) |
| `title` | text | default 'Go to'. The group's title |
| `layout` | enum | default 'columns'. How the tiles sit |
| `limit` | integer | default 50. The most tiles drawn |
| `open` | text | default 'Open'. The words of each tile's link |
| `when` | boolean | optional. A condition: the tiles are left out where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `id` | id | optional. The group's own id, exactly as written; <as>-tiles when not given |

Example: `examples/nav-tiles.sutra.yaml`.

### `core/note@1`

A short note telling the reader how to read the figures beside it.

| Parameter | Kind | Notes |
|---|---|---|
| `text` | text | required. The note |

Example: `examples/note.sutra.yaml`.

### `core/record-card@1`

A record as a card, with its name, a line under it, chosen facts and a status; the head is optional.

| Parameter | Kind | Notes |
|---|---|---|
| `record` | record{name: text?, subtitle: text?, status: text?} | required. The record: the head (name, subtitle, status, each optional) and the fields the facts read |
| `facts` | columns | optional. The facts: a list of { label, bind: "@.field", fmt } over the same record; the record's own fields in their order when not given |
| `title` | text | optional. The card's title when the record has no name (a plain record view); the name when not given |
| `key` | key | optional. A function key (F1 to F12) that scrolls to the card; none when not given |
| `code` | text | optional. A short tag shown at the right of the card's header, such as a mnemonic |
| `when` | boolean | optional. A condition: the card (and its status) is left out where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `phone` | phone | optional. How the card shows on a phone: a tier (must, glance, more, desk) or { tier, rows, columns, sort } |
| `id` | id | optional. The panel's own id, exactly as written (not scoped to the use's as:), so function keys, events and links name it; when not given the id is <as>-card |

Slots: `footer`

Example: `examples/record-card.sutra.yaml`.

### `core/record-list@1`

A list of records with status chips, a second line under a cell and an action on each row (edit, disable, revoke).

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(key) | required. The records |
| `columns` | columns | required. The columns: label, bind over a row as @.name, fmt, tone (status for a chip), link, sub (a second line, a template over the row) |
| `actions` | emits | required. The row actions, at most 6, as a panel writes row-actions: [{ id, label, icon, tone, confirm, requires, when, do: [effects] }]; label and confirm are templates over the row, when an expression over it |
| `title` | text | default 'Records'. The panel's title |
| `search` | boolean | default True. Whether the reader can search the rows |
| `limit` | integer | default 200. The most rows drawn |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |
| `when` | boolean | optional. A condition: the list is left out where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `where` | fn(record{}) -> boolean | optional. A condition each row must meet to be shown: lambda r: r.status != 'closed' |
| `emits` | emits | optional. The events a click on a row raises, written as a panel writes them |
| `phone` | phone | optional. How the list shows on a phone: a tier (must, glance, more, desk) or { tier, rows, columns, sort } |
| `id` | id | optional. The panel's own id, exactly as written; <as>-list when not given |

Example: `examples/record-list.sutra.yaml`.

### `core/source-note@1`

The foot of a screen over published data: publisher, dataset, retrieval date, licence.

| Parameter | Kind | Notes |
|---|---|---|
| `publisher` | text | required. Who published the data |
| `dataset` | text | optional. The dataset or table |
| `retrieved` | text | optional. The day it was retrieved, as you want it written |
| `licence` | text | optional. The licence it is published under |

Example: `examples/source-note.sutra.yaml`.

### `core/tabbed-views@1`

One tab for each element of a list, each tab holding the panels you give, read against that element.

| Parameter | Kind | Notes |
|---|---|---|
| `each` | list<record{}> | required. The list: one tab for each record |
| `tab-title` | fn(record{}) -> text | required. Names a tab from its record: lambda leg: 'Leg ' + leg.LEG |
| `tab-when` | fn(record{}) -> boolean | default 'lambda t: true'. Which parts get a tab: lambda v: v.SHOWN; every part when not given |
| `title` | text | default 'Views'. The panel's title |
| `layout` | enum | default 'tabs'. tabs shows one at a time, columns puts them side by side |
| `key` | key | optional. A function key (F1 to F12) that scrolls to the panel; none when not given |
| `code` | text | optional. A short tag shown at the right of the panel's header, such as a mnemonic |
| `when` | boolean | optional. A condition: the panel is left out, with no empty box, where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `id` | id | optional. The panel's own id, exactly as written (not scoped to the use's as:), so function keys, events and links name it; when not given the id is <as>-views |

Slots: `body`

Example: `examples/tabbed-views.sutra.yaml`.

## Tables

### `core/data-table@1`

A sortable, searchable table of rows with the columns you give, totals and a row event.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(key) | required. The rows |
| `columns` | columns | required. The columns: label, bind over a row as @.name, fmt, total |
| `title` | text | default 'Table'. The panel's title |
| `search` | boolean | default True. Whether the reader can search the rows |
| `limit` | integer | default 200. The most rows drawn |
| `total-label` | text | default 'Total'. The label of the totals row |
| `key` | key | optional. A function key (F1 to F12) that scrolls to the table; none when not given |
| `code` | text | optional. A short tag shown at the right of the panel's header, such as a mnemonic |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |
| `when` | boolean | optional. A condition: the table is left out, with no empty box, where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `where` | fn(record{}) -> boolean | optional. A condition each row must meet to be shown: lambda r: r.AMT_USD > 0 |
| `more-label` | text | optional. The words that say rows were left out by the limit, words or a template of your own; the panel's own '<n> more' when not given |
| `children` | fn(record{}) -> list<record{}> | optional. Nests rows: gives the child rows of a row (lambda r: r.CHILDREN); the table then expands as a tree, and a row it returns nothing for is a leaf |
| `expand` | integer | optional. With children, how many levels start open (99: every level); the panel's own default when not given |
| `highlight` | fn(record{}) -> boolean | optional. A condition that marks a row as the current one: lambda r: r.LEI == $.LEI |
| `emits` | emits | optional. The events a click raises, written as a panel writes them: [{ name: open, on: row-click, payload: { id: { bind: "@.ID", type: id } } }]; a use reads them as @parent.open.id in its children |
| `form` | form | optional. A form the table opens for a row, written as a panel writes its form key |
| `pivot` | pivot | optional. A pivot over the same rows the reader can switch to, written as a panel writes its pivot key: { fields: [...], rows: [...], columns: [...], values: [{ field, agg }] } |
| `phone` | phone | optional. How the table shows on a phone: a tier (must, glance, more, desk) or { tier: glance, rows: 5, columns: [Name], sort: -Name } |
| `id` | id | optional. The panel's own id, exactly as written (not scoped to the use's as:), so function keys, events and links name it; when not given the id is <as>-table |

Example: `examples/data-table.sutra.yaml`.

### `core/drill-table@1`

A table that groups its rows by a list of levels, outermost first, and opens down them in place.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(key) | required. Rows holding every level column and measure |
| `levels` | columns | required. The columns that group the rows, outermost first: a list of your own column names |
| `columns` | columns | required. The columns: the levels and the measures, each { label, bind: "@.field", fmt, total } |
| `title` | text | default 'Drill'. The panel's title |

Example: `examples/drill-table.sutra.yaml`.

### `core/headline-list@1`

Dated items with a headline, a source and a link: news, announcements, filings.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, headline, source, link) | required. One row per item |
| `title` | text | default 'Headlines'. The panel's title |
| `limit` | integer | default 20. The most items shown |
| `date-fmt` | format | default 'date'. How the date is written |

Events: `open`

Example: `examples/headline-list.sutra.yaml`.

### `core/headline-rail@1`

A narrow list of the latest headlines for the side of a screen: date, headline and source, no search.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, headline, source, link) | required. One row per item |
| `title` | text | default 'Headlines'. The rail's title |
| `limit` | integer | default 8. The most items shown |
| `date-fmt` | format | default 'date'. How the date is written |

Events: `open`

Example: `examples/headline-rail.sutra.yaml`.

### `core/held-changes@1`

The changes waiting on a live table - your own, and for an approver the others' held changes to decide.

| Parameter | Kind | Notes |
|---|---|---|
| `changes` | table(change, state, summary, by, at, message) | required. The pending changes of a live table (<name>.changes) |
| `decide` | enum | default 'cells'. How an approver decides a held change: in the state cell, in a record panel beside the list, or not here (none) |
| `order` | id | default 'at'. The field of when a change was made or last moved, newest first (at; name your own when you map the columns: a mapping does not rename an order) |
| `title` | text | default 'Pending changes'. The panel's title |

Example: `examples/held-changes.sutra.yaml`.

### `core/live-table@1`

A live table of the host, read a window at a time and kept current by key, optionally with the host's edits.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(key) | required. The live table (a data entry with table and key), one row per record |
| `columns` | columns | required. The columns: a list of { label, bind: "@.field", fmt, tone }, each reading one field |
| `order` | id | required. The field the rows are ordered by (a time or a version) |
| `direction` | enum | default 'desc'. The order's direction: desc (newest first, new rows on top) or asc |
| `edit` | enum | default 'none'. How the host's edits are offered: none (read only), cells (in the grid) or beside (a record panel) |
| `title` | text | default 'Live table'. The panel's title |
| `window` | integer | default 200. The rows read and followed at a time |

Example: `examples/live-table.sutra.yaml`.

### `core/measure-table@1`

A list as a table - a name and two measures, the first totalled, the second toned by sign.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, first, second) | required. One row per name |
| `title` | text | default 'Measures'. The panel's title |
| `name-label` | text | default 'Name'. Heading of the name column |
| `first-label` | text | default 'Value'. Heading of the first measure |
| `first-fmt` | format | default 'amount0'. How the first measure is written |
| `second-label` | text | default 'Change'. Heading of the second measure |
| `second-fmt` | format | default 'signed2'. How the second measure is written |

Example: `examples/measure-table.sutra.yaml`.

### `core/pager@1`

Previous and next links for a long list, as route links that change the page argument.

| Parameter | Kind | Notes |
|---|---|---|
| `page` | integer | required. The current page, from 1 |
| `pages` | integer | required. How many pages there are |
| `previous` | text | default 'Previous'. The words of the link to the page before |
| `next` | text | default 'Next'. The words of the link to the page after |
| `label` | text | default 'Page'. The word before the numbers: Page 2 of 5 |
| `when` | boolean | optional. A condition: the pager is left out where it is false |
| `id` | id | optional. The panel's own id, exactly as written; <as>-pager when not given |

Example: `examples/pager.sutra.yaml`.

### `core/pivot-table@1`

A cross-tabulation of one measure by a row field and a column field, with totals and an optional heat scale.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(key) | required. Rows at any grain; the three fields named below are read from them |
| `by` | id | required. The column of your rows whose values run down the side |
| `across` | id | required. The column of your rows whose values run across the top |
| `value` | id | required. The numeric column that is added up |
| `agg` | enum | default 'sum'. How the measure is added up |
| `fmt` | format | default 'amount0'. How the measure is written |
| `heat` | boolean | default False. Whether cells are shaded by size |
| `totals` | boolean | default True. Whether row and column totals are shown |
| `title` | text | default 'Cross-tab'. The panel's title |

Example: `examples/pivot-table.sutra.yaml`.

### `core/row-picker@1`

A compact table whose rows, clicked, raise an event with the row's id - the master of a master-detail screen.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, name, type, amount, date) | required. One row per item |
| `title` | text | default 'Pick one'. The panel's title |
| `name-label` | text | default 'Name'. Heading of the name column |
| `type-label` | text | default 'Type'. Heading of the type column |
| `amount-label` | text | default 'Amount'. Heading of the amount column |
| `date-label` | text | default 'Date'. Heading of the date column |
| `amount-fmt` | format | default 'amount0'. How the amount is written |

Events: `select`

Example: `examples/row-picker.sutra.yaml`.

### `core/tree-table@1`

A hierarchy given as rows with a parent column, shown as an expanding table with measures per node.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, parent, name) | required. One row per node |
| `title` | text | default 'Hierarchy'. The panel's title |
| `open` | integer | default 1. How many levels start open |
| `key` | key | optional. A function key (F1 to F12) that scrolls to the tree; none when not given |
| `code` | text | optional. A short tag shown at the right of the panel's header, such as a mnemonic |
| `when` | boolean | optional. A condition: the tree is left out, with no empty box, where it is false |
| `span` | integer | optional. The width in grid columns (1 to 12) on a wide screen |
| `phone` | phone | optional. How the tree shows on a phone: a tier (must, glance, more, desk) or { tier, rows, columns, sort } |
| `id` | id | optional. The panel's own id, exactly as written (not scoped to the use's as:), so function keys, events and links name it; when not given the id is <as>-tree |

Example: `examples/tree-table.sutra.yaml`.

### `core/use-bar-table@1`

Rows with a measure against its limit, the share used drawn as a bar in the cell, the fullest first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, value, limit, change) | required. One row per name |
| `title` | text | default 'Use of limits'. The panel's title |
| `name-label` | text | default 'Name'. Heading of the name column |
| `warn-at` | number | default 0.8. The share of the limit from which the state is Warning |
| `fmt` | format | default 'amount0'. How the measure and the limit are written |
| `change-fmt` | format | default 'signed0'. How the change is written |

Example: `examples/use-bar-table.sutra.yaml`.

## Charts

### `core/area-stack@1`

Series stacked as areas over time, with an optional horizontal limit.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(x) | required. One row per x, one column per series |
| `series` | columns | required. The columns to stack, in order: a list of { label, value } where value is your own column name |
| `title` | text | default 'Stacked areas'. The panel's title |
| `limit` | number | optional. A horizontal limit drawn across the stack |
| `limit-label` | text | default 'Limit'. What the limit is called |
| `unit` | text | default ''. The unit, written beside the values |

Example: `examples/area-stack.sutra.yaml`.

### `core/distribution@1`

A histogram of one numeric column, with an optional marked value.

| Parameter | Kind | Notes |
|---|---|---|
| `values` | list<number> | required. The values to count into bins |
| `title` | text | default 'Distribution'. The panel's title |
| `bins` | integer | default 40. How many bins |
| `marker` | number | optional. A value to mark, such as a mean or a threshold |
| `marker-label` | text | default 'Marker'. What the marked value is called |
| `fmt` | format | default 'compact'. How the values are written |
| `unit` | text | default ''. The unit, written beside the values |

Example: `examples/distribution.sutra.yaml`.

### `core/donut-breakdown@1`

The shares of a whole as a donut.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(label, value) | required. One row per slice |
| `title` | text | default 'Mix'. The panel's title |
| `fmt` | format | default 'amount0'. How the values are written |

Events: `slice`

Example: `examples/donut-breakdown.sutra.yaml`.

### `core/network-graph@1`

Nodes and edges: who is connected to whom, grouped by colour.

| Parameter | Kind | Notes |
|---|---|---|
| `nodes` | table(id, label, group) | required. One row per node |
| `edges` | table(from, to, label) | required. One row per edge |
| `title` | text | default 'Network'. The panel's title |
| `layout` | enum | default 'force'. How the nodes are laid out |

Example: `examples/network-graph.sutra.yaml`.

### `core/ranked-bars@1`

One horizontal bar a row, labelled and sized by a value.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(label, value) | required. One row per bar |
| `title` | text | default 'Ranking'. The panel's title |
| `fmt` | format | default 'amount0'. How the values are written |
| `tone` | enum | default 'accent'. How the bars are toned |

Events: `bar`

Example: `examples/ranked-bars.sutra.yaml`.

### `core/scatter-plot@1`

Points by two measures, optionally sized, grouped by colour and labelled.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(x, y, label, group, size) | required. One row per point |
| `title` | text | default 'Scatter'. The panel's title |
| `x-label` | text | required. What x measures |
| `y-label` | text | required. What y measures |
| `x-fmt` | format | default 'amount2'. How x is written |
| `fmt` | format | default 'amount2'. How y is written |

Example: `examples/scatter-plot.sutra.yaml`.

### `core/series-line@1`

A line of one series: x along the bottom, y up the side.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(x, y) | required. One row per point, in x order |
| `title` | text | default 'Series'. The panel's title |
| `fmt` | format | default 'amount2'. How the values are written |
| `unit` | text | default ''. The unit, written beside the values |
| `step` | boolean | default False. Whether the line steps between points instead of joining them |
| `mark` | text | optional. An x value to mark |

Example: `examples/series-line.sutra.yaml`.

### `core/steps-waterfall@1`

From a starting total to an ending total through signed steps.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(label, value, total) | required. One row per step, in order |
| `title` | text | default 'Bridge'. The panel's title |
| `fmt` | format | default 'signed0'. How the amounts are written |
| `unit` | text | default ''. The unit, written beside the amounts |
| `sum-label` | text | default 'Total'. What the closing figure is called |

Example: `examples/steps-waterfall.sutra.yaml`.

## Forms

### `core/entry-form@1`

A form of the fields you list, checked by their types and your rules, that raises submit with the values or cancel.

| Parameter | Kind | Notes |
|---|---|---|
| `fields` | list<record{id: text, label: text, type: text?, required: boolean?, options: list<text>?, default: text?, initial: text?, placeholder: text?, pattern: text?}> | required. The fields, in order: { id, label, type (text, number, date, enum, bool, textarea, money, datetime; at language 1.4 also password, checklist, radio, code), required, options (an enum's choices), default (a value, or =<expression> over the other fields), initial (language 1.4: an expression over the screen, such as $.name, for the starting value; never for a password), placeholder, pattern } |
| `rules` | list<record{rule: text, message: text}> | default []. Checks over the fields' ids that must hold before the form is sent: { rule: "qty <= 1000", message: "At most 1,000" } |
| `title` | text | default 'Enter'. The panel's title |
| `submit-label` | text | default 'Submit'. The Submit button's text |
| `cancel-label` | text | default 'Cancel'. The Cancel button's text |

Events: `submit`, `cancel`

Example: `examples/entry-form.sutra.yaml`.

### `core/stepped-form@1`

A longer form in named steps, checked as a whole before it is sent, that raises submit with the values or cancel.

| Parameter | Kind | Notes |
|---|---|---|
| `steps` | list<record{id: text, label: text}> | required. The steps, in order: { id, label } |
| `fields` | list<record{id: text, label: text, step: text, type: text?, required: boolean?, options: list<text>?}> | required. The fields, in order, each naming its step: { id, label, step, type, required, options } |
| `rules` | list<record{rule: text, message: text}> | default []. Checks over the fields' ids that must hold before the form is sent |
| `title` | text | default 'Enter'. The panel's title |
| `submit-label` | text | default 'Submit'. The Submit button's text |
| `cancel-label` | text | default 'Cancel'. The Cancel button's text |

Events: `submit`, `cancel`

Example: `examples/stepped-form.sutra.yaml`.

## States and feedback

### `core/alert-banner@1`

A line across the screen, shown only while its condition holds.

| Parameter | Kind | Notes |
|---|---|---|
| `show` | boolean | required. Whether the banner is shown |
| `text` | text | required. The words of the banner |
| `label` | text | default 'Notice'. The word that heads the banner |

Example: `examples/alert-banner.sutra.yaml`.

### `core/exceptions-list@1`

What needs the reader now, most severe first: a severity, a sentence and the command that opens the detail.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(severity, message, key, open) | required. One row per exception |
| `title` | text | default 'Needs you'. The panel's title |
| `empty` | text | default 'Nothing needs you.'. The words shown when there are no rows |

Events: `open`

Example: `examples/exceptions-list.sutra.yaml`.

### `core/freshness-badge@1`

How old the data is, and whether it is older than it should be.

| Parameter | Kind | Notes |
|---|---|---|
| `as-of` | date | required. The day the data was loaded or published |
| `stale-days` | integer | default 1. The age in days beyond which the data is stale |
| `label` | text | default 'As of'. What the date is called |

Example: `examples/freshness-badge.sutra.yaml`.

### `core/page-state@1`

A whole page that is a state: not found, access denied, module off, needs data, needs arguments, under construction.

| Parameter | Kind | Notes |
|---|---|---|
| `is` | enum | required. Which state: not-found, denied, unavailable (module off), needs-data, needs-args, not-yet, soon (under construction), error or info; it sets the tone |
| `text` | text | required. The words that say what happened |
| `heading` | text | default ''. The heading; none when not given |
| `code` | text | optional. A code the host owns, shown as written (for support to quote) |
| `hint` | text | default ''. What the reader can do next |
| `links` | emits | default []. Up to four links, each { label, link: { route: home } } or { label, link: { route: x, args: { id: "'7'" } } } (route links, SPEC 2.11.8) |
| `actions` | actions | optional. Up to four buttons, each { id, label, icon, tone, do: [effects] } (for example Open the lens), drawn as the alert's actions beside its links |
| `id` | id | optional. The panel's own id, exactly as written; <as>-state when not given |

Example: `examples/page-state.sutra.yaml`.

## History and comparison

### `core/audit-trail@1`

Who changed what and when: actor, time, field, the value before and after.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(at, actor, action, field, before, after) | required. One row per change |
| `title` | text | default 'Changes'. The panel's title |
| `limit` | integer | default 100. The most changes shown |

Example: `examples/audit-trail.sutra.yaml`.

### `core/calendar-list@1`

The next dated items in order: a date, a time, a title and a kind, such as releases, meetings and cut-offs.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, time, title, kind, open) | required. One row per item |
| `title` | text | default 'Coming up'. The panel's title |
| `limit` | integer | default 8. The most items shown |
| `date-fmt` | format | default 'date'. How the date is written |

Events: `open`

Example: `examples/calendar-list.sutra.yaml`.

### `core/change-feed@1`

What changed since a reference time, largest move first, each with its why and the command that explains it.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(key, measure, before, after, change, why, kind, open) | required. One row per change |
| `title` | text | default 'Since the last cut-off'. The panel's title |
| `since` | text | optional. The reference time, written in the title: words such as yesterday 17:00, or a template such as ${first($.meta).SINCE} |
| `fmt` | format | default 'amount0'. How the values are written |
| `change-fmt` | format | default 'signed0'. How the change is written |
| `limit` | integer | default 20. The most changes shown |
| `empty` | text | default 'Nothing has moved since then.'. The words shown when there are no rows |

Events: `open`

Example: `examples/change-feed.sutra.yaml`.

### `core/compare-ab@1`

Two records side by side, field by field, with the differences marked and the numeric differences computed.

| Parameter | Kind | Notes |
|---|---|---|
| `a` | record{} | required. The first record |
| `b` | record{} | required. The second record |
| `fields` | list<record{field: text, label: text, fmt: text?}> | required. The fields compared, in order: a list of { field, label, fmt } where field is the records' own field name |
| `a-label` | text | default 'A'. What the first record is called |
| `b-label` | text | default 'B'. What the second record is called |
| `only-different` | boolean | default False. Whether fields with equal values are left out |
| `title` | text | default 'Compare'. The panel's title |

Example: `examples/compare-ab.sutra.yaml`.

### `core/event-timeline@1`

Dated events with a label, a detail line and a status.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, label, detail, status) | required. One row per event |
| `title` | text | default 'History'. The panel's title |

Example: `examples/event-timeline.sutra.yaml`.

### `core/version-diff@1`

Rows added, removed and changed between two versions of a keyed table.

| Parameter | Kind | Notes |
|---|---|---|
| `before` | table(key) | required. The old version |
| `after` | table(key) | required. The new version, with the same columns |
| `columns` | columns | required. The columns to show: a list of { label, bind: "@.field", fmt } |
| `title` | text | default 'Changes'. The title of the three tables |

Example: `examples/version-diff.sutra.yaml`.

