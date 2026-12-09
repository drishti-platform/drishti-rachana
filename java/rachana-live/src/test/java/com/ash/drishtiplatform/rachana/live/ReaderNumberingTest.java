/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.data.Subscription;
import com.ash.drishtiplatform.rachana.data.TableProvider;
import com.ash.drishtiplatform.rachana.live.LiveTablesTest.Feed;
import com.ash.drishtiplatform.rachana.live.LiveTablesTest.Memory;
import com.ash.drishtiplatform.rachana.live.spi.Authoriser;
import com.ash.drishtiplatform.rachana.live.spi.ReaderView;
import com.ash.drishtiplatform.rachana.live.spi.SnapshotSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/** Noninterference (PROTOCOL 9.1): a numbering of the change stream per reader, and masks that say why (PROTOCOL 3.2). */
class ReaderNumberingTest {

    private static final Object BOOK_A = Map.of("op", "==", "args", List.of(Map.of("col", "BOOK"), Map.of("lit", "A")));

    private static LiveTables engine(Memory src, Feed feed) {
        LiveTables lt = LiveTablesTest.engine(src, feed, "", null);
        lt.maskReasons(Map.of("entitlement", "Outside your entitlement"));
        lt.authoriser(new Authoriser() {
            @Override
            public ReaderView view(Object caller, String table) {
                return switch (String.valueOf(caller)) {
                    case "alice" -> new ReaderView("alice", BOOK_A, Set.of(), null, null, Set.of(), "read only");
                    case "mia" -> new ReaderView("mia", null, Set.of("QTY"), null, null, Set.of(), "read only", Map.of("QTY", "entitlement"),
                            List.of(Map.of("id", "masks", "text", "Quantities are hidden for your role.")));
                    default -> ReaderView.all();
                };
            }
        });
        return lt;
    }

    @Test
    void aChangeOfARowOutsideTheScopeIsNoMessageAndNoGapForTheReader() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        src.put(LiveTablesTest.row(1, 1, "A", 10, null));
        src.put(LiveTablesTest.row(2, 1, "B", 20, null));
        Feed feed = new Feed();
        LiveTables lt = engine(src, feed);
        Map<String, Object> v0 = lt.rows("trades", Map.of(), "alice");
        assertEquals(1L, v0.get("total"));
        @SuppressWarnings("unchecked")
        String after = ((Map<String, Object>) v0.get("version")).get("epoch") + ":0";
        List<Map<String, Object>> got = new CopyOnWriteArrayList<>();
        Subscription s = lt.subscribe("trades", TableProvider.Subscribe.after(after), got::add, "alice");
        assertTrue(s.recovered());
        feed.l.upsert(LiveTablesTest.row(2, 2, "B", 21, null), null);          // hidden
        feed.l.upsert(LiveTablesTest.row(3, 1, "B", 5, null), null);           // hidden, new
        assertEquals(List.of(), got, "nothing is sent for a change outside the scope");
        feed.l.upsert(LiveTablesTest.row(1, 2, "A", 11, null), null);          // in scope
        feed.l.upsert(LiveTablesTest.row(1, 3, "B", 11, null), null);          // leaves the scope: a remove
        assertEquals(List.of(1L, 2L), got.stream().map(f -> f.get("seq")).toList(), "the reader's own seq, dense");
        assertTrue(got.get(1).get("data").toString().contains("remove"), got.get(1).toString());
        assertEquals(2L, ((Map<?, ?>) lt.rows("trades", Map.of(), "alice").get("version")).get("seq"), "answers are in the same numbering");
        assertEquals(4L, ((Map<?, ?>) lt.rows("trades", Map.of(), "bob").get("version")).get("seq"), "an unrestricted reader has the table's");
        s.close();
    }

    @Test
    void aReaderResumesFromAPositionInTheirOwnNumbering() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        src.put(LiveTablesTest.row(1, 1, "A", 10, null));
        Feed feed = new Feed();
        LiveTables lt = engine(src, feed);
        @SuppressWarnings("unchecked")
        String epoch = (String) ((Map<String, Object>) lt.rows("trades", Map.of(), "alice").get("version")).get("epoch");
        feed.l.upsert(LiveTablesTest.row(9, 1, "B", 1, null), null);
        feed.l.upsert(LiveTablesTest.row(1, 2, "A", 11, null), null);
        List<Map<String, Object>> got = new CopyOnWriteArrayList<>();
        Subscription s = lt.subscribe("trades", TableProvider.Subscribe.after(epoch + ":0"), got::add, "alice");
        assertTrue(s.recovered());
        assertEquals(List.of(1L), got.stream().map(f -> f.get("seq")).toList());
        assertEquals("gap", lt.changes("trades", epoch + ":7", "alice").get(0).get("t"), "a position beyond the reader's own is a gap");
        s.close();
    }

    @Test
    void aMaskedValueSaysWhyOnlyWithAListedWordAndTheAnswerCarriesTheReadersNotices() {
        Memory src = new Memory(SnapshotSource.Tier.WHOLE);
        src.put(LiveTablesTest.row(1, 1, "A", 10, null));
        LiveTables lt = engine(src, new Feed());
        Map<String, Object> page = lt.rows("trades", Map.of("columns", List.of("ID", "QTY")), "mia");
        assertEquals("[[1,{\"$masked\":true,\"reason\":\"entitlement\"}]]", com.ash.drishtiplatform.rachana.parse.Json.write(page.get("values")));
        assertEquals("Quantities are hidden for your role.", lt.notices("trades", "mia").get(0).get("text"));
        assertEquals(Map.of("entitlement", "Outside your entitlement"), lt.maskReasons());
    }
}
