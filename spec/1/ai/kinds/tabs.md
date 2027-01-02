# kind: tabs

One tab for each item.

Required: each. Options: layout, tabIcon, tabTitle.

```yaml
- { id: t, kind: tabs, each: $.t, tabTitle: '@.name', body: { kind: kv, columns: [ { label: Id, bind: '@.id' } ] } }
```

Mistake: `body` is a panel without an id.
