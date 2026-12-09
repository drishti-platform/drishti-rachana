/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.data.Subscription;
import com.ash.drishtiplatform.rachana.data.TableProvider;
import com.ash.drishtiplatform.rachana.live.LiveTablesTest.Feed;
import com.ash.drishtiplatform.rachana.live.LiveTablesTest.Memory;
import com.ash.drishtiplatform.rachana.live.spi.Authoriser;
import com.ash.drishtiplatform.rachana.live.spi.ReaderView;
import com.ash.drishtiplatform.rachana.live.spi.SnapshotSource;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/**
 * A resume ({@code after=}, PROTOCOL 8.3) gives the reader the same table as the uninterrupted stream, for every reader (a scope, masks,
 * none), and a deletion at a record version keeps the key gone from any change at that version or an older one (LIVE_TABLES 1.3), in
 * the stream and in the replay alike.
 */
class ResumeEqualsUninterruptedTest {

    private static final Object BOOK_A = Map.of("op", "==", "args", List.of(Map.of("col", "BOOK"), Map.of("lit", "A")));
    private static final List<String> READERS = List.of("alice", "mia", "bob");

    private static LiveTables engine(Memory src, Feed feed) {
        LiveTables lt = LiveTablesTest.engine(src, feed, "", null);
        lt.authoriser(new Authoriser() {
            @Override
            public ReaderView view(Object caller, String table) {
                return switch (String.valueOf(caller)) {
                    case "alice" -> new ReaderView("alice", BOOK_A, Set.of(), null, null, Set.of(), "read only");
                    case "mia" -> new ReaderView("mia", null, Set.of("QTY"), null, null, Set.of(), "read only");
                    default -> ReaderView.all();
                };
            }
        });
        return lt;
    }

    private static List<Object> key(long id) {
        return List.of(id);
    }

    /** A reader's table from the frames it was sent, applied in order (PROTOCOL 8.1), by key text. */
    @SuppressWarnings("unchecked")
    static Map<String, Map<String, Object>> apply(Map<String, Map<String, Object>> start, List<Map<String, Object>> frames) {
        Map<String, Map<String, Object>> t = new TreeMap<>(start);
        for (Map<String, Object> f : frames) {
            if (!"msg".equals(f.get("t"))) {
                continue;
            }
            Map<String, Object> d = (Map<String, Object>) f.get("data");
            if (d.get("reset") instanceof List<?> reset) {
                t.clear();
                reset.forEach(r -> t.put(String.valueOf(((Map<String, Object>) r).get("ID")), (Map<String, Object>) r));
            }
            for (Object k : d.get("remove") instanceof List<?> l ? l : List.of()) {
                t.remove(String.valueOf(((List<Object>) k).get(0)));
            }
            for (String op : List.of("update", "add")) {
                for (Object r : d.get(op) instanceof List<?> l ? l : List.of()) {
                    Map<String, Object> row = (Map<String, Object>) r;
                    t.merge(String.valueOf(row.get("ID")), new LinkedHashMap<>(row), (a, b) -> {
                        Map<String, Object> m = new LinkedHashMap<>(a);
                        m.putAll(b);
                        return m;
                    });
                }
            }
        }
        return t;
    }

