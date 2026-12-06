<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Building a screen as a GenUI agent: the catalogue, the loop and the limits

For an agent (or the person writing its prompt) that turns a request into a Rachana Sutra with the fragment libraries. The facts an agent
needs are generated, never typed here: [`fragment-catalogue.json`](fragment-catalogue.json) (kinds, keys, fragments, constraints,
examples) and the human pages [`fragments/<library>.md`](fragments). The kit's tools ([tools/sajha/docs/TOOLS.md](../tools/sajha/docs/TOOLS.md))
answer the same facts live, per caller; the catalogue file is what to put in a prompt, an MCP resource or an offline index.

## 1. What the catalogue holds

| Part | Holds | Use it to |
|---|---|---|
| `libraries` | name, version, categories, the vocabulary's terms | pick the library by domain |
| `fragments[]` | `summary`, `description`, `use_when`, `avoid_when`, `questions`, `data` (shape in words, sample row), `params` (type, required, default, `allowed`, `columns`), `slots`, `events`, `panel_kinds`, `sutra_example` (a whole working Sutra), `used_in`, `see_also`, `status`, `replaced_by` | choose a fragment, then write its `use:` |
| `kinds` and `sections` | every panel kind with its required and optional keys; every key with the level that brought it, type, allowed values, default | write a panel directly where no fragment fits |
| `constraints` | the rules a Sutra must meet | check your own output before the checker does |

## 2. Choosing: a panel kind or a fragment

1. **Look for a fragment first.** Match the request's words against `summary`, `questions` and `use_when`; match the data you were given
   (`describe_data`) against each candidate's `data` and its table `params[].columns`. Prefer a fragment whose required columns you can all map.
2. **Respect `avoid_when`.** It names the better fragment for the nearby case. Skip `status` other than `stable`; follow `replaced_by`.
3. **A whole page** (kind `recipe`): fill its `slots` with the fragments listed in `fills`, first one by default; a recipe takes no tables of its own.
4. **No fragment fits:** write a panel of a kind from `kinds`, using only keys listed for it in `sections`. Check the key's level against the Sutra's `rachana:` level.
5. Use `sutra_example.source` of the chosen fragment as the starting text: it compiles on synthetic data; change its `data:` and the column mapping.

## 3. The loop

`search_fragments` (text and your tables) -> `get_fragment` (the whole interface and a ready `use:`) -> write the Sutra -> `check_sutra`
(problems with `code`, `path`, `expected`) -> fix and check again -> `publish_ui` (needs a passing check; the token binds the exact text).
Fix the first problem first: later ones are often its consequence. `expected` lists valid names, nearest first: use it, do not guess.
Attempts per Sutra are counted; after the limit the answer says `stop` and the agent must stop and tell the person what failed.

## 4. Limits an agent must keep

The defaults are `Settings` in `tools/sajha/rachana_genui/settings.py` (a host may lower them): 64 KB of Sutra, 60 panels, 12 tables, 3
check attempts per Sutra, 200 inline rows. Rows come from the data tools, never typed by the agent; no `url:`, markup, script, `page:` or
overlay (`RGK-110` to `RGK-134`). Fragments compute no risk number and no price: every figure must arrive as data. The agent may only use
libraries the host allows and tables the caller may read. Never invent a fragment name, a parameter or a key: if it is not in the
catalogue it does not exist.

## 5. Hand-over to the kit and the tool pack

The kit builds its catalogue in memory from the libraries (`rachana_genui/catalogue.py`, `RACHANA_LIBS`), so the tools and
`fragment-catalogue.json` are generated from the same fragment files and cannot disagree. A host that cannot run the tools (an MCP client
that only reads resources, a prompt builder) reads the JSON file from a checkout or from the published docs; Drishti's Rachana tool pack
(the sajhamcpserver plugin) serves the same document as its catalogue resource and calls the live tools for the caller's data.
Regenerate with `python3 tools/docs/fragment_catalogue.py --write`; `python3 tools/docs/fragment_catalogue.py` (no flag) fails when a file is stale and runs in the tests.
