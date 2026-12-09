/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.lib;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;

/**
 * The Ed25519 check of a library's signature (DESIGN.md (libraries) 12) on the JVM's own implementation ({@code java.security}, Java 15+): keys
 * are written {@code ed25519:<hex>}. The one verifier: the tools' {@code Ed25519} delegates to it, and hosts hand it to {@link Library.Trust}. Not
 * used by the JavaScript build, which has no {@code java.security}. Stateless; thread-safe.
 */
public final class Ed25519Verifier implements SignatureVerifier {

    /** The verifier. */
    public static final Ed25519Verifier VERIFIER = new Ed25519Verifier();

    private static final HexFormat HEX = HexFormat.of();
    private static final byte[] X509 = HEX.parseHex("302a300506032b6570032100");

    private Ed25519Verifier() {
    }

    @Override
    public boolean verify(String publicKey, byte[] message, byte[] signature) {
        if (publicKey == null || !publicKey.matches("ed25519:[0-9a-f]{64}") || signature == null || signature.length != 64) {
            return false;
        }
        try {
            byte[] key = HEX.parseHex(publicKey.substring(8));
            byte[] encoded = new byte[X509.length + key.length];
            System.arraycopy(X509, 0, encoded, 0, X509.length);
            System.arraycopy(key, 0, encoded, X509.length, key.length);
            Signature s = Signature.getInstance("Ed25519");
            s.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded)));
            s.update(message);
            return s.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}
