# kind: spans

Bars on a time line (a trace or a plan).

Required: label, rowKey, rows, start. Options: after, category, dataset, empty, end, limit, measures, mode, parent, status, tones, where.

```yaml
- { id: s, kind: spans, rows: $.t, rowKey: id, label: name, start: begin, end: finish }
```

Mistake: Give `end` or `after`.
