/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.server;

import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import com.ash.drishtiplatform.rachana.parse.YamlSyntaxException;
import com.ash.drishtiplatform.rachana.table.LiveTableSpec;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * The server's one configuration file ({@code rachana-server.yaml}; every key in {@code rachana-server.example.yaml}), read and checked
 * whole: every problem is reported at once, an unknown key is a problem, and nothing starts on a configuration with problems.
 *
 * <p><b>Paths are explicit</b>: each is absolute, or starts with {@code ${config}} (the folder of this file) or {@code ${project}} (the
 * project folder); a bare relative path is refused, so where a file is read from never depends on the working folder. Resolved paths are
 * printed at start. <b>Secrets</b> are never written in the file: a password or a header value is named by an environment variable
 * ({@code password-env}) or a file ({@code password-file}), and {@link #toString()} of every part leaves them out.
 */
public final class ServerConfig {

    /** The file's {@code rachana-server:} version this reader knows. */
    public static final long VERSION = 1;

    /** A configuration that cannot be used: every problem, each naming its key. */
    public static final class Invalid extends Exception {
        private final List<String> problems;

        /** A configuration refused, with every problem found. */
        public Invalid(List<String> problems) {
            super(String.join("\n", problems), null, false, false);
            this.problems = List.copyOf(problems);
        }

        /** Every problem, in the order found. */
        public List<String> problems() {
            return problems;
        }
    }

    /** How a caller is known: nobody (loopback only), a users file, or a header a trusted reverse proxy sets. */
    public enum AuthMode {
        /** No sign-in: every caller is anonymous. */
        NONE,
        /** Sign-in against the users file. */
        USERS,
        /** The caller is named by a header set by a trusted proxy. */
        HEADER
    }

    /** Where and how the server listens. */
    public record Http(String bind, int port, List<String> origins, boolean cookieSecure, long sessionIdleMs, long sessionMaxMs, int maxBody) {}

    /** The project folder: {@code sutras/}, {@code rachana_libs/}, {@code static/}. */
    public record Project(Path dir, String level, boolean watch) {}

    /** A JDBC connection: never written with its password ({@code toString}). */
    public record Jdbc(String url, String user, String passwordEnv, Path passwordFile, boolean readOnly) {
        @Override
        public String toString() {
            return "jdbc " + Redact.url(url) + (user == null ? "" : " as " + user) + (readOnly ? " (read-only)" : " (read-write)");
        }
    }

    /** A REST JSON source: the address, where the rows are in the answer, and headers (values from the environment). */
    public record Rest(URI url, String path, Map<String, String> headers, Map<String, String> headerEnv) {
        @Override
        public String toString() {
            return "rest " + Redact.url(url.toString()) + (path == null ? "" : " " + path);
        }
    }

    /**
     * One table: exactly one of {@code file}, {@code jdbc} (with {@code query} and its named {@code params}) or {@code rest}; the key; how
     * often it is read again ({@code refreshMs}, 0: never); declared columns (each a map of the protocol's column fields) or none (inferred
     * from the first read).
     */
    public record Table(String name, String title, List<String> key, Path file, Jdbc jdbc, String query, Map<String, Object> params,
            Rest rest, long refreshMs, long timeoutMs, int maxRows, List<Map<String, Object>> columns, String where) {

        /** Where a table's rows come from, in words. */
        public String source() {
            return file != null ? "file " + file : jdbc != null ? jdbc.toString() : String.valueOf(rest);
        }
    }

    /** Who may read a table: the roles ({@code read}; empty: every signed-in caller) and, per column, the roles that see it unmasked. */
    public record TableAccess(List<String> read, Map<String, List<String>> unmask) {}

    /** Sign-in. */
    public record Auth(AuthMode mode, Path users, String userHeader, String rolesHeader, List<String> trustedProxies) {}

    /** Table and Sutra rights; {@code openDefault}: a table or Sutra without an entry is open to every signed-in caller (else refused). */
    public record Access(Map<String, TableAccess> tables, Map<String, List<String>> sutras, boolean openDefault) {}

    /**
     * Where a JDBC table's edits are written ({@code tables.<name>.write}): the table to change and the journal table recording each
     * change id (exactly once), both plain SQL names.
     */
    public record TableWrite(String table, String journalTable) {}

    /** Who may edit a table ({@code access.tables.<name>.edit}): the roles, and the columns (empty: every column its declaration edits). */
    public record TableEdit(List<String> roles, List<String> columns) {}

    /**
     * The edit path ({@code edits:}, LIVE_TABLES 1.6): the outbox's journal file, the tables whose edits are switched off, each JDBC table's
     * {@link TableWrite} and who may edit each table.
     */
    public record Edits(Path journal, List<String> off, Map<String, TableWrite> writes, Map<String, TableEdit> access) {}

    /**
     * Where a file table's edits are written ({@code tables.<name>.write.journal}, a CSV, JSON or JSON lines file): the file is replaced
     * whole and atomically per change, each change id recorded in this visible journal (JSON lines) so a change is applied once.
     */
    public record FileWrite(Path journal) {}

    /**
     * Four eyes ({@code edits.hold}, {@code access.tables.<name>.approve}): the tables whose changes are held for an approver, and per table
     * the roles that approve. An approver never decides their own change.
     */
    public record Approvals(List<String> hold, Map<String, List<String>> approve) {}

    private final Path file;
    private final Http http;
    private final Project project;
    private final List<Path> libraries;
    private final com.ash.drishtiplatform.rachana.lib.TrustSettings libraryTrust;
    private final Path runtime;
    private final List<Path> drivers;
    private final Map<String, Table> tables;
    private final Auth auth;
    private final Access access;
    private final Edits edits;
    private final Map<String, FileWrite> fileWrites;
    private final Approvals approvals;

    private ServerConfig(Path file, Http http, Project project, List<Path> libraries, com.ash.drishtiplatform.rachana.lib.TrustSettings libraryTrust, Path runtime, List<Path> drivers,
            Map<String, Table> tables, Auth auth, Access access, Edits edits, Map<String, FileWrite> fileWrites, Approvals approvals) {
        this.edits = edits;
        this.fileWrites = fileWrites;
        this.approvals = approvals;
        this.file = file;
        this.http = http;
        this.project = project;
        this.libraries = libraries;
        this.libraryTrust = libraryTrust;
        this.runtime = runtime;
        this.drivers = drivers;
        this.tables = tables;
        this.auth = auth;
        this.access = access;
    }

    /** The configuration file. */
    public Path file() {
        return file;
    }

    /** The HTTP settings. */
    public Http http() {
        return http;
    }

    /** The project served. */
    public Project project() {
        return project;
    }

    /** More library folders or {@code .rlib} files, beside the project's {@code rachana_libs/} and the bundled ones. */
    public List<Path> libraries() {
        return libraries;
    }

    /** {@code libraries.trusted-publishers} and {@code libraries.require-signed}: whom the host trusts to sign a library, and whether a signature is required. */
    public com.ash.drishtiplatform.rachana.lib.TrustSettings libraryTrust() {
        return libraryTrust;
    }

    /** The runtime bundle to serve instead of the jar's, or null. */
    public Path runtime() {
        return runtime;
    }

    /** JDBC driver jars, loaded in their own class loader. */
    public List<Path> drivers() {
        return drivers;
    }

    /** The declared tables by name. */
    public Map<String, Table> tables() {
        return tables;
    }

    /** How callers sign in. */
    public Auth auth() {
        return auth;
    }

    /** What each caller may read and write. */
    public Access access() {
        return access;
    }

    /** The edit path's settings (no journal: no table takes writes). */
    public Edits edits() {
        return edits;
    }

    /** Each file table's {@link FileWrite}, by table. */
    public Map<String, FileWrite> fileWrites() {
        return fileWrites;
    }

    /** Four eyes: the held tables and their approvers' roles. */
    public Approvals approvals() {
        return approvals;
    }

    /** The same configuration on another port (0: any free one). */
    public ServerConfig withPort(int port) {
        Http h = new Http(http.bind(), port, http.origins(), http.cookieSecure(), http.sessionIdleMs(), http.sessionMaxMs(), http.maxBody());
        return new ServerConfig(file, h, project, libraries, libraryTrust, runtime, drivers, tables, auth, access, edits, fileWrites, approvals);
    }

    /** Reads and checks a configuration file. */
    public static ServerConfig read(Path file) throws IOException, Invalid {
        Path f = file.toAbsolutePath().normalize();
        return parse(Files.readString(f), f);
    }

    /** Reads and checks a configuration's text; {@code file} anchors {@code ${config}}. */
    @SuppressWarnings("unchecked")
    public static ServerConfig parse(String yaml, Path file) throws Invalid {
        Object root;
        try {
            root = new PositionalYamlReader().read(yaml).plain();
        } catch (YamlSyntaxException e) {
            throw new Invalid(List.of("line " + e.line() + ": YAML syntax: " + e.getMessage()));
        }
        Reader r = new Reader(file.toAbsolutePath().normalize().getParent());
        Map<String, Object> m = r.map(root, "");
        r.keys(m, "", "rachana-server", "server", "project", "libraries", "assets", "drivers", "tables", "auth", "access", "edits");
        if (!Long.valueOf(VERSION).equals(m.get("rachana-server"))) {
            r.problem("rachana-server: this file starts with 'rachana-server: 1' (the version of its keys)");
        }
        Map<String, Object> s = r.map(m.get("server"), "server");
        r.keys(s, "server", "bind", "port", "origins", "cookie-secure", "behind-tls-proxy", "session-idle", "session-max", "max-body");
        boolean behindTlsProxy = r.bool(s.getOrDefault("behind-tls-proxy", false), "server.behind-tls-proxy");
        String bind = r.text(s.getOrDefault("bind", "127.0.0.1"), "server.bind");
        long port = r.number(s.getOrDefault("port", 8080L), "server.port", 0, 65535);
        List<String> origins = new ArrayList<>();
        for (String o : r.texts(s.get("origins"), "server.origins")) {
            URI u = r.uri(o, "server.origins");
            if (u != null && (u.getPath() != null && !u.getPath().isEmpty() || u.getQuery() != null)) {
                r.problem("server.origins: '" + o + "' is an origin (scheme://host[:port]), with no path");
            }
            origins.add(o);
        }
        Http http = new Http(bind, (int) port, List.copyOf(origins), r.bool(s.getOrDefault("cookie-secure", false), "server.cookie-secure"),
                r.duration(s.getOrDefault("session-idle", "30m"), "server.session-idle"),
                r.duration(s.getOrDefault("session-max", "12h"), "server.session-max"),
                (int) r.number(s.getOrDefault("max-body", 1_048_576L), "server.max-body", 1024, 64L * 1024 * 1024));

        Map<String, Object> p = r.map(m.get("project"), "project");
        if (p.containsKey("level")) {
            r.problem("project.level: a Sutra declares its own language level in its rachana: key (rachana: 1 is 1.2);"
                    + " remove project.level");
        }
        r.keys(p, "project", "dir", "level", "watch");
        Path projectDir = p.get("dir") == null ? null : r.path(p.get("dir"), "project.dir", false);
        if (p.get("dir") == null) {
            r.problem("project.dir: the project folder is needed (it holds sutras/)");
        }
        r.projectDir = projectDir;
        String level = com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL;     // the host reads every level it implements; each Sutra its own (SPEC 2.1)
        Project project = new Project(projectDir, level, r.bool(p.getOrDefault("watch", true), "project.watch"));

        List<Path> libraries = new ArrayList<>();
        Object libs = m.get("libraries");
        List<String> publishers = new ArrayList<>();
        boolean requireSigned = false;
        if (libs instanceof Map<?, ?>) {                      // { paths: [..], trusted-publishers: [..], require-signed: true }
            Map<String, Object> lm = r.map(libs, "libraries");
            r.keys(lm, "libraries", "paths", "trusted-publishers", "require-signed");
            libs = lm.get("paths");
            for (Object k : r.list(lm.get("trusted-publishers"), "libraries.trusted-publishers")) {
                publishers.add(String.valueOf(k));
            }
            requireSigned = r.bool(lm.getOrDefault("require-signed", false), "libraries.require-signed");
        }
        for (Object l : r.list(libs, "libraries")) {
            libraries.add(r.path(l, "libraries", true));
        }
        com.ash.drishtiplatform.rachana.lib.TrustSettings libraryTrust;
        try {
            libraryTrust = new com.ash.drishtiplatform.rachana.lib.TrustSettings(publishers, requireSigned);
        } catch (IllegalArgumentException e) {
            r.problem("libraries.trusted-publishers: " + e.getMessage());
            libraryTrust = com.ash.drishtiplatform.rachana.lib.TrustSettings.NONE;
        }
        Map<String, Object> a = r.map(m.get("assets"), "assets");
        r.keys(a, "assets", "runtime");
        Path runtime = a.get("runtime") == null ? null : r.path(a.get("runtime"), "assets.runtime", true);
        List<Path> drivers = new ArrayList<>();
        for (Object d : r.list(m.get("drivers"), "drivers")) {
            drivers.add(r.path(d, "drivers", true));
        }

        Map<String, Table> tables = new LinkedHashMap<>();
        Map<String, Object> t = r.map(m.get("tables"), "tables");
        for (Map.Entry<String, Object> e : t.entrySet()) {
            Table tb = r.table(e.getKey(), r.map(e.getValue(), "tables." + e.getKey()));
            if (tb != null) {
                tables.put(e.getKey(), tb);
            }
        }

        Map<String, Object> au = r.map(m.get("auth"), "auth");
        r.keys(au, "auth", "mode", "users", "header");
        String modeText = r.text(au.getOrDefault("mode", "none"), "auth.mode");
        AuthMode mode = switch (modeText == null ? "" : modeText) {
            case "none" -> AuthMode.NONE;
            case "users" -> AuthMode.USERS;
            case "header" -> AuthMode.HEADER;
            default -> {
                r.problem("auth.mode: none, users or header, not '" + modeText + "'");
                yield AuthMode.NONE;
            }
        };
        Path users = au.get("users") == null ? null : r.path(au.get("users"), "auth.users", true);
        if (mode == AuthMode.USERS && users == null) {
            r.problem("auth.users: mode users needs the users file (make entries with: java -jar rachana-server.jar hash-password)");
        }
        Map<String, Object> h = r.map(au.get("header"), "auth.header");
        r.keys(h, "auth.header", "user", "roles", "trusted-proxies");
        List<String> proxies = r.texts(h.get("trusted-proxies"), "auth.header.trusted-proxies");
        if (mode == AuthMode.HEADER && (h.get("user") == null || proxies.isEmpty())) {
            r.problem("auth.header: mode header needs user (the header's name) and trusted-proxies (the addresses allowed to set it)");
        }
        for (String pr : proxies) {
            if (!pr.matches("[0-9.]+|[0-9a-fA-F:]+")) {
                r.problem("auth.header.trusted-proxies: '" + pr + "' is an IP address, not a name");
            }
        }
        if (mode == AuthMode.NONE && !loopback(bind)) {
            r.problem("auth.mode: none is allowed only on a loopback address (server.bind " + bind + "): choose users or header to listen on others");
        }
        if (mode == AuthMode.USERS && !loopback(bind) && !behindTlsProxy) {
            // G2 gate F17: this server speaks plain HTTP (it has no tls: of its own); passwords and session cookies must not cross a network in the clear
            r.problem("auth.mode: users on a non-loopback address (server.bind " + bind + ") sends passwords over plain HTTP: put a TLS proxy in front and set server.behind-tls-proxy: true (with server.cookie-secure: true), or bind to loopback");
        }
        Auth auth = new Auth(mode, users, r.text(h.get("user"), "auth.header.user"), r.text(h.get("roles"), "auth.header.roles"), proxies);

        Map<String, Object> ac = r.map(m.get("access"), "access");
        r.keys(ac, "access", "tables", "sutras", "default");
        Map<String, TableAccess> ta = new LinkedHashMap<>();
        Map<String, TableEdit> editAccess = new LinkedHashMap<>();
        Map<String, List<String>> approve = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : r.map(ac.get("tables"), "access.tables").entrySet()) {
            String k = "access.tables." + e.getKey();
            if (!tables.containsKey(e.getKey())) {
                r.problem(k + ": no table '" + e.getKey() + "' in tables");
            }
            Map<String, Object> one = r.map(e.getValue(), k);
            r.keys(one, k, "read", "unmask", "edit", "approve");
            if (one.containsKey("approve")) {
                List<String> roles = r.texts(one.get("approve"), k + ".approve");
                if (roles.isEmpty()) {
                    r.problem(k + ".approve: the roles that approve held changes (at least one)");
                }
                approve.put(e.getKey(), roles);
            }
            if (one.containsKey("edit")) {
                Map<String, Object> ed = r.map(one.get("edit"), k + ".edit");
                r.keys(ed, k + ".edit", "roles", "columns");
                List<String> roles = r.texts(ed.get("roles"), k + ".edit.roles");
                if (roles.isEmpty()) {
                    r.problem(k + ".edit.roles: the roles that may edit (at least one: edits are never open to everyone)");
                }
                editAccess.put(e.getKey(), new TableEdit(roles, r.texts(ed.get("columns"), k + ".edit.columns")));
            }
            Map<String, List<String>> unmask = new LinkedHashMap<>();
            r.map(one.get("unmask"), k + ".unmask").forEach((col, roles) -> unmask.put(col, r.texts(roles, k + ".unmask." + col)));
            ta.put(e.getKey(), new TableAccess(r.texts(one.get("read"), k + ".read"), unmask));
        }
        Map<String, List<String>> sa = new LinkedHashMap<>();
        r.map(ac.get("sutras"), "access.sutras").forEach((n, roles) -> sa.put(n, r.texts(roles, "access.sutras." + n)));
        String def = r.text(ac.getOrDefault("default", "signed-in"), "access.default");
        if (!"signed-in".equals(def) && !"closed".equals(def)) {
            r.problem("access.default: signed-in (a table or Sutra without an entry is open to every signed-in caller) or closed");
        }
        Access access = new Access(ta, sa, "signed-in".equals(def));
        Map<String, Object> ed = r.map(m.get("edits"), "edits");
        r.keys(ed, "edits", "journal", "off", "hold");
        Path journal = ed.get("journal") == null ? null : r.path(ed.get("journal"), "edits.journal", false);
        List<String> off = r.texts(ed.get("off"), "edits.off");
        List<String> hold = r.texts(ed.get("hold"), "edits.hold");
        for (String held : hold) {
            if (!approve.containsKey(held)) {
                r.problem("edits.hold: " + held + "'s changes wait for an approver, and access.tables." + held + ".approve names none");
            }
        }
        Map<String, TableWrite> writes = new LinkedHashMap<>();
        for (Table tw : tables.values()) {
            if (r.writes.containsKey(tw.name())) {
                writes.put(tw.name(), r.writes.get(tw.name()));
            }
        }
        if (journal == null && (!writes.isEmpty() || !r.fileWrites.isEmpty() || !editAccess.isEmpty())) {
            r.problem("edits.journal: tables with write or access entries with edit need the outbox's journal file (\"${config}/data/outbox.jsonl\")");
        }
        Edits edits = new Edits(journal, List.copyOf(off), Ordered.copy(writes), Ordered.copy(editAccess));
        if (!r.problems.isEmpty()) {
            throw new Invalid(r.problems);
        }
        return new ServerConfig(file, http, project, List.copyOf(libraries), libraryTrust, runtime, List.copyOf(drivers), tables, auth, access, edits,
                Ordered.copy(r.fileWrites), new Approvals(List.copyOf(hold), Ordered.copy(approve)));
    }

    /** Whether an address is a loopback one ({@code 127.0.0.1}, {@code ::1}, {@code localhost}). */
    static boolean loopback(String bind) {
        try {
            return bind != null && InetAddress.getByName(bind).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /** The resolved settings, one per line, for the start-up log: paths as resolved, no secret. */
    public List<String> describe() {
        List<String> out = new ArrayList<>();
        out.add("config " + file);
        out.add("project " + project.dir() + " (level " + project.level() + (project.watch() ? ", watched" : "") + ")");
        libraries.forEach(l -> out.add("libraries " + l));
        if (runtime != null) {
            out.add("runtime " + runtime);
        }
        drivers.forEach(d -> out.add("driver " + d));
        tables.values().forEach(t -> out.add("table " + t.name() + ": " + t.source() + (t.refreshMs() > 0 ? ", every " + t.refreshMs() + " ms" : "")));
        out.add("auth " + auth.mode().name().toLowerCase(java.util.Locale.ROOT) + (auth.users() == null ? "" : " " + auth.users()));
        return out;
    }

    /** The checking reader: problems collected, never thrown one by one. */
    private static final class Reader {
        final Path configDir;
        Path projectDir;
        final List<String> problems = new ArrayList<>();
        final Map<String, TableWrite> writes = new LinkedHashMap<>();
        final Map<String, FileWrite> fileWrites = new LinkedHashMap<>();

        Reader(Path configDir) {
            this.configDir = configDir;
        }

        void problem(String p) {
            problems.add(p);
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> map(Object v, String key) {
            if (v == null) {
                return new LinkedHashMap<>();
            }
            if (v instanceof Map<?, ?> m) {
                return (Map<String, Object>) m;
            }
            problem((key.isEmpty() ? "the file" : key) + ": a map of keys, not '" + v + "'");
            return new LinkedHashMap<>();
        }

        List<?> list(Object v, String key) {
            if (v == null) {
                return List.of();
            }
            if (v instanceof List<?> l) {
                return l;
            }
            problem(key + ": a list");
            return List.of();
        }

        void keys(Map<String, Object> m, String where, String... known) {
            Set<String> k = new LinkedHashSet<>(List.of(known));
            for (String key : m.keySet()) {
                if (!k.contains(key)) {
                    problem((where.isEmpty() ? "" : where + ".") + key + ": unknown key (known: " + String.join(", ", k) + ")");
                }
            }
        }

        String text(Object v, String key) {
            if (v == null) {
                return null;
            }
            if (v instanceof Map || v instanceof List) {
                problem(key + ": a text, not a " + (v instanceof Map ? "map" : "list"));
                return null;
            }
            return String.valueOf(v);
        }

        List<String> texts(Object v, String key) {
            if (v instanceof String s) {
                return List.of(s);
            }
            List<String> out = new ArrayList<>();
            for (Object o : list(v, key)) {
                String t = text(o, key);
                if (t != null) {
                    out.add(t);
                }
            }
            return out;
        }

        boolean bool(Object v, String key) {
            if (v instanceof Boolean b) {
                return b;
            }
            problem(key + ": true or false, not '" + v + "'");
            return false;
        }

        long number(Object v, String key, long min, long max) {
            if (v instanceof Long n && n >= min && n <= max) {
                return n;
            }
            problem(key + ": a whole number from " + min + " to " + max + ", not '" + v + "'");
            return min;
        }

        long duration(Object v, String key) {
            long ms = LiveTableSpec.durationMs(v);
            if (ms <= 0 && !(v instanceof Long l && l == 0) && !"0".equals(String.valueOf(v))) {
                problem(key + ": a duration such as 500ms, 5s, 10m, 2h (a bare number is seconds), not '" + v + "'");
            }
            return ms;
        }

        URI uri(String s, String key) {
            try {
                URI u = new URI(s);
                if (!"http".equals(u.getScheme()) && !"https".equals(u.getScheme()) || u.getHost() == null) {
                    problem(key + ": an http or https address, not '" + s + "'");
                    return null;
                }
                return u;
            } catch (java.net.URISyntaxException e) {
                problem(key + ": not an address: '" + s + "'");
                return null;
            }
        }

        /** An explicit path: absolute, or anchored at ${config} or ${project}; {@code mustExist} checks it is there. */
        Path path(Object v, String key, boolean mustExist) {
            String s = text(v, key);
            if (s == null) {
                return null;
            }
            Path out;
            if (s.startsWith("${config}")) {
                out = configDir.resolve(rest(s, "${config}"));
            } else if (s.startsWith("${project}")) {
                if (projectDir == null) {
                    problem(key + ": '" + s + "' names ${project}, which only paths after project.dir may use");
                    return null;
                }
                out = projectDir.resolve(rest(s, "${project}"));
            } else if (s.contains("${")) {
                problem(key + ": '" + s + "': the only anchors are ${config} and ${project}");
                return null;
            } else {
                Path p = Path.of(s);
                if (!p.isAbsolute()) {
                    problem(key + ": '" + s + "' is a bare relative path: write it absolute, or from ${config} (this file's folder) or ${project}");
                    return null;
                }
                out = p;
            }
            out = out.toAbsolutePath().normalize();
            if (mustExist && !Files.exists(out)) {
                problem(key + ": " + out + " does not exist");
            }
            return out;
        }

        private static String rest(String s, String anchor) {
            String r = s.substring(anchor.length());
            while (r.startsWith("/") || r.startsWith("\\")) {
                r = r.substring(1);
            }
            return r;
        }

        Table table(String name, Map<String, Object> m) {
            String k = "tables." + name;
            if (!name.matches("[A-Za-z][A-Za-z0-9_.-]{0,63}")) {
                problem(k + ": a table name is a letter, then letters, digits, '_', '.' or '-' (at most 64)");
            }
            keys(m, k, "title", "key", "file", "jdbc", "query", "params", "rest", "refresh", "timeout", "max-rows", "columns", "where", "write");
            if (m.containsKey("write") && m.containsKey("file")) {        // a file table: the file replaced whole, the change ids in a journal
                Map<String, Object> w = map(m.get("write"), k + ".write");
                keys(w, k + ".write", "journal");
                String f = String.valueOf(m.get("file"));
                if (!f.matches(".*\\.(csv|json|jsonl|ndjson)")) {
                    problem(k + ".write: only a .csv, .json, .jsonl or .ndjson file is written to (an Arrow file is read only)");
                }
                Path journal = w.get("journal") == null ? null : path(w.get("journal"), k + ".write.journal", false);
                if (journal == null) {
                    problem(k + ".write.journal: the file recording each applied change id (\"${config}/data/" + name + ".applied.jsonl\")");
                } else {
                    fileWrites.put(name, new FileWrite(journal));
                }
            } else if (m.containsKey("write")) {
                Map<String, Object> w = map(m.get("write"), k + ".write");
                keys(w, k + ".write", "table", "journal-table");
                String wt = text(w.get("table"), k + ".write.table");
                String jt = text(w.get("journal-table"), k + ".write.journal-table");
                if (!m.containsKey("jdbc")) {
                    problem(k + ".write: only a jdbc or file table is written to");
                }
                if (!JdbcWriter.name(wt) || !JdbcWriter.name(jt)) {
                    problem(k + ".write: table and journal-table are plain SQL names (letters, digits, '_', an optional schema.)");
                }
                writes.put(name, new TableWrite(wt, jt));
            }
            int sources = (m.containsKey("file") ? 1 : 0) + (m.containsKey("jdbc") ? 1 : 0) + (m.containsKey("rest") ? 1 : 0);
            if (sources != 1) {
                problem(k + ": exactly one source: file, jdbc or rest");
            }
            List<String> key = texts(m.get("key"), k + ".key");
            if (key.isEmpty()) {
                problem(k + ".key: a table needs its key (a column or a list): rows are matched by it when they change");
            }
            Path file = m.containsKey("file") ? path(m.get("file"), k + ".file", true) : null;
            if (file != null && !file.getFileName().toString().matches(".*\\.(csv|json|jsonl|ndjson|arrow)")) {
                problem(k + ".file: a .csv, .json, .jsonl, .ndjson or .arrow file");
            }
            Jdbc jdbc = null;
            String query = text(m.get("query"), k + ".query");
            Map<String, Object> params = map(m.get("params"), k + ".params");
            if (m.containsKey("jdbc")) {
                Map<String, Object> j = map(m.get("jdbc"), k + ".jdbc");
                keys(j, k + ".jdbc", "url", "user", "password-env", "password-file", "read-only");
                String url = text(j.get("url"), k + ".jdbc.url");
                if (url == null || !url.startsWith("jdbc:")) {
                    problem(k + ".jdbc.url: a jdbc: address");
                } else if (url.toLowerCase(java.util.Locale.ROOT).matches(".*[;?&:]password=.*")) {
                    problem(k + ".jdbc.url: no password in the address: use password-env or password-file");
                }
                if (j.containsKey("password-env") && j.containsKey("password-file")) {
                    problem(k + ".jdbc: password-env or password-file, not both");
                }
                jdbc = new Jdbc(url, text(j.get("user"), k + ".jdbc.user"), text(j.get("password-env"), k + ".jdbc.password-env"),
                        j.get("password-file") == null ? null : path(j.get("password-file"), k + ".jdbc.password-file", true),
                        bool(j.getOrDefault("read-only", true), k + ".jdbc.read-only"));
                if (query == null) {
                    problem(k + ".query: a jdbc table needs its query (a select; values as :name parameters from params)");
                } else {
                    JdbcSource.check(query, params.keySet(), msg -> problem(k + ".query: " + msg));
                }
                for (Map.Entry<String, Object> e : params.entrySet()) {
                    if (e.getValue() instanceof Map || e.getValue() instanceof List) {
                        problem(k + ".params." + e.getKey() + ": a single value");
                    }
                }
            } else if (query != null || !params.isEmpty()) {
                problem(k + ": query and params belong to a jdbc table");
            }
            Rest rest = null;
            if (m.containsKey("rest")) {
                Map<String, Object> rm = map(m.get("rest"), k + ".rest");
                keys(rm, k + ".rest", "url", "path", "headers", "header-env");
                URI u = uri(String.valueOf(rm.get("url")), k + ".rest.url");
                String path = text(rm.get("path"), k + ".rest.path");
                if (path != null && !path.matches("\\$(\\.[A-Za-z_][A-Za-z0-9_-]*)*")) {
                    problem(k + ".rest.path: a path such as $.items or $.data.rows (names only)");
                }
                Map<String, String> headers = new LinkedHashMap<>();
                map(rm.get("headers"), k + ".rest.headers").forEach((hk, hv) -> headers.put(hk, String.valueOf(hv)));
                for (String hk : headers.keySet()) {
                    if (hk.equalsIgnoreCase("authorization") || hk.equalsIgnoreCase("cookie") || hk.toLowerCase(java.util.Locale.ROOT).contains("token")) {
                        problem(k + ".rest.headers." + hk + ": a secret header is named by an environment variable (header-env), never written here");
                    }
                }
                Map<String, String> env = new LinkedHashMap<>();
                map(rm.get("header-env"), k + ".rest.header-env").forEach((hk, hv) -> env.put(hk, String.valueOf(hv)));
                rest = u == null ? null : new Rest(u, path, headers, env);
            }
            long refresh = m.containsKey("refresh") ? duration(m.get("refresh"), k + ".refresh") : 0;
            long timeout = duration(m.getOrDefault("timeout", "10s"), k + ".timeout");
            int maxRows = (int) number(m.getOrDefault("max-rows", 1_000_000L), k + ".max-rows", 1, 10_000_000);
            List<Map<String, Object>> columns = new ArrayList<>();
            for (Object c : list(m.get("columns"), k + ".columns")) {
                columns.add(map(c, k + ".columns"));
            }
            return new Table(name, text(m.get("title"), k + ".title"), key, file, jdbc, query, params, rest, refresh, timeout, maxRows,
                    columns, text(m.get("where"), k + ".where"));
        }
    }

    /** Leaves secrets out of addresses written to the log. */
    static final class Redact {
        private Redact() {
        }

        /** An address without its user information and query. */
        static String url(String u) {
            if (u == null) {
                return "";
            }
            String s = u.replaceAll("//[^/@]*@", "//***@");
            int q = s.indexOf('?');
            return q < 0 ? s : s.substring(0, q) + "?…";
        }
    }
}
