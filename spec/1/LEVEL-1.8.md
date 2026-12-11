<!-- Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../LICENSE-SPEC.md. -->
# The Rachana specification, `rachana: 1`: language level 1.8, linked brushing and the page clock

**Normative.** This file is part of [the Rachana specification](SPEC.md): section 2.15 of its document model, kept in a file of its own so that
each file stays readable. Every convention, section number and code of SPEC.md holds here. It ships in Rachana 1.8.

### 2.15 Level 1.8: linked brushing and the page clock [since 1.8]

Level 1.8 adds the words a Sutra uses to say **which panels of a page are linked** (a brush on one filters or highlights the others) and **which
clock a table follows**. It adds names only; it never changes what a name of an earlier level means.

- **A Sutra below 1.8 that writes one of these names** is `RCH-2008`, with the usual words (2.1 rule 4).
- **Nothing here changes a Sutra of level 1.0 to 1.6**: the same text gives the same compile result, byte for byte. A Sutra of level 1.8 that writes
  none of the names gives the same view as at 1.6, byte for byte (the contract stays what it was).
- A Sutra names no brush state, no event, no tool and no address: it says only the words below. The painter owns the selection, the history and
  the re-asking of every figure (a brush never leaves the browser to add up rows it holds).

#### 2.15.1 `interact` at the top of a Sutra and on a page [since 1.8]

```yaml
interact: filter          # filter | highlight | none   (absent: none, as before level 1.8)
```

One word. `filter`: a brush on a panel narrows what the other panels show. `highlight`: it marks what it selects in the others and narrows nothing.
`none`: no linking. Linking is **opt-in per page**: with `filter` or `highlight` every panel of the page joins the one link group unless it says
`interact: none`; the panels that hold or describe other panels (`group`, `prose`, `image`, `alert`, `host`, `form`, `tabs`, `links`, `provenance`) do
not join by default. A mapping here is `RCH-2012` (the mapping is for a panel); a word that is not one of the three is `RCH-2012`.

In a Sutra of the analytic profile with `pages:` each page may carry its own `interact:` (the same three words); a page without one takes the
document's. A page word below 1.8 is `RCH-2008`; a bad word is `RCH-2301`.

#### 2.15.2 `interact` on a panel [since 1.8]

```yaml
- { id: by-desk, kind: chart, type: bar, rows: $.trades, x: desk, y: qty, interact: { brush: pick, by: [desk], group: risk, as: highlight } }
- { id: total, kind: metric, value: "count($.trades)", interact: none }
```

`none` leaves the panel out of the linking. Otherwise a mapping, every key optional:

| Key | Words | Meaning |
|---|---|---|
| `brush` | `pick`, `x` | what the panel publishes: a mark or a row (`pick`), or a range along the x axis (`x`); absent: the painter's default for the kind |
| `by` | a field, or a list of 1 to 8 fields | the fields of the panel's rows the brush is by |
| `group` | a name: lower case letters, digits and `-`, starting with a letter | the link group; absent: the page's one group |
| `as` | `filter`, `highlight` | what the others do with this panel's brush; absent: the page's word, else `filter` |

A panel's mapping **joins the page's linking by itself** when the page writes no `interact:` (the default word is then `filter`). Refusals, each
in words: `RCH-2012` a value that is not one of the words (`brush: lasso`, `as: dim`, `as: none` (write `interact: none`), a bad group name, an
empty `by`, a panel word other than `none` such as `interact: filter`, a panel inside a tab, which takes its tabs panel's); `RCH-2011` a key that is
not `brush`, `by`, `group` or `as`; `RCH-2029` a `by` that names a field the panel's rows lack.

**What the compiler knows of a panel's rows** (for `RCH-2029`): the declared `fields` of the data entry named by `rows: $.<entry>`, else the keys of
the rows written in that entry, else (when `rows` is not an entry of `data:`) the fields its `columns` read (`@.field`). The rows of a host table
(`{ table: ... }` without `fields`) are the host's: `by` is then not checked here.

**The view.** Every panel that joins or opts out carries `interact`, the one resolved mapping `{ as, brush?, by?, group? }` (`{ as: "none" }` for a panel
left out); a panel the Sutra says nothing about has none (ViewModel contract 1.7).

#### 2.15.3 `as-of` on a data entry: the page clock [since 1.8]

```yaml
data:
  trades: { table: trades, key: [id], as-of: follow }   # follow | fixed | 2026-12-01
```

`follow`: the entry is read again at each step of the page's clock. `fixed`: it stays where it was read. A date `YYYY-MM-DD` (a real day): it is pinned to
that date. Another word, or a date that is not a day, is `RCH-2012`; below 1.8, `RCH-2008`. The data plan of a table entry carries it as `asOf`; each panel
that reads `$.<entry>` carries it in the view as `asOf`. An entry without it says nothing, as before: its table is read as today's, and the host decides
how a table that cannot answer as-of shows ("live only").

#### 2.15.4 Contract 1.7

Appended to 1.6 by the same rules (optional, after the fields of its record, left out when unused). `PanelView.interact` (after `landmark`) and
`PanelView.asOf` (after `interact`). `contract` is `"1.7"` only when a panel carries one of them. A build for a painter that speaks 1.6
(`Request.forPainter("1.6")`) **cuts** both and refuses nothing: the panels are then drawn unlinked, on today's rows, as before.
