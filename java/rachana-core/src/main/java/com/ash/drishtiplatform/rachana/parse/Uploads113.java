/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Upload at level 1.13 (SPEC 2.21.4): a file field's {@code upload:}, {@code multiple} and {@code accept}, the {@code upload:} every file
 * field of an application page has, and the way a handle reaches a {@code file} input (only from a file field whose door the input's
 * {@code from} lists). Every problem is {@code RCH-2333} at its own node.
 */
final class Uploads113 {

    private Uploads113() {}

    static final String KEY = "upload";
    static final String MULTIPLE = "multiple";
    /** The language's ceiling for {@code multiple} when no contract says its {@code max-files}. */
    static final int MAX_FILES = 64;
    private static final Pattern EVENT_FIELD = Pattern.compile("^\\s*event\\.([A-Za-z_][A-Za-z0-9_]*)\\s*$");

    /** The file fields of a panel's form or flow: id to the upload contract it names (null when it names none). */
    static Map<String, String> files(Map<String, PNode> m) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String key : List.of("form", "flow")) {
            PNode f = m.get(key);
            PNode fields = f != null && f.isMap() ? f.map().get("fields") : null;
            if (fields != null && fields.isList()) {
                for (PNode x : fields.list()) {
                    if (x.isMap() && x.map().get("id") != null && x.map().get("type") != null && "file".equals(x.map().get("type").text())) {
                        PNode u = x.map().get(KEY);
                        out.put(x.map().get("id").text(), u == null ? null : u.text());
                    }
                }
            }
        }
        return out;
    }

    /** One field {@code f} of type {@code type} at 1.13 (SPEC 2.21.4): false when its upload words cannot stand (reported). */
    static boolean field(AppPage page, String type, PNode f, Forms110.Report r) {
        String code = AppKeys113.UPLOAD;
        PNode upload = f.map().get(KEY);
        PNode multiple = f.map().get(MULTIPLE);
        if (!"file".equals(type)) {
            if (upload != null || multiple != null) {
                r.problem(code, "upload and multiple are a file field's (this field is " + type + ")", upload != null ? upload : multiple);
                return false;
            }
            return true;
        }
        boolean member = page != null && page.member();
        if (upload == null) {
            if (member) {
                r.problem(code, "in a page of an application every file field names its upload contract (upload: <contract>): there is no unnamed door", f);
                return false;
            }
            if (multiple != null) {
                r.problem(code, "multiple comes with upload: (the contract says how many files a field may hold)", multiple);
                return false;
            }
            return true;
        }
        if (upload.text() == null || !EffectsReader.ACTION.matcher(upload.text()).matches()) {
            r.problem(code, "upload names an upload contract (a dotted name)", upload);
            return false;
        }
        if (!member) {
            r.problem("RCH-2155", "upload: names an action contract: it sits only in a page of an application (app:)", upload);
            return false;
        }
        if (page.app != null && !page.app.actions().contains(upload.text())) {
            r.problem("RCH-2154", "the application does not list the action '" + upload.text() + "'", upload);
            return false;
        }
        ActionContracts.Contract c = page.contracts == null ? null : page.contracts.get(upload.text());
        if (c != null && !c.upload()) {
            r.problem(code, "'" + upload.text() + "' is a " + c.mode() + " contract: a file field's upload: names a contract of mode upload", upload);
            return false;
        }
        long most = c != null && c.more().maxFiles() != null ? c.more().maxFiles() : MAX_FILES;
        if (multiple != null && (!(multiple.value() instanceof Long l) || l < 1 || l > most)) {
            r.problem(code, "multiple is the most files the field holds, a whole number from 1 to " + most
                    + (c == null ? "" : " (the max-files of " + upload.text() + ")") + ", not '" + multiple.value() + "'", multiple);
            return false;
        }
        PNode accept = f.map().get("accept");
        List<String> takes = c == null ? null : c.more().accept();
        if (accept != null && accept.isList() && takes != null && !takes.isEmpty()) {
            for (PNode a : accept.list()) {
                if (a.text() == null || !takes.contains(a.text())) {
                    r.problem(code, "a file field accepts only what its door takes (" + String.join(", ", takes) + "), not '" + a.value() + "'", a);
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * {@code host:} at 1.13 (SPEC 2.21.4): each {@code file} input of the contract is given {@code event.<field>} of a file field of the
     * panel whose upload contract the input's {@code from} lists. False when not (reported).
     */
    static boolean host(AppPage page, PNode x) {
        PNode name = x.map().get("host");
        ActionContracts.Contract c = page.contracts == null || name == null ? null : page.contracts.get(name.text());
        PNode with = x.map().get("with");
        if (c == null || with == null || !with.isMap()) {
            return true;
        }
        for (Map.Entry<String, PNode> e : with.map().entrySet()) {
            ActionContracts.Input in = c.input().get(e.getKey());
            if (in == null || !"file".equals(in.type())) {
                continue;
            }
            PNode v = e.getValue();
            java.util.regex.Matcher mm = v.isScalar() && v.value() instanceof String t ? EVENT_FIELD.matcher(t) : null;
            String why = null;
            if (mm == null || !mm.matches() || !page.files.containsKey(mm.group(1))) {
                why = "the file input " + e.getKey() + " takes only a file field's value, written event.<field>: a handle is never typed by hand"
                        + (page.files.isEmpty() ? "" : " (this panel's file fields: " + String.join(", ", page.files.keySet()) + ")");
            } else if (in.from() != null && !in.from().contains(page.files.get(mm.group(1)))) {
                why = "the file input " + e.getKey() + " takes handles of " + String.join(", ", in.from()) + "; the field " + mm.group(1)
                        + " uploads through " + page.files.get(mm.group(1));
            }
            if (why != null) {
                page.problem(AppKeys113.UPLOAD, why, v);
                return false;
            }
        }
        return true;
    }

    /** The accept of each field with an upload and no accept of its own: the contract's (SPEC 2.21.13); {@code written} is the plain form. */
    @SuppressWarnings("unchecked")
    static Object defaults(Object written, AppPage page) {
        if (page == null || page.contracts == null || !(written instanceof Map<?, ?> form) || !(form.get("fields") instanceof List<?> fields)) {
            return written;
        }
        List<Object> out = new ArrayList<>();
        boolean changed = false;
        for (Object o : fields) {
            if (o instanceof Map<?, ?> fm && fm.get(KEY) instanceof String u && !fm.containsKey("accept")
                    && page.contracts.get(u) instanceof ActionContracts.Contract c && c.upload() && c.more().accept() != null) {
                Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) fm);
                copy.put("accept", List.copyOf(c.more().accept()));
                out.add(copy);
                changed = true;
            } else {
                out.add(o);
            }
        }
        if (!changed) {
            return written;
        }
        Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) form);
        copy.put("fields", out);
        return copy;
    }
}
