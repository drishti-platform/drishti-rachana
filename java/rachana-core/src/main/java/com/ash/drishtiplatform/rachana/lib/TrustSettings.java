/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.lib;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The host settings {@code libraries.trusted-publishers} (public keys, {@code ed25519:<hex>}) and {@code libraries.require-signed} (DESIGN.md
 * (libraries) 12) as one value a host reads from its configuration: {@link #trust()} is the {@link Library.Trust} it hands to
 * {@link LibrarySet#trusting}. With neither setting, nothing is required and nothing is checked (a developer's setting).
 *
 * @param trustedPublishers the keys of the publishers the host trusts; an unknown publisher's library is refused ({@code RCH-2113}) when any is listed
 * @param requireSigned whether an unsigned library is refused ({@code RCH-2113})
 */
public record TrustSettings(List<String> trustedPublishers, boolean requireSigned) {

    /** No setting. */
    public static final TrustSettings NONE = new TrustSettings(List.of(), false);

    private static final Pattern KEY = Pattern.compile("ed25519:[0-9a-f]{64}");

    /** Publishers copied without repeats; a key not in the published form is refused. */
    public TrustSettings {
        trustedPublishers = trustedPublishers == null ? List.of() : List.copyOf(new LinkedHashSet<>(trustedPublishers));
        for (String k : trustedPublishers) {
            if (!KEY.matcher(k).matches()) {
                throw new IllegalArgumentException("'" + k + "' is not a publisher key (ed25519: and 64 lower-case hex digits)");
            }
        }
    }

    /** The trust these settings give, checked by the JVM's Ed25519. */
    public Library.Trust trust() {
        return trustedPublishers.isEmpty() && !requireSigned ? Library.Trust.NONE
                : new Library.Trust(Ed25519Verifier.VERIFIER, new LinkedHashSet<>(trustedPublishers), requireSigned);
    }
}
