# kind: map

Countries or regions shaded by value.

Required: none. Options: drill, fmt, highlight, link, region, shade, unit.

```yaml
- { id: m, kind: map, highlight: $.t, drill: true }
```

Mistake: `highlight` reads rows with ISO country codes.
