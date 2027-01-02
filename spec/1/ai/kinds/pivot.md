# kind: pivot

Rows by columns with totals.

Required: across, by, rows. Options: agg, columnSubtotals, expand, fmt, heat, rowSubtotals, stepped, subtotalsAt, tone, totals, totalsFrom, value, values, valuesOn.

```yaml
- { id: p, kind: pivot, rows: $.t, by: book, across: currency, value: pnl }
```

Mistake: `by`, `across` and `value` are column names.
