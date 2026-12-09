/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.control.BusinessDays;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.ViewJson;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import com.ash.drishtiplatform.rachana.wire.ScreenWire;
import com.ash.drishtiplatform.rachana.wire.TableRows;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * The three host seams of {@link ViewBuilder} (i9d, design i9d-host-level-14 option a): the host's {@link ScreenWire} (augment hook and
 * table rows), the entities the host already resolved on the {@link ViewBuilder.Request}, and the bind runner. Each leaves a host that does
 * not use it with the same view, byte for byte.
 */
class HostSeamsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);
    private static final Rachana R = Rachana.core().language("1.3");
    private static final BusinessDays DAYS = BusinessDays.of(TODAY, BusinessCalendar.of("WEEKENDS"));

    private static final String LINKED = """
            rachana: 1.3
            sutra: seams
            version: 1
            panels:
              - id: rows
                kind: table
                rows: $.rows
                columns:
                  - { label: Id, bind: "@.id" }
              - id: quote
                kind: table
                source: "link($.q, 'quote')"
                rows: $.rows
                columns:
                  - { label: Px, bind: "@.px" }
              - id: other
                kind: table
                source: "link($.o, 'quote')"
                rows: $.rows
                columns:
                  - { label: Px, bind: "@.px" }
            """;

    /** A provider holding quotes Q1 and Q2, counting what it is asked to fetch. */
    static final class Quotes implements TableProvider {
        final List<EntityRef> asked = new ArrayList<>();

        @Override
        public List<EntityHit> search(String kind, String text, int limit, Duration budget, AsOf at) {
            return List.of();
        }

        @Override
        public List<EntityHit> list(String kind, String text, int limit, Duration budget, AsOf at, SourceFailures failures) {
            return List.of();
        }

        @Override
        public List<EntityHit> listAcross(String kind, int max, Duration budget, AsOf at, SourceFailures failures) {
            return List.of();
        }

        @Override
        public synchronized Map<EntityRef, Entity> fetchAll(Collection<EntityRef> refs, Duration budget, AsOf at, SourceFailures failures) {
            Map<EntityRef, Entity> out = new LinkedHashMap<>();
            for (EntityRef r : refs) {
                asked.add(r);
                if (r.kind().equals("quote") || r.kind().equals("trade")) {
                    out.put(r, new Entity(r, Node.of(Map.of("rows", List.of(Map.of("px", "stored-" + r.id())), "id", r.id()))));
                }
            }
            return out;
        }
    }

    private static Sutra sutra(String text) {
        return R.parser().parse(text, "seams.sutra.yaml", "test");
    }

    private static Entity record() {
        return new Entity(EntityRef.of("record", "c"), Node.of(Map.of("rows", List.of(Map.of("id", "A")), "q", "Q1", "o", "Q2", "trade", "T1")));
    }

    private static ViewBuilder views(TableProvider tables) {
        return R.views(BindHooks.core(), PivotEngine.NONE, tables, DAYS, Duration.ofSeconds(2));
    }

    // ---- seam 2: entities the host resolved -------------------------------------------------------------------------------------

    @Test
    void theHostsLinkedEntitiesAreUsedAndNeverFetchedAgain() {
        Quotes tables = new Quotes();
        EntityRef q1 = EntityRef.of("quote", "Q1");
        Entity hosts = new Entity(q1, Node.of(Map.of("rows", List.of(Map.of("px", "host-Q1")))));
        ViewModel v = views(tables).build(ViewBuilder.Request.of(record(), sutra(LINKED)).withAsOf(AsOf.of(TODAY))
                .withLinked(Map.of(q1, hosts), Set.of(), Set.of()));
        String json = ViewJson.write(v);
        assertThat(json).contains("host-Q1").contains("stored-Q2").doesNotContain("stored-Q1");
        assertThat(tables.asked).containsExactly(EntityRef.of("quote", "Q2"));   // Core fetched only what the host did not resolve
    }

    @Test
    void theHostsPendingAndRefusedEntitiesAreSaidSoAndNotFetched() {
        Quotes tables = new Quotes();
        Sutra s = sutra(LINKED);
        ViewModel v = views(tables).build(ViewBuilder.Request.of(record(), s).withAsOf(AsOf.of(TODAY))
                .withLinked(Map.of(), Set.of(EntityRef.of("quote", "Q1")), Set.of(EntityRef.of("quote", "Q2"))));
        assertThat(tables.asked).isEmpty();
        ViewModel.PanelView quote = v.panels().get(1);
        ViewModel.PanelView other = v.panels().get(2);
        assertThat(other.denied()).isNotNull();                                // refused: "no access", none of its values
        assertThat(ViewJson.write(quote)).doesNotContain("stored-Q1");
        assertThat(quote).isNotEqualTo(views(new Quotes()).build(ViewBuilder.Request.of(record(), s).withAsOf(AsOf.of(TODAY))).panels().get(1));
    }

    @Test
    void noOrEmptyHostEntitiesGiveTheSameViewAsBefore() {
        Sutra s = sutra(LINKED);
        ViewBuilder.Request plain = ViewBuilder.Request.of(record(), s).withAsOf(AsOf.of(TODAY));
        String before = ViewJson.write(views(new Quotes()).build(plain));
        assertThat(ViewJson.write(views(new Quotes()).build(plain.withLinked(null, null, null)))).isEqualTo(before);
        assertThat(ViewJson.write(views(new Quotes()).build(plain.withLinked(Map.of(), Set.of(), Set.of()).withValues(null)))).isEqualTo(before);
        assertThat(plain.linked()).isNull();
        assertThat(plain.withLinked(null, null, null).withChrome("embed").withChrome(null).linked()).isNotNull();   // every with keeps it
    }

    // ---- seam 1: the host's ScreenWire --------------------------------------------------------------------------------------------

    private static final String WIRED = """
            rachana: 1.2
            sutra: wired
            version: 1
            match: { kind: record }
            panels:
              - id: trade
                kind: table
                source: { kind: trade, id: "$.trade" }
                rows: $src.rows
                columns:
                  - { label: Px, bind: "@.px" }
              - id: legs
                kind: table
                source: { table: trading.legs }
                rows: $src
                columns:
                  - { label: Leg, bind: "@.leg" }
            """;

    private static Sutra wired() {
        return com.ash.drishtiplatform.rachana.TestGrammar.parser().parse(WIRED, "wired.sutra.yaml", "test");   // a kind's source: the host's profile
    }

    @Test
    void theHostsWireAugmentsSourcedEntitiesAndReadsItsTables() {
        Quotes tables = new Quotes();
        Binder binder = R.binder(BindHooks.core(), PivotEngine.NONE);
        AtomicInteger augmented = new AtomicInteger();
        ScreenWire wire = new ScreenWire(tables, binder, R.compiler(), Duration.ofSeconds(2), (d, at) -> {
            augmented.incrementAndGet();
            return new Entity(d.ref(), Node.of(Map.of("rows", List.of(Map.of("px", "augmented-" + d.ref().id())))));
        });
        List<String> read = new ArrayList<>();
        wire.tables((who, table, date) -> {
            read.add(table + "@" + date);
            return List.of(Node.of(Map.of("leg", "L1")));
        });
        ViewBuilder vb = new ViewBuilder(R.compiler(), R.formats(), binder, tables, DAYS, Duration.ofSeconds(2), wire);
        assertThat(vb.wire()).isSameAs(wire);
        String json = ViewJson.write(vb.build(ViewBuilder.Request.of(record(), wired()).withAsOf(AsOf.of(TODAY))));
        assertThat(json).contains("augmented-T1").contains("L1").doesNotContain("stored-T1");
        assertThat(augmented.get()).isEqualTo(1);
        assertThat(read).isNotEmpty();
        assertThat(read.get(0)).startsWith("trading.legs@");
    }

    @Test
    void aNullWireIsCoresOwnAndTheViewIsUnchanged() {
        Binder binder = R.binder(BindHooks.core(), PivotEngine.NONE);
        ViewBuilder own = new ViewBuilder(R.compiler(), R.formats(), binder, new Quotes(), DAYS, Duration.ofSeconds(2), null);
        ViewBuilder.Request rq = ViewBuilder.Request.of(record(), wired()).withAsOf(AsOf.of(TODAY));
        assertThat(own.wire()).isNotNull();
        assertThat(ViewJson.write(own.build(rq))).isEqualTo(ViewJson.write(views(new Quotes()).build(rq))).contains("stored-T1");
    }

    // ---- seam 3: the bind runner ---------------------------------------------------------------------------------------------------

    private static String wide(int n, boolean lazy) {
        StringBuilder b = new StringBuilder("""
                rachana: 1.3
                sutra: wide
                version: 1
                let:
                  big: "$.n * 2"
                panels:
                """);
        for (int i = 0; i < n; i++) {
            b.append("  - id: p").append(i).append("\n    kind: table\n    rows: $.rows\n    columns:\n")
                    .append("      - { label: Id, bind: \"@.id\" }\n      - { label: Big, bind: \"big\" }\n      - { label: Amt, bind: \"@.amt\" }\n");
            if (lazy && i % 5 == 4) {
                b.append("    load: visible\n");
            }
        }
        return b.toString();
    }

    @Test
    void aParallelRunnerGivesTheSerialViewByteForByteOnManyThreads() {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Set<String> threads = ConcurrentHashMap.newKeySet();
            BindRunner counting = binds -> BindRunner.on(pool).run(binds.stream().<java.util.function.Supplier<ViewModel.PanelView>>map(b -> () -> {
                threads.add(Thread.currentThread().getName());
                return b.get();
            }).toList());
            for (boolean lazy : new boolean[] {false, true}) {
                ViewBuilder.Request rq = ViewBuilder.Request.of(wideDoc(), sutra(wide(24, lazy))).withAsOf(AsOf.of(TODAY));
                ViewModel serial = views(new Quotes()).build(rq);
                ViewBuilder parallel = views(new Quotes()).withBinds(counting);
                for (int i = 0; i < 5; i++) {
                    assertThat(ViewJson.write(parallel.build(rq))).isEqualTo(ViewJson.write(serial));
                }
                assertThat(serial.contract()).isEqualTo(lazy ? "1.4" : "1.3");   // the mask's reason noted on the pool's threads too
                assertThat(serial.panels()).hasSize(24);
                assertThat(ViewJson.write(serial)).contains("\"text\":\"42\"");    // the Sutra's let, read on the pool's threads too
            }
            assertThat(threads).allMatch(t -> t.startsWith("pool-"));
            assertThat(threads.size()).isGreaterThan(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private static Entity wideDoc() {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", "A");
        a.put("amt", Node.masked("entitlement"));             // a mask with its reason: the stamp becomes 1.3
        return new Entity(EntityRef.of("record", "w"), Node.of(Map.of("rows", List.of(a, Map.of("id", "B", "amt", 5)), "n", 21)));
    }

    @Test
    void aRunnerOfNullIsSerialAndABindsExceptionIsRethrownUnwrapped() {
        assertThat(BindRunner.on(null)).isSameAs(BindRunner.SERIAL);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            IllegalStateException boom = new IllegalStateException("boom");
            assertThatThrownBy(() -> BindRunner.on(pool).run(List.of(() -> null, () -> {
                throw boom;
            }))).isSameAs(boom);
            assertThatThrownBy(() -> views(new Quotes()).withBinds(binds -> List.of()).build(ViewBuilder.Request.of(record(), sutra(LINKED))
                    .withAsOf(AsOf.of(TODAY)))).isInstanceOf(IllegalStateException.class).hasMessageContaining("bind runner");
        } finally {
            pool.shutdownNow();
        }
    }
}
