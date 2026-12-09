/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.lib.Library;
import com.ash.drishtiplatform.rachana.lib.LibraryLock;
import com.ash.drishtiplatform.rachana.lib.LibraryResolver;
import com.ash.drishtiplatform.rachana.lib.LibrarySet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A private library of a third publisher (RCH-012, SPEC DESIGN "Private libraries"): its key in the host's trust list is all it takes for
 * {@code use: acme/note@1} to resolve from a local folder of {@code .rlib} files and {@code rachana.lock}, with no network at all (the test
 * resolver has none); without the key it is {@code RCH-2113}, unsigned under {@code require-signed} too.
 */
class PrivateLibraryTest {

    private static final String MANIFEST = """
            rachana: 1
            library: acme
            version: 1.0.0
            title: Acme
            summary: A private library of a third publisher, synthetic.
            publisher: { name: Acme, key: %s }
            licence: LicenseRef-Acme-Private
            scope: private
            profiles: []
            depends: []
            """;
    private static final String NOTE = """
            rachana: 1.2
            fragment: note
            version: 1
            doc: { summary: A note. }
            params:
              text: { type: text, required: true, doc: The words }
            panels:
              - { id: note, kind: markdown, text: arg.text }
            """;
    private static final String SUTRA = """
            rachana: 1.2
            sutra: private-use
            version: 1
            libraries: [acme@1]
            panels:
              - { use: acme/note@1, with: { text: Hello } }
            """;

    private static List<String> codes(List<SutraProblem> ps) {
        return ps.stream().map(SutraProblem::code).toList();
    }

    @Test
    void aThirdPublishersKeyInTheTrustListResolvesTheLibraryOffline(@TempDir Path tmp) throws Exception {
        String[] acme = Ed25519.newKeyPair();                    // the third publisher
        String[] first = Ed25519.newKeyPair();                   // a publisher the host already trusts
        Path src = tmp.resolve("src/acme");
        Files.createDirectories(src.resolve("fragments"));
        Files.writeString(src.resolve("acme.rachana-lib.yaml"), MANIFEST.formatted(acme[0]));
        Files.writeString(src.resolve("fragments/note.v1.fragment.yaml"), NOTE);
        Files.writeString(src.resolve("LICENSE"), "Private, synthetic.\n");
        LibraryTool.build(src);

        Set<String> both = new LinkedHashSet<>(List.of(first[0], acme[0]));
        Library.Trust trusting = new Library.Trust(Ed25519.VERIFIER, both, true);
        Library.Trust withoutAcme = new Library.Trust(Ed25519.VERIFIER, Set.of(first[0]), true);

        assertTrue(codes(LibraryTool.verify(src, trusting)).contains("RCH-2113"), "unsigned: refused when the host requires signatures");
        LibraryTool.sign(src, acme[0], acme[1]);
        assertEquals(List.of(), LibraryTool.verify(src, trusting), "signed by a key in the trust list");
        assertTrue(codes(LibraryTool.verify(src, withoutAcme)).contains("RCH-2113"), "signed by a key the host does not trust");

        Path folder = tmp.resolve("rlibs");
        Path rlib = LibraryTool.pack(src, folder, trusting);
        assertEquals("acme-1.0.0.rlib", rlib.getFileName().toString());
        LibraryLock lock = LibraryLock.read(LibraryLock.of(List.of(LibraryTool.lockEntry(rlib, trusting))).write());

        LibrarySet set = LibrarySet.of(LibraryResolver.archives(folder)).locked(lock).trusting(trusting);
        var sutra = Rachana.core().language("1.2").libraries(set).parser().parse(SUTRA, "private-use.sutra.yaml", "test");
        assertEquals("note", sutra.panels().get(0).id(), "use: acme/note@1 resolves from the local folder, locked, offline");

        LibrarySet refused = LibrarySet.of(LibraryResolver.archives(folder)).locked(lock).trusting(withoutAcme);
        SutraException e = assertThrows(SutraException.class,
                () -> Rachana.core().language("1.2").libraries(refused).parser().parse(SUTRA, "private-use.sutra.yaml", "test"));
        assertTrue(e.problems().stream().anyMatch(p -> "RCH-2113".equals(p.code())), "the host without the key refuses it");
    }
}
