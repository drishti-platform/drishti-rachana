<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# drishti-rachana

The browser and Node runtime: the compiler built from the Java reference (TeaVM, no hand-written logic), the facade, <rachana-view>, the tables of a view over Drishti Elements' `rdpSource` (the one Data Protocol client: HTTP or the in-process bridge)

**Experimental:** the facade (`init`, `evaluate`, `check`, `checked`, `grammar`, `view`, `screen`…), `<rachana-view>`'s attributes and events, `RdpTables` and `StaticHost` may change in a minor release; the frozen contract is the JSON they answer (the ViewModel schemas, the Data Protocol). How to use it: [docs/IN_YOUR_APP.md](../../../docs/IN_YOUR_APP.md#javascript-the-facade-and-rachana-view); the design: [docs/DESIGN.md](../../../docs/DESIGN.md#compiler-and-runtimes-design).
