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


    /** One input of a contract: {@code type} one of {@link #INPUT_TYPES}; {@code values}, {@code min}, {@code max} as written, or null. */
    public record Input(String type, boolean required, List<String> values, Double min, Double max) {}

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
            String requires, String confirm, String approval) {

        public boolean write() {
            return "write".equals(mode);
        }

        public boolean compute() {
            return "compute".equals(mode);
        }
    }

    /** The input types (SPEC 2.18.9). */
    public static final List<String> INPUT_TYPES = List.of("text", "integer", "number", "boolean", "date", "list", "record");

    private final Map<String, Contract> byName;

    private ActionContracts(Map<String, Contract> byName) {
        this.byName = Collections.unmodifiableMap(new LinkedHashMap<>(byName));
    }

    /** No contract at all (a host that resolves none: every name is then unknown). */
    public static ActionContracts empty() {
        return new ActionContracts(Map.of());
    }

    /** These contracts. */
    public static ActionContracts of(List<Contract> contracts) {
        Map<String, Contract> m = new LinkedHashMap<>();
        contracts.forEach(c -> m.putIfAbsent(c.name(), c));
        return new ActionContracts(m);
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
        return of(out);
    }

    private static Contract contract(PNode c) {
        if (!c.isMap() || text(c, "name") == null || text(c, "mode") == null) {
            return null;
        }
        Map<String, Input> input = new LinkedHashMap<>();
        PNode in = c.map().get("input");
        if (in != null && in.isMap()) {
            in.map().forEach((k, v) -> {
                if (v.isMap()) {
                    List<String> values = null;
                    if (v.map().get("values") != null && v.map().get("values").isList()) {
                        values = new ArrayList<>();
                        for (PNode x : v.map().get("values").list()) {
                            values.add(x.text());
                        }
                    }
                    input.put(k, new Input(text(v, "type") == null ? "text" : text(v, "type"), Boolean.TRUE.equals(v.map().containsKey("required") ? v.map().get("required").value() : null),
                            values, number(v.map().get("min")), number(v.map().get("max"))));
                }
            });
        }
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
        return new Contract(text(c, "name"), text(c, "mode"), text(c, "label"), input, as, fields, text(c, "requires"), text(c, "confirm"), text(c, "approval"));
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
