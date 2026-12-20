<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Developing Rachana

How to build and test every runtime of this repository: the Java reference, the JavaScript bundles and packages, the Python package, the conformance suite and the guards. The IDE launchers are in the Java section below.

## Requirements

| Need | Version | For |
|---|---|---|
| JDK | 21 | the Java build, the compiler, the server, the CLI (`java/mvnw` downloads Maven) |
| Node | 20 or later | the JavaScript packages and their tests, Studio, the dev server |
| Python | 3.13 (3.10 is the package's minimum) | the Python SDK, the JavaScript bundle build, the conformance runner and the checks |

Rachana never makes a virtual environment: run the Python tools with the Python you choose (Linux and macOS `python3`, Windows `py -3.13`), and install the packages you need into it yourself from this checkout (for example `python3 -m pip install -e 'python[test,v8]'`).

## Build and test

| | Linux / macOS | Windows |
|---|---|---|
| every module, test, guard and the compatibility regime | `cd java && ./mvnw clean verify` | `cd java` then `mvnw.cmd clean verify` |
| compile and package only | `./mvnw clean verify -DskipTests` | `mvnw.cmd clean verify -DskipTests` |
| the JavaScript bundles (TeaVM), checked against the conformance suite | `python3 tools/js/build_js.py` | `py -3.13 tools\js\build_js.py` |
| the conformance suite on the JVM | `python3 tools/conformance/rachana_conformance.py --jvm` | `py -3.13 tools\conformance\rachana_conformance.py --jvm` |
| the Node tests | `java/mvnw -f js/pom.xml exec:exec@node-tests` | `java\mvnw.cmd -f js\pom.xml exec:exec@node-tests` |
| the Python tests | `python3 -m pytest -q python/tests` | `py -3.13 -m pytest -q python\tests` |
| the shipped examples | `python3 examples/check_examples.py` | `py -3.13 examples\check_examples.py` |
| install a release (on its tag only) | `git checkout vX.Y.Z && cd java && ./mvnw clean install -DskipTests` | `mvnw.cmd clean install -DskipTests` |

Never install from a branch.

## Java reactor

The Java reference implementation of Rachana: a Maven reactor, group `com.ash.drishtiplatform.rachana`, Java 25. Each module is a named Java
module (`module-info.java`).

### Modules

| Module | Holds |
|---|---|
| `rachana-api` | `Node` (the value interface) and Rachana's own nodes (`Node.of`); zero dependencies |
| `rachana-core` | the compiler: `com.ash.drishtiplatform.rachana` (Sutra writer, text, expressions, wiring, schema, layout and pivot editors, problems), `el` and `el.check` (Rachana-EL and its checker), `format` (formats, tones, world regions), `model`, `parse` (the positional YAML reader and the section readers), `design.ops` (editing operations), `profile` (profiles, grammar), `lib` (libraries), `table` (live-table declarations), `bind`, `view`, `control`, `wire` (the binder, the ViewModel and its canonical writer, controls, event wiring) |
| `rachana-tools` | `LibraryTool` and `LibraryGates` (`rachana lib`), `LangFiles` (the generated `spec/1` language files) |
| `rachana-data` | the Data Protocol: `TableProvider`, `ProtocolHost` and `ProtocolHttp`, JSON, Arrow and NDJSON rows, `TableClient`, the `ReferenceServer` |
| `rachana-live` | live tables: `LiveTables`, the snapshot, stream, authoriser, audit and change-sink interfaces (`spi`), the `Outbox`, the `LiveReferenceServer` ([guide](IN_YOUR_APP.md#live-tables-editing-and-approvals)) |
| `rachana-server` | the standalone server: a project folder of Sutras as pages, the Data Protocol over tables from files, JDBC and REST kept live, sign-in, edits; `java -jar rachana-server-<version>-all.jar serve --config <file>`; every key in [rachana-server.example.yaml](../java/rachana-server/rachana-server.example.yaml) ([guide](IN_YOUR_APP.md#the-rachana-server)) |
| `rachana-cli` | `com.ash.drishtiplatform.rachana.cli.Main`: `rachana lib build, sign, keygen, pack, verify, lock, gate, freeze, contracts, check-host` |
| `rachana-js` | the TeaVM build of the compiler into the JavaScript bundles (profile `-Pjs`) |
| `rachana-conformance` | `JvmRuntime`: the conformance runtime program over `rachana-core` (RUNNER section 5) |
| `rachana-conformance-cases` | the cases and specification as a jar, no code |
| `rachana-compat` | the compatibility regime's tests: frozen cases, level replay, customer corpus, contract append-only, API surface, reserved names |
| `rachana-guards` | the guards: names no host, dependency allow-list, public surface, licence header and line cap |

`rachana-core` bundles two data files whose home is Drishti Elements (`formats.yaml`, `world-regions.yaml`), read from the
pinned copy under `js/vendor/drishti-elements/<drishti.elements.version>/data/`; there is no second copy.

### Split exemptions

[SPLIT_EXEMPTIONS.md](../java/SPLIT_EXEMPTIONS.md) is a file the guards read (not a document): the dependencies and host-word files the build still allows. The guards fail on anything not listed and on a listed item that is no longer used, so the list only shrinks.

### Build and test

```text
cd java
./mvnw clean verify                 # every module, its unit tests and the guards (JDK 25)
```

Windows: `mvnw.cmd clean verify`. The wrapper needs `JAVA_HOME` (or `java` on the PATH) to be JDK 25: a shell whose `JAVA_HOME` is
Java 8 must point it at the JDK 25 folder first.

Never `install` a snapshot: only a release tag is installed, for Drishti (see [Installing a release for Drishti](#installing-a-release-for-drishti)).

### Build and run in the IDE

JetBrains (IntelliJ IDEA for Java, PyCharm for Python) and VS Code; the launchers are checked in (folders **IntelliJ-rachana-<purpose>** and **PyCharm-rachana-<purpose>**, purposes build, run, test, install, check; one `run-configs/`). This is the one home of the IDE instructions of Rachana; Lake and Elements link here for the shared parts.

#### IntelliJ IDEA

Java only: no Python, no Python plugin. The same Maven runs in the IDE and in a terminal.

#### Prerequisites

| You need | How |
|---|---|
| **A JDK 25** | Linux `/usr/lib/jvm/java-25-openjdk-amd64`, Windows `C:\jdk-25`, macOS `/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home` |
| **IntelliJ IDEA** (Community or Ultimate) | its bundled Maven builds everything; `./mvnw` is the same Maven for a terminal |

#### Open the project

1. **File → Open**, choose the repository root, **Open as Project**, then in the Maven tool window **+** add `java/pom.xml`. Wait for the Maven import and
   the indexing; the Maven tool window lists the `rachana-*` modules. The launchers are in `run-configs/` at the root.
2. **File → Project Structure → Project → SDK**: **Add SDK → JDK…**, choose the JDK 25 folder; **Language level** *SDK default*.
3. **Settings → Build, Execution, Deployment → Build Tools → Maven → Runner → JRE**: *Use Project JDK*. Maven in the IDE ignores your
   shell's `JAVA_HOME`. An *invalid target release* or *release version 21 not supported* error means the wrong JDK is set here.
4. The drop-down at the top right lists the configurations of `run-configs/` under the folders **IntelliJ-rachana-...** and **PyCharm-rachana-...**: the Maven launchers,
   the Java programs and the JavaScript launchers below.

#### The Maven launchers

Open a configuration and press **Run** (Shift+F10). They run from `java/` (the working directory is set in each).

| Run configuration | What it runs | Use it when |
|---|---|---|
| **Rachana: build all** | `clean verify -DskipTests`: every module compiles, the jars are packaged, the guards run | after a clone or a pull |
| **Rachana: test** | `clean verify`: the build with the unit tests, the guards and the compatibility regime | before a commit or a push |
| **Rachana: install release (tag only)** | `clean install -DskipTests`: the jars into the local Maven repository (`~/.m2`) for Drishti | **only on a checkout of a release tag**, see below |
| **Rachana: build JS bundles** | `clean package -Pjs -DskipTests -pl :rachana-js -am`: the TeaVM JavaScript bundles into `java/rachana-js/target/js/` | you changed the compiler or the runtime and want the JavaScript bundles |

The JavaScript bundles launcher is plain Maven. Copying the bundles to `js/packages/rachana/dist/` and the Node conformance check are
`tools/js/build_js.py` (Python) and are not part of the launcher.

**From a terminal**, the same commands: `./mvnw clean verify -DskipTests` (Windows `mvnw.cmd …`), `./mvnw clean verify`,
`./mvnw clean install -DskipTests`, `./mvnw clean package -Pjs -DskipTests -pl :rachana-js -am`.

The Java programs (Application configurations, run **Rachana: build all** first): **Rachana: run CLI (lib)** (`com.ash.drishtiplatform.rachana.cli.Main`, edit the
program arguments: `lib build|sign|pack|verify|lock|contracts|check-host`), **Rachana: run reference server** (`ReferenceServer` on
`http://localhost:8099/rdp/v1`) and the standalone server `com.ash.drishtiplatform.rachana.server.Main` on the example `examples/server-demo`:
**Rachana: run server (demo)** (`http://127.0.0.1:8090/`, sign in as `dev`, password `dev-only-pass`: **development only**, written in
`examples/server-demo/users.yaml`), **Rachana: check server (demo)** and **Rachana: run server hash-password** (type a password in the Run window,
press Enter). The server's page assets are copied into `target/classes` by the Maven build, and the runtime bundle must exist first:
run **Rachana: bundle JS runtime**, then **Rachana: build all**, then the server.

#### The JavaScript launchers (Maven, no bash)

Under the folder **IntelliJ-rachana-run** (and **-build**, **-test**) (the names say what they do: `Rachana: run Studio ...`, `Rachana: test JS (Node)`); each runs `exec:exec@<id>` of `js/pom.xml` (exec-maven-plugin; the pom builds nothing), so they work in IntelliJ
Community on Windows with no bash, no Shell Script plugin and no Node plugin. Node 20+ and Python 3 on the PATH, or add `-Dnode=<path to node>` /
`-Dpython=<path to python>` to the goals.

| Run configuration | id | What it runs |
|---|---|---|
| **Rachana: bundle JS runtime** | `runtime-bundle` | `tools/js/build_js.py`: the TeaVM bundles into `js/packages/rachana/dist/`, then the conformance check |
| **Rachana: test JS (Node)** | `node-tests` | `tools/js/node_tests.mjs`: every `js/packages/*/test/*.test.mjs` through `node --test` (no shell glob) |
| **Rachana: run Studio (static-sales)** | `studio` | Studio on `examples/static-sales`, `http://localhost:4500` |
| **Rachana: run Studio (server-demo)** | `studio-server-demo` | Studio on the server example's Sutra and tables, `http://localhost:4501` |
| **Rachana: run dev server (static-sales)** | `dev` | `rachana dev`, `http://localhost:4400` |

From a terminal: `java/mvnw -f js/pom.xml exec:exec@node-tests` (Windows `java\mvnw.cmd -f js\pom.xml exec:exec@node-tests`).

#### What each IDE runs

| Part | IntelliJ IDEA Community / Ultimate | PyCharm | VS Code |
|---|---|---|---|
| Java (`java/`) | `run-configs/` (Maven, Application) | no | tasks and launch in `drishti-rachana.code-workspace` |
| Python SDK (`python/`) | no (no Python plugin needed) | `run-configs/` (the `Rachana: test Python`, `lint`, `check` and `run live-orders` launchers); open the repository root | the same, as tasks and `debugpy` launches |
| JavaScript (`js/`) | `run-configs/`: the Maven launchers of `js/pom.xml` (`bundle JS runtime`, `test JS (Node)`, `run Studio`, `run dev server`); no bash | the same Maven launchers | tasks (Node tests, Studio, dev server) |

Open the repository root once, in IntelliJ IDEA (Java and the Maven launchers) or in PyCharm (the Python launchers), and link `java/pom.xml` in the Maven tool window; the launchers are the same files in both. Every launcher is in `run-configs/` at the repository root and is named `<Product>: <verb> <what>` (the same names as the tasks of the VS Code workspace); open the repository root as the project. The launchers are checked by `python/tests/test_launchers.py`.

#### PyCharm

Python only (the Python SDK, the checks and the two live-orders apps). Open the **repository root** as the project.

1. **Settings → Project → Python Interpreter**: add the Python 3.13 you chose (a system interpreter or one you made yourself; Rachana makes none). Install the extras you need into it from this checkout, for example `python3 -m pip install -e 'python[test,v8,flask]'` (add `fastapi` for the FastAPI app).
2. Mark `python/src` as a **Sources Root** (the launchers also set `PYTHONPATH` to it).
3. The launchers are in `run-configs/`, folder **PyCharm-rachana-<purpose>**: `Rachana: test Python` (pytest over `python/tests`), `Rachana: lint examples`, `Rachana: check examples`, `Rachana: check protocol (Python host)`, `Rachana: run live-orders (Flask)` and `Rachana: run live-orders (FastAPI)`.

#### VS Code

**File, Open Workspace from File**, choose `drishti-rachana.code-workspace` (a visible file at the repository root; no `.vscode` folder). Install the
recommended extensions (Extension Pack for Java, Python and Pylance, ESLint, YAML). The workspace sets the JDK 25 runtime (edit the path:
Windows `C:\jdk-25`), a `PYTHONPATH` to `python/src`, and has **Terminal, Run Task** entries mirroring the JetBrains launchers (Maven build, test, install
release, JS bundles; the JS runtime bundle; Node tests; pytest; lint and check examples; the protocol check; Studio; dev server; the two live-orders apps) and **Run and Debug** configurations
(the same names) for the Java programs (the server demo and its check, `hash-password`, the reference server, the library CLI), pytest, `rachana lint`, the example and protocol checks and the Flask and FastAPI apps.
The Node commands (Studio, dev server, Node tests) are tasks, not launch configurations.

#### Where the artifacts go

An install writes `~/.m2/repository/com/ash/drishtiplatform/rachana/...` (Windows `C:\Users\<user>\.m2\repository\com\ash\drishtiplatform\rachana\...`). The install order
is **Drishti Tools (tag) → Rachana (tag) → Lake (tag) → Drishti**: each one's tag is installed, never a branch, before the next one
builds (`rachana-server` uses Tools' `tools-csv`, version `drishti.tools.version` in `java/pom.xml`; no other module uses Tools).

#### Windows and company networks: `PKIX path building failed`

A company network that re-signs HTTPS with its own root certificate makes Maven stop on its first download with
`unable to find valid certification path`. Windows trusts that root; the JDK does not. The fix is one VM option, no file change and no
administrator rights:

```
-Djavax.net.ssl.trustStoreType=Windows-ROOT
```

1. **File → Settings → Build, Execution, Deployment → Build Tools → Maven → Runner → VM Options**: paste the option.
2. **Maven → Importing → VM options for importer**: paste it too (the import downloads as well).
3. **Apply**, then run **Rachana: build all** again.
4. A terminal: `setx MAVEN_OPTS "-Djavax.net.ssl.trustStoreType=Windows-ROOT"`, then open a new terminal.

Another way: add the company root certificate to the JDK with `keytool -importcert -cacerts` (needs write access to the JDK folder).

### Installing a release for Drishti

Drishti's parent POM pins the Rachana version it builds against, and that version must be in the local Maven repository (decision R-1 in
[docs/DECISIONS.md](DECISIONS.md)). Only a release is installed, and only from its tag:

```text
git checkout vX.Y.Z                              # the release tag, never a branch
cd java && ./mvnw clean install -DskipTests      # Windows: mvnw.cmd clean install -DskipTests
```

In IntelliJ, on that same tag's checkout: **Rachana: install release (tag only)**. Then build Drishti. A branch or a snapshot is never installed:
Drishti would then build against unreleased code. Run **Rachana: test** before the tag is made.

### Conformance over this code

```text
cd java && ./mvnw clean package -DskipTests
cd .. && python3 tools/conformance/rachana_conformance.py --jvm --profiles core --out results/jvm.jsonl
```

`--jvm` runs `com.ash.drishtiplatform.rachana.conformance.JvmRuntime` on the module path that the build writes to
`rachana-conformance/target/runtime-classpath.txt`. A host profile's extra format names are read from the file named by
`RACHANA_DRISHTI_FORMATS`. The same command with `--classpath-file` instead of `--jvm` runs the reference bridge over another implementation's jars (see Tools, below), so two implementations can be compared byte for byte.

## Tools

### Conformance driver

`tools/conformance/rachana_conformance.py` implements [the runner contract](../conformance/CONFORMANCE.md#the-runner-contract): it validates the case files against the schema, drives a runtime program over standard input (`--cmd`), compares as the case format says, writes `results/<runtime>.jsonl` and the summary, and exits by the runner contract's codes. `--record` rewrites the one-line `expect` of unverified cases from the reference. Install what it reads with the Python you choose: `python3 -m pip install -r tools/conformance/requirements.txt`. Options: `--cases`, `--runtime`, `--out`, `--summary`, `--profiles`, `--language`, `--only`, `--kinds`, `--jvm` (Rachana's own JVM runtime, after `./mvnw package`), `--host-nodes` (with `--jvm`: a host's own node type), `--node` and `--bundle` (the JavaScript build in Node), `--classpath-file` (the reference bridge).

| Script | What |
|---|---|
| `schema_cases.py` | the schema guard: every Sutra of the cases, examples and libraries that compiles validates against `spec/1/sutra.schema.json` (run by `SchemaCasesGuardTest` in `verify`) |
| `spec_files.py` | checks `spec/1/rachana.lang.json` and `spec/1/sutra.schema.json` against `rachana-tools` `LangFiles` at the newest level; exit 1 when stale, `--write` regenerates |
| `coverage.py` | the coverage gate: every Core entry of `rachana.lang.json` and every Core function of `functions.yaml` is in a case, or in `conformance/coverage-gaps.txt` (the work queue, which only shrinks) |
| `compare_viewmodel_schema.py` | `spec/1/viewmodel.schema.json` against the reference's `ViewModelSchema.build()` |
| `protocol_check.py` | the Data Protocol cases against a running host (`--reference` the JVM host, `--python` the Python host, `--live`) |
| `reach_report.py` | the package-reach report of the reference (prints to the output; nothing is stored in the repository) |

The Java programs need Java 25. The reference's recorded results come from Java 21: `fisher_inv` differs from them in its last digit on Java 25.

### Reference bridge

`tools/reference-bridge/RefBridge.java` is a runtime program in the sense of the runner contract (cases on standard input, actual documents on standard output) written against another implementation of the same language: it lets the driver compare that implementation with Rachana's, case by case. It implements `expr`, `expr-error`, `format`, `problem` and `edit`; `RefBridgeSutra.java` answers `sutra` cases and `SchemaDump.java` writes that implementation's ViewModel schema. It is run with `python3 tools/conformance/rachana_conformance.py --classpath-file CP.txt`, `CP.txt` holding the class path of the other implementation's jars; run `java` 25.

### YAML differential

`tools/yaml-diff/yaml_diff.py` compares Core's own YAML reader (`com.ash.drishtiplatform.rachana.parse.YamlReader`) and its `Json` reader and writer with another implementation's, node for node: every value with its type and position, every issue, and for text that is not YAML the error text and its line and column. Inputs are every YAML file of a checkout you name and of this repository, the multi-line texts of the case files, edge inputs and deterministic mutations of each file.

```text
(cd java && ./mvnw -o -q -pl rachana-core -am clean compile)
python3 tools/yaml-diff/yaml_diff.py --drishti <checkout> --mutations 20      # add --record to rewrite the vectors
```

The one difference Core adds on purpose is an issue for a YAML anchor or alias. `--record` writes `java/rachana-core/src/test/resources/yaml/reference-vectors.jsonl`, which `YamlReaderTest` checks on every build without the other implementation.
