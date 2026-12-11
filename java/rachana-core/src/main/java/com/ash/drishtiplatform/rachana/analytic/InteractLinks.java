/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Interact;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.Map;

/**
 * The one resolver of linked brushing between two panels of a page (SPEC 2.15, level 1.7): what a brush on the {@code source} does to the
 * {@code target}, or null when it does nothing. At level 1.7 and above it reads the panels' resolved {@code interact} mapping (what the compiler wrote
 * from the page's word, the panel's own {@code interact} and its {@code to}); at 1.6 and below it reads the old keys, a panel's {@code interacts} and
 * the page's {@code interactions}, and the answer is the one those levels always gave. The query slots of the lowering ({@link Lowering}) read it; the
 * view's mapping is the same resolution, written by the parser. Stateless.
 */
final class InteractLinks {

    private InteractLinks() {}

    /**
     * What a brush on {@code source} does to {@code target} (both panels of the page {@code page}, which is null for a Sutra without pages): {@code filter}
     * or {@code highlight}; null for no link.
     */
    static String mode(Sutra s, AnalyticPages.Page page, Panel source, Panel target) {
        String level = s.level();
        if (level != null && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(level, Interact.SINCE)) {
            return resolved(source, target);
        }
        if (Boolean.FALSE.equals(source.options().get("interacts")) || Boolean.FALSE.equals(target.options().get("interacts"))) {
            return null;
        }
        String mode = page == null || page.interactions().get(source.id()) == null || page.interactions().get(source.id()).get(target.id()) == null
                ? "filter" : page.interactions().get(source.id()).get(target.id());
        return "none".equals(mode) ? null : mode;
    }

    private static String resolved(Panel source, Panel target) {
        if (!(source.options().get(Interact.KEY) instanceof Map<?, ?> from) || !(target.options().get(Interact.KEY) instanceof Map<?, ?> to)
                || "none".equals(from.get("as")) || "none".equals(to.get("as"))) {
            return null;                                   // a page that links nothing writes no mapping; a panel left out neither gives nor takes
        }
        if (source.kind() == PanelKind.HOST && from.get("by") == null) {
            return null;                                   // a host kind's panel takes by default and gives only when it says by (SPEC 2.15.6): its marks are the host's
        }
        String mode = from.get("to") instanceof Map<?, ?> pairs && pairs.get(target.id()) instanceof String w ? w : String.valueOf(from.get("as"));
        return "none".equals(mode) ? null : mode;
    }
}
