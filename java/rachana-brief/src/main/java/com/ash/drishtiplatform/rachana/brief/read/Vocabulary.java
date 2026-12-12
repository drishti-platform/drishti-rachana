/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.read;

import com.ash.drishtiplatform.rachana.brief.Closed;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The names the strict reader may bind, as a flat list: an id, the name as offered, what it is and (for a field) its type. The reader knows
 * nothing of the Offer or the binder; whoever calls it turns an Offer into this list (OfferVocabulary), so the reader stays pure code.
 * A fragment's aliases are extra names with the fragment's id. Two names that normalise alike are a tie, and a tie is a question.
 */
public record Vocabulary(List<Name> names) {

    /** {@code kind} is one of {@link Closed#NAME_KIND}; {@code type} one of {@link Closed#VALUE_TYPE} for a field, else null; {@code model} the id of the model a measure or field belongs to (else null). */
    public record Name(String id, String name, String kind, String type, String model) {
        /** A name with no model of its own (a model, a fragment, a theme). */
        public Name(String id, String name, String kind, String type) {
            this(id, name, kind, type, null);
        }

        public Name {
            if (!Closed.has(Closed.NAME_KIND, kind)) {
                throw new IllegalArgumentException("kind is not one of " + Closed.NAME_KIND + ": " + kind);
            }
        }
    }

    public Vocabulary {
        names = List.copyOf(names);
    }

    /** The same names with a measure or field kept only when its model is one of {@code models} (names with no model stay): a name in two models is then no tie. */
    public Vocabulary scopedTo(java.util.Collection<String> models) {
        List<Name> out = new ArrayList<>();
        for (Name n : names) {
            if (n.model() == null || models.contains(n.model())) {
                out.add(n);
            }
        }
        return new Vocabulary(out);
    }

    /** Case ignored, surrounding space ignored, runs of space as one (architecture 2.4: nothing else). */
    public static String normal(String s) {
        return s.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** The names of the kinds whose normal form is exactly {@code text}, in vocabulary order, one per id. */
    List<Name> exact(String text, List<String> kinds) {
        String n = normal(text);
        List<Name> out = new ArrayList<>();
        for (Name x : names) {
            if (kinds.contains(x.kind()) && normal(x.name()).equals(n) && out.stream().noneMatch(o -> o.id().equals(x.id()))) {
                out.add(x);
            }
        }
        return out;
    }

    /** The type of the field with this id, or null. */
    String typeOf(String id) {
        for (Name x : names) {
            if (x.id().equals(id) && x.type() != null) {
                return x.type();
            }
        }
        return null;
    }

    String nameOf(String id) {
        for (Name x : names) {
            if (x.id().equals(id)) {
                return x.name();
            }
        }
        return id;
    }
}
