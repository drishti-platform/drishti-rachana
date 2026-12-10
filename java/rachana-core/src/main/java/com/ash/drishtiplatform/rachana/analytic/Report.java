/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.parse.PNode;

/** Where the readers of the analytic profile report a problem: a code, words, and the node it is at. */
@FunctionalInterface
public interface Report {

    /** Reports a problem at a node. */
    void problem(String code, String message, PNode at);
}
