package com.micatechnologies.minecraft.ldfx.chunk;

import com.micatechnologies.minecraft.ldfx.Ldfx;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.World;

/**
 * Keeps Celeritas's chunk tracker in step with the client chunk cache.
 *
 * <p>Celeritas draws only the chunks its tracker holds, and drops a chunk from the tracker when
 * {@code ChunkProviderClient.unloadChunk} runs. The cache therefore never calls
 * {@code unloadChunk} for a chunk it keeps, so Celeritas goes on drawing it, and reports the
 * removal here when the cache lets the chunk go. Reflection keeps Celeritas off the build path.</p>
 */
public final class CeleritasCompat {

    /** Celeritas's {@code ChunkStatus.FLAG_ALL}: block data and light data. */
    private static final int FLAG_ALL = 3;

    private static final MethodHandle GET_TRACKER;
    private static final MethodHandle STATUS_REMOVED;

    static {
        MethodHandle get = null;
        MethodHandle removed = null;
        try {
            Class<?> holder = Class.forName("org.embeddedt.embeddium.impl.render.chunk.map.ChunkTrackerHolder");
            Class<?> tracker = Class.forName("org.embeddedt.embeddium.impl.render.chunk.map.ChunkTracker");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            get = lookup.findStatic(holder, "get", MethodType.methodType(tracker, Object.class));
            removed = lookup.findVirtual(tracker, "onChunkStatusRemoved",
                    MethodType.methodType(void.class, int.class, int.class, int.class));
            Ldfx.LOGGER.info("Celeritas found: the client chunk cache keeps its chunk tracker up to date");
        } catch (ClassNotFoundException e) {
            // Celeritas not installed.
        } catch (ReflectiveOperationException | RuntimeException e) {
            Ldfx.LOGGER.warn("Celeritas found but its chunk tracker API has changed; cached chunks may stop drawing", e);
            get = null;
            removed = null;
        }
        GET_TRACKER = get;
        STATUS_REMOVED = removed;
    }

    private CeleritasCompat() {
    }

    /** Tells Celeritas that the cache has let the chunk at {@code x, z} go. */
    public static void chunkRemoved(World world, int x, int z) {
        if (STATUS_REMOVED == null) {
            return;
        }
        try {
            Object tracker = GET_TRACKER.invoke((Object) world);
            if (tracker != null) {
                STATUS_REMOVED.invoke(tracker, x, z, FLAG_ALL);
            }
        } catch (Throwable t) {
            Ldfx.LOGGER.debug("Celeritas chunk tracker update failed for {}, {}", x, z, t);
        }
    }
}
