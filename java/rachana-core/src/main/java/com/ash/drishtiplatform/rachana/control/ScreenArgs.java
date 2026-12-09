/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.control;

import com.ash.drishtiplatform.rachana.el.ArgTypes;
import com.ash.drishtiplatform.rachana.el.StateTypes;
import com.ash.drishtiplatform.rachana.model.ArgEntry;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A page's arguments for one bind (SPEC 2.11.1, language level 1.4): each declared argument at the value the request gave when it fits the
 * type, the bounds and {@code options}, else at its default (or empty); the ViewModel's {@code args[]} ({@code id}, the value, {@code given},
 * {@code reads}); and the arguments a page cannot be shown without. Stateless.
 */
public final class ScreenArgs {

    private ScreenArgs() {}

    /** The arguments of one bind: the value of each, id to value (null for empty), and the ids whose value the request gave. */
    public record Resolved(Map<String, Object> values, Set<String> given) {

        /** The required arguments not given, in declared order. */
        public List<ArgEntry> missing(Sutra s) {
            List<ArgEntry> out = new ArrayList<>();
            for (ArgEntry e : s.args()) {
                if (e.required() && values.get(e.id()) == null) {
                    out.add(e);
                }
            }
            return out;
        }
    }

    /** The value of every argument of {@code s}, in declared order. */
    public static Resolved resolve(Sutra s, ArgValues request) {
        Map<String, Object> out = new LinkedHashMap<>();
        Set<String> given = new LinkedHashSet<>();
        for (ArgEntry e : s.args()) {
            Object v = e.dflt();
            String text = request == null ? null : request.get(e.id());
            if (text != null) {
                try {
                    Object x = ArgTypes.given(e, text);
                    if (x != null) {
                        v = x;
                        given.add(e.id());
                    }
                } catch (IllegalArgumentException ignored) {
                    // a value that does not fit is not given: the default stands
                }
            }
            out.put(e.id(), v);
        }
        return new Resolved(out, given);
    }

    /** The ViewModel's {@code args[]} for {@code r}; empty when the Sutra declares none. */
    public static List<ViewModel.ArgView> views(Sutra s, Resolved r) {
        if (s.args().isEmpty()) {
            return List.of();
        }
        Map<String, Set<String>> reads = ScreenState.reads(s, ScreenState.patterns(s.args().stream().map(ArgEntry::id).toList(), "args"));
        List<ViewModel.ArgView> out = new ArrayList<>();
        for (ArgEntry e : s.args()) {
            out.add(new ViewModel.ArgView(e.id(), StateTypes.json(r.values().get(e.id())), r.given().contains(e.id()),
                    List.copyOf(reads.getOrDefault(e.id(), Set.of()))));
        }
        return out;
    }
}
