/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge.mixin;

import dev.fall1ar.mlfcontinued.cache.ChunkTypeCacheView;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Forge 1.20.1 copy of the chunk type cache accessor: the field is named by its SRG name and not
 * remapped. The size lookup itself is the default method of {@link ChunkTypeCacheView}.
 */
@Mixin(value = ChunkMap.class, remap = false)
public interface ChunkTypeCacheAccessor extends ChunkTypeCacheView {
    @Override
    @Accessor(value = "f_140151_", remap = false)
    Long2ByteMap memoryLeakFix$chunkTypeCache();
}
