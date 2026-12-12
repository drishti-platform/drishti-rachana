/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.answer;

import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import java.util.List;
import java.util.Set;

/**
 * What the pane sends: the passage, the Sutra text it holds and the SHA-256 of that text ({@code textDigest}, lower-case hex), the Offer of the person.
 *
 * @param text the document's text now ({@code ""} for none)
 * @param textDigest the digest of the text the pane read when it asked; a text that no longer has it is refused in words
 * @param name the Sutra's name when a whole text is written (kebab); null: made from the passage
 * @param take true: "take the passage": the answer is a whole text, replacing the document
 * @param takeIds panel ids whose passage version replaces what the canvas changed ("take the passage" for one panel)
 * @param answers the person's choices for questions
 * @param confirm entries the person confirms, as {@code intent|subject}
 */
public record Request(String passage, String text, String textDigest, Offer offer, String name, boolean take, Set<String> takeIds, List<Choice> answers,
        Set<String> confirm) {

    /** An answer: the question id and the chosen Offer id (one of the question's candidates), or {@code none} to leave it open. */
    public record Choice(String question, String choose) {}

    public Request {
        text = text == null ? "" : text;
        takeIds = takeIds == null ? new java.util.LinkedHashSet<>() : com.ash.drishtiplatform.rachana.model.Ordered.copySet(takeIds);
        answers = answers == null ? List.of() : List.copyOf(answers);
        confirm = confirm == null ? new java.util.LinkedHashSet<>() : com.ash.drishtiplatform.rachana.model.Ordered.copySet(confirm);
    }

    /** A first compose over the text as the caller holds it (its digest is taken here): no answers, nothing taken, nothing confirmed. */
    public static Request of(String passage, String text, Offer offer) {
        String t = text == null ? "" : text;
        return new Request(passage, text, t.isBlank() ? null : com.ash.drishtiplatform.rachana.brief.Canon.sha256(t), offer, null, false, null, null, null);
    }
}
