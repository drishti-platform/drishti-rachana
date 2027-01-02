# kind: area

Amounts over time, filled.

Required: rows. Options: limit, limitLabel, series, unit, x.

```yaml
- { id: a, kind: area, rows: $.t, x: day, unit: USD }
```

Mistake: `x` is a column name, not an expression.
