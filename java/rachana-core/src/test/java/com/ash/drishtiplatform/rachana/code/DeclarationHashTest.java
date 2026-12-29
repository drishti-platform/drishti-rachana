/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.app.CodeDeclarations;
import com.ash.drishtiplatform.rachana.lib.Sha256;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A panel's declaration hashed through the one canonical writer (level 1.12, 2.20.6; contract I21), and a bundle's name. */
class DeclarationHashTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> read(String json) {
        return (Map<String, Object>) Json.read(json);
    }

    @Test
    void twoSpellingsOfOnePanelHaveOneHash() {
        Map<String, Object> one = read(CheckCodeTest.CURVE_DECLARATION);
        Map<String, Object> two = read("{\"on\":{\"point-moved\":[{\"set\":{\"to\":\"event.tenor\",\"state\":\"picked\"}}]},\"actions\":[\"curve.propose\"],"
                + "\"emits\":{\"point-moved\":{\"value\":\"number\",\"tenor\":\"text\"}},\"state\":{\"out\":[\"picked\"],\"in\":[\"asof\"]},"
                + "\"reads\":{\"limits\":\"limits\",\"curve\":\"curve\"},\"alt\":\"Curve editor (stopped): the curve is shown as a table below\","
                + "\"why\":\"drag points on a curve; no element offers it\",\"bundle\":\"sha256:" + "0".repeat(64) + "\",\"kind\":\"code\",\"id\":\"curve-editor\"}");
        assertThat(CheckCode.declarationHash(two)).isEqualTo(CheckCode.declarationHash(one)).matches("sha256:[0-9a-f]{64}");
    }

    @Test
    void theHashIsTheStoredFormsHashAndOrderFreeListsAreSorted() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", "p");
        d.put("bundle", "sha256:" + "1".repeat(64));
        d.put("state", Map.of("in", List.of("b", "a", "B"), "out", List.of()));
        d.put("actions", List.of("z.y", "a.b"));
        d.put("on", Map.of("e", List.of(Map.of("set", "2"), Map.of("fire", "1"))));
        Map<String, Object> stored = CodeDeclarations.stored("p", "sha256:" + "1".repeat(64), null, null, null, List.of("B", "a", "b"), List.of(), null,
                List.of("a.b", "z.y"), Map.of("e", List.of(Map.of("set", "2"), Map.of("fire", "1"))));
        assertThat(CheckCode.declarationHash(d)).isEqualTo(CodeDeclarations.hash(stored));
        String json = CodeDeclarations.json(CodeDeclarations.sortKeys(stored));
        assertThat(json).contains("\"actions\":[\"a.b\",\"z.y\"]").contains("\"on\":{\"e\":[{\"set\":\"2\"},{\"fire\":\"1\"}]}")
                .contains("\"state\":{\"in\":[\"B\",\"a\",\"b\"],\"out\":[]}");
        assertThat(CodeDeclarations.hash(stored)).isEqualTo("sha256:" + Sha256.hex(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void sha256AndTheBundleName() {
        assertThat(Sha256.hex(new byte[0])).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        assertThat(Sha256.hex("abc".getBytes(StandardCharsets.UTF_8))).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        byte[] million = new byte[1_000_000];
        java.util.Arrays.fill(million, (byte) 'a');
        assertThat(Sha256.hex(million)).isEqualTo("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0");
        assertThat(CheckCode.bundleName("x")).isEqualTo("sha256:" + Sha256.hex(new byte[] {'x'}));
        assertThat(CheckCode.bundleName("\uD800")).isNull();
    }
}
