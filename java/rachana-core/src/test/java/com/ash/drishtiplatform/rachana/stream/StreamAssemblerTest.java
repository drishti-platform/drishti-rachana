/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Framed streaming (spec/1/STREAMING.md): good streams, a bad frame, the limits, time, the end. */
class StreamAssemblerTest {

    private static final Rachana RACHANA = Rachana.core().language(Grammar.DEFAULT_LEVEL);
    private static final String HEAD = "rachana: \"1.5\"\nsutra: orders-screen\nversion: 1\ndata:\n  orders: { rows: [ { id: A-1, qty: 5 }, { id: A-2, qty: 7 } ] }\n";
    private static final String ORDERS = "id: orders\nkind: grid\nrows: $.orders\nrow-model: client\ncolumns: [ { label: Order, bind: \"@.id\" } ]\n";
    private static final String TOTAL = "id: total\nkind: metric\ntitle: Orders\nvalue: \"count($.orders)\"\n";

    private static StreamAssembler core() {
        return core(StreamLimits.DEFAULTS);
    }

    private static StreamAssembler core(StreamLimits limits) {
        return new StreamAssembler(StreamCompilers.of(RACHANA, LocalDate.of(2026, 1, 15), null), limits);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> yaml(String text) {
        Object o = new com.ash.drishtiplatform.rachana.parse.PositionalYamlReader().read(text).plain();
        return (Map<String, Object>) o;
    }

    private static List<String> opNames(StreamStep s) {
        return s.ops().stream().map(o -> String.valueOf(o.get("op"))).toList();
    }

    private static List<String> codes(StreamStep s) {
        return s.problems().stream().map(p -> String.valueOf(p.get("code"))).toList();
    }

    @Test
    void toolCallsDrawThePlanAndEachPanelThenEndEqualToTheWhole() {
        StreamAssembler a = core();
        StreamStep b = a.begin(yaml(HEAD), List.of(Map.of("id", "orders", "title", "Orders", "kind", "grid"), Map.of("id", "total", "kind", "metric")), 0);
        assertThat(b.accepted()).isTrue();
        assertThat(opNames(b)).containsExactly("paint", "skeleton");
        assertThat(b.ops().get(0).get("viewModel")).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP).containsEntry("panels", List.of());
        List<?> places = (List<?>) b.ops().get(1).get("panels");
        assertThat(((Map<?, ?>) places.get(0)).get("height")).isEqualTo(420);
        assertThat(((Map<?, ?>) places.get(1)).get("height")).isEqualTo(110);

        StreamStep p1 = a.panel(yaml(ORDERS), 100);
        assertThat(opNames(p1)).containsExactly("panel-add");
        assertThat(p1.ops().get(0)).containsKey("datasets");
        StreamStep p2 = a.panel(yaml(TOTAL), 200);
        assertThat(opNames(p2)).containsExactly("panel-add");
        assertThat(p2.ops().get(0)).doesNotContainKey("datasets");

        StreamStep e = a.end(300);
        assertThat(opNames(e)).containsExactly("done");
        assertThat(e.state()).isEqualTo("done");
        assertThat(e.matched()).isTrue();
        assertThat(StreamAssembler.sameView(a.streamedView(), e.viewModel())).isTrue();
        assertThat(e.assembled()).contains("panels:").contains("\"row-model\":\"client\"");
        assertThat(a.state()).isEqualTo("done");
    }

    @Test
    void theTwoCarriersGiveTheSameOps() {
        StreamAssembler tools = core();
        List<Map<String, Object>> ops = new ArrayList<>();
        ops.addAll(tools.begin(yaml(HEAD), null, 0).ops());
        ops.addAll(tools.panel(yaml(ORDERS), 1).ops());
        ops.addAll(tools.panel(yaml(TOTAL), 2).ops());
        ops.addAll(tools.end(3).ops());

        StreamAssembler docs = core();
        StreamStep s = docs.feed(HEAD + "---\n" + ORDERS + "---\n" + TOTAL, 0);
        StreamStep f = docs.finish(3);
        List<Map<String, Object>> got = new ArrayList<>(s.ops());
        got.addAll(f.ops());
        assertThat(Json.write(got)).isEqualTo(Json.write(ops));
        assertThat(f.assembled()).isEqualTo(docs.assembled());
    }

