/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Fields;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import com.ash.drishtiplatform.rachana.brief.Value;
import com.ash.drishtiplatform.rachana.brief.bind.Binder;
import com.ash.drishtiplatform.rachana.brief.bind.Bound;
import com.ash.drishtiplatform.rachana.brief.bind.OfferIndex;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.offer.OfferVocabulary;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import com.ash.drishtiplatform.rachana.brief.read.StrictReader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Describe, the inverse of compose: a panel of a Sutra (made by the composer or drawn on the canvas) written as the strict passage line that composes back to
 * the same panel (C4 section 3). Fixed sentence templates only; no model. The line is never trusted: it is read again with the strict reader, bound against the
 * same Offer and composed, and it is the answer only when that panel has the same {@link Patch#bodyHash hash} as the one given (its id, section and span are
 * the canvas's and are not compared). A panel the line grammar cannot say, or one that names something the Offer no longer has, is a stated absence
 * (RMK-812 with the words), never a guess.
 */
public final class Describe {
    private Describe() {}

    /**
     * The answer for one panel. {@code line} is the list line without its dash (null when the panel cannot be described, then {@code code} and {@code reason}
     * say why); {@code paragraph} is the line as it stands in a passage and {@code digest} its paragraph digest, the one a compose of that paragraph records in
     * {@code doc.passage.digest}; {@code ignored} the keys the line does not carry because they are the canvas's (id, section, span).
     */
    public record Line(String panel, String line, String paragraph, String digest, String code, String reason, List<String> ignored) implements Value {
        public boolean ok() {
            return line != null;
        }

        @Override
        public Map<String, Object> toMap() {
            return Fields.map("panel", panel, "line", line, "paragraph", paragraph, "digest", digest, "code", code, "reason", reason, "ignored", ignored);
        }
    }

    private static final List<String> BY_WELLS = List.of("axis", "rows", "columns", "location", "details", "legend");
    private static final Set<String> CANVAS_KEYS = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(List.of("id", "section", "span", "doc")));

    /** Describes every panel of every page of a parsed Sutra document ({@code pages[].panels[]}), in document order. */
    @SuppressWarnings("unchecked")
    public static List<Line> document(Map<String, Object> doc, Offer offer) {
        List<Line> out = new ArrayList<>();
        String model = doc.get("model") instanceof String m ? m : null;
        if (doc.get("pages") instanceof List<?> pages) {
            for (Object p : pages) {
                if (p instanceof Map<?, ?> page && page.get("panels") instanceof List<?> panels) {
                    for (Object x : panels) {
                        if (x instanceof Map<?, ?> panel) {
                            out.add(panel((Map<String, Object>) panel, model, offer));
                        }
                    }
                }
            }
        }
        return out;
    }

    /** One panel (a plain map as read from the text) of a document whose {@code model} is {@code docModel} (as written; null: none). */
    @SuppressWarnings("unchecked")
    public static Line panel(Map<String, Object> panel, String docModel, Offer offer) {
        String id = panel.get("id") instanceof String s ? s : "?";
        OfferIndex index = new OfferIndex(offer);
        String model = panel.get("model") instanceof String m ? m : docModel;
        try {
            String line;
            String kind = String.valueOf(panel.get("kind"));
            if (kind.equals("markdown")) {
                String text = panel.get("text") instanceof String t ? t : "";
                if (text.isBlank() || text.contains("\n")) {
                    return no(id, "a prose panel is a line of prose in the passage; this one has more than one line");
                }
                line = text;
            } else if (panel.get("use") instanceof String use) {
                line = fragment(panel, use, index, model);
            } else {
                line = analytic(panel, kind, index, model);
            }
            if (panel.get("title") instanceof String title) {
                if (title.contains("\"") || title.contains("\n")) {
                    return no(id, "the title has a double quote or a line break, which the line cannot write");
                }
                line = line + " as \"" + title + "\"";
            }
            return verify(id, panel, line, docModel, index, offer);
        } catch (Absent a) {
            return no(id, a.getMessage());
        }
    }

    // ---- the templates ----

    private static final class Absent extends RuntimeException {
        Absent(String why) {
            super(why, null, false, false);
        }
    }

    private static Line no(String id, String reason) {
        return new Line(id, null, null, null, RmkCodes.NOT_DESCRIBABLE, reason, List.of());
    }

    @SuppressWarnings("unchecked")
    private static String analytic(Map<String, Object> panel, String kind, OfferIndex index, String model) {
        boolean horizontal = Boolean.TRUE.equals(panel.get("horizontal"));
        String word = Kinds.wordOf(kind, panel.get("type") instanceof String t ? t : null, horizontal);
        if (word == null) {
            throw new Absent("the passage grammar has no word for a " + kind + (panel.get("type") != null ? " of type " + panel.get("type") : "") + " panel");
        }
        Map<String, Object> wells = panel.get("wells") instanceof Map<?, ?> w ? (Map<String, Object>) w : Map.of();
        List<String> measures = new ArrayList<>();
        List<String> bys = new ArrayList<>();
        String split = null;
        if (kind.equals("scatter")) {
            for (String axis : List.of("x", "y", "size")) {
                names(wells, axis, index, model, "measure", measures);
            }
            for (String w : List.of("details", "legend")) {
                names(wells, w, index, model, "field", bys);
            }
        } else if (kind.equals("table")) {
            for (String n : strings(wells.get("columns"))) {
                OfferIndex.Item item = item(n, index, model, null);
                (item.kind().equals("measure") ? measures : bys).add(item.name());
            }
        } else {
            names(wells, "values", index, model, "measure", measures);
            for (String w : BY_WELLS) {
                names(wells, w, index, model, "field", bys);
            }
            List<String> s = new ArrayList<>();
            names(wells, "split", index, model, "field", s);
            split = s.isEmpty() ? null : s.get(0);
            if (s.size() > 1) {
                throw new Absent("the panel splits by more than one field, and a line splits by one");
            }
        }
        if (measures.isEmpty()) {
            throw new Absent("the panel has no measure, and a line starts with the measures it shows");
        }
        StringBuilder sb = new StringBuilder(word).append(": ").append(String.join(" and ", measures));
        if (!bys.isEmpty()) {
            sb.append(" by ").append(String.join(" and ", bys));
        }
        if (split != null) {
            sb.append(" split by ").append(split);
        }
        modifiers(panel, index, model, measures.get(0), sb);
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void modifiers(Map<String, Object> panel, OfferIndex index, String model, String firstMeasure, StringBuilder sb) {
        if (panel.get("filters") instanceof List<?> filters && !filters.isEmpty()) {
            List<String> conditions = new ArrayList<>();
            for (Object f : filters) {
                Map<String, Object> m = (Map<String, Object>) f;
                OfferIndex.Item field = item(String.valueOf(m.get("field")), index, model, "field");
                List<String> v = new ArrayList<>();
                for (Object x : (List<Object>) m.get("values")) {
                    v.add(literal(x));
                }
                String op = String.valueOf(m.get("op"));
                String name = field.name();
                conditions.add(switch (op) {
                    case "eq" -> name + " is " + v.get(0);
                    case "ne" -> name + " is not " + v.get(0);
                    case "in" -> name + " in " + String.join(", ", v);
                    case "between" -> name + " between " + v.get(0) + " and " + v.get(1);
                    case "gt" -> name + " > " + v.get(0);
                    case "ge" -> name + " >= " + v.get(0);
                    case "lt" -> name + " < " + v.get(0);
                    case "le" -> name + " <= " + v.get(0);
                    default -> throw new Absent("the filter operator " + op + " has no words in the line");
                });
            }
            sb.append(", where ").append(String.join(" and ", conditions));
        }
        Object limit = panel.get("limit");
        if (panel.get("sort") instanceof Map<?, ?> sort) {
            OfferIndex.Item by = item(String.valueOf(sort.get("by")), index, model, null);
            boolean desc = !Boolean.FALSE.equals(sort.get("desc"));
            String n = limit == null ? null : new BigDecimal(limit.toString()).toPlainString();
            if (n != null && by.name().equals(firstMeasure)) {
                sb.append(desc ? ", top " : ", bottom ").append(n);         // the plain rank: ordered by the first measure
            } else {
                sb.append(n != null ? ", top " + n : "").append(", sorted by ").append(by.name()).append(desc ? " desc" : " asc");
            }
        } else if (limit != null) {
            sb.append(", top ").append(new BigDecimal(limit.toString()).toPlainString());
        }
    }

    @SuppressWarnings("unchecked")
    private static String fragment(Map<String, Object> panel, String use, OfferIndex index, String model) {
        String ref = use.replaceAll("@.*$", "");
        Map<String, Object> with = panel.get("with") instanceof Map<?, ?> w ? (Map<String, Object>) w : Map.of();
        List<String> measures = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        for (Object v : with.values()) {
            OfferIndex.Item item = item(String.valueOf(v), index, model, null);
            (item.kind().equals("measure") ? measures : fields).add(item.name());
        }
        StringBuilder sb = new StringBuilder("fragment ").append(ref).append(": ");
        sb.append(String.join(" and ", measures));
        if (!fields.isEmpty()) {
            sb.append(measures.isEmpty() ? "" : " by ").append(String.join(" and ", fields));
        }
        return sb.toString();
    }

    private static void names(Map<String, Object> wells, String well, OfferIndex index, String model, String kind, List<String> out) {
        for (String n : strings(wells.get(well))) {
            out.add(item(n, index, model, kind).name());
        }
    }

    private static List<String> strings(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> l) {
            l.forEach(x -> out.add(String.valueOf(x)));
        }
        return out;
    }

    /** What a Sutra's written name stands for in the Offer (this model's first): a name the Offer no longer has is a stated absence. */
    private static OfferIndex.Item item(String written, OfferIndex index, String model, String kind) {
        OfferIndex.Item found = null;
        for (OfferIndex.Item i : index.all()) {
            if (i.written().equals(written) && (kind == null ? i.kind().equals("field") || i.kind().equals("measure") : i.kind().equals(kind))
                    && (i.model() == null || model == null || i.model().equals(model))) {
                found = found == null ? i : found;
            }
        }
        if (found == null) {
            throw new Absent("the name " + written + " is not in your Offer (any more), so the panel cannot be said in words");
        }
        return found;
    }

    private static String literal(Object x) {
        String v = x instanceof Number n ? new BigDecimal(n.toString()).toPlainString() : String.valueOf(x);
        if (v.contains("\"")) {
            throw new Absent("a value has a double quote, which the line cannot write");
        }
        return v.contains(",") || v.contains(" and ") || v.isBlank() || !v.equals(v.strip()) ? "\"" + v + "\"" : v;
    }

    // ---- the check: the line composes back to the same panel ----

    private static Line verify(String id, Map<String, Object> panel, String line, String docModel, OfferIndex index, Offer offer) {
        StringBuilder front = new StringBuilder("---\n");
        String modelName = docModel == null ? null : index.get(docModel) == null ? null : index.get(docModel).name();
        String own = panel.get("model") instanceof String m && index.get(m) != null ? index.get(m).name() : null;
        if (modelName != null && own != null && !own.equals(modelName)) {
            front.append("models: ").append(modelName).append(", ").append(own).append('\n');
        } else if (modelName != null) {
            front.append("model: ").append(modelName).append('\n');
        } else if (own != null) {
            front.append("model: ").append(own).append('\n');
        }
        front.append("---\n# P\n");
        boolean prose = "markdown".equals(panel.get("kind"));
        String paragraph = prose ? line : "- " + line;
        Brief brief = StrictReader.read(front + paragraph + "\n", OfferVocabulary.of(offer));
        Bound first = Binder.bind(brief, offer);
        Set<String> confirm = new LinkedHashSet<>();
        for (Plan.Entry e : first.plan().entries()) {
            if (e.state().equals("inferred") && !e.confirmed()) {
                confirm.add(Binder.key(e.intent(), e.subject()));
            }
        }
        Bound bound = Binder.bind(brief, offer, confirm);
        Composition c = Composer.compose(bound, new Composer.Options("describe", null));
        if (c.panels().size() != 1) {
            String why = brief.questions().isEmpty() ? "the line does not read back as one panel" : "the line reads back as a question: " + brief.questions().get(0).subject();
            return no(id, "the panel cannot be said in a line that composes back to it (" + why + ")");
        }
        Composition.Panel back = c.panels().get(0);
        Map<String, Object> a = comparable(panel);
        Map<String, Object> b = comparable(back.body());
        if (!Patch.bodyHash(a).equals(Patch.bodyHash(b))) {
            Set<String> keys = new LinkedHashSet<>(a.keySet());
            keys.addAll(b.keySet());
            List<String> differ = new ArrayList<>();
            for (String k : keys) {
                if (!same(a.get(k), b.get(k))) {
                    differ.add(k);
                }
            }
            return no(id, "the panel has more than a line can say (" + String.join(", ", differ) + "): it stays as drawn");
        }
        List<String> ignored = new ArrayList<>();
        for (String k : List.of("id", "span")) {
            if (panel.containsKey(k) && !same(panel.get(k), back.body().get(k))) {
                ignored.add(k);
            }
        }
        return new Line(id, line, paragraph, back.digest(), null, null, ignored);
    }

    private static boolean same(Object x, Object y) {
        Map<String, Object> p = new LinkedHashMap<>();
        Map<String, Object> q = new LinkedHashMap<>();
        p.put("v", x);
        q.put("v", y);
        return Patch.bodyHash(p).equals(Patch.bodyHash(q));
    }

    /** The panel without what the canvas owns (its id, section, size and doc). */
    private static Map<String, Object> comparable(Map<String, Object> panel) {
        Map<String, Object> m = new LinkedHashMap<>(panel);
        CANVAS_KEYS.forEach(m::remove);
        return m;
    }
}
