<!-- Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../LICENSE-SPEC.md. -->
# The Rachana specification, `rachana: 1`: language level 1.8, a chart figure with its own format

**Normative.** This file is part of [the Rachana specification](SPEC.md): section 2.16 of its document model, kept in a file of its own so that
each file stays readable. Every convention, section number and code of SPEC.md holds here. It ships in the release after Rachana 1.8.0, which carried level 1.7.

### 2.16 Level 1.8: a chart figure with its own format [since 1.8]

Level 1.8 adds one form: a figure of a chart's `y`, or of a combo's `secondary`, may be written as a mapping `{ field, fmt }`. It adds a name only; it never changes what a name of an
earlier level means.

- **A Sutra below 1.8 that writes the form** is `RCH-2008`, with the usual words (2.1 rule 4).
- **Nothing here changes a Sutra of level 1.0 to 1.7**: the same text gives the same compile result, byte for byte. A Sutra of level 1.8 whose chart
  writes its figures as names alone gives the same view as at 1.7, byte for byte.

#### 2.16.1 The figure item of a chart's `y` [since 1.8]

```yaml
- { id: c, kind: chart, rows: $.months, x: month, y: [ { field: revenue, fmt: amount0 }, { field: margin, fmt: pct2 }, volume ], agg: sum, type: combo }
```

`y` is a field name, or a list of 1 to 12 items, each a field name (as before) or a mapping:

| Key | Words | Meaning |
|---|---|---|
| `field` | a field of the rows (required) | the figure |
| `fmt` | a format name | the figure's own format: it wins over the panel's `fmt` for this figure, and a painter uses it for the series' axis, labels and tooltip |

A figure written as a name, or as a mapping without `fmt`, takes the panel's `fmt`, as before. The format names are those of 2.9 and the host's packs; an
unknown name is `RCH-2020` at 1.4 and above, with the nearest known name as a hint (the check of every `fmt:` of a Sutra).

**Refusals, each in words.** `RCH-2008` below 1.8; `RCH-2029` a mapping with a key other than `field` and `fmt`, without a `field`, with a field that is not a name of
the rows, or with a `fmt` that is not text; `RCH-2029` a list of more than twelve figures. The rules of 2.15.8 on the number of figures of a chart type (a box
holds five, a funnel and a calendar one) count an item as one figure.

**The view.** The format of a figure is `Measure.fmt` of its `DataChart.y` (a figure's format has been in the contract since 1.1): contract 1.8 does not exist,
the stamp of a chart that writes the form is the one it had. A painter that reads an older view draws
every figure with the panel's format, as it did.

#### 2.16.2 The same item in a combo's `secondary` [since 1.8]

`secondary` (2.15.8: the figures drawn as lines on the second axis of a `combo`) takes the same item, with the same keys, the same rules and the same
refusals as `y` (2.16.1): a field name, or a list of 1 to 6 items, each a field name or `{ field, fmt }`; the item's `fmt` wins over the panel's `fmt`
for that figure and reaches the view as `Measure.fmt` of `DataChart.secondary`; a name takes the panel's `fmt`, as before.

```yaml
- { id: c, kind: chart, rows: $.months, x: month, y: [ { field: revenue, fmt: amount0 } ], secondary: [ { field: margin, fmt: pct2 } ], agg: sum, type: combo }
```

`RCH-2008` below 1.8; `RCH-2029` for a wrong item or more than six figures (the bound of 2.15.8); an item in `secondary` of a chart that is not a combo is
`RCH-2023` as a name is. Names alone read as before at every level.
