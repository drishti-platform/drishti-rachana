<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: ops
version: 1.0.1
summary: Runs, plans, health, problems, approvals and tasks as typed fragments, in generic terms; every figure arrives as data.
fragments: 7
language: "1.3"
licence: proprietary (see LICENSE)
---

# Operations library

Runs, plans, health, problems, approvals and tasks as typed fragments, in generic terms; every figure arrives as data.

7 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Runs and plans

### `ops/job-runs@1`

Runs of scheduled jobs - the job, the run, its state, when it started and ended, how long it took.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(job, run, state, started, ended, seconds) | required. One row per run |
| `title` | text | default 'Runs'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/job-runs.sutra.yaml`.

### `ops/plan-gantt@1`

A plan as a Gantt chart - tasks against time, each after the task it waits for.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, label, start, end, after, status) | required. One row per task |
| `title` | text | default 'Plan'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/plan-gantt.sutra.yaml`.

### `ops/run-timeline@1`

The steps of a run as a tree in time - each step under its parent, with its start, end and state.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, parent, label, start, end, status) | required. One row per step |
| `title` | text | default 'Run'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/run-timeline.sutra.yaml`.

## Health and problems

### `ops/health-board@1`

The health of components at a glance - each with a state, worst first, and a line of detail.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(component, state, detail) | required. One row per component |
| `title` | text | default 'Health'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/health-board.sutra.yaml`.

### `ops/problem-list@1`

Open problems - how serious, what, about what, since when and how often - most serious first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(severity, summary, subject, since, count) | required. One row per problem |
| `title` | text | default 'Problems'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/problem-list.sutra.yaml`.

## Approvals and tasks

### `ops/approval-queue@1`

Changes waiting for a decision - what, who asked, since when - each carrying the host's hash, sent back unchanged.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(hash, subject, requester, since, risk) | required. One row per change waiting |
| `title` | text | default 'Waiting for a decision'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `decide`

Example: `examples/approval-queue.sutra.yaml`.

### `ops/task-board@1`

Tasks as cards in columns - to do, doing, review, done - with their owner and size.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, stage, title, owner, points, lane) | required. One row per task |
| `title` | text | default 'Tasks'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/task-board.sutra.yaml`.

