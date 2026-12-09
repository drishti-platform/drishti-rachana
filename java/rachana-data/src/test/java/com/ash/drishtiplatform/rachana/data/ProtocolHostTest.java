/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The protocol's routes and bridge over several providers (LIVE_TABLES step L2): one host, each table answered by its own provider. */
class ProtocolHostTest {

    private static MemoryHost host(String table, String rows) {
        MemoryHost h = new MemoryHost("");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> r = (List<Map<String, Object>>) Json.read(rows);
        h.put(Json.read("{\"name\":\"" + table + "\",\"key\":[\"id\"],\"columns\":[{\"name\":\"id\",\"type\":\"string\"},{\"name\":\"n\",\"type\":\"integer\"}],"
                + "\"can\":[\"page\",\"sort\",\"count\",\"changes\",\"replay\"]}"), r, "e1");
        return h;
    }

    @Test
    void eachTableIsAnsweredByItsProviderAndTheListingIsEveryProviders() {
        MemoryHost a = host("a", "[{\"id\":\"x\",\"n\":1}]");
        MemoryHost b = host("b", "[{\"id\":\"y\",\"n\":2},{\"id\":\"z\",\"n\":3}]");
        ProtocolHost p = new ProtocolHost("/rdp/v1", a).add(b);
        Map<?, ?> list = (Map<?, ?>) p.handle("GET", "/tables", Map.of(), null).body();
        assertEquals("[\"a\",\"b\"]", Json.write(((List<?>) list.get("tables")).stream().map(t -> ((Map<?, ?>) t).get("name")).toList()));
        Map<?, ?> page = (Map<?, ?>) p.handle("GET", "/tables/b/rows", Map.of("sort", "-n", "shape", "objects"), null).body();
        assertEquals("[{\"id\":\"z\",\"n\":3},{\"id\":\"y\",\"n\":2}]", Json.write(page.get("rows")));
        assertEquals(2L, page.get("total"));
        assertEquals(404, p.handle("GET", "/tables/c", Map.of(), null).status());
    }

    @Test
    void aDocumentIsCheckedBeforeAProviderSeesIt() {
        List<Object> seen = new ArrayList<>();
        MemoryHost a = host("a", "[]");
        TableProvider spy = new TableProvider() {
            public boolean has(String n) { return a.has(n); }
            public List<Map<String, Object>> tables(Object c) { return a.tables(c); }
            public com.ash.drishtiplatform.rachana.table.TableSchema schema(String n, Object c) { return a.schema(n, c); }
            public Map<String, Object> schemaDoc(String n, Object c) { return a.schemaDoc(n, c); }
            public Map<String, Object> version(String n, Object c) { return a.version(n, c); }
            public Map<String, Object> rows(String n, Map<String, Object> q, Object c) { seen.add(c); return a.rows(n, q, c); }
            public List<Map<String, Object>> changes(String n, String after, Object c) { return a.changes(n, after, c); }
            public Subscription subscribe(String n, Subscribe r, java.util.function.Consumer<Map<String, Object>> s, Object c) {
                return a.subscribe(n, r, s, c);
            }
        };
        ProtocolHost p = new ProtocolHost("", spy);
        assertEquals(422, p.handle("me", "POST", "/tables/a/query", Map.of(), Json.read("{\"group\":{\"by\":[\"id\"]}}")).status());
        assertEquals(422, p.handle("me", "POST", "/tables/a/query", Map.of(), Json.read("{\"nope\":1}")).status());
        assertTrue(seen.isEmpty(), "the provider saw a document the host refuses");
        assertEquals(200, p.handle("me", "POST", "/tables/a/query", Map.of(), Map.of()).status());
        assertEquals(List.of("me"), seen, "the caller reaches the provider");
    }

