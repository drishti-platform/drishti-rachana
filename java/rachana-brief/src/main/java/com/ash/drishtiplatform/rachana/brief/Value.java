/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import java.util.Map;

/** A contract value (Brief 2, Plan 1, Offer 2 or a part of one): it is its map, and the map is its canonical JSON. */
public interface Value {
    /** The value as a map of JSON values (null, String, Boolean, Integer, List, Map); keys in sorted order. */
    Map<String, Object> toMap();
}
