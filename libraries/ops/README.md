<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: ops
version: 1.1.0
summary: Runs, plans, health, problems, approvals and tasks as typed fragments, in generic terms; every figure arrives as data.
fragments: 13
language: "1.9"
licence: proprietary (see LICENSE)
---

# Operations library

Runs, plans, health, problems, approvals and tasks as typed fragments, in generic terms; every figure arrives as data.

13 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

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

### `ops/lineage-graph@1`

Where data comes from and where it goes - sources, steps and outputs joined by what feeds what.

| Parameter | Kind | Notes |
|---|---|---|
| `nodes` | table(id, label, kind) | required. One row per node |
| `edges` | table(from, to, label) | required. One row per edge |
| `title` | text | default 'Lineage'. The panel's title |

Example: `examples/lineage-graph.sutra.yaml`.

### `ops/log-tail@1`

The newest lines of a log - when, how serious, from what and what it said; errors marked.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(at, level, origin, message) | required. One row per line |
| `limit` | integer | default 100. The most lines shown, the newest |
| `title` | text | default 'Log'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/log-tail.sutra.yaml`.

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

### `ops/capacity-bars@1`

How full each resource is - used of capacity as a bar, the fullest first, with a word for what is near or over.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(resource, used, capacity, unit) | required. One row per resource |
| `warn-at` | number | default 0.8. The share of the capacity from which a resource is Near |
| `title` | text | default 'Capacity'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/capacity-bars.sutra.yaml`.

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

### `ops/sla-figure@1`

A service level against its target - the share met, the gap to the target and how many were missed.

| Parameter | Kind | Notes |
|---|---|---|
| `record` | record{attained: number, target: number, window: text?, missed: number?} | required. The share met and the target (both 0 to 1), optionally the window it covers and how many were missed |
| `title` | text | default 'Service level'. The figure's label |

Example: `examples/sla-figure.sutra.yaml`.

### `ops/throughput-chart@1`

Work done and failed through time, against the capacity when one is given.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(at, done, failed) | required. One row per period |
| `capacity` | number | optional. What the system can carry in one period; drawn as a dashed line |
| `title` | text | default 'Throughput'. The panel's title |
| `unit` | text | optional. The unit of the axis, such as msg/s |

Example: `examples/throughput-chart.sutra.yaml`.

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

### `ops/checklist@1`

Steps to be done, in order, with who did each and when; the ones still open are marked.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(step, done, owner, at, note) | required. One row per step, in order |
| `title` | text | default 'Checklist'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/checklist.sutra.yaml`.

### `ops/task-board@1`

Tasks as cards in columns - to do, doing, review, done - with their owner and size.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, stage, title, owner, points, lane) | required. One row per task |
| `title` | text | default 'Tasks'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/task-board.sutra.yaml`.

