# Cache design and measurements

This page describes the two caches the mod touches: the biome temperature cache (first sections) and `ChunkMap.chunkTypeCache` (at the end).

## Biome temperature cache: the leak in vanilla

`Biome` keeps a `ThreadLocal<Long2FloatLinkedOpenHashMap>` called `temperatureCache`. Each thread that ever asks a biome for a temperature gets its own 1024-entry map, and that map stays reachable through the `ThreadLocal` of the `Biome` instance as long as the biome object is loaded. With every biome and every worker thread (chunk generation, worldgen, rendering) this adds up to thousands of maps that are never released, and on a dynamic-registry or datapack-heavy server biomes can be reloaded while old maps stay alive. Memory Leak Fix 1.1.5 replaced the per-biome map with one shared per-thread map keyed by block position, which removed the leak but could return the temperature of a different biome that happened to sit at the same coordinates.

## What 2.1.0 does

`BiomeTemperatureCacheMixin` intercepts `Biome.getTemperature(BlockPos, int)` and delegates to `BiomeTemperatureCache`, which keeps per-thread caches and still calls the vanilla `getHeightAdjustedTemperature(BlockPos, int)` (through an accessor invoker) on a miss. The vanilla `temperatureCache` field is no longer written to, so it stays empty.

Two modes, selectable in `config/memoryleakfix-continued.json`:

- **`per-biome` (default)** — `ThreadLocal<WeakHashMap<Biome, Long2FloatLinkedOpenHashMap>>`. Every biome gets its own bounded map, exactly like vanilla, but the key is weak: as soon as the `Biome` instance is unloaded and nothing else references it, the whole map for that biome becomes collectable. Weak keys are compared by identity, which is correct here because biome instances are singletons per registry.
- **`shared`** — the 2.0.0 behaviour: one `Long2ObjectLinkedOpenHashMap` per thread storing `(biome, temperature)` pairs, checked by biome identity on lookup. Lowest memory, but biomes evict each other's entries.

Capacity per map (per biome in `per-biome`, total in `shared`) is configurable (16 – 65536, default 1024, same as vanilla), and eviction is either `fifo` (default, drops the oldest inserted position like vanilla `removeFirstFloat`) or `lru` (`getAndMoveToLast` on a hit).

## Measurements on a real 26.4.1 world

A temporary benchmark (not shipped) ran on a Fabric 26.4.1 dedicated server with a real overworld, seed 20261230, 61 loaded chunks (5×5 spawn area plus a diagonal strip to ±20 chunks), 3904 sampled positions in 6 distinct biomes, sea level 63. Correctness was checked alongside: 600 comparisons of `warmEnoughToRain`, `coldEnoughToSnow` and `shouldMeltFrozenOceanIcebergSlightly` against the uncached `getHeightAdjustedTemperature` gave 0 mismatches in every run.

Three workloads:

- **W1** random access: 20 ticks × 500 random positions (10,000 lookups), similar to many players or random ticking sampling far-apart positions.
- **W2** spread scan: 1500 spread positions visited 8 times (12,000 lookups), similar to worldgen or structure search walking a large area.
- **W3** local access: 128 positions close together visited 20 times (2560 lookups), similar to a player standing still or rendering one chunk.

| Mode | Capacity | Eviction | W1 hit rate | W2 hit rate | W3 hit rate | Entries (thread) | Bytes (thread) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| per-biome | 256 | lru | 20.0 % | 22.1 % | 95.4 % | 999 | 41,464 |
| per-biome | 512 | fifo | 28.0 % | 22.9 % | 95.8 % | 1379 | 51,704 |
| **per-biome** | **1024** | **fifo** | **39.7 %** | **61.2 %** | **96.5 %** | **1891** | **72,184** |
| per-biome | 1024 | lru | 39.5 % | 24.3 % | 96.5 % | 1891 | 72,184 |
| per-biome | 2048 | fifo | 57.8 % | 94.7 % | 98.6 % | 2915 | 113,144 |
| per-biome | 2048 | lru | 57.9 % | 95.8 % | 98.3 % | 2915 | 113,144 |
| shared (2.0.0) | 1024 | fifo | 24.5 % | 1.5 % | 96.3 % | 1024 | 73,816 |

Heap used after a full GC was 231 – 233 MB in every run, i.e. the difference between configurations is lost in noise at the whole-heap level. The per-thread numbers are exact: they are computed from the fastutil map internals (key, value and link arrays plus a fixed 64 bytes per map). That works out to roughly 38.6 bytes per cached entry.

### What the numbers say

- **Per-biome beats shared on every workload at the same memory cost.** At 1024 entries the per-biome cache has the same footprint as the shared one (72 KB vs 74 KB per thread for the 6 biomes of the test) but hits 39.7 % vs 24.5 % on random access and 61.2 % vs 1.5 % on the spread scan, because biomes no longer evict each other. Local access is identical (about 96 %).
- **FIFO is as good as LRU and safer.** On random and local access they are within noise. On the spread scan with 1024 entries LRU collapses to 24.3 % (the 1500-position cycle is larger than the cache, so every access evicts the entry that will be needed next) while FIFO keeps 61.2 %. That is why FIFO stays the default, matching vanilla's eviction order.
- **Capacity is a simple trade-off.** 1024 keeps vanilla parity. 2048 roughly doubles hits on the spread scan (94.7 %) for about 40 KB more per thread; it is the first thing to try if a heavy worldgen pack shows misses. 256 / 512 save memory but lose a lot of hits.

### Memory compared with vanilla

