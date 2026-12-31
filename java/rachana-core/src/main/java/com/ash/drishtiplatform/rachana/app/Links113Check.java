/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.parse.AppPage;
import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import com.ash.drishtiplatform.rachana.parse.ProblemPlaces;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code checkApp} for a link to another application (SPEC 2.21.10, level 1.13): when the host's {@code AppResolver} has the target, its
 * page must exist and be an {@code entry}, and when the host also has that page's Sutra, the arguments given must be ones it declares and
 * every one it requires must be given. Each is {@code RCH-2339}. A target the host does not have is the host's to check when it opens.
 */
final class Links113Check {

    private Links113Check() {}

    static List<SutraProblem> check(AppPage.Go go, AppResolver apps, Map<String, String> pages, ProblemPlaces places, String file) {
        List<SutraProblem> out = new ArrayList<>();
        AppDocument target = apps == null ? null : apps.app(go.app());
        if (target == null) {
            return out;
        }
        AppDocument.Page page = target.pages().get(go.page());
        if (page == null) {
            out.add(places.place(problem("the application '" + go.app() + "' has no page '" + go.page() + "'" + (target.pages().isEmpty() ? ""
                    : " (it has " + String.join(", ", target.pages().keySet()) + ")"), file, go.at())));
            return out;
        }
        if (!page.entry()) {
            out.add(places.place(problem("the page '" + go.page() + "' of '" + go.app() + "' is not an entry: other applications may open only the pages it marks entry: true",
                    file, go.at())));
            return out;
        }
        String text = pages.get(page.sutraName() + ".v" + page.sutraVersion() + ".sutra.yaml");
        if (text == null) {
            return out;                                                       // the host has the document, not the page: checked at open
        }
        Map<String, Map<String, Object>> declared = new LinkedHashMap<>();
        try {
            PNode root = new PositionalYamlReader().read(text);
            PNode args = root != null && root.isMap() ? root.map().get("args") : null;
            if (args != null && args.isMap()) {
                args.map().forEach((k, v) -> declared.put(k, v.isMap() && v.plain() instanceof Map<?, ?> m ? copy(m) : Map.of()));
            }
        } catch (RuntimeException e) {
            return out;                                                       // the target's own check says what is wrong with it
        }
        for (Map.Entry<String, String> a : go.args().entrySet()) {
            if (!declared.containsKey(a.getKey())) {
                out.add(places.place(problem("the page '" + go.page() + "' of '" + go.app() + "' declares " + (declared.isEmpty() ? "no argument"
                        : "the arguments " + String.join(", ", declared.keySet())) + ", not '" + a.getKey() + "'", file, a.getValue())));
            }
        }
        Map<String, Object> fixed = page.args() == null ? Map.of() : page.args();
        List<String> missing = new ArrayList<>();
        declared.forEach((k, d) -> {
            if (Boolean.TRUE.equals(d.get("required")) && d.get("default") == null && !go.args().containsKey(k) && !fixed.containsKey(k)) {
                missing.add(k);
            }
        });
        if (!missing.isEmpty()) {
            out.add(places.place(problem("the page '" + go.page() + "' of '" + go.app() + "' requires the argument" + (missing.size() > 1 ? "s " : " ")
                    + String.join(", ", missing) + ": give " + (missing.size() > 1 ? "them" : "it") + " in args", file, go.at())));
        }
        return out;
    }

    private static Map<String, Object> copy(Map<?, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private static SutraProblem problem(String message, String file, String path) {
        return new SutraProblem(AppKeys113.LINK, "error", message, new SourceLocation(file, 1, 1), path, null);
    }
}
