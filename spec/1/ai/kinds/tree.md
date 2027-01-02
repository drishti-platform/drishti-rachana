# kind: tree

A hierarchy from parent links.

Required: node, rows. Options: dataset, fmt, label, limit, mode, open, parent, path, rowKey, toneBy.

```yaml
- { id: t, kind: tree, rows: $.t, node: id, parent: parent, label: name }
```

Mistake: `node` and `parent` are column names; the root has no parent.
