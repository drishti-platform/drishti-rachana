# kind: board

Cards in stage columns.

Required: card, column, rowKey, rows, stages. Options: chips, counts, dataset, empty, fmt, lane, limit, measure, where.

```yaml
- { id: b, kind: board, rows: $.t, rowKey: id, column: stage, card: name, stages: [ { label: To do, value: todo }, { label: Done, value: done } ] }
```

Mistake: `rowKey`, `column` and `card` are column names; every stage needs `label` and `value`.
