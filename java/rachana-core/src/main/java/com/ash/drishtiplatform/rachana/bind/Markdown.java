/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.PanelData.Block;
import com.ash.drishtiplatform.rachana.view.PanelData.Span;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The Markdown of a {@code prose} panel parsed on the server into a safe block tree (SPEC 2.11.4, language level 1.4): headings (ATX and
 * setext), paragraphs, emphasis, strong, strike-through, code spans, fenced and indented code with its language word, block quotes,
 * ordered and unordered lists (four deep), tables with column alignment, thematic breaks, hard line breaks, links and images. **No HTML
 * ever travels**: a tag, a comment or an entity is carried as the characters written. A link goes to {@code http:}, {@code https:},
 * {@code mailto:}, a {@code #heading} of the document or a {@code route:<name>?<arg>=<value>} (a page of the host); any other address
 * is dropped and its words stay. An image's source is a handle the host resolves; one it does not becomes its alternative text.
 * Hand-written (no regular expression on the text), linear in the text's length; stateless apart from one parse.
 */
public final class Markdown {

    /** The most blocks of a document; {@code more} counts the ones left out (SPEC 2.11.4). */
    public static final int MAX_BLOCKS = 2_000;
    /** The most characters of text a document carries. */
    public static final int MAX_CHARS = 200_000;
    /** How deep lists nest. */
    public static final int MAX_LIST_DEPTH = 4;
    /** The longest text read at all (the rest is not parsed). */
    private static final int MAX_INPUT = 1_000_000;

    private final Function<String, PanelData.ImageView> images;
    private final int headingShift;
    private final Map<String, Integer> anchors = new LinkedHashMap<>();
    private final List<PanelData.TocEntry> toc = new ArrayList<>();

    private Markdown(Function<String, PanelData.ImageView> images, int level) {
        this.images = images == null ? h -> null : images;
        this.headingShift = Math.max(1, Math.min(4, level)) - 1;
    }

    /**
     * The document {@code text} as a {@code Prose} record: its blocks (at most {@link #MAX_BLOCKS}, at most {@link #MAX_CHARS} characters),
     * the contents list when {@code withToc}, and how many blocks were left out.
     *
     * @param level the heading level a {@code #} is drawn at (1..4)
     * @param images resolves an image's handle to a picture, or gives null (the image is then its words)
     */
    public static PanelData.Prose parse(String text, boolean withToc, int level, Function<String, PanelData.ImageView> images) {
        Markdown md = new Markdown(images, level);
        String src = text == null ? "" : text.length() > MAX_INPUT ? text.substring(0, MAX_INPUT) : text;
        List<Block> all = md.blocks(lines(src), 0);
        List<Block> kept = new ArrayList<>();
        int chars = 0;
        for (Block b : all) {
            int size = size(b);
            if (kept.size() >= MAX_BLOCKS || chars + size > MAX_CHARS) {
                break;
            }
            kept.add(b);
            chars += size;
        }
        List<PanelData.TocEntry> toc = withToc ? md.tocOf(kept) : null;
        return new PanelData.Prose(kept, toc, all.size() - kept.size());
    }

    // ---- addresses (shared with the load-time check) -------------------------------------------------------------------------------

    /** Whether a link may go to {@code address}: {@code http:}, {@code https:}, {@code mailto:}, a {@code #anchor} or a {@code route:}. */
    public static boolean address(String address) {
        String a = address == null ? "" : address.trim();
        String lower = com.ash.drishtiplatform.rachana.internal.CoreText.lower(a);
        return lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") || a.startsWith("#") && a.length() > 1
                || route(a) != null;
    }

    /** Whether {@code src} is a handle (never an address: no scheme, no {@code //}, no leading {@code /}). */
    public static boolean handle(String src) {
        return src != null && !src.isBlank() && !looksLikeAddress(src);
    }

    /** Whether {@code s} is written as an address: a scheme ({@code x:}), {@code //} or a leading {@code /}. */
    public static boolean looksLikeAddress(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim();
        if (t.startsWith("/")) {
            return true;
        }
        int colon = t.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        for (int i = 0; i < colon; i++) {
            char c = t.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '+' || c == '-' || c == '.')) {
                return false;
            }
        }
        return Character.isLetter(t.charAt(0));
    }

    /** {@code route:<name>?<arg>=<value>&...} as a route reference, or null when it is not one. */
    public static PanelData.RouteRef route(String address) {
        if (address == null || !address.startsWith("route:")) {
            return null;
        }
        String rest = address.substring("route:".length());
        int hash = rest.indexOf('#');
        String anchor = hash < 0 || hash == rest.length() - 1 ? null : rest.substring(hash + 1);   // route:name?a=b#place
        if (hash >= 0) {
            rest = rest.substring(0, hash);
        }
        int q = rest.indexOf('?');
        String name = q < 0 ? rest : rest.substring(0, q);
        if (!dotted(name)) {
            return null;
        }
        Map<String, String> args = new LinkedHashMap<>();
        if (q >= 0) {
            for (String pair : rest.substring(q + 1).split("&")) {
                if (pair.isEmpty()) {
                    continue;
                }
                int eq = pair.indexOf('=');
                args.put(eq < 0 ? pair : pair.substring(0, eq), eq < 0 ? "" : pair.substring(eq + 1));
            }
        }
        return new PanelData.RouteRef(name, args, null, anchor);
    }

    private static boolean dotted(String name) {
        if (name.isEmpty()) {
            return false;
        }
        boolean start = true;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (start) {
                if (c < 'a' || c > 'z') {
                    return false;
                }
                start = false;
            } else if (c == '.') {
                start = true;
            } else if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-')) {
                return false;
            }
        }
        return !start;
    }

    /** A template's text outside its {@code ${...}} parts: what the Sutra itself writes (the parts come from data). */
    public static String outsideParts(String template) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            if (template.startsWith("${", i)) {
                int depth = 0;
                int j = i + 2;
                for (; j < template.length(); j++) {
                    char c = template.charAt(j);
                    if (c == '{') {
                        depth++;
                    } else if (c == '}') {
                        if (depth == 0) {
                            break;
                        }
                        depth--;
                    }
                }
                i = j + 1;
                out.append(' ');
            } else {
                out.append(template.charAt(i++));
            }
        }
        return out.toString();
    }

    // ---- blocks --------------------------------------------------------------------------------------------------------------------

    private static List<String> lines(String s) {
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= s.length(); i++) {
            if (i == s.length() || s.charAt(i) == '\n') {
                String line = s.substring(start, i);
                out.add(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
                start = i + 1;
            }
        }
        return out;
    }

    private static boolean blank(String l) {
        return l.isBlank();
    }

    private static int indent(String l) {
        int n = 0;
        for (int i = 0; i < l.length(); i++) {
            char c = l.charAt(i);
            if (c == ' ') {
                n++;
            } else if (c == '\t') {
                n += 4 - n % 4;
            } else {
                break;
            }
        }
        return n;
    }

    /** {@code l} without {@code n} columns of leading indentation (a tab counts to the next multiple of four). */
    private static String unindent(String l, int n) {
        int col = 0;
        int i = 0;
        while (i < l.length() && col < n) {
            char c = l.charAt(i);
            if (c == ' ') {
                col++;
            } else if (c == '\t') {
                col += 4 - col % 4;
            } else {
                break;
            }
            i++;
        }
        return (col > n ? " ".repeat(col - n) : "") + l.substring(i);
    }

    private List<Block> blocks(List<String> lines, int listDepth) {
        List<Block> out = new ArrayList<>();
        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            if (blank(line)) {
                i++;
                continue;
            }
            int ind = indent(line);
            String t = line.trim();
            if (ind >= 4) {                                                    // indented code
                StringBuilder code = new StringBuilder();
                int j = i;
                int lastText = i;
                while (j < lines.size() && (blank(lines.get(j)) || indent(lines.get(j)) >= 4)) {
                    if (!blank(lines.get(j))) {
                        lastText = j;
                    }
                    j++;
                }
                for (int k = i; k <= lastText; k++) {
                    code.append(k > i ? "\n" : "").append(unindent(lines.get(k), 4));
                }
                out.add(new Block("code", null, null, null, null, null, null, null, code.toString(), null, null, null, null));
                i = lastText + 1;
                continue;
            }
            String fence = fence(t);
            if (fence != null) {                                               // fenced code
                String lang = t.substring(fence.length()).trim();
                int sp = lang.indexOf(' ');
                lang = sp < 0 ? lang : lang.substring(0, sp);
                StringBuilder code = new StringBuilder();
                int j = i + 1;
                boolean first = true;
                while (j < lines.size() && !closes(lines.get(j).trim(), fence)) {
                    code.append(first ? "" : "\n").append(unindent(lines.get(j), ind));
                    first = false;
                    j++;
                }
                out.add(new Block("code", null, null, null, null, null, null, lang.isEmpty() ? null : lang, code.toString(), null, null, null, null));
                i = Math.min(j + 1, lines.size());
                continue;
            }
            int hashes = atx(t);
            if (hashes > 0) {
                String words = t.substring(hashes).trim();
                words = closingHashes(words);
                out.add(heading(hashes, words));
                i++;
                continue;
            }
            if (rule(t)) {
                out.add(Block.of("rule"));
                i++;
                continue;
            }
            if (t.startsWith(">")) {                                           // a block quote
                List<String> inner = new ArrayList<>();
                int j = i;
                while (j < lines.size() && !blank(lines.get(j))) {
                    String q = lines.get(j).trim();
                    if (q.startsWith(">")) {
                        q = q.substring(1);
                        inner.add(q.startsWith(" ") ? q.substring(1) : q);
                    } else {
                        inner.add(q);                                          // a lazy line of the quote's paragraph
                    }
                    j++;
                }
                out.add(new Block("quote", null, null, null, null, null, null, null, null, blocks(inner, listDepth), null, null, null));
                i = j;
                continue;
            }
            Marker mk = marker(line);
            if (mk != null && listDepth < MAX_LIST_DEPTH) {
                i = list(lines, i, mk, listDepth, out);
                continue;
            }
            if (i + 1 < lines.size() && t.contains("|") && delimiterRow(lines.get(i + 1).trim()) != null
                    && cells(t).size() == delimiterRow(lines.get(i + 1).trim()).size()) {
                i = table(lines, i, out);
                continue;
            }
            // a paragraph: until a blank line or the start of another block
            List<String> para = new ArrayList<>();
            para.add(line);
            int j = i + 1;
            while (j < lines.size()) {
                String n = lines.get(j);
                String nt = n.trim();
                if (blank(n) || fence(nt) != null || atx(nt) > 0 || nt.startsWith(">") || marker(n) != null && !nt.isEmpty() && indent(n) < 4
                        && startsList(n)) {
                    break;
                }
                if (setext(nt) > 0) {                                          // the paragraph's lines are a heading
                    break;
                }
                if (rule(nt)) {
                    break;
                }
                para.add(n);
                j++;
            }
            if (j < lines.size() && setext(lines.get(j).trim()) > 0) {
                out.add(heading(setext(lines.get(j).trim()), joined(para).replace('\n', ' ')));
                i = j + 1;
                continue;
            }
            out.add(new Block("para", null, null, inline(joinedWithBreaks(para)), null, null, null, null, null, null, null, null, null));
            i = j;
        }
        return out;
    }

    private Block heading(int hashes, String words) {
        int level = Math.min(6, hashes + headingShift);
        String anchor = anchor(words);
        return new Block("heading", level, anchor, inline(words), null, null, null, null, null, null, null, null, null);
    }

    private static boolean startsList(String n) {
        Marker m = marker(n);
        return m != null && (!m.ordered || m.start == 1);
    }

    private static String fence(String t) {
        for (String f : new String[] {"```", "~~~"}) {
            if (t.startsWith(f)) {
                int n = 0;
                while (n < t.length() && t.charAt(n) == f.charAt(0)) {
                    n++;
                }
                String rest = t.substring(n);
                if (f.charAt(0) == '`' && rest.contains("`")) {
                    return null;
                }
                return t.substring(0, n);
            }
        }
        return null;
    }

    private static boolean closes(String t, String fence) {
        if (!t.startsWith(fence)) {
            return false;
        }
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) != fence.charAt(0)) {
                return false;
            }
        }
        return true;
    }

    private static int atx(String t) {
        int n = 0;
        while (n < t.length() && t.charAt(n) == '#') {
            n++;
        }
        return n >= 1 && n <= 6 && (n == t.length() || t.charAt(n) == ' ' || t.charAt(n) == '\t') ? n : 0;
    }

    private static String closingHashes(String words) {
        int end = words.length();
        while (end > 0 && words.charAt(end - 1) == '#') {
            end--;
        }
        if (end < words.length() && (end == 0 || words.charAt(end - 1) == ' ')) {
            return words.substring(0, end).trim();
        }
        return words;
    }

    private static boolean rule(String t) {
        if (t.length() < 3) {
            return false;
        }
        char c = t.charAt(0);
        if (c != '-' && c != '*' && c != '_') {
            return false;
        }
        int count = 0;
        for (int i = 0; i < t.length(); i++) {
            char x = t.charAt(i);
            if (x == c) {
                count++;
            } else if (x != ' ' && x != '\t') {
                return false;
            }
        }
        return count >= 3;
    }

    private static int setext(String t) {
        if (t.isEmpty()) {
            return 0;
        }
        char c = t.charAt(0);
        if (c != '=' && c != '-') {
            return 0;
        }
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) != c) {
                return 0;
            }
        }
        return c == '=' ? 1 : 2;
    }

    private static String joined(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            sb.append(i > 0 ? "\n" : "").append(lines.get(i).trim());
        }
        return sb.toString();
    }

    /** The paragraph's lines joined, a hard break (two spaces or a backslash at a line's end) kept as {@code \u0000}. */
    private static String joinedWithBreaks(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String l = com.ash.drishtiplatform.rachana.internal.CoreText.strip(raw);
            boolean last = i == lines.size() - 1;
            boolean hard = !last && (raw.endsWith("  ") || l.endsWith("\\") && !l.endsWith("\\\\"));
            if (hard && l.endsWith("\\")) {
                l = l.substring(0, l.length() - 1);
            }
            sb.append(l);
            if (!last) {
                sb.append(hard ? "\u0000" : "\n");
            }
        }
        return sb.toString();
    }

    // ---- lists ---------------------------------------------------------------------------------------------------------------------

    private record Marker(boolean ordered, int start, char kind, int indent, int width) {}

    /** The list marker at the start of {@code line}: {@code -}, {@code *}, {@code +}, or digits and {@code .} or {@code )}; null for none. */
    private static Marker marker(String line) {
        int ind = indent(line);
        String t = line.trim();
        if (t.isEmpty() || ind >= 4) {
            return null;
        }
        char c = t.charAt(0);
        if ((c == '-' || c == '*' || c == '+') && (t.length() == 1 || t.charAt(1) == ' ' || t.charAt(1) == '\t')) {
            if (rule(t)) {
                return null;
            }
            return new Marker(false, 0, c, ind, 2);
        }
        int d = 0;
        while (d < t.length() && d < 9 && Character.isDigit(t.charAt(d))) {
            d++;
        }
        if (d > 0 && d < t.length() && (t.charAt(d) == '.' || t.charAt(d) == ')') && (d + 1 == t.length() || t.charAt(d + 1) == ' ')) {
            return new Marker(true, Integer.parseInt(t.substring(0, d)), t.charAt(d), ind, d + 2);
        }
        return null;
    }

    private int list(List<String> lines, int i, Marker first, int depth, List<Block> out) {
        List<List<Block>> items = new ArrayList<>();
        int j = i;
        while (j < lines.size()) {
            Marker m = marker(lines.get(j));
            if (m == null || m.ordered != first.ordered || m.kind != first.kind || m.indent > first.indent + 3 || m.indent < first.indent) {
                break;
            }
            int content = m.indent + m.width;
            List<String> item = new ArrayList<>();
            String head = lines.get(j).trim();
            int cut = m.width - 1;
            item.add(head.length() > cut ? head.substring(cut).trim() : "");
            j++;
            boolean sawBlank = false;
            while (j < lines.size()) {
                String l = lines.get(j);
                if (blank(l)) {
                    sawBlank = true;
                    item.add("");
                    j++;
                    continue;
                }
                if (indent(l) >= content) {
                    item.add(unindent(l, content));
                    sawBlank = false;
                    j++;
                    continue;
                }
                Marker next = marker(l);
                if (sawBlank || next != null || fence(l.trim()) != null || atx(l.trim()) > 0 || l.trim().startsWith(">") || rule(l.trim())) {
                    break;
                }
                item.add(l.trim());                                            // a lazy line of the item's paragraph
                j++;
            }
            while (!item.isEmpty() && item.get(item.size() - 1).isEmpty()) {
                item.remove(item.size() - 1);
            }
            items.add(blocks(item, depth + 1));
            while (j < lines.size() && blank(lines.get(j))) {
                Marker after = j + 1 < lines.size() ? marker(lines.get(j + 1)) : null;
                if (after == null || after.ordered != first.ordered || after.kind != first.kind || after.indent != first.indent) {
                    break;
                }
                j++;
            }
        }
        out.add(new Block("list", null, null, null, first.ordered, first.ordered ? first.start : null, items, null, null, null, null, null, null));
        return j;
    }

    // ---- tables --------------------------------------------------------------------------------------------------------------------

    private static List<String> delimiterRow(String t) {
        List<String> cells = cells(t);
        if (cells.isEmpty() || !t.contains("-")) {
            return null;
        }
        List<String> aligns = new ArrayList<>();
        for (String c : cells) {
            String x = c.trim();
            boolean left = x.startsWith(":");
            boolean right = x.endsWith(":");
            String dashes = x.substring(left ? 1 : 0, Math.max(left ? 1 : 0, x.length() - (right ? 1 : 0)));
            if (dashes.isEmpty() || !dashes.chars().allMatch(ch -> ch == '-')) {
                return null;
            }
            aligns.add(left && right ? "center" : right ? "right" : left ? "left" : "");
        }
        return aligns;
    }

    /** The cells of a table line: split at {@code |} that is not escaped and not inside a code span; outer pipes dropped. */
    private static List<String> cells(String t) {
        String s = t.trim();
        if (s.startsWith("|")) {
            s = s.substring(1);
        }
        if (s.endsWith("|") && !s.endsWith("\\|")) {
            s = s.substring(0, s.length() - 1);
        }
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean code = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length() && s.charAt(i + 1) == '|') {
                cur.append('|');
                i++;
            } else if (c == '`') {
                code = !code;
                cur.append(c);
            } else if (c == '|' && !code) {
                out.add(cur.toString().trim());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString().trim());
        return out;
    }

    private int table(List<String> lines, int i, List<Block> out) {
        List<String> head = cells(lines.get(i).trim());
        List<String> aligns = delimiterRow(lines.get(i + 1).trim());
        List<PanelData.ProseColumn> columns = new ArrayList<>();
        for (int k = 0; k < head.size(); k++) {
            columns.add(new PanelData.ProseColumn(inline(head.get(k)), aligns.get(k).isEmpty() ? null : aligns.get(k)));
        }
        List<List<List<Span>>> rows = new ArrayList<>();
        int j = i + 2;
        while (j < lines.size() && !blank(lines.get(j)) && lines.get(j).contains("|")) {
            List<String> cs = cells(lines.get(j).trim());
            List<List<Span>> row = new ArrayList<>();
            for (int k = 0; k < head.size(); k++) {
                row.add(inline(k < cs.size() ? cs.get(k) : ""));
            }
            rows.add(row);
            j++;
        }
        out.add(new Block("table", null, null, null, null, null, null, null, null, null, columns, rows, null));
        return j;
    }

    // ---- inline --------------------------------------------------------------------------------------------------------------------

    /** The marks in force while a run of text is read. */
    private record Marks(boolean em, boolean strong, boolean strike) {
        Marks with(char m) {
            return switch (m) {
                case 'e' -> new Marks(true, strong, strike);
                case 's' -> new Marks(em, true, strike);
                default -> new Marks(em, strong, true);
            };
        }
    }

    private List<Span> inline(String text) {
        List<Span> out = new ArrayList<>();
        inline(text, new Marks(false, false, false), out, 0);
        return merged(out);
    }

    private void inline(String s, Marks marks, List<Span> out, int depth) {
        StringBuilder buf = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\u0000') {                                               // a hard line break
                flush(buf, marks, out);
                out.add(new Span("", false, false, false, false, true, null, null, null));
                i++;
                continue;
            }
            if (c == '\\' && i + 1 < s.length() && punctuation(s.charAt(i + 1))) {
                buf.append(s.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '`') {
                int n = run(s, i, '`');
                int close = findRun(s, i + n, '`', n);
                if (close > 0) {
                    flush(buf, marks, out);
                    String code = s.substring(i + n, close).replace('\n', ' ');
                    if (code.length() > 2 && code.startsWith(" ") && code.endsWith(" ") && !code.isBlank()) {
                        code = code.substring(1, code.length() - 1);
                    }
                    out.add(new Span(code, marks.em(), marks.strong(), marks.strike(), true, false, null, null, null));
                    i = close + n;
                    continue;
                }
                buf.append(s, i, i + n);
                i += n;
                continue;
            }
            if (c == '!' && i + 1 < s.length() && s.charAt(i + 1) == '[' || c == '[') {
                boolean image = c == '!';
                int open = image ? i + 1 : i;
                int closeText = matching(s, open, '[', ']');
                if (closeText > 0 && closeText + 1 < s.length() && s.charAt(closeText + 1) == '(') {
                    int closeAddr = matching(s, closeText + 1, '(', ')');
                    if (closeAddr > 0) {
                        flush(buf, marks, out);
                        String words = s.substring(open + 1, closeText);
                        String address = destination(s.substring(closeText + 2, closeAddr));
                        if (image) {
                            image(words, address, marks, out);
                        } else {
                            link(words, address, marks, out, depth);
                        }
                        i = closeAddr + 1;
                        continue;
                    }
                }
            }
            if (c == '<') {                                                    // an autolink <https://...>; any other '<' is a character
                int close = s.indexOf('>', i + 1);
                if (close > 0) {
                    String inside = s.substring(i + 1, close);
                    if (!inside.contains(" ") && (inside.startsWith("http://") || inside.startsWith("https://") || inside.startsWith("mailto:"))) {
                        flush(buf, marks, out);
                        out.add(new Span(inside, marks.em(), marks.strong(), marks.strike(), false, false, inside, null, null));
                        i = close + 1;
                        continue;
                    }
                }
            }
            if ((c == '*' || c == '_' || c == '~') && depth < 16) {
                int n = run(s, i, c);
                int use = c == '~' ? (n >= 2 ? 2 : 0) : Math.min(n, 2);
                if (use > 0 && opens(s, i, use, c)) {
                    int close = closer(s, i + use, c, use);
                    if (close > 0) {
                        flush(buf, marks, out);
                        Marks inner = c == '~' ? marks.with('x') : use == 2 ? marks.with('s') : marks.with('e');
                        inline(s.substring(i + use, close), inner, out, depth + 1);
                        i = close + use;
                        continue;
                    }
                }
                buf.append(s, i, i + n);
                i += n;
                continue;
            }
            buf.append(c == '\n' ? ' ' : c);
            i++;
        }
        flush(buf, marks, out);
    }

    /** A space, a tab or a line break (no runtime table: the same on every runtime). */
    private static boolean space(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f';
    }

    private static boolean punctuation(char c) {
        return "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~".indexOf(c) >= 0;
    }

    private static int run(String s, int i, char c) {
        int n = 0;
        while (i + n < s.length() && s.charAt(i + n) == c) {
            n++;
        }
        return n;
    }

    private static int findRun(String s, int from, char c, int n) {
        int i = from;
        while (i < s.length()) {
            if (s.charAt(i) == c) {
                int r = run(s, i, c);
                if (r == n) {
                    return i;
                }
                i += r;
            } else {
                i++;
            }
        }
        return -1;
    }

    /** The index of the bracket that closes the one at {@code open}, or -1. */
    private static int matching(String s, int open, char o, char c) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char x = s.charAt(i);
            if (x == '\\') {
                i++;
            } else if (x == o) {
                depth++;
            } else if (x == c && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    /** A link's destination without its title ({@code url "title"}) and angle brackets. */
    private static String destination(String inside) {
        String t = inside.trim();
        if (t.startsWith("<")) {
            int close = t.indexOf('>');
            return close > 0 ? t.substring(1, close) : t;
        }
        int sp = t.indexOf(' ');
        return sp < 0 ? t : t.substring(0, sp);
    }

    private static boolean opens(String s, int i, int n, char c) {
        int after = i + n;
        if (after >= s.length() || space(s.charAt(after))) {
            return false;
        }
        return c != '_' || i == 0 || !Character.isLetterOrDigit(s.charAt(i - 1));
    }

    private static int closer(String s, int from, char c, int n) {
        int i = from;
        while (i < s.length()) {
            char x = s.charAt(i);
            if (x == '\\') {
                i += 2;
                continue;
            }
            if (x == '`') {
                int r = run(s, i, '`');
                int close = findRun(s, i + r, '`', r);
                i = close > 0 ? close + r : i + r;
                continue;
            }
            if (x == c) {
                int r = run(s, i, c);
                boolean after = i + r >= s.length() || !Character.isLetterOrDigit(s.charAt(i + r)) || c != '_';
                if (r >= n && i > from && !space(s.charAt(i - 1)) && after) {
                    return r > n && n == 1 ? i + r - 1 : i;
                }
                i += r;
                continue;
            }
            i++;
        }
        return -1;
    }

    private void link(String words, String address, Marks marks, List<Span> out, int depth) {
        List<Span> inner = new ArrayList<>();
        inline(words, marks, inner, depth + 1);
        String href = null;
        PanelData.RouteRef route = route(address);
        if (route == null && address(address)) {
            href = address;
        }
        for (Span w : inner) {                                                // an address prose does not take: the words stay, the link goes
            out.add(new Span(w.text(), w.em(), w.strong(), w.strike(), w.code(), w.br(), href, route, w.image()));
        }
    }

    private void image(String alt, String src, Marks marks, List<Span> out) {
        PanelData.ImageView picture = handle(src) ? images.apply(src) : null;
        if (picture == null) {
            out.add(new Span(alt, marks.em(), marks.strong(), marks.strike(), false, false, null, null, null));
        } else {
            out.add(new Span(alt, marks.em(), marks.strong(), marks.strike(), false, false, null, null, picture));
        }
    }

    private static void flush(StringBuilder buf, Marks marks, List<Span> out) {
        if (buf.length() > 0) {
            out.add(new Span(buf.toString(), marks.em(), marks.strong(), marks.strike(), false, false, null, null, null));
            buf.setLength(0);
        }
    }

    /** Adjacent runs with the same marks and no link, picture or break joined into one. */
    private static List<Span> merged(List<Span> spans) {
        List<Span> out = new ArrayList<>();
        for (Span s : spans) {
            Span last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && plainRun(last) && plainRun(s) && last.em() == s.em() && last.strong() == s.strong() && last.strike() == s.strike()
                    && last.code() == s.code() && !last.code()) {
                out.set(out.size() - 1, new Span(last.text() + s.text(), s.em(), s.strong(), s.strike(), false, false, null, null, null));
            } else {
                out.add(s);
            }
        }
        return out;
    }

    private static boolean plainRun(Span s) {
        return !s.br() && s.href() == null && s.route() == null && s.image() == null;
    }

    // ---- anchors and the contents ------------------------------------------------------------------------------------------------

    /** The heading's anchor: its words in lower case, each run of other characters than letters and digits a {@code -}, none at either end; a repeat numbered. */
    private String anchor(String words) {
        String plain = plainText(inline(words));
        StringBuilder sb = new StringBuilder();
        boolean dash = false;
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                if (dash && sb.length() > 0) {
                    sb.append('-');
                }
                sb.append((char) com.ash.drishtiplatform.rachana.internal.CoreText.lower(c));
                dash = false;
            } else {
                dash = true;
            }
        }
        String base = sb.length() == 0 ? "section" : sb.toString();
        int seen = anchors.merge(base, 1, Integer::sum);
        return seen == 1 ? base : base + "-" + seen;
    }

    private static String plainText(List<Span> spans) {
        StringBuilder sb = new StringBuilder();
        spans.forEach(s -> sb.append(s.text()));
        return sb.toString();
    }

    private List<PanelData.TocEntry> tocOf(List<Block> blocks) {
        for (Block b : blocks) {
            if ("heading".equals(b.is())) {
                toc.add(new PanelData.TocEntry(b.level(), plainText(b.spans()), b.anchor()));
            }
        }
        return toc;
    }

    /** The characters of text a block carries. */
    private static int size(Block b) {
        int n = b.text() == null ? 0 : b.text().length();
        n += spans(b.spans());
        if (b.items() != null) {
            for (List<Block> item : b.items()) {
                for (Block x : item) {
                    n += size(x);
                }
            }
        }
        if (b.blocks() != null) {
            for (Block x : b.blocks()) {
                n += size(x);
            }
        }
        if (b.columns() != null) {
            for (PanelData.ProseColumn c : b.columns()) {
                n += spans(c.spans());
            }
        }
        if (b.rows() != null) {
            for (List<List<Span>> row : b.rows()) {
                for (List<Span> cell : row) {
                    n += spans(cell);
                }
            }
        }
        return n;
    }

    private static int spans(List<Span> spans) {
        int n = 0;
        if (spans != null) {
            for (Span s : spans) {
                n += s.text().length();
            }
        }
        return n;
    }
}
