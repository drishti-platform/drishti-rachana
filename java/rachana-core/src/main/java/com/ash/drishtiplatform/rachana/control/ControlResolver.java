/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.control;

import com.ash.drishtiplatform.rachana.internal.NumberText;
import com.ash.drishtiplatform.rachana.bind.AsOf;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.bind.TableProvider;
import com.ash.drishtiplatform.rachana.view.ViewModel.ControlView;
import com.ash.drishtiplatform.rachana.view.ViewModel.Opt;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Control;
import com.ash.drishtiplatform.rachana.model.ControlKind;
import com.ash.drishtiplatform.rachana.model.ControlRules;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Turns the controls a Sutra declares and the values a request carries into what the view is built with: each control's value
 * ({@code ctl.<id>} in expressions) and its {@link ControlView} (options the reader may pick, the value now).
 *
 * <p>Options are read from the record <em>as the caller may see it</em>: a masked value is never an option, so a reader without
 * the raw right cannot learn a value from a dropdown. A value the request carries that is not among the options falls back to
 * the default. A cascading control's options are read after its parent's value is known. Stateless and thread-safe.
 */
public final class ControlResolver {

    private final ElCompiler el;
    private final BusinessDays dates;
    private final TableProvider router;
    private final Duration lookupBudget;

    /** {@code lookupBudget} bounds the time the options of one control may take to read. */
    public ControlResolver(ElCompiler el, BusinessDays dates, TableProvider router, Duration lookupBudget) {
        this.el = el;
        this.dates = dates;
        this.router = router;
        this.lookupBudget = lookupBudget;
    }

    /**
     * What the controls came to for one build.
     *
     * @param ctl the values for {@code ctl.<id>}
     * @param views the controls as the reader sees them
     */
    public record Resolved(Map<String, Object> ctl, List<ControlView> views) {

        public static final Resolved NONE = new Resolved(Map.of(), List.of());

        /** The context with the control values in force. */
        public EvalContext apply(EvalContext eval) {
            return ctl.isEmpty() ? eval : eval.withControls(ctl);
        }
    }

