/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.read;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Canon;
import com.ash.drishtiplatform.rachana.brief.Closed;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The strict reader of a passage (C4 section 3): a passage is {@code <name>.brief.md}; this turns it into a Design Brief 2, with no model. Pure code:
 * the same passage and vocabulary give the same bytes; a line it cannot bind becomes a finding and a question, never a guess and never silently
 * dropped. It imports no binder, no Offer, no AI and no HTTP client (BriefModuleGuardTest). The passage has no {@code layout} key (the pane
 * arrangement is the person's preference).
 *
 * <p>Lines: {@code # page}, {@code ## section}, {@code - word: phrase} (a visual word, {@code fragment ref}, {@code filter} or {@code text}), any
 * other non-blank line is prose. Whitespace runs inside a line count as one space.
 */
public final class StrictReader {

    private static final Pattern FRONT_KEY = Pattern.compile("^([A-Za-z][A-Za-z-]*):\\s*(.*)$");
    private static final Pattern CONTROL_KIND = Pattern.compile("^\\(([A-Za-z-]+)\\)$");

    private Vocabulary vocab;
    private final List<Brief.Finding> findings = new ArrayList<>();
    private final List<Brief.Question> questions = new ArrayList<>();
    private final List<Brief.Control> controls = new ArrayList<>();
    private final List<PageB> pages = new ArrayList<>();
    private final Map<String, Integer> used = new LinkedHashMap<>();
    private final List<String> models = new ArrayList<>();
    private String theme;
    private String frontTitle;
    private boolean skipping;
    private boolean sawPage;

    private StrictReader(Vocabulary vocab) {
        this.vocab = vocab;
    }

    /** Reads the passage against the names the caller offers. */
    public static Brief read(String passage, Vocabulary vocab) {
        return new StrictReader(vocab).run(passage);
    }

    // ---- builders ----

    private static final class PageB {
        String id;
        String title;
        final List<SectionB> sections = new ArrayList<>();
    }

    private static final class SectionB {
        String id;
        String title;
        final List<Brief.Intent> intents = new ArrayList<>();
    }

    private Brief run(String passage) {
        String[] lines = passage.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int i = 0;
        if (lines.length > 0 && lines[0].strip().equals("---")) {
            int close = -1;
            for (int k = 1; k < lines.length && close < 0; k++) {
                if (lines[k].strip().equals("---")) {
                    close = k;
                }
            }
            if (close < 0) {
                finding(RmkCodes.MALFORMED_PHRASE, "front matter", 1, "the front matter has no closing ---; it is read as lines");
            } else {
                front(lines, close);
                i = close + 1;
                List<String> named = models.stream().filter(x -> x != null).toList();
                if (!named.isEmpty()) {
                    vocab = vocab.scopedTo(named);                  // the passage names its model(s): a name in another model is no candidate
                }
            }
        }
        for (; i < lines.length; i++) {
            line(lines[i].strip().replaceAll("\\s+", " "), i + 1);
        }
        List<Brief.Page> out = new ArrayList<>();
        for (PageB p : pages) {
            List<Brief.Section> secs = new ArrayList<>();
            for (SectionB s : p.sections) {
                secs.add(new Brief.Section(s.id, s.title, List.copyOf(s.intents), false));
            }
            out.add(new Brief.Page(p.id, p.title, secs, List.of()));
        }
        if (out.isEmpty()) {
            out.add(new Brief.Page("page", frontTitle, List.of(), List.of()));
        }
        Brief.Origin origin = new Brief.Origin("passage", "strict/2", Canon.sha256(passage), null);
        return new Brief(Brief.MAJOR, origin, Collections.unmodifiableList(new ArrayList<>(models)), theme, List.copyOf(controls), out, List.copyOf(questions), List.copyOf(findings), null).sealed();
    }

    // ---- front matter ----

    private void front(String[] lines, int close) {
        for (int k = 1; k < close; k++) {
            String raw = lines[k].strip();
            if (raw.isEmpty() || raw.startsWith("#")) {
                continue;
            }
            Matcher m = FRONT_KEY.matcher(raw);
            if (!m.matches()) {
                finding(RmkCodes.MALFORMED_PHRASE, "front matter", k + 1, "a front matter line is key: value");
                continue;
            }
            String key = m.group(1).toLowerCase(Locale.ROOT);
            String value = m.group(2).strip();
            switch (key) {
                case "model", "models" -> {
                    for (String one : value.split(",")) {
                        if (!one.isBlank()) {
                            String id = one(vocab.exact(one, List.of("model")), one.strip(), "model", "front", "model:" + models.size(), k + 1);
                            if (id != null && models.contains(id)) {
                                continue;                               // a model named twice is read once
                            }
                            if (models.size() < Brief.MAX_MODELS) {
                                models.add(id);                         // null: a question holds the place
                            } else if (id != null) {
                                finding(RmkCodes.TOO_MANY, "models", k + 1, "at most three models are read; " + one.strip() + " is left out");
                            }
                        }
                    }
                }
                case "theme" -> theme = one(vocab.exact(value, List.of("theme")), value, "theme", "front", "theme", k + 1);
                case "title" -> frontTitle = Brief.cut(value, Brief.TITLE_CUT);
                case "layout" -> finding(RmkCodes.LAYOUT_KEY, "layout", k + 1, RmkCodes.ALL.get(RmkCodes.LAYOUT_KEY));
                default -> finding(RmkCodes.UNKNOWN_KEY, key, k + 1, "the front matter key " + key + " is ignored");
            }
        }
    }

    /** The id of the single name, or null with a question (none or a tie). */
    private String one(List<Vocabulary.Name> hits, String written, String subject, String intent, String slot, int line) {
        if (hits.size() == 1) {
            return hits.get(0).id();
        }
        List<Brief.Candidate> c = new ArrayList<>();
        for (Vocabulary.Name n : hits.subList(0, Math.min(3, hits.size()))) {
            c.add(new Brief.Candidate(n.id(), n.name(), n.kind()));
        }
        String code = hits.isEmpty() ? RmkCodes.NAME_UNKNOWN : RmkCodes.NAME_TIE;
        problem(intent, new Phrase.Problem(code, written, hits.isEmpty() ? "no offered " + subject + " has this name" : "two or more offered names match equally", c, slot), line);
        return null;
    }

    // ---- lines ----

    private void line(String text, int no) {
        if (text.isEmpty()) {
            return;
        }
        if (text.startsWith("# ")) {
            page(text.substring(2).strip(), no);
        } else if (text.startsWith("## ")) {
            if (!skipping) {
                section(text.substring(3).strip());
            }
        } else if (skipping) {
            return;
        } else if (text.startsWith("- ")) {
            item(text.substring(2).strip(), no, text);
        } else {
            prose(text, no, text);
        }
    }

    private void page(String title, int no) {
        sawPage = true;
        if (pages.size() >= Brief.MAX_PAGES) {
            finding(RmkCodes.TOO_MANY, "pages", no, "at most " + Brief.MAX_PAGES + " pages: the page \"" + title + "\" and its lines are left out");
            skipping = true;
            return;
        }
        skipping = false;
        PageB p = new PageB();
        p.title = Brief.cut(title, Brief.TITLE_CUT);
        p.id = unique("page", slug(title, "page"));
        pages.add(p);
    }

    private PageB currentPage() {
        if (pages.isEmpty()) {
            PageB p = new PageB();
            p.title = frontTitle;
            p.id = unique("page", "page");
            pages.add(p);
        }
        return pages.get(pages.size() - 1);
    }

    private void section(String title) {
        PageB p = currentPage();
        SectionB s = new SectionB();
        s.title = Brief.cut(title, Brief.TITLE_CUT);
        s.id = unique("section", slug(title, "section"));
        p.sections.add(s);
    }

    private SectionB currentSection() {
        PageB p = currentPage();
        if (p.sections.isEmpty()) {
            SectionB s = new SectionB();
            s.id = unique("section", "main");
            p.sections.add(s);
        }
        return p.sections.get(p.sections.size() - 1);
    }

    private void prose(String text, int no, String raw) {
        SectionB s = currentSection();
        if (full(s, no)) {
            return;
        }
        String cut = Brief.cut(text, Brief.TEXT_CUT);
        if (cut.length() < text.strip().length()) {
            finding(RmkCodes.TEXT_CUT, "text", no, "a prose line is cut at " + Brief.TEXT_CUT + " characters");
        }
        String id = unique("intent", slug(text, "text"));
        s.intents.add(new Brief.Intent(id, new Brief.Want("kind", null, "markdown"), List.of(), List.of(), List.of(), null, null, null, null, null, null, cut,
                null, source(no, raw), Map.of()));
    }

    private boolean full(SectionB s, int no) {
        if (s.intents.size() >= Brief.MAX_INTENTS_PER_SECTION) {
            finding(RmkCodes.TOO_MANY, "lines", no, "at most " + Brief.MAX_INTENTS_PER_SECTION + " panels in a section: the line is left out");
            return true;
        }
        return false;
    }

    private void item(String body, int no, String raw) {
        int colon = body.indexOf(':');
        if (colon < 0) {
            SectionB s = currentSection();
            if (full(s, no)) {
                return;
            }
            unreadable(s, "item", body, RmkCodes.MALFORMED_PHRASE, "a list line is - word: phrase", no, raw);
            return;
        }
        String word = body.substring(0, colon).strip().toLowerCase(Locale.ROOT);
        String phrase = body.substring(colon + 1).strip();
        if (word.equals("filter")) {
            filter(phrase, no);
            return;
        }
        SectionB s = currentSection();
        if (full(s, no)) {
            return;
        }
        if (word.equals("text")) {
            prose(phrase, no, raw);
            return;
        }
        if (word.startsWith("fragment ")) {
            fragment(s, word.substring(9).strip().replaceAll("^\"|\"$", ""), body.substring(colon + 1).strip(), no, raw);
            return;
        }
        Words.Visual v = Words.VISUALS.get(word);
        if (v == null) {
            unreadable(s, word, body, RmkCodes.UNKNOWN_WORD, "\"" + word + "\" is not a word of the passage grammar", no, raw);
            return;
        }
        Phrase p = new Phrase(vocab);
        Phrase.Result r = p.read(phrase);
        analytic(s, word, v, r, p, no, raw);
    }

    private void analytic(SectionB s, String word, Words.Visual v, Phrase.Result r, Phrase p, int no, String raw) {
        String id = unique("intent", r.title != null && !r.title.isBlank() ? slug(r.title, word) : slug(names(r), word));
        String shape = v.shape();
        if (r.top != null && shape.equals("comparison")) {
            shape = "ranking";
        }
        Brief.Order order = r.order;
        if (r.top != null && r.bottom && order == null && !r.measures.isEmpty()) {
            order = new Brief.Order(r.measures.get(0), "asc");
        }
        List<Brief.FieldRef> fields = new ArrayList<>();
        for (int k = 0; k < r.byFields.size(); k++) {
            fields.add(new Brief.FieldRef(Words.role(word, k), r.byFields.get(k)));
        }
        if (r.split != null || r.splitOpen) {
            fields.add(new Brief.FieldRef("split", r.split));
        }
        boolean empty = r.measures.isEmpty() && r.byFields.isEmpty() && r.split == null && !r.splitOpen;
        Brief.Want want = new Brief.Want(empty ? "unknown" : "analytic", shape, word);
        s.intents.add(new Brief.Intent(id, want, Collections.unmodifiableList(new ArrayList<>(r.measures)), fields, List.copyOf(r.filters), order, r.top,
                r.period, r.periodN, null,
                Brief.cut(r.title, Brief.TITLE_CUT), null, null, source(no, raw), Map.of()));
        for (Phrase.Problem pr : p.problems()) {
            problem(id, pr, no);
        }
    }

    private void fragment(SectionB s, String ref, String phrase, int no, String raw) {
        List<Vocabulary.Name> hits = vocab.exact(ref, List.of("fragment"));
        Phrase p = new Phrase(vocab);
        Phrase.Result r = p.read(phrase);
        String id = unique("intent", r.title != null ? slug(r.title, "fragment") : slug(ref, "fragment"));
        String frag = hits.size() == 1 ? hits.get(0).id() : null;
        List<Brief.FieldRef> fields = new ArrayList<>();
        for (String f : r.byFields) {
            fields.add(new Brief.FieldRef("axis", f));
        }
        if (r.split != null || r.splitOpen) {
            fields.add(new Brief.FieldRef("split", r.split));
        }
        s.intents.add(new Brief.Intent(id, new Brief.Want("fragment", null, null), Collections.unmodifiableList(new ArrayList<>(r.measures)), fields, List.copyOf(r.filters), r.order, r.top,
                r.period, r.periodN, new Brief.FragmentUse(frag, Map.of()), Brief.cut(r.title, Brief.TITLE_CUT), null, null, source(no, raw), Map.of()));
        if (frag == null) {
            Phrase.Problem pr = new Phrase.Problem(hits.isEmpty() ? RmkCodes.NAME_UNKNOWN : RmkCodes.NAME_TIE, ref,
                    hits.isEmpty() ? "no offered fragment has this name" : "two or more offered fragments match equally", candidates(hits), "fragment");
            problem(id, pr, no);
        }
        for (Phrase.Problem pr : p.problems()) {
            problem(id, pr, no);
        }
    }

    private void filter(String phrase, int no) {
        Phrase p = new Phrase(vocab);
        String field = p.fieldOnly(phrase);
        boolean fieldOpen = field == null && !p.problems().isEmpty();
        if (fieldOpen) {
            p.problems().set(0, p.problems().get(0).at("control"));
        }
        String rest = p.rest();
        String kind = "multi-select";
        String ctl = unique("control", "control-" + slug(phrase, "filter"));
        if (!rest.isEmpty()) {
            Matcher m = CONTROL_KIND.matcher(rest);
            if (m.matches() && Closed.CONTROL_KIND.contains(m.group(1).toLowerCase(Locale.ROOT))) {
                kind = m.group(1).toLowerCase(Locale.ROOT);
            } else {
                problem(ctl, new Phrase.Problem(RmkCodes.MALFORMED_PHRASE, rest, "a control kind is one of " + String.join(", ", Closed.CONTROL_KIND), List.of()), no);
                kind = null;
            }
        }
        for (Phrase.Problem pr : p.problems()) {
            problem(ctl, pr, no);
        }
        if ((field != null || fieldOpen) && kind != null) {
            PageB pg = sawPage && !pages.isEmpty() ? pages.get(pages.size() - 1) : null;
            controls.add(new Brief.Control(ctl, field, kind, pg == null ? "report" : "page", null, pg == null ? null : pg.id));
        }
    }

    private void unreadable(SectionB s, String word, String body, String code, String why, int no, String raw) {
        String id = unique("intent", slug(body, "line"));
        s.intents.add(new Brief.Intent(id, new Brief.Want("unknown", null, null), List.of(), List.of(), List.of(), null, null, null, null, null,
                null, Brief.cut(body, Brief.TEXT_CUT), null, source(no, raw), Map.of()));
        problem(id, new Phrase.Problem(code, body, why, List.of()), no);
    }

    // ---- results ----

    private void problem(String intent, Phrase.Problem p, int line) {
        findings.add(new Brief.Finding(p.code(), "line", "line " + line, Brief.cut(p.why(), 200)));
        int n = (int) questions.stream().filter(q -> q.intent().equals(intent)).count() + 1;
        questions.add(new Brief.Question(intent + "." + n, intent, Brief.cut(p.subject(), Brief.TITLE_CUT), p.slot(), p.code(), List.copyOf(p.candidates()),
                Brief.cut(p.why(), 200)));
    }

    private void finding(String code, String feature, int line, String message) {
        findings.add(new Brief.Finding(code, feature, "line " + line, message));
    }

    private static List<Brief.Candidate> candidates(List<Vocabulary.Name> hits) {
        List<Brief.Candidate> c = new ArrayList<>();
        for (Vocabulary.Name n : hits.subList(0, Math.min(3, hits.size()))) {
            c.add(new Brief.Candidate(n.id(), n.name(), n.kind()));
        }
        return c;
    }

    private Brief.Source source(int no, String raw) {
        return new Brief.Source(no, Canon.sha256(raw.strip().replaceAll("\\s+", " ")));
    }

    /** The first measure's and the first field's names as offered, for an id (an id is the slug of the title, else of measure and field). */
    private String names(Phrase.Result r) {
        String m = r.measures.stream().filter(x -> x != null).findFirst().map(vocab::nameOf).orElse("");
        String f = r.byFields.stream().filter(x -> x != null).findFirst().map(vocab::nameOf).orElse("");
        return m + " " + f;
    }

    /** A slug of the text, or the fallback; ids collide to {@code -2}, {@code -3} in reading order. */
    private String unique(String scope, String base) {
        String key = scope + ":" + base;
        int n = used.merge(key, 1, Integer::sum);
        return n == 1 ? base : base + "-" + n;
    }

    static String slug(String text, String fallback) {
        String s = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 40) {
            s = s.substring(0, 40).replaceAll("-+$", "");
        }
        return s.isEmpty() ? fallback : s;
    }

    /** Linked for tests: the visual words in a stable order. */
    static Map<String, Words.Visual> visuals() {
        return new LinkedHashMap<>(Words.VISUALS);
    }
}
