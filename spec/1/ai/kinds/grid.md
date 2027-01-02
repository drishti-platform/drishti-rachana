# kind: grid

A large, sortable, filterable table.

Required: rows. Options: bars, dataset, dir, empty, filterRow, floatingFilters, grandTotalAt, grandTotalRow, group, groupFooters, limit, pinRows, pivot, row-model, rowKey, rowNumbers, search, sideBar, sidePanel, sort, statusItems, statusPanels.

```yaml
- { id: g, kind: grid, rows: $.t, rowKey: id, search: true }
```

Mistake: Use `table` for a few rows; `grid` wants a `rowKey`.
