/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Keys17;
import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The items of the top-level key {@code tests} at language 1.7 (SPEC 2.15.12): the expected values a host runs, in the words the report's own tests have
 * ({@code name}, {@code measure}, {@code by}, {@code filters}, {@code date}, {@code row}, {@code column}, {@code expect}, {@code tolerance}, {@code role}); only
 * {@code visual} is {@code panel}. Rachana checks the shapes and the panel ids; the host runs them. Below 1.7 an item is any mapping (as at 1.6). Stateless.
 */
final class TestItems {

    /** The level that types the items. */
    static final String SINCE = Keys17.SINCE;

    /** The keys of one item, in the order the schema lists them. */
    static final List<String> KEYS = List.of("name", "panel", "measure", "by", "filters", "date", "row", "column", "expect", "tolerance", "role");

    static final int MAX_FILTERS = 20;

    private static final Pattern PERCENT = Pattern.compile("\\s*[0-9]+(\\.[0-9]+)?\\s*%\\s*");

    private TestItems() {}

    /** Checks every item; reports each problem at its node and answers whether there was none. */
    static boolean check(List<PNode> items, Report report) {
        boolean ok = true;
        for (PNode item : items) {
            ok &= one(item, report);
        }
        return ok;
    }

    /** The ids of the panels the items name, in order of writing (for the check that the Sutra has them). */
    static List<PNode> panelNodes(PNode tests) {
        List<PNode> out = new ArrayList<>();
        if (tests != null && tests.isList()) {
            for (PNode item : tests.list()) {
                PNode p = item.isMap() ? item.map().get("panel") : null;
                if (p != null && p.text() != null) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private static boolean one(PNode item, Report report) {
        Map<String, PNode> m = item.map();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!KEYS.contains(e.getKey())) {
                report.problem("RCH-2029", "a test takes " + String.join(", ", KEYS) + "; '" + e.getKey() + "' is not one of them"
                        + ("visual".equals(e.getKey()) ? " (the report's visual is written panel from language 1.7)" : ""), e.getValue());
                ok = false;
            }
        }
        ok &= text(m.get("name"), "name", 120, report);
        ok &= text(m.get("panel"), "panel", 64, report);
        ok &= text(m.get("measure"), "measure", 200, report);
        ok &= text(m.get("column"), "column", 200, report);
        ok &= text(m.get("role"), "role", 120, report);
        PNode panel = m.get("panel");
        PNode measure = m.get("measure");
        if (panel == null && measure == null && !m.containsKey("visual")) {
            report.problem("RCH-2022", "a test needs panel: <a panel id of this Sutra> or measure: <a measure of the model>", item);
            ok = false;
        } else if (panel != null && measure != null) {
            report.problem("RCH-2023", "a test asks a panel or a measure, not both", measure);
            ok = false;
        }
        ok &= fields(m.get("by"), report);
        ok &= filters(m.get("filters"), report);
        PNode date = m.get("date");
        if (date != null && (date.text() == null || !Analytic.ISO_DATE.matcher(date.text()).matches())) {
            report.problem("RCH-2029", "date is a day written yyyy-mm-dd", date);
            ok = false;
        }
        PNode row = m.get("row");
        if (row != null && !(row.isMap() && !row.map().isEmpty() && row.map().values().stream().allMatch(v -> v.isScalar() && v.value() != null))) {
            report.problem("RCH-2029", "row picks one row of the answer: { <field>: <value> }", row);
            ok = false;
        }
        ok &= expect(m.get("expect"), item, report);
        PNode tol = m.get("tolerance");
        if (tol != null && !(isNumber(tol) && number(tol) >= 0 || tol.text() != null && tol.value() instanceof String && PERCENT.matcher(tol.text()).matches())) {
            report.problem("RCH-2029", "tolerance is an amount (0.01) or a percentage ('0.5%')", tol);
            ok = false;
        }
        return ok;
    }

    private static boolean isNumber(PNode n) {
        return n.value() instanceof Long || n.value() instanceof Double;
    }

    private static double number(PNode n) {
        return n.value() instanceof Long l ? (double) l : (Double) n.value();
    }

    private static boolean text(PNode n, String what, int max, Report report) {
        if (n == null) {
            return true;
        }
        if (n.text() == null || !(n.value() instanceof String) || n.text().isBlank() || n.text().length() > max) {
            report.problem("RCH-2029", what + " is text (1 to " + max + " characters)", n);
            return false;
        }
        return true;
    }

    private static boolean fields(PNode n, Report report) {
        if (n == null) {
            return true;
        }
        List<PNode> items = n.isList() ? n.list() : List.of(n);
        if (items.isEmpty() || items.size() > Analytic.MAX_WELL || items.stream().anyMatch(i -> !(i.value() instanceof String s) || s.isBlank() || s.length() > 200)) {
            report.problem("RCH-2029", "by is a field, or a list of at most " + Analytic.MAX_WELL + " fields", n);
            return false;
        }
        return true;
    }

    private static boolean filters(PNode n, Report report) {
        if (n == null) {
            return true;
        }
        if (!n.isList() || n.list().isEmpty() || n.list().size() > MAX_FILTERS) {
            report.problem("RCH-2029", "filters is a list (at most " + MAX_FILTERS + ") of { field, op, values }", n);
            return false;
        }
        boolean ok = true;
        Set<String> ops = new LinkedHashSet<>(Analytic.OPS);
        ops.remove("top");
        for (PNode f : n.list()) {
            Map<String, PNode> m = f.map();
            boolean good = f.isMap() && m.keySet().stream().allMatch(k -> List.of("field", "op", "values", "value").contains(k))
                    && m.get("field") != null && m.get("field").value() instanceof String s && !s.isBlank() && s.length() <= 200
                    && (m.get("op") == null || m.get("op").text() != null && ops.contains(m.get("op").text()))
                    && !(m.containsKey("values") && m.containsKey("value"));
            if (good) {
                PNode v = m.containsKey("values") ? m.get("values") : m.get("value");
                List<PNode> vs = v == null ? List.of() : v.isList() ? v.list() : List.of(v);
                good = vs.stream().allMatch(x -> x.isScalar() && x.value() != null) && vs.size() <= Filters.MAX_VALUES;
                String op = m.get("op") == null ? "eq" : m.get("op").text();
                good &= Analytic.NO_VALUE_OPS.contains(op) ? vs.isEmpty() : !vs.isEmpty();
            }
            if (!good) {
                report.problem("RCH-2029", "a filter of a test is { field, op, values }: op one of " + String.join(", ", ops) + " (eq when left out), values a value or a list of them (none for is-null and not-null)", f);
                ok = false;
            }
        }
        return ok;
    }

    private static boolean expect(PNode e, PNode item, Report report) {
        if (e == null) {
            report.problem("RCH-2022", "a test needs expect: a number, [low, high] or { min, max }", item);
            return false;
        }
        boolean good;
        if (e.isList()) {
            good = e.list().size() == 2 && e.list().stream().allMatch(x -> isNumber(x));
        } else if (e.isMap()) {
            Map<String, PNode> m = e.map();
            good = !m.isEmpty() && m.keySet().stream().allMatch(k -> k.equals("min") || k.equals("max")) && m.values().stream().allMatch(x -> isNumber(x));
            if (good && m.size() == 2 && number(m.get("min")) > number(m.get("max"))) {
                report.problem("RCH-2029", "expect: min is above max", e);
                return false;
            }
        } else {
            good = isNumber(e);
        }
        if (!good) {
            report.problem("RCH-2029", "expect is a number, a range { min, max } or [low, high]", e);
        }
        return good;
    }
}
