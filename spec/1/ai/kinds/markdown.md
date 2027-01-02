# kind: markdown

Written text.

Required: text. Options: none.

```yaml
- { id: m, kind: markdown, text: "Rows: ${count($.t)}" }
```

Mistake: `text` is a template: expressions go in ${...}.