    @Test
    void groupAtDepthAndDistinctPassThroughTheHost() {
        MemoryHost a = new MemoryHost("");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> r = (List<Map<String, Object>>) Json.read("[{\"id\":\"1\",\"region\":\"N\",\"month\":\"01\",\"n\":120},"
                + "{\"id\":\"2\",\"region\":\"N\",\"month\":\"02\",\"n\":135},{\"id\":\"3\",\"region\":\"E\",\"month\":\"01\",\"n\":75}]");
        a.put(Json.read("{\"name\":\"s\",\"key\":[\"id\"],\"columns\":[{\"name\":\"id\",\"type\":\"string\"},{\"name\":\"region\",\"type\":\"string\"},"
                + "{\"name\":\"month\",\"type\":\"string\"},{\"name\":\"n\",\"type\":\"integer\"}],\"can\":[\"page\",\"sort\",\"group\",\"distinct\"]}"), r, "e1");
        ProtocolHost p = new ProtocolHost("", a);
        Map<?, ?> g = (Map<?, ?>) p.handle("POST", "/tables/s/query", Map.of(), Json.read("{\"group\":{\"by\":[\"region\",\"month\"],\"values\":["
                + "{\"name\":\"rev\",\"agg\":\"sum\",\"col\":\"n\"},{\"name\":\"months\",\"agg\":\"distinct\",\"col\":\"month\"}],\"totals\":true},"
                + "\"sort\":[{\"col\":\"rev\",\"dir\":\"desc\"}]}")).body();
        assertEquals("[\"region\",\"month\",\"rev\",\"months\"]", Json.write(g.get("columns")), Json.write(g));
        assertEquals("[[\"N\",\"02\",135,1],[\"N\",\"01\",120,1],[\"E\",\"01\",75,1]]", Json.write(g.get("values")));
        Map<?, ?> d = (Map<?, ?>) p.handle("POST", "/tables/s/query", Map.of(), Json.read("{\"distinct\":{\"col\":\"region\",\"counts\":true}}")).body();
        assertEquals("[[\"E\",1],[\"N\",2]]", Json.write(d.get("values")));
        assertEquals(422, p.handle("POST", "/tables/s/query", Map.of(), Json.read("{\"distinct\":{\"col\":\"region\"},\"limit\":3}")).status());
        assertEquals(422, p.handle("POST", "/tables/s/query", Map.of(), Json.read("{\"rotate\":1}")).status());
    }

    @Test
    void aMemoryTableRefusesAWindowedSubscription() {
        MemoryHost a = host("a", "[]");
        ProtocolError e = assertThrows(ProtocolError.class, () -> a.protocol().subscribe("a",
                new TableProvider.Subscribe(null, null, 0, List.of(List.of("x")), false), f -> { }, null));
        assertEquals("rdp.query.unsupported", e.code());
    }

    @Test
    void theBridgeSubscribesThroughTheTablesProvider() {
        MemoryHost a = host("a", "[]");
        MemoryHost b = host("b", "[]");
        ProtocolHost p = new ProtocolHost("", a, b);
        List<Map<String, Object>> out = new ArrayList<>();
        try (ProtocolHost.Bridge br = p.bridge(out::add)) {
            Map<String, Object> res = br.handle(Map.of("rdp", 1L, "t", "sub", "id", "s1", "table", "b"));
            assertEquals("{\"recovered\":true,\"version\":{\"epoch\":\"e1\",\"seq\":0}}", Json.write(res.get("body")));
            b.publish(Map.of("table", "b", "add", List.of(Map.of("id", "q", "n", 1L))));
            a.publish(Map.of("table", "a", "add", List.of(Map.of("id", "q", "n", 1L))));
            assertEquals(1, out.size());
            assertEquals("b", out.get(0).get("table"));
        }
    }

    /** A host mounting the protocol on its own routes reads a window's keys as this host does: lists as they are, a bare value as a one-part key. */
    @Test
    void keysAreReadAsTheProtocolSendsThem() {
        assertEquals(List.of(List.of("T1"), List.of("A", 2L)), ProtocolHost.keys(List.of("T1", List.of("A", 2L))));
        assertEquals(List.of(), ProtocolHost.keys(null));
        assertEquals(List.of(), ProtocolHost.keys("not a list"));
        List<Object> withNull = new ArrayList<>();
        withNull.add(null);
        assertEquals(1, ProtocolHost.keys(withNull).size());
    }
}
