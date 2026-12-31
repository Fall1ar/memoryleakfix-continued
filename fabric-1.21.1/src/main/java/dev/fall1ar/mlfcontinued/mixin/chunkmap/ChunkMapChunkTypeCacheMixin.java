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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bounds {@code ChunkMap.chunkTypeCache}, which vanilla never cleans up. Same fix as the 26.4.1 mixin
 * ({@code dev.fall1ar.mlfcontinued.mixin.chunkmap.ChunkMapChunkTypeCacheMixin} in the 26.4.1 source
 * set); in 1.20.1 and 1.21.1 {@code markPosition} returns the previous value, hence the returnable
 * callback.
 *
 * <p>{@code scheduleUnload} (HEAD) drops the entry of a chunk that leaves the map, and
 * {@code markPosition} / {@code markPositionReplaceable} (TAIL) drop it again when the position is no
 * longer tracked in {@code updatingChunkMap} (an unload save writes it back after
 * {@code scheduleUnload} already ran) and clear the map if it ever grows past
 * {@link ChunkTypeCache#MAX_ENTRIES}. A miss only costs one disk read in {@code isExistingChunkFull}.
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
    private void memoryLeakFix$pruneAfterMarkPosition(ChunkPos pos, ChunkType type, CallbackInfoReturnable<Byte> cir) {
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
        long key = pos.toLong();
        if (!this.updatingChunkMap.containsKey(key)) {
            this.chunkTypeCache.remove(key);
            return;
        }
        if (this.chunkTypeCache.size() > ChunkTypeCache.MAX_ENTRIES) {
            this.chunkTypeCache.clear();
        }
    }
}
