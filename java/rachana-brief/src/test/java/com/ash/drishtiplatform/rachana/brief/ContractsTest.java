/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import com.ash.drishtiplatform.rachana.control.RelativeDates;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContractsTest {

    static SchemaValidator schema(String name) throws IOException {
        try (InputStream in = Brief.class.getResourceAsStream("schema/" + name)) {
            return new SchemaValidator(Fixtures.readMap(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
        }
    }

    @Test
    void theOfferIsCanonicalAndRoundTrips() throws Exception {
        Offer offer = Fixtures.worldEconomics();
        String json = Canon.json(offer);
        assertEquals(Canon.json(Offer.fromMap(Fixtures.readMap(json))), json, "write, read, write is the same bytes");
        assertEquals(offer.digest(), Canon.digest(Fixtures.readMap(json)), "the digest is of the text without its digest");
        assertTrue(schema("offer-2.schema.json").validate(Fixtures.readMap(json)).isEmpty(), schema("offer-2.schema.json").validate(Fixtures.readMap(json)).toString());
        assertTrue(json.indexOf("\"digest\"") < json.indexOf("\"fragments\""), "keys are sorted");
    }

    @Test
    void theDigestMovesWithTheContentAndNotWithTheDigest() {
        Offer a = Fixtures.worldEconomics();
        Offer b = new Offer(2, a.models(), List.of(), a.themes(), null).sealed();
        assertNotEquals(a.digest(), b.digest());
        assertEquals(a.digest(), new Offer(2, a.models(), a.fragments(), a.themes(), "anything").sealed().digest());
    }

    @Test
    void noFloatsInAContractValue() {
        assertThrows(IllegalArgumentException.class, () -> Canon.json(Map.of("x", 1.5)));
    }

    @Test
    void planEntriesObeyTheStateRules() throws Exception {
        List<Brief.Candidate> none = List.of();
        assertDoesNotThrow(() -> new Plan.Entry("i", "measure", "exact", "m:1", "file", false, "exact", none, null));
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "exact", "m:1", "agent", false, "exact", none, null), "exact only by file");
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "exact", "m:1", "file", true, "exact", none, null), "exact is never confirmed");
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "inferred", "m:1", "rule", true, "weak", none, "RMK-408"), "a rule's choice is not confirmed");
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "inferred", "m:1", "agent", true, "weak", none, "RMK-409"));
        assertDoesNotThrow(() -> new Plan.Entry("i", "measure", "inferred", "m:1", "person", true, "strong", none, null));
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "inferred", "m:1", "person", false, "strong", none, null), "the person's choice is confirmed");
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "question", "m:1", null, false, "none", none, null), "a question has no choice");
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "weird", null, null, false, "none", none, null));
        Brief.Candidate c = new Brief.Candidate("m:1", "x", "measure");
        assertThrows(IllegalArgumentException.class, () -> new Plan.Entry("i", "measure", "question", null, null, false, "none", List.of(c, c, c, c), null));
        Plan plan = new Plan(1, "b", "o", List.of(new Plan.Entry("i", "measure", "question", null, null, false, "none", List.of(c), "RMK-804")), null).sealed();
        String json = Canon.json(plan);
        assertEquals(json, Canon.json(Plan.fromMap(Fixtures.readMap(json))));
        assertTrue(schema("plan-1.schema.json").validate(Fixtures.readMap(json)).isEmpty());
    }

    /** The closed period list is written out from RelativeDates: every name, with N set where it has one, is a phrase RelativeDates reads. */
    @Test
    void theClosedPeriodListIsWhatRelativeDatesReads() {
        BusinessCalendar cal = BusinessCalendar.of("WEEKENDS");
        LocalDate today = LocalDate.of(2026, 12, 14);
        for (String p : Closed.PERIOD) {
            String phrase = p.replace("-N-", "-3-").replace('-', ' ');
            assertTrue(RelativeDates.resolve(phrase, today, cal).isPresent(), p + " is not a phrase of RelativeDates: " + phrase);
        }
    }
}
