/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a composition into ops over an existing Sutra text: what the passage added, changed or dropped, as {@link Op}s that touch only their own lines.
 * A panel carries its paragraph digest and the fingerprint of its body in {@code doc.passage}: a paragraph that did not change leaves its panel alone; one that
 * changed replaces the panel only when the canvas has not changed it; a panel changed on the canvas is kept ("keep mine") unless the person takes the passage's
 * (an id in {@code take}). Panels and keys the passage does not own are never touched. Never serializes over the existing text.
 */
final class Differ {

    /** A panel the passage and the canvas both changed: {@code mine} is kept unless taken. */
    record Conflict(String panel, String message) {}

    record Result(List<Op> ops, List<Conflict> conflicts, List<Brief.Finding> findings, String refusal) {
        static Result refused(String why) {
            return new Result(List.of(), List.of(), List.of(), why);
        }
    }

    private final Composition c;
    private final Set<String> take;
    private final Set<String> intents;
    private final List<Op> ops = new ArrayList<>();
    private final List<Conflict> conflicts = new ArrayList<>();
    private final List<Brief.Finding> findings = new ArrayList<>();

    private Differ(Composition c, Set<String> take, Set<String> intents) {
        this.c = c;
        this.take = take;
        this.intents = intents;
    }

    /**
     * @param text the existing Sutra text (not empty)
     * @param take panel ids whose passage version replaces the canvas's
     * @param intents every panel id the brief still has (a panel of the passage not among them is dropped)
     */
    static Result diff(String text, Composition c, Set<String> take, Set<String> intents) {
        List<PositionalYamlReader.Issue> issues = new ArrayList<>();
        PNode root;
        try {
            root = new PositionalYamlReader().read(text, issues);
        } catch (com.ash.drishtiplatform.rachana.parse.YamlSyntaxException e) {
            return Result.refused("the text does not read as a Sutra (" + e.getMessage() + "): mend it in Advanced, or take the passage to start again");
        }
        if (!issues.isEmpty() || root == null || !root.isMap()) {
            String where = issues.isEmpty() ? "" : " (line " + issues.get(0).line() + ": " + issues.get(0).message() + ")";
            return Result.refused("the text does not read as a Sutra" + where + ": mend it in Advanced, or take the passage to start again");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> doc = (Map<String, Object>) root.plain();
        return new Differ(c, take, intents).run(doc);
    }

    @SuppressWarnings("unchecked")
    private Result run(Map<String, Object> doc) {
        if (!level17(doc.get("rachana"))) {
            return Result.refused("this Sutra is at language level " + doc.get("rachana") + "; a passage composes the analytic profile, which needs 1.7: take the passage to start again");
        }
        if (doc.containsKey("panels")) {
            return Result.refused("this Sutra has a top-level panels: list; a passage composes into pages: (the analytic profile): edit it in Advanced, or take the passage");
        }
        Object model = doc.get("model");
        Object want = c.doc().get("model");
        if (model == null && want != null) {
            ops.add(Op.setKey("", "model", want));
        } else if (model != null && want != null && !model.toString().equals(want.toString())) {
            return Result.refused("this Sutra reads the model " + model + " and the passage reads " + want + ": take the passage to start again");
        }
        if (!doc.containsKey("theme") && c.doc().get("theme") != null) {
            ops.add(Op.setKey("", "theme", c.doc().get("theme")));
        }
        boolean sectionsOk = sections(doc);
        libraries(doc);
        controls(doc);
        List<Object> pages = doc.get("pages") instanceof List<?> l ? (List<Object>) l : null;
        List<Object> wantPages = (List<Object>) c.doc().get("pages");
        if (pages == null) {
            ops.add(Op.setKey("", "pages", sectionsOk ? wantPages : stripSections(wantPages)));
            return new Result(ops, conflicts, findings, null);
        }
        List<String> pageIds = new ArrayList<>();
        for (Object p : pages) {
            pageIds.add(p instanceof Map<?, ?> m && m.get("id") != null ? m.get("id").toString() : "");
        }
        for (Object wp : wantPages) {
            Map<String, Object> wantPage = (Map<String, Object>) wp;
            String id = (String) wantPage.get("id");
            int at = pageIds.indexOf(id);
            if (at < 0) {
                ops.add(Op.insertItem("pages", pages.size(), sectionsOk ? wantPage : stripSections(List.of(wantPage)).get(0)));
                pages.add(wantPage);
                pageIds.add(id);
            } else {
                page("pages[" + at + "]", (Map<String, Object>) pages.get(at), wantPage, doc, sectionsOk);
            }
        }
        return new Result(ops, conflicts, findings, null);
    }

    private static boolean level17(Object v) {
        if (v == null) {
            return false;
        }
        String[] parts = v.toString().split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return major > 1 || major == 1 && minor >= 7;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private void libraries(Map<String, Object> doc) {
        if (!(c.doc().get("libraries") instanceof List<?> want)) {
            return;
        }
        if (!(doc.get("libraries") instanceof List<?> have)) {
            ops.add(Op.setKey("", "libraries", want));
            return;
        }
        int n = have.size();
        for (Object l : want) {
            if (!have.contains(l)) {
                ops.add(Op.insertItem("libraries", n++, l));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void controls(Map<String, Object> doc) {
        if (c.controls().isEmpty()) {
            return;
        }
        List<Object> have = doc.get("controls") instanceof List<?> l ? (List<Object>) l : null;
        if (have == null) {
            ops.add(Op.setKey("", "controls", new ArrayList<Object>(c.controls().values())));
            return;
        }
        List<String> ids = new ArrayList<>();
        have.forEach(h -> ids.add(h instanceof Map<?, ?> m ? String.valueOf(m.get("id")) : ""));
        for (Map<String, Object> ctl : c.controls().values()) {
            if (!ids.contains(ctl.get("id"))) {
                ops.add(Op.insertItem("controls", ids.size(), ctl));
                ids.add((String) ctl.get("id"));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void page(String path, Map<String, Object> have, Map<String, Object> want, Map<String, Object> doc, boolean sectionsOk) {
        List<Object> list = have.get("panels") instanceof List<?> l ? (List<Object>) l : null;
        List<Object> wantList = (List<Object>) want.get("panels");
        if (list == null) {
            List<Object> fresh = new ArrayList<>();
            for (Object w : wantList) {
                fresh.add(sectionsOk ? w : withoutSection((Map<String, Object>) w));
            }
            if (!fresh.isEmpty()) {
                ops.add(Op.setKey(path, "panels", fresh));
            }
            return;
        }
        String pp = path + ".panels";
        List<String> ids = new ArrayList<>();
        list.forEach(p -> ids.add(p instanceof Map<?, ?> m ? String.valueOf(m.get("id")) : ""));
        List<String> composedIds = new ArrayList<>();
        for (Object w : wantList) {
            composedIds.add((String) ((Map<String, Object>) w).get("id"));
        }
        for (int k = 0; k < wantList.size(); k++) {
            Map<String, Object> wantPanel = (Map<String, Object>) wantList.get(k);
            String id = (String) wantPanel.get("id");
            Object value = sectionsOk ? wantPanel : withoutSection(wantPanel);
            int at = ids.indexOf(id);
            if (at < 0) {
                Where there = elsewhere(doc, have, id);
                if (there != null) {                                    // the paragraph moved to another page
                    Map<String, Object> theirs = there.panel();
                    if (passage(theirs) != null && (unchanged(theirs) || take.contains(id))) {
                        ops.add(Op.removeItem(there.path(), there.at()));
                        there.list().remove(there.at());
                        int pos = ids.size();
                        ops.add(Op.insertItem(pp, pos, value));
                        ids.add(pos, id);
                        list.add(pos, value);
                    } else {
                        conflicts.add(new Conflict(id, "the paragraph of " + id + " moved to another page but the panel was changed on the canvas, or is not the passage's: kept where it is (keep mine, or take the passage to move it)"));
                    }
                    continue;
                }
                int pos = ids.size();
                for (int j = k + 1; j < composedIds.size() && pos == ids.size(); j++) {
                    int later = ids.indexOf(composedIds.get(j));
                    if (later >= 0) {
                        pos = later;
                    }
                }
                for (int j = k - 1; j >= 0; j--) {
                    int before = ids.indexOf(composedIds.get(j));
                    if (before >= 0) {
                        pos = before + 1;
                        break;
                    }
                }
                ops.add(Op.insertItem(pp, pos, value));
                ids.add(pos, id);
                list.add(pos, value);
                continue;
            }
            replaceIfNeeded(pp, at, (Map<String, Object>) list.get(at), wantPanel, value);
        }
        reorder(pp, ids, list, composedIds);
        for (int at = ids.size() - 1; at >= 0; at--) {                 // a panel of the passage whose paragraph is gone
            Object p = list.get(at);
            if (p instanceof Map<?, ?> m && passage(m) != null && !intents.contains(ids.get(at))) {
                @SuppressWarnings("unchecked")
                Map<String, Object> mine = (Map<String, Object>) m;
                if (unchanged(mine) || take.contains(ids.get(at))) {
                    ops.add(Op.removeItem(pp, at));
                } else {
                    conflicts.add(new Conflict(ids.get(at), "the paragraph of " + ids.get(at) + " is gone but the panel was changed on the canvas: kept"));
                }
            }
        }
    }

    /** The passage's panels in the order of the passage: the places they occupy are kept and each is given the one the passage puts there (moveItem; others stay). */
    private void reorder(String pp, List<String> ids, List<Object> list, List<String> composedIds) {
        List<String> order = new ArrayList<>();
        composedIds.forEach(x -> {
            if (ids.contains(x)) {
                order.add(x);
            }
        });
        for (int i = 0; i < order.size(); i++) {
            List<Integer> slots = new ArrayList<>();
            for (int x = 0; x < ids.size(); x++) {
                if (order.contains(ids.get(x))) {
                    slots.add(x);
                }
            }
            int from = ids.indexOf(order.get(i));
            int to = slots.get(i);
            if (from != to) {
                ops.add(Op.moveItem(pp, from, to));
                ids.add(to, ids.remove(from));
                list.add(to, list.remove(from));
            }
        }
    }

    private void replaceIfNeeded(String pp, int at, Map<String, Object> have, Map<String, Object> wantPanel, Object value) {
        String id = (String) wantPanel.get("id");
        Map<?, ?> passage = passage(have);
        Map<?, ?> wantPassage = passage(wantPanel);
        boolean same = passage != null && eq(passage.get("digest"), wantPassage.get("digest")) && eq(passage.get("body"), wantPassage.get("body"))
                && Boolean.TRUE.equals(passage.get("inferred")) == Boolean.TRUE.equals(wantPassage.get("inferred"));
        boolean mineIntact = passage != null && unchanged(have);
        if (passage == null) {                                          // a panel the passage does not own has this id
            if (take.contains(id)) {
                replace(pp, at, value);
            } else {
                conflicts.add(new Conflict(id, "a panel written by hand has the id " + id + ": kept"));
            }
        } else if (mineIntact) {
            if (!same) {
                replace(pp, at, value);
            }
        } else if (take.contains(id)) {
            replace(pp, at, value);
        } else if (!(eq(passage.get("digest"), wantPassage.get("digest")) && eq(passage.get("body"), wantPassage.get("body")))) {
            conflicts.add(new Conflict(id, RmkCodes.ALL.get(RmkCodes.PANEL_CHANGED) + ": " + id + " (keep mine, or take the passage)"));
        }
    }

    private void replace(String pp, int at, Object value) {
        ops.add(Op.removeItem(pp, at));
        ops.add(Op.insertItem(pp, at, value));
    }

    private static boolean eq(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    private static Map<?, ?> passage(Map<?, ?> panel) {
        return panel.get("doc") instanceof Map<?, ?> d && d.get("passage") instanceof Map<?, ?> p ? p : null;
    }

    /** True when the panel is as the passage left it (its body still hashes to the fingerprint in its doc). */
    @SuppressWarnings("unchecked")
    private static boolean unchanged(Map<String, Object> panel) {
        Map<?, ?> p = passage(panel);
        return p != null && p.get("body") != null && p.get("body").equals(PanelHash.of(panel));
    }

    /** Where a panel is on another page: the path of its list, its place in it, the live list and the panel. */
    private record Where(String path, int at, List<Object> list, Map<String, Object> panel) {}

    @SuppressWarnings("unchecked")
    private Where elsewhere(Map<String, Object> doc, Map<String, Object> page, String id) {
        if (doc.get("pages") instanceof List<?> pages) {
            for (int pi = 0; pi < pages.size(); pi++) {
                Object p = pages.get(pi);
                if (p != page && p instanceof Map<?, ?> m && m.get("panels") instanceof List<?> l) {
                    for (int k = 0; k < l.size(); k++) {
                        if (l.get(k) instanceof Map<?, ?> pm && id.equals(pm.get("id"))) {
                            return new Where("pages[" + pi + "].panels", k, (List<Object>) l, (Map<String, Object>) pm);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Adds the sections the passage names to the document's {@code layout.sections}; false when the layout is written in a way that cannot take them. */
    @SuppressWarnings("unchecked")
    private boolean sections(Map<String, Object> doc) {
        Object wl = c.doc().get("layout");
        if (!(wl instanceof Map<?, ?> wm) || !(wm.get("sections") instanceof List<?> wantSections)) {
            return true;
        }
        Object hl = doc.get("layout");
        if (hl == null) {
            ops.add(Op.setKey("", "layout", wl));
            return true;
        }
        if (!(hl instanceof Map<?, ?> hm) || hm.containsKey("sections") && !(hm.get("sections") instanceof List<?>)) {
            findings.add(new Brief.Finding(RmkCodes.LEFT_OUT, "layout", "layout", "the layout is written in a way that cannot take sections; the sections of the passage are not added"));
            return false;
        }
        if (!(hm.get("sections") instanceof List<?> haveSections)) {
            ops.add(Op.setKey("layout", "sections", wantSections));
            return true;
        }
        List<String> ids = new ArrayList<>();
        haveSections.forEach(s -> ids.add(s instanceof Map<?, ?> m ? String.valueOf(m.get("id")) : ""));
        for (Object s : wantSections) {
            String id = String.valueOf(((Map<String, Object>) s).get("id"));
            if (!ids.contains(id)) {
                ops.add(Op.insertItem("layout.sections", ids.size(), s));
                ids.add(id);
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> stripSections(List<Object> pages) {
        List<Object> out = new ArrayList<>();
        for (Object p : pages) {
            Map<String, Object> page = new LinkedHashMap<>((Map<String, Object>) p);
            List<Object> panels = new ArrayList<>();
            for (Object x : (List<Object>) page.get("panels")) {
                panels.add(withoutSection((Map<String, Object>) x));
            }
            page.put("panels", panels);
            out.add(page);
        }
        return out;
    }

    private static Object withoutSection(Map<String, Object> panel) {
        Map<String, Object> m = new LinkedHashMap<>(panel);
        m.remove("section");
        return m;
    }
}
