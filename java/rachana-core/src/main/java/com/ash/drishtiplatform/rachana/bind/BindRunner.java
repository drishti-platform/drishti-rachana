/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * How {@link ViewBuilder} runs the binds of one view's panels (i9d host seam 3): each bind is one task, and the answers come back in
 * the tasks' order. Core's default is {@link #SERIAL}, every bind in order on the calling thread; a host that binds wide pages in parallel
 * passes {@link #on(Executor)} with its own pool ({@link ViewBuilder#withBinds}). The tasks Core hands over already carry what a bind
 * reads from the building thread (the Sutra's {@code let} and functions, the mask notes), so they may run on any thread.
 */
@FunctionalInterface
public interface BindRunner {

    /** Every bind in order on the calling thread (Core's default; the JavaScript bundles use only this). */
    BindRunner SERIAL = binds -> {
        List<PanelView> out = new ArrayList<>(binds.size());
        for (Supplier<PanelView> b : binds) {
            out.add(b.get());
        }
        return out;
    };

    /** The panels the binds answer, one per bind, in the binds' order; a bind that throws makes this throw the same. */
    List<PanelView> run(List<Supplier<PanelView>> binds);

    /**
     * Binds on {@code pool}, all started before any is awaited, the answers in order; one bind alone runs on the calling thread. A bind's
     * exception is rethrown as it was thrown (not wrapped). Null: {@link #SERIAL}.
     */
    static BindRunner on(Executor pool) {
        if (pool == null) {
            return SERIAL;
        }
        return binds -> {
            if (binds.size() < 2) {
                return SERIAL.run(binds);
            }
            List<CompletableFuture<PanelView>> started = new ArrayList<>(binds.size());
            for (Supplier<PanelView> b : binds) {
                started.add(CompletableFuture.supplyAsync(b, pool));
            }
            List<PanelView> out = new ArrayList<>(binds.size());
            for (CompletableFuture<PanelView> f : started) {
                try {
                    out.add(f.join());
                } catch (CompletionException e) {
                    if (e.getCause() instanceof RuntimeException r) {
                        throw r;
                    }
                    if (e.getCause() instanceof Error err) {
                        throw err;
                    }
                    throw e;
                }
            }
            return out;
        };
    }
}
