/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** One way to link panels (GL1, SPEC 2.15.5): the resolver, the opt-in rule, {@code to}, {@code combine}, the refusals of the 1.6 keys and the 1.6 reading kept. */
class InteractLinksTest {

    private static final Rachana ANALYTIC = Rachana.with(RachanaOptions.DEFAULTS, AnalyticProfile.profile()).language("1.7");

    private static final String A = "      - { id: a, kind: chart, type: bar, wells: { axis: [sales.region], values: [Revenue] }%s }\n";
    private static final String B = "      - { id: b, kind: chart, type: bar, wells: { axis: [sales.region], values: [Revenue] }%s }\n";

    private static String sutra(String level, String top, String pageExtra, String aExtra, String bExtra) {
        return "rachana: " + level + "\nsutra: board\nversion: 1\nmodel: sales\n" + top + "pages:\n  - id: overview\n" + pageExtra + "    panels:\n"
                + String.format(A, aExtra) + String.format(B, bExtra);
    }

    private static Sutra parse(String yaml) {
        return ANALYTIC.parser().parse(yaml, "t.sutra.yaml", null);
    }

    private static List<String> codes(String yaml) {
        try {
            parse(yaml);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    private static Panel panel(Sutra s, String id) {
        return Lowering.flatten(s.panels()).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    /** The select slots of the query of panel {@code id}: the brushes that reach it, as {@code slot:mode}. */
    private static List<String> slots(Sutra s, String id) {
        return Lowering.queries(s).stream().filter(q -> id.equals(q.get("panel"))).flatMap(q -> ((List<?>) q.get("slots")).stream())
                .map(x -> (Map<?, ?>) x).filter(x -> "selection".equals(x.get("kind"))).map(x -> x.get("slot") + ":" + x.get("mode")).toList();
    }

    @Test
    void aPageThatSaysNothingLinksNothing() {
        Sutra s = parse(sutra("1.7", "", "", "", ""));
        assertThat(slots(s, "a")).isEmpty();
        assertThat(slots(s, "b")).isEmpty();
        assertThat(panel(s, "a").options()).doesNotContainKey("interact");
    }

    @Test
    void aLinkedPageGivesEveryPairAFilterSlot() {
        Sutra s = parse(sutra("1.7", "interact: filter\n", "", "", ""));
        assertThat(slots(s, "a")).containsExactly("select.b:filter");
        assertThat(slots(s, "b")).containsExactly("select.a:filter");
    }

    @Test
    void toSetsOnePairAndNoneLeavesItAlone() {
        Sutra s = parse(sutra("1.7", "interact: filter\n", "", ", interact: { to: { b: highlight } }", ", interact: { to: { a: none } }"));
        assertThat(panel(s, "a").options().get("interact")).isEqualTo(Map.of("as", "filter", "to", Map.of("b", "highlight")));
        assertThat(slots(s, "b")).containsExactly("select.a:highlight");      // a's brush reaches b as highlight
        assertThat(slots(s, "a")).isEmpty();                                  // b's brush does not reach a
    }

    @Test
    void selectionSingleIsWrittenAsCombineOnlyWhenTheSutraSaysSo() {
        Sutra single = parse(sutra("1.7", "interact: filter\nselection: single\n", "", "", ""));
        assertThat(panel(single, "a").options().get("interact")).isEqualTo(Map.of("as", "filter", "combine", "single"));
        Sutra cross = parse(sutra("1.7", "interact: filter\nselection: crossfilter\n", "", "", ""));
        assertThat(panel(cross, "a").options().get("interact")).isEqualTo(Map.of("as", "filter"));
        assertThat(panel(parse(sutra("1.7", "interact: filter\n", "", "", "")), "a").options().get("interact")).isEqualTo(Map.of("as", "filter"));
    }

    @Test
    void aMappingOnAPageThatIsNotLinkedIsRefused() {
        assertThat(codes(sutra("1.7", "", "", ", interact: { brush: pick }", ""))).singleElement().asString().startsWith("RCH-2012").contains("interact: filter");
        assertThat(codes(sutra("1.7", "interact: none\n", "", ", interact: { brush: pick }", ""))).singleElement().asString().startsWith("RCH-2012");
        assertThat(codes(sutra("1.7", "interact: filter\n", "    interact: none\n", ", interact: { brush: pick }", ""))).singleElement().asString().startsWith("RCH-2012");
    }

    @Test
    void panelNoneOnAnUnlinkedPageIsAllowedAndWritesNothing() {
        Sutra s = parse(sutra("1.7", "", "", ", interact: none", ""));
        assertThat(panel(s, "a").options()).doesNotContainKey("interact");
        Sutra none = parse(sutra("1.7", "interact: none\n", "", ", interact: none", ""));
        assertThat(panel(none, "a").options()).doesNotContainKey("interact");
    }

    @Test
    void toNamingNoPanelIsRefused() {
        assertThat(codes(sutra("1.7", "interact: filter\n", "", ", interact: { to: { zz: none } }", ""))).singleElement().asString().startsWith("RCH-2304").contains("zz");
        assertThat(codes(sutra("1.7", "interact: filter\n", "", ", interact: { to: { b: dim } }", ""))).singleElement().asString().startsWith("RCH-2012");
    }

    @Test
    void theKeysOfLevel16AreRefusedAtLevel17InWords() {
        assertThat(codes(sutra("1.7", "interact: filter\n", "", ", interacts: false", ""))).singleElement().asString().startsWith("RCH-2312").contains("interact: none");
        assertThat(codes(sutra("1.7", "", "    interactions: { a: { b: highlight } }\n", "", ""))).singleElement().asString().startsWith("RCH-2311").contains("to:");
    }

    @Test
    void aSutraOfLevel16ReadsTheOldKeysAsBefore() {
        Sutra s = parse(sutra("1.6", "", "    interactions: { a: { b: highlight } }\n", "", ", interacts: false"));
        assertThat(panel(s, "a").options()).doesNotContainKey("interact");
        assertThat(slots(s, "a")).isEmpty();                               // b takes nothing and gives nothing
        assertThat(slots(s, "b")).isEmpty();
        Sutra t = parse(sutra("1.6", "", "    interactions: { a: { b: highlight } }\n", "", ""));
        assertThat(slots(t, "b")).containsExactly("select.a:highlight");
        assertThat(slots(t, "a")).containsExactly("select.b:filter");
    }

    @Test
    void aPanelWithWellsNamesItsOwnEntryAsTheBase() {
        Sutra s = parse(sutra("1.7", "interact: filter\n", "", "", ""));
        assertThat(panel(s, "a").options().get("$entry")).isEqualTo("a");
    }

    @Test
    void byOfAPanelWithWellsIsCheckedAgainstItsFieldWells() {
        assertThat(codes(sutra("1.7", "interact: filter\n", "", ", interact: { by: [sales.region] }", ""))).isEmpty();
        assertThat(codes(sutra("1.7", "interact: filter\n", "", ", interact: { by: [sales.city] }", ""))).singleElement().asString().startsWith("RCH-2029").contains("sales.city");
    }
}
