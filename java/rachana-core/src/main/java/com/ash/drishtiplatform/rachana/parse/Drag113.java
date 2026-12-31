/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.model.AppKeys113;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Drag and drop at level 1.13 (SPEC 2.21.9): {@code reorder}, {@code reparent} and {@code drag} on the panels that offer them, the
 * triggers {@code move}, {@code reorder} and {@code drop}, and the {@code event.} fields each carries. Keys only: a drop carries a key
 * and a type, never a row, and nothing moves until the host's data says so. {@code RCH-2338} for what cannot stand.
 */
public final class Drag113 {

    private Drag113() {}

    /** The level the gestures come with. */
    public static final String SINCE = "1.13";
    /** The panel keys of the gestures, in the order the view writes them. */
    public static final List<String> KEYS = List.of("reorder", "reparent", "drag");
    /** The triggers of the gestures. */
    public static final List<String> TRIGGERS = List.of("move", "reorder", "drop");
    /** The kinds that may be reordered. */
    static final Set<PanelKind> REORDER = com.ash.drishtiplatform.rachana.model.Ordered.set(PanelKind.TABLE, PanelKind.GRID, PanelKind.LADDER);
    /** The kinds that may offer a drag. */
    static final Set<PanelKind> DRAG = com.ash.drishtiplatform.rachana.model.Ordered.set(PanelKind.TABLE, PanelKind.GRID, PanelKind.LADDER, PanelKind.TREE, PanelKind.BOARD, PanelKind.LIVE);
    /** A drag type: {@code [a-z][a-z0-9-]{0,31}}. */
    static final Pattern TYPE = Pattern.compile("[a-z][a-z0-9-]{0,31}");
    /** The most types a drop accepts. */
    static final int ACCEPTS_MAX = 8;
    private static final Pattern EVENT = Pattern.compile("\\bevent\\.([A-Za-z_][A-Za-z0-9_]*)");

