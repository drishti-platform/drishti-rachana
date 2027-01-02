# Fixing a problem

Each problem has `code`, `message`, `range` (line, column), `expected` (valid names, nearest first) and sometimes `fix`:
a ready edit; apply it (from the last to the first) and check again. Change only what is named. The usual repairs, chosen from
how often codes occur in the conformance suite and from common mistakes; revisited with usage data:

| Code | Means | Do |
|---|---|---|
| `RCH-2008` | a key or kind newer than the `rachana:` level | raise `rachana:` to the level named |
| `RCH-2009` | the level is newer than the compiler | use the level named |
| `RCH-2010` | a required key is missing | add it (`version: 1`, `rows`, `value`...) |
| `RCH-2011` | an unknown key | use the name in `expected`; spell keys as the card does |
| `RCH-2012` | a value of the wrong shape | a list takes `[ {...} ]`, not a single mapping |
| `RCH-2020` | an unknown format or function name | use a name listed in the card |
| `RCH-2021` | an unknown panel kind | use a kind listed in the card |
| `RCH-2023` | an option this kind does not take | read the kind's card |
| `RCH-2024` | two panels with one id | give each panel its own id |
| `RCH-2029` | a value outside the allowed set | use one of `expected`; numbers are not quoted |
| `RCH-2030` | a number out of range | `span` is 1 to 12 |
| `RCH-2034` | `type` written where `kind` is meant | write `kind` |
| `RCH-2049` | an old spelling | use the new one named |
| `RCH-2071` | a column the table does not have | copy the column name exactly |
| `RCH-2101` | a bad expression | `==` not `=`, lower-case `and`/`or`/`not`, balanced brackets, quote the expression |
| `RCH-2102` | a value of the wrong type | check the column's type |
| `RCH-2114` | an unknown fragment | take the name from the search |
| `RCH-2141` | a link or action the Sutra may not write | use a column's `ref` |
| `RGK-111` | a table that was not offered | use only the tables described |
| `RGK-112` | a column that was not offered | use only the columns described |
