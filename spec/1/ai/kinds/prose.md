# kind: prose

A passage of text with formatting.

Required: text. Options: level, toc.

```yaml
- { id: p, kind: prose, text: '**${count($.t)}** rows' }
```

Mistake: No HTML: only the template and simple markup.
