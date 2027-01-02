# kind: sequence

Messages between parties over time.

Required: at, from, label, rowKey, rows. Options: axis, category, critical, dataset, empty, limit, participants, status, statuses, to, where.

```yaml
- { id: s, kind: sequence, rows: $.t, rowKey: id, at: at, from: caller, to: callee, label: what }
```

Mistake: `from`, `to`, `at` and `label` are column names.
