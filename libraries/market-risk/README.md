<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: market-risk
version: 1.0.0
summary: Risk measures through time, by desk and by driver, backtest exceptions and P&L explain, as typed fragments; every figure arrives as data.
fragments: 9
language: "1.7"
licence: proprietary (see LICENSE)
---

# Market risk library

Risk measures through time, by desk and by driver, backtest exceptions and P&L explain, as typed fragments; every figure arrives as data.

9 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Risk measures

### `market-risk/risk-measures-tiles@1`

Up to eight headline risk measures as tiles, each with its change on the day and its share of limit.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(measure, value, previous, limit, unit) | required. One row per measure, in the order to show them |
| `warn-at` | number | default 0.8. The share of the limit from which a tile reads Warning |
| `as-of` | text | default ''. The date or time the figures are for, written in each caption |
| `fmt` | format | default 'compact'. How the values are written |
| `delta-fmt` | format | default 'signed0'. How the changes are written |

Example: `examples/risk-measures-tiles.sutra.yaml`.

### `market-risk/var-breakdown-bars@1`

A risk measure by desk or book, each against its own limit, fullest first, with the diversification benefit.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(group, var, limit, previous) | required. One row per group |
| `total` | number | optional. The diversified measure of the whole, from your risk engine; none states no diversification benefit |
| `title` | text | default 'Risk by group'. The panel's title |
| `group-label` | text | default 'Desk'. Heading of the group column |
| `warn-at` | number | default 0.8. The share of the limit from which a group reads Warning |
| `fmt` | format | default 'compact'. How the measure and the limit are written |
| `change-fmt` | format | default 'signed0'. How the change is written |

Example: `examples/var-breakdown-bars.sutra.yaml`.

### `market-risk/var-trend-chart@1`

A risk measure through time as a line against its limit, with the latest share of limit and the days it broke the limit.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, var, es, limit) | required. One row per business date |
| `title` | text | default 'Risk measure against its limit'. The panel's title |
| `window` | text | default ''. A caption naming the period, such as last 90 days, written after the title |
| `warn-at` | number | default 0.8. The share of the limit from which the latest value reads Warning |
| `fmt` | format | default 'compact'. How the figures are written |

Example: `examples/var-trend-chart.sutra.yaml`.

## Changes and drivers

### `market-risk/risk-factor-movers-table@1`

The day's largest risk-factor moves with their size in standard deviations and the P&L effect.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(factor, move, unit, sigma, pnl, asset_class) | required. One row per risk factor |
| `title` | text | default 'Largest risk-factor moves'. The panel's title |
| `top` | integer | default 10. The most factors listed |
| `sort-by` | text | default 'sigma'. What ranks the factors: sigma for standard deviations, or pnl for the size of the P&L effect |
| `fmt` | format | default 'signed0'. How the P&L effect is written |

Events: `open`

Example: `examples/risk-factor-movers-table.sutra.yaml`.

### `market-risk/var-change-waterfall@1`

Why a risk measure changed between two dates, from the opening figure through each driver to the close.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(driver, amount) | required. One row per driver, in order |
| `opening` | number | required. The measure at the start |
| `closing` | number | optional. The measure at the end; a gap to the drivers is shown as Unexplained |
| `title` | text | default 'Change in the risk measure'. The panel's title |
| `from-label` | text | default 'Opening'. What the opening figure is called |
| `to-label` | text | default 'Closing'. What the closing figure is called |
| `fmt` | format | default 'signed0'. How the amounts are written |

Events: `step`

Example: `examples/var-change-waterfall.sutra.yaml`.

## Backtesting and P&L explain

### `market-risk/backtest-exceptions-table@1`

The exception days of a backtest, each with VaR, P&L, the loss beyond VaR and the recorded cause, newest first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, var, pnl, kind, cause, desk) | required. One row per exception day |
| `title` | text | default 'Backtesting exceptions'. The panel's title |
| `window` | text | default ''. A caption naming the period, such as last 250 days, written after the title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/backtest-exceptions-table.sutra.yaml`.

### `market-risk/frtb-capital-table@1`

Standardised market-risk capital by risk class - delta, vega, curvature, default risk, residual add-on and the total.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(risk_class, delta, vega, curvature, default_risk, residual, charge) | required. One row per risk class |
| `previous-total` | number | optional. The total charge at the previous period, for the change |
| `additive` | boolean | default True. Whether the charges add across risk classes; false lists the rows without a total |
| `title` | text | default 'Standardised capital by risk class'. The panel's title |
| `fmt` | format | default 'compact'. How the charges are written |

Example: `examples/frtb-capital-table.sutra.yaml`.

### `market-risk/pnl-explain-table@1`

Actual, hypothetical and risk-theoretical P&L by desk with the unexplained amount and its share, largest gap first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(desk, actual, hypothetical, risk_theoretical, zone) | required. One row per desk |
| `title` | text | default 'P&L explain'. The panel's title |
| `tolerance` | number | default 0.2. The share of the hypothetical P&L above which a desk reads Warning |
| `fmt` | format | default 'signed0'. How the amounts are written |

Events: `open`

Example: `examples/pnl-explain-table.sutra.yaml`.

## Pages

### `market-risk/desk-risk-page@1`

The morning risk page of one desk - headline measures, trend, what changed, where it sits, limits and P&L.

| Parameter | Kind | Notes |
|---|---|---|
| `when` | boolean | optional. A condition: the whole page is left out, with no empty box, where it is false |

Slots: `head`, `trend`, `why`, `where`, `limits`, `pnl`

Example: `examples/desk-risk-page.sutra.yaml`.

