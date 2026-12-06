package com.micatechnologies.minecraft.ldfx.chunk;

import javax.annotation.Nullable;
import net.minecraft.world.chunk.Chunk;

/**
 * The client chunk cache, implemented on {@code ChunkProviderClient} by a mixin.
 *
 * <p>Chunks the server unloads are unloaded for real (their entities and tile entities leave the
 * world, so nothing ticks or leaks), but their blocks are kept for drawing until the player is
 * out of render range. The rest of the game sees a cached chunk as loaded, read-only scenery.</p>
 */
public interface ClientChunkCache {

    /** A chunk the server has sent and not unloaded; never a cached one. */
    @Nullable
    Chunk ldfx$getLiveChunk(int x, int z);

    /**
     * Unloads the live chunk at {@code x, z} into the cache: what {@code unloadChunk} does, without
     * calling it, so renderers that track chunk unloads (Celeritas) keep drawing the chunk.
     *
     * @return false, having changed nothing, if there is no live chunk with blocks there or the
     *     cache is full; the caller then unloads it as vanilla does
     */
    boolean ldfx$unloadIntoCache(int x, int z);
}
