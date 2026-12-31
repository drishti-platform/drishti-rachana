/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.DataEntry;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * Reads a Sutra's {@code data:} block (SPEC 2.4, decision D10; language level 1.1). Codes: {@code RCH-2073} an entry that does not have
 * exactly one of {@code table}, {@code url}, {@code rows}, {@code record}, or a bad name; {@code RCH-2072} a live entry without a key;
 * {@code RCH-2011} an unknown key in an entry; {@code RCH-2012} a value of the wrong type.
 */
final class DataReader {

    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern TABLE = Pattern.compile("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*");
    private static final List<String> FORMS = List.of("table", "url", "rows", "record");
    private static final List<String> COMMON = List.of("key", "fields", "as", "where", "limit", "refresh", "live", "mode", "format", "path", "as-of", "steps");
    private static final Set<String> FORMATS = Ordered.set("json", "csv", "ndjson", "arrow");
    private static final Set<String> MODES = Ordered.set("auto", "client", "server");

    private final String file;
    private final List<SutraProblem> problems;
    private final com.ash.drishtiplatform.rachana.profile.Grammar grammar;
    /** The what-if entries read (language level 1.10), by name. */
    final Map<String, WhatIfReader.WhatIf> whatIfs = new java.util.LinkedHashMap<>();

    DataReader(String file, List<SutraProblem> problems, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        this.file = file;
        this.problems = problems;
        this.grammar = grammar;
    }

    /** The entries in the order written; empty when there is no block or it cannot be read. */
    List<DataEntry> read(PNode n) {
        List<DataEntry> out = new ArrayList<>();
        if (n == null || n.value() == null) {
            return out;
        }
        if (!n.isMap()) {
            problem("RCH-2012", "'data' must be a mapping of name to source ({ table }, { url }, { rows }, { record } or an address)", n);
            return out;
        }
        n.map().forEach((name, v) -> {
            DataEntry e = entry(name, v);
            if (e != null) {
                out.add(e);
            }
        });
        return out;
    }

