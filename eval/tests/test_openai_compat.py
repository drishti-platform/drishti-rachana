# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The OpenAI-compatible provider through an injected opener (the session guard of conftest.py refuses every socket)."""
import json
import sys
import urllib.error
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
import rachana_eval as ev  # noqa: E402
from providers import openai_compat as oc  # noqa: E402

KEYVAR = "STUB_EVAL_KEY"
SECRET = "k-not-printed-1234"
PANEL = "- { use: core/data-table@1, with: { rows: \"$.t\", columns: [], title: t } }"


class Answer:
    """What the opener returns: a context manager with the body (as urllib's response)."""

    def __init__(self, data):
        self.data = data

    def __enter__(self):
        return self

    def __exit__(self, *a):
        return False

    def read(self):
        return self.data


@pytest.fixture
def stub():
    """A fake opener (the provider's ``opener``): records each request, fails ``fail`` times with a 503, then answers. No socket."""
    seen = {"bodies": [], "auth": [], "fail": 0, "url": "http://stub.invalid/v1"}

    def opener(req, timeout=None):
        seen["bodies"].append(json.loads(req.data))
        seen["auth"].append(req.get_header("Authorization"))
        if seen["fail"] > 0:
            seen["fail"] -= 1
            raise urllib.error.HTTPError(req.full_url, 503, "unavailable", {}, None)
        return Answer(json.dumps({"choices": [{"message": {"content": PANEL}}], "usage": {"prompt_tokens": 100, "completion_tokens": 50}}).encode())

    seen["opener"] = opener
    return seen


def settings(url, **kw):
    return oc.resolve({"base_url": url, "key_env": KEYVAR, "model": "m", "backoff": 0.0, **kw}, env={})


TASK = {"question": "How big is t?", "tables": [{"name": "t"}]}


def test_a_chat_goes_to_the_stub_with_the_key_in_the_header_and_costs_are_counted(stub):
    c = oc.OpenAiCompat(settings(stub["url"], price_in=1000000.0, price_out=2000000.0), env={KEYVAR: SECRET}, opener=stub["opener"])
    r = c.chat(oc.prompt_for(TASK))
    assert (r.text, r.tokens_in, r.tokens_out) == (PANEL, 100, 50)
    assert stub["auth"] == ["Bearer " + SECRET] and stub["bodies"][0]["model"] == "m"
    assert c.spent == 200.0


def test_a_failing_server_is_retried_then_answers(stub):
    stub["fail"] = 2
    c = oc.OpenAiCompat(settings(stub["url"], retries=2), env={KEYVAR: SECRET}, opener=stub["opener"])
    assert c.chat(oc.prompt_for(TASK)).text == PANEL and len(stub["bodies"]) == 3


def test_retries_run_out_without_the_key_in_the_message(stub):
    stub["fail"] = 9
    c = oc.OpenAiCompat(settings(stub["url"], retries=1), env={KEYVAR: SECRET}, opener=stub["opener"])
    with pytest.raises(oc.ProviderError) as e:
        c.chat(oc.prompt_for(TASK))
    assert SECRET not in str(e.value) and len(stub["bodies"]) == 2


def test_the_spend_cap_stops_the_next_request(stub):
    c = oc.OpenAiCompat(settings(stub["url"], spend_cap=1.0, price_in=1e6), env={KEYVAR: SECRET}, opener=stub["opener"])     # one chat costs 100: past the cap
    c.chat(oc.prompt_for(TASK))
    with pytest.raises(oc.SpendCapReached):
        c.chat(oc.prompt_for(TASK))
    assert len(stub["bodies"]) == 1


def test_a_missing_key_is_off_not_configured_and_sends_nothing():
    s = oc.resolve({"base_url": "x", "key_env": KEYVAR, "model": "m"}, env={})
    assert oc.not_configured(s, {}).startswith("off: not configured")
    with pytest.raises(oc.ProviderError, match="off: not configured"):
        oc.OpenAiCompat(s, env={}).chat([])
    assert oc.not_configured(oc.resolve({}, env={}), {}).startswith("off: not configured")


def test_settings_order_is_cli_then_env_then_file_then_default(tmp_path):
    f = tmp_path / "s.yaml"
    f.write_text("model: from-file\nretries: 7\nbase_url: file-url\n", encoding="utf-8")
    s = oc.resolve({"model": "from-cli", "settings": str(f)}, env={"DRISHTI_EVAL_RETRIES": "5", "DRISHTI_EVAL_MODEL": "from-env"})
    assert (s["model"], s["retries"], s["base_url"], s["spend_cap"]) == ("from-cli", 5, "file-url", oc.DEFAULTS["spend_cap"])


@pytest.mark.skipif(not ev.BUNDLE.is_file(), reason="the tools bundle is missing (python3 tools/js/build_js.py)")
def test_a_run_through_the_stub_is_recorded_in_the_replay_format_and_replays(stub, tmp_path, monkeypatch, capsys):
    monkeypatch.setenv(KEYVAR, SECRET)
    rec = tmp_path / "rec.jsonl"
    tid = ev.load_tasks()[0]["id"]
    args = ["run", "--model", "openai-compat", "--base-url", stub["url"], "--key-env", KEYVAR, "--provider-model", "m", "--tasks", tid, "--record", str(rec)]
    ev.main(args, opener=stub["opener"])
    out = capsys.readouterr().out
    assert SECRET not in out and "hosted baseline: measured" in out
    row = json.loads(rec.read_text(encoding="utf-8").splitlines()[0])
    assert row["id"] == tid and row["t"]["tokens_in"] >= 100
    assert ev.main(["replay", str(rec)]) in (0, 1)
    assert SECRET not in capsys.readouterr().out


def test_an_unconfigured_run_says_pending_key(capsys, monkeypatch):
    for k in list(__import__("os").environ):
        if k.startswith(oc.PREFIX):
            monkeypatch.delenv(k)
    assert ev.main(["run", "--model", "openai-compat"]) == 0
    assert "off: not configured" in capsys.readouterr().out
