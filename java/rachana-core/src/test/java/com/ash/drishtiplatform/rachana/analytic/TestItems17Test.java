/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Language 1.7 (SPEC 2.15.11): the items of {@code tests} take the report's own words, {@code visual} written {@code panel}; 1.6 reads any mapping. */
class TestItems17Test {

    private static final Rachana R = Rachana.at("1.7", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile());

    private static String sutra(String level, String tests) {
        return "rachana: " + level + "\nsutra: tested\nversion: 1\nmodel: sales\ntests:\n" + tests
                + "pages:\n  - id: p\n    panels:\n      - { id: rev, kind: chart, wells: { axis: [sales.region], values: [Revenue] } }\n";
    }

    private static List<String> codes(String yaml) {
        try {
            R.parser().parse(yaml, "t.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    @Test
    void everyWordIsTakenAndTheItemsReachTheSutraAsWritten() {
        Sutra s = R.parser().parse(sutra("1.7", "  - { name: total, panel: rev, row: { sales.region: West }, column: Revenue, expect: [1, 2], tolerance: '1%', role: reader }\n"
                + "  - { measure: Revenue, by: [sales.region], filters: [ { field: sales.region, op: in, values: [West] } ], date: '2026-01-15', expect: { min: 1 } }\n"), "t.sutra.yaml", null);
        List<?> tests = (List<?>) s.extension("tests");
        assertThat(tests).hasSize(2);
        assertThat(new java.util.ArrayList<Object>(((Map<?, ?>) tests.get(0)).keySet())).containsExactly("name", "panel", "row", "column", "expect", "tolerance", "role");
    }

    @Test
    void anUnknownKeyIsRch2029AndTheOldVisualWordSaysWhy() {
        assertThat(codes(sutra("1.7", "  - { visual: rev, expect: 5 }\n"))).singleElement().asString().startsWith("RCH-2029").contains("written panel");
        assertThat(codes(sutra("1.7", "  - { panel: rev, expect: 5, colour: red }\n"))).singleElement().asString().startsWith("RCH-2029");
    }

    @Test
    void aTestAsksAPanelOrAMeasureAndNeedsAnExpectation() {
        assertThat(codes(sutra("1.7", "  - { expect: 5 }\n"))).singleElement().asString().startsWith("RCH-2022");
        assertThat(codes(sutra("1.7", "  - { panel: rev, measure: Revenue, expect: 5 }\n"))).singleElement().asString().startsWith("RCH-2023");
        assertThat(codes(sutra("1.7", "  - { panel: rev }\n"))).singleElement().asString().startsWith("RCH-2022");
    }

    @Test
    void valuesOfTheWrongShapeAreRch2029() {
        for (String bad : List.of("expect: high", "expect: [1]", "expect: { min: 5, max: 1 }", "expect: 5, tolerance: -1", "expect: 5, tolerance: lots", "expect: 5, date: soon",
                "expect: 5, row: [a]", "expect: 5, by: []", "expect: 5, filters: [ { field: a.b, op: top, values: [1] } ]", "expect: 5, name: ''")) {
            assertThat(codes(sutra("1.7", "  - { panel: rev, " + bad + " }\n"))).as(bad).isNotEmpty().allMatch(c -> c.startsWith("RCH-2029"));
        }
    }

    @Test
    void aPanelTheSutraLacksIsRch2304() {
        assertThat(codes(sutra("1.7", "  - { panel: ghost, expect: 5 }\n"))).singleElement().asString().startsWith("RCH-2304").contains("ghost");
    }

    @Test
    void level16KeepsAnyMapping() {
        Rachana r16 = Rachana.at("1.6", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile());
        Sutra s = r16.parser().parse(sutra("1.6", "  - { visual: rev, whatever: [1, 2] }\n"), "t.sutra.yaml", null);
        assertThat((List<?>) s.extension("tests")).hasSize(1);
    }
}
