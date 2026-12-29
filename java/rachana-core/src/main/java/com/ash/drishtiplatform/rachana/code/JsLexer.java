/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

/**
 * The lexical grammar of a classic script (ECMAScript 2024, clause 12), read without running anything. The parser pulls one token at
 * a time; a {@code /} and a {@code }} that the parser reads as the start of a regular expression or the rest of a template are scanned
 * again from their offset ({@link #regex}, {@link #templateRest}), which is how the grammar itself tells them apart.
 *
 * <p>Stricter than the language, so that the check never reads code differently from a browser: a name is ASCII only and holds no
 * escape; the HTML-like comments of Annex B ({@code <!--}, and {@code -->} at the start of a line) are refused.
 */
final class JsLexer {

    /** Token kinds. */
    enum Kind { NAME, PRIVATE, PUNCT, STRING, NUMBER, TEMPLATE, REGEX, EOF }

    /** One token. {@code value} is the name, the punctuator, the decoded string or the cooked template part (null when invalid). */
    static final class Token {
        final Kind kind;
        final String value;
        final int start;
        final int end;
        final int line;
        final int column;
        final boolean newlineBefore;
        /** A template part: true when it ends the template (a backtick), false when it ends with {@code ${}. */
        final boolean tail;

        Token(Kind kind, String value, int start, int end, int line, int column, boolean newlineBefore, boolean tail) {
            this.kind = kind;
            this.value = value;
            this.start = start;
            this.end = end;
            this.line = line;
            this.column = column;
            this.newlineBefore = newlineBefore;
            this.tail = tail;
        }

        boolean is(String punct) {
            return kind == Kind.PUNCT && value.equals(punct);
        }

        boolean isName(String name) {
            return kind == Kind.NAME && value.equals(name);
        }
    }

    private static final String[] PUNCTS = {
        ">>>=", "...", "===", "!==", "**=", "<<=", ">>=", ">>>", "&&=", "||=", "??=",
        "=>", "==", "!=", "<=", ">=", "&&", "||", "??", "?.", "++", "--", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>", "**",
        "{", "}", "(", ")", "[", "]", ";", ",", "<", ">", "+", "-", "*", "/", "%", "&", "|", "^", "!", "~", "?", ":", "=", ".", "@" };

    private final String src;
    private int pos;
    private int line = 1;
    private int lineStart;

    JsLexer(String src) {
        this.src = src;
        if (src.startsWith("#!")) {                        // a hashbang comment (ES2023): the first line only
            while (pos < src.length() && !lineTerminator(src.charAt(pos))) {
                pos++;
            }
        }
    }

    /** Where the lexer stands, to scan ahead and come back ({@link #reset}). */
    int[] mark() {
        return new int[] {pos, line, lineStart};
    }

    void reset(int[] mark) {
        pos = mark[0];
        line = mark[1];
        lineStart = mark[2];
    }

