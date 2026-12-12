/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The {@code RMK-} code registry (G1: in the Rachana repository, with the code). Codes are stable, never reused, additive;
 * each has one sentence. The numbers written in the architecture document keep their values; 8xx is the strict reader.
 */
public final class RmkCodes {
    private RmkCodes() {}

    public static final String TEXT_CUT = "RMK-305";
    public static final String UNKNOWN_KEY = "RMK-306";
    public static final String TOO_MANY = "RMK-307";
    public static final String NOT_IN_CATALOGUE = "RMK-401";
    public static final String LITERAL_TYPE = "RMK-406";
    public static final String LEFT_OUT = "RMK-407";
    public static final String NOT_IN_OFFER = "RMK-501";
    public static final String UNKNOWN_WORD = "RMK-801";
    public static final String MALFORMED_PHRASE = "RMK-802";
    public static final String LAYOUT_KEY = "RMK-803";
    public static final String NAME_TIE = "RMK-804";
    public static final String NAME_UNKNOWN = "RMK-805";
    public static final String UNKNOWN_WINDOW = "RMK-806";
    public static final String NO_MODEL = "RMK-807";
    public static final String STALE_TEXT = "RMK-808";
    public static final String QUESTION_UNKNOWN = "RMK-809";
    public static final String PANEL_CHANGED = "RMK-810";
    public static final String UNREADABLE_ANSWER = "RMK-811";
    public static final String NOT_DESCRIBABLE = "RMK-812";
    public static final String CANNOT_PATCH = "RMK-813";
    public static final String TEXT_NOT_SEEN = "RMK-814";

    /** Code to its one sentence, in number order. */
    public static final Map<String, String> ALL;

    static {
        Map<String, String> b = new LinkedHashMap<>();
        b.put(TEXT_CUT, "a text was cut at its length limit");
        b.put(UNKNOWN_KEY, "an unknown key, table or column was ignored");
        b.put(TOO_MANY, "more pages, sections or panels than the limit; the rest is left out");
        b.put(NOT_IN_CATALOGUE, "the name is not in your catalogue");
        b.put(LITERAL_TYPE, "a literal does not fit the field's type");
        b.put(LEFT_OUT, "the line is left out");
        b.put(NOT_IN_OFFER, "a name in the Sutra or the plan is not in the Offer");
        b.put(UNKNOWN_WORD, "the line starts with a word the passage grammar does not have");
        b.put(MALFORMED_PHRASE, "the phrase of the line does not follow the grammar");
        b.put(LAYOUT_KEY, "the passage front matter has no layout key (the arrangement is the person's preference); ignored");
        b.put(NAME_TIE, "two offered names match equally; none is chosen");
        b.put(NAME_UNKNOWN, "the name matches nothing the Offer has");
        b.put(UNKNOWN_WINDOW, "the relative window is not one of the closed list");
        b.put(NO_MODEL, "the passage names no model and the Offer has more than one");
        b.put(STALE_TEXT, "the text changed since the passage was read; read it again");
        b.put(QUESTION_UNKNOWN, "an answer names a question that does not exist");
        b.put(PANEL_CHANGED, "the panel was changed on the canvas since the passage made it");
        b.put(UNREADABLE_ANSWER, "the answer names an id that was not offered as a candidate");
        b.put(NOT_DESCRIBABLE, "the panel has no line in the passage grammar");
        b.put(CANNOT_PATCH, "the text cannot take a patch from a passage (it does not read, is below language 1.7, has a top-level panels list or another model)");
        b.put(TEXT_NOT_SEEN, "the request holds a text but not the digest of the text it was read from; it is refused rather than guessed");
        ALL = java.util.Collections.unmodifiableMap(b);
    }
}
