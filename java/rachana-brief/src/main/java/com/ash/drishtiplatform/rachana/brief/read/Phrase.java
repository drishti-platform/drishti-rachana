/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.read;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Closed;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One phrase of the passage grammar (C4 section 3): {@code measures [by fields] [split by field] {, modifier} [as "title"]}. Offer-aware: at each
 * position the longest offered name wins, so a name may hold spaces, brackets and the words by and and; a double-quoted name bypasses the keywords.
 * Two names that tie, or one that matches nothing, is a problem (a question), never a guess. Pure code: no model, no network.
 */
final class Phrase {

    /** What one phrase says. */
    static final class Result {
        final List<String> measures = new ArrayList<>();
        final List<String> byFields = new ArrayList<>();
        String split;
        boolean splitOpen;
        Integer top;
        boolean bottom;
        Brief.Order order;
        final List<Brief.Filter> filters = new ArrayList<>();
        String period;
        Integer periodN;
        String title;
    }

    /** A thing the phrase could not bind: its words, a code, a reason and up to three candidates. */
    record Problem(String code, String subject, String why, List<Brief.Candidate> candidates, String slot) {
        Problem(String code, String subject, String why, List<Brief.Candidate> candidates) {
            this(code, subject, why, candidates, null);
        }

        Problem at(String where) {
            return new Problem(code, subject, why, candidates, where);
        }
    }

    private static final Pattern TITLE = Pattern.compile("\\s+as\\s+\"([^\"]*)\"\\s*$");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern DATE = Pattern.compile("\\d{4}(-\\d{2}(-\\d{2})?)?");
    private static final Pattern MODIFIER = Pattern.compile("(?i)^(top|bottom|sorted by|where|last|over)\\b.*");
    private static final Pattern COUNT_WINDOW = Pattern.compile("(?i)^(\\d{1,4})\\s+(business days?|bd|days?)$");
    private static final List<String> MEASURE = List.of("measure");
    private static final List<String> FIELD = List.of("field");
    private static final List<String> EITHER = List.of("measure", "field");

    private final Vocabulary vocab;
    private final List<Problem> problems = new ArrayList<>();
    private String text = "";
    private int pos;

    Phrase(Vocabulary vocab) {
        this.vocab = vocab;
    }

    List<Problem> problems() {
        return problems;
    }

    /** Reads the phrase of an item line (whitespace already one space). */
    Result read(String phrase) {
        Result r = new Result();
        Matcher t = TITLE.matcher(phrase);
        if (t.find()) {
            r.title = t.group(1);
            phrase = phrase.substring(0, t.start());
        }
        text = phrase.strip();
        pos = 0;
        if (text.isEmpty()) {
            problems.add(new Problem(RmkCodes.MALFORMED_PHRASE, "", "the line has nothing after the word", List.of()));
            return r;
        }
        names(MEASURE, r.measures, "measure");
        if (eat(" by ")) {
            names(FIELD, r.byFields, "field");
        }
        if (eat(" split by ")) {
            List<String> one = new ArrayList<>();
            int before = problems.size();
            names(FIELD, one, "field");
            r.split = one.isEmpty() ? null : one.get(0);
            r.splitOpen = one.size() == 1 && one.get(0) == null;
            if (r.splitOpen) {
                markOpen(before, "field:" + r.byFields.size());
            }
        }
        while (true) {
            skipSpaces();
            if (pos >= text.length()) {
                break;
            }
            if (!eat(",")) {
                problems.add(new Problem(RmkCodes.MALFORMED_PHRASE, text.substring(pos).strip(), "the words do not follow the line grammar", List.of()));
                break;
            }
            skipSpaces();
            modifier(r);
        }
        return r;
    }

    /** A filter line's field and the rest ({@code (kind)}), for the caller. */
    String fieldOnly(String phrase) {
        text = phrase.strip();
        pos = 0;
        return oneName(FIELD, " (");
    }

    String rest() {
        return text.substring(pos).strip();
    }

    // ---- names ----

    /** A list of names joined by " and ": appends the ids of the ones that bind; a tie or an unknown is a problem. */
    private void names(List<String> kinds, List<String> out, String slot) {
        skipSpaces();
        while (pos < text.length()) {
            int before = problems.size();
            String id = oneName(kinds, " by ", " split by ", " and ", ",");
            if (id != null) {
                out.add(id);
            } else if (problems.size() > before) {
                markOpen(before, slot + ":" + out.size());
                out.add(null);                                          // the place stays: a question holds it
            }
            if (!eat(" and ")) {
                return;
            }
        }
    }

    /** The problem recorded since {@code before} names the slot an answer fills. */
    private void markOpen(int before, String slot) {
        problems.set(before, problems.get(before).at(slot));
    }

