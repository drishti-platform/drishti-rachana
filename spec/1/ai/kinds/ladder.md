# kind: ladder

An indented list with totals.

Required: rows. Options: caption, children, crumb, empty, expand, highlight, levels, pivot, root, row-actions, search, totalLabel.

```yaml
- { id: l, kind: ladder, rows: $.t, columns: [ { label: Name, bind: '@.name' }, { label: Value, bind: '@.pnl', total: true } ] }
```

Mistake: `columns` is a list, even for one column.
