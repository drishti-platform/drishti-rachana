# kind: histogram

A distribution in bins.

Required: rows. Options: bins, count, fmt, from, markers, to, unit, value.

```yaml
- { id: h, kind: histogram, rows: $.t, from: lo, to: hi, count: n }
```

Mistake: Bins are rows with a lower, an upper and a count column.