    /** One name at the cursor, or null (with a problem). {@code stops} end an unknown name's words. */
    private String oneName(List<String> kinds, String... stops) {
        skipSpaces();
        if (pos >= text.length()) {
            return null;
        }
        if (text.charAt(pos) == '"') {
            int close = text.indexOf('"', pos + 1);
            if (close > pos) {
                String inner = text.substring(pos + 1, close);
                pos = close + 1;
                return pick(vocab.exact(inner, kinds), inner);
            }
        }
        int best = 0;
        List<Vocabulary.Name> hits = new ArrayList<>();
        for (Vocabulary.Name n : vocab.names()) {
            if (!kinds.contains(n.kind())) {
                continue;
            }
            int len = n.name().strip().length();
            if (len < best || len == 0 || !at(n.name().strip(), pos)) {
                continue;
            }
            if (len > best) {
                best = len;
                hits.clear();
            }
            if (hits.stream().noneMatch(h -> h.id().equals(n.id()))) {
                hits.add(n);
            }
        }
        if (best > 0) {
            String written = text.substring(pos, pos + best);
            pos += best;
            return pick(hits, written);
        }
        int end = text.length();
        for (String s : stops) {
            int i = text.indexOf(s, pos);
            if (i >= 0 && i < end) {
                end = i;
            }
        }
        String words = text.substring(pos, end).strip();
        pos = end;
        problems.add(new Problem(RmkCodes.NAME_UNKNOWN, words, "no offered name matches", List.of()));
        return null;
    }

    private String pick(List<Vocabulary.Name> hits, String written) {
        if (hits.size() == 1) {
            return hits.get(0).id();
        }
        if (hits.isEmpty()) {
            problems.add(new Problem(RmkCodes.NAME_UNKNOWN, written, "no offered name matches", List.of()));
            return null;
        }
        List<Brief.Candidate> c = new ArrayList<>();
        for (Vocabulary.Name n : hits.subList(0, Math.min(3, hits.size()))) {
            c.add(new Brief.Candidate(n.id(), n.name(), n.kind()));
        }
        problems.add(new Problem(RmkCodes.NAME_TIE, written, "two or more offered names match equally", c));
        return null;
    }

    /** True when the name is written at {@code from} (case ignored) and ends at a word boundary. */
    private boolean at(String name, int from) {
        if (!text.regionMatches(true, from, name, 0, name.length())) {
            return false;
        }
        int end = from + name.length();
        char last = name.charAt(name.length() - 1);
        return end >= text.length() || !Character.isLetterOrDigit(last) || !Character.isLetterOrDigit(text.charAt(end));
    }

    // ---- modifiers ----

    private void modifier(Result r) {
        String lower = text.substring(pos).toLowerCase(Locale.ROOT);
        if (lower.startsWith("top ") || lower.startsWith("bottom ")) {
            boolean bottom = lower.startsWith("bottom ");
            pos += bottom ? 7 : 4;
            String n = word();
            Integer v = integer(n);
            if (v == null || v < 1 || v > 100) {
                problems.add(new Problem(RmkCodes.MALFORMED_PHRASE, (bottom ? "bottom " : "top ") + n, "a rank limit is a whole number from 1 to 100", List.of()));
            } else {
                r.top = v;
                r.bottom = bottom;
            }
        } else if (lower.startsWith("sorted by ")) {
            pos += 10;
            int before = problems.size();
            String by = oneName(EITHER, " asc", " desc", ",");
            String dir = null;
            if (eat(" asc")) {
                dir = "asc";
            } else if (eat(" desc")) {
                dir = "desc";
            }
            if (by != null) {
                if (dir == null) {
                    dir = "field".equals(kindOf(by)) ? "asc" : "desc";
                }
                r.order = new Brief.Order(by, dir);
            } else if (problems.size() > before) {
                markOpen(before, "order");
                r.order = new Brief.Order(null, dir == null ? "desc" : dir);
            }
        } else if (lower.startsWith("where ")) {
            pos += 6;
            condition(r);
            while (eat(" and ")) {
                condition(r);
            }
        } else if (lower.startsWith("last ")) {
            pos += 5;
            String w = untilComma();
            Matcher m = COUNT_WINDOW.matcher(w);
            if (m.matches()) {
                r.period = m.group(2).toLowerCase(Locale.ROOT).startsWith("b") ? "last-N-business-days" : "last-N-days";
                r.periodN = Integer.valueOf(m.group(1));
            } else {
                problems.add(new Problem(RmkCodes.UNKNOWN_WINDOW, "last " + w, "write last N days or last N business days", List.of()));
            }
        } else if (lower.startsWith("over ")) {
            pos += 5;
            String w = untilComma();
            String name = w.toLowerCase(Locale.ROOT).replace(' ', '-');
            if (name.equals("last-business-day")) {
                name = "previous-business-day";
            }
            if (Closed.PERIOD.contains(name) && !name.contains("-N-")) {
                r.period = name;
            } else {
                problems.add(new Problem(RmkCodes.UNKNOWN_WINDOW, w, "not a relative window of the closed list", List.of()));
            }
        } else {
            problems.add(new Problem(RmkCodes.MALFORMED_PHRASE, untilComma(), "not a modifier: top, bottom, sorted by, where, last or over", List.of()));
        }
    }

