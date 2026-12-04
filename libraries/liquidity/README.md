<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: liquidity
version: 1.0.0
summary: Liquidity ratios, the buffer and flows behind them, funding gaps and stress survival as typed fragments in generic banking terms; every figure arrives as data.
fragments: 7
language: "1.4"
licence: proprietary (see LICENSE)
---

# Liquidity library

Liquidity ratios, the buffer and flows behind them, funding gaps and stress survival as typed fragments in generic banking terms; every figure arrives as data.

7 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Ratios and buffer

### `liquidity/lcr-breakdown-table@1`

What a liquidity ratio is made of - buffer and flows by section and category, with amount, weight and weighted amount.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(section, category, amount, weight, weighted) | required. One row per line of the ratio |
| `title` | text | default 'Ratio breakdown'. The panel's title |
| `ratio-label` | text | default 'LCR'. The ratio the lines build, written in the title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/lcr-breakdown-table.sutra.yaml`.

### `liquidity/liquidity-ratio-tiles@1`

Liquidity ratios such as LCR and NSFR as tiles, each with its buffer over the floor and a written state.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(ratio, numerator, denominator, floor, trigger, previous, currency) | required. One row per ratio |
| `title` | text | default 'Liquidity ratios'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |
| `ratio-fmt` | format | default 'pct0'. How the ratios are written |

Example: `examples/liquidity-ratio-tiles.sutra.yaml`.

## Gaps and stress

### `liquidity/liquidity-gap-ladder@1`

Cash inflows and outflows by time bucket with the net and cumulative gap, negative buckets toned and written.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(bucket, inflows, outflows, order, counterbalancing) | required. One row per time bucket |
| `title` | text | default 'Liquidity gap by bucket'. The panel's title |
| `basis-label` | text | default 'Contractual'. The basis, written in the chart's title: Contractual or Behavioural |
| `limit` | number | optional. The cumulative gap limit, a positive amount: the gap may not go below minus this |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/liquidity-gap-ladder.sutra.yaml`.

### `liquidity/survival-horizon-chart@1`

The liquidity position day by day under each stress scenario, and the day each one runs out.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(scenario, day, position) | required. One row per scenario and day |
| `title` | text | default 'Survival under stress'. The panel's title |
| `required-days` | integer | default 30. The horizon the bank must survive, in days |
| `fmt` | format | default 'compact'. How the positions are written |

Example: `examples/survival-horizon-chart.sutra.yaml`.

## Funding and early warning

### `liquidity/early-warning-table@1`

Early-warning indicators with value, amber and red thresholds and a written state, red first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(indicator, value, amber, red, higher_is_worse, previous, unit) | required. One row per indicator |
| `title` | text | default 'Early-warning indicators'. The panel's title |
| `fmt` | format | default 'amount2'. How the values and thresholds are written |

Example: `examples/early-warning-table.sutra.yaml`.

### `liquidity/funding-sources-table@1`

Funding by source or provider with amount, share, term and cost, and a flag on concentration.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(source, amount, term, cost, stable) | required. One row per source |
| `concentration-at` | number | default 0.1. The share of the total from which a source is flagged as concentrated |
| `grain-label` | text | default 'Source'. What a row is, written as the first column's title, such as Provider or Depositor |
| `title` | text | default 'Funding sources'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/funding-sources-table.sutra.yaml`.

## Page templates

### `liquidity/liquidity-overview-page@1`

The treasurer's liquidity page - ratios, what builds them, gaps by bucket, stress survival and early warnings.

| Parameter | Kind | Notes |
|---|---|---|
| `when` | boolean | optional. A condition: the whole page is left out, with no empty box, where it is false |

Slots: `head`, `detail`, `gaps`, `stress`, `warnings`

Example: `examples/liquidity-overview-page.sutra.yaml`.

