# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""No tracked file names a developer's own home folder: the repository is public."""
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
#: the maintainer's account names under a home root
OWN_HOME = re.compile(r"(?:/home/|/Users/|Users\\{1,2})(?:ashutosh|ajsinha)(?![A-Za-z0-9_])", re.IGNORECASE)


def findings(root: Path) -> list[str]:
    r = subprocess.run(["git", "-C", str(root), "grep", "-I", "-n", "-z", "-i", "-E", "ashutosh|ajsinha"], capture_output=True, text=True, errors="replace")
    assert r.returncode in (0, 1), r.stderr
    rows = (x.split("\0", 2) for x in r.stdout.split("\n") if x)
    return [f"{path}:{line}" for path, line, text in rows if OWN_HOME.search(text)]


def test_a_home_path_is_found_wherever_it_is_tracked(tmp_path):
    subprocess.run(["git", "init", "-q", str(tmp_path)], check=True)
    (tmp_path / "tests").mkdir()
    (tmp_path / "tests" / "fixture.txt").write_text("cd /home/" + "ashutosh/work\n")
    (tmp_path / "CHANGELOG.md").write_text("ran in C:\\Users\\" + "Ashutosh\\work\n")
    (tmp_path / "fine.md").write_text("Copyright Ashutosh Sinha <ajsinha@gmail.com>; /home/ops/data\n")
    subprocess.run(["git", "-C", str(tmp_path), "add", "-A"], check=True)
    assert sorted(findings(tmp_path)) == ["CHANGELOG.md:1", "tests/fixture.txt:1"]


def test_no_tracked_file_names_a_developers_own_home():
    found = findings(ROOT)
    assert not found, "a developer's home path in a tracked file (name the folder by a setting or a <placeholder>):\n" + "\n".join(found)
