# kind: group

The same panels repeated for each row.

Required: panels. Options: each, empty, groupTitle, layout, limit.

```yaml
- { id: g, kind: group, each: $.t, panels: [ { id: p, kind: prose, text: '**${@.name}**' } ] }
```

Mistake: Inside, `@` is the row; `$` is still the whole document.
