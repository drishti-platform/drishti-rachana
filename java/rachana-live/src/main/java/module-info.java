/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
/** rachana-live: live tables (docs/DESIGN.md), the Data Protocol provider that keeps tables current. JVM only. */
module com.ash.drishtiplatform.rachana.live {
    requires transitive com.ash.drishtiplatform.rachana.data;
    exports com.ash.drishtiplatform.rachana.live;
    exports com.ash.drishtiplatform.rachana.live.spi;
}
