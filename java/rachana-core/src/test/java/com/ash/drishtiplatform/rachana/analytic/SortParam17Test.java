/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.model.HostKind;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Language 1.7: a sort's {@code by} may be {@code { param: <control id> }}, the well's own form (one resolver); a host kind's wells take it too. */
class SortParam17Test {

    private static final HostKind ENTITY = HostKind.of(Map.of("kind", "bi.entity", "label", "Entity", "alt", "An entity view"));
    private static final Rachana R = Rachana.at("1.7", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile(), Profile.named("bi").hostKind(ENTITY).build());

    private static String sutra(String level, String control, String sort, String panelKind) {
        return "rachana: " + level + "\nsutra: srt\nversion: 1\nmodel: sales\ncontrols:\n"
                + "  - { id: m, kind: dropdown, label: Measure, field: sales.region" + control + " }\n"
                + "pages:\n  - id: p\n    panels:\n      - { id: c, kind: " + panelKind + ", wells: { axis: [sales.region], values: [Revenue] }, sort: " + sort + " }\n";
    }

    private static List<String> paramSlots(Sutra s) {
        return ((List<?>) Lowering.queries(s).get(0).get("slots")).stream().map(x -> (Map<?, ?>) x).filter(x -> "field-parameter".equals(x.get("kind")))
                .map(x -> String.valueOf(x.get("slot"))).toList();
    }

    private static Sutra parse(String yaml) {
        return R.parser().parse(yaml, "t.sutra.yaml", null);
    }

    private static List<String> codes(String yaml) {
        try {
            parse(yaml);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mq(Sutra s) {
        return (Map<String, Object>) Lowering.queries(s).get(0).get("mq");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> sort(Sutra s) {
        return (List<Object>) mq(s).get("sort");
    }

    @Test
    void theQuerySortCarriesTheParamAndThePanelGainsTheFieldParameterSlot() {
        Sutra s = parse(sutra("1.7", ", field-parameter: measure", "{ by: { param: m }, desc: true }", "chart"));
        assertThat(sort(s)).containsExactly(Map.of("by", Map.of("param", "m"), "desc", true));
        assertThat(paramSlots(s)).containsExactly("@param.m");
    }

    @Test
    void theListFormTakesAPlainSortToo() {
        Sutra s = parse(sutra("1.7", ", field-parameter: measure", "[{ by: { param: m }, desc: true }, sales.region]", "chart"));
        assertThat(sort(s)).hasSize(2);
        assertThat(((Map<?, ?>) sort(s).get(1)).get("by")).isEqualTo("sales.region");
    }

    @Test
    void aWellAndASortNamingTheSameParameterShareOneSlot() {
        String y = "rachana: 1.7\nsutra: srt\nversion: 1\nmodel: sales\ncontrols:\n  - { id: m, kind: dropdown, label: M, field: sales.region, field-parameter: measure }\n"
                + "pages:\n  - id: p\n    panels:\n      - { id: c, kind: chart, wells: { axis: [sales.region], values: [{ param: m }] }, sort: { by: { param: m } } }\n";
        assertThat(paramSlots(parse(y))).hasSize(1);
    }

    @Test
    void aControlThatIsNoFieldParameterIsRch2308AndAnUnknownOneRch2304() {
        assertThat(codes(sutra("1.7", "", "{ by: { param: m } }", "chart"))).anyMatch(c -> c.startsWith("RCH-2308"));
        assertThat(codes(sutra("1.7", ", field-parameter: measure", "{ by: { param: nope } }", "chart"))).anyMatch(c -> c.startsWith("RCH-2304"));
    }

    @Test
    void belowLevel17ItIsRch2008() {
        assertThat(codes(sutra("1.6", ", field-parameter: measure", "{ by: { param: m } }", "chart"))).anyMatch(c -> c.startsWith("RCH-2008"));
    }

    @Test
    void aBareStringStaysAFieldNameAndA16PlanIsAsBefore() {
        Sutra s = parse(sutra("1.6", ", field-parameter: measure", "{ by: sales.region, desc: true }", "chart"));
        assertThat(sort(s)).containsExactly(Map.of("by", "sales.region", "desc", true));
        assertThat(paramSlots(s)).isEmpty();
    }

    @Test
    void aHostKindsWellsTakeAParamToo() {
        String y = "rachana: 1.7\nsutra: srt\nversion: 1\nmodel: sales\ncontrols:\n  - { id: m, kind: dropdown, label: M, field: sales.region, field-parameter: measure }\n"
                + "pages:\n  - id: p\n    panels:\n      - { id: h, kind: bi.entity, wells: { values: [{ param: m }] }, sort: { by: { param: m }, desc: true } }\n";
        assertThat(codes(y)).isEmpty();
    }
}
