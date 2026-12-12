/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.offer;

import static com.ash.drishtiplatform.rachana.brief.Fields.*;

import com.ash.drishtiplatform.rachana.brief.Canon;
import com.ash.drishtiplatform.rachana.brief.Value;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Offer 2 (C4 2.2, additive to Offer 1): what one person may name, as that person may see it: models with their fields, measures and own measures,
 * the fragment catalogue and the theme items. Names, types, descriptions, the additive mark; never a row or a value. Hidden and masked columns are
 * not in it, so they cannot be named. Synonyms, units and example questions are not in i10.
 */
public record Offer(int offer, List<ModelOffer> models, List<FragmentOffer> fragments, List<ThemeOffer> themes, String digest) implements Value {

    public static final int MAJOR = 2;

    public Offer sealed() {
        return new Offer(offer, models, fragments, themes, Canon.digest(toMap()));
    }

    /** Every id this Offer names (models, fields, measures, perspectives, fragments, themes). */
    public Set<String> ids() {
        Set<String> s = new LinkedHashSet<>();
        for (ModelOffer m : models) {
            s.add(m.id());
            m.fields().forEach(f -> s.add(f.id()));
            m.measures().forEach(x -> s.add(x.id()));
            m.ownMeasures().forEach(x -> s.add(x.id()));
            m.perspectives().forEach(x -> s.add(x.id()));
        }
        fragments.forEach(f -> s.add(f.id()));
        themes.forEach(t -> s.add(t.id()));
        return s;
    }

    @Override
    public Map<String, Object> toMap() {
        return map("offer", offer, "models", maps(models), "fragments", maps(fragments), "themes", maps(themes), "digest", digest);
    }

    public static Offer fromMap(Map<String, Object> m) {
        Integer v = integer(m, "offer");
        if (v == null || v != MAJOR) {
            throw new IllegalArgumentException("not an Offer 2");
        }
        return new Offer(v, objects(m, "models").stream().map(ModelOffer::fromMap).toList(), objects(m, "fragments").stream().map(FragmentOffer::fromMap).toList(),
                objects(m, "themes").stream().map(ThemeOffer::fromMap).toList(), str(m, "digest"));
    }

    /**
     * A field: {@code type} from the value types; {@code hierarchy} the hierarchy it belongs to, or null; {@code ref} the name a Sutra writes for it
     * ({@code table.column}), null when it is the name.
     */
    public record OfferField(String id, String name, String type, String folder, String hierarchy, String ref) implements Value {
        public OfferField(String id, String name, String type, String folder, String hierarchy) {
            this(id, name, type, folder, hierarchy, null);
        }

        /** What a Sutra writes in a well or a filter for this field. */
        public String written() {
            return ref == null ? name : ref;
        }

        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "name", name, "type", type, "folder", folder, "hierarchy", hierarchy, "ref", ref);
        }

        static OfferField fromMap(Map<String, Object> m) {
            return new OfferField(str(m, "id"), str(m, "name"), str(m, "type"), str(m, "folder"), str(m, "hierarchy"), str(m, "ref"));
        }
    }

    /** A measure: {@code additive} is the model's mark (a sum over it is meaningful). */
    public record OfferMeasure(String id, String name, String description, String format, boolean additive, String ref) implements Value {
        public OfferMeasure(String id, String name, String description, String format, boolean additive) {
            this(id, name, description, format, additive, null);
        }

        /** What a Sutra writes in a well for this measure (its name unless the model says otherwise). */
        public String written() {
            return ref == null ? name : ref;
        }

        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "name", name, "description", description, "format", format, "additive", additive, "ref", ref);
        }

        static OfferMeasure fromMap(Map<String, Object> m) {
            return new OfferMeasure(str(m, "id"), str(m, "name"), str(m, "description"), str(m, "format"), bool(m, "additive"), str(m, "ref"));
        }
    }

    public record Perspective(String id, String name) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "name", name);
        }

        static Perspective fromMap(Map<String, Object> m) {
            return new Perspective(str(m, "id"), str(m, "name"));
        }
    }

    /** One model as the person may see it. {@code id} is {@code name@major}. */
    public record ModelOffer(String id, String name, String description, List<OfferField> fields, List<OfferMeasure> measures, List<Perspective> perspectives,
            List<OfferMeasure> ownMeasures) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "name", name, "description", description, "fields", maps(fields), "measures", maps(measures),
                    "perspectives", maps(perspectives), "own-measures", maps(ownMeasures));
        }

        static ModelOffer fromMap(Map<String, Object> m) {
            return new ModelOffer(str(m, "id"), str(m, "name"), str(m, "description"), objects(m, "fields").stream().map(OfferField::fromMap).toList(),
                    objects(m, "measures").stream().map(OfferMeasure::fromMap).toList(), objects(m, "perspectives").stream().map(Perspective::fromMap).toList(),
                    objects(m, "own-measures").stream().map(OfferMeasure::fromMap).toList());
        }
    }

    /** A fragment parameter: {@code type} a value type, or {@code measure} / {@code field} / {@code model} for a name. */
    public record Param(String path, String type, boolean required, String doc) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("path", path, "type", type, "required", required, "doc", doc);
        }

        static Param fromMap(Map<String, Object> m) {
            return new Param(str(m, "path"), str(m, "type"), bool(m, "required"), str(m, "doc"));
        }
    }

    /** A library fragment: {@code ref} is {@code library/name@major}; {@code aliases} are the names the library declares for it itself. */
    public record FragmentOffer(String id, String ref, String doc, List<Param> params, List<String> aliases) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "ref", ref, "doc", doc, "params", maps(params), "aliases", aliases);
        }

        static FragmentOffer fromMap(Map<String, Object> m) {
            return new FragmentOffer(str(m, "id"), str(m, "ref"), str(m, "doc"), objects(m, "params").stream().map(Param::fromMap).toList(), strings(m, "aliases"));
        }
    }

    public record ThemeOffer(String id, String name) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("id", id, "name", name);
        }

        static ThemeOffer fromMap(Map<String, Object> m) {
            return new ThemeOffer(str(m, "id"), str(m, "name"));
        }
    }
}
