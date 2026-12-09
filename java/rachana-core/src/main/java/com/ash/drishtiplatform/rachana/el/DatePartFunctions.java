/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * The date scalars DEL had that Rachana gains with the fold (spec/1/SPEC.md §28 2.5, rows 11, 17, 18 and 57): {@code timestamp},
 * {@code business_days_between} and {@code shift_date}. DEL's {@code round}, {@code len}, {@code date} and the date parts are Rachana's
 * one implementations in {@link NumberFunctions}, {@link TextParts} and {@link DateParts}. Each keeps its DEL entry's edge cases: null in, null out; a date is ISO text and
 * a date result ISO text; {@code week} is the ISO week; business days are the platform's calendars ({@code USNY} when none is named).
 * The engine's compiler writes the same functions in SQL, and the differential test proves the two agree value for value.
 */
public final class DatePartFunctions {

    private DatePartFunctions() {}

    /** The units of {@code shift_date}. */
    public static final Set<String> UNITS = Ordered.set("business-day", "day", "week", "month", "quarter", "year");

    /** The most business days {@code shift_date} walks: about 400 years, a bound on the work. */
    static final int MAX_BUSINESS_SHIFT = 100_000;

    static void register(Functions.Table t) {
        Calendars cals = t.calendars();
        t.fn("timestamp", 1, 1, (a, c) -> timestamp(a.get(0)));
        t.fn("business_days_between", 2, 3, (a, c) -> businessDays(cals, a)).check("business_days_between",
                args -> DateFunctions.calendarProblem(cals, Functions.literal(args, 2)));
        t.fn("shift_date", 2, 4, (a, c) -> shift(cals, a)).check("shift_date", args -> checkShift(cals, args));
    }

    /**
     * A unit of {@code shift_date} in its one spelling: {@code business_day}, as {@code intck} writes it, is read as {@code business-day}
     * (DEL's and the design's), so either spelling moves the same dates.
     */
    public static String unit(String u) {
        String x = CoreText.lower(CoreText.strip(u));
        return "business_day".equals(x) ? "business-day" : x;
    }

    private static Object timestamp(Object v) {
        String s = Args.text("timestamp", v);
        if (s == null) {
            return null;
        }
        if (Args.parseDate(s) == null) {
            throw Args.typeError("timestamp", v, "a timestamp (yyyy-mm-ddThh:mm)");
        }
        return s.trim().replace(' ', 'T');
    }

    /** The calendar of argument {@code i}: the one named, or the default when none is (null or left out). */
    private static Calendars.Calendar calendar(Calendars cals, String fn, List<Object> a, int i) {
        List<Object> given = a.size() > i && !Values.isNull(a.get(i)) ? a : List.of();
        return DateFunctions.calendar(cals, fn, given.isEmpty() ? List.of() : given, i);
    }

    /**
     * {@code business_days_between(a, b, [calendar])}: the business days after a up to and including b (negative when b is before a),
     * as DEL counted them: weekdays less the calendar's holidays.
     */
    private static Object businessDays(Calendars cals, List<Object> a) {
        LocalDate x = Args.date("business_days_between", a.get(0));
        LocalDate y = Args.date("business_days_between", a.get(1));
        Calendars.Calendar cal = calendar(cals, "business_days_between", a, 2);
        if (x == null || y == null) {
            return null;
        }
        boolean back = y.isBefore(x);
        LocalDate from = back ? y : x;
        LocalDate to = back ? x : y;
        long n = 0;
        for (LocalDate d = from.plusDays(1); !d.isAfter(to); d = d.plusDays(1)) {
            if (cal.isBusinessDay(d)) {
                n++;
            }
        }
        return back ? -n : n;
    }

    /** {@code shift_date(d, n, [unit], [calendar])}: d moved by n units; business days skip weekends and the calendar's holidays. */
    private static Object shift(Calendars cals, List<Object> a) {
        LocalDate d = Args.date("shift_date", a.get(0));
        Integer n = Args.whole("shift_date", a.get(1));
        String unit = a.size() > 2 && !Values.isNull(a.get(2)) ? unit(Args.text("shift_date", a.get(2))) : "business-day";
        if (!UNITS.contains(unit)) {
            throw Args.error("shift_date", "unit is one of " + new java.util.TreeSet<>(UNITS) + ", not '" + unit + "'");
        }
        if (a.size() > 3 && !Values.isNull(a.get(3)) && !"business-day".equals(unit)) {
            throw Args.error("shift_date", "a calendar moves only 'business_day' or 'business-day', not '" + unit + "'");
        }
        if (d == null || n == null) {
            return null;
        }
        if ("business-day".equals(unit) && Math.abs(n) > MAX_BUSINESS_SHIFT) {
            throw Args.error("shift_date", "moves at most " + MAX_BUSINESS_SHIFT + " business days");
        }
        try {
            return Args.out(shift(d, n, unit, "business-day".equals(unit) ? calendar(cals, "shift_date", a, 3) : null));
        } catch (java.time.DateTimeException e) {
            throw Args.error("shift_date", "the date falls outside the calendar's years");
        }
    }

    /** A date moved by {@code n} units (business days on the calendar: holidays and weekends skipped). */
    public static LocalDate shift(LocalDate d, int n, String unit, Calendars.Calendar cal) {
        return switch (unit) {
            case "day" -> d.plusDays(n);
            case "week" -> d.plusWeeks(n);
            case "month" -> d.plusMonths(n);
            case "quarter" -> d.plusMonths(3L * n);
            case "year" -> d.plusYears(n);
            default -> {
                LocalDate x = d;
                for (int i = 0; i < Math.abs(n); i++) {
                    x = n < 0 ? cal.previous(x) : cal.next(x);
                }
                yield x;
            }
        };
    }

    private static String checkShift(Calendars cals, List<Expr> args) {
        List<String> problems = new ArrayList<>();
        if (Functions.literal(args, 2) instanceof String u && !UNITS.contains(unit(u))) {
            problems.add("unit is one of " + new java.util.TreeSet<>(UNITS) + ", not '" + u + "'");
        }
        String cal = DateFunctions.calendarProblem(cals, Functions.literal(args, 3));
        if (cal != null) {
            problems.add(cal);
        }
        return problems.isEmpty() ? null : String.join("; ", problems);
    }
}
