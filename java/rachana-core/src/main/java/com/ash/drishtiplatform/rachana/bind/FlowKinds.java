/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The dataset kinds of language 1.3 (ViewModel contract 1.4; SPEC 2.3 "Since 1.3"): {@code spans}, {@code sequence}, {@code thread} and
 * {@code board}. Each names a dataset and its fields; the painter draws the rows. A field named that the dataset lacks is {@code RCH-2029}
 * at bind. The Sutra's option names differ from the data's where a panel key would clash: {@code rowKey} is {@code id}, {@code category} is
 * {@code kind}, {@code message} is {@code body}, {@code card} is {@code title}, {@code stages} is {@code columns}. Stateless.
 */
final class FlowKinds {

    /** The options of these kinds that name list fields: the dataset keeps a list of text in them. */
    static final Set<String> LIST_FIELD_OPTIONS = com.ash.drishtiplatform.rachana.model.Ordered.set("labels", "chips");

    private final Binder binder;

    FlowKinds(Binder binder) {
        this.binder = binder;
    }

    PanelData bind(Panel p, String name, ViewModel.Dataset ds, BindContext c) {
        Fields f = new Fields(p, ds);
        return switch (p.kind()) {
            case SPANS -> new PanelData.SpansData(name, f.one("rowKey"), f.one("start"), f.opt("end"), f.opt("parent"), f.one("label"), f.opt("status"),
                    f.opt("category"), f.opt("after"), f.word("mode", "tree"), measures(p, f), tones(p, "tones"));
            case SEQUENCE -> new PanelData.SequenceData(name, f.one("rowKey"), f.one("from"), f.opt("to"), f.one("at"), f.one("label"), f.opt("category"),
                    f.opt("status"), f.opt("critical"), f.word("axis", "time"), participants(p, c), statuses(p));
            case THREAD -> new PanelData.ThreadData(name, f.one("rowKey"), f.one("author"), f.one("at"), f.one("message"), f.opt("thread"), f.opt("role"),
                    f.opt("state"), f.opt("labels"), f.word("markup", "plain"), states(p));
            case BOARD -> new PanelData.BoardData(name, f.one("rowKey"), f.one("column"), f.one("card"), columns(p), f.opt("lane"), f.list("chips"),
                    f.opt("measure"), p.options().get("fmt") instanceof String s ? s : null, counts(p, c));
            default -> throw new IllegalArgumentException("not a flow panel: " + p.kind().id());
        };
    }

    /** Whether {@code kind} is one of the four. */
    static boolean is(com.ash.drishtiplatform.rachana.model.PanelKind kind) {
        return kind == com.ash.drishtiplatform.rachana.model.PanelKind.SPANS || kind == com.ash.drishtiplatform.rachana.model.PanelKind.SEQUENCE
                || kind == com.ash.drishtiplatform.rachana.model.PanelKind.THREAD || kind == com.ash.drishtiplatform.rachana.model.PanelKind.BOARD;
    }

    /** The panel's options read as field names, checked against the dataset. */
    private static final class Fields {
        final Panel p;
        final Set<String> have = new LinkedHashSet<>();

        Fields(Panel p, ViewModel.Dataset ds) {
            this.p = p;
            if (ds.fields() != null) {
                ds.fields().forEach(f -> have.add(f.name()));
            }
        }

        String opt(String option) {
            Object v = p.options().get(option);
            if (v == null) {
                return null;
            }
            return check(option, String.valueOf(v));
        }

        String one(String option) {
            String v = opt(option);
            if (v == null) {
                throw new IllegalArgumentException("RCH-2022 '" + p.kind().id() + "' panel '" + p.id() + "' needs option '" + option + "'");
            }
            return v;
        }

        List<String> list(String option) {
            Object v = p.options().get(option);
            List<String> out = new ArrayList<>();
            if (v instanceof String s) {
                out.add(check(option, s));
            } else if (v instanceof List<?> l) {
                l.forEach(x -> out.add(check(option, String.valueOf(x))));
            }
            return out.isEmpty() ? null : out;
        }

        String word(String option, String fallback) {
            return p.options().get(option) instanceof String s ? s : fallback;
        }

