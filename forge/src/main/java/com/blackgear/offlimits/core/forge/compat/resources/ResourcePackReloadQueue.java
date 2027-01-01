package com.blackgear.offlimits.core.forge.compat.resources;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.client.Minecraft;

/**
 * Serializes Minecraft's resource-pack reload entry point. A reload is not
 * considered complete until the returned async resource reload future settles,
 * so the next request cannot start another ModelBakery/ModelLoader cycle early.
 */
public final class ResourcePackReloadQueue {
    private static final Object LOCK = new Object();
    private static final ThreadLocal<Boolean> REENTRANT = new ThreadLocal<Boolean>();
    private static CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);

    private ResourcePackReloadQueue() {
    }

    public static boolean isReentrantCall() {
        return Boolean.TRUE.equals(REENTRANT.get());
    }

    public static CompletableFuture<Void> enqueue(final Minecraft minecraft) {
        synchronized (LOCK) {
            CompletableFuture<Void> reload = tail
                .handle((ignored, previousFailure) -> null)
                .thenCompose(ignored -> startOnClientThread(minecraft));

            // Keep the queue usable after a failed pack reload while returning
            // the original failed future to the caller for vanilla error handling.
            tail = reload.handle((ignored, failure) -> null);
            return reload;
        }
    }

    private static CompletableFuture<Void> startOnClientThread(final Minecraft minecraft) {
        final CompletableFuture<CompletableFuture<Void>> started =
            new CompletableFuture<CompletableFuture<Void>>();

        try {
            minecraft.execute(new Runnable() {
                @Override
                public void run() {
                    Boolean previous = REENTRANT.get();
                    REENTRANT.set(Boolean.TRUE);
                    try {
                        CompletableFuture<Void> reload = minecraft.reloadResourcePacks();
                        if (reload == null) {
                            started.completeExceptionally(
                                new IllegalStateException("Minecraft.reloadResourcePacks returned null")
                            );
                        } else {
                            started.complete(reload);
                        }
                    } catch (Throwable throwable) {
                        started.completeExceptionally(throwable);
                    } finally {
                        if (previous == null) {
                            REENTRANT.remove();
                        } else {
                            REENTRANT.set(previous);
                        }
                    }
                }
            });
        } catch (Throwable throwable) {
            started.completeExceptionally(throwable);
        }

        return started.thenCompose(new Function<CompletableFuture<Void>, CompletableFuture<Void>>() {
            @Override
            public CompletableFuture<Void> apply(CompletableFuture<Void> reload) {
                return reload;
            }
        });
    }
}
