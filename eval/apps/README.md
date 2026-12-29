<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Application tasks

Sixty tasks that ask for a whole application rather than one screen, in six families of ten: form and workflow, master and detail, editable grid,
wizard, what-if, and navigation. Twelve (two per family) are held out. All names and figures are invented; a task offers table and column names and
action contracts, never rows.

| Key | Meaning |
|---|---|
| `question` | what the person asks for |
| `tables`, `actions` | what they are offered: columns with types and marks; action contracts |
| `features` | what the application must do, in words |
| `layer` | the lowest layer that can say it (`L1`: Sutras only) |
| `expect` | checks over the application and its ViewModels |
| `scenario` | steps a runner takes over synthetic rows; every write is a dry run |
| `refusals` | unsafe follow-up asks, each with the rule and the refusal expected |
| `expected` | one accepted answer: the application document and its pages, level 1.10 |

The level is a draft, so the expected documents are checked for the rules of a generated application (`appset.py`) but are not compiled yet.
`tasks/` and `expected/` are generated: edit `gen/specs.py`, then run `python3 eval/apps/gen/make_app_tasks.py`.
