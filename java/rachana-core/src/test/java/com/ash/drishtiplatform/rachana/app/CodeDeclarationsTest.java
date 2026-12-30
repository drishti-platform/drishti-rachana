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
        String json = CodeDeclarations.json(CodeDeclarations.sortKeys(m));
        assertThat(json).isEqualTo("{\"a\":\"\u00e9\",\"b\":1}");
        byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte x : d) {
            hex.append(String.format("%02x", x));
        }
        assertThat("sha256:" + hex).startsWith("sha256:");
        // the one hash is of the stored form: a map that is not a declaration is hashed as the declaration it spells (parts absent empty)
        String stored = CodeDeclarations.json(CodeDeclarations.stored(m));
        assertThat(stored).isEqualTo("{\"actions\":[],\"alt\":null,\"bundle\":null,\"emits\":{},\"id\":null,\"kind\":\"code\",\"reads\":{},"
                + "\"state\":{\"in\":[],\"out\":[]},\"why\":null}");
        assertThat(CodeDeclarations.hash(m)).isEqualTo("sha256:" + com.ash.drishtiplatform.rachana.lib.Sha256.hex(stored.getBytes(StandardCharsets.UTF_8)));
    }
}
