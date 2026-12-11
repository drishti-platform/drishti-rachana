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
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The fold at language level 1.7 (G4 verdict): the order by kind, a control of one page, and a host kind's panel in a linked page. */
class FoldLevel17Test {

    private static final HostKind ENTITY = HostKind.of(Map.of("kind", "bi.entity", "label", "Entity", "alt", "An entity view"));
    private static final Rachana R = Rachana.at("1.7", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile(), Profile.named("bi").hostKind(ENTITY).build());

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

    private static Map<String, Object> query(Sutra s, String panel) {
        return Lowering.queries(s).stream().filter(q -> panel.equals(q.get("panel"))).findFirst().orElseThrow();
    }

    private static List<String> slots(Sutra s, String panel, String kind) {
        return ((List<?>) query(s, panel).get("slots")).stream().map(x -> (Map<?, ?>) x).filter(x -> kind.equals(x.get("kind"))).map(x -> String.valueOf(x.get("slot"))).toList();
    }

    // ---- order by kind ----------------------------------------------------------------------------------------------

    private static String panels(String level) {
        return "rachana: " + level + "\nsutra: order\nversion: 1\nmodel: sales\npages:\n  - id: p\n    panels:\n"
                + "      - { id: bar, kind: chart, type: bar, wells: { axis: [sales.region], values: [Revenue] } }\n"
                + "      - { id: box, kind: chart, type: box, wells: { axis: [sales.region], values: [Revenue] } }\n"
                + "      - { id: heat, kind: chart, type: heatmap, wells: { axis: [sales.region], values: [Revenue] } }\n"
                + "      - { id: hist, kind: chart, type: histogram, wells: { values: [Revenue] } }\n"
                + "      - { id: tab, kind: table, wells: { columns: [sales.region, Revenue] } }\n"
                + "      - { id: piv, kind: pivot, wells: { rows: [sales.region], values: [Revenue] } }\n"
                + "      - { id: geo, kind: map, wells: { location: [sales.region], values: [Revenue] } }\n"
                + "      - { id: met, kind: metric, wells: { values: [Revenue] } }\n";
    }

    @Test
    void theQueryWritesTheOrderOfItsKindAtLevel17() {
        Sutra s = parse(panels("1.7"));
        assertThat(query(s, "bar")).containsEntry("order", "rank");
        assertThat(query(s, "met")).containsEntry("order", "rank");
        for (String none : List.of("box", "heat", "hist", "tab", "piv", "geo")) {
            assertThat(query(s, none)).as(none).containsEntry("order", "none");
        }
    }

    @Test
    void aSutraBelow17HasNoOrderWord() {
        Sutra s = parse(panels("1.6"));
        Lowering.queries(s).forEach(q -> assertThat(q).doesNotContainKey("order"));
    }

    // ---- a control of one page --------------------------------------------------------------------------------------

    private static String controls(String level, String aControl, String bControl) {
        return "rachana: " + level + "\nsutra: ctl\nversion: 1\nmodel: sales\ncontrols:\n"
                + "  - { id: " + aControl.split("\\|")[0] + ", kind: dropdown, label: A, field: sales.region" + aControl.split("\\|", -1)[1] + " }\n"
                + "  - { id: " + bControl.split("\\|")[0] + ", kind: dropdown, label: B, field: sales.region" + bControl.split("\\|", -1)[1] + " }\n"
                + "pages:\n  - id: one\n    panels:\n      - { id: x, kind: chart, type: bar, wells: { axis: [sales.region], values: [Revenue] } }\n"
                + "  - id: two\n    panels:\n      - { id: y, kind: chart, type: bar, wells: { axis: [sales.region], values: [Revenue] } }\n";
    }

    @Test
    void aControlWithAPageReachesThatPagesPanelsOnly() {
        Sutra s = parse(controls("1.7", "ca|, page: one", "cb|, page: two"));
        assertThat(slots(s, "x", "control")).containsExactly("ctl.ca");
        assertThat(slots(s, "y", "control")).containsExactly("ctl.cb");
    }

    @Test
    void aControlWithoutAPageReachesEveryPageAsBefore() {
        Sutra s = parse(controls("1.7", "ca|, page: one", "cb|"));
        assertThat(slots(s, "x", "control")).containsExactly("ctl.ca", "ctl.cb");
        assertThat(slots(s, "y", "control")).containsExactly("ctl.cb");
        Sutra old = parse(controls("1.6", "ca|, scope: page", "cb|"));
        assertThat(slots(old, "y", "control")).containsExactly("ctl.ca", "ctl.cb");
    }

