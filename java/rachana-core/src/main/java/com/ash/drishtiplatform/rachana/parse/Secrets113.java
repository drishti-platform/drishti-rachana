/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Secrets in a page of an application at level 1.13 (SPEC 2.21.3): a {@code secret} input of a contract takes its value only from a
 * {@code password} field of the form or flow that sends it ({@code event.<field>} in the {@code with:} of a {@code host:} of its
 * {@code on: submit}, or through the form's or flow's {@code action}); and the other way round, {@code event.<password>} stands only as the
 * whole value of a {@code secret} input. Anything else is {@code RCH-2332}. 1.4's rule for {@code set} and {@code notify} (a password read
 * there is {@code RCH-2058}) stays where it is.
 */
final class Secrets113 {

    private Secrets113() {}

    /** The effects 1.4's own password rule covers ({@code RCH-2058}); this level leaves them to it. */
    static final List<String> LEVEL_14_RULE = List.of("set", "toggle", "clear", "notify");

    /** The ids of the {@code password} fields of a form panel's {@code form:} or a flow panel's {@code flow:} ({@code m} the panel). */
    static Set<String> passwords(Map<String, PNode> m) {
        Set<String> out = new LinkedHashSet<>();
        for (String key : List.of("form", "flow")) {
            PNode f = m.get(key);
            PNode fields = f != null && f.isMap() ? f.map().get("fields") : null;
            if (fields != null && fields.isList()) {
                for (PNode x : fields.list()) {
                    if (x.isMap() && x.map().get("id") != null && x.map().get("type") != null && "password".equals(x.map().get("type").text())) {
                        out.add(x.map().get("id").text());
                    }
                }
            }
        }
        return out;
    }