    /** The next token; the start of a regular expression or of a template's rest is read again by the parser. */
    Token next() {
        boolean nl = skipSpace();
        int start = pos;
        int ln = line;
        int col = pos - lineStart + 1;
        if (pos >= src.length()) {
            return new Token(Kind.EOF, "", pos, pos, ln, col, nl, false);
        }
        char c = src.charAt(pos);
        if (asciiNameStart(c)) {
            pos++;
            while (pos < src.length() && asciiNamePart(src.charAt(pos))) {
                pos++;
            }
            checkNameEnd();
            return new Token(Kind.NAME, src.substring(start, pos), start, pos, ln, col, nl, false);
        }
        if (c == '#') {
            pos++;
            if (pos >= src.length() || !asciiNameStart(src.charAt(pos))) {
                throw error("a # that does not start a private name", start);
            }
            while (pos < src.length() && asciiNamePart(src.charAt(pos))) {
                pos++;
            }
            checkNameEnd();
            return new Token(Kind.PRIVATE, src.substring(start + 1, pos), start, pos, ln, col, nl, false);
        }
        if (c >= '0' && c <= '9' || c == '.' && pos + 1 < src.length() && digit(src.charAt(pos + 1))) {
            number();
            return new Token(Kind.NUMBER, src.substring(start, pos), start, pos, ln, col, nl, false);
        }
        if (c == '"' || c == '\'') {
            String v = string(c);
            return new Token(Kind.STRING, v, start, pos, ln, col, nl, false);
        }
        if (c == '`') {
            pos++;
            return template(start, ln, col, nl);
        }
        if (c == '\\') {
            throw error("an escape in a name: write the name plainly", start);
        }
        if (c > 0x7E) {
            throw error("a character outside ASCII outside a string, a template or a comment (U+" + hex4(c) + ")", start);
        }
        if (c == '<' && src.startsWith("<!--", pos)) {
            throw error("an HTML-like comment (<!--) is not part of a bundle", start);
        }
        if (c == '-' && src.startsWith("-->", pos) && (nl || start == 0 || onlySpaceBefore(start))) {
            throw error("an HTML-like comment (--> at the start of a line) is not part of a bundle", start);
        }
        if (c == '?' && src.startsWith("?.", pos) && pos + 2 < src.length() && digit(src.charAt(pos + 2))) {
            pos++;
            return new Token(Kind.PUNCT, "?", start, pos, ln, col, nl, false);
        }
        for (String p : PUNCTS) {
            if (src.startsWith(p, pos)) {
                pos += p.length();
                return new Token(Kind.PUNCT, p, start, pos, ln, col, nl, false);
            }
        }
        throw error("a character that starts no token: '" + c + "'", start);
    }

    /** The token {@code t} ({@code /} or {@code /=}) read again as a regular expression literal. */
    Token regex(Token t) {
        pos = t.start + 1;
        boolean inClass = false;
        while (true) {
            if (pos >= src.length() || lineTerminator(src.charAt(pos))) {
                throw error("a regular expression without its closing /", t.start);
            }
            char c = src.charAt(pos++);
            if (c == '\\') {
                if (pos >= src.length() || lineTerminator(src.charAt(pos))) {
                    throw error("a regular expression without its closing /", t.start);
                }
                pos++;
            } else if (c == '[') {
                inClass = true;
            } else if (c == ']') {
                inClass = false;
            } else if (c == '/' && !inClass) {
                break;
            }
        }
        int flagsAt = pos;
        while (pos < src.length() && asciiNamePart(src.charAt(pos))) {
            char f = src.charAt(pos);
            if ("dgimsuyv".indexOf(f) < 0 || src.substring(flagsAt, pos).indexOf(f) >= 0) {
                throw error("a regular expression flag that is unknown or written twice: " + f, pos);
            }
            pos++;
        }
        checkNameEnd();
        return new Token(Kind.REGEX, src.substring(t.start, pos), t.start, pos, t.line, t.column, t.newlineBefore, false);
    }

    /** The token {@code t} (a {@code }} closing a template substitution) read again as the template's next part. */
    Token templateRest(Token t) {
        pos = t.start + 1;
        return template(t.start, t.line, t.column, t.newlineBefore);
    }

    // ---- scanning ----

    private Token template(int start, int ln, int col, boolean nl) {
        StringBuilder cooked = new StringBuilder();
        boolean valid = true;
        while (true) {
            if (pos >= src.length()) {
                throw error("a template without its closing backtick", start);
            }
            char c = src.charAt(pos);
            if (c == '`') {
                pos++;
                return new Token(Kind.TEMPLATE, valid ? cooked.toString() : null, start, pos, ln, col, nl, true);
            }
            if (c == '$' && pos + 1 < src.length() && src.charAt(pos + 1) == '{') {
                pos += 2;
                return new Token(Kind.TEMPLATE, valid ? cooked.toString() : null, start, pos, ln, col, nl, false);
            }
            if (c == '\\') {
                int at = pos;
                try {
                    escape(cooked, true);
                } catch (JsSyntaxError e) {
                    valid = false;                         // an invalid escape is allowed in a tagged template; its cooked value is undefined
                    pos = Math.max(pos, at + 2);
                }
                continue;
            }
            if (c == '\r') {                               // CR and CRLF are LF in the cooked value
                pos++;
                if (pos < src.length() && src.charAt(pos) == '\n') {
                    pos++;
                }
                newLine();
                cooked.append('\n');
                continue;
            }
            if (lineTerminator(c)) {
                pos++;
                newLine();
                cooked.append(c);
                continue;
            }
            cooked.append(c);
            pos++;
        }
    }

