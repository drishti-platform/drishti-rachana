<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: ai
version: 1.1.0
summary: Conversations, calls, evaluations, answers and their sources as typed fragments, with no product or framework named; every figure arrives as data.
fragments: 8
language: "1.9"
licence: proprietary (see LICENSE)
---

# AI work library

Conversations, calls, evaluations, answers and their sources as typed fragments, with no product or framework named; every figure arrives as data.

8 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Conversations

### `ai/transcript@1`

A conversation as messages - who said what and when - grouped by thread, with a message still arriving marked.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, author, at, text, thread, role, state) | required. One row per message |
| `title` | text | default 'Conversation'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/transcript.sutra.yaml`.

## Calls and evaluations

### `ai/call-log@1`

Calls made - what was called, how it ended, how long it took and what it cost.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(call, target, status, at, seconds, cost) | required. One row per call |
| `title` | text | default 'Calls'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/call-log.sutra.yaml`.

### `ai/eval-scorecard@1`

Scores against targets - each metric with its score, its target, how much was covered, and a mark where it is simulated.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(metric, score, target, coverage, simulated) | required. One row per metric |
| `title` | text | default 'Scores'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Example: `examples/eval-scorecard.sutra.yaml`.

## Answers and sources

### `ai/answer-card@1`

One answer with its confidence and what it is based on.

| Parameter | Kind | Notes |
|---|---|---|
| `record` | record{answer: text, confidence: number?, basis: text?} | required. The answer, optionally its confidence (0 to 1) and what it is based on |
| `title` | text | default 'Answer'. The panel's title |

Example: `examples/answer-card.sutra.yaml`.

### `ai/citation-list@1`

The sources behind an answer - title, where from, and the passage - each openable.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, title, origin, passage) | required. One row per source |
| `title` | text | default 'Sources'. The panel's title |
| `empty` | text | optional. The words shown when there are no rows; the panel's own default when not given |

Events: `open`

Example: `examples/citation-list.sutra.yaml`.

### `ai/explanation-tree@1`

How an answer or a figure is made up - each reason or part under the one it explains, with its share.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(id, parent, label, value) | required. One row per node |
| `title` | text | default 'Why'. The panel's title |
| `fmt` | format | default 'amount2'. How the figure is written |
| `open` | integer | default 2. How many levels start open |

Example: `examples/explanation-tree.sutra.yaml`.

### `ai/feedback-bar@1`

Asks whether an answer helped, with an optional comment, and returns what the reader said.

| Parameter | Kind | Notes |
|---|---|---|
| `subject` | text | required. The host's own name for what is judged; sent back unchanged |
| `title` | text | default 'Did this help?'. The panel's title |
| `comment-label` | text | default 'Comment'. The label of the comment box |
| `submit-label` | text | default 'Send'. The Send button's text |

Events: `feedback`

Example: `examples/feedback-bar.sutra.yaml`.

### `ai/generated-frame@1`

A frame around generated content that says who made it, when, from what and whether a person has checked it.

| Parameter | Kind | Notes |
|---|---|---|
| `by` | text | required. What generated the content, as the host names it |
| `at` | text | optional. When, as you want it written |
| `basis` | text | optional. What the content rests on |
| `checked-by` | text | optional. The person who checked it; the notice says it is unchecked when not given |

Slots: `body`

Example: `examples/generated-frame.sutra.yaml`.

