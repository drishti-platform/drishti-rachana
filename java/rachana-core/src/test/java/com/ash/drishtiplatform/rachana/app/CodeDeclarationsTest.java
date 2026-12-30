/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The one declaration hasher (GA D2) and the RGK-212 ladder from the facts check_code reports (GA D3, contract addendum A3). */
class CodeDeclarationsTest {

    private static Map<String, Object> oneRead() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("reads", Map.of("rows", "pnl"));
        return m;
    }

    @Test
    void aBundleWithoutInteractionIsRefusedWithTheCoreConstruct() {
        assertThat(CodeDeclarations.ladder(oneRead(), List.of(), false, false, false, false)).contains("a table or a grid");
        assertThat(CodeDeclarations.ladder(Map.of(), null, false, false, false, false)).contains("Core panels");
    }

    @Test
    void anyInteractionFactPasses() {
        assertThat(CodeDeclarations.ladder(oneRead(), List.of("click"), false, false, false, false)).isNull();
        assertThat(CodeDeclarations.ladder(oneRead(), List.of(), true, false, false, false)).isNull();
        assertThat(CodeDeclarations.ladder(oneRead(), List.of(), false, true, false, false)).isNull();
        assertThat(CodeDeclarations.ladder(oneRead(), List.of(), false, false, true, false)).isNull();
    }

    @Test
    void eventPropsTheCheckCannotNameCountAsInteraction() {
        // facts.interactive true with an empty inputEvents (an event prop the check cannot see): never refused by RGK-212
        assertThat(CodeDeclarations.ladder(oneRead(), List.of(), false, false, false, true)).isNull();
    }

    @Test
    void theHashIsSha256OfTheCanonicalJsonWithKeysByCodePoint() throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("b", 1);
        m.put("a", "\u00e9");
        assertThat(CodeDeclarations.json(CodeDeclarations.sortKeys(m))).isEqualTo("{\"a\":\"\u00e9\",\"b\":1}");
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("why", "caf\u00e9");
        d.put("id", "p");
        String json = CodeDeclarations.json(CodeDeclarations.stored(d));
        assertThat(json).isEqualTo("{\"actions\":[],\"alt\":null,\"bundle\":null,\"emits\":{},\"id\":\"p\",\"kind\":\"code\",\"reads\":{},"
                + "\"state\":{\"in\":[],\"out\":[]},\"why\":\"caf\u00e9\"}");
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte x : digest) {
            hex.append(String.format("%02x", x));
        }
        assertThat(CodeDeclarations.hash(d)).isEqualTo("sha256:" + hex);           // an independent digest of the stored form
    }

    @Test
    void aDeclarationThatIsNotACodePanelsIsRefusedNeverCoerced() {
        Map<String, Object> ok = new LinkedHashMap<>(Map.of("id", "p", "bundle", "sha256:" + "0".repeat(64)));
        assertThat(CodeDeclarations.hash(ok)).startsWith("sha256:");
        for (Map.Entry<String, Object> bad : List.<Map.Entry<String, Object>>of(Map.entry("title", "x"), Map.entry("kind", "table"),
                Map.entry("id", 5), Map.entry("reads", List.of("a")), Map.entry("actions", List.of(1)), Map.entry("state", Map.of("inn", List.of())),
                Map.entry("state", Map.of("in", "a")))) {
            Map<String, Object> d = new LinkedHashMap<>(ok);
            d.put(bad.getKey(), bad.getValue());
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> CodeDeclarations.hash(d)).as(bad.toString())
                    .isInstanceOf(IllegalArgumentException.class);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> com.ash.drishtiplatform.rachana.code.CheckCode.check("0;", d))
                    .as(bad.toString()).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
