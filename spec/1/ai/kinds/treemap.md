# kind: treemap

Nested boxes sized by value.

Required: rows. Options: color, fmt, group, label, value.

```yaml
- { id: t, kind: treemap, rows: $.t, group: sector, label: name, value: exposure }
```

Mistake: `value` must be positive.
