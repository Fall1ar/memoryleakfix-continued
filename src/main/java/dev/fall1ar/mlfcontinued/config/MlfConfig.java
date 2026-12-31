/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Configuration of Memory Leak Fix Continued, stored as {@code config/memoryleakfix-continued.json}.
 *
 * <p>The file is created with the defaults on first launch. Every fix can be switched off separately;
 * mixins read the values on every call, so a change made through the in-game screen or the
 * {@code /mlf} command takes effect immediately and is written back to the same file, and a change
 * made to the file by hand takes effect after a game restart (the file is read once when the mod is
 * initialised).
 *
 * <p>Until {@link #load(Path)} runs, the defaults (all fixes on) are used, so a mixin that fires
 * before the mod entrypoint still behaves like the released defaults.
 */
public final class MlfConfig {
    public static final String FILE_NAME = "memoryleakfix-continued.json";

    /** Names of the fixes as accepted by {@code /mlf fix <name> on|off}. */
    public static final String FIX_BIOME_TEMPERATURE_CACHE = "biomeTemperatureCache";
    public static final String FIX_CROSSHAIR_TARGET = "crosshairTarget";
    public static final String FIX_CHUNK_TYPE_CACHE = "chunkTypeCache";
    public static final List<String> FIXES =
            List.of(FIX_BIOME_TEMPERATURE_CACHE, FIX_CROSSHAIR_TARGET, FIX_CHUNK_TYPE_CACHE);

    public static final String MODE_PER_BIOME = "per-biome";
    public static final String MODE_SHARED = "shared";
    public static final String EVICTION_FIFO = "fifo";
    public static final String EVICTION_LRU = "lru";

    /** Smallest and largest accepted {@link #biomeTemperatureCacheEntriesPerBiome}. */
    public static final int MIN_CACHE_ENTRIES = 16;
    public static final int MAX_CACHE_ENTRIES = 65536;

    private static final Logger LOGGER = LoggerFactory.getLogger("Memory Leak Fix Continued");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final MlfConfig DEFAULTS = new MlfConfig();
    private static volatile MlfConfig instance = DEFAULTS;
    /** The file {@link #load(Path)} read; {@link #save()} writes back to it. */
    private static volatile Path configFile;

    /** Turn the biome temperature cache fix on or off. */
    public volatile boolean fixBiomeTemperatureCache = true;

    /** Turn the stale crosshair target fix on or off. */
    public volatile boolean fixCrosshairTarget = true;

    /** Turn the chunk type cache fix on or off. */
    public volatile boolean fixChunkTypeCache = true;

    /**
     * How cached biome temperatures are kept:
     * <ul>
     *   <li>{@code "per-biome"} (default) - a weak-keyed map per biome, so the cache of a biome is
     *       released as soon as the biome itself is unloaded; the hit rate matches vanilla because every
     *       biome keeps its own entries.</li>
     *   <li>{@code "shared"} - the 2.0.0 behaviour: one small map per thread shared by all biomes, with
     *       a biome identity check on every hit. Lowest memory, but biomes evict each other's entries.</li>
     * </ul>
     */
    public volatile String biomeTemperatureCacheMode = MODE_PER_BIOME;

    /** Maximum number of cached positions per biome ({@code per-biome}) or in total ({@code shared}). */
    public volatile int biomeTemperatureCacheEntriesPerBiome = 1024;

    /**
     * Eviction order inside a cache: {@code "fifo"} (default) drops the oldest inserted position like
     * vanilla, {@code "lru"} keeps recently reused positions and drops the least recently used one.
     * Measurements on a real 26.4.1 world (docs/CACHE.md) showed FIFO and LRU have the same hit rate
     * for random and local access; on a scan of more positions than the cache holds LRU thrashes (0 %
     * hits) while FIFO keeps some hits, so FIFO stays the default.
     */
    public volatile String biomeTemperatureCacheEviction = EVICTION_FIFO;

    private MlfConfig() {
    }

    public static MlfConfig get() {
        return instance;
    }

    public boolean isPerBiomeMode() {
        return !MODE_SHARED.equalsIgnoreCase(biomeTemperatureCacheMode);
    }

    public boolean isLruEviction() {
        return EVICTION_LRU.equalsIgnoreCase(biomeTemperatureCacheEviction);
    }

    public int cacheEntries() {
        return biomeTemperatureCacheEntriesPerBiome;
    }

    /** Whether the named fix is currently on; {@code false} for an unknown name. */
    public boolean isFixEnabled(String fix) {
        if (FIX_BIOME_TEMPERATURE_CACHE.equals(fix)) {
            return fixBiomeTemperatureCache;
        }
        if (FIX_CROSSHAIR_TARGET.equals(fix)) {
            return fixCrosshairTarget;
        }
        if (FIX_CHUNK_TYPE_CACHE.equals(fix)) {
            return fixChunkTypeCache;
        }
        return false;
    }

    /**
     * Switches the named fix on or off. Mixins read the field on every call, so the new value applies
     * immediately. Returns {@code false} (and changes nothing) for an unknown name.
     */
    public boolean setFixEnabled(String fix, boolean enabled) {
        if (FIX_BIOME_TEMPERATURE_CACHE.equals(fix)) {
            fixBiomeTemperatureCache = enabled;
            return true;
        }
        if (FIX_CROSSHAIR_TARGET.equals(fix)) {
            fixCrosshairTarget = enabled;
            return true;
        }
        if (FIX_CHUNK_TYPE_CACHE.equals(fix)) {
            fixChunkTypeCache = enabled;
            return true;
        }
        return false;
    }

    /**
     * Reads the config from {@code <configDir>/memoryleakfix-continued.json}, creating the file with
     * defaults when it does not exist yet. Broken files fall back to the defaults and are rewritten.
     */
    public static synchronized void load(Path configDir) {
        Path file = configDir.resolve(FILE_NAME);
        configFile = file;
        MlfConfig loaded = new MlfConfig();
        boolean rewrite = false;
        try {
            Files.createDirectories(configDir);
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    MlfConfig parsed = GSON.fromJson(reader, MlfConfig.class);
                    if (parsed != null) {
                        loaded = parsed;
                    }
                } catch (Exception e) {
                    LOGGER.warn("Could not parse {}; rewriting it with defaults: {}", file, e.toString());
                    rewrite = true;
                }
            } else {
                rewrite = true;
            }
            if (loaded.sanitize()) {
                rewrite = true;
            }
            if (rewrite) {
                try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    GSON.toJson(loaded, writer);
                    writer.write(System.lineSeparator());
                }
            }
            instance = loaded;
            LOGGER.info("Config {}: {}", file, loaded.summary());
        } catch (IOException e) {
            LOGGER.warn("Could not read or write {}; using defaults ({}): {}", file, loaded.summary(), e.toString());
            loaded.sanitize();
            instance = loaded;
        }
    }

    /**
     * Writes the current values back to the config file the mod loaded. Used by the in-game screen and
     * by {@code /mlf}, so both stay in sync with the file. Returns {@code false} if the file could not
     * be written.
     */
    public static synchronized boolean save() {
        Path file = configFile;
        if (file == null) {
            return false;
        }
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, writer);
                writer.write(System.lineSeparator());
            }
            return true;
        } catch (IOException e) {
            LOGGER.warn("Could not write {}: {}", file, e.toString());
            return false;
        }
    }

    /** Clamps values into their valid ranges. Returns {@code true} if anything had to be corrected. */
    public boolean sanitize() {
        boolean changed = false;
        if (biomeTemperatureCacheMode == null || !(biomeTemperatureCacheMode.equalsIgnoreCase(MODE_PER_BIOME)
                || biomeTemperatureCacheMode.equalsIgnoreCase(MODE_SHARED))) {
            biomeTemperatureCacheMode = MODE_PER_BIOME;
            changed = true;
        } else if (!biomeTemperatureCacheMode.equals(biomeTemperatureCacheMode.toLowerCase())) {
            biomeTemperatureCacheMode = biomeTemperatureCacheMode.toLowerCase();
            changed = true;
        }
        if (biomeTemperatureCacheEviction == null || !(biomeTemperatureCacheEviction.equalsIgnoreCase(EVICTION_LRU)
                || biomeTemperatureCacheEviction.equalsIgnoreCase(EVICTION_FIFO))) {
            biomeTemperatureCacheEviction = EVICTION_FIFO;
            changed = true;
        } else if (!biomeTemperatureCacheEviction.equals(biomeTemperatureCacheEviction.toLowerCase())) {
            biomeTemperatureCacheEviction = biomeTemperatureCacheEviction.toLowerCase();
            changed = true;
        }
        int clamped = Math.max(MIN_CACHE_ENTRIES, Math.min(biomeTemperatureCacheEntriesPerBiome, MAX_CACHE_ENTRIES));
        if (clamped != biomeTemperatureCacheEntriesPerBiome) {
            biomeTemperatureCacheEntriesPerBiome = clamped;
            changed = true;
        }
        return changed;
    }

    public String summary() {
        return "fixBiomeTemperatureCache=" + fixBiomeTemperatureCache
                + ", fixCrosshairTarget=" + fixCrosshairTarget
                + ", fixChunkTypeCache=" + fixChunkTypeCache
                + ", biomeTemperatureCache=" + biomeTemperatureCacheMode
                + "(" + biomeTemperatureCacheEntriesPerBiome + ", " + biomeTemperatureCacheEviction + ")";
    }
}
