<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Containment worker cases (test data)

A copy of the worker cases of the Drishti Elements containment suite (`tests/containment/cases/worker/`), read by
`CheckCodeTest`. They are hostile bundles written for the browser harness: each carries the harness's own lines (a witness
sent with `postMessage`, `__PORT__` placeholders), which `check_code` refuses by themselves. The test checks each case twice:
as written (always refused), and with the harness lines replaced by inert ones (refused for the attack's own reason, or passed
where the attack is one only the running frame can stop: a flood, a busy loop, an untrusted click). Copy them again when the
suite changes; do not edit them here.
