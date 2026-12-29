/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.ElementKind;
import com.ash.drishtiplatform.rachana.model.ElementPanel;
import com.ash.drishtiplatform.rachana.model.ElementsManifest;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The panels of the generated-UI profiles of one Sutra being read: the element panels of the {@code elements} profile (SPEC 2.19, level
 * 1.11) and the code panels of the {@code code} profile (2.20, level 1.12). It decides whether a {@code kind} is theirs, where it may sit and
 * whether the profile and the level are there; it gathers what the compile result carries (the elements pin, the stored forms) and runs the
 * output-taint check over the page. One per Sutra read.
 */
final class GenuiPanels {

    /** What {@link #read} answers for a panel that is not of these profiles: the caller reads it as before. */
    static final Object NOT_MINE = new Object();

    private final ElementPanels.Host host;
    private final Grammar grammar;
    private final Set<ElementKind> used = new LinkedHashSet<>();
    private final Map<String, Object> declarations = new LinkedHashMap<>();
    private int codePanels;

    GenuiPanels(ElementPanels.Host host, Grammar grammar) {
        this.host = host;
        this.grammar = grammar;
    }

    /** Whether {@code kind} names a kind of these profiles ({@code el.<name>} or {@code code}). */
    static boolean genuiKind(String kind) {
        return kind != null && (kind.startsWith("el.") || ElementPanel.CODE.equals(kind));
    }

    /**
     * The panel at {@code n} when its kind is of these profiles (a {@link Panel}, or null when it has a problem, reported); otherwise
     * {@link #NOT_MINE}. {@code repeated}: inside a group with {@code each} or a {@code tabs} panel ({@code tabs} when the latter);
     * {@code place}: an overlay or a flow step's panels, else null; {@code fragment}: brought by a {@code use:}.
     */
    Object read(PNode n, String kindText, boolean repeated, boolean tabs, String place, boolean fragment) {
        if (kindText == null) {
            return NOT_MINE;
        }
        PNode kindNode = n.map().get("kind");
        if (kindText.startsWith("el.")) {
            return element(n, kindText, kindNode, repeated);
        }
        if (!ElementPanel.CODE.equals(kindText)) {
            return NOT_MINE;
        }
        if (!grammar.hasCode()) {
            if (SutraBlocks.atLeast(grammar.level(), ElementPanel.CODE_SINCE)) {
                host.problem("RCH-2060", "'code' is a kind of the profile 'code' (a panel drawn by generated code in the sandbox); this host has not loaded it", kindNode);
                return null;
            }
            return NOT_MINE;
        }
        if (!SutraBlocks.atLeast(grammar.level(), ElementPanel.CODE_SINCE)) {
            host.problem("RCH-2008", "'code' panels need Rachana " + ElementPanel.CODE_SINCE + "; " + grammar.levelWords(ElementPanel.CODE_SINCE), kindNode);
            return null;
        }
        String where = repeated ? (tabs ? "a tabs panel" : "a group with each") : place != null ? place : fragment ? "a fragment (a code panel is reviewed in its page)" : null;
        String refused = CodePanels.refusedPlace(host.member(), where);
        if (refused != null) {
            host.problem("RCH-2180", refused, n);
            return null;
        }
        if (++codePanels > CodePanels.MAX_PER_PAGE) {
            host.problem("RCH-2189", "a page holds at most " + CodePanels.MAX_PER_PAGE + " code panels; this is number " + codePanels, n);
            return null;
        }
        Panel p = new CodePanels(host).read(n);
        if (p != null) {
            declarations.put(p.id(), p.options().get(ElementPanel.DECLARATION));
        }
        return p;
    }

    private Object element(PNode n, String kindText, PNode kindNode, boolean repeated) {
        ElementsManifest manifest = grammar.elements();
        if (manifest == null) {
            if (SutraBlocks.atLeast(grammar.level(), ElementsManifest.SINCE)) {
                host.problem("RCH-2060", "'" + kindText + "' is a kind of the profile 'elements' (the custom elements of Drishti Elements); this host has not loaded it", kindNode);
                return null;
            }
            return NOT_MINE;
        }
        ElementKind kind = manifest.kind(kindText);
        if (!SutraBlocks.atLeast(grammar.level(), ElementsManifest.SINCE)) {
            if (kind == null) {
                return NOT_MINE;
            }
            host.problem("RCH-2008", "'" + kindText + "' panels need Rachana " + ElementsManifest.SINCE + "; " + grammar.levelWords(ElementsManifest.SINCE), kindNode);
            return null;
        }
        if (kind == null) {
            String why = manifest.leftOut().get(kindText);
            List<String> names = manifest.names();
            host.problem("RCH-2021", "unknown panel kind '" + kindText + "'" + (why != null ? ": the host left it out (" + why + ")" : "") + "; the elements this host has: "
                    + (names.isEmpty() ? "none (it loaded no Elements manifest)" : String.join(", ", names)), kindNode);
            return null;
        }
        Panel p = new ElementPanels(host, manifest).read(n, kind, repeated);
        if (p != null) {
            used.add(kind);
        }
        return p;
    }

    /**
     * A key of these profiles written on a Core kind's panel ({@code props}, {@code bind}; {@code bundle}, {@code why}, {@code reads}):
     * {@code RCH-2023}, true. False for any other key.
     */
    boolean foreignKey(String key, PNode at, String kind) {
        boolean el = grammar.elements() != null && SutraBlocks.atLeast(grammar.level(), ElementsManifest.SINCE) && ("props".equals(key) || "bind".equals(key));
        boolean code = grammar.hasCode() && SutraBlocks.atLeast(grammar.level(), ElementPanel.CODE_SINCE)
                && ("bundle".equals(key) || "why".equals(key) || "reads".equals(key));
        if (!el && !code) {
            return false;
        }
        host.problem("RCH-2023", "'" + key + "' is a key of " + (el ? "an element panel (kind el.<name>)" : "a code panel (kind code)") + ", not of a '" + kind + "' panel", at);
        return true;
    }

    /**
     * After the panels: the output taint of a page that holds a code panel ({@code RCH-2188} added to {@code problems}), and the compile
     * result's elements pin and stored forms put into {@code extensions}.
     */
    void finish(PNode root, String file, List<SutraProblem> problems, Map<String, Object> extensions) {
        if (codePanels > 0) {
            com.ash.drishtiplatform.rachana.app.AppDocument app = host.app();
            Set<String> appStates = app == null || app.state() == null ? Set.of() : app.state().keySet();
            CodeTaint.Result r = CodeTaint.run(root, CodeTaint.Seeds.NONE, appStates, grammar::hostKind);
            for (CodeTaint.Sink s : r.sinks()) {
                problems.add(new SutraProblem("RCH-2188", "error", s.message(), new SourceLocation(file, s.at().line(), s.at().column()), s.path(), null));
            }
        }
        if (!used.isEmpty()) {
            extensions.put(ElementPanel.PIN, grammar.elements().pin(used));
        }
        if (!declarations.isEmpty()) {
            extensions.put(ElementPanel.DECLARATIONS, java.util.Collections.unmodifiableMap(declarations));
        }
    }
}