Vanilla keeps one 1024-entry map per biome per thread and never releases them, including biomes that are no longer used. The fix keeps the same capacity per active biome but releases a biome's map when the biome object is collected, and the `shared` mode caps a thread at one map no matter how many biomes exist. For a thread that touches all biomes both approaches are similar; the difference is that nothing leaks after a biome is unloaded.

## Statistics for server owners

The counters (lookups, hits, misses, hit rate, evictions, biome maps created, live maps, entries and estimated bytes for the current thread) are always on. They are `LongAdder`s updated on the slow path of a lookup (a miss or a new entry), and are exposed through `BiomeTemperatureCache.snapshot()`, `summary()` and `hitRate()`. In game or on the server console, `/mlf stats` prints them together with the chunk type cache sizes, and `/mlf stats reset` zeroes them; see [CONFIG.md](CONFIG.md#changing-settings-in-game). The earlier `-Dmemoryleakfixcontinued.stats=true` flag is no longer needed.

## ChunkMap.chunkTypeCache

This section covers the second cache the mod touches: `ChunkMap.chunkTypeCache`, a `Long2ByteOpenHashMap` that vanilla creates for every level.

### The leak in vanilla

`markPosition(ChunkPos, ChunkType)` and `markPositionReplaceable(ChunkPos)` write one byte for a chunk position: `1` for a full chunk, `-1` for a proto chunk. They are called whenever a chunk is loaded from disk, created, or saved. The only reader is `isExistingChunkFull(ChunkPos)`, which uses the byte to decide whether a chunk has to be read from disk before it is saved. Vanilla never removes or clears anything, so the map keeps one entry for every chunk position a world has touched in the session: walking in one direction, exploring with a player, or running worldgen over new terrain all grow it, and it only shrinks when the server or client stops.

NeoForge 26.4.1 and 21.1 already patch this: their `ChunkMap.scheduleUnload` lambda removes the entry after the chunk is saved (`// Neo: Prevent chunk type cache from permanently retaining data for unloaded chunks`). Fabric and Forge 1.20.1 use vanilla code and do not.

### The fix

`ChunkMapChunkTypeCacheMixin` adds two hooks, both controlled by `fixChunkTypeCache` (default `true`):

- `scheduleUnload` (HEAD): drop the entry of the chunk that is leaving the map.
- `markPosition` and `markPositionReplaceable` (TAIL): the unload save runs after `scheduleUnload` and writes the position back through `markPosition`. If the position is no longer in `updatingChunkMap`, nothing will read that entry again, so it is dropped again right away. The same hook clears the whole map if it ever grows past 65,536 entries (`ChunkTypeCache.MAX_ENTRIES`), which bounds it even if a future version moves the unload path.

`isExistingChunkFull` is not changed. A missing entry is exactly the state a fresh chunk map is in: the method reads the chunk from disk, calls `markPosition` and answers the same as before. The only cost of a miss is that one disk read, which vanilla already does the first time it sees a position. Entries for chunks that are still loaded stay in the map, so saving a loaded chunk never has to read it back from disk.

The fix is in every target: 26.4.1 (Fabric and NeoForge), 1.21.1 (Fabric and NeoForge) and 1.20.1 (Fabric and Forge). On 1.20.1 the chunk type enum is still `ChunkStatus.ChunkType`, so that target has its own copy of the mixin; the Forge jar uses the SRG names with `remap = false`. On NeoForge, where the removal is already there, the fix is harmless and adds the size cap.

### Measurement on a dedicated server

A dedicated Fabric server on a fresh flat world, driven through its console: 768 chunks far from spawn were force-loaded with three `/forceload` commands, allowed to load, then all force-loaded chunks were removed with `/forceload remove all` and the server was given time to save and unload them. `/mlf stats` was read at each step; the numbers are the `Chunk type cache: total=... entries` line, overworld only (the other dimensions stayed at 0).

| Version (Fabric) | `fixChunkTypeCache` | After startup | 768 chunks force-loaded | After unload | After `save-all flush` |
| --- | --- | --- | --- | --- | --- |
| 26.4.1 | `true` | 0 | 783 | 0 | 0 |
| 26.4.1 | `false` | 529 | 783 | 783 | 783 |
| 1.21.1 | `true` | 841 | 2605 – 3949 | 841 | 841 |
| 1.21.1 | `false` | 841 | 3949 | 3949 | 3949 |
| 1.20.1 | `true` | 2025 | 3789 – 5156 | 2025 | 2025 |
| 1.20.1 | `false` | 2025 | 5133 | 5133 | 5133 |

With the fix the count comes back to its start-up value: the cache only holds positions of chunks the server still tracks. On 1.21.1 and 1.20.1 a freshly started flat world has already saved its spawn chunks (841 and 2025 entries), and force-loading a region makes the game generate proto chunks in a ring around it, so the count while loaded is well above 768 plus the start-up value; those proto chunks leave the cache as they finish and unload, which is why the loaded column is a range (the two runs read it at slightly different times). The 26.4.1 server starts with no entries at all, and its 783 while loaded are the 768 force-loaded chunks plus 15 chunks around them. On the first 1.21.1 and 1.20.1 runs the unload was read after 45 s, when part of the 768-chunk unload was still in progress (1570 and 2866 entries); the numbers above are from the run that waited for it.

Without the fix nothing ever leaves: the loaded count is still there after the unload and after `save-all flush`, and every chunk the world touches afterwards adds to it.

Each entry is a long key and a byte value in an open-addressing table (about 12 bytes per entry at the default 0.75 load factor, plus the table itself). 768 entries are a few kilobytes; the problem is that the count has no upper bound, and a long-running server or a client that explores a large world keeps every position it has ever seen for the whole session. The `ChunkTypeCache.MAX_ENTRIES` cap is the backstop; the unload hooks keep the map at the number of tracked chunks in normal play.
