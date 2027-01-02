/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;

/**
 * The names of language level 1.13, complete applications (SPEC 2.21): the contract modes and input types it adds, the field type
 * {@code rows} and the field key {@code check}, and their bounds. One list per fact; the readers, the schema and the language tables read
 * them from here.
 */
public final class AppKeys113 {

    private AppKeys113() {}

    /** The level that brings complete applications. */
    public static final String SINCE = "1.13";

    /** Whether {@code level} is 1.13 or later. */
    public static boolean at(String level) {
        return level != null && level.startsWith("1.") && PanelKind.compareLevels(level, SINCE) >= 0;
    }

    /** The contract modes level 1.13 adds (SPEC 2.21.1). */
    public static final List<String> MODES = List.of("job", "upload");

    /** The input types level 1.13 adds (SPEC 2.21.1). */
    public static final List<String> INPUT_TYPES = List.of("secret", "file", "records");

    /** The most records one request carries: the language's ceiling (SPEC 2.21.1). */
    public static final int RECORDS_CEILING = 500;

    /** The field type of line items in a form (SPEC 2.21.7). */
    public static final String ROWS = "rows";
    /** The keys a {@code rows} field takes beside the common field keys (SPEC 2.21.7). */
    public static final List<String> ROWS_KEYS = List.of("fields", "min", "max", "key", "rules");
    /** The field types a {@code rows} field may not hold (SPEC 2.21.7). */
    public static final List<String> ROWS_REFUSED_TYPES = List.of("rows", "file", "password", "code", "hidden");
    /** The most fields of one row (SPEC 2.21.7). */
    public static final int ROWS_MAX_FIELDS = 20;
    /** The most rows a {@code rows} field's {@code max} may say, and its default (SPEC 2.21.7). */
    public static final int ROWS_MAX = 200;
    /** How many rows a {@code rows} field allows when it says no {@code max}. */
    public static final int ROWS_MAX_DEFAULT = 50;

    /** A field's server check while typing (SPEC 2.21.8). */
    public static final String CHECK = "check";
    /** The keys of {@code check:}. */
    public static final List<String> CHECK_KEYS = List.of("action", "with", "every");
    /** The bounds of {@code check.every} in milliseconds, and its default. */
    public static final int CHECK_EVERY_MIN = 300;
    /** The longest wait between checks while typing, in milliseconds. */
    public static final int CHECK_EVERY_MAX = 5000;
    /** The wait between checks when {@code check.every} is left out, in milliseconds. */
    public static final int CHECK_EVERY_DEFAULT = 500;
    /** The field types that take no {@code check:}. */
    public static final List<String> CHECK_REFUSED_TYPES = List.of("password", "file", "rows", "hidden");

    /** The codes of level 1.13 (SPEC 2.21.18). */
    /** A data entry's source {@code job:} (SPEC 2.21.2) and the keys the entry takes. */
    public static final String JOB_KEY = "job";
    /** The keys of a job data entry (SPEC 2.21). */
    public static final List<String> JOB_KEYS = List.of("job", "scope", "last", "doc");
    /** Whose jobs an entry reads: the caller's own, or all the caller may see. */
    public static final List<String> JOB_SCOPES = List.of("mine", "all");
    /** The most past runs a job entry reads. */
    public static final int JOB_LAST_MAX = 50;
    /** The table name a job entry's runs are read under (a name no host table has): the prefix and the entry's name. */
    public static final String JOB_TABLE = "job:";
    /** The panel kind {@code progress}: its triggers and the effects their lists take ({@code go} only on a {@code scope: mine} entry). */
    public static final List<String> PROGRESS_TRIGGERS = List.of("done", "failed", "cancelled");
    /** The effects a {@code progress} panel's steps may run. */
    public static final List<String> PROGRESS_EFFECTS = List.of("set", "toggle", "clear", "notify", "refresh", "open", "close", "go");
    /** The most steps of a {@code progress} panel. */
    public static final int PROGRESS_MAX_STEPS = 12;
    /** The view's mark of a job dataset (contract 1.13): {@code Dataset.job}. */
    public static final String COMPILED_JOBS = "$jobs";

    /** Problem code: a job entry is not written as the language allows. */
    public static final String JOB = "RCH-2330";
    /** Problem code: what is named is not a job. */
    public static final String NOT_A_JOB = "RCH-2331";
    /** Problem code: a secret is used where it may not be. */
    public static final String SECRET = "RCH-2332";
    /** Problem code: an upload is not written as the language allows. */
    public static final String UPLOAD = "RCH-2333";
    /** Problem code: a notice is not written as the language allows. */
    public static final String NOTICE = "RCH-2334";
    /** Problem code: a bulk change is not written as the language allows. */
    public static final String BULK = "RCH-2335";
    /** Problem code: a {@code rows} field is not written as the language allows. */
    public static final String ROWS_CODE = "RCH-2336";
    /** Problem code: a field's {@code check:} is not written as the language allows. */
    public static final String CHECK_CODE = "RCH-2337";
    /** Problem code: drag and drop is not written as the language allows. */
    public static final String DRAG = "RCH-2338";
    /** Problem code: a link to another application is not written as the language allows. */
    public static final String LINK = "RCH-2339";
}
