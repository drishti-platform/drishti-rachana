/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.table;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Table steps (language level 1.8, SPEC 2.16.6) lowered to the plan of the frame contract: the exact canonical text of each step, and every problem of one Sutra. */
class TableStepsTest {

    private static final Rachana R = Rachana.core().language("1.8");

    private static String sutra(String data) {
        return "rachana: 1.8\nsutra: steps\nversion: 1\ndata:\n" + data + "panels:\n  - { id: n, kind: metric, label: N, value: \"count($.risky)\" }\n";
    }

    private static Map<String, Object> plan(String data, Map<String, TableSchema> schemas) {
        Sutra s = R.parser().parse(sutra(data), "steps.sutra.yaml", null);
        return DataPlan.plan(s, schemas, R.compiler(), EvalContext.of(Node.of(Map.of()), null).withControls(Map.of("cutoff", 5L)), "1.8");
    }

    @SuppressWarnings("unchecked")
    private static String frame(Map<String, Object> plan) {
        Map<String, Object> t = (Map<String, Object>) ((List<Object>) plan.get("tables")).stream().filter(x -> "risky".equals(((Map<String, Object>) x).get("entry"))).findFirst().orElseThrow();
        Map<String, Object> q = (Map<String, Object>) t.get("query");
        return Json.write(q.get("frame"));
    }

    @SuppressWarnings("unchecked")
    private static TableSchema schema(String name, String... columns) {
        StringBuilder cols = new StringBuilder();
        for (String c : columns) {
            cols.append(cols.length() == 0 ? "" : ",").append("{\"name\":\"").append(c).append("\",\"type\":\"string\"}");
        }
        return TableSchema.of((Map<String, Object>) Json.read("{\"name\":\"" + name + "\",\"key\":[\"id\"],\"can\":[\"filter\",\"frame\"],\"columns\":[" + cols + "]}"));
    }

    private static String one(String entryWhere, String steps) {
        return "  risky: { table: trades" + (entryWhere == null ? "" : ", where: \"" + entryWhere + "\"") + ", steps: [" + FIRST + steps + "] }\n";
    }

    private static String root(String node, String... more) {
        return "{\"plan\":{\"root\":" + node + ",\"v\":1},\"sources\":" + (more.length == 0 ? "{\"risky\":\"trades\"}" : more[0]) + "}";
    }

    private static final String SCAN0 = "{\"attrs\":{\"source\":\"risky\"},\"exprs\":[],\"inputs\":[],\"op\":\"scan\"}";
    /** Every case starts with a limit step, because a where cannot be the first step. */
    private static final String FIRST = "{ limit: 100 }, ";
    private static final String SCAN = "{\"attrs\":{\"n\":100},\"exprs\":[],\"inputs\":[" + SCAN0 + "],\"op\":\"limit\"}";

    private static String col(String n) {
        return "{\"args\":[],\"attrs\":{\"name\":\"" + n + "\"},\"op\":\"col\"}";
    }

    private static String lit(String type, String value) {
        return "{\"args\":[],\"attrs\":{\"type\":\"" + type + "\",\"value\":" + value + "},\"op\":\"lit\"}";
    }

    private static String node(String op, String inputs, String exprs, String attrs) {
        return "{\"attrs\":" + attrs + ",\"exprs\":[" + exprs + "],\"inputs\":[" + inputs + "],\"op\":\"" + op + "\"}";
    }

    @Test
    void theEntrysWhereIsTheFirstFilterAndAWhereStepFollows() {
        String got = frame(plan(one("@.desk != 'XVA'", "{ where: \"@.pnl > 0 and not (@.book == null)\" }"), null));
        String below = node("limit", node("filter", SCAN0, "{\"args\":[" + col("desk") + "," + lit("string", "\"XVA\"") + "],\"attrs\":{},\"op\":\"ne\"}", "{}"), "", "{\"n\":100}");
        String second = node("filter", below, "{\"args\":[{\"args\":[" + col("pnl") + "," + lit("int64", "0") + "],\"attrs\":{},\"op\":\"gt\"},"
                + "{\"args\":[{\"args\":[" + col("book") + "],\"attrs\":{},\"op\":\"is_null\"}],\"attrs\":{},\"op\":\"not\"}],\"attrs\":{},\"op\":\"and\"}", "{}");
        assertThat(got).isEqualTo(root(second));
    }

