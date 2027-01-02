# kind: live

A blotter that follows a feed.

Required: rows. Options: bars, dataset, dir, edit, empty, filterRow, floatingFilters, grandTotalAt, grandTotalRow, group, groupFooters, pinRows, pivot, rowKey, rowNumbers, search, sideBar, sidePanel, sort, statusItems, statusPanels, top, window.

```yaml
- { id: l, kind: live, rows: $.t, sort: pnl desc }
```

Mistake: The data entry needs a `key` (RCH-2072).
