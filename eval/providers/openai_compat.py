# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""An OpenAI-compatible chat provider for the evaluation (the S2 hosted baseline and any compatible server), on stdlib urllib only.

Every setting is resolved CLI > environment (DRISHTI_EVAL_<NAME>) > settings file (YAML, --settings or DRISHTI_EVAL_SETTINGS) > default.
No server address, model name or key is written here: the defaults are empty, and an empty base URL, model or key is "off: not configured".
The key is read from the environment variable NAMED by key_env; its value is never printed, logged or put in an error message."""
from __future__ import annotations

import json
import os
import time
import urllib.error
import urllib.request
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Optional

import yaml

PREFIX = "DRISHTI_EVAL_"
DEFAULTS: dict[str, Any] = {"provider": "openai-compat", "base_url": "", "key_env": "", "model": "", "spend_cap": 5.0, "retries": 2,
                            "timeout": 120.0, "temperature": 0.0, "max_tokens": 2048, "price_in": 0.0, "price_out": 0.0, "backoff": 1.0,
                            # the direct profile (providers/direct.py): a fixed seed (-1: none sent), more request fields as a JSON object
                            # (a server's own switches, such as its thinking mode), the prompt card file, k-shot examples, fragments offered
                            "seed": -1, "extra": "", "card": "", "shots": 3, "fragments": 5}
_TYPES = {k: type(v) for k, v in DEFAULTS.items()}


class SpendCapReached(RuntimeError):
    """The cap of the run is used up: no further request is sent."""


class ProviderError(RuntimeError):
    """The server did not answer after the retries (the message never carries the key)."""


def resolve(cli: Optional[dict] = None, env: Optional[dict] = None, settings_file: Optional[str] = None) -> dict:
    """The settings: CLI > env > file > default. A CLI value of None means "not given"."""
    env = os.environ if env is None else env
    path = (cli or {}).get("settings") or env.get(PREFIX + "SETTINGS") or settings_file
    filed = (yaml.safe_load(Path(path).read_text(encoding="utf-8")) or {}) if path else {}
    out = {}
    for k, default in DEFAULTS.items():
        for raw in ((cli or {}).get(k), env.get(PREFIX + k.upper()), filed.get(k)):
            if raw is not None and raw != "":
                out[k] = _TYPES[k](raw)
                break
        else:
            out[k] = default
    return out


def not_configured(s: dict, env: Optional[dict] = None, need_key: bool = True) -> Optional[str]:
    """None when the provider can run, else the reason, starting with "off: not configured". A local server (``need_key=False``) may
    have no key: then none is sent; a key variable that is named must still be set."""
    env = os.environ if env is None else env
    keyed = need_key or bool(s["key_env"])
    missing = [n for n, ok in (("base_url", s["base_url"]), ("model", s["model"]), ("key_env", s["key_env"] or not keyed),
                               ("the key variable", not keyed or (s["key_env"] and env.get(s["key_env"])))) if not ok]
    return ("off: not configured (" + ", ".join(missing) + ")") if missing else None


@dataclass
class Reply:
    text: str
    tokens_in: int
    tokens_out: int
    seconds: float


class OpenAiCompat:
    def __init__(self, settings: dict, env: Optional[dict] = None, opener=None, need_key: bool = True):
        self.opener = opener or urllib.request.urlopen              # injected by the tests: they open no socket
        self.s = settings
        self.env = os.environ if env is None else env
        self.need_key = need_key
        self.spent = 0.0
        self.requests = 0

    def off(self) -> Optional[str]:
        return not_configured(self.s, self.env, self.need_key)

    def body(self, messages: list[dict], schema: Optional[dict] = None) -> dict:
        """The request body: the model, the messages, the decoding settings; with a schema, ``response_format`` json_schema (strict)."""
        b: dict[str, Any] = {"model": self.s["model"], "messages": messages, "temperature": self.s["temperature"], "max_tokens": self.s["max_tokens"]}
        if self.s["seed"] >= 0:
            b["seed"] = self.s["seed"]
        if schema is not None:
            b["response_format"] = {"type": "json_schema", "json_schema": {"name": "answer", "strict": True, "schema": schema}}
        if self.s["extra"]:
            more = json.loads(self.s["extra"])
            if not isinstance(more, dict):
                raise ValueError("the extra setting is a JSON object")
            b.update({k: v for k, v in more.items() if k not in b})
        return b

    def chat(self, messages: list[dict], schema: Optional[dict] = None) -> Reply:
        why = self.off()
        if why:
            raise ProviderError(why)
        if self.spent >= self.s["spend_cap"]:
            raise SpendCapReached(f"spend cap {self.s['spend_cap']} reached (spent {self.spent:.4f})")
        body = json.dumps(self.body(messages, schema)).encode("utf-8")
        headers = {"Content-Type": "application/json"}
        if self.s["key_env"]:
            headers["Authorization"] = "Bearer " + self.env[self.s["key_env"]]
        req = urllib.request.Request(self.s["base_url"].rstrip("/") + "/chat/completions", data=body, method="POST", headers=headers)
        last = "no attempt"
        for attempt in range(self.s["retries"] + 1):
            t0 = time.monotonic()
            try:
                with self.opener(req, timeout=self.s["timeout"]) as r:
                    data = json.loads(r.read().decode("utf-8"))
                u = data.get("usage") or {}
                reply = Reply(data["choices"][0]["message"]["content"] or "", int(u.get("prompt_tokens", 0)), int(u.get("completion_tokens", 0)),
                              round(time.monotonic() - t0, 3))
                self.requests += 1
                self.spent += (reply.tokens_in * self.s["price_in"] + reply.tokens_out * self.s["price_out"]) / 1e6
                return reply
            except urllib.error.HTTPError as e:
                last = f"HTTP {e.code}"
                if e.code < 500 and e.code != 429:
                    break
            except (urllib.error.URLError, TimeoutError, OSError, ValueError, KeyError, IndexError) as e:
                last = type(e).__name__
            if attempt < self.s["retries"]:
                time.sleep(self.s["backoff"] * (2 ** attempt))
        raise ProviderError(f"the server did not answer: {last}")


def prompt_for(task: dict, problems: Optional[list] = None) -> list[dict]:
    """The messages for one attempt: the question and the tables offered; after a refusal, the compiler's problems."""
    tables = ", ".join(t["name"] for t in task["tables"])
    msgs = [{"role": "system", "content": "Answer with the panels of a Sutra board only (a YAML list), no prose and no code fences."},
            {"role": "user", "content": f"{task['question']}\nTables: {tables}"}]
    if problems:
        msgs.append({"role": "user", "content": "The compiler refused the last draft:\n" + "\n".join(problems) + "\nSend the corrected panels."})
    return msgs
