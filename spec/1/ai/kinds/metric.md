# kind: metric

One number, large.

Required: value. Options: caption, delta, deltaFmt, deltaTone, fmt, goodWhen, label, spark, tone, unit, valueIcon.

```yaml
- { id: m, kind: metric, label: PnL, value: "sum($.t, 'pnl')", fmt: signed0 }
```

Mistake: Give `fmt`; total a column with sum().
