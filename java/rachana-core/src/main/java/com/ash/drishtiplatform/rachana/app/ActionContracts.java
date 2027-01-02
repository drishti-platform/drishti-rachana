/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The action contracts a host's {@code ActionResolver} hands a compile (SPEC 2.18.9, action-contract.schema.json): by name, each with its
 * mode, inputs, output, permission, confirmation words and approval. The host's own manifest format declares them; Rachana reads only this
 * shape ({@code contracts: [ ... ]}, the fixture form of the conformance cases). A contract that does not read is left out: the host checks
 * its own manifests.
 */
public final class ActionContracts {

    /** The file a host's contracts are read from in a conformance case (CONFORMANCE 5.17). */
    public static final String FILE = "actions.yaml";


    /**
     * One input of a contract: {@code type} one of {@link #INPUT_TYPES} (and from level 1.13 {@code secret}, {@code file}, {@code records});
     * {@code values}, {@code min}, {@code max} as written, or null; {@code of} the fields of each record ({@code records} only, SPEC 2.21.1)
     * and {@code from} the upload contracts whose handles a {@code file} input accepts, or null.
     */
    public record Input(String type, boolean required, List<String> values, Double min, Double max, Map<String, Input> of, List<String> from) {

        /** An input of level 1.10 to 1.12: no {@code of}, no {@code from}. */
        public Input(String type, boolean required, List<String> values, Double min, Double max) {
            this(type, required, values, min, max, null, null);
        }

        /** The same input read as another type (the narrowing of SPEC 2.21.1: {@code secret} read as {@code text}). */
        Input as(String newType) {
            return new Input(newType, required, values, min, max, of, from);
        }
    }

    /** A notice kind the host publishes (SPEC 2.21.1, 2.21.5): its dotted name, title, fields (name to type) and permission, or null. */
    public record Notice(String kind, String title, Map<String, String> fields, String requires) {}

    /**
     * What level 1.13 adds to a contract (SPEC 2.21.1), each null or false where not written: {@code changes} (a job: {@code true} unless
     * written {@code false}), {@code watch}, {@code cancel} and {@code result} (a job), {@code accept}, {@code maxBytes}, {@code maxFiles} (an
     * upload), {@code partial} (beside a {@code records} input), {@code once} (a write whose value the host shows once, 2.21.3).
     */
    public record More(boolean changes, String watch, String cancel, String result, List<String> accept, Long maxBytes, Long maxFiles, boolean partial,
            boolean once) {
        /** A contract of level 1.10 to 1.12. */
        public static final More NONE = new More(true, null, null, null, null, null, null, false, false);
    }

    /**
     * One contract.
     *
     * @param name the dotted name {@code host:}, {@code form.action}, {@code flow.action} and {@code what-if} write
     * @param mode {@code write} or {@code compute}
     * @param input the inputs by name, in written order
     * @param outputAs {@code rows} or {@code record} ({@code compute} only), or null
     * @param output the answer's columns by name and type ({@code compute} only), or null when the contract gives none
     * @param approval {@code none}, {@code four-eyes} or a policy name ({@code write} only), or null
     */
    public record Contract(String name, String mode, String label, Map<String, Input> input, String outputAs, Map<String, String> output,
            String requires, String confirm, String approval, More more) {

        /** A contract of level 1.10 to 1.12. */
        public Contract(String name, String mode, String label, Map<String, Input> input, String outputAs, Map<String, String> output,
                String requires, String confirm, String approval) {
            this(name, mode, label, input, outputAs, output, requires, confirm, approval, More.NONE);
        }

        /** Whether the action changes data ({@code mode: write}). */
        public boolean write() {
            return "write".equals(mode);
        }

        /** Whether the action works a result out without changing data ({@code mode: compute}). */
        public boolean compute() {
            return "compute".equals(mode);
        }

        /** A job (level 1.13, SPEC 2.21.2). */
        public boolean job() {
            return "job".equals(mode);
        }

        /** An upload door (level 1.13, SPEC 2.21.4). */
        public boolean upload() {
            return "upload".equals(mode);
        }

        /** True when an input is of {@code type}. */
        public boolean hasInput(String type) {
            return input.values().stream().anyMatch(i -> type.equals(i.type()));
        }

        /** The names of its inputs of {@code type}, in written order. */
        public List<String> inputsOf(String type) {
            List<String> out = new ArrayList<>();
            input.forEach((k, i) -> {
                if (type.equals(i.type())) {
                    out.add(k);
                }
            });
            return out;
        }
    }

