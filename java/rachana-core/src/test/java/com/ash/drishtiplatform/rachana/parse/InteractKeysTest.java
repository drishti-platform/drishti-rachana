/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.analytic.AnalyticProfile;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Linked brushing and the page clock (language level 1.7, SPEC 2.15): what the cases of the conformance suite do not reach. */
class InteractKeysTest {

    private static final Rachana CORE = Rachana.core().language("1.7");
    private static final Rachana ANALYTIC = Rachana.with(RachanaOptions.DEFAULTS, AnalyticProfile.profile()).language("1.7");

    private static Sutra parse(Rachana r, String yaml) {
        return r.parser().parse(yaml, "t.sutra.yaml", null);
    }

    private static List<String> codes(Rachana r, String yaml) {
        try {
            parse(r, yaml);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    private static Panel panel(Sutra s, String id) {
        return s.panels().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void byNamingAFieldTheEntryLacksIsRefusedWhenTheEntryDeclaresOrWritesItsRows() {
        String declared = "rachana: 1.7\nsutra: desk-board\nversion: 1\ndata:\n  t: { table: trades, fields: { id: string, desk: string } }\ninteract: filter\npanels:\n"
                + "  - { id: g, kind: grid, rows: $.t, interact: { brush: pick, by: [region] } }\n";
        assertThat(codes(CORE, declared)).singleElement().asString().startsWith("RCH-2029").contains("'region'").contains("they have id, desk");
        assertThat(codes(CORE, declared.replace("by: [region]", "by: [desk]"))).isEmpty();
        String written = "rachana: 1.7\nsutra: desk-board\nversion: 1\ndata:\n  t: { rows: [ { id: T-1, desk: Rates } ] }\ninteract: filter\npanels:\n"
                + "  - { id: g, kind: grid, rows: $.t, interact: { brush: pick, by: [region] } }\n";
        assertThat(codes(CORE, written)).singleElement().asString().startsWith("RCH-2029");
    }

    @Test
    void thePanelsColumnsAreNeverTheRowsOfTheEntry() {
        String sutra = "rachana: 1.7\nsutra: desk-board\nversion: 1\ninteract: filter\npanels:\n  - { id: g, kind: grid, rows: $.items, columns: [ { label: Id, bind: \"@.id\" } ], interact: { brush: pick, by: [desk] } }\n";
        assertThat(codes(CORE, sutra)).isEmpty();
    }

    @Test
    void byOfAHostTableIsNotCheckedHere() {
        String sutra = "rachana: 1.7\nsutra: desk-board\nversion: 1\ndata:\n  t: { table: trades }\ninteract: filter\npanels:\n  - { id: g, kind: grid, rows: $.t, interact: { brush: pick, by: [anything] } }\n";
        assertThat(codes(CORE, sutra)).isEmpty();
    }

    @Test
    void theResolvedMappingIsKeptWithThePanel() {
        Sutra s = parse(CORE, "rachana: 1.7\nsutra: desk-board\nversion: 1\ninteract: highlight\npanels:\n  - { id: a, kind: grid, rows: $.items }\n"
                + "  - { id: b, kind: grid, rows: $.items, interact: { brush: x, by: d, group: risk } }\n  - { id: c, kind: grid, rows: $.items, interact: none }\n");
        assertThat(panel(s, "a").options().get("interact")).isEqualTo(Map.of("as", "highlight"));
        assertThat(panel(s, "b").options().get("interact")).isEqualTo(Map.of("as", "highlight", "brush", "x", "by", List.of("d"), "group", "risk"));
        assertThat(panel(s, "c").options().get("interact")).isEqualTo(Map.of("as", "none"));
    }

    @Test
    void aSutraWithoutTheKeysIsUntouched() {
        Sutra s = parse(CORE, "rachana: 1.7\nsutra: desk-board\nversion: 1\npanels:\n  - { id: a, kind: grid, rows: $.items }\n");
        assertThat(panel(s, "a").options()).doesNotContainKey("interact").doesNotContainKey("$asof");
    }

    @Test
    void panelsThatHoldOrDescribeOthersDoNotJoinByDefault() {
        Sutra s = parse(CORE, "rachana: 1.7\nsutra: desk-board\nversion: 1\ninteract: filter\npanels:\n  - { id: p, kind: prose, text: hello }\n  - { id: a, kind: grid, rows: $.items }\n");
        assertThat(panel(s, "p").options()).doesNotContainKey("interact");
        assertThat(panel(s, "a").options()).containsKey("interact");
    }

    @Test
    void anAnalyticPageSaysItsOwnWordAndTheLevelIsChecked() {
        String pages = "rachana: 1.7\nsutra: board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1 } ] }\ninteract: highlight\npages:\n"
                + "  - id: overview\n    interact: filter\n    panels:\n      - { id: a, kind: grid, rows: $.trades }\n"
                + "  - id: detail\n    panels:\n      - { id: b, kind: grid, rows: $.trades }\n";
        Sutra s = parse(ANALYTIC, pages);
        assertThat(panel(s, "a").options().get("interact")).isEqualTo(Map.of("as", "filter"));
        assertThat(panel(s, "b").options().get("interact")).isEqualTo(Map.of("as", "highlight"));
        assertThat(codes(ANALYTIC, pages.replace("rachana: 1.7", "rachana: 1.6").replace("interact: highlight\n", "")))
                .singleElement().asString().startsWith("RCH-2008").contains("on a page");
        assertThat(codes(ANALYTIC, pages.replace("interact: filter", "interact: link"))).singleElement().asString().startsWith("RCH-2301");
    }
}
