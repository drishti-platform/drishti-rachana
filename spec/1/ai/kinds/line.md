# kind: line

Values over an ordered x.

Required: none. Options: by, fmt, footer, labels, layers, mark, rows, source, step, unit, values, x, y.

```yaml
- { id: l, kind: line, rows: 'sort($.t, lambda r: r.day)', x: day, y: pnl }
```

Mistake: Sort rows by x, or the line doubles back.