    @Test
    void addGivesExpressionsAndTheThreeWindowValues() {
        String got = frame(plan(one(null, "{ add: { ratio: \"@.pnl * 2 / @.notional\" } }, { add: { m: { moving: avg, field: pnl, window: 20 }, c: { running: sum, field: pnl }, p: { lag: 1, field: pnl } } }"), null));
        String ratio = "{\"args\":[{\"args\":[" + col("pnl") + "," + lit("int64", "2") + "],\"attrs\":{},\"op\":\"mul\"}," + col("notional") + "],\"attrs\":{},\"op\":\"div\"}";
        String a1 = node("with_columns", SCAN, "{\"args\":[" + ratio + "],\"attrs\":{\"name\":\"ratio\"},\"op\":\"alias\"}", "{}");
        String a2 = node("with_columns", a1, "{\"args\":[{\"args\":[" + col("pnl") + "],\"attrs\":{\"window\":20},\"op\":\"rolling_mean\"}],\"attrs\":{\"name\":\"m\"},\"op\":\"alias\"},"
                + "{\"args\":[{\"args\":[" + col("pnl") + "],\"attrs\":{},\"op\":\"cum_sum\"}],\"attrs\":{\"name\":\"c\"},\"op\":\"alias\"},"
                + "{\"args\":[{\"args\":[" + col("pnl") + "],\"attrs\":{\"n\":1},\"op\":\"shift\"}],\"attrs\":{\"name\":\"p\"},\"op\":\"alias\"}", "{}");
        assertThat(got).isEqualTo(root(a2));
    }

    @Test
    void groupMapsTheProtocolsAggregateWordsAndAPercentileIsR7() {
        String got = frame(plan(one(null, "{ group: { by: [desk], values: [ { name: s, agg: sum, field: pnl }, { name: a, agg: avg, field: pnl }, { name: d, agg: distinct, field: book },"
                + " { name: n, agg: count }, { name: p99, agg: percentile, field: pnl, p: 0.99 } ] } }"), null));
        assertThat(got).contains("\"op\":\"sum\"", "\"op\":\"mean\"", "\"op\":\"n_unique\"", "\"op\":\"len\"", "\"op\":\"quantile\"", "\"p\":0.99", "\"rule\":\"R7\"", "\"keys\":[\"desk\"]");
        assertThat(got).doesNotContain("\"avg\"", "\"distinct\"");
    }

    @Test
    void joinLatestAppendAndTheTablesTheyReadAreSources() {
        String got = frame(plan(one(null, "{ join: { table: books, on: [book], how: left } }, { latest: { table: quotes, on: ts, by: [book], tolerance: 5 } }, { append: [trades2] }"), null));
        assertThat(got).contains("\"op\":\"join\"", "\"how\":\"left\"", "\"op\":\"join_asof\"", "\"tolerance\":5", "\"op\":\"concat\"");
        assertThat(got).endsWith("\"sources\":{\"books\":\"books\",\"quotes\":\"quotes\",\"risky\":\"trades\",\"trades2\":\"trades2\"}}".replace("\"sources\":{\"books\":\"books\",\"quotes\":\"quotes\",\"risky\":\"trades\",\"trades2\":\"trades2\"}",
                "\"sources\":{\"risky\":\"trades\",\"books\":\"books\",\"quotes\":\"quotes\",\"trades2\":\"trades2\"}"));
    }

    @Test
    void sortLimitColumnsPivotAndUnpivot() {
        String got = frame(plan(one(null, "{ sort: [ \"pnl desc\", desk ] }, { limit: 20 }, { columns: [desk, pnl] }, { pivot: { rows: [desk], columns: book, values: pnl, agg: avg } },"
                + " { unpivot: { keep: [desk], columns: [a, b], name: k, value: v } }"), null));
        assertThat(got).contains("\"by\":[\"pnl\",\"desk\"]", "\"descending\":[\"pnl\"]", "\"nulls_last\":true", "\"n\":20", "\"op\":\"select\"", "\"agg\":\"mean\"",
                "\"index\":[\"desk\"]", "\"variable\":\"k\"");
    }

    @Test
    void aControlReadInAWhereIsALiteralOfItsValue() {
        String got = frame(plan(one(null, "{ where: \"@.pnl > ctl.cutoff\" }"), null));
        assertThat(got).contains(lit("int64", "5"));
    }

