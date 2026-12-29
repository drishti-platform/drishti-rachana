/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

/**
 * What an element panel (SPEC 2.19, language level 1.11) and a code panel (SPEC 2.20, level 1.12) keep in their panel's options: both are a
 * host kind's panel in the view ({@link PanelKind#HOST}), so a painter dispatches them on the path it has. The keys start with {@code $}:
 * no author writes them. Constants and one record.
 */
public final class ElementPanel {

    /** The {@link ElementKind} of an element panel. */
    public static final String KIND = "$elementKind";
    /** The element's options in written order: a literal as written, an {@link Expression} for a Rachana-EL expression. */
    public static final String OPTIONS = Effects.HOST_OPTIONS;
    /** The pointer of each expression option ({@code /panels/0/props/title}), by option name: where {@code RCH-2101} is reported. */
    public static final String AT = "$elementAt";
    /** Each data place with what fills it: {@code [{path, shape, dataset? | parts?}]} (contract 1.11 {@code ElementData}). */
    public static final String DATA = "$elementData";
    /** Each two-way bind: {@code [{prop, event, detail, state}]} (contract 1.11 {@code ElementBind}). */
    public static final String BIND = "$elementBind";
    /** The compile result's elements pin ({@code ViewModel.elements}): a Sutra extension. */
    public static final String PIN = "$elementsPin";

    /** The kind word of a code panel (SPEC 2.20.1). */
    public static final String CODE = "code";
    /** The profile that brings it. */
    public static final String CODE_PROFILE = "code";
    /** The level that brings it. */
    public static final String CODE_SINCE = "1.12";
    /** Marks a code panel's options (its view is {@code HostPanel {kind: code}}). */
    public static final String CODE_KEY = "$codePanel";
    /** A code panel's {@code why} (contract 1.12 {@code HostPanel.why}). */
    public static final String WHY = "$codeWhy";
    /** A code panel's stored form (SPEC 2.20.6), plain values. */
    public static final String DECLARATION = "$codeDeclaration";
    /** The compile result's stored forms by panel id (a Sutra extension): what {@code expect.declarations} compares (CONFORMANCE 5.8). */
    public static final String DECLARATIONS = "$codeDeclarations";

    private ElementPanel() {
    }

    /** An option written as a Rachana-EL expression: evaluated over the screen at bind (SPEC 2.19.3). */
    public record Expression(String source) {}
}
