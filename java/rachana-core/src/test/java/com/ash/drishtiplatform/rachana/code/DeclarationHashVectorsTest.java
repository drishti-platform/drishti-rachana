/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.app.CodeDeclarations;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * ONE declaration hash: the shared vectors ({@code spec/1/l3-contract/declaration-hash-vectors.json}, also read by the Node test
 * {@code declaration_hash_vectors.test.mjs}) pin the stored form and the hash; {@link CodeDeclarations#hash} of the declaration as sent, of
 * its stored form, {@link CheckCode#declarationHash} and check_code's report all give the vector's hash.
 */
class DeclarationHashVectorsTest {

    static final String IIFE = "(function () {\n  \"use strict\";\n  const { h, render } = drishti;\n";

    static final Path VECTORS = Path.of("..", "..", "spec", "1", "l3-contract", "declaration-hash-vectors.json");

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> vectors() throws IOException {
        return (List<Map<String, Object>>) ((Map<String, Object>) Json.read(Files.readString(VECTORS))).get("vectors");
    }

    @Test
    @SuppressWarnings("unchecked")
    void everyWayToTheHashGivesTheVectorsHash() throws IOException {
        List<Map<String, Object>> vs = vectors();
        assertThat(vs).hasSizeGreaterThanOrEqualTo(3);
        for (Map<String, Object> v : vs) {
            Map<String, Object> d = (Map<String, Object>) v.get("declaration");
            Map<String, Object> stored = (Map<String, Object>) v.get("stored");
            String hash = (String) v.get("hash");
            String name = (String) v.get("name");
            assertThat(CodeDeclarations.json(CodeDeclarations.stored(d))).as(name).isEqualTo(CodeDeclarations.json(CodeDeclarations.sortKeys(stored)));
            assertThat(CodeDeclarations.hash(d)).as(name).isEqualTo(hash);
            assertThat(CodeDeclarations.hash(stored)).as(name + " (a stored form is its own)").isEqualTo(hash);
            assertThat(CheckCode.declarationHash(d)).as(name).isEqualTo(hash);
            assertThat(CheckCode.check("drishti.ready();\n", d).declaration()).as(name + " (check_code's report)").isEqualTo(hash);
        }
    }

    @Test
    void checkCodeAnswersTheLadderOverItsFacts() {
        Map<String, Object> d = Map.of("id", "p", "bundle", "sha256:" + "0".repeat(64), "reads", Map.of("rows", "lim"));
        CheckCode.Report still = CheckCode.check(IIFE + "render(h(\"div\", { class: \"dr-panel\" }, \"x\"));\n})();\n", d);
        assertThat(still.ok()).isTrue();
        assertThat(still.ladder()).contains("draws without interaction").contains("a table or a grid");
        assertThat(still.toMap()).containsKeys("facts", "declaration", "ladder");
        CheckCode.Report moving = CheckCode.check(IIFE + "render(h(\"button\", { type: \"button\", on: { click: () => {} } }, \"Go\"));\n})();\n", d);
        assertThat(moving.ok()).isTrue();
        assertThat(moving.ladder()).isNull();
    }
}
