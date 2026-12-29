/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

/** A script that cannot be read: what and where (1-based line and column, in UTF-16 units). */
final class JsSyntaxError extends RuntimeException {
    private static final long serialVersionUID = 1L;

    final int line;
    final int column;

    JsSyntaxError(String message, int line, int column) {
        super(message, null, false, false);
        this.line = line;
        this.column = column;
    }
}
