# kind: table

A plain table.

Required: rows. Options: caption, children, crumb, empty, expand, highlight, levels, limit, link, moreLabel, pivot, root, row-actions, search, totalFrom, totalLabel.

```yaml
- { id: t, kind: table, rows: $.t, columns: [ { label: Name, bind: '@.name' } ] }
```

Mistake: `columns` is a list of `{label, bind}` (RCH-2012).
