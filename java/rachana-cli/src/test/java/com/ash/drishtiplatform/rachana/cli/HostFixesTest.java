/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ash.drishtiplatform.rachana.ProblemFixes;
import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraExpressions;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.lib.LibraryResolver;
import com.ash.drishtiplatform.rachana.lib.LibrarySet;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The certain fixes a Java host asks its instance for, over the libraries the instance compiles with. */
class HostFixesTest {

    private static final Path REPO = Path.of("..", "..").toAbsolutePath().normalize();
    private static final Rachana RACHANA = Rachana.core().language(com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL)
            .libraries(LibrarySet.of(LibraryResolver.folder(REPO.resolve("libraries"))));

    private static String sutra(String level, String fmt) {
        return """
                rachana: %s
                sutra: fix-demo
                version: 1
                libraries: [core@1]
                title: { id: "'T'" }
                data:
                  limit: { record: { USED: 1, LIMIT: 2 } }
                panels:
                  - use: core/alert-banner@1
                    as: over
                    with: { show: "$.limit.USED > $.limit.LIMIT", text: Over }
                  - { id: a, kind: metric, value: 1, fmt: %s }
                """.formatted(level, fmt);
    }

    private static List<SutraProblem> compile(String text) {
        try {
            return new SutraExpressions(RACHANA.compiler()).check(RACHANA.parser().parse(text, "a.sutra.yaml", "demo"));
        } catch (SutraException e) {
            return e.problems();
        }
    }

    @Test
    void aSutraUsingALibraryGetsItsFixAndTheFixedTextCompiles() {
        String source = sutra("1.13", "amout0");
        List<SutraProblem> problems = compile(source);
        List<ProblemFixes.Fix> fixes = RACHANA.fixes(source, "a.sutra.yaml", "demo", problems);
        assertEquals(List.of("amount0"), fixes.stream().map(ProblemFixes.Fix::text).toList());
        assertEquals(List.of(), compile(ProblemFixes.apply(source, fixes)));
    }

    @Test
    void aProblemTheCompileDoesNotReportGetsNoFixAndTheIndexIsTheHostsOwn() {
        String source = sutra("1.13", "amout0");
        List<SutraProblem> problems = new ArrayList<>(compile(source));
        problems.add(0, new SutraProblem("HOST-1", "a.sutra.yaml", "unknown panel kind 'metric'; expected one of metrics", null, "/panels/1/kind",
                problems.get(0).range()));
        assertEquals(List.of(1), RACHANA.fixes(source, "a.sutra.yaml", "demo", problems).stream().map(ProblemFixes.Fix::problem).toList());
    }

    private static List<String> written(String fmt, java.util.function.Predicate<String> mayName) {
        String source = sutra("1.13", fmt);
        return RACHANA.fixes(source, "a.sutra.yaml", "demo", compile(source), mayName).stream().map(ProblemFixes.Fix::text).toList();
    }

    @Test
    void aRefusedNameDoesNotTieWithAnAcceptedOne() {
        assertEquals(List.of(), written("amount9", name -> true));                       // several formats are as near
        assertEquals(List.of("amount0"), written("amount9", name -> !name.startsWith("amount") || name.equals("amount0")));
    }

    @Test
    void aRefusedNameThatIsCloserDoesNotHideAnAcceptedOne() {
        assertEquals(List.of("amount0"), written("amountz0", name -> true));             // one edit; amount2 is two
        assertEquals(List.of("amount2"), written("amountz0", name -> !name.startsWith("amount") || name.equals("amount2")));
        assertEquals(List.of(), written("amout0", name -> !name.equals("amount0")));     // six letters: nothing else is near enough
    }

    @Test
    void aWarningGetsItsCertainFixToo() throws Exception {
        String source = """
                rachana: 1.13
                sutra: fix-demo
                version: 1
                title: { id: "'T'" }
                data:
                  one: { record: { n: 1 } }
                panels:
                  - { id: a, kind: grid, rows: $.one, columns: [{ label: N, bind: "@.n", lockPosition: true }] }
                """;
        List<SutraProblem> warnings = RACHANA.parser().parse(source, "a.sutra.yaml", "demo").advisories();
        assertEquals(List.of("RCH-2049"), warnings.stream().map(SutraProblem::code).toList());
        assertEquals(List.of("fixedPlace"), RACHANA.fixes(source, "a.sutra.yaml", "demo", warnings).stream().map(ProblemFixes.Fix::text).toList());
    }

    @Test
    void aFormatNewerThanTheSutrasLevelIsNotOffered() {
        String source = """
                rachana: 1.6
                sutra: fix-demo
                version: 1
                match: { kind: demo }
                title: { id: "'T'" }
                panels:
                  - { id: a, kind: metric, value: 1, fmt: amout }
                """;
        assertEquals(List.of(), RACHANA.fixes(source, "a.sutra.yaml", "demo", compile(source)));
    }
}
