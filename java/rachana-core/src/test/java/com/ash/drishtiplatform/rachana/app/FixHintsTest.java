/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import org.junit.jupiter.api.Test;

/** R1-3 (S15 ruling): the two errors models make most often name the right form: a grid for keyed rows, value() for a number. */
class FixHintsTest {

    @Test
    void numberSaysValue() {
        assertThatThrownBy(() -> Rachana.core().compiler().compile("number('3') > 1")).hasMessageContaining("unknown function 'number'")
                .hasMessageContaining("value(x)");
    }

    @Test
    void rowKeyOnATableSaysGrid() {
        String yaml = """
                rachana: 1.2
                sutra: keyed
                version: 1
                title: { id: "'keyed'" }
                data:
                  rows: { rows: [ { id: A, v: 1 } ] }
                panels:
                  - { id: t, kind: table, rows: "$.rows", rowKey: id, columns: [ { label: Id, bind: "@.id" } ] }
                """;
        Throwable t = org.assertj.core.api.Assertions.catchThrowable(() -> Rachana.core().parser().parse(yaml, "keyed.sutra.yaml", null));
        assertThat(t).isInstanceOf(SutraException.class);
        assertThat(((SutraException) t).problems()).anySatisfy(p -> {
            assertThat(p.code()).isEqualTo("RCH-2023");
            assertThat(p.message()).contains("use kind: grid with rowKey");
        });
    }
}
