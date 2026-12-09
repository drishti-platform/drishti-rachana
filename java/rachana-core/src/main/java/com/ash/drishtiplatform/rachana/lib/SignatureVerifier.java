/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.lib;

/**
 * The host's check of a library's detached signature (DESIGN.md (libraries) 12): Ed25519 over the bytes of {@code MANIFEST.sha384}. Core ships
 * the JVM implementation ({@link Ed25519Verifier#VERIFIER}, {@code java.security}); the JavaScript build has none, and the tools delegate to it.
 * Without a verifier a library's {@code SIGNATURE} is not checked, and a host that requires signed libraries refuses every library.
 */
@FunctionalInterface
public interface SignatureVerifier {

    /**
     * Whether {@code signature} is a valid signature of {@code message} by {@code publicKey}.
     *
     * @param publicKey {@code ed25519:} followed by the 32-byte public key in lower-case hex
     */
    boolean verify(String publicKey, byte[] message, byte[] signature);
}
