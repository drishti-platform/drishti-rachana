/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.format;

import com.ash.drishtiplatform.rachana.internal.NumberText;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.Link;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.internal.DateText;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * One named format. Immutable and thread-safe (no shared {@code DecimalFormat}).
 *
 * @param type {@code number}, {@code percent}, {@code compact}, {@code date} or {@code text}
 * @param decimals fraction digits
 * @param grouping insert thousands separators
 * @param sign {@code auto} (minus only) or {@code always} (plus for positives)
 * @param scale multiplier applied first (100 for percent of a fraction)
 * @param suffix appended text (for example {@code %})
 * @param pattern date pattern for {@code date}
 * @param maxDecimals language 1.7: the most fraction digits; {@code decimals} is then the fewest (a figure is rounded half up to {@code maxDecimals} and its
 *     trailing zeros dropped down to {@code decimals}); not above {@code decimals} (the default): exactly {@code decimals}
 * @param scaleUpTo language 1.7: when above 0 the {@code scale} applies only to a figure whose absolute value is at most this ({@code pct}: 0.425 is 42.5 %,
 *     a 12.5 is already a percent); 0 (the default): always
 */
public record FormatSpec(String type, int decimals, boolean grouping, String sign, double scale, String suffix, String pattern, int maxDecimals, double scaleUpTo) {

    /** A format of language 1.6 and before: exactly {@code decimals} digits, the scale always. */
    public FormatSpec(String type, int decimals, boolean grouping, String sign, double scale, String suffix, String pattern) {
        this(type, decimals, grouping, sign, scale, suffix, pattern, decimals, 0);
    }

    static final char MINUS = '−';

    /** The value as this format writes it; empty for an empty value, the value's text when it does not fit the format. */
    public String format(Object value) {
        Object v = Values.simplify(value);
        if (v == null) {
            return "";
        }
        if (v instanceof Link l) {
            return l.display();
        }
        if (Values.masked(v)) {
            return Node.MASK;                 // a masked value reads as the mask in every format
        }
        return switch (type) {
            case "date" -> date(Values.text(v));
            case "text" -> Values.text(v);
            case "compact" -> compact(Values.number(v));
            default -> {
                double d = Values.number(v);
                yield Double.isNaN(d) ? Values.text(v) : number(scaleUpTo > 0 && Math.abs(d) > scaleUpTo ? d : d * scale) + (suffix == null ? "" : suffix);
            }
        };
    }

    private String number(double d) {
        BigDecimal b = NumberText.decimal(Math.abs(d)).setScale(Math.max(decimals, maxDecimals), RoundingMode.HALF_UP);
        if (maxDecimals > decimals) {                                      // language 1.7: up to maxDecimals, no trailing zero below decimals
            BigDecimal t = b.stripTrailingZeros();
            b = t.scale() < decimals ? t.setScale(decimals, RoundingMode.UNNECESSARY) : t;
        }
        String digits = b.toPlainString();
        if (grouping) {
            digits = group(digits);
        }
        boolean zero = b.signum() == 0;
        if (d < 0 && !zero) {
            return MINUS + digits;
        }
        return "always".equals(sign) && !zero ? "+" + digits : digits;
    }

    static String group(String plain) {
        return NumberText.group(plain);
    }

    private String compact(double d) {
        if (Double.isNaN(d)) {
            return "";
        }
        double a = Math.abs(d);
        String unit;
        double v;
        if (a >= 1e9) {
            unit = "bn";
            v = d / 1e9;
        } else if (a >= 1e6) {
            unit = "m";
            v = d / 1e6;
        } else if (a >= 1e3) {
            unit = "k";
            v = d / 1e3;
        } else {
            unit = "";
            v = d;
        }
        return number(v) + unit;
    }

    private String date(String iso) {
        if (pattern == null || pattern.equals("yyyy-MM-dd") || iso.length() < 10) {
            return iso;
        }
        try {
            String text = DateText.format(LocalDate.parse(iso.substring(0, 10)), pattern);
            return text == null ? iso : text;
        } catch (RuntimeException e) {
            return iso;
        }
    }
}
