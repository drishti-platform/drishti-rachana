/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.offer.OfferIds;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Test fixtures: the module folder, the shared Offer of the vectors, and the switch that writes goldens (-Drachana.vectors.write=true). */
final class Fixtures {
    private Fixtures() {}

    static final boolean WRITE = Boolean.getBoolean("rachana.vectors.write");

    static Path root() {
        return Path.of(System.getProperty("rachana.brief.root", "."));
    }

    static Path vectors() {
        return root().resolve("src/test/resources/vectors/strict");
    }

    /** The Offer every strict vector reads against: two models (Population is offered twice, a tie), a fragment with an alias, a theme. */
    static Offer worldEconomics() {
        String w = "world-economics@1";
        String r = "region-economics@1";
        Offer.ModelOffer world = new Offer.ModelOffer(w, "world-economics", "GDP, growth and population by country", List.of(
                f(w, "Region", "string"), f(w, "Income group", "string"), f(w, "Country", "string"), f(w, "Year", "date"), f(w, "GDP per head", "number"),
                f(w, "Active", "boolean")),
                List.of(m(w, "GDP (USD bn)"), m(w, "Average growth"), m(w, "Population"), m(w, "Loans by sector and size")),
                List.of(new Offer.Perspective(OfferIds.perspective(w, "Overview"), "Overview")), List.of());
        Offer.ModelOffer region = new Offer.ModelOffer(r, "region-economics", "Regional figures", List.of(f(r, "District", "string")),
                List.of(m(r, "Population"), m(r, "Unemployment")), List.of(), List.of());
        String ref = "finance/trend-with-band@1";
        Offer.FragmentOffer frag = new Offer.FragmentOffer(OfferIds.fragment(ref), ref, "A trend with a band", List.of(
                new Offer.Param("rows.measure", "measure", true, "the measure"), new Offer.Param("rows.date", "field", true, "the date")), List.of("trend band"));
        return new Offer(2, List.of(world, region), List.of(frag), List.of(new Offer.ThemeOffer(OfferIds.theme("Dark"), "Dark")), null).sealed();
    }

    private static Offer.OfferField f(String model, String name, String type) {
        String table = model.startsWith("world") ? "world" : "region";
        return new Offer.OfferField(OfferIds.field(model, name), name, type, null, null, table + "." + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '_'));
    }

    private static Offer.OfferMeasure m(String model, String name) {
        return new Offer.OfferMeasure(OfferIds.measure(model, name), name, null, null, true);
    }

    /** Writes the file when asked (and always when missing), then reads it: the vectors are the files, not the Java. */
    static String golden(Path file, String actual) throws IOException {
        if (WRITE || !Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, actual, StandardCharsets.UTF_8);
        }
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> readMap(String json) {
        return (Map<String, Object>) Json.read(json);
    }
}