    /**
     * A panel's gestures, checked before the rest of the panel (one node, one code): false when one cannot stand (reported).
     * {@code root} is the Sutra (for a table's or ladder's row key: the key of the data entry its rows read).
     */
    static boolean panel(PanelKind kind, Map<String, PNode> m, PNode root, String level, Function<String, String> levelWords, Forms110.Report r) {
        boolean at113 = SutraBlocks.atLeast(level, SINCE);
        for (String k : KEYS) {
            if (m.get(k) != null && !at113) {
                r.problem("RCH-2008", "'" + k + "' (drag and drop) needs Rachana " + SINCE + "; " + levelWords.apply(SINCE), m.get(k));
                return false;
            }
        }
        PNode on = m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY);
        if (!at113) {
            if (on != null && on.isMap()) {
                for (String t : TRIGGERS) {
                    if (on.map().get(t) != null) {
                        r.problem("RCH-2008", "the trigger '" + t + "' (drag and drop) needs Rachana " + SINCE + "; " + levelWords.apply(SINCE), on.map().get(t));
                        return false;
                    }
                }
            }
            return true;
        }
        String code = AppKeys113.DRAG;
        PNode reorder = m.get("reorder");
        if (reorder != null && (!REORDER.contains(kind) || !(reorder.value() instanceof Boolean))) {
            r.problem(code, !REORDER.contains(kind) ? "reorder is offered by table, grid and ladder panels, not '" + kind.id() + "'" : "reorder is true or false", reorder);
            return false;
        }
        PNode reparent = m.get("reparent");
        if (reparent != null && (kind != PanelKind.TREE || m.get("parent") == null || !(reparent.value() instanceof Boolean))) {
            r.problem(code, kind != PanelKind.TREE ? "reparent is offered by tree panels, not '" + kind.id() + "'"
                    : m.get("parent") == null ? "reparent moves a node under another parent: the tree says parent (a tree by path has no parent to change)"
                    : "reparent is true or false", reparent);
            return false;
        }
        PNode drag = m.get("drag");
        if (drag != null) {
            if (!DRAG.contains(kind)) {
                r.problem(code, "drag is offered by table, grid, ladder, tree, board and live panels, not '" + kind.id() + "'", drag);
                return false;
            }
            if (!drag.isMap() || drag.map().get("as") == null || drag.map().size() != 1) {
                r.problem(code, "drag says what is dragged: drag: { as: <type> }", drag);
                return false;
            }
            PNode as = drag.map().get("as");
            if (as.text() == null || !TYPE.matcher(as.text()).matches()) {
                r.problem(code, "a drag type is a name of lower-case letters, digits and - (at most 32), not '" + as.text() + "'", as);
                return false;
            }
            if (!rowKey(kind, m, root)) {
                r.problem(code, "a drag carries the row's key: the panel needs a row key (rowKey, the tree's node, or a key on the data entry its rows read)", drag);
                return false;
            }
        }
        if (on == null || !on.isMap()) {
            return true;
        }
        for (String t : TRIGGERS) {
            PNode list = on.map().get(t);
            if (list == null) {
                continue;
            }
            boolean offered = switch (t) {
                case "move" -> kind == PanelKind.BOARD || kind == PanelKind.TREE && reparent != null && Boolean.TRUE.equals(reparent.value());
                case "reorder" -> reorder != null && Boolean.TRUE.equals(reorder.value());
                default -> true;
            };
            if (!offered) {
                r.problem(code, switch (t) {
                    case "move" -> "move is fired by a board, or by a tree with reparent: true";
                    default -> "reorder is fired by a panel that says reorder: true";
                }, list);
                return false;
            }
            PNode effects = list;
            if ("drop".equals(t)) {
                if (!list.isMap()) {
                    r.problem(code, "drop says what it accepts and what it does: drop: { accepts: [ <type>, ... ], do: [ effects ] }", list);
                    return false;
                }
                for (String k : list.map().keySet()) {
                    if (!"accepts".equals(k) && !"do".equals(k)) {
                        r.problem(code, "drop takes accepts and do, not '" + k + "'", list.map().get(k));
                        return false;
                    }
                }
                PNode accepts = list.map().get("accepts");
                if (accepts == null || !accepts.isList() || accepts.list().isEmpty() || accepts.list().size() > ACCEPTS_MAX) {
                    r.problem(code, "accepts lists 1 to " + ACCEPTS_MAX + " drag types", accepts == null ? list : accepts);
                    return false;
                }
                for (PNode a : accepts.list()) {
                    if (a.text() == null || !TYPE.matcher(a.text()).matches()) {
                        r.problem(code, "a drag type is a name of lower-case letters, digits and - (at most 32)", a);
                        return false;
                    }
                }
                effects = list.map().get("do");
                if (effects == null) {
                    r.problem(code, "a drop says what it does: do: [ effects ]", list);
                    return false;
                }
            }
            Set<String> fields = fields(t, kind);
            PNode bad = reads(effects, fields);
            if (bad != null) {
                r.problem(code, t + " carries event." + String.join(", event.", fields) + ": '" + bad.text() + "' reads another field", bad);
                return false;
            }
        }
        return true;
    }

    /** The {@code event.} fields trigger {@code t} carries on a panel of {@code kind}. */
    static Set<String> fields(String t, PanelKind kind) {
        return switch (t) {
            case "move" -> kind == PanelKind.BOARD ? com.ash.drishtiplatform.rachana.model.Ordered.set("key", "from", "to", "lane", "before")
                    : com.ash.drishtiplatform.rachana.model.Ordered.set("key", "parent", "before");
            case "reorder" -> com.ash.drishtiplatform.rachana.model.Ordered.set("key", "before");
            default -> com.ash.drishtiplatform.rachana.model.Ordered.set("type", "key", "at");
        };
    }

    /** The first scalar under {@code n} that reads an {@code event.} field not in {@code fields}, or null. */
    private static PNode reads(PNode n, Set<String> fields) {
        if (n == null) {
            return null;
        }
        if (n.isMap()) {
            for (PNode v : n.map().values()) {
                PNode b = reads(v, fields);
                if (b != null) {
                    return b;
                }
            }
        } else if (n.isList()) {
            for (PNode v : n.list()) {
                PNode b = reads(v, fields);
                if (b != null) {
                    return b;
                }
            }
        } else if (n.text() != null) {
            Matcher x = EVENT.matcher(n.text());
            while (x.find()) {
                if (!fields.contains(x.group(1))) {
                    return n;
                }
            }
        }
        return null;
    }

    /** Whether the panel's rows have a key: {@code rowKey}, a tree's {@code node}, or a key on the {@code data:} entry its rows read. */
    private static boolean rowKey(PanelKind kind, Map<String, PNode> m, PNode root) {
        if (m.get("rowKey") != null || kind == PanelKind.TREE && m.get("node") != null) {
            return true;
        }
        String rows = m.get("rows") == null ? null : m.get("rows").text();
        if (rows == null || !rows.startsWith("$.") || root == null || !root.isMap() || root.map().get("data") == null || !root.map().get("data").isMap()) {
            return false;
        }
        PNode entry = root.map().get("data").map().get(rows.substring(2));
        return entry != null && entry.isMap() && entry.map().get("key") != null;
    }

    /** The drop's list of effects, as the effect reader reads a trigger's list: {@code do} of {@code drop: {accepts, do}}. */
    static PNode list(String trigger, PNode value) {
        return "drop".equals(trigger) && value.isMap() && value.map().get("do") != null ? value.map().get("do") : value;
    }

    /** The compiled gestures of a panel, put into its options: {@code reorder}, {@code reparent} (when true), {@code drag}, {@code drop}. */
    static void options(Map<String, PNode> m, Map<String, Object> options) {
        for (String k : List.of("reorder", "reparent")) {
            if (m.get(k) != null && Boolean.TRUE.equals(m.get(k).value())) {
                options.put(k, true);
            }
        }
        if (m.get("drag") != null) {
            options.put("drag", Map.of("as", m.get("drag").map().get("as").text()));
        }
        PNode on = m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY);
        if (on != null && on.isMap() && on.map().get("drop") != null && on.map().get("drop").isMap()) {
            Map<String, Object> drop = new LinkedHashMap<>();
            drop.put("accepts", on.map().get("drop").map().get("accepts").list().stream().map(PNode::text).toList());
            options.put("drop", drop);
        }
    }
}