    /** The input types (SPEC 2.18.9). */
    public static final List<String> INPUT_TYPES = List.of("text", "integer", "number", "boolean", "date", "list", "record");

    private final Map<String, Contract> byName;
    private final Map<String, Notice> notices;

    private ActionContracts(Map<String, Contract> byName, Map<String, Notice> notices) {
        this.byName = Collections.unmodifiableMap(new LinkedHashMap<>(byName));
        this.notices = Collections.unmodifiableMap(new LinkedHashMap<>(notices));
    }

    /** No contract at all (a host that resolves none: every name is then unknown). */
    public static ActionContracts empty() {
        return new ActionContracts(Map.of(), Map.of());
    }

    /** These contracts. */
    public static ActionContracts of(List<Contract> contracts) {
        return of(contracts, List.of());
    }

    /** These contracts and notice kinds (level 1.13). */
    public static ActionContracts of(List<Contract> contracts, List<Notice> notices) {
        Map<String, Contract> m = new LinkedHashMap<>();
        contracts.forEach(c -> m.putIfAbsent(c.name(), c));
        Map<String, Notice> n = new LinkedHashMap<>();
        notices.forEach(x -> n.putIfAbsent(x.kind(), x));
        return new ActionContracts(m, n);
    }

    /** The notice kinds the host publishes (level 1.13, SPEC 2.21.1), by kind, in the order given. */
    public Map<String, Notice> notices() {
        return notices;
    }

    /**
     * The contracts as a compile of a document below level 1.13 reads them (SPEC 2.21.1, narrowed): a {@code job} or {@code upload}
     * contract, and a contract with a {@code file} or {@code records} input, left out; an input of type {@code secret} read as {@code text};
     * the keys of 1.13 dropped ({@code once} among them); no notice kind.
     */
    public ActionContracts narrowed() {
        List<Contract> out = new ArrayList<>();
        for (Contract c : byName.values()) {
            if (c.job() || c.upload() || c.hasInput("file") || c.hasInput("records")) {
                continue;
            }
            Map<String, Input> in = new LinkedHashMap<>();
            c.input().forEach((k, i) -> in.put(k, "secret".equals(i.type()) ? i.as("text") : i));
            out.add(new Contract(c.name(), c.mode(), c.label(), in, c.outputAs(), c.output(), c.requires(), c.confirm(), c.approval()));
        }
        return of(out);
    }

    /** The contracts of a document in the shape of action-contract.schema.json's fixture ({@code contracts: [ ... ]}). */
    public static ActionContracts read(String yaml) {
        PNode root = new PositionalYamlReader().read(yaml);
        List<Contract> out = new ArrayList<>();
        PNode list = root != null && root.isMap() ? root.map().get("contracts") : root;
        if (list != null && list.isList()) {
            for (PNode c : list.list()) {
                Contract one = contract(c);
                if (one != null) {
                    out.add(one);
                }
            }
        }
        List<Notice> notices = new ArrayList<>();
        PNode ns = root != null && root.isMap() ? root.map().get("notices") : null;
        if (ns != null && ns.isList()) {
            for (PNode n : ns.list()) {
                PNode nf = n.isMap() ? n.map().get("fields") : null;
                if (nf != null && nf.isMap() && (nf.map().containsKey("title") || nf.map().containsKey("at"))) {
                    continue;                                             // title and at are every notice's own (2.21.5): a kind not read, so RCH-2334
                }
                if (n.isMap() && text(n, "kind") != null) {
                    Map<String, String> fields = new LinkedHashMap<>();
                    PNode f = n.map().get("fields");
                    if (f != null && f.isMap()) {
                        f.map().forEach((k, v) -> fields.put(k, v.text()));
                    }
                    notices.add(new Notice(text(n, "kind"), text(n, "title"), fields, text(n, "requires")));
                }
            }
        }
        return of(out, notices);
    }

