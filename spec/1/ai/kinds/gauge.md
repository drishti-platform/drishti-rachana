# kind: gauge

A share of a maximum.

Required: value. Options: fmt, label, max, min, show, tone.

```yaml
- { id: g, kind: gauge, value: "sum($.t, 'used')", max: 100, label: Used, fmt: pct0 }
```

Mistake: Give `max`, or the value is read as a fraction of 1.
