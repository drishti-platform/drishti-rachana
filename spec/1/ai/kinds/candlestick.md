# kind: candlestick

Open, high, low and close by day.

Required: rows. Options: close, fmt, high, low, open, unit, volume, x.

```yaml
- { id: c, kind: candlestick, rows: $.t, x: day, open: open, high: high, low: low, close: close }
```

Mistake: The four price keys name columns.
