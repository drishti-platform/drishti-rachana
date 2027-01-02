# kind: graph

Nodes joined by edges.

Required: nodes. Options: edges, group, label, layout.

```yaml
- { id: g, kind: graph, nodes: $.t, edges: $.e, layout: tree }
```

Mistake: `layout` is tree, not free text (RCH-2029).