    @Test
    void oneSyncGroupOnTwoPagesGivesEachPageItsOwnControl() {
        Sutra s = parse(controls("1.7", "ca|, page: one, sync: g", "cb|, page: two, sync: g"));
        assertThat(slots(s, "x", "control")).containsExactly("ctl.ca");
        assertThat(slots(s, "y", "control")).containsExactly("ctl.cb");
        assertThat(((List<?>) query(s, "y").get("slots")).get(0)).isEqualTo(Map.of("slot", "ctl.cb", "kind", "control", "control", "cb", "field", "sales.region",
                "op", "in", "scope", "page", "sync", "g"));
    }

    @Test
    void theControlPageIsRefusedInWords() {
        assertThat(codes(controls("1.7", "ca|, page: one, scope: report", "cb|"))).singleElement().asString().startsWith("RCH-2308").contains("scope report");
        assertThat(codes(controls("1.7", "ca|, page: nowhere", "cb|"))).singleElement().asString().startsWith("RCH-2304").contains("nowhere");
        assertThat(codes(controls("1.7", "ca|, page: Bad Id", "cb|"))).singleElement().asString().startsWith("RCH-2308");
        assertThat(codes(controls("1.6", "ca|, page: one", "cb|"))).singleElement().asString().startsWith("RCH-2008").contains("1.7");
    }

    // ---- a host kind's panel in a linked page -----------------------------------------------------------------------

    private static String hostPage(String hostExtra, String chartExtra) {
        return "rachana: 1.7\nsutra: host\nversion: 1\nmodel: sales\ninteract: filter\npages:\n  - id: p\n    layout: { grid: placed }\n    panels:\n"
                + "      - { id: ent, kind: bi.entity, title: Entity, at: { x: 0, y: 0, w: 6, h: 4 }, wells: { rows: [sales.region], values: [Revenue] }" + hostExtra + " }\n"
                + "      - { id: bar, kind: chart, type: bar, at: { x: 6, y: 0, w: 6, h: 4 }, wells: { axis: [sales.region], values: [Revenue] }" + chartExtra + " }\n";
    }

    @Test
    void aHostKindsPanelTakesABrushByDefaultAndGivesNone() {
        Sutra s = parse(hostPage("", ""));
        assertThat(slots(s, "ent", "selection")).containsExactly("select.bar");        // the chart's brush reaches the host panel
        assertThat(slots(s, "bar", "selection")).isEmpty();                            // the host panel gives nothing without by
    }

    @Test
    void aHostKindsPanelGivesWhenItsInteractWritesBy() {
        Sutra s = parse(hostPage(", interact: { by: [sales.region] }", ""));
        assertThat(slots(s, "bar", "selection")).containsExactly("select.ent");
        assertThat(slots(s, "ent", "selection")).containsExactly("select.bar");
    }

    @Test
    void aHostKindsPanelWithInteractNoneNeitherTakesNorGives() {
        Sutra s = parse(hostPage(", interact: none", ""));
        assertThat(slots(s, "ent", "selection")).isEmpty();
        assertThat(slots(s, "bar", "selection")).isEmpty();
    }

    @Test
    void aHostKindsPanelIsRefusedTheKeysOfLevel16() {
        assertThat(codes(hostPage(", interacts: false", ""))).singleElement().asString().startsWith("RCH-2312").contains("interact: none");
        assertThat(codes(hostPage("", ", interacts: false"))).singleElement().asString().startsWith("RCH-2312");
        String page = hostPage("", "").replace("    layout: { grid: placed }\n", "    layout: { grid: placed }\n    interactions: { bar: { ent: highlight } }\n");
        assertThat(codes(page)).singleElement().asString().startsWith("RCH-2311").contains("to:");
    }

    @Test
    void aHostKindsPanelOfLevel16IsUnchanged() {
        String old = hostPage("", "").replace("rachana: 1.7", "rachana: 1.6").replace("interact: filter\n", "");
        Sutra s = parse(old);
        assertThat(slots(s, "ent", "selection")).containsExactly("select.bar");
        assertThat(slots(s, "bar", "selection")).containsExactly("select.ent");
        Panel ent = Lowering.flatten(s.panels()).get(0);
        assertThat(ent.options()).doesNotContainKey("interact");
    }
}
