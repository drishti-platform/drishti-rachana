<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: treasury
version: 1.0.0
summary: Interest rate gaps, earnings and value sensitivity, balance sheet, margin and funding maturities as typed fragments in generic banking terms; every figure arrives as data.
fragments: 8
language: "1.7"
licence: proprietary (see LICENSE)
---

# Treasury library

Interest rate gaps, earnings and value sensitivity, balance sheet, margin and funding maturities as typed fragments in generic banking terms; every figure arrives as data.

8 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Interest rate risk

### `treasury/eve-scenario-bars@1`

The change in economic value of equity under each rate shock as a share of Tier 1, against the outlier threshold.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(scenario, delta_eve) | required. One row per rate shock |
| `tier1` | number | required. Tier 1 capital, the base of the shares |
| `threshold` | number | default 0.15. The outlier threshold as a share of Tier 1 |
| `title` | text | default 'Economic value of equity by rate shock'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/eve-scenario-bars.sutra.yaml`.

### `treasury/nii-scenario-table@1`

The change in net interest income under each rate scenario over a horizon, against the base and a limit.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(scenario, delta_nii, currency, shock) | required. One row per rate scenario |
| `title` | text | default 'Net interest income by rate scenario'. The panel's title |
| `base-nii` | number | optional. The base net interest income over the horizon, to give each change as a share |
| `limit` | number | optional. The largest tolerated loss as a share of the base, such as 0.05 |
| `horizon-label` | text | default '12 months'. The horizon, written in the chart's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/nii-scenario-table.sutra.yaml`.

### `treasury/repricing-gap-ladder@1`

Rate-sensitive assets and liabilities by repricing bucket with the gap, the cumulative gap and its share of assets.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(bucket, assets, liabilities, off_balance, order) | required. One row per repricing bucket |
| `title` | text | default 'Repricing gap by bucket'. The panel's title |
| `assets-total` | number | optional. Total assets, to give each cumulative gap as a share |
| `currency-label` | text | default ''. The currency of the amounts, written in the chart's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/repricing-gap-ladder.sutra.yaml`.

## Balance sheet and margin

### `treasury/balance-sheet-tree@1`

The balance sheet by side, class and product as a tree with balance, rate and duration at every node.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, parent, name, balance, rate, duration, previous) | required. One row per node |
| `title` | text | default 'Balance sheet'. The panel's title |
| `fmt` | format | default 'compact'. How the balances are written |
| `open` | integer | default 2. How many levels start open |

Example: `examples/balance-sheet-tree.sutra.yaml`.

### `treasury/ftp-margin-table@1`

Margin after funds transfer pricing by unit or product - balance, rates, spread and contribution.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(unit, side, balance, customer_rate, transfer_rate, contribution) | required. One row per unit or product |
| `title` | text | default 'Margin after transfer pricing'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Events: `open`

Example: `examples/ftp-margin-table.sutra.yaml`.

### `treasury/nim-trend-chart@1`

Net interest margin through time with the asset yield and the cost of funds beside it.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, nim, asset_yield, funding_cost) | required. One row per period |
| `title` | text | default 'Net interest margin'. The panel's title |
| `fmt` | format | default 'pct2'. How the margins are written |

Example: `examples/nim-trend-chart.sutra.yaml`.

## Funding

### `treasury/funding-maturity-bars@1`

Funding maturing by period and instrument type - the maturity wall - with the share due inside a chosen period.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(period, amount, type, order) | required. One row per period and type |
| `due-by` | number | optional. The order up to which funding counts as due soon, such as the order of 1Y |
| `title` | text | default 'Funding maturity profile'. The panel's title |
| `fmt` | format | default 'compact'. How the amounts are written |

Example: `examples/funding-maturity-bars.sutra.yaml`.

## Page templates

### `treasury/alm-overview-page@1`

The asset-liability page - headline margin and sensitivities, repricing gap, earnings, value and funding.

| Parameter | Kind | Notes |
|---|---|---|
| `when` | boolean | optional. A condition: the whole page is left out, with no empty box, where it is false |

Slots: `head`, `gap`, `earnings`, `value`, `funding`

Example: `examples/alm-overview-page.sutra.yaml`.

