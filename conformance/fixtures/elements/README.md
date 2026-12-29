<!-- Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../../LICENSE-SPEC.md. -->
# Elements fixtures for the level 1.11 cases

Input files a host's `ElementsResolver` serves to the `elements` profile (SPEC 2.19.1). A case names a folder with `given.elements`
(CONFORMANCE 5.1). These are not case files: no runner walks them as cases, and `FROZEN.sha384` does not list them. A reader finds each
schema file at the path the manifest's `schemas` and `schema` name; nothing here hard-codes a file name.

| Folder | Source |
|---|---|
| `kinds-format-1` | Drishti Elements, option-schema format 1, release candidate commit `a9fa063c` ("Option schemas: drishti_options.schema.json; the guards after the merges"): the manifest, its sixteen schema files and `option_schema_cases.json`, copied byte for byte and never edited. It is copied again at the Elements release tag, and the cases' expected answers are derived again then |
| `synthetic-format-1` | written for these cases in the same format: the library `drishti-test-kit` (no such element exists) with seven kinds that show what the real ones do not: a kind with `use`, a container with slots, a host of Sutras, binds to a number and to a list, a record data place, an `x-host` and an `untyped` option, a nullable detail bound whole, a `$ref` and a `null` detail, an open detail (the kind is left out; on a kind with `use` it is kept), a manifest field the format does not know (ignored) |

| File | SHA-256 |
|---|---|
| `kinds-format-1/drishti-chart-core/drishti_options.schema.json` | `730ac95eafd22ef1457ac7ef79ad40d0ee90de1730fdd3ae0a164360bb0a99ea` |
| `kinds-format-1/drishti-graph-core/drishti_options.schema.json` | `87988e7ce181e8bba0134e3023a9586d45871568e53d143f2851c5b237d731b4` |
| `kinds-format-1/drishti-grid-view/drishti_options.schema.json` | `5eba8de965d4eed0b8443f70a051ad0a4fd81ea0e5971edf862498921766e39a` |
| `kinds-format-1/drishti-inputs-code/drishti_options.schema.json` | `1dcffe26e7642e520dcf0462e5b860589967d474af6433e36c6aa3f83d78ed75` |
| `kinds-format-1/drishti-inputs-core/drishti_options.schema.json` | `efe6696f2165898bfe495ba1a74b148e3dbdde10d4053195635f3b82ea36bbcf` |
| `kinds-format-1/drishti-inputs-dates/drishti_options.schema.json` | `2180e2ef6b2e5ee5d0c45017547d3cf5c23e175170672a7fea520aba697ddd3e` |
| `kinds-format-1/drishti-inputs-filters/drishti_options.schema.json` | `f8ef185ada6805c10897e895b9cb87dada6040e8ee7dd92ce6eadb49a866e8b7` |
| `kinds-format-1/drishti-inputs-forms/drishti_options.schema.json` | `812170760b0d185a8367f849039f31f209c69129fb8f4ee68ce3fd1130f0def5` |
| `kinds-format-1/drishti-inputs-more/drishti_options.schema.json` | `ce12d29d6b31ae9266f296b5f05cac2764a70f7106dcd4921bc0d15b2bd3fb04` |
| `kinds-format-1/drishti-tree-core/drishti_options.schema.json` | `a1dfef19547a483aed3e587b798385afbfe5a98dec291ee63f3008c058da3b0f` |
| `kinds-format-1/drishti-tree-sequence/drishti_options.schema.json` | `4ec3c587620baeba5cf489712611cee423478929f7378cbe6245c5cd6d2a3dda` |
| `kinds-format-1/drishti-tree-spans/drishti_options.schema.json` | `2b4f92287763e3dc4011a04b98c951d725e820ac89f01c47189c184eb37c9e8c` |
| `kinds-format-1/drishti-views-board/drishti_options.schema.json` | `c3f41af9ffb323e67f8775c977b84f7d0505f59c38bb29d11dcf4d483eec9b57` |
| `kinds-format-1/drishti-views-core/drishti_options.schema.json` | `e6c31495fd557ba7a12dda52a14f17bed477cc3c2074f9b6b2c9408a372b1a5b` |
| `kinds-format-1/drishti-views-shell/drishti_options.schema.json` | `5d3d375ff220c012eb1adc5a2b3753ff30f2be8279f2e638d9af4373f1878649` |
| `kinds-format-1/drishti-views-threads/drishti_options.schema.json` | `2d5babe55a8d4c403cbb74fc7136d6e76ef2250b6aface11eb175db57afc8f75` |
| `kinds-format-1/drishti_kinds.json` | `193a32f336f61dbdbd4621217fcbb3d2f2158e85ce1b57665a5be7580e8100d2` |
| `kinds-format-1/option_schema_cases.json` | `d920c5a87ab98c24ba0b6cf34e1104c80369c912d94daf5cf5f4c9599f133828` |
| `synthetic-format-1/drishti-test-kit/drishti_options.schema.json` | `0b3e778f1232d8d0daa5d9b9715e629cd6e849e31774d33c7f424e41396b90a5` |
| `synthetic-format-1/drishti_kinds.json` | `e47cb817102f089caa30bb8f791ae0fc2c36f2928c5398824cfea4db408146bf` |
