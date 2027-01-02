/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The certain fixes of a compile's problems (SPEC 6.1 {@code fix}): text edits that a tool may apply without asking. A fix is certain by
 * construction, not by the rule that proposes it: each proposed edit is applied and the text compiled again, and the edit is kept only
 * when its problem is gone and the edited text has no error the text did not already have. Where two proposals of one problem both pass,
 * none is certain and none is given. An edit that compiles may still not be what the author meant, so a name is only proposed when it is
 * close (none for a word of three letters or fewer, one edit below seven letters, two from there) and a repair with a choice in it is not
 * given at all: more proposals than are tried, several names as near for a format or fragment, a bracket opened after the unclosed one,
 * and a lower level for a Sutra written at a newer one. Compiling is the caller's ({@code compile}), so a fix follows the same level, profiles and libraries.
 */
public final class ProblemFixes {

    /**
     * One edit for the problem at {@code problem} (its place in the list): the text from {@code offset} to {@code endOffset} (UTF-16
     * offsets, end exclusive) becomes {@code text}.
     */
    public record Fix(int problem, int offset, int endOffset, String text) {

        /** The source with this edit made. */
        public String applyTo(String source) {
            return source.substring(0, offset) + text + source.substring(endOffset);
        }
    }

    /** The most problems of one text that fixes are sought for, and the most proposals tried for each. */
    private static final int PROBLEMS = 20, TRIES = 6, SHORT = 3, LONG = 7;

    private static final Pattern QUOTED = Pattern.compile("'([^'\\n]*)'");
    private static final Pattern NOT_ONE_OF = Pattern.compile("must be one of (.+), not '([^']*)'");
    private static final Pattern KNOWN = Pattern.compile("(?:expected one of|known:) (.+?)(?: at \\d+)?$");
    private static final Pattern EXPRESSION = Pattern.compile("^expression '(.*)': (.*)$", Pattern.DOTALL);
    private static final Pattern UNEXPECTED = Pattern.compile("unexpected '([^']+)' at (\\d+)");
    private static final Pattern ENDS_AT = Pattern.compile("expected '([)\\]}])' but the expression ends at (\\d+)");
    private static final Pattern NOT_NUMBER = Pattern.compile("not '(-?\\d+)'");
    private static final Pattern NEEDS_LEVEL = Pattern.compile("needs? (?:Rachana|rachana:?) (1\\.\\d+)");
    private static final Pattern NEXT_LEVEL = Pattern.compile("move this Sutra to (1\\.\\d+)");

    /** Keys written in the places a Sutra has them that the grammar's tables do not list (columns, controls, fields, effects). */
    private static final List<String> PART_KEYS = List.of("label", "bind", "fmt", "tone", "total", "link", "sub", "value", "kind", "id",
            "options", "default", "min", "max", "step", "range", "type", "required", "placeholder", "pattern", "on", "name", "title", "rows",
            "columns", "panels", "data", "controls", "state", "doc", "layout", "sutra", "version", "rachana", "libraries", "payload",
            "emits", "span", "when", "use", "with", "as", "slots", "fields", "series", "limit", "empty", "search", "sort", "summary",
            "bar", "heat", "icon", "group", "delta", "showWhen", "tooltipField", "movable");

    private ProblemFixes() {
    }

    /**
     * The certain fixes of {@code problems}, which {@code compile} found in {@code source}; edits never overlap. {@code formats} are the
     * format names of the run.
     */
    public static List<Fix> of(String source, List<SutraProblem> problems, Grammar grammar, Collection<String> formats,
            Function<String, List<SutraProblem>> compile) {
        return of(source, problems, grammar, formats, compile, name -> true);
    }

    /** {@link #of(String, List, Grammar, Collection, Function)} writing only names that {@code mayName} accepts. */
    static List<Fix> of(String source, List<SutraProblem> problems, Grammar grammar, Collection<String> formats,
            Function<String, List<SutraProblem>> compile, Predicate<String> mayName) {
        List<Fix> found = new ArrayList<>();
        for (int i = 0; i < Math.min(problems.size(), PROBLEMS); i++) {
            SutraProblem p = problems.get(i);
            if (p.path() == null || p.range() == null) {
                continue;                                                    // a problem of another file
            }
            List<Fix> passing = new ArrayList<>();
            List<Fix> proposed = within(source, proposals(source, p, grammar, formats, mayName));
            if (proposed.size() > TRIES) {
                continue;                                                    // not all would be tried: none is certain
            }
            for (Fix f : proposed) {
                List<SutraProblem> after = compile.apply(f.applyTo(source));
                if (after.size() <= problems.size() && after.stream().noneMatch(q -> same(p, q))
                        && after.stream().allMatch(q -> !q.error() || problems.stream().anyMatch(o -> same(o, q)))) {
                    passing.add(new Fix(i, f.offset(), f.endOffset(), f.text()));
                }
            }
            if (passing.size() == 1 && found.stream().noneMatch(o -> overlaps(o, passing.get(0)))) {
                found.add(passing.get(0));
            }
        }
        if (found.size() > 1 && compile.apply(apply(source, found)).size() > problems.size()) {
            return List.of(found.get(0));                                    // together they must not add problems either
        }
        return found;
    }

