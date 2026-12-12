/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.format;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The nearest tone word of a hex colour (language 1.7): by CIE ΔE on Lab, against the generated palette of the default theme. */
class ToneWordsTest {

    @Test
    void aPaletteColourIsItsOwnToneAtDistanceZero() {
        for (String t : ToneWords.tones()) {
            String hex = ToneWords.PALETTE[ToneWords.tones().indexOf(t) * 2 + 1];
            ToneWords.Match m = ToneWords.nearest(hex);
            assertThat(m.tone()).isEqualTo(t);
            assertThat(m.distance()).isLessThan(1e-9);
            assertThat(ToneWords.nearest(hex.toUpperCase())).isEqualTo(m);
        }
    }

    @Test
    void aReportColourMapsToTheWordAnEyeWouldSay() {
        assertThat(ToneWords.nearest("#ff0000").tone()).isIn("bad", "neg");
        assertThat(ToneWords.nearest("#c00000").tone()).isIn("bad", "neg");
        assertThat(ToneWords.nearest("#00b050").tone()).isEqualTo("ok");
        assertThat(ToneWords.nearest("#ffc000").tone()).isIn("warn", "accent");
        assertThat(ToneWords.nearest("#0000ff").tone()).isEqualTo("pos");
        assertThat(ToneWords.nearest("#808080").tone()).isEqualTo("muted");
    }

    @Test
    void theShortFormIsTheLongForm() {
        assertThat(ToneWords.nearest("#f00")).isEqualTo(ToneWords.nearest("#ff0000"));
        assertThat(ToneWords.nearest("0f0")).isEqualTo(ToneWords.nearest("#00ff00"));
    }

    @Test
    void theDistanceIsPerceptualNotARgbDistance() {
        // a dark and a light grey are far in Lab; two greens a few steps apart are near
        assertThat(ToneWords.nearest("#202020").distance()).isGreaterThan(ToneWords.nearest("#909ab0").distance());
        assertThat(ToneWords.nearest("#5fd39b").distance()).isLessThan(2.3);
    }

    @Test
    void whatIsNotAHexColourIsRefusedInWords() {
        assertThatThrownBy(() -> ToneWords.nearest("red")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not a hex colour");
        assertThatThrownBy(() -> ToneWords.nearest("#12345")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ToneWords.nearest(null)).isInstanceOf(IllegalArgumentException.class);
    }

    /** The shared vectors (spec/1/vectors/tone-words.yaml): every implementation gives these words and distances. */
    @Test
    @SuppressWarnings("unchecked")
    void theSharedVectorsHold() throws Exception {
        java.nio.file.Path file = java.nio.file.Path.of("../../spec/1/vectors/tone-words.yaml");
        java.util.List<String> lines = java.nio.file.Files.readAllLines(file).stream().filter(l -> l.trim().startsWith("- {")).toList();
        assertThat(lines).hasSize(4);
        for (String l : lines) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("hex: \"(#[0-9a-f]+)\", tone: (\\w+), distance: ([0-9.]+)").matcher(l);
            assertThat(m.find()).as(l).isTrue();
            ToneWords.Match got = ToneWords.nearest(m.group(1));
            assertThat(got.tone()).as(l).isEqualTo(m.group(2));
            assertThat(Math.round(got.distance() * 10) / 10.0).as(l).isEqualTo(Double.parseDouble(m.group(3)));
        }
    }
}
