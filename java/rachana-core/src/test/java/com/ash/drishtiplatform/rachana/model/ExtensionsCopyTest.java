/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A Sutra copied with its own {@code extensions()} keeps the compiled keys, even when the profiles list none. */
class ExtensionsCopyTest {

    private static Sutra sutra(Map<String, Object> ext) {
        return new Sutra("s", 1, null, null, new Title(null, "x", null), List.of(), List.of(), Map.of(), null, null, List.of(), null, null, ext);
    }

    @Test
    void aMapThatHoldsOnlyCompiledKeysSurvivesBeingPassedOn() {
        Sutra a = sutra(Map.of(Sutra.LEVEL, "1.4"));
        assertThat(a.level()).isEqualTo("1.4");
        Sutra b = sutra(a.extensions());
        assertThat(b.level()).isEqualTo("1.4");
    }
}