    private String string(char quote) {
        int start = pos;
        pos++;
        StringBuilder out = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                throw error("a string without its closing quote", start);
            }
            char c = src.charAt(pos);
            if (c == quote) {
                pos++;
                return out.toString();
            }
            if (c == '\n' || c == '\r') {
                throw error("a line break inside a string", pos);
            }
            if (c == '\\') {
                escape(out, false);
                continue;
            }
            out.append(c);
            pos++;
        }
    }

    /** One escape at {@code pos} (the backslash), its value appended. */
    private void escape(StringBuilder out, boolean template) {
        int at = pos;
        pos++;
        if (pos >= src.length()) {
            throw error("an escape at the end of the text", at);
        }
        char c = src.charAt(pos++);
        switch (c) {
            case 'n' -> out.append('\n');
            case 't' -> out.append('\t');
            case 'r' -> out.append('\r');
            case 'b' -> out.append('\b');
            case 'f' -> out.append('\f');
            case 'v' -> out.append('\u000B');
            case 'x' -> out.append((char) hexDigits(2, at));
            case 'u' -> {
                if (pos < src.length() && src.charAt(pos) == '{') {
                    pos++;
                    int v = 0;
                    int n = 0;
                    while (pos < src.length() && src.charAt(pos) != '}') {
                        int d = Character.digit(src.charAt(pos), 16);
                        if (d < 0 || (v = v * 16 + d) > 0x10FFFF) {
                            throw error("a \\u{...} escape that is not a code point", at);
                        }
                        pos++;
                        n++;
                    }
                    if (n == 0 || pos >= src.length()) {
                        throw error("a \\u{...} escape that is not a code point", at);
                    }
                    pos++;
                    out.appendCodePoint(v);
                } else {
                    out.append((char) hexDigits(4, at));
                }
            }
            case '\r' -> {
                if (pos < src.length() && src.charAt(pos) == '\n') {
                    pos++;
                }
                newLine();
            }
            case '\n', '\u2028', '\u2029' -> newLine();
            default -> {
                if (c >= '0' && c <= '7') {
                    if (template && !(c == '0' && (pos >= src.length() || !digit(src.charAt(pos))))) {
                        throw error("an octal escape in a template", at);
                    }
                    int v = c - '0';
                    int max = c <= '3' ? 2 : 1;
                    for (int i = 0; i < max && pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '7'; i++) {
                        v = v * 8 + (src.charAt(pos++) - '0');
                    }
                    out.append((char) v);
                } else if ((c == '8' || c == '9') && template) {
                    throw error("\\8 or \\9 in a template", at);
                } else {
                    out.append(c);
                }
            }
        }
    }

    private int hexDigits(int n, int at) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            int d = pos < src.length() ? Character.digit(src.charAt(pos), 16) : -1;
            if (d < 0) {
                throw error("an escape with too few hex digits", at);
            }
            v = v * 16 + d;
            pos++;
        }
        return v;
    }

    private void number() {
        int start = pos;
        char c = src.charAt(pos);
        if (c == '0' && pos + 1 < src.length() && "xXoObB".indexOf(src.charAt(pos + 1)) >= 0) {
            char k = Character.toLowerCase(src.charAt(pos + 1));
            int radix = k == 'x' ? 16 : k == 'o' ? 8 : 2;
            pos += 2;
            digits(radix, start);
            if (pos < src.length() && src.charAt(pos) == 'n') {
                pos++;
            }
            checkNameEnd();
            return;
        }
        if (c == '0' && pos + 1 < src.length() && digit(src.charAt(pos + 1))) {      // a legacy octal or a decimal with a leading 0
            while (pos < src.length() && digit(src.charAt(pos))) {
                pos++;
            }
            checkNameEnd();
            return;
        }
        if (c != '.') {
            digits(10, start);
        }
        boolean big = false;
        if (pos < src.length() && src.charAt(pos) == 'n') {
            pos++;
            big = true;
        }
        if (!big && pos < src.length() && src.charAt(pos) == '.') {
            pos++;
            if (pos < src.length() && digit(src.charAt(pos))) {
                digits(10, start);
            }
        }
        if (!big && pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
            pos++;
            if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                pos++;
            }
            if (pos >= src.length() || !digit(src.charAt(pos))) {
                throw error("a number whose exponent has no digits", start);
            }
            digits(10, start);
        }
        checkNameEnd();
    }

    private void digits(int radix, int start) {
        int n = 0;
        boolean lastSep = false;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '_') {
                if (n == 0 || lastSep) {
                    throw error("a misplaced numeric separator", start);
                }
                lastSep = true;
            } else if (Character.digit(c, radix) >= 0 && c < 0x80) {
                lastSep = false;
                n++;
            } else {
                break;
            }
            pos++;
        }
        if (n == 0 || lastSep) {
            throw error("a number without digits where they are needed", start);
        }
    }

    private void checkNameEnd() {
        if (pos < src.length()) {
            char c = src.charAt(pos);
            if (asciiNamePart(c) || c == '\\' || c > 0x7E && !space(c) && !lineTerminator(c)) {
                throw error("a name or a number runs into a character it cannot hold", pos);
            }
        }
    }

    /** Skips white space and comments; true when a line terminator was among them. */
    private boolean skipSpace() {
        boolean nl = false;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '\r') {
                pos++;
                if (pos < src.length() && src.charAt(pos) == '\n') {
                    pos++;
                }
                newLine();
                nl = true;
            } else if (lineTerminator(c)) {
                pos++;
                newLine();
                nl = true;
            } else if (space(c)) {
                pos++;
            } else if (c == '/' && pos + 1 < src.length() && src.charAt(pos + 1) == '/') {
                while (pos < src.length() && !lineTerminator(src.charAt(pos))) {
                    pos++;
                }
            } else if (c == '/' && pos + 1 < src.length() && src.charAt(pos + 1) == '*') {
                int start = pos;
                int endAt = src.indexOf("*/", pos + 2);
                if (endAt < 0) {
                    throw error("a comment without its closing */", start);
                }
                while (pos < endAt) {
                    char d = src.charAt(pos++);
                    if (d == '\r' && pos < endAt && src.charAt(pos) == '\n') {
                        pos++;
                    }
                    if (lineTerminator(d)) {
                        newLine();
                        nl = true;
                    }
                }
                pos = endAt + 2;
            } else {
                break;
            }
        }
        return nl;
    }

    private boolean onlySpaceBefore(int at) {
        for (int i = lineStart; i < at; i++) {
            if (!space(src.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private void newLine() {
        line++;
        lineStart = pos;
    }

    JsSyntaxError error(String message, int at) {
        int ln = 1;
        int ls = 0;
        for (int i = 0; i < at && i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '\r' && i + 1 < src.length() && src.charAt(i + 1) == '\n') {
                continue;
            }
            if (lineTerminator(c)) {
                ln++;
                ls = i + 1;
            }
        }
        return new JsSyntaxError(message, ln, at - ls + 1);
    }

    static boolean lineTerminator(char c) {
        return c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029';
    }

    static boolean space(char c) {
        return c == ' ' || c == '\t' || c == '\u000B' || c == '\f' || c == '\u00A0' || c == '\uFEFF' || c == '\u1680'
                || c >= '\u2000' && c <= '\u200A' || c == '\u202F' || c == '\u205F' || c == '\u3000';
    }

    static boolean asciiNameStart(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '$' || c == '_';
    }

    static boolean asciiNamePart(char c) {
        return asciiNameStart(c) || digit(c);
    }

    private static boolean digit(char c) {
        return c >= '0' && c <= '9';
    }

    private static String hex4(char c) {
        String h = Integer.toHexString(c).toUpperCase(java.util.Locale.ROOT);
        return "0000".substring(h.length()) + h;
    }
}