    @Test
    void aDocumentIsReadOnlyWhenTheNextMarkerArrives() {
        StreamAssembler a = core();
        StreamStep s = a.feed(HEAD + "---\nid: a\nkind: kv\ncolumns: [ { label: A, bind: \"$.A\" } ]\n---\nid: b\nkind: kv\ncolumns: [ { lab", 0);
        assertThat(opNames(s)).containsExactly("paint", "panel-add");           // the head and a; b is not finished
        StreamStep t = a.feed("el: B, bind: \"$.B\" } ]\n", 1);
        assertThat(t.ops()).isEmpty();
        StreamStep f = a.finish(2);
        assertThat(opNames(f)).containsExactly("panel-add", "done");
    }

    @Test
    void theDotsEndTheStream() {
        StreamAssembler a = core();
        StreamStep s = a.feed(HEAD + "---\n" + ORDERS + "...\n", 0);
        assertThat(opNames(s)).containsExactly("paint", "panel-add", "done");
        assertThat(a.state()).isEqualTo("done");
    }

    @Test
    void aBadFrameIsRefusedWithItsProblemsAndMendedBySendingItAgain() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        StreamStep bad = a.panel(yaml("id: orders\nkind: gridd\nrows: $.orders\n"), 1);
        assertThat(bad.accepted()).isFalse();
        assertThat(bad.ops()).isEmpty();
        assertThat(codes(bad)).containsExactly("RCH-2021");
        assertThat(bad.problems().get(0)).containsEntry("place", "orders");
        StreamStep ok = a.panel(yaml(ORDERS), 2);
        assertThat(ok.accepted()).isTrue();
        assertThat(opNames(ok)).containsExactly("panel-add");
        assertThat(a.end(3).matched()).isTrue();
    }

    @Test
    void aPanelRefusedThreeTimesIsGivenUpWithAnErrorInItsPlace() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), List.of(Map.of("id", "orders")), 0);
        a.panel(yaml("id: orders\nkind: gridd\n"), 1);
        a.panel(yaml("id: orders\nkind: gridd\n"), 2);
        StreamStep last = a.panel(yaml("id: orders\nkind: gridd\n"), 3);
        assertThat(opNames(last)).containsExactly("error");
        assertThat(last.ops().get(0)).containsEntry("place", "orders");
        assertThat(codes(last)).contains(StreamAssembler.LIMIT);
        StreamStep again = a.panel(yaml(ORDERS), 4);
        assertThat(again.accepted()).isFalse();
        assertThat(codes(again)).containsExactly(StreamAssembler.LIMIT);
    }

    @Test
    void theHeadIsRefusedByTheCheckAndTheStreamEnds() {
        StreamAssembler a = core();
        StreamStep b = a.begin(yaml("rachana: \"1.5\"\nsutra: bad-head\nversion: 1\ndata:\n  orders: { rows: 5 }\n"), null, 0);
        assertThat(b.accepted()).isFalse();
        assertThat(b.state()).isEqualTo("failed");
        assertThat(codes(b).get(0)).isEqualTo(StreamAssembler.HEAD_REFUSED);
        assertThat(opNames(b)).containsExactly("error", "done");
        assertThat(codes(a.panel(yaml(ORDERS), 1))).containsExactly(StreamAssembler.OUT_OF_ORDER);
    }

    @Test
    void aHeadWithPanelsIsNotAHead() {
        Map<String, Object> head = yaml(HEAD);
        head.put("panels", List.of(yaml(ORDERS)));
        StreamStep b = core().begin(head, null, 0);
        assertThat(codes(b)).containsExactly(StreamAssembler.NOT_A_FRAME);
        assertThat(b.state()).isEqualTo("failed");
    }

    @Test
    void framesOutOfOrderAreRefusedAndTheStateIsKept() {
        StreamAssembler a = core();
        assertThat(codes(a.panel(yaml(ORDERS), 0))).containsExactly(StreamAssembler.OUT_OF_ORDER);
        assertThat(codes(a.end(0))).containsExactly(StreamAssembler.OUT_OF_ORDER);
        assertThat(a.state()).isEqualTo("new");
        a.begin(yaml(HEAD), null, 0);
        assertThat(codes(a.begin(yaml(HEAD), null, 1))).containsExactly(StreamAssembler.OUT_OF_ORDER);
        a.panel(yaml(ORDERS), 2);
        assertThat(codes(a.plan(List.of(Map.of("id", "x")), 3))).containsExactly(StreamAssembler.OUT_OF_ORDER);   // a plan is right after the head
        a.end(4);
        assertThat(codes(a.panel(yaml(TOTAL), 5))).containsExactly(StreamAssembler.OUT_OF_ORDER);
        assertThat(codes(a.end(6))).containsExactly(StreamAssembler.OUT_OF_ORDER);
    }

    @Test
    void aFrameOfNoShapeIsRefusedAndTheStreamGoesOn() {
        StreamAssembler a = core();
        StreamStep s = a.feed(HEAD + "---\nhello: world\n---\n" + ORDERS, 0);
        assertThat(codes(s)).containsExactly(StreamAssembler.NOT_A_FRAME);
        assertThat(opNames(s)).containsExactly("paint");                       // the panel after it is read when the stream ends
        assertThat(opNames(a.finish(1))).containsExactly("panel-add", "done");
    }

    @Test
    void notYamlThatReadsIsRefused() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        StreamStep s = a.feed("id: [unclosed\n---\n", 1);
        assertThat(codes(s)).containsExactly(StreamAssembler.NOT_A_FRAME);
    }

    @Test
    void morePanelsThanTheLimitEndTheStream() {
        StreamAssembler a = core(new StreamLimits(2, 32_768, 16_384, 65_536, 30_000, 300_000, 3));
        a.begin(yaml(HEAD), null, 0);
        a.panel(yaml("id: a\nkind: kv\ncolumns: [ { label: A, bind: \"$.A\" } ]\n"), 1);
        a.panel(yaml("id: b\nkind: kv\ncolumns: [ { label: B, bind: \"$.B\" } ]\n"), 2);
        StreamStep c = a.panel(yaml("id: c\nkind: kv\ncolumns: [ { label: C, bind: \"$.C\" } ]\n"), 3);
        assertThat(codes(c)).containsExactly(StreamAssembler.LIMIT);
        assertThat(opNames(c)).containsExactly("error", "done");
        assertThat(a.state()).isEqualTo("failed");
        assertThat(a.streamedView().get("panels")).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST).hasSize(2);   // what was drawn stays
    }

    @Test
    void aTooLargePanelIsRefusedButTheStreamGoesOn() {
        StreamAssembler a = core(new StreamLimits(60, 32_768, 40, 65_536, 30_000, 300_000, 3));
        a.begin(yaml(HEAD), null, 0);
        StreamStep s = a.panel(yaml(ORDERS), 1);
        assertThat(s.accepted()).isFalse();
        assertThat(codes(s)).containsExactly(StreamAssembler.LIMIT);
        assertThat(a.state()).isEqualTo("open");
    }

    @Test
    void theWholeSutraOverItsSizeEndsTheStream() {
        StreamAssembler a = core(new StreamLimits(60, 32_768, 16_384, 150, 30_000, 300_000, 3));
        a.begin(yaml(HEAD), null, 0);
        StreamStep s = a.panel(yaml(ORDERS), 1);
        assertThat(codes(s)).containsExactly(StreamAssembler.LIMIT);
        assertThat(a.state()).isEqualTo("failed");
    }

    @Test
    void aHostMayLowerTheLimitsNeverPassThePainters() {
        assertThatThrownBy(() -> new StreamLimits(201, 1, 1, 1, 1, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        StreamLimits low = StreamLimits.DEFAULTS.lowered(new StreamLimits(10, 100, 100, 1000, 1000, 1000, 1));
        assertThat(low.maxPanels()).isEqualTo(10);
        assertThat(StreamLimits.DEFAULTS.lowered(new StreamLimits(200, 99_999, 99_999, 999_999, 999_999, 999_999, 9)).maxPanels()).isEqualTo(60);
    }

    @Test
    void quietForTooLongEndsTheStreamAtTheNextCallOrTick() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), List.of(Map.of("id", "orders")), 0);
        assertThat(a.tick(29_000).accepted()).isTrue();
        StreamStep t = a.tick(31_000);
        assertThat(codes(t)).containsExactly(StreamAssembler.TIMEOUT);
        assertThat(opNames(t)).containsExactly("error", "done");
        assertThat(a.state()).isEqualTo("failed");
        assertThat(a.tick(40_000).ops()).isEmpty();                 // an ended stream is not ended again

        StreamAssembler b = core();
        b.begin(yaml(HEAD), null, 0);
        assertThat(codes(b.panel(yaml(ORDERS), 31_000))).containsExactly(StreamAssembler.TIMEOUT);
    }

    @Test
    void theWholeStreamIsLimitedToo() {
        StreamAssembler a = core(new StreamLimits(60, 32_768, 16_384, 65_536, 800, 1000, 3));
        a.begin(yaml(HEAD), null, 0);
        a.panel(yaml("id: a\nkind: kv\ncolumns: [ { label: A, bind: \"$.A\" } ]\n"), 400);
        a.panel(yaml("id: b\nkind: kv\ncolumns: [ { label: B, bind: \"$.B\" } ]\n"), 900);
        assertThat(codes(a.panel(yaml("id: c\nkind: kv\ncolumns: [ { label: C, bind: \"$.C\" } ]\n"), 1100))).containsExactly(StreamAssembler.TIMEOUT);
    }

    @Test
    void aPanelThatNamesALaterPanelIsHeldUntilItArrives() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        StreamStep held = a.panel(yaml("id: chosen\nkind: markdown\ntext: \"Order ${@list.pick.id}\"\nwaits: list\n"), 1);
        assertThat(held.accepted()).isTrue();
        assertThat(held.ops()).isEmpty();
        assertThat(held.held()).containsExactly("chosen");
        StreamStep list = a.panel(yaml("id: list\nkind: table\nrows: $.orders\ncolumns: [ { label: Order, bind: \"@.id\" } ]\n"
                + "emits: [ { name: pick, \"on\": row-click, payload: { id: \"@.id\" } } ]\n"), 2);
        assertThat(opNames(list)).containsExactly("panel-add", "panel-add");
        assertThat(list.held()).isEmpty();
        StreamStep e = a.end(3);
        assertThat(e.matched()).isTrue();
        assertThat(StreamAssembler.sameView(a.streamedView(), e.viewModel())).isTrue();
    }

    @Test
    void aHeldPanelWhoseTargetNeverComesIsSaidAtTheEnd() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        a.panel(yaml("id: chosen\nkind: markdown\ntext: \"Order ${@list.pick.id}\"\nwaits: list\n"), 1);
        StreamStep e = a.end(2);
        assertThat(codes(e)).containsExactly(StreamAssembler.HELD);
        assertThat(e.ops().get(0)).containsEntry("op", "error").containsEntry("place", "chosen");
        assertThat(e.state()).isEqualTo("done");
    }

    /** A compiler that makes the first panel's view depend on how many panels there are: what a layout does. */
    private static StreamAssembler.Compiler counting() {
        return text -> {
            List<Object> panels = new ArrayList<>();
            int n = (int) text.lines().filter(l -> l.startsWith("  - ")).count();
            for (String l : text.lines().filter(l -> l.startsWith("  - ")).toList()) {
                @SuppressWarnings("unchecked") Map<String, Object> p = (Map<String, Object>) Json.read(l.substring(4));
                Map<String, Object> view = new LinkedHashMap<>();
                view.put("id", p.get("id"));
                view.put("kind", p.get("kind"));
                view.put("of", (long) n);
                panels.add(view);
            }
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("title", "t");
            view.put("panels", panels);
            view.put("contract", "1.0");
            return new StreamAssembler.Compiled(List.of(), view);
        };
    }

    @Test
    void theEndSendsAgainWhatTheWholeCompileSaysDifferently() {
        StreamAssembler a = new StreamAssembler(counting());
        a.begin(Map.of("rachana", "1.5", "sutra", "counting"), null, 0);
        a.panel(Map.of("id", "a", "kind", "kv"), 1);
        a.panel(Map.of("id", "b", "kind", "kv"), 2);
        assertThat(StreamAssembler.sameView(a.streamedView(), Map.of())).isFalse();
        StreamStep e = a.end(3);
        assertThat(e.matched()).isFalse();
        assertThat(e.replaced()).containsExactly("a");
        assertThat(opNames(e)).containsExactly("panel-replace", "done");
        assertThat(e.problems()).hasSize(1);
        assertThat(e.problems().get(0)).containsEntry("code", StreamAssembler.END_MISMATCH).containsEntry("severity", "warning");
        assertThat(StreamAssembler.sameView(a.streamedView(), e.viewModel())).isTrue();             // the law: the streamed view is the whole's
    }

    @Test
    void theAssembledSutraCompilesWholeToTheStreamedView() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        a.panel(yaml(ORDERS), 1);
        a.panel(yaml(TOTAL), 2);
        StreamStep e = a.end(3);
        StreamAssembler.Compiled whole = StreamCompilers.of(RACHANA, LocalDate.of(2026, 1, 15), null).compile(e.assembled());
        assertThat(whole.ok()).isTrue();
        assertThat(StreamAssembler.sameView(a.streamedView(), whole.view())).isTrue();
    }

    @Test
    void aPlanIsOneFrameOfPlacesWithNoSizes() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        StreamStep bad = a.plan(List.of(Map.of("id", "a", "height", 300)), 1);
        assertThat(bad.accepted()).isFalse();
        assertThat(codes(bad)).containsExactly(StreamAssembler.NOT_A_FRAME);
        StreamStep dup = a.plan(List.of(Map.of("id", "a"), Map.of("id", "a")), 2);
        assertThat(dup.accepted()).isFalse();
        StreamStep ok = a.plan(List.of(Map.of("id", "a", "title", "x".repeat(300), "kind", "chart")), 3);
        assertThat(opNames(ok)).containsExactly("skeleton");
        Map<?, ?> place = (Map<?, ?>) ((List<?>) ok.ops().get(0).get("panels")).get(0);
        assertThat(((String) place.get("title")).length()).isEqualTo(StreamLimits.PAINTER_TITLE);
        assertThat(place.get("height")).isEqualTo(320);
        assertThat(codes(a.plan(List.of(Map.of("id", "b")), 4))).containsExactly(StreamAssembler.OUT_OF_ORDER);
    }

    @Test
    void theLanguageLevelStaysTextAsWritten() {
        StreamAssembler a = core();
        StreamStep s = a.feed("rachana: 1.5\nsutra: level-text\nversion: 1\n---\n", 0);
        assertThat(s.accepted()).isTrue();
        assertThat(a.assembled()).startsWith("rachana: \"1.5\"\n");
    }

    @Test
    void aCompilerThatThrowsIsARefusedFrameNotAStoppedHost() {
        StreamAssembler.Compiler c = StreamCompilers.of(RACHANA, text -> {
            throw new IllegalStateException("boom");
        }, s -> null);
        StreamStep b = new StreamAssembler(c).begin(yaml(HEAD), null, 0);
        assertThat(b.accepted()).isFalse();
        assertThat(b.problems().get(1).get("message").toString()).contains("boom");
    }

    // ---- the gate's fixes: the host's rules, the plan's answer, after the end, the equality, the painter's counts ------------------------

    /** A compiler that draws what a frame says: {@code brings} the panel ids a frame stands for (a use: of a fragment), {@code reads} its datasets. */
    @SuppressWarnings("unchecked")
    private static StreamAssembler drawn(StreamLimits limits) {
        return new StreamAssembler(text -> {
            Map<String, Object> doc = (Map<String, Object>) new com.ash.drishtiplatform.rachana.parse.PositionalYamlReader().read(text).plain();
            List<Object> panels = new ArrayList<>();
            Map<String, Object> datasets = new LinkedHashMap<>();
            for (Object o : (List<Object>) doc.getOrDefault("panels", List.of())) {
                Map<String, Object> f = (Map<String, Object>) o;
                List<?> ids = f.get("brings") instanceof List<?> b ? b : List.of(f.get("id"));
                for (Object id : ids) {
                    List<Object> parts = new ArrayList<>();
                    int reads = f.get("reads") instanceof Number n ? n.intValue() : 0;
                    for (int i = 0; i < reads; i++) {
                        parts.add(Map.of("dataset", "d" + id + i));
                        datasets.put("d" + id + i, Map.of("values", List.of()));
                    }
                    Map<String, Object> view = new LinkedHashMap<>();
                    view.put("id", id);
                    view.put("kind", "metric");
                    view.put("data", Map.of("parts", parts));
                    panels.add(view);
                }
            }
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("panels", panels);
            if (!datasets.isEmpty()) {
                v.put("datasets", datasets);
            }
            return new StreamAssembler.Compiled(List.of(), v);
        }, limits);
    }

    private static Map<String, Object> frame(String id, Object... more) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("id", id);
        f.put("kind", "metric");
        for (int i = 0; i + 1 < more.length; i += 2) {
            f.put(String.valueOf(more[i]), more[i + 1]);
        }
        return f;
    }

    @Test
    void aRefusedPlanIsNotAccepted() {
        StreamStep sized = core().begin(yaml(HEAD), List.of(Map.of("id", "orders", "height", 300)), 0);
        assertThat(sized.accepted()).isFalse();
        assertThat(sized.state()).isEqualTo("open");
        assertThat(codes(sized)).containsExactly(StreamAssembler.NOT_A_FRAME);
        StreamLimits two = new StreamLimits(2, 32_768, 16_384, 65_536, 30_000, 300_000, 3);
        StreamStep many = core(two).begin(yaml(HEAD), List.of(Map.of("id", "a"), Map.of("id", "b"), Map.of("id", "c")), 0);
        assertThat(many.accepted()).isFalse();
        assertThat(many.state()).isEqualTo("failed");
        assertThat(codes(many)).containsExactly(StreamAssembler.LIMIT);
    }

    @Test
    void textAfterTheEndIsSaidOnceAndTheStateNeverChanges() {
        StreamAssembler a = core();
        StreamStep s = a.feed(HEAD + "---\n" + TOTAL + "...\nid: late\n", 0);
        assertThat(s.state()).isEqualTo("done");
        assertThat(codes(s)).containsExactly(StreamAssembler.OUT_OF_ORDER);
        StreamStep again = a.feed("kind: metric\n".repeat(20_000), 1);          // more than twice the whole size: still done, not failed
        assertThat(again.accepted()).isFalse();
        assertThat(again.problems()).isEmpty();
        assertThat(again.state()).isEqualTo("done");
        assertThat(a.finish(2).state()).isEqualTo("done");
        assertThat(a.state()).isEqualTo("done");
        StreamAssembler b = core();
        b.feed(HEAD + "---\n" + TOTAL + "...\n", 0);
        assertThat(b.feed("\n# a comment\n", 1).problems()).isEmpty();          // blank lines and comments are not text
    }

    @Test
    void aHostsRulesRefuseAPanelBeforeItIsDrawnAndCountAsAnAttempt() {
        StreamAssembler a = core(new StreamLimits(60, 32_768, 16_384, 65_536, 30_000, 300_000, 2));
        a.begin(yaml(HEAD), null, 0);
        List<Map<String, Object>> rule = List.of(Map.of("code", "RGK-135", "severity", "error", "message", "a hand-written link"));
        StreamStep one = a.panel(yaml(TOTAL), rule, 1);
        assertThat(one.accepted()).isFalse();
        assertThat(one.ops()).isEmpty();
        assertThat(one.problems().get(0)).containsEntry("code", "RGK-135").containsEntry("place", "total");
        StreamStep warned = a.panel(yaml(ORDERS), List.of(Map.of("code", "RGK-999", "severity", "warning", "message", "a word")), 2);
        assertThat(warned.accepted()).isTrue();                                   // a warning refuses nothing
        StreamStep two = a.panel(yaml(TOTAL), rule, 3);
        assertThat(codes(two)).containsExactly("RGK-135", StreamAssembler.LIMIT);
        assertThat(opNames(two)).containsExactly("error");
        assertThat(codes(a.panel(yaml(TOTAL), 4))).containsExactly(StreamAssembler.LIMIT);
    }

    @Test
    void anEndTheHostsRulesRefuseEndsWithAnErrorThenDone() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        a.panel(yaml(TOTAL), 1);
        StreamStep e = a.end(List.of(Map.of("code", "RGK-110", "severity", "error", "message", "an address")), 2);
        assertThat(e.accepted()).isFalse();
        assertThat(e.state()).isEqualTo("failed");
        assertThat(opNames(e)).containsExactly("error", "done");
        assertThat(codes(e)).containsExactly(StreamAssembler.END_MISMATCH, "RGK-110");
        assertThat(e.matched()).isFalse();
    }

    @Test
    void matchedIsTheEqualityAndADatasetThePainterKeepsIsSaid() {
        StreamAssembler a = core();
        a.begin(yaml(HEAD), null, 0);
        StreamStep first = a.panel(yaml("id: orders\nkind: grid\nrows: $.orders\ncolumns: [ { label: Order, bind: \"@.id\" } ]\n"), 1);
        assertThat(first.ops().get(0)).containsKey("datasets");
        StreamStep second = a.panel(yaml("id: orders\nkind: grid\nrows: $.orders\ncolumns: [ { label: Order, bind: \"@.id\" }, { label: Qty, bind: \"@.qty\" } ]\n"), 2);
        assertThat(second.ops().get(0)).doesNotContainKey("datasets");           // the painter keeps the rows of a name it has
        StreamStep e = a.end(3);
        assertThat(e.matched()).isFalse();
        assertThat(e.matched()).isEqualTo(StreamAssembler.sameView(a.streamedView(), e.viewModel()));
        assertThat(e.problems().get(0).get("message").toString()).contains("datasets orders");
    }

    @Test
    void aFrameSentAgainMustBringTheSamePanels() {
        StreamAssembler a = drawn(StreamLimits.DEFAULTS);
        a.begin(Map.of("sutra", "x"), null, 0);
        assertThat(a.panel(frame("u", "brings", List.of("u-a", "u-b")), 1).accepted()).isTrue();
        StreamStep other = a.panel(frame("u", "brings", List.of("u-a", "u-c")), 2);
        assertThat(other.accepted()).isFalse();
        assertThat(codes(other)).containsExactly(StreamAssembler.NOT_A_FRAME);
        assertThat(a.panel(frame("u", "brings", List.of("u-a", "u-b"), "title", "again"), 3).accepted()).isTrue();
        StreamStep e = a.end(4);
        assertThat(e.matched()).isTrue();
    }

    @Test
    void thePanelLimitCountsThePanelsDrawnNotTheFrames() {
        StreamAssembler a = drawn(new StreamLimits(3, 32_768, 16_384, 65_536, 30_000, 300_000, 3));
        a.begin(Map.of("sutra", "x"), null, 0);
        assertThat(a.panel(frame("u", "brings", List.of("u-a", "u-b")), 1).accepted()).isTrue();
        StreamStep over = a.panel(frame("v", "brings", List.of("v-a", "v-b")), 2);
        assertThat(over.state()).isEqualTo("failed");
        assertThat(codes(over)).containsExactly(StreamAssembler.LIMIT);
    }

    @Test
    void aPanelThatReadsMoreDatasetsThanThePainterTakesIsRefused() {
        StreamAssembler a = drawn(StreamLimits.DEFAULTS);
        a.begin(Map.of("sutra", "x"), null, 0);
        StreamStep many = a.panel(frame("p", "reads", StreamLimits.PAINTER_DATASETS + 1), 1);
        assertThat(many.accepted()).isFalse();
        assertThat(many.ops()).isEmpty();
        assertThat(codes(many)).containsExactly(StreamAssembler.LIMIT);
        StreamStep fits = a.panel(frame("p", "reads", StreamLimits.PAINTER_DATASETS), 2);
        assertThat(fits.accepted()).isTrue();
        assertThat((Map<?, ?>) fits.ops().get(0).get("datasets")).hasSize(StreamLimits.PAINTER_DATASETS);
    }

    @Test
    void aFragmentUsedOnceIsNamedByItsUseWhenItHasNoAs() {
        StreamAssembler a = drawn(StreamLimits.DEFAULTS);
        a.begin(Map.of("sutra", "x"), null, 0);
        Map<String, Object> use = new LinkedHashMap<>(Map.of("use", "finance/limit-table@1", "brings", List.of("limits")));
        StreamStep s = a.panel(use, 1);
        assertThat(s.accepted()).isTrue();
        assertThat(opNames(s)).containsExactly("panel-add");
    }

    @Test
    void readFrameKeepsTheLevelAsWrittenAndRefusesWhatIsNotAMapping() {
        assertThat(StreamAssembler.readFrame("rachana: 1.10\nsutra: s\n")).containsEntry("rachana", "1.10");
        assertThat(StreamAssembler.readFrame("- a\n- b\n")).isNull();
    }
}
