/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.cache;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import it.unimi.dsi.fastutil.longs.Long2FloatLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.world.level.biome.Biome;

import java.lang.reflect.Field;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Per-thread cache of {@code Biome.getTemperature(BlockPos, int)} results.
 *
 * <p>Vanilla keeps one {@code ThreadLocal<Long2FloatLinkedOpenHashMap>} per {@code Biome} instance.
 * A {@code ThreadLocal} value is only cleared when its key is garbage collected <em>and</em> the owning
 * thread happens to touch its {@code ThreadLocalMap} again, so every biome a thread ever sampled leaves
 * up to 1024 cached positions behind in that thread. This class replaces the per-biome {@code ThreadLocal}
 * with a single thread-local container:
 *
 * <ul>
 *   <li>{@code per-biome} mode: a {@link WeakHashMap} keyed by the {@code Biome} instance. The cache of a
 *       biome lives and dies with the biome: as soon as the biome (for example the dynamic registry of an
 *       unloaded world) is collected, its map is gone too. Each biome keeps its own
 *       {@link Long2FloatLinkedOpenHashMap}, so the hit rate is the same as vanilla; the eviction order is
 *       vanilla's FIFO by default, LRU is available in the config.</li>
 *   <li>{@code shared} mode: the 2.0.0 behaviour, one bounded map per thread shared by all biomes with a
 *       biome identity check. Smallest memory, but biomes evict each other's entries.</li>
 * </ul>
 *
 * <p>The cache is thread-confined ({@link ThreadLocal}), so the fastutil maps need no synchronisation.
 * {@link #get(Biome, long)} returns {@link Float#NaN} for a miss; vanilla biome temperatures are never
 * NaN, and a NaN would only mean the entry is recomputed.
 *
 * <p>Counters are only maintained when the JVM is started with {@code -Dmemoryleakfixcontinued.stats=true},
 * so the normal hot path is a single boolean check.
 */
public final class BiomeTemperatureCache {
    /** System property that enables the hit/miss/eviction counters (used for measurements). */
    public static final String STATS_PROPERTY = "memoryleakfixcontinued.stats";
    private static final boolean STATS_ENABLED = Boolean.getBoolean(STATS_PROPERTY);

    private static final LongAdder HITS = new LongAdder();
    private static final LongAdder MISSES = new LongAdder();
    private static final LongAdder EVICTIONS = new LongAdder();
    private static final LongAdder BIOME_MAPS_CREATED = new LongAdder();

    private static final ThreadLocal<WeakHashMap<Biome, Long2FloatLinkedOpenHashMap>> PER_BIOME =
            ThreadLocal.withInitial(WeakHashMap::new);
    private static final ThreadLocal<Long2ObjectLinkedOpenHashMap<SharedEntry>> SHARED =
            ThreadLocal.withInitial(Long2ObjectLinkedOpenHashMap::new);

    private BiomeTemperatureCache() {
    }

    /**
     * Looks up a cached temperature.
     *
     * @return the cached temperature, or {@link Float#NaN} if this position has not been cached for
     *         {@code biome} yet
     */
    public static float get(Biome biome, long pos) {
        MlfConfig config = MlfConfig.get();
        if (config.isPerBiomeMode()) {
            Long2FloatLinkedOpenHashMap map = PER_BIOME.get().get(biome);
            if (map == null) {
                if (STATS_ENABLED) {
                    MISSES.increment();
                }
                return Float.NaN;
            }
            float value = config.isLruEviction() ? map.getAndMoveToLast(pos) : map.get(pos);
            if (STATS_ENABLED) {
                if (Float.isNaN(value)) {
                    MISSES.increment();
                } else {
                    HITS.increment();
                }
            }
            return value;
        }
        Long2ObjectLinkedOpenHashMap<SharedEntry> map = SHARED.get();
        SharedEntry entry = config.isLruEviction() ? map.getAndMoveToLast(pos) : map.get(pos);
        if (entry != null && entry.biome() == biome) {
            if (STATS_ENABLED) {
                HITS.increment();
            }
            return entry.temperature();
        }
        if (STATS_ENABLED) {
            MISSES.increment();
        }
        return Float.NaN;
    }

    /** Stores a computed temperature, evicting an old entry when the cache is full. */
    public static void put(Biome biome, long pos, float temperature) {
        MlfConfig config = MlfConfig.get();
        int maxEntries = config.cacheEntries();
        if (config.isPerBiomeMode()) {
            WeakHashMap<Biome, Long2FloatLinkedOpenHashMap> maps = PER_BIOME.get();
            Long2FloatLinkedOpenHashMap map = maps.get(biome);
            if (map == null) {
                map = new Long2FloatLinkedOpenHashMap(64, 0.75f);
                map.defaultReturnValue(Float.NaN);
                maps.put(biome, map);
                if (STATS_ENABLED) {
                    BIOME_MAPS_CREATED.increment();
                }
            }
            if (map.size() >= maxEntries && !map.containsKey(pos)) {
                map.removeFirstFloat();
                if (STATS_ENABLED) {
                    EVICTIONS.increment();
                }
            }
            map.put(pos, temperature);
            return;
        }
        Long2ObjectLinkedOpenHashMap<SharedEntry> map = SHARED.get();
        if (map.size() >= maxEntries && !map.containsKey(pos)) {
            map.removeFirst();
            if (STATS_ENABLED) {
                EVICTIONS.increment();
            }
        }
        map.put(pos, new SharedEntry(biome, temperature));
    }

    /** Drops the cache of the current thread. Mostly useful for tests and measurements. */
    public static void clearCurrentThread() {
        PER_BIOME.remove();
        SHARED.remove();
    }

    // ------------------------------------------------------------------------------------------
    // Statistics (only counted with -Dmemoryleakfixcontinued.stats=true)
    // ------------------------------------------------------------------------------------------

    public static void resetStats() {
        HITS.reset();
        MISSES.reset();
        EVICTIONS.reset();
        BIOME_MAPS_CREATED.reset();
    }

    public static Stats snapshot() {
        int maps = 0;
        long entries = 0;
        long bytes = 0;
        MlfConfig config = MlfConfig.get();
        if (config.isPerBiomeMode()) {
            for (Long2FloatLinkedOpenHashMap map : PER_BIOME.get().values()) {
                maps++;
                entries += map.size();
                bytes += floatMapBytes(map);
            }
        } else {
            Long2ObjectLinkedOpenHashMap<SharedEntry> map = SHARED.get();
            maps = map.isEmpty() ? 0 : 1;
            entries = map.size();
            bytes = objectMapBytes(map);
        }
        return new Stats(HITS.sum(), MISSES.sum(), EVICTIONS.sum(), BIOME_MAPS_CREATED.sum(), maps, entries, bytes);
    }

    private static final Field FLOAT_KEY = field(Long2FloatLinkedOpenHashMap.class, "key");
    private static final Field FLOAT_VALUE = field(Long2FloatLinkedOpenHashMap.class, "value");
    private static final Field FLOAT_LINK = field(Long2FloatLinkedOpenHashMap.class, "link");
    private static final Field OBJECT_KEY = field(Long2ObjectLinkedOpenHashMap.class, "key");
    private static final Field OBJECT_VALUE = field(Long2ObjectLinkedOpenHashMap.class, "value");
    private static final Field OBJECT_LINK = field(Long2ObjectLinkedOpenHashMap.class, "link");

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Exception e) {
            return null;
        }
    }

    private static long arrayBytes(Field field, Object map, int elementSize) {
        if (field == null) {
            return -1;
        }
        try {
            Object array = field.get(map);
            if (array == null) {
                return 0;
            }
            int length = java.lang.reflect.Array.getLength(array);
            return (long) length * elementSize;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Deep size of the fastutil arrays of one {@code Long2FloatLinkedOpenHashMap}, in bytes. */
    private static long floatMapBytes(Long2FloatLinkedOpenHashMap map) {
        long key = arrayBytes(FLOAT_KEY, map, 8);
        long value = arrayBytes(FLOAT_VALUE, map, 4);
        long link = arrayBytes(FLOAT_LINK, map, 8);
        if (key < 0 || value < 0 || link < 0) {
            return -1;
        }
        return key + value + link + 64; // 64: the map object itself (header + fields)
    }

    /** Deep size of the fastutil arrays of one {@code Long2ObjectLinkedOpenHashMap<SharedEntry>}, in bytes. */
    private static long objectMapBytes(Long2ObjectLinkedOpenHashMap<SharedEntry> map) {
        long key = arrayBytes(OBJECT_KEY, map, 8);
        long value = arrayBytes(OBJECT_VALUE, map, 8);
        long link = arrayBytes(OBJECT_LINK, map, 8);
        if (key < 0 || value < 0 || link < 0) {
            return -1;
        }
        // 64: map object, 24 per entry: SharedEntry record (16) + its Biome reference slot (8)
        return key + value + link + 64 + 24L * map.size();
    }

    /** Counters and current-thread footprint of the cache. */
    public record Stats(long hits, long misses, long evictions, long biomeMapsCreated,
                        int currentThreadMaps, long currentThreadEntries, long currentThreadBytes) {
        public long lookups() {
            return hits + misses;
        }

        public double hitRate() {
            long lookups = lookups();
            return lookups == 0 ? 0.0 : (double) hits / (double) lookups;
        }

        public String summary() {
            return String.format(
                    "lookups=%d hits=%d misses=%d hitRate=%.1f%% evictions=%d mapsCreated=%d currentThreadMaps=%d currentThreadEntries=%d currentThreadBytes=%d",
                    lookups(), hits, misses, hitRate() * 100.0, evictions, biomeMapsCreated,
                    currentThreadMaps, currentThreadEntries, currentThreadBytes);
        }
    }

    private record SharedEntry(Biome biome, float temperature) {
    }
}