    /** The reader's table as the host answers it now, with its position. */
    @SuppressWarnings("unchecked")
    static Map<String, Map<String, Object>> page(LiveTables lt, String reader) {
        Map<String, Object> p = lt.rows("trades", Map.of("limit", 100_000), reader);
        List<String> cols = (List<String>) p.get("columns");
        Map<String, Map<String, Object>> t = new TreeMap<>();
        for (List<Object> v : (List<List<Object>>) p.get("values")) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 0; i < cols.size(); i++) {
                row.put(cols.get(i), v.get(i));
            }
            t.put(String.valueOf(row.get("ID")), row);
        }
        return t;
    }

    @SuppressWarnings("unchecked")
    static String position(LiveTables lt, String reader) {
        Map<String, Object> v = (Map<String, Object>) lt.rows("trades", Map.of("limit", 1), reader).get("version");
        return v.get("epoch") + ":" + v.get("seq");
    }

    static String token(Map<String, Object> f) {
        return f.get("epoch") + ":" + f.get("seq");
    }

    static String json(Map<String, Map<String, Object>> t) {
        return Json.write(t);
    }

    // ---- deterministic ----------------------------------------------------------------------------------------------

    @Test
    void theKeptVersionsOfDepartedKeysAreBoundedAndTheEldestIsEvicted() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        for (long id = 1; id <= 5; id++) {
            src.put(LiveTablesTest.row(id, 5, "A", 10, null));
        }
        Feed feed = new Feed();
        LiveTables lt = LiveTablesTest.engine(src, feed, "", LiveTables.Options.DEFAULTS.withTombs(3));
        lt.authoriser((caller, table) -> ReaderView.all());
        lt.rows("trades", Map.of("limit", 10), "bob");
        for (long id = 1; id <= 5; id++) {
            feed.l.delete(key(id), 5L, null);                                  // five departures, room for three
        }
        Map<String, Object> d = lt.describe().get(0);
        assertEquals(3L, d.get("tombs"), "never more than the bound: " + d);
        assertEquals(2L, d.get("tombsEvicted"), d.toString());
        feed.l.upsert(LiveTablesTest.row(5, 4, "A", 99, null), null);          // the newest departure: an older version stays out
        feed.l.upsert(LiveTablesTest.row(1, 4, "A", 99, null), null);          // the eldest was evicted: it is told again
        assertEquals("[\"1\"]", Json.write(new ArrayList<>(page(lt, "bob").keySet())), "only the evicted key came back");
    }

    @Test
    void aRowDeletedAfterTheResumePositionIsRemovedOnTheResumeForAMaskedReader() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        src.put(LiveTablesTest.row(1, 1, "A", 10, null));
        Feed feed = new Feed();
        LiveTables lt = engine(src, feed);
        Map<String, Map<String, Object>> start = page(lt, "mia");
        String at = position(lt, "mia");
        List<Map<String, Object>> live = new CopyOnWriteArrayList<>();
        Subscription s = lt.subscribe("trades", TableProvider.Subscribe.after(at), live::add, "mia");
        feed.l.upsert(LiveTablesTest.row(1, 2, "A", 11, null), null);
        String mid = token(live.get(live.size() - 1));
        feed.l.delete(key(1), 3L, null);
        Map<String, Map<String, Object>> full = apply(start, live);
        assertEquals("{}", json(full), "the uninterrupted stream removed the row");

        Map<String, Map<String, Object>> held = apply(start, live.subList(0, 1));
        List<Map<String, Object>> tail = new ArrayList<>();
        Subscription again = lt.subscribe("trades", TableProvider.Subscribe.after(mid), tail::add, "mia");
        assertTrue(again.recovered());
        assertEquals(json(full), json(apply(held, tail)), "the resumed reader removes it too: " + tail);
        s.close();
        again.close();
    }

    @Test
    void aResumeNeverTellsAReaderOfARowOutsideTheirScope() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        src.put(LiveTablesTest.row(1, 1, "A", 10, null));
        Feed feed = new Feed();
        LiveTables lt = engine(src, feed);
        String at = position(lt, "alice");
        feed.l.upsert(LiveTablesTest.row(1, 2, "A", 11, null), null);          // alice's seq 1
        feed.l.upsert(LiveTablesTest.row(2, 1, "B", 5, null), null);           // outside alice's scope
        feed.l.upsert(LiveTablesTest.row(1, 3, "B", 12, null), null);          // row 1 leaves alice's scope: her seq 2
        feed.l.delete(key(2), 2L, null);                                       // outside: nothing for her
        List<Map<String, Object>> tail = new ArrayList<>();
        Subscription again = lt.subscribe("trades", TableProvider.Subscribe.after(at.replaceAll(":\\d+$", ":1")), tail::add, "alice");
        assertTrue(again.recovered());
        assertEquals(1, tail.size(), tail.toString());
        assertEquals("[[1]]", Json.write(((Map<?, ?>) tail.get(0).get("data")).get("remove")), "only her own row leaves: " + tail);
        assertFalse(tail.toString().contains("\"B\""), tail.toString());
        again.close();
    }

    @Test
    void aDeletionAtAVersionKeepsTheKeyGoneFromThatVersionAndOlderInTheStreamAndTheReplay() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        src.put(LiveTablesTest.row(1, 3, "A", 10, null));
        src.put(LiveTablesTest.row(2, 1, "A", 20, null));
        Feed feed = new Feed();
        LiveTables lt = engine(src, feed);
        Map<String, Map<String, Object>> start = page(lt, "mia");
        String at = position(lt, "mia");
        List<Map<String, Object>> live = new CopyOnWriteArrayList<>();
        Subscription s = lt.subscribe("trades", TableProvider.Subscribe.after(at), live::add, "mia");
        feed.l.delete(key(1), 2L, null);                                       // older than the row held (3): dropped
        assertEquals(Set.of("1", "2"), page(lt, "bob").keySet());
        feed.l.delete(key(1), 5L, null);                                       // gone at 5
        feed.l.upsert(LiveTablesTest.row(1, 4, "A", 40, null), null);          // older than the deletion: dropped
        feed.l.upsert(LiveTablesTest.row(1, 5, "A", 50, null), null);          // the deletion's own version: dropped
        feed.l.delete(key(2), null, null);                                     // no version: gone at the row's own (1)
        feed.l.upsert(LiveTablesTest.row(2, 1, "A", 21, null), null);          // dropped
        feed.l.upsert(LiveTablesTest.row(3, 4, "DEAD", 1, null), null);        // never held, newest seen 4
        feed.l.upsert(LiveTablesTest.row(3, 2, "A", 1, null), null);           // older: dropped
        assertEquals(Set.of(), page(lt, "bob").keySet(), "nothing came back");
        assertEquals("{}", json(apply(start, live)));
        feed.l.upsert(LiveTablesTest.row(1, 6, "A", 60, null), null);          // newer than the deletion: back
        assertEquals(Set.of("1"), page(lt, "bob").keySet());
        List<Map<String, Object>> replay = new ArrayList<>();
        Subscription again = lt.subscribe("trades", TableProvider.Subscribe.after(at), replay::add, "mia");
        assertEquals(json(apply(start, live)), json(apply(start, replay)), "the replay keeps the tombs: " + replay);
        assertEquals(json(page(lt, "mia")), json(apply(start, live)));
        s.close();
        again.close();
    }

    // ---- property ---------------------------------------------------------------------------------------------------

    /** The version rule as a reference model: key text to {version, row or null}. */
    private static final class Model {
        final Map<String, Object[]> keys = new TreeMap<>();

        void upsert(Map<String, Object> r) {
            String k = String.valueOf(r.get("ID"));
            long v = (long) r.get("V");
            Object[] was = keys.get(k);
            if (was != null && v <= (long) was[0]) {
                return;
            }
            keys.put(k, new Object[] {v, "DEAD".equals(r.get("BOOK")) ? null : r});
        }

        void delete(String k, long v) {
            Object[] was = keys.get(k);
            if (was != null && (long) was[0] > v) {
                return;
            }
            keys.put(k, new Object[] {Math.max(v, was == null ? v : (long) was[0]), null});
        }

        Set<String> held() {
            Set<String> out = new java.util.TreeSet<>();
            keys.forEach((k, e) -> {
                if (e[1] != null) {
                    out.add(k);
                }
            });
            return out;
        }
    }

    /** A random change log: new rows, newer versions (some skipping), stale and duplicate versions, rows leaving, deletions at a version. */
    private static void drive(Feed feed, Model model, Random r, int n) {
        long[] versions = new long[25];
        versions[0] = 1;
        for (int i = 0; i < n; i++) {
            int t = r.nextInt(versions.length);
            int roll = r.nextInt(100);
            if (roll < 10) {
                long v = r.nextInt(4) == 0 && versions[t] > 0 ? versions[t] - 1 : ++versions[t];        // sometimes an old deletion
                feed.l.delete(key(t), v, null);
                model.delete(String.valueOf(t), v);
            } else if (roll < 22 && versions[t] > 1) {
                Map<String, Object> row = LiveTablesTest.row((long) t, versions[t] - 1 - r.nextInt((int) versions[t] - 1), "A", 0, null);
                feed.l.upsert(row, null);
                model.upsert(row);
            } else if (roll < 28 && versions[t] > 0) {
                Map<String, Object> row = LiveTablesTest.row((long) t, versions[t], "B", -1, null);
                feed.l.upsert(row, null);
                model.upsert(row);
            } else {
                versions[t] += 1 + (r.nextInt(5) == 0 ? 2 : 0);
                Map<String, Object> row = LiveTablesTest.row((long) t, versions[t], roll < 36 ? "DEAD" : r.nextBoolean() ? "A" : "B",
                        r.nextInt(1000), null);
                feed.l.upsert(row, null);
                model.upsert(row);
            }
        }
    }

    @Test
    void forManySeedsEveryResumePositionGivesEveryReaderTheUninterruptedTable() {
        for (int seed = 1; seed <= 300; seed++) {
            Memory src = new Memory(SnapshotSource.Tier.WHOLE);
            src.put(LiveTablesTest.row(0L, 1, "A", 1, null));
            Feed feed = new Feed();
            LiveTables lt = engine(src, feed);
            Map<String, Map<String, Map<String, Object>>> starts = new LinkedHashMap<>();
            Map<String, List<Map<String, Object>>> lives = new LinkedHashMap<>();
            List<Subscription> subs = new ArrayList<>();
            for (String reader : READERS) {
                starts.put(reader, page(lt, reader));
                List<Map<String, Object>> live = new CopyOnWriteArrayList<>();
                subs.add(lt.subscribe("trades", TableProvider.Subscribe.after(position(lt, reader)), live::add, reader));
                lives.put(reader, live);
            }
            Model model = new Model();
            model.upsert(LiveTablesTest.row(0L, 1, "A", 1, null));
            drive(feed, model, new Random(seed), 250);
            assertEquals(model.held(), page(lt, "bob").keySet(), "seed " + seed + ": the version rule, deletions included");
            for (String reader : READERS) {
                List<Map<String, Object>> live = lives.get(reader);
                String full = json(apply(starts.get(reader), live));
                assertEquals(json(page(lt, reader)), full, "seed " + seed + " " + reader + ": the stream is the table");
                for (int cut = 0; cut < live.size(); cut += Math.max(1, live.size() / 7)) {
                    Map<String, Map<String, Object>> held = apply(starts.get(reader), live.subList(0, cut + 1));
                    List<Map<String, Object>> tail = new ArrayList<>();
                    Subscription again = lt.subscribe("trades", TableProvider.Subscribe.after(token(live.get(cut))), tail::add, reader);
                    assertTrue(again.recovered(), "seed " + seed + " " + reader);
                    assertEquals(full, json(apply(held, tail)), "seed " + seed + " " + reader + " resumed after " + token(live.get(cut)));
                    again.close();
                }
            }
            subs.forEach(Subscription::close);
            lt.close();
        }
    }
}
