/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.ScreenPhone;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a Sutra says about the phone (docs/WRITING_SUTRAS.md sections 4 and 5), as the view model carries it: each top-level panel's tier and
 * compact options with the layer that set them ({@code from: fragment} or {@code sutra}), the screen's phone order and default tier, and
 * the summary line read against the document. The console adds the kind defaults, the site's, pack's and edition's settings and caps,
 * resolves the tier per panel and draws the phone page. Pure.
 */
public final class PhoneView {

    private PhoneView() {}

    /**
     * The view's {@code phone}, or null when the Sutra says nothing about the phone (the console then uses the kind defaults).
     *
     * @param summary the screen's summary line already read against the document, or null
     */
    public static Map<String, Object> of(Sutra s, String summary) {
        if (s == null) {
            return null;
        }
        Map<String, Object> panels = new LinkedHashMap<>();
        for (Panel p : s.panels()) {
            if (p.options().get(ScreenPhone.KEY) instanceof Map<?, ?> m) {
                panels.put(p.id(), m);
            }
        }
        Map<String, Object> out = s.phone() == null ? new LinkedHashMap<>() : s.phone().toView();
        if (!panels.isEmpty()) {
            out.put("panels", panels);
        }
        if (summary != null && !summary.isBlank()) {
            out.put("summary", summary);
        }
        return out.isEmpty() ? null : out;
    }
}
