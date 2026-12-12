/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
/** rachana-brief: Design Brief 2, Binding Plan 1, Offer 2, the strict passage reader (C4). JVM only; no model, no HTTP. */
module com.ash.drishtiplatform.rachana.brief {
    requires transitive com.ash.drishtiplatform.rachana.core;
    exports com.ash.drishtiplatform.rachana.brief;
    exports com.ash.drishtiplatform.rachana.brief.answer;
    exports com.ash.drishtiplatform.rachana.brief.bind;
    exports com.ash.drishtiplatform.rachana.brief.compose;
    exports com.ash.drishtiplatform.rachana.brief.offer;
    exports com.ash.drishtiplatform.rachana.brief.plan;
    exports com.ash.drishtiplatform.rachana.brief.read;
}
