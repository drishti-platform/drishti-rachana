# kind: chart

A typed chart (bar, line, donut, funnel and more) with grouping.

Required: rows, x, y. Options: agg, bins, bucket, by, categoryAxis, count, dataset, fmt, highlight, horizontal, labelDensity, labelPosition, labelStyle, labels, last, legend, limit, outliers, rowKey, secondary, selected, smooth, split, stack, toneBy, tones, top, type, valueAxis, xLabel, yLabel.

```yaml
- { id: c, kind: chart, type: bar, rows: $.t, x: desk, y: pnl }
```

Mistake: `x` and `y` are column names; set `agg` when several rows share an x.
