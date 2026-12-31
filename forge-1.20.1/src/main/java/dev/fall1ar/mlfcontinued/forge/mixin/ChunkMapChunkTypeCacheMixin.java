/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge.mixin;

import dev.fall1ar.mlfcontinued.cache.ChunkTypeCache;
import dev.fall1ar.mlfcontinued.config.MlfConfig;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.20.1 build of the {@code ChunkMap.chunkTypeCache} fix. Same logic as the Fabric mixin, but
 * every member of the target class is named with its SRG name because the Forge production runtime
 * uses SRG names and this build ships no refmap:
 * <ul>
 *   <li>{@code chunkTypeCache} = {@code f_140151_}, {@code updatingChunkMap} = {@code f_140129_}</li>
 *   <li>{@code scheduleUnload(long, ChunkHolder)} = {@code m_140181_}</li>
 *   <li>{@code markPosition(ChunkPos, ChunkStatus.ChunkType)} = {@code m_140229_}</li>
 *   <li>{@code markPositionReplaceable(ChunkPos)} = {@code m_140422_}</li>
 * </ul>
 * {@code scheduleUnload} (HEAD) drops the entry of a chunk that leaves the map, and
 * {@code markPosition} / {@code markPositionReplaceable} (TAIL) drop it again when the position is no
 * longer tracked in {@code updatingChunkMap} and clear the map if it ever grows past
 * {@link ChunkTypeCache#MAX_ENTRIES}. A miss only costs one disk read in {@code isExistingChunkFull}.
 */
@Mixin(value = ChunkMap.class, remap = false)
public abstract class ChunkMapChunkTypeCacheMixin {
    @Shadow
    @Final
    private Long2ByteMap f_140151_;

    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> f_140129_;

    @Inject(method = "m_140181_(JLnet/minecraft/server/level/ChunkHolder;)V", at = @At("HEAD"), remap = false)
    private void memoryLeakFix$forgetUnloadingChunk(long pos, ChunkHolder chunkHolder, CallbackInfo ci) {
        if (MlfConfig.get().fixChunkTypeCache) {
            this.f_140151_.remove(pos);
        }
    }

    @Inject(method = "m_140229_(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/ChunkStatus$ChunkType;)B",
            at = @At("TAIL"), remap = false)
    private void memoryLeakFix$pruneAfterMarkPosition(ChunkPos pos, ChunkStatus.ChunkType type,
                                                      CallbackInfoReturnable<Byte> cir) {
        this.memoryLeakFix$prune(pos);
    }

    @Inject(method = "m_140422_(Lnet/minecraft/world/level/ChunkPos;)V", at = @At("TAIL"), remap = false)
    private void memoryLeakFix$pruneAfterMarkPositionReplaceable(ChunkPos pos, CallbackInfo ci) {
        this.memoryLeakFix$prune(pos);
    }

    private void memoryLeakFix$prune(ChunkPos pos) {
        if (!MlfConfig.get().fixChunkTypeCache) {
            return;
        }
        long key = pos.toLong();
        if (!this.f_140129_.containsKey(key)) {
            this.f_140151_.remove(key);
            return;
        }
        if (this.f_140151_.size() > ChunkTypeCache.MAX_ENTRIES) {
            this.f_140151_.clear();
        }
    }
}
