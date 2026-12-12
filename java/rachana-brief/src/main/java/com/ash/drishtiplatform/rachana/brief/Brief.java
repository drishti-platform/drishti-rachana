/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static com.ash.drishtiplatform.rachana.brief.Fields.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Design Brief 2 (C4 section 2): what a passage, a canvas or a Sutra says the dashboard should show, as names the Offer lists and
 * nothing else. It has no field for Sutra text, an expression, a number as data, a URL, a colour, code or coordinates. Immutable;
 * canonical JSON and the digest come from {@link Canon}. Rule 2.1: additive within major 2; a reader ignores what it does not know.
 */
public record Brief(int brief, Origin origin, List<String> models, String theme, List<Control> controls, List<Page> pages, List<Question> questions,
        List<Finding> findings, String digest) implements Value {

    public static final int MAJOR = 2;
    public static final int MAX_PAGES = 8;
    public static final int MAX_INTENTS_PER_SECTION = 40;
    public static final int MAX_MODELS = 3;
    public static final int TITLE_CUT = 120;
    public static final int TEXT_CUT = 1000;

    /** The brief with its digest set from its content. */
    public Brief sealed() {
        return new Brief(brief, origin, models, theme, controls, pages, questions, findings, Canon.digest(toMap()));
    }

    /** The brief with these questions (an answer closes some), sealed again. */
    public Brief withQuestions(List<Question> q) {
        return new Brief(brief, origin, models, theme, controls, pages, q, findings, null).sealed();
    }

    @Override
    public Map<String, Object> toMap() {
        return map("brief", brief, "origin", origin.toMap(), "models", models, "theme", theme, "controls", maps(controls), "pages", maps(pages),
                "questions", maps(questions), "findings", maps(findings), "digest", digest);
    }

    public static Brief fromMap(Map<String, Object> m) {
        Integer v = integer(m, "brief");
        if (v == null || v != MAJOR) {
            throw new IllegalArgumentException("not a Design Brief 2");
        }
        Map<String, Object> o = obj(m, "origin");
        return new Brief(v, o == null ? null : Origin.fromMap(o), Fields.nullableStrings(m, "models"), str(m, "theme"),
                objects(m, "controls").stream().map(Control::fromMap).toList(), objects(m, "pages").stream().map(Page::fromMap).toList(),
                objects(m, "questions").stream().map(Question::fromMap).toList(), objects(m, "findings").stream().map(Finding::fromMap).toList(),
                str(m, "digest"));
    }

    /** All intents of all pages and sections, in reading order. */
    public List<Intent> intents() {
        List<Intent> all = new ArrayList<>();
        for (Page p : pages) {
            for (Section s : p.sections()) {
                all.addAll(s.intents());
            }
        }
        return all;
    }

    /** {@code format} one of passage, canvas, sutra; {@code reader} strict/2 or planner/2; {@code card} only for the planner. */
    public record Origin(String format, String reader, String passageSha256, String card) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("format", format, "reader", reader, "passage-sha256", passageSha256, "card", card);
        }

        static Origin fromMap(Map<String, Object> m) {
            return new Origin(str(m, "format"), str(m, "reader"), str(m, "passage-sha256"), str(m, "card"));
        }
    }

    public record Arg(String name, String type, String defaultValue, List<String> options) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("name", name, "type", type, "default", defaultValue, "options", options);
        }

        static Arg fromMap(Map<String, Object> m) {
            return new Arg(str(m, "name"), str(m, "type"), str(m, "default"), strings(m, "options"));
        }
    }

    /** A page: the `#` heading of a passage. */
    public record Page(String id, String title, List<Section> sections, List<Arg> args) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "title", title, "sections", maps(sections), "args", maps(args));
        }

        static Page fromMap(Map<String, Object> m) {
            return new Page(str(m, "id"), str(m, "title"), objects(m, "sections").stream().map(Section::fromMap).toList(),
                    objects(m, "args").stream().map(Arg::fromMap).toList());
        }
    }

    /** A section: the `##` heading. {@code title} is null for the implicit section of a page whose items come before any heading. */
    public record Section(String id, String title, List<Intent> intents, boolean collapsed) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "title", title, "intents", maps(intents), "collapsed", collapsed);
        }

        static Section fromMap(Map<String, Object> m) {
            return new Section(str(m, "id"), str(m, "title"), objects(m, "intents").stream().map(Intent::fromMap).toList(), bool(m, "collapsed"));
        }
    }

    /**
     * A shared filter. {@code field} is an Offer id; {@code defaultWindow} a window name or null; {@code page} the page id of a page-scoped control
     * (null for the report).
     */
    public record Control(String id, String field, String kind, String scope, String defaultWindow, String page) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "field", field, "kind", kind, "scope", scope, "default", defaultWindow, "page", page);
        }

        static Control fromMap(Map<String, Object> m) {
            return new Control(str(m, "id"), str(m, "field"), str(m, "kind"), str(m, "scope"), str(m, "default"), str(m, "page"));
        }
    }

    /** What the person wants to see: {@code type} and {@code shape} from closed lists; {@code visual} a Sutra kind or chart type, a hint. */
    public record Want(String type, String shape, String visual) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("type", type, "shape", shape, "visual", visual);
        }

        static Want fromMap(Map<String, Object> m) {
            return new Want(str(m, "type"), str(m, "shape"), str(m, "visual"));
        }
    }

    public record FieldRef(String role, String ref) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("role", role, "ref", ref);
        }

        static FieldRef fromMap(Map<String, Object> m) {
            return new FieldRef(str(m, "role"), str(m, "ref"));
        }
    }

    /** {@code values} are substrings of the passage, never invented. */
    public record Filter(String field, String op, List<String> values) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("field", field, "op", op, "values", values);
        }

        static Filter fromMap(Map<String, Object> m) {
            return new Filter(str(m, "field"), str(m, "op"), strings(m, "values"));
        }
    }

    public record Order(String by, String dir) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("by", by, "dir", dir);
        }

        static Order fromMap(Map<String, Object> m) {
            return new Order(str(m, "by"), str(m, "dir"));
        }
    }

    /** A library fragment: {@code ref} an Offer id; {@code with} maps a parameter path to an Offer id or a passage literal. */
    public record FragmentUse(String ref, Map<String, String> with) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("ref", ref, "with", new java.util.TreeMap<String, Object>(with));
        }

        static FragmentUse fromMap(Map<String, Object> m) {
            Map<String, String> w = new java.util.TreeMap<>();
            Map<String, Object> o = obj(m, "with");
            if (o != null) {
                o.forEach((k, v) -> w.put(k, String.valueOf(v)));
            }
            return new FragmentUse(str(m, "ref"), w);
        }
    }

    /** The paragraph that made the intent (1-based line of the passage) and its digest (written to {@code doc} of the panel; no key outside {@code doc}). */
    public record Source(int paragraph, String digest) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("paragraph", paragraph, "digest", digest);
        }

        static Source fromMap(Map<String, Object> m) {
            Integer p = integer(m, "paragraph");
            return new Source(p == null ? 0 : p, str(m, "digest"));
        }
    }

    /**
     * One panel wanted. {@code period} names a closed window and {@code periodN} its count (last-N-days); {@code text} is the words of a
     * prose line (data, cut at 1000); {@code title} is cut at 120. Ids are Offer ids; null where the reader could not bind (a question holds it).
     */
    public record Intent(String id, Want want, List<String> measures, List<FieldRef> fields, List<Filter> filters, Order order, Integer top, String period,
            Integer periodN, FragmentUse fragment, String title, String text, Integer span, Source source, Map<String, String> hints) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "want", want.toMap(), "measures", measures, "fields", maps(fields), "filters", maps(filters),
                    "order", order == null ? null : order.toMap(), "top", top, "period", period, "periodN", periodN,
                    "fragment", fragment == null ? null : fragment.toMap(), "title", title, "text", text, "span", span,
                    "source", source == null ? null : source.toMap(), "hints", new java.util.TreeMap<String, Object>(hints));
        }

        static Intent fromMap(Map<String, Object> m) {
            Map<String, String> h = new java.util.TreeMap<>();
            Map<String, Object> ho = obj(m, "hints");
            if (ho != null) {
                ho.forEach((k, v) -> h.put(k, String.valueOf(v)));
            }
            Map<String, Object> want = obj(m, "want");
            Map<String, Object> order = obj(m, "order");
            Map<String, Object> frag = obj(m, "fragment");
            Map<String, Object> src = obj(m, "source");
            return new Intent(str(m, "id"), want == null ? new Want("unknown", null, null) : Want.fromMap(want), Fields.nullableStrings(m, "measures"),
                    objects(m, "fields").stream().map(FieldRef::fromMap).toList(), objects(m, "filters").stream().map(Filter::fromMap).toList(),
                    order == null ? null : Order.fromMap(order), integer(m, "top"), str(m, "period"), integer(m, "periodN"),
                    frag == null ? null : FragmentUse.fromMap(frag), str(m, "title"), str(m, "text"), integer(m, "span"),
                    src == null ? null : Source.fromMap(src), h);
        }
    }

    /** {@code evidence} is a short word (the kind of match), not data. */
    public record Candidate(String id, String name, String evidence) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "name", name, "evidence", evidence);
        }

        static Candidate fromMap(Map<String, Object> m) {
            return new Candidate(str(m, "id"), str(m, "name"), str(m, "evidence"));
        }
    }

    /**
     * What the reader could not bind: becomes a plan entry of state {@code question}. {@code subject} is the words as written; {@code code} the
     * {@code RMK-} code; {@code slot} where the answer goes ({@code measure:1}, {@code field:0}, {@code filter:0}, {@code order}, {@code fragment},
     * {@code model:0}, {@code theme}, {@code control}: the position in the intent's list, which holds a null there), null when no answer can fill it.
     */
    public record Question(String id, String intent, String subject, String slot, String code, List<Candidate> candidates, String why) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "intent", intent, "subject", subject, "slot", slot, "code", code, "candidates", maps(candidates), "why", why);
        }

        static Question fromMap(Map<String, Object> m) {
            return new Question(str(m, "id"), str(m, "intent"), str(m, "subject"), str(m, "slot"), str(m, "code"),
                    objects(m, "candidates").stream().map(Candidate::fromMap).toList(), str(m, "why"));
        }
    }

    /** What was ignored or cut, and why ({@code RMK-} code, {@link RmkCodes}). */
    public record Finding(String code, String feature, String locator, String message) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("code", code, "feature", feature, "locator", locator, "message", message);
        }

        static Finding fromMap(Map<String, Object> m) {
            return new Finding(str(m, "code"), str(m, "feature"), str(m, "locator"), str(m, "message"));
        }
    }

    /** A text cut at {@code limit} characters (a Text is data, never an instruction). */
    public static String cut(String s, int limit) {
        if (s == null) {
            return null;
        }
        String t = s.strip();
        return t.length() <= limit ? t : t.substring(0, limit);
    }
}
