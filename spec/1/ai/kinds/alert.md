# kind: alert

A notice the reader must see.

Required: is, text. Options: code, heading, hint, links.

```yaml
- { id: a, kind: alert, is: info, text: "'Limit breached'" }
```

Mistake: `is` is a state of the page (info, error, not-found, denied, needs-data...), not a colour.
