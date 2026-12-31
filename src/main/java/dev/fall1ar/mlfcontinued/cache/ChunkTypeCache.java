/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.cache;

/**
 * Bookkeeping for the chunk type cache fix ({@code ChunkMap.chunkTypeCache}).
 *
 * <p>Vanilla keeps a {@code Long2ByteOpenHashMap} per {@code ChunkMap} that remembers whether the chunk
 * on disk at a position is a full chunk ({@code 1}), a protochunk or absent ({@code -1}). It is written
 * by {@code markPosition} and {@code markPositionReplaceable} for every chunk position that is loaded,
 * created or saved, and vanilla never removes anything from it, so it grows by one entry for every
 * position a world has ever touched. An entry is only an optimisation: {@code isExistingChunkFull}
 * re-reads the chunk from disk on a miss, so dropping entries is always correct.
 *
 * <p>The mixin removes an entry when its chunk is unloaded (and again if the unload save writes it
 * back), which keeps the map at roughly the number of loaded chunks. {@link #MAX_ENTRIES} is the hard
 * upper bound per {@code ChunkMap} on top of that: when it is exceeded the map is cleared, which costs
 * nothing but a few disk reads on the next protochunk saves.
 */
public final class ChunkTypeCache {
    /** Hard upper bound on the entries kept in one {@code ChunkMap.chunkTypeCache} (about 1 MB). */
    public static final int MAX_ENTRIES = 65536;

    private ChunkTypeCache() {
    }
}
