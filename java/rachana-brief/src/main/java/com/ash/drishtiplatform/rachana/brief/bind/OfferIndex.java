/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.bind;

import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.read.Vocabulary;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Offer by id: what each id is, which model owns it and how a Sutra writes it. The binder, the guard and the composer read the Offer only through this. */
public final class OfferIndex {

    /** One thing the Offer names. {@code kind} is one of the {@code NAME_KIND} words; {@code written} is what a Sutra writes for it; {@code model} the owning model id (null for a fragment or theme). */
    public record Item(String id, String kind, String name, String written, String type, String model, boolean additive) {}

    private final Offer offer;
    private final Map<String, Item> byId = new LinkedHashMap<>();
    private final List<Item> all = new ArrayList<>();

    public OfferIndex(Offer offer) {
        this.offer = offer;
        for (Offer.ModelOffer m : offer.models()) {
            add(new Item(m.id(), "model", m.name(), m.id(), null, null, false));
            for (Offer.OfferMeasure x : m.measures()) {
                add(new Item(x.id(), "measure", x.name(), x.written(), null, m.id(), x.additive()));
            }
            for (Offer.OfferMeasure x : m.ownMeasures()) {
                add(new Item(x.id(), "measure", x.name(), x.written(), null, m.id(), x.additive()));
            }
            for (Offer.OfferField f : m.fields()) {
                add(new Item(f.id(), "field", f.name(), f.written(), f.type() == null ? "unknown" : f.type(), m.id(), false));
            }
        }
        for (Offer.FragmentOffer f : offer.fragments()) {
            add(new Item(f.id(), "fragment", f.ref().replaceAll("@.*$", ""), f.ref(), null, null, false));
        }
        for (Offer.ThemeOffer t : offer.themes()) {
            add(new Item(t.id(), "theme", t.name(), t.name(), null, null, false));
        }
    }

    private void add(Item i) {
        byId.putIfAbsent(i.id(), i);
        all.add(i);
    }

    public Offer offer() {
        return offer;
    }

    public Item get(String id) {
        return id == null ? null : byId.get(id);
    }

    public boolean has(String id) {
        return id != null && byId.containsKey(id);
    }

    public List<Item> all() {
        return all;
    }

    /** The items of these kinds whose normal name is {@code written}, one per id, in Offer order. */
    public List<Item> byName(String written, List<String> kinds) {
        String n = Vocabulary.normal(written);
        List<Item> out = new ArrayList<>();
        for (Item i : all) {
            if (kinds.contains(i.kind()) && Vocabulary.normal(i.name()).equals(n) && out.stream().noneMatch(o -> o.id().equals(i.id()))) {
                out.add(i);
            }
        }
        return out;
    }

    public Offer.FragmentOffer fragment(String id) {
        return offer.fragments().stream().filter(f -> f.id().equals(id)).findFirst().orElse(null);
    }

    /** The date fields of a model, in Offer order. */
    public List<Item> dateFields(String model) {
        return all.stream().filter(i -> i.kind().equals("field") && "date".equals(i.type()) && model.equals(i.model())).toList();
    }
}
