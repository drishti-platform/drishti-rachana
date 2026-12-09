/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaCode;
import com.ash.drishtiplatform.rachana.RachanaException;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.control.BusinessDays;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.ViewJson;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** ViewModel contract 1.3 as the compiler writes it: mask reasons, notices, the point read, panel {@code requires}, state in the address. */
class Contract13Test {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    private static final String SUTRA = """
            rachana: 1.2
            sutra: c13
            version: 1
            panels:
              - id: rows
                kind: table
                rows: $.rows
                columns:
                  - { label: Id, bind: "@.id" }
                  - { label: Amount, bind: "@.amt" }
              - id: grid
                kind: grid
                rows: $.rows
                dataset: d
              - id: secret
                kind: markdown
                text: Only for approvers
                requires: risk.approve
            """;

    private static final Rachana R = Rachana.core().language("1.2");

    private static Node record(Object amount) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", "A");
        a.put("amt", amount);
        return Node.of(Map.of("rows", List.of(a, Map.of("id", "B", "amt", 5))));
    }

    private static ViewModel build(Node record, Masker viewer, ViewBuilder.Request.Reading reading, String painter) {
        Sutra s = R.parser().parse(SUTRA, "c13.sutra.yaml", "test");
        ViewBuilder v = R.views(BindHooks.core(), PivotEngine.NONE, TableProvider.NONE, BusinessDays.of(TODAY, BusinessCalendar.of("WEEKENDS")),
                Duration.ofSeconds(2));
        return v.build(new ViewBuilder.Request(new Entity(EntityRef.of("record", "c"), record), s, null, AsOf.of(TODAY), viewer, null, null)
                .withReading(reading).forPainter(painter));
    }

    @Test
    void aMaskKeepsItsReasonInACellAndInADatasetAndStampsContract13() {
        ViewModel v = build(record(Node.masked("entitlement")), Masker.NONE, null, null);
        String json = ViewJson.write(v);
        assertThat(v.contract()).isEqualTo("1.3");
        assertThat(json).contains("\"text\":\"•••\"").contains("\"masked\":{\"$masked\":true,\"reason\":\"entitlement\"}");
        assertThat(json).contains("{\"$masked\":true,\"reason\":\"entitlement\"}");
    }

    @Test
    void aMaskWithoutAReasonIsTheOldMaskAndLeavesTheStampAlone() {
        ViewModel v = build(record(Node.masked()), Masker.NONE, null, null);
        assertThat(v.contract()).isEqualTo("1.1");                // the grid's dataset: the stamp the document had before 1.3
        assertThat(ViewJson.write(v)).contains("•••").doesNotContain("\"reason\"").doesNotContain("\"masked\":{");
    }

    @Test
    void theHostsMaskReasonsNoticesAndPointReadAreWritten() {
        Masker viewer = new Masker() {
            @Override
            public Map<String, String> maskReasons() {
                return Map.of("entitlement", "Not in your entitlements");
            }

            @Override
            public List<ViewModel.Notice> notices(String panelId) {
                return "rows".equals(panelId) ? List.of(new ViewModel.Notice("scope", "Showing your desk only", "warn")) : List.of();
            }
        };
        ViewModel v = build(record(5), viewer, new ViewBuilder.Request.Reading("v42", true), null);
        String json = ViewJson.write(v);
        assertThat(v.contract()).isEqualTo("1.3");
        assertThat(json).contains("\"maskReasons\":{\"entitlement\":\"Not in your entitlements\"}")
                .contains("\"notices\":[{\"id\":\"scope\",\"text\":\"Showing your desk only\",\"tone\":\"warn\"}]")
                .contains("\"asOf\":{\"date\":\"2026-01-15\",\"position\":\"v42\"},\"historical\":true");
    }

    @Test
    void aViewForAPainterBelow13WithNoticesIsRefusedNotCut() {
        Masker viewer = new Masker() {
            @Override
            public List<ViewModel.Notice> notices(String panelId) {
                return List.of(new ViewModel.Notice("scope", "Showing your desk only", null));
            }
        };
        assertThatThrownBy(() -> build(record(5), viewer, null, "1.2")).isInstanceOf(RachanaException.class)
                .satisfies(e -> assertThat(((RachanaException) e).code()).isEqualTo(RachanaCode.PAINTER_TOO_OLD))
                .hasMessageContaining("rows").hasMessageContaining("1.2");
        assertThat(build(record(5), viewer, null, "1.3").panels().get(0).notices()).hasSize(1);
        assertThat(build(record(5), Masker.NONE, null, "1.2").contract()).isEqualTo("1.1");
    }

    @Test
    void aViewForAPainterBelow13DropsReasonsAndThePointReadWhichDegradeSafely() {
        Masker viewer = new Masker() {
            @Override
            public Map<String, String> maskReasons() {
                return Map.of("entitlement", "Not in your entitlements");
            }
        };
        ViewModel v = build(record(5), viewer, new ViewBuilder.Request.Reading(null, true), "1.2");
        assertThat(v.maskReasons()).isNull();
        assertThat(v.asOf()).isNull();
        assertThat(v.historical()).isFalse();
    }

    @Test
    void aPanelThatRequiresAPermissionIsLeftOutForAViewerWithout() {
        Masker without = new Masker() {
            @Override
            public boolean permits(String permission) {
                return false;
            }
        };
        assertThat(build(record(5), without, null, null).panels()).extracting(ViewModel.PanelView::id).containsExactly("rows", "grid");
        assertThat(build(record(5), Masker.NONE, null, null).panels()).extracting(ViewModel.PanelView::id).containsExactly("rows", "grid", "secret");
        Masker with = new Masker() {
            @Override
            public boolean permits(String permission) {
                return "risk.approve".equals(permission);
            }
        };
        assertThat(build(record(5), with, null, null).panels()).hasSize(3);
    }

    @Test
    void requiresNamesAPermissionAndSitsOnTheScreenNotInATab() {
        String bad = SUTRA.replace("requires: risk.approve", "requires: \"not a name\"");
        assertThatThrownBy(() -> R.parser().parse(bad, "c13.sutra.yaml", "test")).isInstanceOf(SutraException.class)
                .hasMessageContaining("RCH-2020");
    }

    @Test
    void aStateIsKeptInTheAddressWhenItSaysUrlTrue() {
        String yaml = """
                rachana: 1.2
                sutra: addr
                version: 1
                state:
                  desk: { type: text, default: Rates, url: true }
                  open: { type: boolean }
                panels:
                  - { id: p, kind: markdown, text: "${state.desk}" }
                """;
        Sutra s = R.parser().parse(yaml, "addr.sutra.yaml", "test");
        assertThat(s.state()).extracting(e -> e.id() + ":" + e.url()).containsExactly("desk:true", "open:false");
        ViewBuilder v = R.views(BindHooks.core(), PivotEngine.NONE, TableProvider.NONE, BusinessDays.of(TODAY, BusinessCalendar.of("WEEKENDS")),
                Duration.ofSeconds(2));
        ViewModel vm = v.build(ViewBuilder.Request.of(new Entity(EntityRef.of("record", "c"), Node.of(Map.of())), s));
        assertThat(ViewJson.write(vm)).contains("{\"id\":\"desk\",\"value\":\"Rates\",\"url\":true,");
        assertThat(yamlWithUrl("remember: user")).contains("RCH-2023");
        assertThat(yamlWithUrl("url: maybe")).contains("RCH-2029");
    }

    private static String yamlWithUrl(String key) {
        String yaml = "rachana: 1.2\nsutra: addr\nversion: 1\nstate:\n  desk: { type: text, " + key + " }\npanels:\n  - { id: p, kind: markdown, text: x }\n";
        try {
            R.parser().parse(yaml, "addr.sutra.yaml", "test");
            return "";
        } catch (SutraException e) {
            return e.getMessage();
        }
    }
}
