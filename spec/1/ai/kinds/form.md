# kind: form

Fields the reader fills.

Required: none. Options: cancelLabel, initial, submitLabel.

```yaml
- { id: f, kind: form, form: { fields: [ { id: note, label: Note, type: text } ] } }
```

Mistake: A field needs `id`; `type` is one of the listed field types.
