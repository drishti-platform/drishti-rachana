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
 * The screen fragments of library core 1.2.0 (kpi-strip, tile-grid, exceptions-list, change-feed, use-bar-table, calendar-list,
 * headline-rail), used the way a host's screens use them: rows of the host's own upper-case column names mapped with
 * {@code columns:}, figures built with {@code map(...)} over a data table. An example per fragment is the library's shape; these uses are
 * proved here.
 */
class CoreScreenFragmentsTest {

    private static String view(String panels) throws Exception {
        Path repo = Paths.get(System.getProperty("rachana.repo.root")).toAbsolutePath().normalize();
        Rachana rachana = Rachana.core().language(com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL).libraries(LibrarySet.of(LibraryResolver.folder(repo.resolve("libraries"))));
        Sutra parsed = rachana.parser().parse(HEAD + panels, "t.sutra.yaml", "library");
        assertEquals(List.of(), new SutraExpressions(rachana.compiler()).check(parsed));
        assertEquals(List.of(), parsed.advisories());
        return ViewJson.write(new LiveScreen(rachana, parsed, LocalDate.of(2026, 1, 15), null, Map.of()).view());
    }

    private static final String HEAD = """
            rachana: LEVEL
            sutra: screen-fragments-test
            version: 1
            libraries: [core@1]
            title: { id: "'T'" }
            data:
              kpis: { rows: [ { LABEL: Revenue, VALUE: 18400000, DELTA: 500000, CAPTION: Today, OPEN: "OPEN REV" }, { LABEL: Costs, VALUE: 9200000, DELTA: -150000, CAPTION: "", OPEN: "" } ] }
              hist: { rows: [ { LABEL: Revenue, DATE: "2026-01-13", VALUE: 17000000 }, { LABEL: Revenue, DATE: "2026-01-14", VALUE: 18000000 } ] }
              exc: { rows: [ { SEVERITY: high, MESSAGE: "Team C at 99% of its limit", SUBJECT: TEAM-C, COMMAND: "OPEN TEAM-C" }, { SEVERITY: low, MESSAGE: "Late feed", SUBJECT: "", COMMAND: "" } ] }
              chg: { rows: [ { SUBJECT: TEAM-A, MEASURE: Revenue, THEN: 5200000, NOW: 6100000, CHANGE: 900000, WHY: "new orders 71%", KIND: value, COMMAND: "WHY TEAM-A" } ] }
              meta: { rows: [ { SINCE: "yesterday 17:00" } ] }
              lim: { rows: [ { NAME: TEAM-A, USED: 6100000, LIM: 8000000, CHG: 300000 }, { NAME: TEAM-B, USED: 9000000, LIM: 8000000, CHG: null }, { NAME: TEAM-C, USED: 100, LIM: null, CHG: null } ] }
              cal: { rows: [ { DATE: "2026-01-20", TIME: "17:00", TITLE: Month-end cut-off, KIND: cut-off, COMMAND: "OPEN CAL" } ] }
              news: { rows: [ { AT: "2026-01-14T09:30:00", HEADLINE: Central bank holds rates, SOURCE: Wire, LINK: "https://example.org/1" } ] }
              mkt: { rows: [ { LABEL: EUR/USD, VALUE: 1.0825, DELTA: 0.0021, CAPTION: spot } ] }
            panels:
            """.replace("rachana: LEVEL", "rachana: " + ViewModel.NEWEST);

    @Test
    void kpiStripTakesMappedFiguresHistoryAndCommands() throws Exception {
        String v = view("""
                  - use: core/kpi-strip@1
                    as: kpi
                    with:
                      items: "map($.kpis, {label: @.LABEL, value: @.VALUE, delta: @.DELTA, caption: @.CAPTION, open: @.OPEN})"
                      history: { from: $.hist, columns: { label: LABEL, date: DATE, value: VALUE } }
                      fmt: compact
                """);
        assertTrue(v.contains("\"title\":\"Revenue\"") && v.contains("\"title\":\"Costs\""), v);
        assertTrue(v.contains("\"id\":\"kpi-k0\"") && v.contains("\"id\":\"kpi-s0\"") && !v.contains("\"id\":\"kpi-s1\""), v);
        assertTrue(v.contains("open0") && v.contains("open1") && !v.contains("\"id\":\"kpi-k2\""), v);
    }

