/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * {@code form.save.stamp}: the record fields the host sets from the approvals when a change is released (who approved, when). It needs an
 * approval, names record fields, and no form field may bind one of them.
 */
class FormStampTest {

    private static Map<String, Object> form(Map<String, Object> save, List<Map<String, Object>> fields) {
        return Map.of("key", "trade_id", "edit", "beside", "fields", fields, "save", save);
    }

    private static final List<Map<String, Object>> FIELDS = List.of(Map.of("id", "trade_id", "bind", "TRADE_ID", "readonly", true),
            Map.of("id", "notional", "bind", "NOTIONAL", "type", "number"));

    @Test
    void aStampOnAnApprovedFormReadsAndNamesItsFields() {
        Map<String, Object> raw = form(Map.of("target", "owned", "approval", "one", "stamp", Map.of("by", "APPROVED_BY", "at", "APPROVED_AT")), FIELDS);
        assertThat(Form.problems(raw)).isEmpty();
        Form f = Form.fromOption(raw).orElseThrow();
        assertThat(f.save().stamp()).isEqualTo(new Form.Stamp("APPROVED_BY", "APPROVED_AT"));
        assertThat(f.save().stampFields()).containsExactly("APPROVED_BY", "APPROVED_AT");
    }

    @Test
    void aFormWithoutAStampHasNone() {
        Form f = Form.fromOption(form(Map.of("target", "overlay", "approval", "one"), FIELDS)).orElseThrow();
        assertThat(f.save().stamp()).isNull();
        assertThat(f.save().stampFields()).isEmpty();
    }

    @Test
    void aStampNeedsAnApprovalAndRecordFieldNames() {
        assertThat(Form.problems(form(Map.of("target", "owned", "stamp", Map.of("by", "APPROVED_BY")), FIELDS)))
                .anyMatch(p -> p.contains("needs approval: one or two"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "none", "stamp", Map.of("by", "APPROVED_BY")), FIELDS)))
                .anyMatch(p -> p.contains("needs approval: one or two"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "one", "stamp", Map.of("by", "approved by")), FIELDS)))
                .anyMatch(p -> p.contains("'form.save.stamp.by' names the record's field"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "one", "stamp", Map.of("who", "X")), FIELDS)))
                .anyMatch(p -> p.contains("who"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "one", "stamp", "yes"), FIELDS)))
                .anyMatch(p -> p.contains("'form.save.stamp' is a mapping"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "two", "stamp", Map.of("by", "X", "at", "X")), FIELDS)))
                .anyMatch(p -> p.contains("cannot be the same field"));
    }

    @Test
    void noFormFieldMayBindAStampedField() {
        List<Map<String, Object>> fields = List.of(Map.of("id", "trade_id", "bind", "TRADE_ID", "readonly", true),
                Map.of("id", "approver", "bind", "APPROVED_BY"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "one", "stamp", Map.of("by", "APPROVED_BY")), fields)))
                .anyMatch(p -> p.contains("field approver: APPROVED_BY is set by the server"));
        List<Map<String, Object>> byId = List.of(Map.of("id", "trade_id", "bind", "TRADE_ID", "readonly", true), Map.of("id", "APPROVED_AT"));
        assertThat(Form.problems(form(Map.of("target", "owned", "approval", "one", "stamp", Map.of("at", "APPROVED_AT")), byId)))
                .anyMatch(p -> p.contains("is set by the server"));
    }

    @Test
    void theSevenPartSaveStillMakesOneWithNoStamp() {
        assertThat(new Form.Save("trade", "overlay", null, null, null, 1, true).stamp()).isNull();
    }
}
