# kind: hbar

Ranked bars; the usual way to compare.

Required: rows. Options: fmt, label, shape, tone, value.

```yaml
- { id: h, kind: hbar, rows: $.t, label: '@.name', value: '@.pnl' }
```

Mistake: `label` and `value` are expressions over the row (`@.column`).
