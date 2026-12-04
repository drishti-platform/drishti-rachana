<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. Drishti Rachana Libraries. Proprietary: see LICENSE. -->
# Proposals for core

Two things the `genomics` library asked of the language and of `core`. Neither is built; each is a proposal for the owner to accept,
change or decline. Both would be additive: nothing written at level 1.4 changes meaning.

## 1. A letter-per-cell matrix

**Need.** Genomics shows sequences and calls as one letter per cell: bases (A, C, G, T) along a region for several samples, amino acids
along a protein, a genotype per sample and variant. Today the closest panel is a `table` with one column per position, which breaks
at about twenty positions, cannot colour a cell by its letter and cannot keep a row label fixed while the cells scroll.

**Shape.** A panel kind `cells` (a name for the owner to settle) over rows of `{row, column, value}` or over a table whose columns are the
positions:

- `rows` and `columns` are keys of the data (or the order given by `sort`); the panel places each `value` (one to three characters) in
  its cell; a missing pair is an empty cell, never a zero.
- `tone` is a template read per cell, as a column's tone is (`tone: "${switch(@.value, 'A', 'ok', 'T', 'warn', '')}"`), so the host
  colours by letter or by a flag and the words stay readable without colour.
- A row `label` stays at the left; the column labels sit above and may be thinned (every tenth position) with `labelEvery`.
- Limits: 200 columns and 500 rows per panel; `more` says how many were left out, as `group` does.
- ViewModel: `PanelView.data` `Cells {columns: [{key, label}], rows: [{key, label, cells: [{value, tone?}]}], more}`; a painter that
  does not know the kind is refused it by contract, as with `prose` (contract 1.5).

**Not in the proposal.** Alignment, reading of the letters, or any interpretation: the letters arrive as data, as every figure does.

**Open questions.** One kind for all letter grids or `cells` plus a `heat` mode for numbers; whether a cell may be clicked (it would need
the `row-click` of a table first, see SPEC 2.11.18 "Not changed").

## 2. A chromosome-aware axis with reference lines

**Need.** The `genomics/association-manhattan-chart` takes a cumulative position (`x`) that the caller computes, and the significance
line is a marker value the caller supplies. A caller without the chromosome lengths cannot draw the chart, and two callers on
different reference builds draw different charts from the same data.

**Shape.** Two additions to the `chart` panel, usable by any domain:

- `axis: { x: { kind: genome, build: GRCh38 } }`: the x field is a chromosome name and a position within it; the host owns the table of
  chromosome lengths per build (a host resource like the icon set, named in `rachana.lang.json`), places the chromosomes in order
  (1 to 22, X, Y, M), alternates their tone and labels the ticks with the chromosome names. An unknown build or chromosome is an error
  (`RCH-20xx`, with the nearest build name), never a silent plot.
- `refLines: [ { value: "7.3", label: "Genome-wide significance", tone: warn, axis: y } ]`: a horizontal or vertical line at a value read
  as an expression, with its label in the legend and in the chart's text. The histogram already has `markers`; this is the same
  idea for line, scatter and bar charts, so one word serves both.

**Why in the language.** A fixed table of chromosome lengths is data that must be right and identical everywhere; a fragment would
copy it (and drift), a host resource keeps one copy with the build named in the Sutra.

**Open questions.** Which builds ship (GRCh37, GRCh38, T2T-CHM13); whether non-human genomes use the same `kind` with a host-supplied
table; whether `refLines` replaces `markers` of the histogram in a later level.