    private DataEntry entry(String name, PNode n) {
        if (!NAME.matcher(name).matches()) {
            problem("RCH-2073", "data name '" + name + "' must be a name read as $." + name + ": letters, digits and _, not starting with a digit", n);
            return null;
        }
        SourceLocation at = new SourceLocation(file, n.line(), n.column());
        if (n.isScalar() && n.value() instanceof String s) {                   // text: shorthand for { url }
            return new DataEntry(name, DataEntry.Form.URL, null, s, null, null, null, null, null, null, null, null, null, false, null, null, at);
        }
        if (!n.isMap()) {
            problem("RCH-2073", "data '" + name + "' must be an address or a mapping with one of table, url, rows, record", n);
            return null;
        }
        Map<String, PNode> m = n.map();
        if (m.containsKey(com.ash.drishtiplatform.rachana.model.AppKeys113.JOB_KEY)) {        // level 1.13 (SPEC 2.21.2): the runs of a job
            AppPage page = AppPage.current();
            if (!com.ash.drishtiplatform.rachana.model.AppKeys113.at(grammar.level())) {
                problem("RCH-2008", "job of data '" + name + "' needs Rachana " + com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE + "; "
                        + grammar.levelWords(com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE), m.get(com.ash.drishtiplatform.rachana.model.AppKeys113.JOB_KEY));
                return null;
            }
            if (page == null || !page.member()) {
                problem("RCH-2155", "a job entry names an action contract: it sits only in a page of an application (app:)", n);
                return null;
            }
            Jobs113.Job j = Jobs113.entry(page, name, n);
            if (j == null) {
                page.refusedJobs.add(name);
                return null;
            }
            page.jobs.put(name, j);
            return new DataEntry(name, DataEntry.Form.TABLE, com.ash.drishtiplatform.rachana.model.AppKeys113.JOB_TABLE + name, null, null, null, null, null,
                    List.of("id"), null, null, j.last(), null, false, null, null, null, null, null, at);
        }
        if (m.containsKey(com.ash.drishtiplatform.rachana.model.AppKeys.WHAT_IF)) {         // level 1.10 (SPEC 2.18.8): computed from the reader's inputs
            if (!com.ash.drishtiplatform.rachana.model.AppKeys.at(grammar.level()) || AppPage.current() == null) {
                problem("RCH-2008", "what-if of data '" + name + "' needs Rachana " + com.ash.drishtiplatform.rachana.model.AppKeys.SINCE + "; "
                        + grammar.levelWords(com.ash.drishtiplatform.rachana.model.AppKeys.SINCE), m.get(com.ash.drishtiplatform.rachana.model.AppKeys.WHAT_IF));
                return null;
            }
            WhatIfReader.WhatIf w = WhatIfReader.read(AppPage.current(), name, n);
            if (w == null) {
                return null;
            }
            whatIfs.put(name, w);
            boolean record = "record".equals(w.as());
            return new DataEntry(name, record ? DataEntry.Form.RECORD : DataEntry.Form.ROWS, null, null, null, null, record ? null : List.of(),
                    record ? Map.of() : null, List.of(), w.as(), null, null, null, false, null, null, null, null, null, at);
        }
        int before = problems.size();
        m.forEach((k, v) -> {
            if (!FORMS.contains(k) && !COMMON.contains(k)) {
                problem("RCH-2011", "unknown key '" + k + "' in data '" + name + "'; expected one of " + String.join(", ", FORMS) + ", then "
                        + String.join(", ", COMMON), v);
            }
        });
        List<String> forms = FORMS.stream().filter(m::containsKey).toList();
        if (forms.size() != 1) {
            problem("RCH-2073", "data '" + name + "' must have exactly one of table, url, rows, record" + (forms.isEmpty() ? "" : "; it has "
                    + String.join(", ", forms)), n);
            return null;
        }
        String table = null, url = null;
        List<Object> rows = null;
        Map<String, Object> record = null;
        DataEntry.Form form = switch (forms.get(0)) { case "table" -> DataEntry.Form.TABLE; case "url" -> DataEntry.Form.URL; case "rows" -> DataEntry.Form.ROWS; default -> DataEntry.Form.RECORD; };
        PNode src = m.get(forms.get(0));
        switch (form) {
            case TABLE -> {
                table = src.value() instanceof String s ? s : null;
                if (table == null || table.length() > 128 || !TABLE.matcher(table).matches()) {
                    problem("RCH-2073", "table of data '" + name + "' must be a table name (letters, digits, _ and -, dots between parts, at most 128)", src);
                }
            }
            case URL -> {
                url = src.value() instanceof String s && !s.isBlank() ? s : null;
                if (url == null) {
                    problem("RCH-2012", "url of data '" + name + "' must be an address (text)", src);
                }
            }
            case ROWS -> {
                if (!src.isList() || !src.list().stream().allMatch(PNode::isMap)) {
                    problem("RCH-2012", "rows of data '" + name + "' must be a list of mappings", src);
                } else {
                    rows = new ArrayList<>();
                    for (PNode r : src.list()) {
                        rows.add(r.plain());
                    }
                }
            }
            case RECORD -> {
                if (!src.isMap()) {
                    problem("RCH-2012", "record of data '" + name + "' must be a mapping", src);
                } else {
                    record = plainMap(src);
                }
            }
        }
        List<String> key = key(m.get("key"), name);
        String as = choice(m.get("as"), Ordered.set("rows", "record"), "as", name);
        String mode = choice(m.get("mode"), MODES, "mode", name);
        String format = choice(m.get("format"), FORMATS, "format", name);
        String where = text(m.get("where"), "where", name);
        String path = text(m.get("path"), "path", name);
        Integer limit = null;
        PNode l = m.get("limit");
        if (l != null) {
            if (l.value() instanceof Long x && x > 0 && x <= Integer.MAX_VALUE) {
                limit = x.intValue();
            } else {
                problem("RCH-2012", "limit of data '" + name + "' must be a whole number above 0", l);
            }
        }
        Double refresh = null;
        PNode r = m.get("refresh");
        if (r != null) {
            Double seconds = r.value() instanceof Long x ? Double.valueOf(x) : r.value() instanceof Double x ? x : null;
            if (seconds != null && seconds > 0) {
                refresh = seconds;
            } else {
                problem("RCH-2012", "refresh of data '" + name + "' must be a number of seconds above 0", r);
            }
        }
        boolean live = false;
        com.ash.drishtiplatform.rachana.model.LiveOptions liveOptions = null;
        PNode lv = m.get("live");
        if (lv != null) {
            if (lv.value() instanceof Boolean b) {
                live = b;
            } else if (lv.isMap()) {
                liveOptions = liveOptions(lv, name);
                live = liveOptions != null;
            } else {
                problem("RCH-2012", "live of data '" + name + "' must be true or false" + (grammar.level() == null || SutraBlocks.atLeast(grammar.level(), "1.5")
                        ? ", or a mapping of { every, flash, tail, stale-after }" : ""), lv);
            }
        }
        if (live && key.isEmpty()) {
            problem("RCH-2072", "data '" + name + "' is live but has no key: a live table is patched by key (add key: [field, ...])", lv);
        }
        if (live && form != DataEntry.Form.TABLE) {
            problem("RCH-2073", "only a table can be live: data '" + name + "' is " + forms.get(0), lv);
        }
        String asOf = asOf(m.get("as-of"), name);
        List<Map<String, Object>> steps = steps(m.get("steps"), name, form, live, mode);
        Map<String, Object> fields = null;
        PNode f = m.get("fields");
        if (f != null) {
            if (!f.isMap()) {
                problem("RCH-2012", "fields of data '" + name + "' must be a mapping of field name to { type, label?, fmt? }", f);
            } else {
                fields = plainMap(f);
            }
        }
        if (problems.size() > before) {
            return null;
        }
        return new DataEntry(name, form, table, url, format, path, rows, record, key, as, where, limit, refresh, live, mode, fields, liveOptions, asOf, steps, at);
    }