    /**
     * Resolves every control of the Sutra: its value, its options and what it depends on.
     * @param s the Sutra
     * @param seen the document as the caller may see it (masked values read the mask)
     * @param values what the request carried
     * @param asOf the request's business date (relative dates are read from it)
     * @param mayOpen the kinds the caller may open (a lookup of another kind lists nothing)
     */
    public Resolved resolve(Sutra s, EvalContext seen, ControlValues values, AsOf asOf, Predicate<String> mayOpen) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(s.declarations(), () -> resolveDeclared(s, seen, values, asOf, mayOpen));   // level 1.2: the Sutra's let and functions in force
    }

    private Resolved resolveDeclared(Sutra s, EvalContext seen, ControlValues values, AsOf asOf, Predicate<String> mayOpen) {
        if (s.controls().isEmpty()) {
            return Resolved.NONE;
        }
        LocalDate today = dates.today(asOf);
        BusinessCalendar cal = dates.calendar();
        Map<String, Object> ctl = new LinkedHashMap<>();
        List<ControlView> views = new ArrayList<>();
        for (Control c : s.controls()) {
            EvalContext at = seen.withControls(ctl);
            try {
                views.add(one(s, level14(s, c, seen), at, values.get(c.id()), today, cal, asOf, mayOpen, ctl));
            } catch (RuntimeException e) {
                if (!com.ash.drishtiplatform.rachana.el.ElBudget.is(e)) {
                    throw e;
                }
                views.add(overBudget(c, e));                      // this control's label, options or bounds went over the budget: that control, not the view
                ctl.put(c.id(), "");
            }
        }
        return new Resolved(ctl, views);
    }

    /** A control whose expressions went over the counted budget (SPEC 4.12 B5): its place, the error in its label, no options and no value. */
    private static ControlView overBudget(Control c, RuntimeException e) {
        String label = (c.label() == null ? c.id() : c.label()) + " (" + e.getMessage() + ")";
        return new ControlView(c.id(), c.kind().id(), label, c.placement().id(), c.panel(), c.parent(), List.of(), "", null, c.required(), c.remember(),
                null, null, null, c.range(), List.of(), false, null, null);
    }

    private ControlView one(Sutra s, Control c, EvalContext at, String raw, LocalDate today, BusinessCalendar cal, AsOf asOf,
            Predicate<String> mayOpen, Map<String, Object> ctl) {
        List<Opt> options = List.of();
        boolean truncated = false;
        String value = "";
        List<String> multi = List.of();
        String min = null;
        String max = null;
        String step = null;
        switch (c.kind()) {
            case DROPDOWN, CASCADING, TOGGLE, SEGMENTED, MULTI_SELECT, TOP_N -> {
                List<Opt> all = options(c, at, asOf, mayOpen);
                truncated = all.size() > Control.MAX_OPTIONS;
                options = truncated ? all.subList(0, Control.MAX_OPTIONS) : all;
                List<String> known = options.stream().map(Opt::value).toList();
                if (c.kind().multiple()) {
                    multi = multiple(c, raw, known);
                    value = String.join(",", multi);
                    ctl.put(c.id(), Node.of(multi));
                } else {
                    value = single(c, raw, known);
                    ctl.put(c.id(), c.kind() == ControlKind.TOP_N && !value.isEmpty() ? (Object) Long.valueOf(value) : value);
                }
            }
            case DATE -> {
                value = date(c, raw, today, cal);
                ctl.put(c.id(), value);
            }
            case DATE_RANGE -> {
                value = dateRange(c, raw, today, cal);
                ctl.put(c.id(), value);
                options = ControlDates.presets(today, cal).stream().map(p -> new Opt(p[0], p[1])).toList();
            }
            case NUMBER_RANGE -> {
                min = bound(c.min(), at);
                max = bound(c.max(), at);
                value = numberRange(c, raw);
                ctl.put(c.id(), value);
            }
            case SLIDER -> {
                min = bound(c.min(), at);
                max = bound(c.max(), at);
                step = bound(c.step(), at);
                value = slider(c, raw, min, max, step);
                ctl.put(c.id(), c.range() || value.isEmpty() ? value : (Object) Values.normalise(NumberText.parse(value)));
            }
            case SEARCH, TEXT -> {
                value = raw != null ? raw.trim() : c.defaultValue() == null ? "" : c.defaultValue();
                if (value.length() > 200) {
                    value = value.substring(0, 200);
                }
                ctl.put(c.id(), value);
            }
            default -> { }
        }
        List<String> reads = new ArrayList<>(ControlReads.affected(s, c.id()));
        String page = s.extension(com.ash.drishtiplatform.rachana.analytic.Analytic.CONTROLS) instanceof Map<?, ?> extras
                && extras.get(c.id()) instanceof Map<?, ?> x && x.get("page") instanceof String only ? only : null;      // language 1.7: the control's page
        return new ControlView(c.id(), c.kind().id(), c.display(), c.placement().id(), c.panel(), c.parent(), options, value,
                multi.isEmpty() ? null : multi, c.required(), c.remember(), min, max, step, c.range(), reads, truncated, null, page);
    }

    /**
     * Level 1.4 (SPEC 2.11.21): the control with its label rendered as a template over the screen (the text as written when it cannot be
     * rendered) and its {@code initial} expression, when it gives a value that fits the kind, as the default. Below 1.4 the control as it is.
     */
    private Control level14(Sutra s, Control c, EvalContext screen) {
        if (!com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(s.level(), "1.4")) {
            return c;
        }
        String label = c.label();
        if (label != null && label.contains("${")) {
            try {
                label = el.template(label).render(screen);
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                label = c.label();
            }
        }
        String def = c.defaultValue();
        if (c.initial() != null) {
            String v = initialText(c.initial(), screen);
            if (v != null && ControlRules.defaultProblem(c.kind(), v, c.choices().stream().map(Control.Choice::value).toList()) == null) {
                def = v;
            }
        }
        return new Control(c.id(), c.kind(), label, c.choices(), c.from(), c.lookup(), def, c.remember(), c.required(), c.placement(), c.panel(),
                c.parent(), c.min(), c.max(), c.step(), c.range(), c.initial(), c.location());
    }

    /** What an {@code initial} expression gives, as text (a list as its values joined by commas); null for nothing, a mask or an error. */
    private String initialText(String expression, EvalContext screen) {
        try {
            Object v = el.compile(expression).eval(screen);
            Object s = Values.simplify(v);
            if (Values.masked(v) || s == null) {
                return null;
            }
            if (s instanceof Node n && n.kind() == Node.Kind.ARRAY) {
                List<String> parts = new ArrayList<>();
                for (int i = 0; i < n.size(); i++) {
                    Object e = Values.simplify(n.get(i));
                    if (e != null && !(e instanceof Node)) {
                        parts.add(Values.text(e));
                    }
                }
                return parts.isEmpty() ? null : String.join(",", parts);
            }
            if (s instanceof Node) {
                return null;
            }
            String t = Values.text(s);
            return t.isEmpty() || Node.MASK.equals(t) ? null : t;
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }

    // ---- options -------------------------------------------------------------------------------------------------------------

    private List<Opt> options(Control c, EvalContext at, AsOf asOf, Predicate<String> mayOpen) {
        if (!c.choices().isEmpty()) {
            return c.choices().stream().map(x -> new Opt(x.value(), x.label())).toList();
        }
        Set<String> seen = new LinkedHashSet<>();
        if (c.from() != null) {
            Object v;
            try {
                v = el.compile(c.from()).eval(at);
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                return List.of();                                    // options that cannot be read leave the control empty, never fail the view
            }
            collect(v, seen);
        } else if (c.lookup() != null && mayOpen.test(c.lookup())) {
            router.search(c.lookup(), "", Control.MAX_OPTIONS + 1, lookupBudget, asOf).forEach(h -> seen.add(h.ref().id()));
        }
        List<Opt> out = new ArrayList<>(seen.size());
        seen.forEach(v -> out.add(new Opt(v, v)));
        return out;
    }

    /** The scalar values of a list (or one value), without nulls, empties and masked values. */
    private static void collect(Object v, Set<String> into) {
        Object s = Values.simplify(v);
        if (Values.masked(v) || s == null) {
            return;
        }
        if (s instanceof Node n && n.kind() == Node.Kind.ARRAY) {
            for (int i = 0; i < n.size(); i++) {
                Node e = n.get(i);
                if (e.kind() == Node.Kind.OBJECT) {
                    e = e.get("id").isMissing() ? e.get("ID") : e.get("id");   // a list of records offers their ids (ID, upper snake)
                }
                add(e, into);
            }
        } else if (!(s instanceof Node)) {
            add(v, into);
        }
    }

    private static void add(Object e, Set<String> into) {
        Object s = Values.simplify(e);
        if (s == null || Values.masked(e) || s instanceof Node) {
            return;
        }
        String t = Values.text(s);
        if (!t.isEmpty() && !Node.MASK.equals(t)) {
            into.add(t);
        }
    }

    // ---- values --------------------------------------------------------------------------------------------------------------

    private static String single(Control c, String raw, List<String> known) {
        if (raw != null && known.contains(raw.trim())) {
            return raw.trim();
        }
        if (raw != null && raw.isEmpty() && !c.required() && !c.kind().equals(ControlKind.TOGGLE) && !c.kind().equals(ControlKind.SEGMENTED)
                && c.kind() != ControlKind.TOP_N) {
            return "";                                               // the reader cleared it
        }
        String def = c.defaultValue();
        if (def != null && !def.equals("first") && known.contains(def)) {
            return def;
        }
        boolean mustHave = c.required() || "first".equals(def) || c.kind() == ControlKind.TOGGLE || c.kind() == ControlKind.SEGMENTED
                || c.kind() == ControlKind.TOP_N;
        return mustHave && !known.isEmpty() ? known.get(0) : "";
    }

    private static List<String> multiple(Control c, String raw, List<String> known) {
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (String one : raw.split(",")) {
                if (known.contains(one.trim()) && !out.contains(one.trim())) {
                    out.add(one.trim());
                }
            }
            if (!out.isEmpty() || raw.isEmpty()) {
                return out;
            }
        }
        String def = c.defaultValue();
        if ("all".equals(def)) {
            return new ArrayList<>(known);
        }
        if ("first".equals(def) && !known.isEmpty()) {
            return List.of(known.get(0));
        }
        if (def != null) {
            for (String one : def.split(",")) {
                if (known.contains(one.trim())) {
                    out.add(one.trim());
                }
            }
        }
        return out;
    }

    private static String date(Control c, String raw, LocalDate today, BusinessCalendar cal) {
        if (raw != null) {
            if (raw.isEmpty()) {
                return "";
            }
            var d = ControlDates.date(raw, today, cal);
            if (d.isPresent()) {
                return d.get().toString();
            }
        }
        return c.defaultValue() == null ? "" : ControlDates.date(c.defaultValue(), today, cal).map(LocalDate::toString).orElse("");
    }

    private static String dateRange(Control c, String raw, LocalDate today, BusinessCalendar cal) {
        if (raw != null) {
            if (raw.isEmpty() && !c.required()) {
                return "";
            }
            var r = ControlDates.range(raw, today, cal);
            if (r.isPresent()) {
                return r.get().text();
            }
        }
        return c.defaultValue() == null ? "" : ControlDates.range(c.defaultValue(), today, cal).map(ControlDates.Span::text).orElse("");
    }

    private static String numberRange(Control c, String raw) {
        if (raw != null && ControlRules.isNumberRange(raw.trim())) {
            return raw.trim();
        }
        return c.defaultValue() != null && ControlRules.isNumberRange(c.defaultValue()) ? c.defaultValue() : "";
    }

    /**
     * A slider's value: what the request carried (or the default) held to the bounds and snapped to the step, a number, or {@code from..to}
     * for two handles. A value that is not a number (or a range for two handles) falls back to the default; with no default a single
     * handle starts at the lower bound and two at both bounds. Bounds that cannot be read leave the value as it is.
     */
    static String slider(Control c, String raw, String min, String max, String step) {
        double lo = min == null ? Double.NEGATIVE_INFINITY : NumberText.parse(min);
        double hi = max == null ? Double.POSITIVE_INFINITY : NumberText.parse(max);
        double st = step == null ? 1 : NumberText.parse(step);
        if (st <= 0 || Double.isNaN(st)) {
            st = 1;
        }
        for (String text : new String[] {raw == null ? null : raw.trim(), c.defaultValue() == null ? null : c.defaultValue().trim()}) {
            if (text == null || text.isEmpty()) {
                continue;
            }
            if (c.range() && ControlRules.isNumberRange(text) && text.indexOf("..") > 0 && !text.endsWith("..")) {
                int cut = text.indexOf("..");
                double a = snap(NumberText.parse(text.substring(0, cut)), lo, hi, st);
                double b = snap(NumberText.parse(text.substring(cut + 2)), lo, hi, st);
                return num(Math.min(a, b)) + ".." + num(Math.max(a, b));
            }
            if (!c.range() && ControlRules.isNumber(text)) {
                return num(snap(NumberText.parse(text), lo, hi, st));
            }
        }
        if (min == null || max == null) {
            return "";
        }
        return c.range() ? num(lo) + ".." + num(hi) : num(lo);
    }

    /** Held to the bounds, then to the nearest step from the lower bound (the upper bound itself is always allowed). */
    private static double snap(double v, double lo, double hi, double step) {
        double x = Math.max(lo, Math.min(hi, v));
        if (!Double.isInfinite(lo)) {
            x = lo + Math.round((x - lo) / step) * step;
            x = Math.min(hi, x);
        }
        return Math.round(x * 1e9) / 1e9;
    }

    private static String num(double d) {
        return Values.text(Values.normalise(d));
    }

    private String bound(String spec, EvalContext at) {
        if (spec == null) {
            return null;
        }
        if (spec.matches("-?\\d+(\\.\\d+)?")) {
            return spec;
        }
        try {
            Object v = el.compile(spec).eval(at);
            double d = Values.number(v);
            return Double.isNaN(d) || Values.masked(v) ? null : Values.text(Values.normalise(d));
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }
}
