# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""PROTOCOL 8.3 item 3 on the Python host, as the Java ResumeEqualsUninterruptedTest checks it: a reader that resumes after a position
and applies what follows holds the same table as the reader that stayed on the stream, or is told to read the rows again
(``recovered: false``; the host never replays a filtered reader's backlog). Seeded, so a failure repeats."""
import random

from drishti_rachana.server import DataHost

FILTERS = {
    "all": None,
    "big": {"op": ">", "args": [{"col": "n"}, {"lit": 4}]},
    "even-group": {"op": "==", "args": [{"col": "g"}, {"lit": "a"}]},
}
MATCH = {"all": lambda r: True, "big": lambda r: r["n"] > 4, "even-group": lambda r: r["g"] == "a"}


def _apply(rows: dict, data: dict) -> None:
    if data.get("reset") is not None:
        rows.clear()
        for r in data["reset"]:
            rows[r["id"]] = dict(r)
    for k in data.get("remove") or []:
        rows.pop(k[0] if isinstance(k, (list, tuple)) else k, None)
    for op in ("update", "add"):
        for r in data.get(op) or []:
            rows[r["id"]] = {**rows.get(r["id"], {}), **r}


def _row(rng: random.Random, i: int) -> dict:
    return {"id": i, "g": rng.choice("ab"), "n": rng.randint(0, 9)}


def _run(seed: int) -> None:
    rng = random.Random(seed)
    h = DataHost()
    start = [_row(rng, i) for i in range(4)]
    t = h.add_table("t", [dict(r) for r in start], key=["id"], schema={"columns": [{"name": "id", "type": "integer"}, {"name": "g", "type": "string"},
                    {"name": "n", "type": "integer"}], "key": ["id"], "can": ["page", "changes", "changes.filter", "replay"]})
    t.snapshot()
    epoch = t.epoch
    states = [{r["id"]: dict(r) for r in t.snapshot()}]        # the rows after seq k, by k
    for _ in range(rng.randint(3, 12)):
        live = [r["id"] for r in t.overlay.values()]
        kind = rng.choice(["add", "update", "remove", "remove"] if live else ["add"])
        if kind == "add":
            h.publish("t", {"add": [_row(rng, rng.randint(0, 9))]})
        elif kind == "update":
            h.publish("t", {"update": [{"id": int(rng.choice(live)), "n": rng.randint(0, 9)}]})
        else:
            h.publish("t", {"remove": [[int(rng.choice(live))]]})
        states.append({r["id"]: dict(r) for r in t.overlay.values()})
    for name, flt in FILTERS.items():
        for pos in range(len(states)):
            held = {k: dict(v) for k, v in states[pos].items() if MATCH[name](v)}
            out: list = []
            sub = h.subscribe("t", f"{epoch}:{t.seq - (len(states) - 1 - pos)}", flt, 0, out.append)
            if not sub.recovered:
                assert flt is not None, (seed, name, pos)
                continue                                         # the reader reads the rows again: nothing to compare
            for f in out:
                _apply(held, f["data"])
            want = {k: v for k, v in states[-1].items() if MATCH[name](v)}
            assert held == want, (seed, name, pos)
            sub.close()


def test_resume_equals_uninterrupted_100_seeds():
    for seed in range(100):
        _run(seed)


def test_filtered_resume_with_a_backlog_is_a_resync_not_a_partial_replay():
    h = DataHost()
    t = h.add_table("t", [{"id": 1, "g": "a", "n": 9}], key=["id"], schema={"columns": [{"name": "id", "type": "integer"}, {"name": "g", "type": "string"},
                    {"name": "n", "type": "integer"}], "key": ["id"], "can": ["page", "changes", "changes.filter", "replay"]})
    t.snapshot()
    at = f"{t.epoch}:{t.seq}"
    h.publish("t", {"update": [{"id": 1, "n": 1}]})              # the row leaves the filter after the reader's position
    sub = h.subscribe("t", at, FILTERS["big"], 0, lambda f: None)
    assert sub.recovered is False
