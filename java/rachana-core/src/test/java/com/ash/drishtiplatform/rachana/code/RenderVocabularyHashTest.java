/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.lib.Sha256;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The render vocabulary cannot drift: the specification's file, the class-path copy check_code reads and the pinned hash agree byte for
 * byte (the Drishti and Elements copies are compared with the same hash, {@link RenderVocabulary#SHA256}).
 */
class RenderVocabularyHashTest {

    static final Path SPEC = Path.of("..", "..", "spec", "1", "l3-contract", "render-vocabulary-1.json");

    @Test
    void theSpecificationFileHasThePinnedHash() throws IOException {
        assertThat(Sha256.hex(Files.readAllBytes(SPEC))).as(SPEC.toAbsolutePath().normalize().toString()).isEqualTo(RenderVocabulary.SHA256);
    }

    @Test
    void theClassPathCopyIsTheSpecificationFile() throws IOException {
        try (InputStream in = RenderVocabulary.class.getResourceAsStream(RenderVocabulary.RESOURCE)) {
            assertThat(in).isNotNull();
            assertThat(Sha256.hex(in.readAllBytes())).isEqualTo(RenderVocabulary.SHA256);
        }
    }
}
