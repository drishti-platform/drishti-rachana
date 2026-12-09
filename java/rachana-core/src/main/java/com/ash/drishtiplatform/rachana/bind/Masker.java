/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.api.Node;

/**
 * The host hook for the viewer (split step A13): the masks applied to what a viewer sees and the kinds the viewer may open. Core
 * itself masks nothing: {@link #NONE}. A host passes its own implementation and reads it back where it is handed one
 * ({@link com.ash.drishtiplatform.rachana.wire.TableRows}).
 */
public interface Masker {

    /** Masks nothing, opens everything. */
    Masker NONE = new Masker() {};

    /** The data as this viewer may see it. */
    default Node mask(Node data) {
        return data;
    }

    /** Whether this viewer may open entities of the kind. */
    default boolean mayOpen(String kind) {
        return true;
    }

    /**
     * The host's mask reasons, each word with the words people read (the Data Protocol's {@code maskReasons}); written to the view as
     * {@code maskReasons} (contract 1.3). Core names no reason: they are the host's.
     */
    default java.util.Map<String, String> maskReasons() {
        return java.util.Map.of();
    }

    /**
     * The notices on a panel for this viewer (contract 1.3, Data Protocol 11): facts about the viewer's scope the panel's data is subject
     * to, never derived from rows. None by default.
     */
    default java.util.List<com.ash.drishtiplatform.rachana.view.ViewModel.Notice> notices(String panelId) {
        return java.util.List.of();
    }

    /** Whether this viewer holds the permission a panel's {@code requires:} names; a panel without it is left out of the view. */
    default boolean permits(String permission) {
        return true;
    }

    /**
     * The host's answer to an action's {@code requires} (language level 1.4, SPEC 2.11.15): null when this viewer holds the permission; the
     * words why it does not (shown on the action, written disabled); or {@code ""} (no words: the action is left out). By default the
     * answer of {@link #permits} without words.
     */
    default String denied(String permission) {
        return permits(permission) ? null : "";
    }
}