    /**
     * The page clock an entry follows (language level 1.7, SPEC 2.15): {@code follow} (read again at each step of the page's clock), {@code fixed} (stays
     * where it is written), or a date {@code YYYY-MM-DD} (pinned to it). Below 1.7 it is {@code RCH-2008}; any other word {@code RCH-2012}; null when
     * not written or wrong.
     */
    private String asOf(PNode n, String name) {
        if (n == null) {
            return null;
        }
        if (grammar.level() != null && !SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
            problem("RCH-2008", "as-of of data '" + name + "' needs Rachana " + com.ash.drishtiplatform.rachana.model.Interact.SINCE + "; "
                    + grammar.levelWords(com.ash.drishtiplatform.rachana.model.Interact.SINCE), n);
            return null;
        }
        String w = n.value() instanceof String t ? t : null;
        if (w != null && (com.ash.drishtiplatform.rachana.model.Interact.CLOCKS.contains(w) || realDate(w))) {
            return w;
        }
        problem("RCH-2012", "as-of of data '" + name + "' is follow (read again at each step of the page's clock), fixed, or a date such as 2026-12-01, not '" + n.text() + "'", n);
        return null;
    }

    /** Language level the entry's {@code steps} come in. */
    static final String STEPS_SINCE = "1.8";

    /**
     * The table steps of an entry (language level 1.8, SPEC 2.16.6). Below 1.8 it is {@code RCH-2008}; {@code RCH-2023} on an entry that is not a plain
     * {@code table} entry the host can run steps over (a url, rows or a record, a live entry, {@code mode: client}); the steps' own shape is
     * {@link StepsReader}'s. Null when not written or wrong.
     */
    private List<Map<String, Object>> steps(PNode n, String name, DataEntry.Form form, boolean live, String mode) {
        if (n == null) {
            return null;
        }
        if (grammar.level() != null && !SutraBlocks.atLeast(grammar.level(), STEPS_SINCE)) {
            problem("RCH-2008", "steps of data '" + name + "' needs Rachana " + STEPS_SINCE + "; " + grammar.levelWords(STEPS_SINCE), n);
            return null;
        }
        int before = problems.size();
        if (form != DataEntry.Form.TABLE) {
            problem("RCH-2023", "steps run on the host: data '" + name + "' needs a table entry, not " + form.name().toLowerCase(java.util.Locale.ROOT), n);
        }
        if (live) {
            problem("RCH-2023", "a live entry takes no steps in this release (data '" + name + "')", n);
        }
        if ("client".equals(mode)) {
            problem("RCH-2023", "steps run on the host, so data '" + name + "' cannot be mode: client", n);
        }
        List<Map<String, Object>> out = new StepsReader(file, problems, name).read(n);
        return problems.size() > before ? null : out;
    }

