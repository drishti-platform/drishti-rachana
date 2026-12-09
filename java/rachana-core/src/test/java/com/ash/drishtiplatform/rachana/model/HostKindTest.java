/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.profile.Grammar;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A module's kind manifest (SPEC 2.11.14): read when the profile is built, refused when it cannot stand; brought into the grammar. */
class HostKindTest {

    private static Map<String, Object> manifest(String kind) {
        return Map.of("kind", kind, "label", "BI report", "alt", "A report",
                "options", Map.of("report", Map.of("type", "text", "required", true)), "events", List.of("page-change"));
    }

    @Test
    void aManifestIsReadAndBroughtByItsProfile() {
        HostKind k = HostKind.of(manifest("bi.report"));
        assertThat(k.options().get("report").required()).isTrue();
        Grammar g = Grammar.of(List.of(Profile.named("bi").hostKind(k).build()));
        assertThat(g.hostKind("bi.report")).isSameAs(k);
        assertThat(g.atLevel("1.4").hostKind("bi.report")).isSameAs(k);
        assertThat(g.known(PanelKind.HOST)).isFalse();                      // never written as "host"
    }

    @Test
    void aManifestThatCannotStandIsRefused() {
        assertThatThrownBy(() -> HostKind.of(manifest("report"))).hasMessageContaining("<module>.<name>");
        assertThatThrownBy(() -> HostKind.of(Map.of("kind", "bi.report", "label", "R", "alt", "A", "options", Map.of("span", Map.of("type", "text")))))
                .hasMessageContaining("no panel key has");
        assertThatThrownBy(() -> HostKind.of(Map.of("kind", "bi.report", "label", "R", "alt", "A", "options", Map.of("mode", Map.of("type", "integer",
                "values", List.of("a")))))).hasMessageContaining("closed list of a text option");
        assertThatThrownBy(() -> HostKind.of(Map.of("kind", "bi.report", "label", "R"))).hasMessageContaining("needs alt");
        assertThatThrownBy(() -> HostKind.of(Map.of("kind", "bi.report", "label", "R", "alt", "A", "events", List.of("row-click"))))
                .hasMessageContaining("event 'row-click'");
    }

    @Test
    void twoProfilesMayNotBringTheSameKind() {
        HostKind k = HostKind.of(manifest("bi.report"));
        assertThatThrownBy(() -> Grammar.of(List.of(Profile.named("a").hostKind(k).build(), Profile.named("b").hostKind(k).build())))
                .hasMessageContaining("brought twice");
    }
}
