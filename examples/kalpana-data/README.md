<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# kalpana-data: the Kit's reference data sources

The example of [the first-hour guide](../../docs/KALPANA_FIRST_HOUR.md): a SQLite ledger and a stand-in pricing service declared in one file,
`kalpana-data.yaml`, served through the Data Protocol with each person's own rights. Synthetic data only (fictional desks, clients and
figures); loopback only; standard library plus PyYAML.

| File | What |
|---|---|
| `kalpana-data.yaml` | the declaration: one `sql` source, one `rest` source, two tables |
| `seed_ledger.py` | writes `ledger.db` (10 positions on 3 desks) |
| `pricing_service.py` | the stand-in REST service (`GET /api/quotes`), answering only signed-in people |
| `serve.py` | the guide's host: the tables under `/rdp/data`, a demo sign-in of `ana` and `ben`, the read log `kalpana-audit.jsonl` |
| `positions.sutra.yaml` | the board of the guide |

Linux or macOS (Windows: `py -3.13` for `python`, `set` for `export`):

```bash
cd examples/kalpana-data
export PYTHONPATH="$PWD/../../python/src"
python seed_ledger.py
python -m drishti_rachana data check kalpana-data.yaml
python pricing_service.py --port 19611 &
python serve.py --port 19610 &      # then open http://127.0.0.1:19610/rdp/data/tables as ana / ana-demo
```

Stop the two servers with `kill %1 %2`. The guide shows every step with its real output; `python/tests/test_sources_guide.py` runs it.

| Problem | Fix |
|---|---|
| `table positions is off: ... no database file` | run `python seed_ledger.py` first |
| `No module named drishti_rachana` | set `PYTHONPATH` as above, or install the wheel |
| `reading YAML needs pyyaml` | install PyYAML from your own package index |
| `address already in use` | choose other ports (`--port`), and change `base-url` in `kalpana-data.yaml` to match |