        private String check(String option, String field) {
            if (!have.isEmpty() && !have.contains(field)) {
                throw new IllegalArgumentException("RCH-2029 option '" + option + "' of '" + p.kind().id() + "' panel '" + p.id() + "' names '" + field
                        + "', which is not a field of the rows (they have " + String.join(", ", have) + ")");
            }
            return field;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<PanelData.SpanMeasure> measures(Panel p, Fields f) {
        if (!(p.options().get("measures") instanceof List<?> l)) {
            return null;
        }
        List<PanelData.SpanMeasure> out = new ArrayList<>();
        for (Object o : l) {
            Map<String, Object> m = (Map<String, Object>) o;
            out.add(new PanelData.SpanMeasure(f.check("measures", String.valueOf(m.get("field"))), text(m.get("label")), text(m.get("fmt")),
                    m.get("additive") instanceof Boolean b ? b : null));
        }
        return out.isEmpty() ? null : out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> tones(Panel p, String option) {
        if (!(p.options().get(option) instanceof Map<?, ?> m) || m.isEmpty()) {
            return null;
        }
        Map<String, String> out = new LinkedHashMap<>();
        ((Map<String, Object>) m).forEach((k, v) -> out.put(k, String.valueOf(v)));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, PanelData.WordStyle> statuses(Panel p) {
        if (!(p.options().get("statuses") instanceof Map<?, ?> m) || m.isEmpty()) {
            return null;
        }
        Map<String, PanelData.WordStyle> out = new LinkedHashMap<>();
        ((Map<String, Object>) m).forEach((k, v) -> {
            Map<String, Object> s = v instanceof Map<?, ?> x ? (Map<String, Object>) x : Map.of();
            out.put(k, new PanelData.WordStyle(text(s.get("label")), text(s.get("tone")), text(s.get("line")), text(s.get("end"))));
        });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, PanelData.ThreadState> states(Panel p) {
        if (!(p.options().get("states") instanceof Map<?, ?> m) || m.isEmpty()) {
            return null;
        }
        Map<String, PanelData.ThreadState> out = new LinkedHashMap<>();
        ((Map<String, Object>) m).forEach((k, v) -> {
            Map<String, Object> s = v instanceof Map<?, ?> x ? (Map<String, Object>) x : Map.of();
            out.put(k, new PanelData.ThreadState(text(s.get("label")), text(s.get("tone"))));
        });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<PanelData.BoardColumn> columns(Panel p) {
        List<PanelData.BoardColumn> out = new ArrayList<>();
        if (p.options().get("stages") instanceof List<?> l) {
            for (Object o : l) {
                Map<String, Object> m = (Map<String, Object>) o;
                out.add(new PanelData.BoardColumn(String.valueOf(m.get("value")), text(m.get("label"))));
            }
        }
        return out;
    }

    /** The second dataset of {@code participants:} (a {@code data:} entry's rows): its fields are read from the rows. */
    @SuppressWarnings("unchecked")
    private PanelData.Participants participants(Panel p, BindContext c) {
        if (!(p.options().get("participants") instanceof Map<?, ?> raw)) {
            return null;
        }
        Map<String, Object> m = (Map<String, Object>) raw;
        String name = second(p, "participants", m, c);
        Set<String> have = c.datasets().get(name).fields() == null ? Set.of() : fieldNames(c.datasets().get(name));
        return new PanelData.Participants(name, field(p, "participants", m, "id", have), field(p, "participants", m, "label", have),
                m.get("group") == null ? null : field(p, "participants", m, "group", have));
    }

    @SuppressWarnings("unchecked")
    private PanelData.BoardCounts counts(Panel p, BindContext c) {
        if (!(p.options().get("counts") instanceof Map<?, ?> raw)) {
            return null;
        }
        Map<String, Object> m = (Map<String, Object>) raw;
        String name = second(p, "counts", m, c);
        Set<String> have = c.datasets().get(name).fields() == null ? Set.of() : fieldNames(c.datasets().get(name));
        return new PanelData.BoardCounts(name, field(p, "counts", m, "column", have), field(p, "counts", m, "count", have),
                m.get("lane") == null ? null : field(p, "counts", m, "lane", have));
    }

    private static Set<String> fieldNames(ViewModel.Dataset ds) {
        Set<String> out = new LinkedHashSet<>();
        ds.fields().forEach(f -> out.add(f.name()));
        return out;
    }

    private static String field(Panel p, String option, Map<String, Object> m, String key, Set<String> have) {
        Object v = m.get(key);
        if (v == null) {
            throw new IllegalArgumentException("RCH-2022 option '" + option + "' of '" + p.kind().id() + "' panel '" + p.id() + "' needs '" + key + "'");
        }
        if (!have.isEmpty() && !have.contains(String.valueOf(v))) {
            throw new IllegalArgumentException("RCH-2029 '" + option + "." + key + "' of '" + p.kind().id() + "' panel '" + p.id() + "' names '" + v
                    + "', which is not a field of its rows (they have " + String.join(", ", have) + ")");
        }
        return String.valueOf(v);
    }

    /** The second dataset: named after the panel and the option, its rows the entry {@code rows:} reads. */
    private String second(Panel p, String option, Map<String, Object> m, BindContext c) {
        String name = p.id() + "." + option;
        if (!c.datasets().containsKey(name)) {
            if (!(m.get("rows") instanceof String rows)) {
                throw new IllegalArgumentException("RCH-2022 option '" + option + "' of '" + p.kind().id() + "' panel '" + p.id()
                        + "' needs 'rows' (an entry of data:)");
            }
            Node all = binder.eval(rows, c.eval()) instanceof Node n ? n : Node.missing();
            c.datasets().put(name, DatasetBinder.inferred(all, name));
        }
        return name;
    }

    private static String text(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
