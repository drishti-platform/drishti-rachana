/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.agg;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import com.ash.drishtiplatform.rachana.internal.NumberText;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * {@code first(x by o)} and {@code last(x by o)}: the value {@code x} of the row with the smallest ({@code first}) or the largest
 * ({@code last}) order value {@code o} in the group. A group has no order of its own, so the order is always written: the function takes
 * two inputs, the value then the order field, and a call without the order is refused in words ({@link #refusal}).
 * <ul>
 *   <li><b>Order values</b> are numbers or text: number-like text counts as a number, anything else is text, compared by code point
 *       (ISO dates and timestamps sort right as text). A number sorts before text when a group holds both.</li>
 *   <li><b>Nulls:</b> a row whose order value or whose value is null is ignored (as SQL's {@code arg_min} does). A group with no such
 *       row has no figure.</li>
 *   <li><b>Ties:</b> two rows with the same order value give the <b>smaller value</b>, for {@code first} and for {@code last}, so the
 *       answer never depends on the row order, on how the rows were split into parts, or on which route computed it.</li>
 * </ul>
 * Mergeable: the state is the winning (order, value) pair. SQL form: {@code min}/{@code max} of the order and {@code arg_min}/{@code arg_max}
 * over the pair {@code (o, v)} (for {@code last}, {@code (o, -v)}, which yields the smaller value on ties), the same answers as the rows.
 */
public final class OrderedPick implements SqlAggregate<Object> {

    /** The refusal for a call of {@code name} with no order field. */
    public static String refusal(String name) {
        return name + " needs an order, a group has none of its own: write it with by, " + name + "(MTM by TRADE_DATE)";
    }

    private final boolean last;

    public OrderedPick(boolean last) {
        this.last = last;
    }

    /** The winning row: its order value (a Double or a String) and its value. */
    private record Pick(Comparable<?> key, double value) {}

    @Override
    public String name() {
        return last ? "last" : "first";
    }

    @Override
    public Kind kind() {
        return Kind.MERGEABLE;
    }

    @Override
    public int inputs() {
        return 2;
    }

    /** Both inputs come as given (a date is text); the value is read as a number, the order as a number or text. */
    @Override
    public boolean numeric() {
        return false;
    }

    @Override
    public Object start() {
        return null;
    }

    @Override
    public Object add(Object s, Batch b) {
        Pick best = (Pick) s;
        double[] v = b.num(0);
        for (int i = 0; i < b.rows(); i++) {
            Comparable<?> k = key(b.columns()[1], i);
            if (k != null && !Double.isNaN(v[i])) {
                best = better(best, new Pick(k, v[i]));
            }
        }
        return best;
    }

    private static Comparable<?> key(Object column, int i) {
        if (column instanceof double[] d) {
            return Double.isNaN(d[i]) ? null : (Comparable<?>) d[i];
        }
        String t = ((String[]) column)[i];
        if (t == null || t.isBlank()) {
            return null;
        }
        try {
            double x = NumberText.parse(CoreText.strip(t));
            return Double.isNaN(x) ? null : (Comparable<?>) x;
        } catch (NumberFormatException e) {
            return t;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compare(Comparable<?> a, Comparable<?> b) {
        if (a instanceof Double && b instanceof String) {
            return -1;
        }
        if (a instanceof String && b instanceof Double) {
            return 1;
        }
        return ((Comparable) a).compareTo(b);
    }

    /** The winner of two picks: the earlier (first) or later (last) order, the smaller value on equal orders. */
    private Pick better(Pick a, Pick b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        int c = compare(a.key(), b.key());
        if (c == 0) {
            return a.value() <= b.value() ? a : b;
        }
        return (last ? c > 0 : c < 0) ? a : b;
    }

    @Override
    public Object merge(Object a, Object b) {
        return better((Pick) a, (Pick) b);
    }

    @Override
    public Double finish(Object s) {
        return s == null ? null : ((Pick) s).value();
    }

    @Override
    public String emptyNote() {
        return "no row with both a value and an order";
    }

    @Override
    public byte[] encode(Object s) {
        if (s == null) {
            return new byte[] {0};
        }
        Pick p = (Pick) s;
        if (p.key() instanceof Double d) {
            return ByteBuffer.allocate(18).put((byte) 1).put((byte) 0).putDouble(p.value()).putDouble(d).array();
        }
        byte[] t = ((String) p.key()).getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(14 + t.length).put((byte) 1).put((byte) 1).putDouble(p.value()).putInt(t.length).put(t).array();
    }

    @Override
    public Object decode(byte[] bytes) {
        if (bytes[0] == 0) {
            return null;
        }
        ByteBuffer bb = ByteBuffer.wrap(bytes);
        bb.get();
        boolean text = bb.get() == 1;
        double v = bb.getDouble();
        if (!text) {
            return new Pick(bb.getDouble(), v);
        }
        byte[] t = new byte[bb.getInt()];
        bb.get(t);
        return new Pick(new String(t, StandardCharsets.UTF_8), v);
    }

    @Override
    public long bytes(Object s) {
        return s == null ? 16 : 48 + (((Pick) s).key() instanceof String t ? t.length() : 0);
    }

    /** The order of the SQL pair for {@code first}: (o, v); for {@code last}: (o, -v), so the larger pair is the smaller value. */
    @Override
    public List<String> sqlState(List<String> in) {
        String v = "TRY_CAST(" + in.get(0) + " AS DOUBLE)";
        String o = "(" + in.get(1) + ")";
        String ok = "CASE WHEN " + o + " IS NULL OR " + v + " IS NULL THEN NULL ELSE ";
        String key = "CASE WHEN " + v + " IS NULL THEN NULL ELSE " + o + " END";
        return last
                ? List.of("max(" + key + ")", "arg_max(" + v + ", " + ok + "{'o': " + o + ", 'v': -" + v + "} END)")
                : List.of("min(" + key + ")", "arg_min(" + v + ", " + ok + "{'o': " + o + ", 'v': " + v + "} END)");
    }

    @Override
    public Object fromSql(Object[] parts) {
        if (parts[0] == null || parts[1] == null) {
            return null;
        }
        Comparable<?> k = parts[0] instanceof Number n ? (Comparable<?>) NumberText.toDouble(n) : parts[0].toString();
        return new Pick(k, NumberText.toDouble((Number) parts[1]));
    }
}
