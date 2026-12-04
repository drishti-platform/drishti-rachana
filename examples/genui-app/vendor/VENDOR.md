<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Vendored libraries

Copied unchanged (nothing is edited here), loaded from this server only: no CDN, no external URL. `refresh.py` re-vendors them; `VERSIONS.json` records
the commits.

| Item | Where | Source repository, branch, commit | Version | Licence |
|---|---|---|---|---|
| **Drishti Elements**: the complete release tree (`cli.py dist`): the libraries `drishti-core`, `-inputs`, `-grid`, `-chart` (and maps), `-data`, `-views` (the painter), `-events`, `-graph`, `-tree`, `-designer`, their parts and workers, type declarations, fixtures | `drishti-elements/3.6.0-dev/elements/` | drishti-elements, `i9d/elements-parity`, `7158cf7488141d736c1d9406901b059e86953204` | 3.6.0-dev | Proprietary, Ashutosh Sinha (`LICENSE` in the folder) |
| Elements CSS: the design tokens with every theme (light, dark `terminal`, blue, green, wallstreet, crimson ...), the component sheets, the theme files | `drishti-elements/3.6.0-dev/css/`, `themes/`, and the one-file sheet `drishti-elements.css` | same | 3.6.0-dev | same |
| Elements one-file pack: `drishti-elements.js` (all libraries + ECharts, `cli.py pack --libs all --maps --data`) and `drishti-elements-pack.json` (SRI hashes) | `drishti-elements/3.6.0-dev/` | same | 3.6.0-dev | same |
| Elements brand, shared data tables (`data/`), config, tools, gallery (the demos; not loaded by the app), fixtures | `brand/`, `data/`, `config/`, `tools/`, `gallery/`, `fixtures/` | same | 3.6.0-dev | same |
| Fonts and icons: Elements ships no font files (system fonts); its icon set is drawn by the painter (inline SVG) and the brand SVGs are in `brand/` | | same | | same |
| Apache ECharts | `drishti-elements/3.6.0-dev/vendor/echarts/` | bundled in Elements | 6.1.0 | Apache-2.0 (`LICENSE`, `NOTICE`; `LICENSE-d3` for the d3 code inside) |
| ECharts GL (one local change, `PATCHED.md`) | `.../vendor/echarts-gl/` | bundled in Elements | 2.1.0 | BSD-3-Clause |
| Natural Earth country and admin-1 boundaries, world regions | `.../vendor/echarts/maps/` | bundled in Elements | 5.1 | Public domain |
| Apache Arrow JS | `.../vendor/apache-arrow/21.1.0/` | bundled in Elements | 21.1.0 | Apache-2.0 (`LICENSE`, `NOTICE`) |
| CodeMirror 5 | `.../vendor/codemirror/` | bundled in Elements | 5.x | MIT |
| Elements' own list of the above, with licence policy | `.../vendor/VENDOR.md` | | | |
| **Rachana JavaScript bundles**: `rachana.runtime.js` (compile + bind, what `<rachana-view>` loads) and `rachana.tools.js` (adds editing and doc lint; what the page uses for the browser compile check and what `mini-racer` runs), TeaVM builds, with `SHA256SUMS` | `rachana/js/bundle/` | drishti-rachana, `i9d/level-14`, `c3b94cce35a109ad4d033314e17dbd7b9e84781d` (language level 1.4, contract 1.5) | 1.4.2 | Proprietary, Ashutosh Sinha (`rachana/LICENSE`) |
| Rachana runtime sources: `<rachana-view>`, the Data Protocol client over Elements' `rdpSource`, the screen and worker | `rachana/js/src/` | same | 1.4.2 | same |
| **Rachana Python package** (`drishti_rachana`: Data Protocol host, engine, libraries reader; its adapters and conformance runner; the bundles live in `rachana/js/bundle`) | `rachana/python/drishti_rachana/` | same | 1.4.2 | same |
| **GenUI kit** `rachana_genui` (catalogue, checker, boards, row sources) and the five tools' definitions `schemas/*.json` | `rachana/kit/` | drishti-rachana `tools/sajha`, same commit | 0.1.0 | same |
| **Fragment libraries** `core`, `finance`, `ops` (fragments and their examples) | `rachana/libraries/` | drishti-rachana `libraries/`, same commit | 1 | same |
| Language tables: `rachana.lang.json`, `sutra.schema.json` | `rachana/spec/` | drishti-rachana `spec/1/`, same commit | 1.4 | specification licence (same repository) |

Third-party code inside Elements is only under the licences its own `vendor/VENDOR.md` allows (MIT, Apache-2.0, BSD, ISC, OFL, MPL, public domain). Nothing here
is fetched at run time.
