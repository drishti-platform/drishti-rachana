# kind: kv

The fields of one record.

Required: none. Options: columns, fields, rows.

```yaml
- { id: k, kind: kv, rows: $.t, columns: [ { label: Name, bind: '@.name' } ] }
```

Mistake: Columns use `bind` (an expression), not `value`.