    private static boolean realDate(String w) {
        if (!com.ash.drishtiplatform.rachana.model.Interact.DATE.matcher(w).matches()) {
            return false;
        }
        try {
            return java.time.LocalDate.parse(w).toString().equals(w);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private List<String> key(PNode k, String name) {
        List<String> out = new ArrayList<>();
        if (k == null) {
            return out;
        }
        if (k.value() instanceof String s) {
            out.add(s);
        } else if (k.isList() && k.list().stream().allMatch(x -> x.value() instanceof String)) {
            k.list().forEach(x -> out.add((String) x.value()));
        } else {
            problem("RCH-2012", "key of data '" + name + "' must be a field name or a list of field names", k);
        }
        return out;
    }

    private String choice(PNode n, Set<String> allowed, String what, String name) {
        if (n == null) {
            return null;
        }
        if (n.value() instanceof String s && allowed.contains(s)) {
            return s;
        }
        problem("RCH-2012", what + " of data '" + name + "' must be one of " + String.join(", ", new java.util.TreeSet<>(allowed)), n);
        return null;
    }

    private String text(PNode n, String what, String name) {
        if (n == null) {
            return null;
        }
        if (n.value() instanceof String s) {
            return s;
        }
        problem("RCH-2012", what + " of data '" + name + "' must be text", n);
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> plainMap(PNode n) {
        Object p = n.plain();
        return p instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
    }

    /**
     * The {@code live} mapping of level 1.5 (SPEC 2.13.1): {@code every}, {@code stale-after} (a duration: {@code 500ms}, {@code 30s}, {@code 5m},
     * {@code 1h}), {@code flash} ({@code changes} or {@code none}) and {@code tail} (a whole number of rows). Below level 1.5 it is {@code RCH-2008};
     * an unknown key is {@code RCH-2011}, a bad value {@code RCH-2012}. Null when anything is wrong.
     */
    private com.ash.drishtiplatform.rachana.model.LiveOptions liveOptions(PNode lv, String name) {
        if (grammar.level() != null && !SutraBlocks.atLeast(grammar.level(), "1.5")) {
            problem("RCH-2008", "a live mapping on data '" + name + "' needs Rachana 1.5; " + grammar.levelWords("1.5"), lv);
            return null;
        }
        int before = problems.size();
        Long every = null, stale = null;
        String flash = null;
        Integer tail = null;
        for (Map.Entry<String, PNode> e : lv.map().entrySet()) {
            PNode v = e.getValue();
            switch (e.getKey()) {
                case com.ash.drishtiplatform.rachana.model.LiveOptions.EVERY, com.ash.drishtiplatform.rachana.model.LiveOptions.STALE_AFTER -> {
                    long ms = v.value() instanceof String t ? com.ash.drishtiplatform.rachana.model.LiveOptions.millis(t) : -1;
                    if (ms < 0) {
                        problem("RCH-2012", e.getKey() + " of live data '" + name + "' must be a duration above 0 such as 500ms, 30s, 5m or 1h", v);
                    } else if (e.getKey().equals(com.ash.drishtiplatform.rachana.model.LiveOptions.EVERY)) {
                        every = ms;
                    } else {
                        stale = ms;
                    }
                }
                case com.ash.drishtiplatform.rachana.model.LiveOptions.FLASH -> {
                    if (v.value() instanceof String t && com.ash.drishtiplatform.rachana.model.LiveOptions.FLASHES.contains(t)) {
                        flash = t;
                    } else {
                        problem("RCH-2012", "flash of live data '" + name + "' must be " + String.join(" or ", com.ash.drishtiplatform.rachana.model.LiveOptions.FLASHES), v);
                    }
                }
                case com.ash.drishtiplatform.rachana.model.LiveOptions.TAIL -> {
                    if (v.value() instanceof Long x && x > 0 && x <= com.ash.drishtiplatform.rachana.model.LiveOptions.MAX_TAIL) {
                        tail = x.intValue();
                    } else {
                        problem("RCH-2012", "tail of live data '" + name + "' must be a whole number of rows from 1 to " + com.ash.drishtiplatform.rachana.model.LiveOptions.MAX_TAIL, v);
                    }
                }
                default -> problem("RCH-2011", "unknown key '" + e.getKey() + "' in live of data '" + name + "'; expected one of every, flash, tail, stale-after", v);
            }
        }
        return problems.size() > before ? null : new com.ash.drishtiplatform.rachana.model.LiveOptions(every, flash, tail, stale);
    }

    private void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, message, new SourceLocation(file, at == null ? 0 : at.line(), at == null ? 0 : at.column())));
    }
}
