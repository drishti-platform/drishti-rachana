/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.model.AppKeys113;
import java.util.List;

/**
 * Links between applications at level 1.13 (SPEC 2.21.10): {@code go: { app, page }} and a page link's {@code app:} beside its
 * {@code page:}. The compile checks that {@code app} is one of the application's {@code links} and not the application itself, and that a
 * page is named; the target's page, its {@code entry} and its arguments are {@code checkApp}'s when the host has the target. Below 1.13
 * {@code go:} written as a mapping is {@code RCH-2008}. {@code RCH-2339} for a link that cannot stand.
 */
final class Links113 {

    private Links113() {}

    /** The keys of {@code go: { app, page }}. */
    static final List<String> GO_KEYS = List.of("app", "page");

    /** What a link to another application names: {@code app} and {@code page}; null when it cannot stand (reported). */
    record Target(String app, String page) {}

    /**
     * {@code go:}'s mapping {@code v} (its effect {@code x}): the target, or null (reported). {@code levelWords} words the level for a
     * {@code go: { app }} below 1.13.
     */
    static Target go(AppPage page, PNode v, PNode x) {
        if (!page.at113) {
            PNode app = v.map().get("app");
            page.problem("RCH-2008", "go to another application ({ app, page }) needs Rachana " + AppKeys113.SINCE, app == null ? v : app);
            return null;
        }
        for (String k : v.map().keySet()) {
            if (!GO_KEYS.contains(k)) {
                page.problem(AppKeys113.LINK, "go to another application takes app and page, not '" + k + "'", v.map().get(k));
                return null;
            }
        }
        return target(page, v.map().get("app"), v.map().get("page"), v);
    }

    /** A page link's {@code app} ({@code appNode}) with its {@code page} ({@code pageNode}, or null), on link {@code link}. */
    static Target target(AppPage page, PNode appNode, PNode pageNode, PNode link) {
        String code = AppKeys113.LINK;
        String app = appNode == null ? null : appNode.text();
        if (app == null || !appNode.isScalar()) {
            page.problem(code, "app names an application the application links to", appNode == null ? link : appNode);
            return null;
        }
        if (page.app != null && app.equals(page.app.name())) {
            page.problem(code, "'" + app + "' is this application: its own pages are opened by go: <page>", appNode);
            return null;
        }
        List<String> linked = page.app == null ? List.of() : page.app.links().stream().map(l -> l.substring(0, l.indexOf('@'))).toList();
        if (page.app != null && !linked.contains(app)) {
            page.problem(code, "the application does not link to '" + app + "'" + (linked.isEmpty() ? " (its links are empty)" : " (it links to " + String.join(", ", linked) + ")"), appNode);
            return null;
        }
        if (pageNode == null || pageNode.text() == null || !pageNode.isScalar() || !EffectsReader.OVERLAY.matcher(pageNode.text()).matches()) {
            page.problem(code, "a link to another application names one of its pages (app and page)", pageNode == null ? link : pageNode);
            return null;
        }
        return new Target(app, pageNode.text());
    }
}