    /**
     * One effect {@code x} (its word {@code word}) of a page at 1.13: false when it moves a secret where it may not go (reported,
     * {@code RCH-2332}).
     */
    static boolean effect(AppPage page, String word, PNode x) {
        if ("host".equals(word)) {
            return host(page, x);
        }
        if (LEVEL_14_RULE.contains(word) || page.passwords.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, PNode> e : x.map().entrySet()) {
            if (!"when".equals(e.getKey())) {
                PNode at = reading(e.getValue(), page.passwords);
                if (at != null) {
                    page.problem(AppKeys113.SECRET, "a password goes only to a secret input of the contract the form sends (SPEC 2.21.3); "
                            + word + " may not carry it", at);
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean host(AppPage page, PNode x) {
        PNode name = x.map().get("host");
        PNode with = x.map().get("with");
        if (with == null || !with.isMap()) {
            return true;
        }
        ActionContracts.Contract c = page.contracts == null || name == null ? null : page.contracts.get(name.text());
        for (Map.Entry<String, PNode> e : with.map().entrySet()) {
            ActionContracts.Input in = c == null ? null : c.input().get(e.getKey());
            PNode v = e.getValue();
            if (in != null && "secret".equals(in.type())) {
                String path = v.isScalar() ? com.ash.drishtiplatform.rachana.model.Effects.eventPath(v.value()) : null;   // the binder's own reading
                String why = null;
                if (path == null || path.isEmpty() || path.contains(".")) {
                    why = "the secret input " + e.getKey() + " takes its value only from a password field of the form that sends it, written event.<field>";
                } else if (!page.passwords.contains(path)) {
                    why = "the secret input " + e.getKey() + " takes its value only from a password field; " + path + " is not one of this form's"
                            + (page.passwords.isEmpty() ? "" : " (" + String.join(", ", page.passwords) + ")");
                } else if (!"submit".equals(page.trigger)) {
                    why = "a password is sent only by the form's on: submit list";
                }
                if (why != null) {
                    page.problem(AppKeys113.SECRET, why, v);
                    return false;
                }
            } else if (!page.passwords.isEmpty()) {
                PNode at = reading(v, page.passwords);
                if (at != null) {
                    page.problem(AppKeys113.SECRET, c == null ? "a password goes only to a secret input of an action contract; " + (name == null ? "this action" : name.text())
                            + " is not one the host describes" : "the input " + e.getKey() + " is not of type secret: a password goes only to a secret input", at);
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * A form's or flow's {@code action} (SPEC 2.21.3 rule 2): each {@code secret} input is fed by the {@code password} field of its name; a
     * password field feeds only a {@code secret} input; in a flow that field sits on the last step (a flow's draft keeps no password).
     * {@code m} is the form's or flow's mapping, {@code steps} the flow's steps (null for a form).
     */
    static void action(AppPage page, Map<String, PNode> m, PNode steps) {
        PNode a = m.get("action");
        PNode fields = m.get("fields");
        ActionContracts.Contract c = a == null || page.contracts == null ? null : page.contracts.get(a.text());
        if (c == null || fields == null || !fields.isList()) {
            return;
        }
        String last = null;
        String first = null;
        if (steps != null && steps.isList()) {
            for (PNode st : steps.list()) {
                if (st.isMap() && st.map().get("id") != null) {
                    first = first == null ? st.map().get("id").text() : first;
                    last = st.map().get("id").text();
                }
            }
        }
        for (PNode f : fields.list()) {
            if (!f.isMap() || f.map().get("id") == null) {
                continue;
            }
            String id = f.map().get("id").text();
            String type = f.map().get("type") == null ? "text" : f.map().get("type").text();
            ActionContracts.Input in = c.input().get(id);
            boolean secret = in != null && "secret".equals(in.type());
            if (secret && !"password".equals(type)) {
                page.problem(AppKeys113.SECRET, "the field " + id + " feeds the secret input " + id + " of " + c.name() + ": it is a password field", f);
            } else if (!secret && in != null && "password".equals(type)) {
                page.problem(AppKeys113.SECRET, "the password field " + id + " feeds the input " + id + " of " + c.name() + ", which is not of type secret", f);
            } else if (secret && last != null) {
                String step = f.map().get("step") == null ? first : f.map().get("step").text();
                if (!last.equals(step)) {
                    page.problem(AppKeys113.SECRET, "a flow keeps no password in its draft: the password field " + id + " sits on the last step ("
                            + last + "), asked when the flow is sent", f);
                }
            }
        }
    }

    /**
     * The fragment uses of a page (SPEC 2.21.3): {@code event} is read only in a form's lists, so an argument that reads it is
     * {@code RCH-2012} (a password never reaches a fragment's parameter).
     */
    static void uses(AppPage page, PNode root) {
        PNode panels = root != null && root.isMap() ? root.map().get("panels") : null;
        if (panels == null || !panels.isList()) {
            return;
        }
        for (PNode p : panels.list()) {
            PNode with = p.isMap() && p.map().containsKey("use") ? p.map().get("with") : null;
            if (with != null && with.isMap()) {
                for (Map.Entry<String, PNode> e : with.map().entrySet()) {
                    if (e.getValue().isScalar() && e.getValue().value() instanceof String t && EVENT_ANY.matcher(t).find()) {
                        page.problem("RCH-2012", "event is read only in the lists of a form (its submit and cancel); a fragment's argument " + e.getKey()
                                + " may not read it", e.getValue());
                    }
                }
            }
        }
    }

    private static final Pattern EVENT_ANY = Pattern.compile("(?<![A-Za-z0-9_.$@])event\\.");

    /** The first node under {@code n} whose text reads {@code event.<field>} of one of {@code fields}, or null. */
    static PNode reading(PNode n, Set<String> fields) {
        if (n == null) {
            return null;
        }
        if (n.isScalar()) {
            return n.value() instanceof String t && reads(t, fields) ? n : null;
        }
        if (n.isMap()) {
            for (PNode v : n.map().values()) {
                PNode at = reading(v, fields);
                if (at != null) {
                    return at;
                }
            }
        } else if (n.isList()) {
            for (PNode v : n.list()) {
                PNode at = reading(v, fields);
                if (at != null) {
                    return at;
                }
            }
        }
        return null;
    }

    /**
     * Whether {@code text} reads one of {@code fields} of the event, or the whole event (which carries them). First as the binder reads a
     * value ({@link com.ash.drishtiplatform.rachana.model.Effects#eventPath}: white space and brackets set aside, the whole {@code event}
     * accepted); then, for a longer expression or a template, every reading of the name {@code event} with white space and brackets set
     * aside: {@code event.<password>}, {@code event[...]} and {@code event} on its own all count (a false alarm costs a rewrite; a miss
     * leaks a password).
     */
    static boolean reads(String text, Set<String> fields) {
        String path = com.ash.drishtiplatform.rachana.model.Effects.eventPath(text);
        if (path != null) {
            return path.isEmpty() || fields.contains(path.split("\\.")[0]);
        }
        StringBuilder bare = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c != '(' && c != ')' && !Character.isWhitespace(c)) {
                bare.append(c);
            }
        }
        java.util.regex.Matcher m = EVENT_NAME.matcher(bare);
        while (m.find()) {
            String rest = m.group(1);
            if (rest == null || rest.startsWith("[") || fields.contains(rest.substring(1))) {
                return true;
            }
        }
        return false;
    }

    /** The name {@code event} (not part of a longer name or path), and what follows it: {@code .<name>}, {@code [}, or nothing. */
    private static final Pattern EVENT_NAME = Pattern.compile("(?<![A-Za-z0-9_.$@#^])event(?![A-Za-z0-9_])(\\.[A-Za-z_][A-Za-z0-9_]*|\\[)?");
}
