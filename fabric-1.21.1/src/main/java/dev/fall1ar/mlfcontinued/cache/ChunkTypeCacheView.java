/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.cache;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;

/**
 * Read-only view of the vanilla {@code ChunkMap.chunkTypeCache} of a level, used by the {@code /mlf}
 * statistics. The chunk type cache accessor mixin adds this interface to {@code ChunkMap}; keeping the
 * size lookup as a default method here means the command does not depend on where each build declares
 * the accessor (the Forge build has its own copy that names the field by its SRG name).
 */
public interface ChunkTypeCacheView {
    /** The vanilla chunk type cache map. */
    Long2ByteMap memoryLeakFix$chunkTypeCache();

    /** Number of cached chunk positions in the map, or {@code -1} if it could not be read. */
    default int memoryLeakFix$chunkTypeCacheSize() {
        Long2ByteMap map = this.memoryLeakFix$chunkTypeCache();
        return map == null ? -1 : map.size();
    }
}
