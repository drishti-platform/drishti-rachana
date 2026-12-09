/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

/**
 * Notes, while one view is built on the calling thread, that a panel wrote a mask with its reason ({@code Cell.masked}, a dataset value's
 * {@code reason}), so that the view is stamped contract 1.3 without a second walk over its panels. Outside a build the notes are dropped.
 */
final class MaskUse {

    private static final ThreadLocal<boolean[]> NOTED = new ThreadLocal<>();

    private MaskUse() {}

    /** Starts noting; the previous scope (a build inside a build) is returned to {@link #end}. */
    static boolean[] begin() {
        boolean[] before = NOTED.get();
        NOTED.set(new boolean[1]);
        return before;
    }

    /** Whether a mask with a reason was written since {@link #begin}; the previous scope is restored. */
    static boolean end(boolean[] before) {
        boolean[] mine = NOTED.get();
        if (before == null) {
            NOTED.remove();
        } else {
            NOTED.set(before);
        }
        return mine != null && mine[0];
    }

    /** A mask with its reason was written. */
    static void note() {
        boolean[] n = NOTED.get();
        if (n != null) {
            n[0] = true;
        }
    }
}
