# kind: bullet

One value against its limits.

Required: value. Options: caption, fmt, label, limit, lower, min, tone, upper, warnAt.

```yaml
- { id: b, kind: bullet, value: "sum($.t, 'used')", upper: "sum($.t, 'cap')", label: Used, fmt: amount0 }
```

Mistake: `value` is one number: total a column with sum().
