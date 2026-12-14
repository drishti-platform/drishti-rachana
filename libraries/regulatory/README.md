<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: regulatory
version: 1.0.0
summary: Capital ratios, risk-weighted assets, large exposures, limit breaches and regulatory returns as typed fragments in generic banking terms; every figure arrives as data.
fragments: 8
language: "1.8"
licence: proprietary (see LICENSE)
---

# Regulatory library

Capital ratios, risk-weighted assets, large exposures, limit breaches and regulatory returns as typed fragments in generic banking terms; every figure arrives as data.

8 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Capital

### `regulatory/capital-ratio-tiles@1`

Capital ratios such as CET1 and leverage as tiles, each against its requirement, with the headroom.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(ratio, capital, exposure, requirement, target, previous) | required. One row per ratio |
| `title` | text | default 'Capital ratios'. The panel's title |
| `as-of` | date | optional. The date of the figures, written in the title |
| `fmt` | format | default 'compact'. How the amounts are written |
| `ratio-fmt` | format | default 'pct2'. How the ratios are written |

Example: `examples/capital-ratio-tiles.sutra.yaml`.

### `regulatory/capital-requirement-waterfall@1`

The capital requirement built up layer by layer - minimum, Pillar 2, buffers - against the ratio actually held.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(layer, share) | required. One row per layer, in order |
| `actual` | number | required. The ratio held, as a share |
| `ratio-label` | text | default 'CET1'. The ratio the layers are of, written in the title |
| `title` | text | default 'Capital requirement stack'. The panel's title |

Example: `examples/capital-requirement-waterfall.sutra.yaml`.

### `regulatory/large-exposure-table@1`

The largest exposures as a share of Tier 1 capital against the large-exposure limit and the reporting threshold.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, exposure, gross, sector, connected_group) | required. One row per client or connected group |
| `tier1` | number | required. Tier 1 capital, the base of the shares |
| `limit-share` | number | default 0.25. The limit as a share of Tier 1 |
| `report-share` | number | default 0.1. The reporting threshold as a share of Tier 1 |
| `top` | integer | default 20. The most names listed |
| `title` | text | default 'Large exposures'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Events: `open`

Example: `examples/large-exposure-table.sutra.yaml`.

### `regulatory/rwa-breakdown-table@1`

Risk-weighted assets by risk type or portfolio with share, change on the reference and the capital requirement.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(line, rwa, previous, approach, exposure) | required. One row per line |
| `requirement-share` | number | default 0.08. The minimum capital as a share of risk-weighted assets |
| `title` | text | default 'Risk-weighted assets'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/rwa-breakdown-table.sutra.yaml`.

### `regulatory/rwa-movement-waterfall@1`

Risk-weighted assets from the opening to the closing figure through drivers - volume, quality, model, method, FX.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(driver, amount) | required. One row per driver, in order |
| `opening` | number | required. The risk-weighted assets at the start |
| `closing` | number | optional. The risk-weighted assets at the end, checked against the drivers |
| `from-label` | text | default 'Opening'. What the opening figure is called, such as Q2 2026 |
| `to-label` | text | default 'Closing'. What the closing figure is called, such as Q3 2026 |
| `title` | text | default 'Risk-weighted assets movement'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/rwa-movement-waterfall.sutra.yaml`.

## Limits and breaches

### `regulatory/limit-breach-list@1`

Open limit breaches as a work list - owner, amount over, days open and state - the worst excess first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(limit_name, used, limit, owner, since, state, kind, note) | required. One row per breach |
| `title` | text | default 'Limit breaches'. The panel's title |
| `as-of` | date | optional. The date the days open are counted to |
| `show-cured` | boolean | default False. Whether cured breaches are listed too |
| `fmt` | format | default 'compact'. How the amounts are written |

Events: `open`

Example: `examples/limit-breach-list.sutra.yaml`.

### `regulatory/limit-usage-heatmap@1`

Limit usage by limit and by date as a shaded grid, so persistent heat and one-day spikes both show.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, date, used, limit) | required. One row per limit and date |
| `warn-at` | number | default 0.8. The share of the limit from which a day counts as Warning |
| `title` | text | default 'Limit usage over time'. The panel's title |

Example: `examples/limit-usage-heatmap.sutra.yaml`.

## Page templates

### `regulatory/capital-overview-page@1`

The capital page - ratios, the requirement stack, risk-weighted assets, their movement and large exposures.

| Parameter | Kind | Notes |
|---|---|---|
| `when` | boolean | optional. A condition: the whole page is left out, with no empty box, where it is false |

Slots: `head`, `stack`, `rwa`, `change`, `concentration`

Example: `examples/capital-overview-page.sutra.yaml`.

