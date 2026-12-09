/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The link map (PROTOCOL 4.1): the document and its hash, a map per reader, the base document's name for it, the ETag and 304 over HTTP. */
class LinkMapTest {

    private static Map<String, Object> kinds(boolean both) {
        Map<String, Object> k = new LinkedHashMap<>();
        k.put("trade", Map.of("address", "{base}/v/trade/{id}", "title", "Trade"));
        if (both) {
            k.put("counterparty", Map.of("address", "{base}/v/counterparty/{id}"));
        }
        return k;
    }

    private static Map<String, Object> source(Object caller) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("base", "https://drishti.example");
        m.put("signIn", Map.of("how", "page"));
        m.put("kinds", kinds(!"limited".equals(caller)));
        return m;
    }

    @Test
    void theMapIsServedWithItsHashAndEachReaderGetsItsOwn() {
        ProtocolHost p = new ProtocolHost("/rdp/v1", new MemoryHost("/rdp/v1")).links(LinkMapTest::source);
        assertEquals("/rdp/v1/links", ((Map<?, ?>) p.handle("GET", "/", Map.of(), null).body()).get("links"));
        Map<?, ?> full = (Map<?, ?>) p.handle(null, "GET", "/links", Map.of(), null).body();
        Map<?, ?> limited = (Map<?, ?>) p.handle("limited", "GET", "/links", Map.of(), null).body();
        assertEquals(1L, full.get("links"));
        assertEquals("[\"trade\",\"counterparty\"]", Json.write(List.copyOf(((Map<?, ?>) full.get("kinds")).keySet())));
        assertEquals("[\"trade\"]", Json.write(List.copyOf(((Map<?, ?>) limited.get("kinds")).keySet())));
        assertNotEquals(full.get("version"), limited.get("version"));
        assertEquals(full.get("version"), ((Map<?, ?>) p.handle(null, "GET", "/links", Map.of(), null).body()).get("version"));
    }

    @Test
    void aHostWithoutAMapNamesNoneAndAnswers404() {
        ProtocolHost p = new ProtocolHost("/rdp/v1", new MemoryHost("/rdp/v1"));
        assertTrue(!((Map<?, ?>) p.handle("GET", "/", Map.of(), null).body()).containsKey("links"));
        assertEquals(404, p.handle("GET", "/links", Map.of(), null).status());
    }

    @Test
    void theEtagIsTheVersionAndAMatchingIfNoneMatchIs304() throws Exception {
        try (ReferenceServer s = new ReferenceServer(0, "/rdp/v1", null)) {
            s.host().protocol().links(LinkMapTest::source);
            HttpClient c = HttpClient.newHttpClient();
            HttpResponse<String> r = c.send(HttpRequest.newBuilder(URI.create(s.url() + "/links")).build(), HttpResponse.BodyHandlers.ofString());
            Map<?, ?> doc = (Map<?, ?>) Json.read(r.body());
            String tag = "\"" + doc.get("version") + "\"";
            assertEquals(200, r.statusCode());
            assertEquals(tag, r.headers().firstValue("ETag").orElse(""));
            assertEquals("private, max-age=300", r.headers().firstValue("Cache-Control").orElse(""));
            HttpResponse<String> again = c.send(HttpRequest.newBuilder(URI.create(s.url() + "/links")).header("If-None-Match", "\"x\", " + tag).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(304, again.statusCode());
            assertEquals("", again.body());
            assertEquals(tag, again.headers().firstValue("ETag").orElse(""));
            assertEquals(200, c.send(HttpRequest.newBuilder(URI.create(s.url() + "/links")).header("If-None-Match", "\"old\"").build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode());
        }
    }
}
