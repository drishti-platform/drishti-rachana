# kind: scatter

Two numbers against each other.

Required: rows, x, y. Options: fmt, group, label, size, xFmt, xLabel, yLabel.

```yaml
- { id: s, kind: scatter, rows: $.t, x: risk, y: pnl, label: name }
```

Mistake: `x` and `y` are numeric columns.
