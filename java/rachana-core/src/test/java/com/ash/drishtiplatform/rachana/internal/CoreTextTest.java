/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * CoreText equals Java 21's case mapping, white space and strip (Unicode 15.0, decision D5-3) for every code point and for random mixed
 * text, on any JDK: the oracle is the Java 21 record of {@link CoreTextGolden} (src/test/resources/coretext/java21-unicode15.txt), not the
 * JDK the test runs on (Java 25 is Unicode 16.0).
 */
class CoreTextTest {

    @Test
    void everyCodePointMapsAsJava21() throws Exception {
        CoreTextGolden.Golden g = CoreTextGolden.read();
        for (int cp = 0; cp <= 0x10FFFF; cp++) {
            if (cp >= 0xD800 && cp <= 0xDFFF) {
                continue;
            }
            String s = new String(Character.toChars(cp));
            CoreTextGolden.Entry e = g.of(cp);
            String at = Integer.toHexString(cp);
            assertEquals(e.upper(), CoreText.upper(s), () -> "upper " + at);
            assertEquals(e.lower(), CoreText.lower(s), () -> "lower " + at);
            assertEquals(e.upperCp(), CoreText.upper(cp), () -> "upper(int) " + at);
            assertEquals(e.lowerCp(), CoreText.lower(cp), () -> "lower(int) " + at);
            assertEquals(e.whitespace(), CoreText.isWhitespace(cp), () -> "white space " + at);
        }
    }

    @Test
    void mixedTextAsJava21() throws Exception {
        assertEquals(CoreTextGolden.read().mixDigest(), CoreTextGolden.mixedDigest(CoreText::upper, CoreText::lower, CoreText::strip,
                CoreText::stripLeading, CoreText::stripTrailing), "the seeded mixed texts (upper, lower, strip, strip leading, strip trailing)");
    }

    @Test
    void reverseKeepsSurrogatePairs() {
        assertEquals("c😀ba", CoreText.reverse("ab😀c"));
        assertEquals("", CoreText.reverse(""));
    }
}
