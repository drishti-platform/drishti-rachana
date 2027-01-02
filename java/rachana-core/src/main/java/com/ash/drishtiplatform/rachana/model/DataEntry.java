/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;

/**
 * One entry of a Sutra's {@code data:} block (SPEC 2.4, decision D10; language level 1.1): a name that becomes a field of {@code $},
 * and where its value comes from. Exactly one of {@code table}, {@code url}, {@code rows}, {@code record} is set ({@link #form}).
 *
 * @param name the field of {@code $} ({@code sales} is read as {@code $.sales})
 * @param form where the value comes from
 * @param table the host table's name (Data Protocol), for {@link Form#TABLE}
 * @param url the address read whole, for {@link Form#URL}; checked against the host's allow-list, never built by an expression
 * @param format {@code json}, {@code csv}, {@code ndjson} or {@code arrow} for a url (null: from the extension)
 * @param path where the rows are inside a wrapped JSON answer (a url), or null
 * @param rows the rows written in the file (plain values), for {@link Form#ROWS}
 * @param record the record written in the file (plain values), for {@link Form#RECORD}
 * @param key the fields that identify a row, in key order (empty: none)
 * @param as {@code rows} or {@code record} (null: rows, but a {@code record:} entry)
 * @param where a row condition over {@code @} (may read controls), or null
 * @param limit the most rows read, or null
 * @param refresh seconds between re-reads, or null
 * @param live whether the entry follows the table's change stream (needs a key)
 * @param mode {@code auto}, {@code client} or {@code server}
 * @param fields declared field types {@code {name: {type, label?, fmt?}}} (plain values), empty when none
 * @param liveOptions how the live entry is shown (language 1.5, SPEC 2.13.1), or null: {@code live: true}, or the mapping not written
 * @param asOf the page clock the entry follows (language 1.7, SPEC 2.15): {@code follow}, {@code fixed} or a date; null: not written
 * @param steps the table steps the host runs over the entry's rows (language 1.8, SPEC 2.16.6): each a one-key mapping, plain values; null: not written
 * @param location where the entry is written
 */
public record DataEntry(String name, Form form, String table, String url, String format, String path, List<Object> rows,
        Map<String, Object> record, List<String> key, String as, String where, Integer limit, Double refresh, boolean live, String mode,
        Map<String, Object> fields, LiveOptions liveOptions, String asOf, List<Map<String, Object>> steps, SourceLocation location) {

    /** An entry without the table steps of language level 1.8. */
    public DataEntry(String name, Form form, String table, String url, String format, String path, List<Object> rows,
            Map<String, Object> record, List<String> key, String as, String where, Integer limit, Double refresh, boolean live, String mode,
            Map<String, Object> fields, LiveOptions liveOptions, String asOf, SourceLocation location) {
        this(name, form, table, url, format, path, rows, record, key, as, where, limit, refresh, live, mode, fields, liveOptions, asOf, null, location);
    }

    /** An entry without the page clock of language level 1.7. */
    public DataEntry(String name, Form form, String table, String url, String format, String path, List<Object> rows,
            Map<String, Object> record, List<String> key, String as, String where, Integer limit, Double refresh, boolean live, String mode,
            Map<String, Object> fields, LiveOptions liveOptions, SourceLocation location) {
        this(name, form, table, url, format, path, rows, record, key, as, where, limit, refresh, live, mode, fields, liveOptions, null, location);
    }

    /** An entry without the live mapping of language level 1.5. */
    public DataEntry(String name, Form form, String table, String url, String format, String path, List<Object> rows, Map<String, Object> record,
            List<String> key, String as, String where, Integer limit, Double refresh, boolean live, String mode, Map<String, Object> fields,
            SourceLocation location) {
        this(name, form, table, url, format, path, rows, record, key, as, where, limit, refresh, live, mode, fields, null, null, location);
    }

    /** The key a Sutra writes the block under. */
    public static final String KEY = "data";

    /** Where an entry's value comes from: exactly one per entry. */
    public enum Form {
        /** A host table. */
        TABLE,
        /** An address read whole. */
        URL,
        /** Rows written in the Sutra. */
        ROWS,
        /** One record written in the Sutra. */
        RECORD
    }

    /** Copies the rows and key; no declared fields when null. */
    public DataEntry {
        rows = rows == null ? null : List.copyOf(rows);
        key = key == null ? List.of() : List.copyOf(key);
        fields = fields == null ? Map.of() : fields;
        mode = mode == null ? "auto" : mode;
        steps = steps == null ? null : List.copyOf(steps);
    }

    /** Whether the entry is one record (an object in {@code $}) rather than a list of rows. */
    public boolean isRecord() {
        return as != null ? "record".equals(as) : form == Form.RECORD;
    }
}