    /** The source with every edit made (the edits of {@link #of} do not overlap). */
    public static String apply(String source, List<Fix> fixes) {
        List<Fix> last = new ArrayList<>(fixes);
        last.sort(Comparator.comparingInt(Fix::offset).reversed());
        String out = source;
        for (Fix f : last) {
            out = f.applyTo(out);
        }
        return out;
    }

    /** The edits that end within the text: one past its end could not be applied. */
    static List<Fix> within(String source, List<Fix> edits) {
        return edits.stream().filter(f -> f.endOffset() <= source.length()).toList();
    }

    private static boolean same(SutraProblem a, SutraProblem b) {
        return a.code().equals(b.code()) && a.message().equals(b.message());
    }

    private static boolean overlaps(Fix a, Fix b) {
        return a.offset() < b.endOffset() && b.offset() < a.endOffset() || a.offset() == b.offset();
    }

    // ---- proposals -------------------------------------------------------------------------------------------------------------------

    /**
     * What might repair one problem. Every candidate list is cut down to what {@code mayName} accepts before the nearest are chosen: cut
     * afterwards, a refused name would still tie with or beat an accepted one, and so tell the caller that it exists.
     */
    private static List<Fix> proposals(String source, SutraProblem p, Grammar grammar, Collection<String> formats, Predicate<String> mayName) {
        List<Fix> out = new ArrayList<>();
        String m = p.message();
        int from = p.range().offset(), to = p.range().endOffset();
        switch (p.code()) {
            case "RCH-2011", "RCH-2023" -> {
                String bad = firstQuoted(m);
                List<String> words = named(vocabulary(grammar), mayName);
                if (!words.contains(bad)) {                                  // a real key in the wrong place is not a misspelling
                    for (String good : nearest(bad, words)) {
                        replaceKey(out, source, p, to, bad, good);
                    }
                }
            }
            case "RCH-2021" -> rename(out, source, p, from, to, firstQuoted(m), named(listed(m), mayName));
            case "RCH-2020" -> {
                if (m.startsWith("unknown format '")) {
                    only(out, source, p, from, to, firstQuoted(m), named(formats, mayName));
                }
            }
            case "RCH-2114" -> only(out, source, p, from, to, firstQuoted(m), named(listed(m), mayName));
            case "RCH-2029" -> {
                Matcher one = NOT_ONE_OF.matcher(m);
                Matcher number = NOT_NUMBER.matcher(m);
                if (one.find()) {
                    rename(out, source, p, from, to, one.group(2), named(split(one.group(1)), mayName));
                } else if (number.find()) {
                    for (String quote : List.of("'", "\"")) {
                        replaceText(out, source, p, from, to, quote + number.group(1) + quote, number.group(1));
                    }
                }
            }
            case "RCH-2030" -> {
                Matcher number = NOT_NUMBER.matcher(m);
                if (m.startsWith("span") && number.find()) {
                    String n = number.group(1);
                    replaceWord(out, source, p, from, to, n, n.startsWith("-") || n.equals("0") ? "1" : "12");
                }
            }
            case "RCH-2051" -> flag(out, source, p, from, to, m);
            case "RCH-2101" -> expression(out, source, p, from, to, m, mayName);
            case "RCH-2012" -> wrapList(out, source, p, from, to, m);
            case "RCH-2024" -> duplicate(out, source, p, from, to, m);
            case "RCH-2010" -> missing(out, source, p, m);
            case "RCH-2008" -> level(out, source, p, NEEDS_LEVEL.matcher(m));
            case "RCH-2009" -> level(out, source, p, NEXT_LEVEL.matcher(m));     // a retired level only: never a lower one
            case "RCH-2034" -> replaceKey(out, source, p, to, "type", "kind");
            case "RCH-2049" -> {
                Matcher q = QUOTED.matcher(m);
                if (q.find()) {
                    String old = q.group(1);
                    if (q.find() && mayName.test(q.group(1))) {
                        replaceWord(out, source, p, from, to, old, q.group(1));
                    }
                }
            }
            default -> {
                // no certain fix is proposed for this code
            }
        }
        return out;
    }

