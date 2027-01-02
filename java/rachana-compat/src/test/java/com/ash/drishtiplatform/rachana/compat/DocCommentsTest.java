/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.compat;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import javax.tools.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every public and protected type and member of the seven published modules ({@link ApiSurfaceTest#MODULES}) has a doc comment with words,
 * by the compiler's own doclint; missing {@code @param} or {@code @return} tags are not counted. The only exceptions are the members
 * listed in {@code java/undocumented-pending.txt}, which are to be made non-public.
 */
class DocCommentsTest {

    @Test
    void everyPublicMemberHasADocComment(@TempDir Path out) throws Exception {
        Path root = ApiSurfaceTest.javaRoot();
        List<Path> sources = new ArrayList<>();
        List<String> classpath = new ArrayList<>(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        for (String module : List.of("rachana-data", "rachana-server")) {                          // Arrow's jars, and the server's
            classpath.addAll(List.of(Files.readString(root.resolve(module).resolve("target/runtime-classpath.txt")).strip().split(File.pathSeparator)));
        }
        for (String module : List.of("rachana-api", "rachana-core", "rachana-tools", "rachana-data", "rachana-live")) {    // what the others import
            classpath.add(root.resolve(module).resolve("target/classes").toString());
        }
        for (String module : ApiSurfaceTest.MODULES) {
            try (Stream<Path> files = Files.walk(root.resolve(module).resolve("src/main/java"))) {
                files.filter(f -> f.toString().endsWith(".java") && !f.endsWith("module-info.java")).forEach(sources::add);
            }
        }
        DiagnosticCollector<JavaFileObject> found = new DiagnosticCollector<>();
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager files = javac.getStandardFileManager(found, Locale.ROOT, StandardCharsets.UTF_8)) {
            List<String> options = List.of("-proc:none", "-d", out.toString(), "-cp", String.join(File.pathSeparator, classpath),
                    "-Xdoclint:missing/protected", "-Xmaxwarns", "100000");
            assertTrue(javac.getTask(null, files, found, options, null, files.getJavaFileObjectsFromPaths(sources)).call(),
                    () -> "the sources do not compile: " + found.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).limit(5).toList());
        }
        List<String> pending = new ArrayList<>(Files.readAllLines(root.resolve("undocumented-pending.txt")).stream()
                .filter(l -> !l.isBlank() && !l.startsWith("#")).toList());
        List<String> bare = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> d : found.getDiagnostics()) {
            String words = d.getMessage(Locale.ROOT);
            if (!words.startsWith("no comment") && !words.startsWith("no main description")) {
                continue;
            }
            Path file = Path.of(d.getSource().toUri());
            String line = Files.readAllLines(file).get((int) d.getLineNumber() - 1).strip();
            String relative = root.relativize(file).toString().replace('\\', '/')
                    .replaceFirst("/src/main/java/com/ash/drishtiplatform/rachana/", "/");
            if (!pending.remove(relative + "\t" + line.substring(0, Math.min(120, line.length())))) {
                bare.add(relative + ":" + d.getLineNumber() + "  " + line);
            }
        }
        assertEquals(List.of(), bare, "public members with no doc comment: write what a reader needs, or make them non-public");
        assertEquals(List.of(), pending, "lines of java/undocumented-pending.txt that no longer apply: delete them");
    }
}
