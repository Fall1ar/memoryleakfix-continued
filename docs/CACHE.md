# Biome temperature cache: design and measurements

## The leak in vanilla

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

Start the game or server with `-Dmemoryleakfixcontinued.stats=true` to enable counters (hits, misses, evictions, biome maps created, live maps, entries and estimated bytes for the current thread). They are exposed through `BiomeTemperatureCache.snapshot()`, `summary()` and `hitRate()`. With the property off (the default) no counters are touched; the only cost is one `NaN` check per lookup.
