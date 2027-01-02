# Rachana grammar card (level 1.13)

A Sutra is YAML. Required: `rachana: 1.13`, `sutra: a-name`, `version: 1`, `title: { id: "'Text'" }`, `panels: [ ... ]`.
Other top-level keys: app, args, controls, data, description, doc, functions, interact, keys, layout, let, libraries, notes, on, overlays, page, phone, refresh, state, strip, submit.
Data: `data: { name: { table: name } }`, then read `$.name`. A panel reads `rows:`; inside a row, `@.column`.

Panel keys: id, kind, title, span (1-12), height, show, columns, emits, waits. Column keys: bar, bind, columnGroupShow, fixedPin, fixedPlace, fmt, group, headerTooltip.

## Panel kinds (required keys)

alert(is, text); area(rows); board(card, column, rowKey, rows, stages); bullet(value); candlestick(rows); chart(rows, x, y); flow(flow); form; gauge(value); graph(nodes); grid(rows); group(panels); hbar(rows); histogram(rows); image(alt, src); kv; ladder(rows); line; live(rows); map; markdown(text); metric(value); pivot(across, by, rows); progress(rows); prose(text); scatter(rows, x, y); sequence(at, from, label, rowKey, rows); spans(label, rowKey, rows, start); status; surface(rows, y); table(rows); tabs(each); thread(at, author, message, rowKey, rows); timeline(rows); tree(node, rows); treemap(rows); waterfall(rows)

## Controls

cascading, date, date-range, dropdown, multi-select, number-range, search, segmented, slider, text, toggle, top-n. A control's value is `args.id`.

## Expressions

`+ - * / %`, `== != < <= > >=`, `and or not`, `in`, `if(c, a, b)`; text `'x'`; templates `"${...}"`.
Rows that match: `$.t[?@.col == 'x']`. Largest first: `sort($.t, @.col, true)`. A value of a row: `@.col`.
Often used: sum(list, field?); count(list?, field?); avg(list, field?); min(...values); max(...values); median(list, field?); first(list); last(list); sort(list, ...keys); map(list, expr); take(list, n); group(list, key, aggregate?, by?); unique(list); abs(x); round(x, n?); floor(x, m?); ceiling(x, m?); if(cond, then, else?); coalesce(...values); is_blank(x); concat(...parts); contains(where, part); upper(s); lower(s); join(list, sep?); len(s); date(text, month?, day?); shift_date(d, n, unit?, calendar?)

## Formats and tones

fmt: amount, amount0, amount2, bp1, compact, date, df4, dmy, pct, pct0, pct2, pct4, price2, price4, share, signed0, signed2, text, pips1, rate5. tone: sign, status, pos, neg, link, accent, ok, warn, bad.

## Five rules

1. Quote an expression that starts with a quote, `{` or `@`.
2. `rows` is a list; sort or filter it in the expression.
3. Group bars with `group()`.
4. Compare with `==`, never `=`.
5. Copy column names exactly as the table gives them.
