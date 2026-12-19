# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The direct profile of a constrained model (Sutra S3 a and e): per attempt ONE answer held to the per-request answer schema, no tool loop.

For each task: the fragments the question matches (``search_fragments`` with the task's tables, ``fragments`` of them), the offer built
from them and the tables, the answer schema of that offer (Java ``AnswerSchema`` through the tools bundle: there is no second generator
here), the prompt card (a file named by the ``card`` setting, else one line), ``shots`` k-shot examples made from the matched fragments'
own examples, and the question with the tables offered. The answer ``{reasoning, panels: [{use, with}]}`` is read by Java
``AnswerSchema.read`` through the bundle (the one reader, the server's too): a reasoning that starts with ``DECLINED:`` or ``ASK:`` is
an ending (declined, or a question back) and its floor panel is not drawn; otherwise the reasoning is dropped and the panels go to the
harness as a draft; a refusal goes back with the compiler's problems (at most three attempts, the harness's limit). Every setting is the provider's (CLI > env > file > default); a local server may run with no key."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path

import yaml

DEFAULT_SYSTEM = ("Answer with one JSON object only: reasoning (a short note) and panels, a list of {use, with} where use is one of the "
                  "offered fragments and with holds only that fragment's parameters. Read data only from the offered tables.")


def offered_fragment(found: dict) -> dict:
    """The offer's entry of one fragment (the get_fragment answer): its id, its parameters' type, required and options, and whether it has slots.
    A field selection only: the schema itself is made by AnswerSchema."""
    params = {}
    for name, p in (found.get("params") or {}).items():
        p = p if isinstance(p, dict) else {}
        e = {"type": str(p.get("type")), "required": p.get("required") is True}
        if isinstance(p.get("options"), list):
            e["options"] = [str(o) for o in p["options"]]
        params[str(name)] = e
    out = {"id": found["id"], "params": params}
    if found.get("slots"):
        out["slots"] = True
    return out


def card_text(path: str) -> tuple[str, str]:
    """The prompt card and its sha256 (the card version a run records); the one-line default when no card is named."""
    text = Path(path).read_text(encoding="utf-8") if path else DEFAULT_SYSTEM
    return text, hashlib.sha256(text.encode("utf-8")).hexdigest()[:16]


def menu(found: list[dict]) -> str:
    """The offered fragments in words: id, summary, use-when, parameters; a table parameter that maps columns lists its own column names
    (the keys of its ``columns`` mapping), so a fragment with no k-shot example still shows them."""
    lines = []
    for f in found:
        doc = f.get("doc") or {}
        lines.append(f"- {f['id']}: {doc.get('summary', '')}")
        for w in (doc.get("use-when") or [])[:2]:
            lines.append(f"    use when: {w}")
        for n, p in (f.get("params") or {}).items():
            p = p if isinstance(p, dict) else {}
            lines.append(f"    {n} ({p.get('type')}{', required' if p.get('required') else ''}): {p.get('doc', '')}")
            cols = p.get("columns") if isinstance(p.get("columns"), dict) else {}
            for c, cd in cols.items():
                cd = cd if isinstance(cd, dict) else {}
                lines.append(f"      column {c}{' (optional)' if cd.get('optional') else ''}: {cd.get('doc', '')}")
    return "\n".join(lines)


def shots(found: list[dict], k: int) -> list[dict]:
    """k-shot examples from the matched fragments: a question the fragment answers (its first listed question, else its summary) and the
    fragment's own example as the answer."""
    out = []
    for f in found:
        doc = f.get("doc") or {}
        ex = doc.get("example")
        if len(out) >= 2 * k or not isinstance(ex, dict):
            continue
        q = next(iter(doc.get("questions") or []), None) or doc.get("summary", "")
        out.append({"role": "user", "content": q})
        out.append({"role": "assistant", "content": json.dumps({"reasoning": "", "panels": [ex]}, ensure_ascii=False)})
    return out


def tables_text(offer: dict) -> str:
    rows = []
    for name, t in offer.items():
        cols = ", ".join(c["name"] + " " + c["type"] + (" masked" if c.get("masked") else "") + (" not additive" if c.get("additive") is False else "")
                         for c in t["columns"])
        rows.append(f"{name}{' (one record)' if t.get('record') else ''}: {cols}")
    return "Tables (read them as $.<name>):\n" + "\n".join(rows)


def panels_text(panels: list) -> str:
    """Panels as the YAML list the harness checks."""
    return yaml.safe_dump(panels, sort_keys=False, allow_unicode=True, width=1000, default_flow_style=False)


class DirectModel:
    """The direct profile on an OpenAI-compatible client (a local model server, or any compatible host)."""
    name = "direct"

    def __init__(self, client, engine, draft, ending):
        self.client, self.engine, self.draft, self.ending, self.stopped = client, engine, draft, ending, ""
        self.card, self.card_sha = card_text(client.s["card"])

    def record(self) -> dict:
        """The deterministic settings a run writes into its score line."""
        s = self.client.s
        return {"name": self.name, "provider": s["provider"], "provider_model": s["model"], "temperature": s["temperature"], "seed": s["seed"],
                "max_tokens": s["max_tokens"], "card": self.card_sha, "shots": s["shots"], "fragments": s["fragments"]}

    def attempts(self, task, offer, tools):
        from providers.openai_compat import ProviderError, SpendCapReached
        shapes = {n: {"columns": [{"name": c["name"], "type": c["type"]} for c in t["columns"]]} for n, t in offer.items()}
        hits = tools["search_fragments"].execute({"query": task["question"], "tables": shapes, "limit": self.client.s["fragments"]})["results"]
        found = [g for g in (tools["get_fragment"].execute({"id": h["id"]}) for h in hits) if g.get("found")]
        schema = self.engine.answer_schema({"fragments": [offered_fragment(f) for f in found],
                                            "tables": {n: {"columns": [c["name"] for c in t["columns"]]} for n, t in offer.items()},
                                            "formats": []})["schema"]
        msgs = [{"role": "system", "content": self.card + "\n\nOffered fragments:\n" + menu(found)}] + shots(found, self.client.s["shots"])
        msgs.append({"role": "user", "content": f"{task['question']}\n{tables_text(offer)}"})
        while True:
            try:
                r = self.client.chat(msgs, schema)
            except (SpendCapReached, ProviderError) as e:                      # the run goes on with the floor: no more drafts
                self.stopped = str(e)
                return
            said = self.engine.answer_read(r.text)
            if said.get("ending"):                                             # a decline or a question back: its floor panel is not drawn
                yield self.ending("declined" if said["ending"] == "declined" else "question", said.get("words", ""))
                return
            text = panels_text(said["panels"]) if "error" not in said else "# not an answer of the schema\n"
            problems = yield self.draft(text, r.tokens_in, r.tokens_out, r.seconds)
            msgs = msgs + [{"role": "assistant", "content": r.text},
                           {"role": "user", "content": "The compiler refused the answer:\n" + "\n".join(problems or []) + "\nSend the corrected answer."}]
