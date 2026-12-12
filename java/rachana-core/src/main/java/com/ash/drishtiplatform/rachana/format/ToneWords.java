/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.format;

/**
 * The tone word nearest to a colour (a hex colour of a report's rule becomes a tone word, never a colour in a view: language 1.7). The tone colours
 * are those of the default theme of Drishti Elements' token sheet, generated into this class by {@code tools/tones/gen_tones.py} (no colour is typed
 * by hand); the distance is the CIE 1976 colour difference {@code ΔE*ab} between the two colours in CIELAB (sRGB, D65), so "nearest" is what an eye
 * would say, not a distance of red, green and blue numbers. Pure and stateless; the same function runs on the JVM, in the JavaScript bundles and in Python.
 */
public final class ToneWords {

    private ToneWords() {}

    /** A tone word and the {@code ΔE*ab} from the colour asked about to that tone's colour (0 is the same colour; about 2.3 is just noticeable; over 50 is a different colour). */
    public record Match(String tone, double distance) {}

    // BEGIN GENERATED (tools/tones/gen_tones.py from Drishti Elements css/drishti_tokens.css, the default theme; do not edit)
    /** The default theme's tone colours, tone word then {@code #rrggbb}, pairs in order. */
    static final String[] PALETTE = {
            "pos", "#7fb2ff",
            "neg", "#f2955a",
            "ok", "#5fd39a",
            "warn", "#f2c14e",
            "bad", "#ff7a7a",
            "accent", "#e8a33a",
            "muted", "#93a0b8"
    };
    // END GENERATED

    /**
     * The tone whose colour is nearest to {@code hex} ({@code #rgb} or {@code #rrggbb}, either case); on a tie the earlier tone of the palette.
     *
     * @throws IllegalArgumentException when {@code hex} is not a hex colour
     */
    public static Match nearest(String hex) {
        double[] lab = lab(rgb(hex));
        Match best = null;
        for (int i = 0; i < PALETTE.length; i += 2) {
            double d = distance(lab, lab(rgb(PALETTE[i + 1])));
            if (best == null || d < best.distance()) {
                best = new Match(PALETTE[i], d);
            }
        }
        return best;
    }

    /** The tone words the palette names, in order. */
    public static java.util.List<String> tones() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < PALETTE.length; i += 2) {
            out.add(PALETTE[i]);
        }
        return out;
    }

    private static double distance(double[] a, double[] b) {
        double l = a[0] - b[0];
        double x = a[1] - b[1];
        double y = a[2] - b[2];
        return Math.sqrt(l * l + x * x + y * y);
    }

    private static int[] rgb(String hex) {
        if (hex == null) {
            throw new IllegalArgumentException("not a hex colour: null");
        }
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        if (h.length() == 3) {
            h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
        }
        if (h.length() != 6) {
            throw new IllegalArgumentException("not a hex colour: '" + hex + "' (write #rgb or #rrggbb)");
        }
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            int hi = Character.digit(h.charAt(2 * i), 16);
            int lo = Character.digit(h.charAt(2 * i + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("not a hex colour: '" + hex + "' (write #rgb or #rrggbb)");
            }
            out[i] = hi * 16 + lo;
        }
        return out;
    }

    /** sRGB (0 to 255) to CIELAB, D65 white. */
    private static double[] lab(int[] c) {
        double[] lin = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = c[i] / 255.0;
            lin[i] = v <= 0.04045 ? v / 12.92 : com.ash.drishtiplatform.rachana.internal.CoreMath.pow((v + 0.055) / 1.055, 2.4);
        }
        double x = (0.4124564 * lin[0] + 0.3575761 * lin[1] + 0.1804375 * lin[2]) / 0.95047;
        double y = 0.2126729 * lin[0] + 0.7151522 * lin[1] + 0.0721750 * lin[2];
        double z = (0.0193339 * lin[0] + 0.1191920 * lin[1] + 0.9503041 * lin[2]) / 1.08883;
        double fx = f(x);
        double fy = f(y);
        double fz = f(z);
        return new double[] {116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)};
    }

    private static double f(double t) {
        return t > 216.0 / 24389.0 ? com.ash.drishtiplatform.rachana.internal.CoreMath.pow(t, 1.0 / 3) : (24389.0 / 27.0 * t + 16) / 116;
    }
}
