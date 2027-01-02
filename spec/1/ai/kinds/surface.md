# kind: surface

A value over two axes, as a heat map.

Required: rows, y. Options: fmt, unit, view.

```yaml
- { id: s, kind: surface, rows: $.t, y: strike, view: heatmap }
```

Mistake: `y` names the row axis column.
