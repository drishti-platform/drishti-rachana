#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see LICENSE.
"""Release: tag, build, and write the pinned-repository layout Drishti copies.

    python3 tools/release/release.py 0.9.0 [--dry-run]

Steps:
 1. refuse a dirty tree, a non-main branch, an existing tag v<version> (a version is immutable), or a protocol addition still pending
    for a reference host (tools/conformance/protocol_pending.yaml: every list empty);
 2. set the reactor version to <version> (versions-maven-plugin), run `java/mvnw -B clean verify`;
 3. write dist/rachana-<version>-pinned.zip with
      maven/com/ash/drishtiplatform/rachana/<artifact>/<version>/<artifact>-<version>.jar, .pom, and a .sha1 for each
      (artifacts: rachana-api, rachana-core, rachana-tools, rachana-data, rachana-conformance-cases)
      drishti-rachana.json: version, SHA-384 of each jar, the Elements version and the hashes of formats.yaml and
      world-regions.yaml Rachana was built with (read from the pinned tree js/vendor/drishti-elements/<version>/data)
    Drishti unpacks maven/ into packaging/pinned/maven and the manifest into packaging/pinned/ (decision N2);
 3b. build the JavaScript bundles (tools/js/build_js.py) and record their SHA-256 in drishti-rachana.json ("bundles") and
    print them for the release notes (decision P1-3: every release records both hashes); the bundles travel in the zip under js/;
 3c. write the two packages for JavaScript applications (spa_packages.py) into dist/, to attach to the GitHub release;
 4. create the tag v<version> locally (pushing and the GitHub release stay a manual step).
"""
import hashlib, json, re, subprocess, sys, zipfile
from pathlib import Path

import spa_packages

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "java"
ARTIFACTS = ["rachana-api", "rachana-core", "rachana-tools", "rachana-data", "rachana-conformance-cases"]
GROUP_PATH = "com/ash/drishtiplatform/rachana"


def run(*cmd, cwd=ROOT):
    print("+", " ".join(cmd))
    subprocess.run(cmd, cwd=cwd, check=True)


def out(*cmd):
    return subprocess.run(cmd, cwd=ROOT, check=True, capture_output=True, text=True).stdout.strip()


def digest(path, algo):
    h = hashlib.new(algo)
    h.update(path.read_bytes())
    return h.hexdigest()


def main(argv):
    if len(argv) < 2:
        sys.exit(__doc__)
    version, dry = argv[1], "--dry-run" in argv
    if out("git", "status", "--porcelain"):
        sys.exit("refusing: the working tree is not clean")
    if out("git", "rev-parse", "--abbrev-ref", "HEAD") != "main" and not dry:
        sys.exit("refusing: not on main")
    if out("git", "tag", "-l", f"v{version}"):
        sys.exit(f"refusing: tag v{version} exists; a released version is never rebuilt")
    import yaml
    pending = {h: l for h, l in ((yaml.safe_load((ROOT / "tools/conformance/protocol_pending.yaml").read_text()) or {}).get("hosts") or {}).items() if l}
    if pending:
        sys.exit(f"refusing: protocol additions still pending (tools/conformance/protocol_pending.yaml): {pending}")
    mvnw = str(JAVA / "mvnw")
    previous = re.search(r"<artifactId>rachana-parent</artifactId>\s*<version>([^<]+)</version>", (JAVA / "pom.xml").read_text()).group(1)
    elements = re.search(r"<drishti.elements.version>([^<]+)</drishti.elements.version>", (JAVA / "pom.xml").read_text()).group(1)
    if "-dev" in elements:
        sys.exit(f"refusing: a release pins a TAGGED Drishti Elements, this pins the dev pack {elements}: re-vendor the released Elements first")
    data = ROOT / "js" / "vendor" / "drishti-elements" / elements / "data"
    run(mvnw, "-B", "-Pjs", "versions:set", f"-DnewVersion={version}", "-DgenerateBackupPoms=false", "-DupdateBuildOutputTimestampPolicy=never", cwd=JAVA)
    try:
        run(mvnw, "-B", "-Drachana.release=true", "clean", "verify", cwd=JAVA)
        dist = ROOT / "dist"
        dist.mkdir(exist_ok=True)
        bundles = dist / "bundles.json"
        run(sys.executable, str(ROOT / "tools" / "js" / "build_js.py"), "--json", str(bundles))
        for package in spa_packages.build(version, dist):
            print(f"attach to the release: {package}")
        manifest = {"version": version, "jars": {}, "bundles": {k: v["sha256"] for k, v in json.loads(bundles.read_text()).items()}, "elements": {"version": elements, "formats.yaml": digest(data / "formats.yaml", "sha384"),
                                                          "world-regions.yaml": digest(data / "world-regions.yaml", "sha384")}}
        with zipfile.ZipFile(dist / f"rachana-{version}-pinned.zip", "w", zipfile.ZIP_DEFLATED) as z:
            for a in ARTIFACTS:
                base = f"{a}-{version}"
                for ext in ("jar", "pom"):
                    src = JAVA / a / "target" / f"{base}.jar" if ext == "jar" else JAVA / a / "pom.xml"
                    arc = f"maven/{GROUP_PATH}/{a}/{version}/{base}.{ext}"
                    z.write(src, arc)
                    z.writestr(arc + ".sha1", digest(src, "sha1") + "\n")
                    if ext == "jar":
                        manifest["jars"][f"{base}.jar"] = digest(src, "sha384")
            parent = JAVA / "pom.xml"  # the module poms name it as their parent, so it travels too
            arc = f"maven/{GROUP_PATH}/rachana-parent/{version}/rachana-parent-{version}.pom"
            z.write(parent, arc)
            z.writestr(arc + ".sha1", digest(parent, "sha1") + "\n")
            for b in manifest["bundles"]:
                z.write(ROOT / "js" / "packages" / "rachana" / "dist" / b, f"js/{b}")
            z.writestr("drishti-rachana.json", json.dumps(manifest, indent=2, sort_keys=True) + "\n")
        for b, h in manifest["bundles"].items():
            print(f"release notes: {b} sha256 {h}")
        if not dry:
            run("git", "tag", f"v{version}")
    finally:
        run(mvnw, "-B", "-Pjs", "versions:set", f"-DnewVersion={previous}", "-DgenerateBackupPoms=false", "-DupdateBuildOutputTimestampPolicy=never", cwd=JAVA)


if __name__ == "__main__":
    main(sys.argv)
