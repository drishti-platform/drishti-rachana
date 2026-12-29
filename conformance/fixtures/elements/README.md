<!-- Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../../LICENSE-SPEC.md. -->
# Elements fixtures for the level 1.11 cases

Input files a host's `ElementsResolver` serves to the `elements` profile (SPEC 2.19.1). A case names a folder with `given.elements`
(CONFORMANCE 5.1). These are not case files: no runner walks them as cases, and `FROZEN.sha384` does not list them.

| Folder | Source | Files and SHA-256 |
|---|---|---|
| `kinds-format-1` | Drishti Elements, option-schema format 1 as frozen ("Option schemas: format v1 frozen", commit `7e40e519`): copied byte for byte, never edited | listed below |
| `synthetic-format-1` | written for these cases in the same format: the library `drishti-test-kit` (no such element exists) with five kinds that show what the real four do not: a kind with `use`, a container with slots, a host of Sutras, binds to a number and to a list, a record data place, an `x-host` and an `untyped` option | listed below |

| File | SHA-256 |
|---|---|
| `kinds-format-1/drishti-chart-core/options.schema.json` | `26b87917f4f293bc353bf452720a4a4a136d0be91dee3f01c3f82d357e82f2fd` |
| `kinds-format-1/drishti-graph-core/options.schema.json` | `7cefde4cf83878f7a50b480a0e3bbcab6c3c2c7e6bdfdb31499b4a81d9ccddad` |
| `kinds-format-1/drishti-grid-view/options.schema.json` | `0b5c9a16cdd4c55877e8a1009fa6ded31e1fca52d6459ef8cdf057623b3c7130` |
| `kinds-format-1/drishti-inputs-forms/options.schema.json` | `e8bb916b16808added58c4db00579f73f1a700a5184e4e4d332c9a259b74e005` |
| `kinds-format-1/drishti_kinds.json` | `308d096f6264c5fae828ad0da27e49d7866b9cfe7aeac6a3833439699af6af12` |
| `kinds-format-1/option_schema_cases.json` | `287e207e4c95493f64e4e3b49e4e321ef314873b58c1a574b4e3a11b70f75125` |
| `synthetic-format-1/drishti-test-kit/options.schema.json` | `1ef6fe6dc8f0d41f601f6980fd3ba5ff91b3c08f586fceaa692538f816c717ce` |
| `synthetic-format-1/drishti_kinds.json` | `e92b297bf8486caa64e846afdf09cbd56778e49af9321749a927068a9ad79003` |

When Elements releases more kinds, a new folder is added beside these (its own cases with it); these folders and the cases that name them
do not change.
