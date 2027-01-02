# kind: thread

A conversation.

Required: at, author, message, rowKey, rows. Options: dataset, empty, labels, limit, markup, role, state, states, thread, where.

```yaml
- { id: c, kind: thread, rows: $.t, rowKey: id, at: at, author: who, message: text }
```

Mistake: `at`, `author`, `message` are column names.
