/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
/**
 * rachana-core: the Rachana compiler (Sutra grammar, Rachana-EL, formats, checker, editing operations).
 *
 * <p>Every package is exported as it was in the host it moved from; the public surface is cut down at the API review before
 * {@code v1.0.0}.
 */
module com.ash.drishtiplatform.rachana.core {
    requires transitive com.ash.drishtiplatform.rachana.api;

    exports com.ash.drishtiplatform.rachana;
    exports com.ash.drishtiplatform.rachana.analytic;
    exports com.ash.drishtiplatform.rachana.app;
    exports com.ash.drishtiplatform.rachana.agg;
    exports com.ash.drishtiplatform.rachana.bind;
    exports com.ash.drishtiplatform.rachana.code;
    exports com.ash.drishtiplatform.rachana.control;
    exports com.ash.drishtiplatform.rachana.design.ops;
    exports com.ash.drishtiplatform.rachana.el;
    exports com.ash.drishtiplatform.rachana.el.check;
    exports com.ash.drishtiplatform.rachana.format;
    exports com.ash.drishtiplatform.rachana.lib;
    exports com.ash.drishtiplatform.rachana.model;
    exports com.ash.drishtiplatform.rachana.parse;
    exports com.ash.drishtiplatform.rachana.profile;
    exports com.ash.drishtiplatform.rachana.stream;
    exports com.ash.drishtiplatform.rachana.table;
    exports com.ash.drishtiplatform.rachana.view;
    exports com.ash.drishtiplatform.rachana.wire;

}
