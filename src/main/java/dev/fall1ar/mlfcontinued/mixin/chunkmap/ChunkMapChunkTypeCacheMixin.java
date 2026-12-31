/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.chunkmap;

import dev.fall1ar.mlfcontinued.cache.ChunkTypeCache;
import dev.fall1ar.mlfcontinued.config.MlfConfig;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bounds {@code ChunkMap.chunkTypeCache}, which vanilla never cleans up.
 *
 * <p>The map stores one byte per chunk position that was ever loaded, created or saved, and is only
 * written, never read for cleanup. Every position a world visits therefore stays in the map for the
 * lifetime of the level. The cache is a pure optimisation: {@code isExistingChunkFull} reads the chunk
 * from disk whenever the position is not cached, so removing entries is always correct.
 *
 * <p>Two hooks keep it at the number of chunks the map actually tracks:
 * <ul>
 *   <li>{@code scheduleUnload} (HEAD): the chunk is leaving the map, so its entry is dropped. This is
 *       the normal path for every chunk that is unloaded without being written again.</li>
 *   <li>{@code markPosition} and {@code markPositionReplaceable} (TAIL): the unload save runs after
 *       {@code scheduleUnload} and writes the position back through {@code markPosition}; so does a
 *       late load that finishes after its holder is gone. When the position is no longer in
 *       {@code updatingChunkMap}, nothing will read that entry again, so it is dropped again. The same
 *       hook clears the map if it ever grows past {@link ChunkTypeCache#MAX_ENTRIES}.</li>
 * </ul>
 *
 * <p>Set {@code fixChunkTypeCache} to {@code false} in {@code config/memoryleakfix-continued.json} to
 * get vanilla behaviour back.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapChunkTypeCacheMixin {
    @Shadow
    @Final
    private Long2ByteMap chunkTypeCache;

    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> updatingChunkMap;

    @Inject(method = "scheduleUnload", at = @At("HEAD"))
    private void memoryLeakFix$forgetUnloadingChunk(long pos, ChunkHolder chunkHolder, CallbackInfo ci) {
        if (MlfConfig.get().fixChunkTypeCache) {
            this.chunkTypeCache.remove(pos);
        }
    }

    @Inject(method = "markPosition", at = @At("TAIL"))
    private void memoryLeakFix$pruneAfterMarkPosition(ChunkPos pos, ChunkType type, CallbackInfo ci) {
        this.memoryLeakFix$prune(pos);
    }

    @Inject(method = "markPositionReplaceable", at = @At("TAIL"))
    private void memoryLeakFix$pruneAfterMarkPositionReplaceable(ChunkPos pos, CallbackInfo ci) {
        this.memoryLeakFix$prune(pos);
    }

    private void memoryLeakFix$prune(ChunkPos pos) {
        if (!MlfConfig.get().fixChunkTypeCache) {
            return;
        }
        long key = pos.pack();
        if (!this.updatingChunkMap.containsKey(key)) {
            this.chunkTypeCache.remove(key);
            return;
        }
        if (this.chunkTypeCache.size() > ChunkTypeCache.MAX_ENTRIES) {
            this.chunkTypeCache.clear();
        }
    }
}
