# kind: flow

A form in steps.

Required: flow. Options: cancelLabel, initial, submitLabel.

```yaml
- { id: f, kind: flow, flow: { steps: [ { id: a, label: Who }, { id: b, label: What } ], fields: [ { id: x, label: Name }, { id: y, label: Note, step: b } ] } }
```

Mistake: Every field's `step` is a step id.
