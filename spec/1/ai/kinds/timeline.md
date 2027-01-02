# kind: timeline

Dated events.

Required: rows. Options: date, detail, label, status, tone.

```yaml
- { id: t, kind: timeline, rows: 'sort($.t, lambda e: e.date)', date: date, label: name }
```

Mistake: Sort the rows by date.