    @Test
    void anEntryWithStepsHasOnlyFrameAndLimitInItsQueryAndAPanelWhereStaysLocal() {
        Sutra s = R.parser().parse("rachana: 1.8\nsutra: steps\nversion: 1\ndata:\n  risky: { table: trades, limit: 20, steps: [ { limit: 5 }, { where: \"@.pnl > 0\" } ] }\n"
                + "panels:\n  - { id: g, kind: grid, rows: $.risky, where: \"@.desk == 'A'\", columns: [ { label: Desk, bind: \"@.desk\" } ] }\n", "p.sutra.yaml", null);
        Map<String, Object> plan = DataPlan.plan(s, null, R.compiler(), EvalContext.of(Node.of(Map.of()), null), "1.8");
        @SuppressWarnings("unchecked")
        Map<String, Object> t = (Map<String, Object>) ((List<Object>) plan.get("tables")).get(0);
        @SuppressWarnings("unchecked")
        Map<String, Object> q = (Map<String, Object>) t.get("query");
        assertThat(q.keySet()).containsExactly("frame", "limit");
        assertThat(q.get("limit")).isEqualTo(20);
        assertThat(String.valueOf(t.get("local"))).contains("the entry's answer is made by steps");
    }

    @Test
    void aSutraWithoutStepsGivesTheSamePlanAsBefore() {
        Sutra s = R.parser().parse("rachana: 1.8\nsutra: plain\nversion: 1\ndata:\n  sales: { table: sales, where: \"@.units > 3\", limit: 50 }\npanels:\n  - { id: n, kind: metric, label: N, value: \"count($.sales)\" }\n", "p.sutra.yaml", null);
        Map<String, Object> plan = DataPlan.plan(s, null, R.compiler(), EvalContext.of(Node.of(Map.of()), null), "1.8");
        assertThat(Json.write(plan)).isEqualTo("{\"tables\":[{\"entry\":\"sales\",\"name\":\"sales\",\"readers\":[\"n\"],\"live\":false,\"query\":{\"filter\":{\"op\":\">\",\"args\":[{\"col\":\"units\"},{\"lit\":3}]},\"limit\":50},\"local\":[]}],\"problems\":[]}");
    }

    @Test
    void theSchemaChecksColumnsAfterEachStepAndTablesTheHostLacks() {
        Map<String, TableSchema> schemas = Map.of("trades", schema("trades", "id", "desk", "pnl"), "books", schema("books", "book", "limit"));
        Map<String, Object> p = plan(one(null, "{ columns: [desk, pnl] }, { where: \"@.id == 'x'\" }, { sort: [ zzz ] }, { join: { table: nope, on: [desk] } }"), schemas);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> problems = (List<Map<String, Object>>) p.get("problems");
        assertThat(problems.stream().map(x -> x.get("code") + "@" + x.get("step")).toList()).containsExactly("RCH-2071@3", "RCH-2071@4", "RCH-2070@5");
        assertThat(problems.get(0).get("message").toString()).contains("no column 'id'").contains("desk, pnl");
    }

    @Test
    void outsideTheSubsetIsRch2074AndEveryProblemIsReported() {
        Map<String, Object> p = plan(one(null, "{ where: \"sum($.x, 'a') > 1\" }, { add: { a: \"@.a ** 2\" } }, { where: \"@.b ?? 1\" }, { add: { t: \"`x${@.a}`\" } }"), null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> problems = (List<Map<String, Object>>) p.get("problems");
        assertThat(problems).isNotEmpty();
        assertThat(problems.stream().map(x -> String.valueOf(x.get("code"))).distinct().toList()).isSubsetOf("RCH-2074", "RCH-2029");
        assertThat(problems.stream().filter(x -> "RCH-2074".equals(x.get("code"))).count()).isGreaterThanOrEqualTo(2);
        assertThat(problems.get(0).get("message").toString()).startsWith("outside the table-steps subset:");
        assertThat(problems.stream().filter(x -> !"RCH-2029".equals(x.get("code"))).map(x -> x.get("message").toString()).anyMatch(m -> m.contains("abs, sqrt, ln and exp"))).isTrue();
    }

    @Test
    void aSutraBelow18IsRefusedAtTheKey() {
        try {
            Rachana.core().language("1.7").parser().parse("rachana: 1.7\nsutra: s\nversion: 1\ndata:\n  r: { table: t, steps: [ { limit: 3 } ] }\npanels:\n  - { id: n, kind: metric, label: N, value: \"1\" }\n", "s.sutra.yaml", null);
            throw new AssertionError("expected RCH-2008");
        } catch (SutraException e) {
            assertThat(e.problems()).extracting(x -> x.code()).contains("RCH-2008");
        }
    }
}