    private static Contract contract(PNode c) {
        if (!c.isMap() || text(c, "name") == null || text(c, "mode") == null) {
            return null;
        }
        Map<String, Input> input = inputs(c.map().get("input"));
        String as = null;
        Map<String, String> fields = null;
        PNode out = c.map().get("output");
        if (out != null && out.isMap()) {
            as = text(out, "as");
            if (out.map().get("fields") != null && out.map().get("fields").isMap()) {
                fields = new LinkedHashMap<>();
                for (Map.Entry<String, PNode> f : out.map().get("fields").map().entrySet()) {
                    fields.put(f.getKey(), f.getValue().text());
                }
            }
        }
        if (c.map().get("once") != null && !(c.map().get("once").value() instanceof Boolean)) {
            return null;                                                  // once is true or false (2.21.3), never read as false
        }
        boolean once = flag(c, "once", false);
        String mode = text(c, "mode");
        String approval = text(c, "approval");
        if (!shaped(c.map().get("input"), approval)) {
            return null;                                                  // outside the schema (2.21.1): a contract the compile refuses to read
        }
        if (once && (!"write".equals(mode) || (approval != null && !"none".equals(approval)) || c.map().containsKey("partial")
                || input.values().stream().anyMatch(i -> "records".equals(i.type())))) {
            return null;                                                  // outside the schema (2.21.3): a contract the compile refuses to read
        }
        More more = new More(flag(c, "changes", true), text(c, "watch"), text(c, "cancel"), text(c, "result"), texts(c.map().get("accept")),
                whole(c.map().get("max-bytes")), whole(c.map().get("max-files")), flag(c, "partial", false), once);
        return new Contract(text(c, "name"), mode, text(c, "label"), input, as, fields, text(c, "requires"), text(c, "confirm"), approval,
                more.equals(More.NONE) ? More.NONE : more);
    }

    /**
     * Whether the inputs keep the shapes of action-contract.schema.json that level 1.13 adds (2.21.1): a {@code records} input with
     * {@code of} and a whole {@code max} of 1 to 500, a {@code file} input with {@code from}, and no {@code secret} input beside an
     * approval other than {@code none} (a waiting request would hold the secret).
     */
    private static boolean shaped(PNode in, String approval) {
        if (in == null || !in.isMap()) {
            return true;
        }
        for (PNode v : in.map().values()) {
            String type = v.isMap() ? text(v, "type") : null;
            if ("records".equals(type)) {
                PNode max = v.map().get("max");
                PNode of = v.map().get("of");
                if (of == null || !of.isMap() || of.map().isEmpty() || max == null || !(max.value() instanceof Long n) || n < 1 || n > 500) {
                    return false;
                }
            } else if ("file".equals(type)) {
                PNode from = v.map().get("from");
                if (from == null || !from.isList() || from.list().isEmpty()) {
                    return false;
                }
            } else if ("secret".equals(type) && approval != null && !"none".equals(approval)) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Input> inputs(PNode in) {
        Map<String, Input> input = new LinkedHashMap<>();
        if (in != null && in.isMap()) {
            in.map().forEach((k, v) -> {
                if (v.isMap()) {
                    String type = text(v, "type") == null ? "text" : text(v, "type");
                    Map<String, Input> of = "records".equals(type) && v.map().get("of") != null ? inputs(v.map().get("of")) : null;
                    input.put(k, new Input(type, Boolean.TRUE.equals(v.map().containsKey("required") ? v.map().get("required").value() : null),
                            texts(v.map().get("values")), number(v.map().get("min")), number(v.map().get("max")), of, texts(v.map().get("from"))));
                }
            });
        }
        return input;
    }

    private static List<String> texts(PNode n) {
        if (n == null || !n.isList()) {
            return null;
        }
        List<String> out = new ArrayList<>();
        for (PNode x : n.list()) {
            out.add(x.text());
        }
        return out;
    }

    private static boolean flag(PNode m, String key, boolean dflt) {
        PNode v = m.map().get(key);
        return v != null && v.value() instanceof Boolean b ? b : dflt;
    }

    private static Long whole(PNode n) {
        return n != null && n.value() instanceof Long l ? l : null;
    }

    private static String text(PNode m, String key) {
        PNode v = m.map().get(key);
        return v == null ? null : v.text();
    }

    private static Double number(PNode n) {
        return n != null && n.value() instanceof Number x ? com.ash.drishtiplatform.rachana.el.Values.number(x) : null;
    }

    /** The contract named {@code name}, or null. */
    public Contract get(String name) {
        return name == null ? null : byName.get(name);
    }

    /** Every contract's name, in the order given. */
    public List<String> names() {
        return List.copyOf(byName.keySet());
    }

    /** The names nearest {@code name} first (at most three), for a problem's {@code expected}. */
    public List<String> nearest(String name) {
        List<String> all = new ArrayList<>(byName.keySet());
        all.sort((a, b) -> Integer.compare(distance(a, name), distance(b, name)));
        return all.subList(0, Math.min(3, all.size()));
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
