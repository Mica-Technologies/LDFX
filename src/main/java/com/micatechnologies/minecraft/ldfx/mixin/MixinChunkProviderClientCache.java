package com.micatechnologies.minecraft.ldfx.mixin;

import com.micatechnologies.minecraft.ldfx.chunk.CeleritasCompat;
import com.micatechnologies.minecraft.ldfx.chunk.ClientChunkCache;
import com.micatechnologies.minecraft.ldfx.config.LdfxConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ClassInheritanceMultiMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the blocks of chunks the server unloads, for drawing ({@link ClientChunkCache}).
 *
 * <p>{@code getLoadedChunk} falls back to the cache, so rendering and block reads see cached
 * chunks; {@code loadChunk} drops the cached copy before vanilla loads the fresh one. Once a
 * second, cached chunks beyond the render distance (plus a margin) are dropped, oldest first
 * past the size cap. Celeritas hears of a chunk leaving only when the cache drops it
 * ({@link CeleritasCompat}).</p>
 */
@Mixin(ChunkProviderClient.class)
public abstract class MixinChunkProviderClientCache implements ClientChunkCache {

    @Shadow
    @Final
    private Long2ObjectMap<Chunk> loadedChunks;

    @Shadow
    @Final
    private World world;

    @Unique
    private final Long2ObjectOpenHashMap<Chunk> ldfx$cached = new Long2ObjectOpenHashMap<>();

    @Unique
    private int ldfx$ticks;

    @Override
    @Nullable
    public Chunk ldfx$getLiveChunk(int x, int z) {
        return loadedChunks.get(ChunkPos.asLong(x, z));
    }

    @Override
    public boolean ldfx$unloadIntoCache(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        Chunk chunk = loadedChunks.get(key);
        if (chunk == null || chunk.isEmpty()) {
            return false;
        }
        int max = LdfxConfig.get().chunkCacheMax;
        if (ldfx$cached.size() >= max) {
            ldfx$evict(0);
            if (ldfx$cached.size() >= max) {
                return false;
            }
        }
        // Vanilla unloadChunk, inlined: its callers' hooks would treat the chunk as gone.
        chunk.onUnload();
        loadedChunks.remove(key);
        // The entities have left the world; empty the lists so nothing is drawn from them.
        for (ClassInheritanceMultiMap<Entity> list : chunk.getEntityLists()) {
            for (Entity e : new ArrayList<>(list)) {
                list.remove(e);
            }
        }
        ldfx$cached.put(key, chunk);
        return true;
    }

    @Inject(method = "getLoadedChunk", at = @At("RETURN"), cancellable = true)
    private void ldfx$fallBackToCache(int x, int z, CallbackInfoReturnable<Chunk> cir) {
        if (cir.getReturnValue() == null && !ldfx$cached.isEmpty()) {
            Chunk cached = ldfx$cached.get(ChunkPos.asLong(x, z));
            if (cached != null) {
                cir.setReturnValue(cached);
            }
        }
    }

    @Inject(method = "loadChunk", at = @At("HEAD"))
    private void ldfx$dropCachedCopy(int x, int z, CallbackInfoReturnable<Chunk> cir) {
        // No Celeritas removal here: the chunk stays, and Celeritas sees loadChunk itself.
        ldfx$cached.remove(ChunkPos.asLong(x, z));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void ldfx$evictFarChunks(CallbackInfoReturnable<Boolean> cir) {
        if (++ldfx$ticks % 20 == 0 && !ldfx$cached.isEmpty()) {
            ldfx$evict(2);
        }
    }

    /** Drops cached chunks farther than the render distance plus {@code margin} chunks. */
    @Unique
    private void ldfx$evict(int margin) {
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null) {
            for (Chunk c : ldfx$cached.values()) {
                ldfx$released(c);
            }
            ldfx$cached.clear();
            return;
        }
        int px = player.chunkCoordX;
        int pz = player.chunkCoordZ;
        int range = Minecraft.getMinecraft().gameSettings.renderDistanceChunks + margin;
        ObjectIterator<Long2ObjectMap.Entry<Chunk>> it = ldfx$cached.long2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            Chunk c = it.next().getValue();
            if (Math.abs(c.x - px) > range || Math.abs(c.z - pz) > range) {
                it.remove();
                ldfx$released(c);
            }
        }
    }

    /**
     * Tells the renderer that a chunk the cache has dropped is gone: Celeritas through its chunk
     * tracker, the vanilla renderer by rebuilding the column (a cache-full eviction can drop a
     * chunk still inside the render distance, whose mesh would otherwise stay drawn).
     */
    @Unique
    private void ldfx$released(Chunk c) {
        CeleritasCompat.chunkRemoved(world, c.x, c.z);
        world.markBlockRangeForRenderUpdate(c.x * 16, 0, c.z * 16, c.x * 16 + 15, 256, c.z * 16 + 15);
    }
}
