/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The one canonical form and hash of a stored declaration (level 1.12, 2.20.6; contract I21). */
class CodeDeclarationTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> read(String json) {
        return (Map<String, Object>) Json.read(json);
    }

    @Test
    void twoSpellingsOfOnePanelStoreTheSameBytes() {
        Map<String, Object> one = read(CheckCodeTest.CURVE_DECLARATION);
        Map<String, Object> two = read("{\"on\":{\"point-moved\":[{\"set\":{\"to\":\"event.tenor\",\"state\":\"picked\"}}]},\"actions\":[\"curve.propose\"],"
                + "\"emits\":{\"point-moved\":{\"value\":\"number\",\"tenor\":\"text\"}},\"state\":{\"out\":[\"picked\"],\"in\":[\"asof\"]},"
                + "\"reads\":{\"limits\":\"limits\",\"curve\":\"curve\"},\"alt\":\"Curve editor (stopped): the curve is shown as a table below\","
                + "\"why\":\"drag points on a curve; no element offers it\",\"bundle\":\"sha256:" + "0".repeat(64) + "\",\"kind\":\"code\",\"id\":\"curve-editor\"}");
        assertThat(CodeDeclaration.canonical(two)).isEqualTo(CodeDeclaration.canonical(one));
        assertThat(CodeDeclaration.hash(two)).isEqualTo(CodeDeclaration.hash(one)).matches("sha256:[0-9a-f]{64}");
        assertThat(CodeDeclaration.canonical(one)).startsWith("{\"actions\":[\"curve.propose\"],\"alt\":").doesNotContain(" \"").doesNotContain(": ");
    }

    @Test
    void orderFreeListsAreSortedAndEffectListsKeepTheirOrder() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("state", Map.of("in", List.of("b", "a", "B"), "out", List.of()));
        d.put("actions", List.of("z.y", "a.b"));
        d.put("on", Map.of("e", List.of(Map.of("set", "2"), Map.of("fire", "1"))));
        assertThat(CodeDeclaration.canonical(d)).isEqualTo("{\"actions\":[\"a.b\",\"z.y\"],\"on\":{\"e\":[{\"set\":\"2\"},{\"fire\":\"1\"}]},"
                + "\"state\":{\"in\":[\"B\",\"a\",\"b\"],\"out\":[]}}");
    }

    @Test
    void stringsAndNumbersInTheCanonicalForm() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("s", "a\"\\\b\t\n\f\r\u0001\u007f/\u2028\u00e9\uD83D\uDE00\uD800");
        d.put("n", List.of(2.0, -0.0, 0.5, 1e20, 7L, 1.0E15));
        d.put("\uD83D\uDE00", 1);
        d.put("\uFFFF", 2);
        assertThat(CodeDeclaration.canonical(d)).isEqualTo("{\"n\":[2,0,0.5,1.0E20,7,1.0E15],"
                + "\"s\":\"a\\\"\\\\\\b\\t\\n\\f\\r\\u0001\\u007f/\u2028\u00e9\uD83D\uDE00\\ud800\",\"\uFFFF\":2,\"\uD83D\uDE00\":1}");
    }

    @Test
    void theHashIsSha256OfTheUtf8Bytes() {
        assertThat(Sha256.hex(new byte[0])).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        assertThat(Sha256.hex("abc".getBytes(StandardCharsets.UTF_8))).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        byte[] million = new byte[1_000_000];
        java.util.Arrays.fill(million, (byte) 'a');
        assertThat(Sha256.hex(million)).isEqualTo("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0");
        Map<String, Object> d = read(CheckCodeTest.CURVE_DECLARATION);
        assertThat(CodeDeclaration.hash(d)).isEqualTo("sha256:" + Sha256.hex(CodeDeclaration.canonical(d).getBytes(StandardCharsets.UTF_8)));
        assertThat(CodeDeclaration.bundleName("x")).isEqualTo("sha256:" + Sha256.hex(new byte[] {'x'}));
        assertThat(CodeDeclaration.bundleName("\uD800")).isNull();
    }
}
