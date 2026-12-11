<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: credit-risk
version: 1.0.0
summary: Counterparty exposure, concentration, rating quality, impairment stages and loss parameters as typed fragments; every figure arrives as data.
fragments: 10
language: "1.8"
licence: proprietary (see LICENSE)
---

# Credit risk library

Counterparty exposure, concentration, rating quality, impairment stages and loss parameters as typed fragments; every figure arrives as data.

10 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Exposure and concentration

### `credit-risk/counterparty-exposure-table@1`

Counterparties ranked by exposure with rating, collateral, net exposure and the share of limit used.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(counterparty, exposure, limit, rating, pfe, collateral, sector, country) | required. One row per counterparty |
| `title` | text | default 'Counterparty exposure'. The panel's title |
| `top` | integer | default 20. The most counterparties listed; the totals cover all |
| `sort-by` | text | default 'exposure'. What ranks the rows: exposure, or used for the share of limit used |
| `warn-at` | number | default 0.8. The share of the limit from which a row reads Warning |
| `fmt` | format | default 'compact'. How exposure, collateral and PFE are written |

Events: `open`

Example: `examples/counterparty-exposure-table.sutra.yaml`.

### `credit-risk/exposure-breakdown-bars@1`

Exposure by sector, country, rating band or product as ranked bars with each share of the total.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(group, exposure, limit) | required. One row per group |
| `title` | text | default 'Exposure by group'. The panel's title |
| `dimension-label` | text | default 'Sector'. What the groups are, written in the summary line |
| `top` | integer | default 12. The most groups drawn; the rest are folded into Other |
| `show-share` | boolean | default True. Whether each bar's label states its share of the total |
| `fmt` | format | default 'compact'. How exposure is written |

Example: `examples/exposure-breakdown-bars.sutra.yaml`.

## Credit quality

### `credit-risk/pd-lgd-ead-table@1`

Credit risk parameters by obligor or segment - PD, LGD, EAD, expected loss and its rate, largest loss first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, pd, lgd, ead, expected_loss, rating, rwa) | required. One row per obligor or segment |
| `title` | text | default 'Credit risk parameters'. The panel's title |
| `grain-label` | text | default 'Segment'. Heading of the name column |
| `limit` | integer | default 50. The most rows drawn; the totals cover all |
| `fmt` | format | default 'compact'. How amounts are written |

Events: `open`

Example: `examples/pd-lgd-ead-table.sutra.yaml`.

### `credit-risk/rating-distribution-bars@1`

Exposure or count by rating grade in grade order, with the investment-grade share stated.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(rating, exposure, count, order) | required. One row per rating grade |
| `title` | text | default 'Exposure by rating grade'. The panel's title |
| `measure` | text | default 'exposure'. What the bars show: exposure, or count for the number of names |
| `investment-grade-until` | text | default 'BBB-'. The lowest grade still counted as investment grade |
| `fmt` | format | default 'compact'. How exposure is written |

Example: `examples/rating-distribution-bars.sutra.yaml`.

### `credit-risk/rating-migration-matrix@1`

Movement between rating grades over a period, from-grade down and to-grade across, with upgrades and downgrades counted.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(from_grade, to_grade, count, exposure, from_order, to_order) | required. One row per pair of grades |
| `title` | text | default 'Rating migration'. The panel's title |
| `measure` | id | default 'count'. What each cell shows: count for the names, or exposure |
| `period-label` | text | default ''. The period the moves are over, such as Q4 2026, written in the title |
| `default-grade` | text | default 'D'. The grade that means default |
| `fmt` | format | default 'amount0'. How the cells are written |

Example: `examples/rating-migration-matrix.sutra.yaml`.

## Impairment and provisions

### `credit-risk/ecl-movement-waterfall@1`

The loss allowance from opening to closing through originations, repayments, stage transfers, write-offs and the like.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(driver, amount, stage) | required. One row per movement, in order |
| `opening` | number | required. The allowance at the start of the period |
| `closing` | number | optional. The allowance at the end; a gap to the movements is shown as Unexplained |
| `title` | text | default 'Loss allowance movement'. The panel's title |
| `from-label` | text | default 'Opening'. What the opening figure is called |
| `to-label` | text | default 'Closing'. What the closing figure is called |
| `fmt` | format | default 'signed0'. How the amounts are written |

Events: `step`

Example: `examples/ecl-movement-waterfall.sutra.yaml`.

### `credit-risk/impairment-stage-tiles@1`

Exposure and loss allowance by impairment stage as tiles, with each stage's share and coverage ratio.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(stage, exposure, allowance, previous_exposure) | required. One row per impairment stage, in the order to show them |
| `standard-label` | text | default 'IFRS 9'. The standard the stages follow, written in the summary; pass your own grouping for another standard |
| `fmt` | format | default 'compact'. How amounts are written |

Example: `examples/impairment-stage-tiles.sutra.yaml`.

### `credit-risk/npl-trend-chart@1`

The non-performing ratio and the coverage ratio through time, with an optional appetite line and the latest state.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, npl_ratio, coverage, appetite) | required. One row per period |
| `title` | text | default 'Non-performing ratio'. The panel's title |
| `warn-at` | number | default 0.9. The share of appetite from which the latest ratio reads Near appetite |

Example: `examples/npl-trend-chart.sutra.yaml`.

### `credit-risk/watchlist-table@1`

Names under closer watch with reason, status, exposure, rating direction and next review; overdue reviews first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, reason, since, exposure, rating, direction, next_review, owner, status) | required. One row per name on the watch list |
| `title` | text | default 'Watch list'. The panel's title |
| `as-of` | text | default ''. The date reviews are measured against, as 2026-12-03; none marks no review overdue |
| `fmt` | format | default 'compact'. How exposure is written |

Events: `open`

Example: `examples/watchlist-table.sutra.yaml`.

## Pages

### `credit-risk/counterparty-360-page@1`

Everything about one counterparty - card, exposure profile, netting, collateral, limit, watch status and trades.

| Parameter | Kind | Notes |
|---|---|---|
| `when` | boolean | optional. A condition: the whole page is left out, with no empty box, where it is false |

Slots: `head`, `profile`, `netting`, `collateral`, `limits`, `watch`, `trades`

Example: `examples/counterparty-360-page.sutra.yaml`.