    @Test
    void tileGridTakesMappedTiles() throws Exception {
        String v = view("""
                  - use: core/tile-grid@1
                    as: mkt
                    with:
                      title: Markets
                      tiles: "map($.mkt, {label: @.LABEL, value: @.VALUE, delta: @.DELTA, caption: @.CAPTION})"
                      fmt: amount2
                      delta-fmt: signed2
                """);
        assertTrue(v.contains("EUR/USD") && v.contains("1.08") && v.contains("0.00") && v.contains("spot"), v);
        assertFalse(v.contains("\"id\":\"mkt-t1\""), v);
    }

    @Test
    void exceptionsListChangeFeedUseBarTableCalendarAndHeadlineRailTakeMappedRows() throws Exception {
        String v = view("""
                  - use: core/exceptions-list@1
                    as: exc
                    with:
                      title: Exceptions first
                      rows: { from: $.exc, columns: { severity: SEVERITY, message: MESSAGE, key: SUBJECT, open: COMMAND } }
                  - use: core/change-feed@1
                    as: chg
                    with:
                      title: Since
                      since: "${first($.meta).SINCE}"
                      rows: { from: $.chg, columns: { key: SUBJECT, measure: MEASURE, before: THEN, after: NOW, change: CHANGE, why: WHY, kind: KIND, open: COMMAND } }
                  - use: core/use-bar-table@1
                    as: lim
                    with:
                      title: Use of limits
                      name-label: Team
                      rows: { from: $.lim, columns: { name: NAME, value: USED, limit: LIM, change: CHG } }
                  - use: core/calendar-list@1
                    as: cal
                    with:
                      rows: { from: $.cal, columns: { date: DATE, time: TIME, title: TITLE, kind: KIND, open: COMMAND } }
                  - use: core/headline-rail@1
                    as: news
                    with:
                      rows: { from: $.news, columns: { date: AT, headline: HEADLINE, source: SOURCE, link: LINK } }
                """);
        assertTrue(v.contains("Exceptions first") && v.contains("Team C at 99% of its limit") && v.contains("Late feed"), v);
        assertTrue(v.contains("Since") && v.contains("yesterday 17:00") && v.contains("new orders 71%"), v);
        assertTrue(v.contains("Breach") && v.contains("Within") && v.lastIndexOf("TEAM-B") < v.lastIndexOf("TEAM-A"), v);   // fullest first
        assertTrue(v.contains("Month-end cut-off") && v.contains("Central bank holds rates"), v);
    }

    @Test
    void changeFeedTakesPlainWordsOrNoReferenceTime() throws Exception {
        String v = view("""
                  - use: core/change-feed@1
                    as: a
                    with:
                      title: Plain
                      since: yesterday 17:00
                      rows: { from: $.chg, columns: { key: SUBJECT, measure: MEASURE, before: THEN, after: NOW, change: CHANGE } }
                  - use: core/change-feed@1
                    as: b
                    with:
                      title: Omitted
                      rows: { from: $.chg, columns: { key: SUBJECT, measure: MEASURE, before: THEN, after: NOW, change: CHANGE } }
                """);
        assertTrue(v.contains("Plain (yesterday 17:00): 1") && v.contains("Omitted: 1"), v);
    }

    @Test
    void tileGridShowsItsTitle() throws Exception {
        String v = view("""
                  - use: core/tile-grid@1
                    as: g
                    with:
                      title: Markets
                      tiles: "map($.mkt, {label: @.LABEL, value: @.VALUE})"
                """);
        assertTrue(v.contains("Markets"), v);
    }
}
