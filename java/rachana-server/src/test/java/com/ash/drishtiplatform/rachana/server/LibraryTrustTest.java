/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.lib.TrustSettings;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The host settings {@code libraries.trusted-publishers} and {@code libraries.require-signed}: a library of the project is served or refused by them (RCH-2113). */
class LibraryTrustTest {

    private static final String SERVED = "rachana_libs/ops/SIGNATURE";

    private static String publicKey(KeyPair kp) {
        byte[] e = kp.getPublic().getEncoded();
        return "ed25519:" + HexFormat.of().formatHex(e, e.length - 32, e.length);
    }

    /** A copy of the repository's ops library in the project, signed by {@code signer} when it is not null. */
    private static Path project(Path tmp, KeyPair signer) throws Exception {
        Path root = Path.of(System.getProperty("rachana.repo.root")).toAbsolutePath().normalize().resolve("libraries/ops");
        Path dir = tmp.resolve("project");
        Files.createDirectories(dir.resolve("sutras"));
        Path lib = dir.resolve("rachana_libs/ops");
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : s.toList()) {
                Path to = lib.resolve(root.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(to);
                } else if (!p.getFileName().toString().equals("SIGNATURE")) {
                    Files.copy(p, to);
                }
            }
        }
        if (signer != null) {
            Signature s = Signature.getInstance("Ed25519");
            s.initSign(signer.getPrivate());
            s.update(Files.readAllBytes(lib.resolve("MANIFEST.sha384")));
            Files.writeString(lib.resolve("SIGNATURE"), publicKey(signer) + " " + HexFormat.of().formatHex(s.sign()) + "\n", StandardCharsets.UTF_8);
        }
        return dir;
    }

    private static Project open(Path dir, TrustSettings settings) throws IOException {
        return new Project(new ServerConfig.Project(dir, com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL, false), List.of(), settings, new Log(new PrintStream(new java.io.ByteArrayOutputStream()), null));
    }

    private static KeyPair keys() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    @Test
    void aSignedLibraryOfATrustedPublisherIsServed(@TempDir Path tmp) throws Exception {
        KeyPair a = keys();
        Project p = open(project(tmp, a), new TrustSettings(List.of(publicKey(a)), true));
        assertTrue(p.state().libraryFiles().containsKey(SERVED), "served");
        assertFalse(p.state().problems().stream().anyMatch(x -> x.contains("trust list")), p.state().problems().toString());
    }

    @Test
    void anUnsignedLibraryIsRefusedWhenSignaturesAreRequired(@TempDir Path tmp) throws Exception {
        Project p = open(project(tmp, null), new TrustSettings(List.of(), true));
        assertFalse(p.state().libraryFiles().containsKey(SERVED));
        assertTrue(p.state().problems().stream().anyMatch(x -> x.contains("library ops") && x.contains("trust list") && x.contains("RCH-2113")),
                p.state().problems().toString());
    }

    @Test
    void aLibraryOfAnUntrustedPublisherIsRefused(@TempDir Path tmp) throws Exception {
        KeyPair a = keys();
        KeyPair other = keys();
        Project p = open(project(tmp, a), new TrustSettings(List.of(publicKey(other)), true));
        assertFalse(p.state().libraryFiles().containsKey(SERVED));
        assertTrue(p.state().problems().stream().anyMatch(x -> x.contains("library ops") && x.contains("RCH-2113")), p.state().problems().toString());
    }

    @Test
    void withNoSettingNothingIsChecked(@TempDir Path tmp) throws Exception {
        Project p = open(project(tmp, null), TrustSettings.NONE);
        assertTrue(p.state().libraryFiles().keySet().stream().anyMatch(k -> k.startsWith("rachana_libs/ops/")));
    }

    private static void addSutra(Path dir) throws IOException {
        Path root = Path.of(System.getProperty("rachana.repo.root")).toAbsolutePath().normalize().resolve("libraries/core/examples/alert-banner.sutra.yaml");
        Files.copy(root, dir.resolve("sutras/banner.sutra.yaml"));
    }

    @Test
    void theBundledLibrariesAreServedWhateverTheTrustSettings(@TempDir Path tmp) throws Exception {
        KeyPair a = keys();
        for (TrustSettings t : List.of(new TrustSettings(List.of(), true), new TrustSettings(List.of(publicKey(a)), true), new TrustSettings(List.of(publicKey(a)), false))) {
            Path dir = project(tmp.resolve("t" + t.hashCode()), null);
            addSutra(dir);
            Project p = open(dir, t);
            assertEquals(List.of(), p.state().sutras().get("banner").problems(), "use: core/... compiles under " + t);
        }
    }

    @Test
    void requireSignedWithNoPublishersRefusesEveryPrivateLibrary(@TempDir Path tmp) throws Exception {
        KeyPair a = keys();
        Project p = open(project(tmp, a), new TrustSettings(List.of(), true));
        assertFalse(p.state().libraryFiles().containsKey(SERVED));
        assertTrue(p.state().problems().stream().anyMatch(x -> x.contains("library ops") && x.contains("require-signed is on but no trusted publishers are configured")),
                p.state().problems().toString());
    }

    @Test
    void aPublisherKeyIsChecked() {
        assertEquals(List.of(), new TrustSettings(List.of(), false).trustedPublishers());
        assertThrows(IllegalArgumentException.class, () -> new TrustSettings(List.of("not-a-key"), false));
    }
}
