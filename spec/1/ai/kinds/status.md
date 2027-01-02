# kind: status

A few labelled states.

Required: none. Options: fields.

```yaml
- { id: s, kind: status, fields: [ { label: Rows, bind: "count($.t)", tone: ok } ] }
```

Mistake: `tone` is a tone name or a template giving one.
