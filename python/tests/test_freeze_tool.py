# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""tools/regime/freeze.py --append: a released FROZEN.sha384 only ever grows."""
import shutil
import subprocess
import sys
from pathlib import Path

import pytest

TOOL = Path(__file__).resolve().parents[2] / "tools" / "regime" / "freeze.py"


@pytest.fixture
def repo(tmp_path):
    """A small repository of its own: the tool finds conformance/1 beside itself."""
    (tmp_path / "tools" / "regime").mkdir(parents=True)
    shutil.copy(TOOL, tmp_path / "tools" / "regime" / "freeze.py")
    cases = tmp_path / "conformance" / "1" / "el"
    cases.mkdir(parents=True)
    (cases / "a.yaml").write_text('- since: "1.2"\n')
    (cases / "b.yaml").write_text('- since: "1.13"\n')
    assert freeze(tmp_path, "--released", "v1.13.0").returncode == 0
    return tmp_path


def freeze(repo, *args):
    return subprocess.run([sys.executable, str(repo / "tools" / "regime" / "freeze.py"), *args], capture_output=True, text=True)


def frozen(repo):
    return (repo / "conformance" / "1" / "FROZEN.sha384").read_bytes()


def test_append_adds_the_new_cases_and_leaves_every_line_as_it_was(repo):
    before = frozen(repo)
    (repo / "conformance" / "1" / "el" / "0.yaml").write_text('- since: "1.14"\n')     # sorts before the listed ones
    (repo / "conformance" / "1" / "el" / "later.yaml").write_text('- since: "1.15"\n')
    assert freeze(repo, "--append", "v1.14.0").returncode == 0
    after = frozen(repo)
    assert after.startswith(before)
    added = after[len(before):].decode().splitlines()
    assert [line.split()[1:] for line in added] == [["el/0.yaml", "v1.14.0"]]            # not the 1.15 case
    assert freeze(repo, "--append", "v1.14.0").returncode == 0 and frozen(repo) == after   # nothing new: nothing written


@pytest.mark.parametrize("change", ["edited", "removed"])
def test_append_refuses_when_a_listed_case_changed(repo, change):
    case = repo / "conformance" / "1" / "el" / "a.yaml"
    case.write_text('- since: "1.2"\n- edited\n') if change == "edited" else case.unlink()
    (repo / "conformance" / "1" / "el" / "c.yaml").write_text('- since: "1.13"\n')
    before = frozen(repo)
    r = freeze(repo, "--append", "v1.13.1")
    assert r.returncode != 0 and "el/a.yaml" in r.stderr and frozen(repo) == before


def test_a_released_file_is_not_rewritten_and_only_a_released_one_is_appended_to(repo):
    before = frozen(repo)
    assert freeze(repo, "--released", "v1.14.0").returncode != 0 and frozen(repo) == before
    (repo / "conformance" / "1" / "FROZEN.sha384").write_text("# state: pre-release\n")
    assert freeze(repo, "--append", "v1.14.0").returncode != 0
