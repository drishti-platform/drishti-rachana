/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.HostKind;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** SPEC 2.14.6: a host kind's panel carries the profile's panel keys (wells, filters, format, at) and its wells are the host's to check. */
class HostPanelAnalyticKeysTest {

    private static final HostKind PY = HostKind.of(Map.of("kind", "bi.python", "label", "Python", "alt", "A Python visual"));

    private static final String SUTRA = """
            rachana: 1.6
            sutra: host-wells
            version: 1
            model: sales@2
            pages:
              - id: one
                layout: { grid: placed }
                panels:
                  - id: run
                    kind: bi.python
                    title: Run
                    at: { x: 0, y: 0, w: 12, h: 6 }
                    wells: { columns: [sales.region], values: [Revenue] }
                    filters: [{ field: sales.year, op: eq, values: [2026] }]
                    format: { run: server }
            """;

    private static List<String> problems(Rachana r, String yaml) {
        try {
            r.parser().parse(yaml, "x.sutra.yaml", "test");
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(SutraProblem::code).toList();
        }
    }

    @Test
    void aHostPanelTakesTheProfilesKeysWhenTheProfileIsLoaded() {
        Rachana with = Rachana.at("1.6", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile(), Profile.named("bi").hostKind(PY).build());
        assertThat(problems(with, SUTRA)).isEmpty();
    }

    @Test
    void aWellNameThatIsNoWellIsStillRefused() {
        Rachana with = Rachana.at("1.6", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile(), Profile.named("bi").hostKind(PY).build());
        assertThat(problems(with, SUTRA.replace("columns: [sales.region]", "nothing: [sales.region]"))).contains("RCH-2303");
    }

    @Test
    void withoutTheProfileAHostPanelStillRefusesTheKeys() {
        Rachana without = Rachana.at("1.4", RachanaOptions.DEFAULTS, Profile.core(), Profile.named("bi").hostKind(PY).build());
        assertThat(problems(without, "rachana: 1.4\nsutra: host-plain\nversion: 1\npanels:\n  - id: run\n    kind: bi.python\n    wells: { columns: [a.b] }\n")).contains("RCH-2011");
    }
}
