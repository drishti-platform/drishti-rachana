/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * The recorded Java 21 oracle of {@link CoreText} (review ruling 2026-12-19, i12 Java 25): Core's case mapping, white space and strip are
 * Java 21's (Unicode 15.0, decision D5-3) on every runtime, so {@code CoreTextTest} compares CoreText with this record, not with the JDK it
 * runs on. The record, {@code src/test/resources/coretext/java21-unicode15.txt}, is written by {@link #main} on Java 21 only:
 * <pre>  java -Drachana.coretext.golden.write=true CoreTextGolden.java &lt;the record file&gt;   (JAVA_HOME = a JDK 21; source-file mode)</pre>
 * An entry per code point whose mapping is not the identity or that is white space, {@code <cp> U=<cps> L=<cps> u=<cp> l=<cp> W}
 * (hex; U/L the String forms, multi-character results included, each only when not the code point itself; u/l the int forms, each only
 * when it differs from the String form's single code point, or from the code point when the String form has several), {@value #PER_LINE}
 * entries a line separated by {@code "; "} (the 2,500-line cap), then {@code MIX <sha-256>}: the digest of the seeded mixed-text outputs
 * ({@link #mixedDigest}).
 */
public final class CoreTextGolden {

    /** The characters the seeded mixed texts are drawn from: case-mapping corners (final sigma, ß, İ, ligatures, title case, iota subscript) and spaces. */
    public static final String ALPHABET = "aAzZßİıΣσςΑαΒβ ﬀŉǅǈ'.́ͅª1-\t  ÉéДдᾳᾼİ";

    /** The class-path resource of the record. */
    public static final String RESOURCE = "/coretext/java21-unicode15.txt";

    /** Entries per line of the record. */
    static final int PER_LINE = 4;

    private CoreTextGolden() {
    }

    /** One code point's recorded mappings (identity when the record has no field for it). */
    public record Entry(String upper, String lower, int upperCp, int lowerCp, boolean whitespace) {
    }

    /** The record as read: the code points listed and the mixed-text digest. */
    public record Golden(TreeMap<Integer, Entry> entries, String mixDigest, String header) {

        /** The recorded mappings of {@code cp} (the identity when it is not listed). */
        public Entry of(int cp) {
            Entry e = entries.get(cp);
            String s = new String(Character.toChars(cp));
            return e != null ? e : new Entry(s, s, cp, cp, false);
        }
    }

    /**
     * The SHA-256 of the 200,000 seeded mixed texts (seed 7, 1 to 8 characters of {@link #ALPHABET}) mapped by the five functions
     * (upper, lower, strip, strip leading, strip trailing), each output followed by a NUL.
     */
    public static String mixedDigest(UnaryOperator<String> upper, UnaryOperator<String> lower, UnaryOperator<String> strip,
                                     UnaryOperator<String> stripLeading, UnaryOperator<String> stripTrailing) {
        MessageDigest md = sha256();
        SplittableRandom r = new SplittableRandom(7);
        for (int n = 0; n < 200_000; n++) {
            StringBuilder b = new StringBuilder();
            int len = r.nextInt(1, 9);
            for (int k = 0; k < len; k++) {
                b.append(ALPHABET.charAt(r.nextInt(ALPHABET.length())));
            }
            String s = b.toString();
            for (String out : new String[] {upper.apply(s), lower.apply(s), strip.apply(s), stripLeading.apply(s), stripTrailing.apply(s)}) {
                md.update(out.getBytes(StandardCharsets.UTF_8));
                md.update((byte) 0);
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }

    /** Reads the record from the class path. */
    public static Golden read() throws IOException {
        try (InputStream in = CoreTextGolden.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IOException(RESOURCE + " is missing from the test class path");
            }
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    static Golden parse(String text) {
        TreeMap<Integer, Entry> entries = new TreeMap<>();
        String mix = null;
        StringBuilder header = new StringBuilder();
        for (String line : text.split("\n")) {
            if (line.startsWith("#")) {
                header.append(line).append('\n');
                continue;
            }
            if (line.isBlank()) {
                continue;
            }
            if (line.startsWith("MIX ")) {
                mix = line.substring(4).strip();
                continue;
            }
            for (String entry : line.split("; ")) {
                entry(entry, entries);
            }
        }
        if (mix == null) {
            throw new IllegalArgumentException("the record has no MIX line");
        }
        return new Golden(entries, mix, header.toString());
    }

    private static void entry(String line, TreeMap<Integer, Entry> entries) {
        {
            String[] f = line.split(" ");
            int cp = Integer.parseInt(f[0], 16);
            String s = new String(Character.toChars(cp));
            String up = s, low = s;
            Integer upCp = null, lowCp = null;
            boolean ws = false;
            for (int i = 1; i < f.length; i++) {
                String v = f[i].length() > 2 ? f[i].substring(2) : "";
                switch (f[i].substring(0, Math.min(2, f[i].length()))) {
                    case "U=" -> up = cps(v);
                    case "L=" -> low = cps(v);
                    case "u=" -> upCp = Integer.parseInt(v, 16);
                    case "l=" -> lowCp = Integer.parseInt(v, 16);
                    default -> {
                        if (!f[i].equals("W")) {
                            throw new IllegalArgumentException("unknown field " + f[i] + " in: " + line);
                        }
                        ws = true;
                    }
                }
            }
            entries.put(cp, new Entry(up, low, upCp != null ? upCp : single(up, cp), lowCp != null ? lowCp : single(low, cp), ws));
        }
    }

    /** The int form a String form implies: its code point when it has one, else the code point itself. */
    static int single(String mapped, int cp) {
        return mapped.codePointCount(0, mapped.length()) == 1 ? mapped.codePointAt(0) : cp;
    }

    private static String cps(String v) {
        StringBuilder b = new StringBuilder();
        for (String h : v.split(",")) {
            b.appendCodePoint(Integer.parseInt(h, 16));
        }
        return b.toString();
    }

    private static String hex(String s) {
        List<String> out = new ArrayList<>();
        s.codePoints().forEach(c -> out.add(Integer.toHexString(c)));
        return String.join(",", out);
    }

    /** The record's text from the running JDK (Java 21 only: the generator refuses any other). */
    static String record() {
        StringBuilder b = new StringBuilder();
        b.append("# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. Drishti Rachana. Proprietary: see LICENSE.\n");
        b.append("# The Java 21 oracle of CoreText (Unicode 15.0, decision D5-3), written by CoreTextGolden on JDK ").append(Runtime.version())
                .append(" (Unicode 15.0). Never edited by hand.\n");
        b.append("# <cp> U=<upper String> L=<lower String> u=<toUpperCase(int)> l=<toLowerCase(int)> W (white space); hex; U/L only when not the code point,\n");
        b.append("# u/l only when not implied by U/L (their single code point, else the code point); " + PER_LINE + " entries a line, separated by '; '.\n");
        List<String> all = new ArrayList<>();
        for (int cp = 0; cp <= 0x10FFFF; cp++) {
            if (cp >= 0xD800 && cp <= 0xDFFF) {
                continue;
            }
            String s = new String(Character.toChars(cp));
            StringBuilder l = new StringBuilder();
            String up = s.toUpperCase(Locale.ROOT), low = s.toLowerCase(Locale.ROOT);
            if (!up.equals(s)) l.append(" U=").append(hex(up));
            if (!low.equals(s)) l.append(" L=").append(hex(low));
            if (Character.toUpperCase(cp) != single(up, cp)) l.append(" u=").append(Integer.toHexString(Character.toUpperCase(cp)));
            if (Character.toLowerCase(cp) != single(low, cp)) l.append(" l=").append(Integer.toHexString(Character.toLowerCase(cp)));
            if (Character.isWhitespace(cp)) l.append(" W");
            if (!l.isEmpty()) all.add(Integer.toHexString(cp) + l);
        }
        for (int i = 0; i < all.size(); i += PER_LINE) {
            b.append(String.join("; ", all.subList(i, Math.min(all.size(), i + PER_LINE)))).append('\n');
        }
        b.append("MIX ").append(mixedDigest(s -> s.toUpperCase(Locale.ROOT), s -> s.toLowerCase(Locale.ROOT), String::strip,
                String::stripLeading, String::stripTrailing)).append('\n');
        return b.toString();
    }

    /** Writes the record (only with {@code -Drachana.coretext.golden.write=true} and only on Java 21). */
    public static void main(String[] args) throws IOException {
        if (!Boolean.getBoolean("rachana.coretext.golden.write") || args.length != 1) {
            System.err.println("usage: java -Drachana.coretext.golden.write=true CoreTextGolden.java <record file>   (on a JDK 21)");
            System.exit(2);
        }
        if (Runtime.version().feature() != 21) {
            System.err.println("CoreTextGolden: refused: the record is Java 21's (Unicode 15.0); this JDK is " + Runtime.version());
            System.exit(1);
        }
        Files.writeString(Path.of(args[0]), record(), StandardCharsets.UTF_8);
        System.out.println("CoreTextGolden: wrote " + args[0]);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
