# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The library gates that need the ranker (SPEC 2.11.18; the others, LG1-LG5 and LG8, are the Java tool's ``rachana lib gate``):

* **LG10 retrieval**: every fragment of a library is found by each of its own ``doc.questions`` among the first three results of a
  search within its library (draft and deprecated fragments are not searched and not checked);
* **LG11 distinctness**: two fragments of one library whose data shape is the same and whose doc words are close fail unless each
  names the other in its ``avoid-when`` (the difference, told apart for an AI).

One ranker: both gates call :class:`drishti_rachana_genui.catalogue.Catalogue`, the ranker of ``search_fragments``.

    python -m drishti_rachana_genui.gates <libraries folder> [library ...]      exit 1 on a failure
"""
from __future__ import annotations

import sys
from typing import Iterable, Optional

from . import catalogue

TOP = 3
#: LG11: the share of doc words two fragments have in common (Jaccard) above which they are near-duplicates
CLOSE = 0.6


def lg10(cat: "catalogue.Catalogue", library: str) -> list[str]:
    """The LG10 failures of one library: a question of a fragment that does not find it in the first TOP results."""
    fails = []
    for e in sorted(cat.entries.values(), key=lambda e: e.id):
        if e.library != library or e.status in catalogue.HIDDEN:
            continue
        for q in e.doc.get("questions") or []:
            ids = [r["id"] for r in cat.search(str(q), library=library, limit=TOP)]
            if e.id not in ids:
                fails.append(f"LG10 {e.id}: its question '{q}' finds {', '.join(ids) or 'nothing'} in the first {TOP}")
    return fails


def _signature(e) -> tuple:
    sh = e.shape()
    return (tuple(sorted((n, tuple(sorted((c, str(d["type"])) for c, d in t["columns"].items() if not d["optional"])))
                         for n, t in sh["tables"].items())),
            tuple(sorted((n, v["type"]) for n, v in sh["values"].items() if v["required"])))


def lg11(cat: "catalogue.Catalogue", library: str) -> list[str]:
    """The LG11 failures of one library: a pair with the same data shape and close doc words that do not tell each other apart."""
    es = sorted((e for e in cat.entries.values() if e.library == library and e.status not in catalogue.HIDDEN), key=lambda e: e.id)
    words = {e.id: set(w for f in ("summary", "use-when", "keywords", "questions") for w in e.text[f]) for e in es}
    fails = []
    for i, a in enumerate(es):
        for b in es[i + 1:]:
            if a.name == b.name or _signature(a) != _signature(b):
                continue
            wa, wb = words[a.id], words[b.id]
            if not wa or not wb or len(wa & wb) / len(wa | wb) < CLOSE:
                continue
            told = lambda x, y: any(f"{y.library}/{y.name}" in str(s) for s in x.doc.get("avoid-when") or [])
            if not (told(a, b) and told(b, a)):
                fails.append(f"LG11 {a.id} and {b.id}: the same data shape and close docs; merge them, or name each other in avoid-when "
                             "with the difference")
    return fails


def run(paths: Iterable[str], libraries: Optional[Iterable[str]] = None) -> list[str]:
    """The findings of the library gates (LG-10, LG-11) over the libraries at the paths."""
    cat = catalogue.load(list(paths))
    names = list(libraries or sorted(cat.libraries))
    return [f for n in names for f in lg10(cat, n) + lg11(cat, n)]


def main(argv: Optional[list] = None) -> int:
    """Command line of the library gates; returns the exit status."""
    argv = list(sys.argv[1:] if argv is None else argv)
    if not argv:
        print(__doc__.strip().splitlines()[-1].strip(), file=sys.stderr)
        return 2
    fails = run([argv[0]], argv[1:] or None)
    for f in fails:
        print(f)
    print(f"LG10, LG11: {len(fails)} failure(s)")
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())
