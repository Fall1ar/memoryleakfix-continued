/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.chunkmap;

import dev.fall1ar.mlfcontinued.cache.ChunkTypeCacheView;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes {@code ChunkMap.chunkTypeCache} so {@code /mlf stats} can report its size. */
@Mixin(ChunkMap.class)
public interface ChunkTypeCacheAccessor extends ChunkTypeCacheView {
    @Override
    @Accessor("chunkTypeCache")
    Long2ByteMap memoryLeakFix$chunkTypeCache();
}
