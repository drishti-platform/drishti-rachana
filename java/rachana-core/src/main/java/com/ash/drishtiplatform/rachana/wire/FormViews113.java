/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.wire;

import com.ash.drishtiplatform.rachana.model.AppKeys113;
import com.ash.drishtiplatform.rachana.model.Form;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What ViewModel contract 1.13 adds to a form field's view (SPEC 2.21.13): {@code FormField.rows {fields, min, max, key?}} for a
 * {@code rows} field (its row fields drawn as form fields), {@code FormField.upload {action, multiple}} and {@code FormField.check
 * {action, with?, every}}; each last in the field.
 * Read from the field as written, since the form's grammar reads a {@code rows} field as text (Form.strip113).
 */
final class FormViews113 {

    private FormViews113() {}

    /** Adds to {@code view} (one field's view, in its order) what level 1.13 gives the field written as {@code raw}. */
    static void field(Map<String, Object> view, Map<?, ?> raw) {
        if (Form.ROWS.equals(raw.get("type")) && raw.get("fields") instanceof List<?> inner) {
            view.put("type", Form.ROWS);
            view.put("bind", raw.get("bind") == null ? String.valueOf(raw.get("id")) : String.valueOf(raw.get("bind")));
            Map<String, Object> rows = new LinkedHashMap<>();
            rows.put("fields", rowFields(inner));
            Object min = raw.get("min");
            rows.put("min", min instanceof Number n ? n.intValue() : Boolean.TRUE.equals(raw.get("required")) ? 1 : 0);
            Object max = raw.get("max");
            rows.put("max", max instanceof Number n ? n.intValue() : AppKeys113.ROWS_MAX_DEFAULT);
            if (raw.get("key") instanceof String k) {
                rows.put("key", k);
            }
            view.remove("min");
            view.remove("max");
            view.put("rows", rows);
        }
        if ("file".equals(raw.get("type")) && raw.get("upload") instanceof String u) {   // SPEC 2.21.4: the door and how many files
            Map<String, Object> up = new LinkedHashMap<>();
            up.put("action", u);
            up.put("multiple", raw.get("multiple") instanceof Number n ? n.intValue() : 1);
            view.put("upload", up);
        }
        if (raw.get(AppKeys113.CHECK) instanceof Map<?, ?> check) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("action", String.valueOf(check.get("action")));
            if (check.get("with") instanceof Map<?, ?> with && !with.isEmpty()) {
                Map<String, Object> w = new LinkedHashMap<>();
                with.forEach((k, v) -> w.put(String.valueOf(k), String.valueOf(v)));
                c.put("with", w);
            }
            c.put("every", check.get("every") instanceof Number n ? n.intValue() : AppKeys113.CHECK_EVERY_DEFAULT);
            view.put("check", c);
        }
    }

    /** Adds to a form's view what level 1.13 gives the form written {@code raw}: {@code bulk} and {@code bulkMax}, after {@code optimistic}. */
    static void form(Map<String, Object> view, Object raw) {
        if (raw instanceof Map<?, ?> m && m.get("bulk") instanceof String b) {
            view.put("bulk", b);
            if (m.get("bulkMax") instanceof Number n) {
                view.put("bulkMax", n.intValue());
            }
            if (m.get("bulkInput") instanceof String in) {
                view.put("bulkInput", in);                                   // the records input's name: the painter sends without asking the host
            }
        }
    }

    /** The fields of one row, as form fields (the keys a row's field takes). */
    private static List<Map<String, Object>> rowFields(List<?> inner) {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("fields", inner);
        Form f = Form.fromOption(form, true).orElse(null);
        List<Map<String, Object>> out = new ArrayList<>();
        if (f == null) {
            return out;
        }
        for (Form.Field fd : f.fields()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", fd.id());
            m.put("label", fd.label());
            m.put("type", fd.type());
            m.put("bind", fd.recordField());
            m.put("required", fd.required());
            put(m, "min", fd.min());
            put(m, "max", fd.max());
            put(m, "pattern", fd.pattern());
            put(m, "maxLength", fd.maxLength());
            put(m, "placeholder", fd.placeholder());
            put(m, "fmt", fd.fmt());
            put(m, "currency", fd.currency());
            put(m, "default", fd.defaultValue());
            if (!fd.options().isEmpty()) {
                List<Map<String, Object>> options = new ArrayList<>();
                fd.options().forEach(o -> {
                    Map<String, Object> one = new LinkedHashMap<>();
                    one.put("value", o.value());
                    one.put("label", o.label());
                    options.add(one);
                });
                m.put("options", options);
            }
            if (fd.readonly()) {
                m.put("readonly", true);
                put(m, "reason", fd.reason());
            }
            out.add(m);
        }
        return out;
    }

    private static void put(Map<String, Object> m, String k, Object v) {
        if (v != null) {
            m.put(k, v);
        }
    }
}
