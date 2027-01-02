# kind: waterfall

How a total moves step by step.

Required: rows. Options: colors, fmt, label, sum, total, unit, value.

```yaml
- { id: w, kind: waterfall, rows: $.t, label: step, value: pnl, total: Opening, sum: Closing }
```

Mistake: Rows are the steps; `total` and `sum` are the end labels.
