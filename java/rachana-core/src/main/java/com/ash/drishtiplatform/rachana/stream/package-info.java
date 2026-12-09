/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
/**
 * Framed streaming (spec/1/STREAMING.md): a screen written while it is drawn, as whole checked documents, never partial YAML.
 * {@link com.ash.drishtiplatform.rachana.stream.StreamAssembler} takes the frames (a head, an optional plan, one document per panel) and answers with the
 * ops of the painter's stream ({@code skeleton}, {@code panel-add}, {@code panel-replace}, {@code error}, {@code done}).
 */
package com.ash.drishtiplatform.rachana.stream;