    /** {@code bad} written as the nearest candidates, within the problem's own text. */
    private static void rename(List<Fix> out, String source, SutraProblem p, int from, int to, String bad, Iterable<String> candidates) {
        for (String good : nearest(bad, candidates)) {
            replaceWord(out, source, p, from, to, bad, good);
        }
    }

    /** {@code bad} written as the one name near it; nothing when several are as near. */
    private static void only(List<Fix> out, String source, SutraProblem p, int from, int to, String bad, Collection<String> names) {
        if (nearest(bad, names).size() == 1) {
            rename(out, source, p, from, to, bad, names);
        }
    }

    /** A misspelt key is written before its problem's range (the range is the value): the last such word that a colon follows. */
    private static void replaceKey(List<Fix> out, String source, SutraProblem p, int to, String bad, String good) {
        if (bad == null || bad.isEmpty()) {
            return;
        }
        for (int at = source.lastIndexOf(bad, Math.min(to, source.length()) - 1); at >= 0; at = source.lastIndexOf(bad, at - 1)) {
            int after = at + bad.length();
            if (!wordAt(source, at - 1) && source.startsWith(":", after)) {
                out.add(new Fix(0, at, after, good));
                return;
            }
        }
    }

    /**
     * The candidates nearest to {@code bad}, only those of the nearest distance. A difference of case is always near; otherwise none for a
     * name of {@link #SHORT} letters or fewer, one edit below {@link #LONG} letters and two from there.
     */
    private static List<String> nearest(String bad, Iterable<String> candidates) {
        if (bad == null || bad.isEmpty()) {
            return List.of();
        }
        int best = bad.length() <= SHORT ? 0 : bad.length() < LONG ? 1 : 2;
        List<String> near = new ArrayList<>();
        for (String c : candidates) {
            if (c.equals(bad)) {
                continue;
            }
            int d = c.equalsIgnoreCase(bad) ? 0 : distance(bad.toLowerCase(Locale.ROOT), c.toLowerCase(Locale.ROOT));
            if (d < best) {
                best = d;
                near.clear();
            }
            if (d == best) {
                near.add(c);
            }
        }
        return near;
    }

    private static void replaceWord(List<Fix> out, String source, SutraProblem p, int from, int to, String bad, String good) {
        if (bad == null || bad.isEmpty()) {
            return;
        }
        int end = Math.min(to, source.length());
        for (int at = source.indexOf(bad, from); at >= 0 && at + bad.length() <= end; at = source.indexOf(bad, at + 1)) {
            if (!wordAt(source, at - 1) && !wordAt(source, at + bad.length())) {
                out.add(new Fix(0, at, at + bad.length(), good));
                return;
            }
        }
    }

    private static void replaceText(List<Fix> out, String source, SutraProblem p, int from, int to, String bad, String good) {
        int at = source.indexOf(bad, from);
        if (at >= 0 && at + bad.length() <= to) {
            out.add(new Fix(0, at, at + bad.length(), good));
        }
    }

    private static boolean wordAt(String s, int i) {
        if (i < 0 || i >= s.length()) {
            return false;
        }
        char c = s.charAt(i);
        return Character.isLetterOrDigit(c) || c == '_' || c == '-';
    }

    /** A word that plainly means true or false, written as the flag itself. */
    private static void flag(List<Fix> out, String source, SutraProblem p, int from, int to, String message) {
        String written = firstQuoted(message);
        String meant = written == null ? null : switch (written.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "on", "sum" -> "true";
            case "false", "no", "off", "none" -> "false";
            default -> null;
        };
        if (meant == null) {
            return;
        }
        for (String quote : List.of("'", "\"")) {
            replaceText(out, source, p, from, to, quote + written + quote, meant);
        }
        if (out.isEmpty()) {
            replaceWord(out, source, p, from, to, written, meant);
        }
    }

    /** The expression errors with one obvious repair: {@code =} for {@code ==}, an upper-case operator, a missing closing bracket, a misspelt function. */
    private static void expression(List<Fix> out, String source, SutraProblem p, int from, int to, String message,
            Predicate<String> mayName) {
        Matcher e = EXPRESSION.matcher(message);
        if (!e.matches()) {
            return;
        }
        String text = e.group(1), why = e.group(2);
        int at = source.indexOf(text, from);
        if (text.isEmpty() || at < 0 || at + text.length() > to) {
            return;                                                          // written with YAML escapes: its places are not the text's
        }
        if (why.startsWith("unknown function '")) {
            String bad = firstQuoted(why);
            rename(out, source, p, at, at + text.length(), bad, named(listed(why), mayName));
            return;
        }
        Matcher u = UNEXPECTED.matcher(why);
        Matcher end = ENDS_AT.matcher(why);
        if (u.find()) {
            String token = u.group(1);
            int pos = Integer.parseInt(u.group(2));
            if (pos + token.length() <= text.length() && text.startsWith(token, pos)) {
                String good = token.equals("=") ? "==" : com.ash.drishtiplatform.rachana.model.Ordered.set("AND", "OR", "NOT", "And", "Or", "Not").contains(token)
                        ? token.toLowerCase(Locale.ROOT) : null;
                if (good != null) {
                    out.add(new Fix(0, at + pos, at + pos + token.length(), good));
                }
            }
        } else if (end.find() && nothingOpenedAfterTheUnclosed(text)) {
            out.add(new Fix(0, at + text.length(), at + text.length(), end.group(1)));
        }
    }

