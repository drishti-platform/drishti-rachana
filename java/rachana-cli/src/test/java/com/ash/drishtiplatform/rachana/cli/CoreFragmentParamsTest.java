/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraExpressions;
import com.ash.drishtiplatform.rachana.lib.LibraryResolver;
import com.ash.drishtiplatform.rachana.lib.LibrarySet;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.table.LiveScreen;
import com.ash.drishtiplatform.rachana.view.ViewJson;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The panel keys of the core fragments (library core 1.1.0): data-table and record-card take key, code, empty, when, span (and where) as
 * optional parameters, and a key the use leaves out is left out of the panel; record-card's head is optional; tabbed-views fills a slot
 * inside its tabs panel. These uses are not examples of the library (an example per fragment is the library's shape), so they are proved here.
 */
class CoreFragmentParamsTest {

    private static String view(String sutra) throws Exception {
        Path repo = Paths.get(System.getProperty("rachana.repo.root")).toAbsolutePath().normalize();
        Rachana rachana = Rachana.core().language(com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL).libraries(LibrarySet.of(LibraryResolver.folder(repo.resolve("libraries"))));
        Sutra parsed = rachana.parser().parse(sutra, "t.sutra.yaml", "library");
        assertEquals(List.of(), new SutraExpressions(rachana.compiler()).check(parsed));
        assertEquals(List.of(), parsed.advisories());
        return ViewJson.write(new LiveScreen(rachana, parsed, LocalDate.of(2026, 1, 15), null, Map.of()).view());
    }

    private static final String HEAD = """
            rachana: LEVEL
            sutra: params-test
            version: 1
            libraries: [core@1]
            title: { id: "'T'" }
            data:
              orders: { rows: [ { ORDER_ID: A1, AMT_USD: 120 }, { ORDER_ID: A2, AMT_USD: 0 }, { ORDER_ID: A3, AMT_USD: 80 } ] }
              company: { rows: [ { FOUNDED: 1999, STAFF: 4200 } ] }
              firm: { rows: [ { name: Acme, subtitle: Maker, status: ok, FOUNDED: 1999 } ] }
              legs: { rows: [ { LEG: 1, LABEL: Fixed }, { LEG: 2, LABEL: Floating } ] }
            panels:
            """.replace("rachana: LEVEL", "rachana: " + ViewModel.NEWEST);

    @Test
    void dataTableTakesTheKeysAndLeavesOutTheOnesNotGiven() throws Exception {
        String full = view(HEAD + """
                  - use: core/data-table@1
                    with:
                      rows: $.orders
                      columns: [ { label: Order, bind: "@.ORDER_ID" } ]
                      key: F2
                      code: ORD
                      empty: No open orders
                      span: 6
                      where: "lambda r: r.AMT_USD > 0"
                """);
        assertTrue(full.contains("\"key\":\"F2\"") && full.contains("\"code\":\"ORD\"") && full.contains("\"span\":6"), full);
        assertTrue(full.contains("A1") && full.contains("A3") && !full.contains("\"text\":\"A2\""), full);
        String bare = view(HEAD + """
                  - use: core/data-table@1
                    with: { rows: $.orders, columns: [ { label: Order, bind: "@.ORDER_ID" } ] }
                """);
        assertFalse(bare.contains("\"key\":") || bare.contains("\"code\":") || bare.contains("\"span\":"), bare);
        assertTrue(bare.contains("A2"), bare);
    }

    @Test
    void aFalseWhenLeavesTheTableOut() throws Exception {
        String v = view(HEAD + """
                  - use: core/data-table@1
                    with: { rows: $.orders, columns: [ { label: Order, bind: "@.ORDER_ID" } ], when: "1 > 2" }
                """);
        assertFalse(v.contains("A1"), v);
    }

    @Test
    void recordCardWithoutAHeadIsAPlainRecordView() throws Exception {
        String v = view(HEAD + """
                  - use: core/record-card@1
                    with:
                      record: "$.company[0]"
                      title: Company facts
                      facts: [ { label: Founded, bind: "@.FOUNDED" }, { label: Employees, bind: "@.STAFF", fmt: amount0 } ]
                      key: F3
                      code: CO
                      span: 4
                """);
        assertTrue(v.contains("Company facts") && v.contains("\"key\":\"F3\"") && v.contains("\"code\":\"CO\"") && v.contains("\"span\":4"), v);
        assertTrue(v.contains("1999") && v.contains("4,200"), v);
        assertFalse(v.contains("\"id\":\"state\""), v);                       // no status: no status panel
    }

    @Test
    void tabbedViewsHoldsTheSlotInsideItsTabs() throws Exception {
        String v = view(HEAD + """
                  - use: core/tabbed-views@1
                    with:
                      each: $.legs
                      tab-title: "lambda p: 'Leg ' + p.LEG + ' - ' + p.LABEL"
                      layout: columns
                      key: F4
                    slots:
                      body:
                        - { id: terms, kind: kv, columns: [ { label: Type, bind: "@.LABEL" } ] }
                """);
        assertTrue(v.contains("Leg 1 - Fixed") && v.contains("Leg 2 - Floating") && v.contains("Floating") && v.contains("\"key\":\"F4\""), v);
    }

    @Test
    void aUseKeepsItsOwnPanelIdWhenItGivesOne() throws Exception {
        String table = view(HEAD + """
                  - use: core/data-table@1
                    as: holidays
                    with: { id: holidays, rows: $.orders, columns: [ { label: Order, bind: "@.ORDER_ID" } ], key: F5 }
                """);
        assertTrue(table.contains("\"id\":\"holidays\"") && !table.contains("holidays-table"), table);
        String card = view(HEAD + """
                  - use: core/record-card@1
                    as: company
                    with:
                      id: company
                      record: "$.firm[0]"
                      facts: [ { label: Founded, bind: "@.FOUNDED" } ]
                """);
        assertTrue(card.contains("\"id\":\"company\"") && card.contains("company-state") && !card.contains("company-card"), card);
        String tabs = view(HEAD + """
                  - use: core/tabbed-views@1
                    as: legs
                    with: { id: legs, each: $.legs, tab-title: "lambda p: 'Leg ' + p.LEG" }
                    slots:
                      body:
                        - { id: terms, kind: kv, columns: [ { label: Type, bind: "@.LABEL" } ] }
                """);
        assertTrue(tabs.contains("\"id\":\"legs\"") && !tabs.contains("legs-views"), tabs);
        String scoped = view(HEAD + """
                  - use: core/data-table@1
                    as: plain
                    with: { rows: $.orders, columns: [ { label: Order, bind: "@.ORDER_ID" } ] }
                """);
        assertTrue(scoped.contains("\"id\":\"plain-table\""), scoped);
    }

    // ---- library core 1.2 (D-R1 to D-R4): more-label, children, expand, highlight, emits, form, phone, an optional facts list, tab-when

    private static final String TREE_HEAD = HEAD.replace("panels:\n", "  units: { rows: [ { ID: HQ, PARENT: \"\", NAME: Head office, CHILDREN: [ { ID: OPS, NAME: Operations, CHILDREN: [] },"
            + " { ID: FIN, NAME: Finance, CHILDREN: [] } ] } ] }\npanels:\n");

    @Test
    void dataTableTakesMoreLabelAndLeavesItOutWhenNotGiven() throws Exception {
        String given = view(HEAD + """
                  - use: core/data-table@1
                    with:
                      rows: $.orders
                      limit: 1
                      more-label: "the other ${size($.orders) - 1} orders are in the book"
                      columns: [ { label: Order, bind: "@.ORDER_ID" } ]
                """);
        assertTrue(given.contains("the other 2 orders are in the book"), given);
        String bare = view(HEAD + """
                  - use: core/data-table@1
                    with: { rows: $.orders, limit: 1, columns: [ { label: Order, bind: "@.ORDER_ID" } ] }
                """);
        assertTrue(bare.contains("2 more"), bare);
    }

    @Test
    void dataTableNestsRowsWithChildrenExpandAndHighlight() throws Exception {
        String v = view(TREE_HEAD + """
                  - use: core/data-table@1
                    with:
                      rows: $.units
                      columns: [ { label: Unit, bind: "@.NAME" } ]
                      children: "lambda u: u.CHILDREN"
                      expand: 99
                      highlight: "lambda u: u.ID == 'OPS'"
                      search: false
                """);
        assertTrue(v.contains("Head office") && v.contains("Operations") && v.contains("Finance"), v);
        assertTrue(v.contains("\"highlight\":true"), v);
    }

    @Test
    void dataTableRaisesTheEventsItIsGivenAndShowsOnAPhone() throws Exception {
        String v = view(HEAD + """
                  - use: core/data-table@1
                    with:
                      rows: $.orders
                      columns: [ { label: Order, bind: "@.ORDER_ID" } ]
                      emits: [ { name: open, on: row-click, payload: { id: { bind: "@.ORDER_ID", type: id } } } ]
                      phone: { tier: glance, rows: 2, columns: [ Order ] }
                """);
        assertTrue(v.contains("\"ev\":\"0\""), v);
        assertTrue(v.contains("\"tier\":\"glance\""), v);
        String scalar = view(HEAD + """
                  - use: core/data-table@1
                    with: { rows: $.orders, columns: [ { label: Order, bind: "@.ORDER_ID" } ], phone: must }
                """);
        assertTrue(scalar.contains("\"tier\":\"must\""), scalar);
    }

    @Test
    void recordCardWithoutFactsListsTheRecordsOwnFields() throws Exception {
        String v = view(HEAD + """
                  - use: core/record-card@1
                    with: { record: "$.company[0]", title: Terms, phone: more }
                """);
        assertTrue(v.contains("Founded") && v.contains("1999") && v.contains("Staff") && v.contains("\"tier\":\"more\""), v);
    }

    @Test
    void treeTableTakesTheSamePanelKeys() throws Exception {
        String v = view(TREE_HEAD + """
                  - use: core/tree-table@1
                    with:
                      rows: { from: $.units, columns: { id: ID, parent: PARENT, name: NAME } }
                      key: F6
                      code: ORG
                      span: 6
                """);
        assertTrue(v.contains("\"key\":\"F6\"") && v.contains("\"code\":\"ORG\"") && v.contains("\"span\":6"), v);
    }

    @Test
    void tabbedViewsHoldsSixteenPanelsAndOnlyTheTabsTabWhenKeeps() throws Exception {
        StringBuilder panels = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            panels.append("                        - { id: p").append(i).append(", kind: kv, columns: [ { label: Type, bind: \"@.LABEL\" } ] }\n");
        }
        String v = view(HEAD + """
                  - use: core/tabbed-views@1
                    with:
                      each: $.legs
                      tab-title: "lambda p: 'Leg ' + p.LEG"
                      tab-when: "lambda p: p.LEG == 2"
                    slots:
                      body:
                """ + panels);
        assertTrue(v.contains("Leg 2") && !v.contains("Leg 1") && v.contains("\"id\":\"p15\""), v);
    }

    @Test
    void aFragmentUseInsideATabSlotReadsTheTabsRecord() throws Exception {
        String v = view(HEAD + """
                  - use: core/tabbed-views@1
                    with: { each: $.legs, tab-title: "lambda p: p.LABEL" }
                    slots:
                      body:
                        - use: core/data-table@1
                          as: inner
                          with:
                            id: inner
                            rows: $.orders
                            when: "@.LEG == 2"
                            title: "Orders of ${$.legs[0].LABEL}"
                            columns: [ { label: Order, bind: "@.ORDER_ID" } ]
                            expand: 2
                """);
        assertTrue(v.contains("Orders of Fixed") && v.contains("\"id\":\"inner\""), v);
    }

    @Test
    void dataTableTakesAPivotAsAPanelWritesIt() throws Exception {
        String v = view(HEAD + """
                  - use: core/data-table@1
                    with:
                      rows: $.orders
                      columns: [ { label: Order, bind: "@.ORDER_ID" }, { label: Amount, bind: "@.AMT_USD", fmt: amount0 } ]
                      pivot: { fields: [ ORDER_ID, AMT_USD ], rows: [ ORDER_ID ], values: [ { field: AMT_USD, agg: sum } ] }
                """);
        assertTrue(v.contains("pivot"), v);
    }
}
