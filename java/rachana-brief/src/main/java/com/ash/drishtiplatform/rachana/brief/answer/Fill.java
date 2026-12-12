/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.answer;

import com.ash.drishtiplatform.rachana.brief.Brief;
import java.util.ArrayList;
import java.util.List;

/** Puts an answer into the open place its question names ({@code Question.slot}): the brief is a value, so this makes a new one. */
final class Fill {
    private Fill() {}

    static Brief into(Brief b, Brief.Question q, String id) {
        String[] slot = q.slot().split(":");
        int k = slot.length > 1 ? Integer.parseInt(slot[1]) : 0;
        switch (slot[0]) {
            case "model" -> {
                List<String> models = new ArrayList<>(b.models());
                if (k < models.size()) {
                    models.set(k, id);
                }
                return new Brief(b.brief(), b.origin(), models, b.theme(), b.controls(), b.pages(), b.questions(), b.findings(), null);
            }
            case "theme" -> {
                return new Brief(b.brief(), b.origin(), b.models(), id, b.controls(), b.pages(), b.questions(), b.findings(), null);
            }
            case "control" -> {
                List<Brief.Control> cs = new ArrayList<>();
                for (Brief.Control c : b.controls()) {
                    cs.add(c.id().equals(q.intent()) ? new Brief.Control(c.id(), id, c.kind(), c.scope(), c.defaultWindow(), c.page()) : c);
                }
                return new Brief(b.brief(), b.origin(), b.models(), b.theme(), cs, b.pages(), b.questions(), b.findings(), null);
            }
            default -> {
                List<Brief.Page> pages = new ArrayList<>();
                for (Brief.Page p : b.pages()) {
                    List<Brief.Section> sections = new ArrayList<>();
                    for (Brief.Section s : p.sections()) {
                        List<Brief.Intent> intents = new ArrayList<>();
                        for (Brief.Intent i : s.intents()) {
                            intents.add(i.id().equals(q.intent()) ? intent(i, slot[0], k, id) : i);
                        }
                        sections.add(new Brief.Section(s.id(), s.title(), intents, s.collapsed()));
                    }
                    pages.add(new Brief.Page(p.id(), p.title(), sections, p.args()));
                }
                return new Brief(b.brief(), b.origin(), b.models(), b.theme(), b.controls(), pages, b.questions(), b.findings(), null);
            }
        }
    }

    private static Brief.Intent intent(Brief.Intent i, String what, int k, String id) {
        List<String> measures = new ArrayList<>(i.measures());
        List<Brief.FieldRef> fields = new ArrayList<>(i.fields());
        List<Brief.Filter> filters = new ArrayList<>(i.filters());
        Brief.Order order = i.order();
        Brief.FragmentUse fragment = i.fragment();
        switch (what) {
            case "measure" -> measures.set(k, id);
            case "field" -> fields.set(k, new Brief.FieldRef(fields.get(k).role(), id));
            case "filter" -> filters.set(k, new Brief.Filter(id, filters.get(k).op(), filters.get(k).values()));
            case "order" -> order = new Brief.Order(id, order.dir());
            case "fragment" -> fragment = new Brief.FragmentUse(id, fragment.with());
            default -> throw new IllegalArgumentException("no slot " + what);
        }
        return new Brief.Intent(i.id(), i.want(), measures, fields, filters, order, i.top(), i.period(), i.periodN(), fragment, i.title(), i.text(), i.span(),
                i.source(), i.hints());
    }
}
