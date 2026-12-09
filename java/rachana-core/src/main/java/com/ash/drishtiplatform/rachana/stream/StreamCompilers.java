/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.stream;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaCode;
import com.ash.drishtiplatform.rachana.RachanaException;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraExpressions;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.table.LiveScreen;
import com.ash.drishtiplatform.rachana.view.ViewJson;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** The ordinary check of Core as the {@link StreamAssembler.Compiler} of a stream: parse, check the expressions, build the view. Stateless. */
public final class StreamCompilers {

    private StreamCompilers() {}

    /**
     * Core's compile on {@code rachana} (a runtime at the language level the streams are written for): the Sutra is parsed and its expressions
     * checked (the problems of {@code rachana lint}), then its view is built for {@code today}. {@code screen} sets what the host gives the
     * screen (its tables, the reader's permissions, the controls); it is called for each compile on a fresh {@link LiveScreen}, with the host's
     * tables the Sutra asks for left to it (a table it does not give is missing, as for any screen).
     */
    public static StreamAssembler.Compiler of(Rachana rachana, LocalDate today, Consumer<LiveScreen> screen) {
        return of(rachana, text -> rachana.parser().parse(text, "stream.sutra.yaml", "stream"), sutra -> {
            LiveScreen s = new LiveScreen(rachana, sutra, today, null, Map.of());
            if (screen != null) {
                screen.accept(s);
            }
            return s;
        });
    }

    /**
     * The same compile with the host's own reading of a text ({@code parse}: the fragments and libraries the host resolves) and its own screen
     * for a parsed Sutra ({@code screen}: the tables, controls and permissions it gives).
     */
    public static StreamAssembler.Compiler of(Rachana rachana, Function<String, Sutra> parse, Function<Sutra, LiveScreen> screen) {
        return text -> {
            try {
                Sutra sutra = parse.apply(text);
                List<SutraProblem> found = new ArrayList<>(new SutraExpressions(rachana.compiler()).check(sutra));
                if (found.stream().anyMatch(SutraProblem::error)) {
                    return new StreamAssembler.Compiled(problems(found), null);
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> view = (Map<String, Object>) Json.read(ViewJson.write(screen.apply(sutra).view()));
                found.addAll(sutra.advisories());
                return new StreamAssembler.Compiled(problems(found), view);
            } catch (SutraException e) {
                return new StreamAssembler.Compiled(problems(e.problems()), null);
            } catch (RachanaException e) {
                return new StreamAssembler.Compiled(List.of(StreamStep.obj("code", e.code() == null ? RachanaCode.SUTRA_INVALID.code() : e.code().code(),
                        "severity", "error", "message", String.valueOf(e.getMessage()))), null);
            } catch (RuntimeException e) {                       // a frame the compiler could not take is a refused frame, never a stopped host
                return new StreamAssembler.Compiled(List.of(StreamStep.obj("code", RachanaCode.SUTRA_INVALID.code(), "severity", "error",
                        "message", "the Sutra could not be checked: " + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()))), null);
            }
        };
    }

    /** The problems as the maps a stream answers with: {@code code}, {@code severity}, {@code message}, {@code path} and {@code line} when known. */
    public static List<Map<String, Object>> problems(List<SutraProblem> problems) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (SutraProblem p : problems) {
            Map<String, Object> m = StreamStep.obj("code", p.code(), "severity", p.severity(), "message", p.message());
            if (p.path() != null) {
                m.put("path", p.path());
            }
            if (p.location() != null && p.location().line() > 0) {
                m.put("line", (long) p.location().line());
            }
            out.add(m);
        }
        return out;
    }
}
