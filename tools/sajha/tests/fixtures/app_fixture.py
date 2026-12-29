# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""One small application for the tool tests (level 1.10, invented names): a list of limits, a request form that writes through the action
contract ``limits.request-temp``, and an approvals page for readers with ``limits.approve``; one scenario. Text only, no row."""

APP = """rachana: 1.10
app: limit-requests
version: 1
title: Limit requests
doc: {summary: Ask for a temporary limit and follow its approval., family: form-workflow, tags: [limit, request, temporary]}
start: list
pages:
  list: {sutra: limit-requests-list@1, title: Limits}
  request: {sutra: limit-requests-request@1, title: Request}
  approvals: {sutra: limit-requests-approvals@1, title: Approvals, requires: limits.approve}
nav:
- label: Limits
  entries:
  - {page: list}
  - {page: approvals}
state:
  owner: {type: text, default: '', remember: session}
events:
  limit-changed: {id: text}
actions: [limits.request-temp]
"""

LIST = """rachana: 1.10
sutra: limit-requests-list
version: 1
app: limit-requests
title: {id: "'Limits'"}
data:
  items: {table: limit_use, key: LIMIT_NAME}
on:
  limit-changed:
  - refresh:
      data: [items]
panels:
- id: items
  kind: table
  title: Limits
  rows: $.items
  where: app.state.owner == '' || @.OWNER == app.state.owner
  columns:
  - label: Limit
    bind: '@.LIMIT_NAME'
    link:
      page: request
      args: {id: '@.LIMIT_NAME'}
  - {label: Used (USD), bind: '@.USED_USD', fmt: amount0}
  actions:
  - label: All owners
    do:
    - {clear: app.state.owner}
  on:
    row-click:
    - set: {state: app.state.owner, to: '@.OWNER'}
"""

REQUEST = """rachana: 1.10
sutra: limit-requests-request
version: 1
app: limit-requests
title: {id: "'Request'"}
args:
  id: {type: text, required: true}
panels:
- id: ask
  kind: form
  title: Ask for a temporary limit
  form:
    fields:
    - {id: amount, label: Amount, type: number, required: true}
    - {id: reason, label: Reason, type: textarea, required: true}
  on:
    submit:
    - host: limits.request-temp
      with: {limit: args.id, amount: event.amount, reason: event.reason}
    - fire: limit-changed
      with: {id: args.id}
    - go: list
"""

APPROVALS = """rachana: 1.10
sutra: limit-requests-approvals
version: 1
app: limit-requests
title: {id: "'Approvals'"}
data:
  items: {table: limit_use, key: LIMIT_NAME}
panels:
- id: queue
  kind: table
  title: Waiting
  rows: $.items
  columns:
  - {label: Limit, bind: '@.LIMIT_NAME'}
"""

SCENARIO = """scenario: request a temporary limit
steps:
- open: list
- click: {panel: items, row: 1}
  expect: {state: app.state.owner set, rows: filtered by app.state.owner}
- action: All owners
  expect: {state: app.state.owner empty}
- follow: {panel: items, row: 2}
  expect: {page: request, args: {id: the key of row 2}}
- submit: {panel: ask, values: {}}
  expect: {outcome: refused}
- submit: {panel: ask, values: {amount: "5000000", reason: Quarter end}}
  expect: {outcome: sent, dryRun: true, page: list}
- as: a reader without limits.approve
- open: approvals
  expect: {open: refused RCH-5001, navigation: no approvals page, page: list}
"""

FILES = {"limit-requests.app.yaml": APP, "pages/limit-requests-list.sutra.yaml": LIST, "pages/limit-requests-request.sutra.yaml": REQUEST,
         "pages/limit-requests-approvals.sutra.yaml": APPROVALS, "tests/request.scenario.yaml": SCENARIO}

ACTION = {"name": "limits.request-temp", "title": "Request a temporary limit", "words": "Ask for a temporary limit above the standing one",
          "mode": "write", "input": {"limit": {"type": "text", "required": True}, "amount": {"type": "number", "required": True},
                                     "reason": {"type": "text", "required": True}}}

ELEMENT_PAGE = """rachana: 1.11
sutra: limit-requests-graph
version: 1
app: limit-requests
title: {id: "'Graph'"}
data:
  nodes: {table: limit_use, key: LIMIT_NAME}
panels:
- id: g
  kind: el.graph
  props: {layout: force, types: {limit: {label: Limit}}}
  data: {data: {nodes: nodes, edges: nodes}}
  alt: "Limits as a graph"
"""


def with_element_page() -> dict:
    f = dict(FILES)
    f["limit-requests.app.yaml"] = APP.replace("  approvals: {", "  graph: {sutra: limit-requests-graph@1, title: Graph}\n  approvals: {")
    f["pages/limit-requests-graph.sutra.yaml"] = ELEMENT_PAGE
    return f
