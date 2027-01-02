/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The figures a host marks as under construction, by the kind of Sutra and the place in it (a module's declaration, handed in by the
 * host). A marked figure shows {@link #TEXT} in tone {@link #TONE} (every painter draws that tone as a chip) in place of its value; a
 * {@link Mark#hidden() hidden} one is left out. The data stays where it is: only what is displayed changes. Rachana knows no module:
 * the host builds the marks (from its modules' declarations) and applies them to a Sutra when it matches the Sutra to a document.
 * Immutable and thread-safe.
 */
public final class FigureMarks {

    /** The words shown in place of a marked value. */
    public static final String TEXT = "Under construction";
    /** The tone every painter draws as the "Under construction" chip. */
    public static final String TONE = "uc";
    private static final String LITERAL = "'" + TEXT + "'";
    private static final FigureMarks NONE = new FigureMarks(List.of());

    /** Where a mark shows on the Sutras of a kind ({@code Match.kind}): strip items and kv/table columns by their bind, panels by their id. */
    public record Place(String kind, List<String> binds, List<String> panels) {
        /** The lists copied; empty when null. */
        public Place {
            binds = binds == null ? List.of() : List.copyOf(binds);
            panels = panels == null ? List.of() : List.copyOf(panels);
        }
    }

    /** One marked item: its places, shown as {@link #TEXT} or, when {@code hidden}, left out. */
    public record Mark(String id, boolean hidden, List<Place> places) {
        /** The places copied; empty when null. */
        public Mark {
            places = places == null ? List.of() : List.copyOf(places);
        }
    }

    private final List<Mark> marks;
    private final Map<String, Map<String, Boolean>> binds = new LinkedHashMap<>();     // kind -> bind -> hidden?
    private final Map<String, Map<String, Boolean>> panels = new LinkedHashMap<>();    // kind -> panel id -> hidden?

    private FigureMarks(Collection<Mark> marks) {
        this.marks = List.copyOf(marks);
        for (Mark m : this.marks) {
            for (Place p : m.places()) {
                p.binds().forEach(b -> binds.computeIfAbsent(p.kind(), k -> new LinkedHashMap<>()).put(b, m.hidden()));
                p.panels().forEach(id -> panels.computeIfAbsent(p.kind(), k -> new LinkedHashMap<>()).put(id, m.hidden()));
            }
        }
    }

    /** No figure marked. */
    public static FigureMarks none() {
        return NONE;
    }

    /** The marks of a host (a later mark of the same place wins). */
    public static FigureMarks of(Collection<Mark> marks) {
        return marks == null || marks.isEmpty() ? NONE : new FigureMarks(marks);
    }

    /** Both sets of marks, the other's after this one's. */
    public FigureMarks and(FigureMarks other) {
        if (other == null || other.marks.isEmpty()) {
            return this;
        }
        List<Mark> all = new ArrayList<>(marks);
        all.addAll(other.marks);
        return of(all);
    }

    /** The marks, in the order declared. */
    public List<Mark> marks() {
        return marks;
    }

    /** Whether nothing is marked for the Sutras of {@code kind}. */
    public boolean none(String kind) {
        return !binds.containsKey(kind) && !panels.containsKey(kind);
    }

    /** {@code s} as the marks show it: marked values replaced by the words (tone {@link #TONE}), hidden ones left out; {@code s} itself when nothing applies. */
    public Sutra apply(Sutra s) {
        String kind = s.match() == null ? null : s.match().kind();
        if (kind == null || none(kind)) {
            return s;
        }
        Map<String, Boolean> b = binds.getOrDefault(kind, Map.of());
        Map<String, Boolean> p = panels.getOrDefault(kind, Map.of());
        List<StripItem> strip = new ArrayList<>();
        for (StripItem i : s.strip()) {
            Boolean hide = b.get(i.bind());
            if (hide == null) {
                strip.add(i);
            } else if (!hide) {
                strip.add(new StripItem(i.label(), LITERAL, null, TONE, i.emphasis(), i.location()));
            }
        }
        List<Panel> out = new ArrayList<>();
        for (Panel x : s.panels()) {
            Panel y = panel(x, b, p);
            if (y != null) {
                out.add(y);
            }
        }
        ScreenPhone phone = s.phone();
        if (phone != null && phone.summary() != null && b.keySet().stream().anyMatch(phone.summary()::contains)) {
            phone = new ScreenPhone(phone.order(), phone.defaultTier(), null);      // a summary line that reads a marked value: none
        }
        return new Sutra(s.name(), s.version(), s.domain(), s.match(), s.title(), strip, out, s.keys(), s.location(), s.description(),
                s.controls(), s.layout(), phone, s.extensions());
    }

    private static Panel panel(Panel x, Map<String, Boolean> binds, Map<String, Boolean> panels) {
        Boolean hide = x.id() == null ? null : panels.get(x.id());
        if (hide != null) {
            if (hide) {
                return null;
            }
            String label = x.title() == null || x.title().isBlank() ? "" : x.title();
            return new Panel(x.id(), PanelKind.KV, x.title(), x.key(), x.code(), x.area(), false,
                    List.of(new Column(label, LITERAL, null, TONE, false, false)), null, layoutOptions(x.options()), x.location()).withSrcLine(x.srcLine());
        }
        List<Column> cols = new ArrayList<>();
        boolean changed = false;
        for (Column c : x.columns()) {
            Boolean h = binds.get(c.bind());
            if (h == null) {
                cols.add(c);
            } else {
                changed = true;
                if (!h) {
                    cols.add(new Column(c.label(), LITERAL, null, TONE, false, false));
                }
            }
        }
        List<Panel> parts = new ArrayList<>();
        for (Panel q : x.parts()) {
            Panel r = panel(q, binds, panels);
            changed |= r != q;
            if (r != null) {
                parts.add(r);
            }
        }
        return changed ? new Panel(x.id(), x.kind(), x.title(), x.key(), x.code(), x.area(), x.infer(), cols, x.body(), x.options(), x.location(),
                parts, x.wiring(), x.srcLine()) : x;
    }

    /** The options that place a panel on the screen (its span, height, area, order, section), kept when its content is replaced. */
    private static Map<String, Object> layoutOptions(Map<String, Object> options) {
        Map<String, Object> keep = new LinkedHashMap<>();
        for (String k : List.of(Panel.SPAN, Panel.HEIGHT, Panel.GRID_AREA, Panel.ORDER, Panel.SECTION, Panel.COLLAPSIBLE, Panel.WHEN)) {
            if (options.containsKey(k)) {
                keep.put(k, options.get(k));
            }
        }
        return keep;
    }
}
