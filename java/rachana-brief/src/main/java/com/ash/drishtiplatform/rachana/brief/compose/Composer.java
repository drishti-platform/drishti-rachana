/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import com.ash.drishtiplatform.rachana.brief.bind.Bound;
import com.ash.drishtiplatform.rachana.brief.bind.OfferIndex;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The composer (C4 step 4): the only writer of Sutra for the passage pipeline. It reads a {@link Bound} (the brief, and the plan that says what each name is)
 * and writes profile Sutra (language 1.7, the {@code analytic} profile: {@code model:}, {@code pages:}, {@code wells:}); every name it writes is the Offer's
 * (the plan's chosen id, looked up in the Offer), never a string of the brief. It writes no query, no SQL, no expression. A line with a name still open
 * is not composed (it stays a question). Pure and deterministic: the same bound brief gives the same values.
 */
public final class Composer {

    /** What the document is called and described. */
    public record Options(String name, String description) {}

    private static final List<String> DEFAULT_WINDOWS = List.of("today", "this week", "this month", "month to date", "year to date");

    private final Bound b;
    private final OfferIndex index;
    private final Options options;
    private final Set<String> used = new LinkedHashSet<>();
    private final List<String> skipped = new ArrayList<>();
    private final List<Brief.Finding> findings = new ArrayList<>();
    private final List<Composition.Panel> panels = new ArrayList<>();
    private final Map<String, Map<String, Object>> controls = new LinkedHashMap<>();
    private final Set<String> libraries = new LinkedHashSet<>();

    private Composer(Bound b, Options options) {
        this.b = b;
        this.index = new OfferIndex(b.offer());
        this.options = options;
    }

    public static Composition compose(Bound bound, Options options) {
        return new Composer(bound, options).run();
    }

    private Composition run() {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("rachana", new BigDecimal("1.7"));
        doc.put("sutra", options.name());
        doc.put("version", 1);
        doc.put("description", sanitize(options.description() == null ? "Composed from a passage." : options.description(), 200));
        String docModel = b.models().stream().filter(index::has).findFirst().orElse(null);
        if (docModel != null) {
            doc.put("model", written(docModel));
        }
        Plan.Entry theme = b.entry("brief", "theme");
        if (theme != null && index.has(theme.chosen())) {
            doc.put("theme", new LinkedHashMap<>(Map.of("use", written(theme.chosen()))));
        }
        for (Brief.Control c : b.brief().controls()) {
            control(c);
        }
        List<Object> pages = new ArrayList<>();
        List<Object> sections = new ArrayList<>();
        for (Brief.Page p : b.brief().pages()) {
            pages.add(page(p, docModel, sections));
        }
        if (!controls.isEmpty()) {
            doc.put("controls", new ArrayList<Object>(controls.values()));
        }
        if (!sections.isEmpty()) {
            doc.put("layout", new LinkedHashMap<>(Map.of("sections", sections)));      // the sections are the Sutra's (layout.sections), a panel names one
        }
        doc.put("pages", pages);
        if (!libraries.isEmpty()) {
            Map<String, Object> ordered = new LinkedHashMap<>();
            doc.forEach((k, v) -> {
                ordered.put(k, v);
                if (k.equals("description")) {
                    ordered.put("libraries", new ArrayList<Object>(libraries));
                }
            });
            doc = ordered;
        }
        return new Composition(doc, List.copyOf(panels), controls, used, List.copyOf(skipped), List.copyOf(findings));
    }

    // ---- page ----

    private Map<String, Object> page(Brief.Page p, String docModel, List<Object> sections) {
        Map<String, Object> page = new LinkedHashMap<>();
        page.put("id", p.id());
        if (p.title() != null) {
            page.put("title", sanitize(p.title(), Brief.TITLE_CUT));
        }
        for (Brief.Section s : p.sections()) {
            if (s.title() != null) {
                Map<String, Object> sec = new LinkedHashMap<>();
                sec.put("id", s.id());
                sec.put("title", sanitize(s.title(), Brief.TITLE_CUT));
                sec.put("collapsed", s.collapsed());
                sections.add(sec);
            }
        }
        List<Object> list = new ArrayList<>();
        Map<String, String> windows = new LinkedHashMap<>();
        for (Brief.Section s : p.sections()) {
            for (Brief.Intent i : s.intents()) {
                Composition.Panel panel = panel(p, s, i, docModel, windows);
                if (panel == null) {
                    skipped.add(i.id());
                } else {
                    panels.add(panel);
                    list.add(panel.value());
                }
            }
        }
        page.put("panels", list);
        return page;
    }

    // ---- controls ----

    private void control(Brief.Control c) {
        Plan.Entry e = b.entry(c.id(), "control:" + c.id());
        if (e == null || !index.has(e.chosen()) || c.kind() == null) {
            return;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", ctlId(c.id()));
        m.put("kind", c.kind());
        m.put("label", sanitize(index.get(e.chosen()).name(), 60));
        m.put("field", written(e.chosen()));
        m.put("scope", c.scope());
        if ("page".equals(c.scope()) && c.page() != null) {
            m.put("page", c.page());
        }
        if (c.kind().equals("relative-date")) {
            m.put("windows", new ArrayList<>(DEFAULT_WINDOWS));
        }
        controls.put(ctlId(c.id()), m);
    }

    /** The page control of a relative window (one per page and window). */
    private void windowControl(Brief.Page page, Brief.Intent i, String field, Map<String, String> windows) {
        String phrase = windowPhrase(i);
        if (windows.containsKey(phrase)) {
            return;
        }
        String id = ctlId("window-" + page.id() + "-" + phrase);
        windows.put(phrase, id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("kind", "relative-date");
        m.put("label", sanitize(phrase, 60));
        m.put("field", written(field));
        m.put("scope", "page");
        m.put("page", page.id());
        m.put("windows", new ArrayList<>(List.of(phrase)));
        m.put("default", phrase);
        controls.put(id, m);
    }

    private static String windowPhrase(Brief.Intent i) {
        String p = i.period().replace("-N-", " " + i.periodN() + " ").replace('-', ' ');
        return p.replace("last " + i.periodN() + " days", "last " + i.periodN() + " days");
    }

    // ---- panel ----

    private Composition.Panel panel(Brief.Page page, Brief.Section sec, Brief.Intent i, String docModel, Map<String, String> windows) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", panelId(i.id()));
        boolean inferred = false;
        String word = i.want().visual();
        if (i.want().type().equals("kind") && "markdown".equals(word)) {
            body.put("kind", "markdown");
            body.put("text", sanitize(i.text(), Brief.TEXT_CUT));
            body.put("span", 12);
        } else if (i.want().type().equals("analytic") && Kinds.of(word) != null) {
            Boolean r = analytic(body, i, Kinds.of(word), docModel);
            if (r == null) {
                return null;                                            // a name is still open: the line stays a question
            }
            inferred = r;
        } else if (i.want().type().equals("fragment") && i.fragment() != null) {
            Boolean r = fragment(body, i);
            if (r == null) {
                return null;
            }
            inferred = r;
        } else {
            return null;
        }
        if (i.title() != null) {
            insertAfter(body, "id", "title", sanitize(i.title(), Brief.TITLE_CUT));
        }
        if (sec.title() != null) {
            body.put("section", sec.id());
        }
        if (i.period() != null) {
            Plan.Entry e = b.entry(i.id(), "period");
            if (e == null || !index.has(e.chosen())) {
                return null;                                            // the window's date is still a question
            }
            inferred |= e.state().equals("inferred") && !e.confirmed();
            windowControl(page, i, e.chosen(), windows);
        }
        if (i.span() != null) {
            body.put("span", i.span());
        }
        String hash = PanelHash.of(body);
        Map<String, Object> passage = new LinkedHashMap<>();
        passage.put("digest", i.source().digest());
        passage.put("body", hash);
        if (inferred) {
            passage.put("inferred", true);
        }
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("summary", summary(i, body));
        doc.put("passage", passage);
        Map<String, Object> value = new LinkedHashMap<>(body);
        value.put("doc", doc);
        return new Composition.Panel((String) body.get("id"), page.id(), sec.title() == null ? null : sec.id(), i.source().paragraph(), i.source().digest(), hash,
                inferred, body, value);
    }

    /** A control id is a letter, then letters, digits and underscores (it is read as {@code ctl.<id>}). */
    private static String ctlId(String id) {
        String s = id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return s.isEmpty() || !Character.isLetter(s.charAt(0)) ? "c_" + s : s;
    }

    private static String panelId(String id) {
        return Character.isLetter(id.charAt(0)) ? id : "p-" + id;
    }

    private static void insertAfter(Map<String, Object> m, String after, String key, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>();
        m.forEach((k, v) -> {
            copy.put(k, v);
            if (k.equals(after)) {
                copy.put(key, value);
            }
        });
        m.clear();
        m.putAll(copy);
    }

    /** A chart, table, pivot, metric...: the wells from the plan's chosen ids. Returns true when an entry the person has not confirmed was used. */
    private Boolean analytic(Map<String, Object> body, Brief.Intent i, Kinds.Kind kind, String docModel) {
        Map<String, List<Object>> wells = new LinkedHashMap<>();
        Object[] state = {false};
        List<String> values = new ArrayList<>();
        for (int k = 0; k < i.measures().size(); k++) {
            OfferIndex.Item m = chosen(i, "measure:" + k, state);
            if (m == null) {
                return null;
            }
            values.add(m.written());
        }
        if (kind.kind().equals("scatter")) {
            String[] axes = {"x", "y", "size"};
            for (int k = 0; k < values.size() && k < 3; k++) {
                wells.computeIfAbsent(axes[k], x -> new ArrayList<>()).add(values.get(k));
            }
        } else if (!kind.kind().equals("table")) {
            values.forEach(v -> wells.computeIfAbsent("values", x -> new ArrayList<>()).add(v));
        }
        List<Object> tableColumns = new ArrayList<>();
        for (int k = 0; k < i.fields().size(); k++) {
            OfferIndex.Item f = chosen(i, "field:" + k, state);
            if (f == null) {
                return null;
            }
            String well = Kinds.well(kind, i.fields().get(k).role());
            if (well == null) {
                findings.add(new Brief.Finding(RmkCodes.LEFT_OUT, "field", i.id(), "a " + kind.kind() + " has no place for " + f.name() + " as " + i.fields().get(k).role()));
            } else if (well.equals("columns") && kind.kind().equals("table")) {
                tableColumns.add(f.written());
            } else {
                wells.computeIfAbsent(well, x -> new ArrayList<>()).add(f.written());
            }
        }
        if (kind.kind().equals("table")) {
            values.forEach(tableColumns::add);
            wells.put("columns", tableColumns);
        }
        body.put("kind", kind.kind());
        if (kind.type() != null) {
            body.put("type", kind.type());
        }
        if (kind.horizontal()) {
            body.put("horizontal", true);
        }
        body.put("span", kind.span());
        String model = b.intentModel().get(i.id());
        if (model != null && index.has(model) && !model.equals(docModel)) {
            body.put("model", written(model));
            used.add(model);
        }
        Map<String, Object> w = new LinkedHashMap<>();
        for (String name : List.of("axis", "legend", "split", "rows", "columns", "location", "details", "values", "x", "y", "size")) {
            if (wells.containsKey(name)) {
                w.put(name, wells.get(name));
            }
        }
        body.put("wells", w);
        if (!filters(body, i, state) || !sort(body, i, values, state)) {
            return null;
        }
        return (boolean) state[0];
    }

    /** The id of one subject of the intent from the plan: null (and the intent is left out) when it is not bound. */
    private OfferIndex.Item chosen(Brief.Intent i, String subject, Object[] state) {
        Plan.Entry e = b.entry(i.id(), subject);
        if (e == null || e.chosen() == null) {
            return null;
        }
        OfferIndex.Item item = index.get(e.chosen());
        if (item == null) {
            return null;
        }
        used.add(item.id());
        if (e.state().equals("inferred") && !e.confirmed()) {
            state[0] = true;
        }
        return item;
    }

    private boolean filters(Map<String, Object> body, Brief.Intent i, Object[] state) {
        List<Object> out = new ArrayList<>();
        for (int k = 0; k < i.filters().size(); k++) {
            Brief.Filter f = i.filters().get(k);
            OfferIndex.Item field = chosen(i, "filter:" + k, state);
            if (field == null) {
                return false;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("field", field.written());
            m.put("op", f.op());
            List<Object> vals = new ArrayList<>();
            for (String v : f.values()) {
                vals.add("number".equals(field.type()) ? new BigDecimal(v) : v);
            }
            m.put("values", vals);
            out.add(m);
        }
        if (!out.isEmpty()) {
            body.put("filters", out);
        }
        return true;
    }

    private boolean sort(Map<String, Object> body, Brief.Intent i, List<String> values, Object[] state) {
        if (i.top() != null) {
            body.put("limit", i.top());
        }
        String by = null;
        boolean desc = true;
        if (i.order() != null) {
            OfferIndex.Item o = chosen(i, "order", state);
            if (o == null) {
                return false;
            }
            by = o.written();
            desc = "desc".equals(i.order().dir());
        } else if (i.top() != null && !values.isEmpty()) {
            by = values.get(0);
        }
        if (by != null) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("by", by);
            s.put("desc", desc);
            body.put("sort", s);
        }
        return true;
    }

    /** A fragment of a library: {@code use:} its ref, {@code with:} the parameters the plan filled (written names). */
    private Boolean fragment(Map<String, Object> body, Brief.Intent i) {
        Plan.Entry fe = b.entry(i.id(), "fragment");
        if (fe == null || !index.has(fe.chosen())) {
            return null;
        }
        Offer.FragmentOffer f = index.fragment(fe.chosen());
        if (f == null) {
            return null;
        }
        used.add(f.id());
        Map<String, Object> with = new LinkedHashMap<>();
        boolean inferred = false;
        for (Offer.Param p : f.params()) {
            Plan.Entry e = b.entry(i.id(), "param:" + p.path());
            if (e == null) {
                continue;
            }
            OfferIndex.Item item = index.get(e.chosen());
            if (item == null) {
                return null;                                            // a required parameter is a question
            }
            used.add(item.id());
            with.put(p.path(), item.written());
            inferred |= e.state().equals("inferred") && !e.confirmed();
        }
        body.put("use", f.ref());
        libraries.add(f.ref().substring(0, f.ref().indexOf('/')) + f.ref().substring(f.ref().indexOf('@')));
        if (!with.isEmpty()) {
            body.put("with", with);
        }
        return inferred;
    }

    // ---- text ----

    private String written(String id) {
        used.add(id);
        return index.get(id).written();
    }

    private static String summary(Brief.Intent i, Map<String, Object> body) {
        String t = i.title() != null ? i.title() : String.valueOf(body.getOrDefault("title", body.get("kind")));
        if (i.title() == null && body.get("wells") instanceof Map<?, ?> w) {
            List<String> parts = new ArrayList<>();
            for (String k : List.of("values", "columns", "x", "y", "rows")) {
                if (w.get(k) instanceof List<?> l) {
                    l.forEach(x -> parts.add(String.valueOf(x)));
                }
            }
            if (w.get("axis") instanceof List<?> l && !l.isEmpty()) {
                parts.add("by " + l.get(0));
            }
            t = body.get("kind") + ": " + String.join(", ", parts);
        } else if (i.title() == null && body.get("use") != null) {
            t = "fragment " + body.get("use");
        }
        return sanitize(t, Brief.TITLE_CUT);
    }

    /** Text of the passage that goes into a title or a prose panel is data: one line, cut, and never a template ({@code ${} is written as {@code $ {}). */
    static String sanitize(String s, int limit) {
        String t = s.replace("${", "$ {").replace('\n', ' ').strip();
        return t.length() <= limit ? t : t.substring(0, limit);
    }
}
