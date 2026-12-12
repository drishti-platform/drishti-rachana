/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.bind;

import static com.ash.drishtiplatform.rachana.brief.Fields.map;
import static com.ash.drishtiplatform.rachana.brief.Fields.maps;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Value;
import java.util.List;
import java.util.Map;

/**
 * One line of the plan report the pane shows: a plan entry that is not exact. {@code open} is true until the person confirms it (an inferred choice) or
 * answers it (a question). The guard refuses an inferred entry that has no open row, so nothing inferred is ever silent.
 */
public record Row(int seq, String intent, String subject, String state, String code, String message, List<Brief.Candidate> candidates, boolean open) implements Value {
    @Override
    public Map<String, Object> toMap() {
        return map("seq", seq, "intent", intent, "subject", subject, "state", state, "code", code, "message", message, "candidates", maps(candidates), "open", open);
    }
}
