/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.offer;

import com.ash.drishtiplatform.rachana.brief.read.Vocabulary;
import java.util.ArrayList;
import java.util.List;

/**
 * An Offer as the flat names the strict reader binds (the one direction of the dependency: the reader knows only {@link Vocabulary}). Matching in i10 is the
 * exact name plus the aliases a fragment library declares for its own fragments; there are no synonyms.
 */
public final class OfferVocabulary {
    private OfferVocabulary() {}

    public static Vocabulary of(Offer offer) {
        List<Vocabulary.Name> out = new ArrayList<>();
        for (Offer.ModelOffer m : offer.models()) {
            out.add(new Vocabulary.Name(m.id(), m.name(), "model", null));
            for (Offer.OfferMeasure x : m.measures()) {
                out.add(new Vocabulary.Name(x.id(), x.name(), "measure", null, m.id()));
            }
            for (Offer.OfferMeasure x : m.ownMeasures()) {
                out.add(new Vocabulary.Name(x.id(), x.name(), "measure", null, m.id()));
            }
            for (Offer.OfferField f : m.fields()) {
                out.add(new Vocabulary.Name(f.id(), f.name(), "field", f.type() == null ? "unknown" : f.type(), m.id()));
            }
        }
        for (Offer.FragmentOffer f : offer.fragments()) {
            out.add(new Vocabulary.Name(f.id(), f.ref().replaceAll("@.*$", ""), "fragment", null));
            for (String a : f.aliases()) {
                out.add(new Vocabulary.Name(f.id(), a, "fragment", null));
            }
        }
        for (Offer.ThemeOffer t : offer.themes()) {
            out.add(new Vocabulary.Name(t.id(), t.name(), "theme", null));
        }
        return new Vocabulary(out);
    }
}