    /** True when the last bracket the text opens is the one it leaves unclosed (quoted text skipped): then the end is where it closes. */
    private static boolean nothingOpenedAfterTheUnclosed(String text) {
        Deque<Integer> open = new ArrayDeque<>();
        int last = -1;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\') {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '(' || c == '[' || c == '{') {
                open.push(i);
                last = i;
            } else if ((c == ')' || c == ']' || c == '}') && !open.isEmpty()) {
                open.pop();
            }
        }
        return !open.isEmpty() && open.peek() == last;
    }

    /** A mapping written where a list of mappings is wanted, in flow style: {@code columns: { ... }} becomes {@code columns: [ { ... } ]}. */
    private static void wrapList(List<Fix> out, String source, SutraProblem p, int from, int to, String message) {
        if (!message.endsWith("must be a list")) {
            return;
        }
        int open = source.indexOf('{', from), close = open < 0 ? -1 : closing(source, open);
        if (open >= from && open < to && close > open && source.substring(0, open).trim().endsWith(":")) {
            out.add(new Fix(0, open, close + 1, "[ " + source.substring(open, close + 1) + " ]"));
        }
    }

    /** The brace that closes the one at {@code open}, quoted text skipped; -1 when there is none. */
    private static int closing(String source, int open) {
        int depth = 0;
        char quote = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (quote != 0) {
                quote = c == quote ? 0 : quote;
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    /** The second panel of one id takes the id with the first number that is free. */
    private static void duplicate(List<Fix> out, String source, SutraProblem p, int from, int to, String message) {
        String id = firstQuoted(message);
        if (!message.startsWith("duplicate panel id") || id == null) {
            return;
        }
        for (int n = 2; n < 10; n++) {
            String next = id + "-" + n;
            if (!source.contains(next)) {
                int at = source.lastIndexOf(id, Math.min(to, source.length()) - id.length());
                if (at >= from) {
                    out.add(new Fix(0, at, at + id.length(), next));
                }
                return;
            }
        }
    }

    /** A required top-level key with one possible value: the language level and the version. */
    private static void missing(List<Fix> out, String source, SutraProblem p, String message) {
        String key = firstQuoted(message);
        if (!"version".equals(key) || Pattern.compile("(?m)^version:").matcher(source).find()) {
            return;                                                          // another key: nothing says what it should hold
        }
        int start = 0;
        while (start < source.length() && source.startsWith("#", start)) {    // after the file's leading comments
            int nl = source.indexOf('\n', start);
            start = nl < 0 ? source.length() : nl + 1;
        }
        out.add(new Fix(0, start, start, "version: 1\n"));
    }

    private static void level(List<Fix> out, String source, SutraProblem p, Matcher wanted) {
        if (!wanted.find()) {
            return;
        }
        Matcher written = Pattern.compile("(?m)^rachana:[ \\t]*['\"]?([0-9.]+)").matcher(source);
        if (written.find()) {
            out.add(new Fix(0, written.start(1), written.end(1), wanted.group(1)));
        }
    }

    // ---- names -----------------------------------------------------------------------------------------------------------------------

    private static List<String> named(Collection<String> names, Predicate<String> mayName) {
        return names.stream().filter(mayName).toList();
    }

    private static String firstQuoted(String message) {
        Matcher q = QUOTED.matcher(message);
        return q.find() ? q.group(1) : null;
    }

    private static List<String> listed(String message) {
        Matcher k = KNOWN.matcher(message);
        return k.find() ? split(k.group(1)) : List.of();
    }

    private static List<String> split(String names) {
        List<String> out = new ArrayList<>();
        for (String n : names.split(",")) {
            if (!n.trim().isEmpty()) {
                out.add(n.trim());
            }
        }
        return out;
    }

    private static Set<String> vocabulary(Grammar grammar) {
        Set<String> out = new LinkedHashSet<>(PART_KEYS);
        out.addAll(grammar.keys().keySet());
        for (var kind : grammar.panelKinds()) {
            out.addAll(kind.required());
            out.addAll(kind.optional());
        }
        return out;
    }

    /** The Damerau edit distance (a swap of two neighbours counts once), so {@code tabel} is one step from {@code table}. */
    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
