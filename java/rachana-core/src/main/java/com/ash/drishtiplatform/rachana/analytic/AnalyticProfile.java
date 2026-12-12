/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.profile.Profile;
import com.ash.drishtiplatform.rachana.profile.SutraKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The {@code analytic} host profile (language level 1.6, SPEC 2.14): a host that wants Sutras to read a semantic model registers it with
 * {@code Rachana.with(options, Profile.core(), AnalyticProfile.profile())}. It brings the top-level keys of {@link Analytic#TOP_KEYS}; the
 * panel keys, chart types, control keys and effects of the profile are read by Core's readers when this profile is part of the grammar
 * ({@link com.ash.drishtiplatform.rachana.profile.Grammar#hasProfile}). A host without it answers {@code RCH-2060}, naming the profile.
 * Adding the profile changes nothing for a Sutra of level 1.0 to 1.5: the same text gives the same compile result, byte for byte.
 */
public final class AnalyticProfile {

    private static final Profile PROFILE = build();

    private AnalyticProfile() {}

    /** The profile. */
    public static Profile profile() {
        return PROFILE;
    }

    /** The JSON Schema properties the profile adds to a panel (offered by the schema of a grammar that has the profile). */
    public static Map<String, Object> panelProperties() {
        return Schemas.panelProperties();
    }

    private static Profile build() {
        List<SutraKey> keys = new ArrayList<>();
        for (String k : Analytic.TOP_KEYS) {
            keys.add(new Key(k));
        }
        return Profile.named(Analytic.NAME).keys(keys.toArray(new SutraKey[0])).build();
    }

    /** One top-level key of the profile. */
    private static final class Key implements SutraKey {
        private final String name;

        Key(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public String since() {
            return Analytic.SINCE;
        }

        @Override
        public Object read(PNode node, Context context) {
            if (AnalyticPages.KEY.equals(name)) {
                return AnalyticPages.read(node, context.root(), context::problem);
            }
            return Document.read(name, node, context.level(), context::problem);
        }

        @Override
        public List<PNode> panels(Object value) {
            return value instanceof AnalyticPages p ? p.nodes() : List.of();
        }

        @Override
        public Map<String, Object> schema() {
            return Schemas.top(name);
        }
    }
}
