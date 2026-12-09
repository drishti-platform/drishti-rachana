/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.view.PanelData;

/**
 * Turns a picture's handle into a picture the reader may see (SPEC 2.11.7, language level 1.4): the host's own table of pictures. A Sutra
 * never holds a picture's address or bytes, only the handle; a handle the host does not know, or one the reader may not see, gives null
 * (the {@code image} panel is then empty and the painter shows its words; a prose image becomes its alternative text).
 */
@FunctionalInterface
public interface ImageResolver {

    /** Core alone: no picture is known. */
    ImageResolver NONE = (handle, host) -> null;

    /**
     * The picture of {@code handle} for this reader, or null.
     *
     * @param host the host's object of the request ({@link BindContext#host()}), which knows the reader
     */
    PanelData.ImageView resolve(String handle, Object host);
}