    private void condition(Result r) {
        int startAt = pos;
        int before = problems.size();
        String field = oneName(FIELD, " is ", " in ", " > ", " >= ", " < ", " <= ", " between ", ",");
        boolean open = field == null && problems.size() > before;
        if (open) {
            markOpen(before, "filter:" + r.filters.size());
        }
        String op = null;
        List<String> values = new ArrayList<>();
        skipSpaces();
        if (eat("is not ")) {
            op = "ne";
            values.add(value());
        } else if (eat("is ")) {
            op = "eq";
            values.add(value());
        } else if (eat("in ")) {
            op = "in";
            values.add(value());
            while (inListContinues()) {
                eat(",");
                skipSpaces();
                values.add(value());
            }
        } else if (eat("between ")) {
            op = "between";
            values.add(value());
            if (eat(" and ")) {
                values.add(value());
            } else {
                problems.add(new Problem(RmkCodes.MALFORMED_PHRASE, text.substring(startAt).strip(), "between needs two values joined by and", List.of()));
                return;
            }
        } else {
            for (String[] o : new String[][] {{">=", "ge"}, {"<=", "le"}, {">", "gt"}, {"<", "lt"}}) {
                if (eat(o[0])) {
                    op = o[1];
                    skipSpaces();
                    values.add(value());
                    break;
                }
            }
        }
        if (op == null) {
            problems.add(new Problem(RmkCodes.MALFORMED_PHRASE, text.substring(startAt).strip(), "a condition is field is value, is not, in, between, > >= < <=", List.of()));
            untilComma();
            return;
        }
        if (field == null && !open) {
            return;                                                     // nothing was written for the field
        }
        String type = field == null ? null : vocab.typeOf(field);
        for (String v : values) {
            if (field != null && !fits(type, op, v)) {
                problems.add(new Problem(RmkCodes.LITERAL_TYPE, text.substring(startAt, pos).strip(), "the value does not fit the field's type (" + type + ")", List.of()));
                return;
            }
        }
        r.filters.add(new Brief.Filter(field, op, List.copyOf(values)));
    }

    private static boolean fits(String type, String op, String v) {
        boolean ordered = op.equals("gt") || op.equals("ge") || op.equals("lt") || op.equals("le") || op.equals("between");
        if (type == null || type.equals("string") || type.equals("unknown")) {
            return !ordered;
        }
        return switch (type) {
            case "number" -> NUMBER.matcher(v).matches();
            case "date" -> DATE.matcher(v).matches();
            case "boolean" -> !ordered && (v.equals("true") || v.equals("false"));
            default -> false;
        };
    }

    private boolean inListContinues() {
        if (!text.startsWith(",", pos)) {
            return false;
        }
        String after = text.substring(pos + 1).strip();
        return !after.isEmpty() && !MODIFIER.matcher(after).matches();
    }

    /** A literal: double-quoted, or the words up to " and " or a comma. */
    private String value() {
        skipSpaces();
        if (pos < text.length() && text.charAt(pos) == '"') {
            int close = text.indexOf('"', pos + 1);
            if (close > pos) {
                String v = text.substring(pos + 1, close);
                pos = close + 1;
                return v;
            }
        }
        int end = text.length();
        for (String s : new String[] {" and ", ","}) {
            int i = text.indexOf(s, pos);
            if (i >= 0 && i < end) {
                end = i;
            }
        }
        String v = text.substring(pos, end).strip();
        pos = end;
        return v;
    }

    // ---- cursor ----

    private String kindOf(String id) {
        for (Vocabulary.Name n : vocab.names()) {
            if (n.id().equals(id)) {
                return n.kind();
            }
        }
        return null;
    }

    private boolean eat(String s) {
        if (text.regionMatches(true, pos, s, 0, s.length())) {
            pos += s.length();
            return true;
        }
        return false;
    }

    private void skipSpaces() {
        while (pos < text.length() && text.charAt(pos) == ' ') {
            pos++;
        }
    }

    private String word() {
        skipSpaces();
        int s = pos;
        while (pos < text.length() && text.charAt(pos) != ' ' && text.charAt(pos) != ',') {
            pos++;
        }
        return text.substring(s, pos);
    }

    private String untilComma() {
        int e = text.indexOf(',', pos);
        if (e < 0) {
            e = text.length();
        }
        String w = text.substring(pos, e).strip();
        pos = e;
        return w;
    }

    private static Integer integer(String s) {
        try {
            return Integer.valueOf(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
