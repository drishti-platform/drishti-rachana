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
 * The page fragments of library core 1.5.0 (page-state, record-list, article, nav-tiles, pager), written for language level 1.4, used the
 * way a host uses them: columns mapped from the host's own names, optional parameters left out, arguments read by the page.
 */
class CoreLevel14FragmentsTest {

    private static String view(String panels, Map<String, String> args) throws Exception {
        Path repo = Paths.get(System.getProperty("rachana.repo.root")).toAbsolutePath().normalize();
        Rachana rachana = Rachana.core().language(com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL).libraries(LibrarySet.of(LibraryResolver.folder(repo.resolve("libraries"))));
        Sutra parsed = rachana.parser().parse(HEAD + panels, "t.sutra.yaml", "library");
        assertEquals(List.of(), new SutraExpressions(rachana.compiler()).check(parsed));
        assertEquals(List.of(), parsed.advisories());
        return ViewJson.write(new LiveScreen(rachana, parsed, LocalDate.of(2026, 1, 15), null, Map.of()).view());
    }

    private static String view(String panels) throws Exception {
        return view(panels, Map.of());
    }

    private static final String HEAD = """
            rachana: LEVEL
            sutra: level-14-fragments-test
            version: 1
            libraries: [core@1]
            title: { id: "'T'" }
            state:
              picked: { type: text }
            args:
              page: { type: integer, default: 1, min: 1 }
            data:
              people: { rows: [ { ID: u1, FULL: Asha Rao, MAIL: "asha@example.org", STATE: active }, { ID: u2, FULL: Ben Cole, MAIL: "ben@example.org", STATE: disabled } ] }
              pages: { rows: [ { NAME: Users, BLURB: Add people, GO: admin.users }, { NAME: Formats, BLURB: What can be loaded, GO: "help.article?name=formats" } ] }
            panels:
            """.replace("rachana: LEVEL", "rachana: " + ViewModel.NEWEST);

    @Test
    void pageStateWithOnlyTheRequiredWordsStillMakesAnAlert() throws Exception {
        String v = view("""
                  - use: core/page-state@1
                    with: { is: unavailable, text: This module is switched off. }
                """);
        assertTrue(v.contains("\"kind\":\"alert\"") && v.contains("\"is\":\"unavailable\"") && v.contains("\"tone\":\"warn\""), v);
        assertTrue(v.contains("This module is switched off."), v);
        assertFalse(v.contains("\"links\""), v);
    }

    @Test
    void pageStateTonesFollowTheStateWord() throws Exception {
        for (String[] c : new String[][] { { "denied", "bad" }, { "not-found", "warn" }, { "needs-data", "accent" }, { "soon", "muted" } }) {
            String v = view("  - use: core/page-state@1\n    with: { is: " + c[0] + ", text: Words }\n");
            assertTrue(v.contains("\"tone\":\"" + c[1] + "\""), c[0] + " " + v);
        }
    }

    @Test
    void recordListTakesMappedColumnsSubChipsAndPerRowActions() throws Exception {
        String v = view("""
                  - use: core/record-list@1
                    with:
                      rows: $.people
                      columns:
                        - { label: User, bind: "@.FULL", sub: "${@.MAIL}" }
                        - { label: Status, bind: "@.STATE", tone: status }
                      actions:
                        - { id: edit, label: Edit, icon: pencil, do: [ { set: { state: picked, to: "@.ID" } } ] }
                        - { id: disable, label: Disable, tone: bad, confirm: "Disable ${@.FULL}?", when: "@.STATE == 'active'", do: [ { set: { state: picked, to: "@.ID" } } ] }
                """);
        assertTrue(v.contains("\"sub\":\"asha@example.org\"") && v.contains("\"sub\":\"ben@example.org\""), v);
        assertTrue(v.contains("Disable Asha Rao?") && !v.contains("Disable Ben Cole?"), v);
        assertEquals(3, v.split("\"id\":\"edit\"|\"id\":\"disable\"", -1).length - 1, v);
    }

    @Test
    void articleHasContentsOfItsHeadingsAndNoHtml() throws Exception {
        String v = view("""
                  - use: core/article@1
                    with: { text: "# One\\n\\ntext\\n\\n## Two\\n\\nmore" }
                """);
        assertTrue(v.contains("\"anchor\":\"one\"") && v.contains("\"anchor\":\"two\"") && v.contains("\"toc\""), v);
        String off = view("""
                  - use: core/article@1
                    with: { text: "# One", toc: false }
                """);
        assertFalse(off.contains("\"toc\""), off);
    }

    @Test
    void navTilesMakesOneTilePerRowWithItsOwnRoute() throws Exception {
        String v = view("""
                  - use: core/nav-tiles@1
                    with:
                      tiles: "map($.pages, {title: @.NAME, text: @.BLURB, route: @.GO})"
                      open: Go
                """);
        assertTrue(v.contains("\"id\":\"tile/0\"") && v.contains("\"id\":\"tile/1\"") && !v.contains("tile/2"), v);
        assertTrue(v.contains("\"route\":\"admin.users\"") && v.contains("\"route\":\"help.article\"") && v.contains("\"name\":\"formats\""), v);
    }

    @Test
    void pagerShowsNextOnTheFirstPageAndNothingOnOnePage() throws Exception {
        String first = view("  - use: core/pager@1\n    with: { page: args.page, pages: 3 }\n");
        assertTrue(first.contains("Page 1 of 3") && first.contains("\"page\":\"2\"") && !first.contains("Previous"), first);
        String one = view("  - use: core/pager@1\n    with: { page: args.page, pages: 1 }\n");
        assertFalse(one.contains("\"kind\":\"alert\""), one);
    }
}
