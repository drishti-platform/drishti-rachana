/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The Java {@link ViewModelSchema} is the schema the specification publishes ({@code spec/1/viewmodel.schema.json}): every definition
 * structurally equal, descriptions and the {@code x-*} annotations aside (the rule of {@code tools/conformance/compare_viewmodel_schema.py},
 * which this test is, for Rachana's own records).
 */
class ViewModelSchemaMatchesSpecTest {

    private static final Set<String> NOISE = Set.of("description", "x-include", "x-java", "x-since", "$comment");

    @Test
    void everyDefinitionIsTheSpecifications() throws Exception {
        Map<?, ?> spec = (Map<?, ?>) Json.read(Files.readString(Path.of("../../spec/1/viewmodel.schema.json"), StandardCharsets.UTF_8));
        Map<?, ?> mine = (Map<?, ?>) ViewModelSchema.build();
        Map<?, ?> a = (Map<?, ?>) mine.get("$defs");
        Map<?, ?> b = (Map<?, ?>) spec.get("$defs");
        List<String> differ = new ArrayList<>();
        for (Object k : a.keySet()) {
            if (!b.containsKey(k) || !norm(a.get(k)).equals(norm(b.get(k)))) {
                differ.add(String.valueOf(k));
            }
        }
        for (Object k : b.keySet()) {
            if (!a.containsKey(k)) {
                differ.add(String.valueOf(k));
            }
        }
        assertThat(differ).as("definitions of the Java schema that differ from spec/1/viewmodel.schema.json").isEmpty();
    }

    private static Object norm(Object x) {
        if (x instanceof Map<?, ?> m) {
            Map<String, Object> rest = new LinkedHashMap<>();
            m.forEach((k, v) -> {
                if (!NOISE.contains(String.valueOf(k))) {
                    rest.put(String.valueOf(k), v);
                }
            });
            if (rest.size() == 1 && rest.get("allOf") instanceof List<?> l && l.size() == 1) {
                return norm(l.get(0));
            }
            Map<String, Object> out = new LinkedHashMap<>();
            rest.forEach((k, v) -> out.put(k, norm(v)));
            return out;
        }
        if (x instanceof List<?> l) {
            return l.stream().map(ViewModelSchemaMatchesSpecTest::norm).toList();
        }
        return x;
    }
}
