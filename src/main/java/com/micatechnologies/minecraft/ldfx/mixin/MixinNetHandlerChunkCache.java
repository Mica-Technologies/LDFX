package com.micatechnologies.minecraft.ldfx.mixin;

import com.micatechnologies.minecraft.ldfx.chunk.ClientChunkCache;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Hands chunks the server unloads to the client chunk cache ({@link ClientChunkCache}).
 *
 * <p>Vanilla unloads the chunk and marks its column for a render rebuild, which also rebuilds
 * the edges of its 8 neighbours, only for the chunk to come back as the player returns. Here the
 * chunk is still unloaded for real (entities and tile entities leave the world), but its blocks
 * are kept with the meshes already built. If the cache cannot take it, the vanilla unload and
 * rebuild happen as before.</p>
 */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerChunkCache {

    @Redirect(method = "processChunkUnload",
              at = @At(value = "INVOKE",
                       target = "Lnet/minecraft/client/multiplayer/WorldClient;doPreChunk(IIZ)V"))
    private void ldfx$cacheUnloadedChunk(WorldClient world, int x, int z, boolean load) {
        ChunkProviderClient provider = world.getChunkProvider();
        if (load || !(provider instanceof ClientChunkCache)
                || !((ClientChunkCache) provider).ldfx$unloadIntoCache(x, z)) {
            world.doPreChunk(x, z, load);
        }
    }
}
