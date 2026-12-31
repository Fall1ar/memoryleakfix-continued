# Changelog

This project follows the versioning style of Nightfall: 2.0.0 is the first release of the continuation for a new Minecraft version.

## 2.2.0 — 2026-12-31
### Added
- `/mlf` command on every target: `status` (active fixes, cache settings, chunk type cache size per dimension), `stats` (biome temperature cache hits, misses, hit rate, evictions, per-thread entries and bytes, chunk type cache size), `stats reset`, `fix <name> on|off`, `cache mode per-biome|shared`, `cache entries <n>` (16 – 65536), `cache eviction fifo|lru`. Every change applies immediately and rewrites `config/memoryleakfix-continued.json`. `status` and `stats` are readable by anyone who can run commands; changing anything needs permission level 2. Tab completion for fix names, and clear error messages for unknown fixes and out-of-range numbers.
- In-game settings screen on every target: Mod Menu on Fabric, the config button of the mod in the NeoForge mod list, the Forge mods screen on Forge 1.20.1. A button for each of the three fixes, the cache mode, the eviction order, the cache size (cycles through 64, 256, 1024, 4096, 16384) and Done; every click applies immediately and saves to the same JSON as the command.
- `fixChunkTypeCache` config key (default `true`), also switchable from `/mlf fix chunkTypeCache on|off` and the screen.
### Fixed
- `ChunkMap.chunkTypeCache` leak: the map is filled by `markPosition` / `markPositionReplaceable` for every chunk position ever saved or loaded and was never cleared. The fix drops the entry when a chunk leaves the chunk map (`scheduleUnload`), drops it again after an unload save writes it back, and clears the map if it ever passes 65,536 entries; a miss only costs one disk read in `isExistingChunkFull`. Measured on a 26.4.1 dedicated server with 768 force-loaded chunks: with the fix off 529 → 783 → 783 entries after unload and save; with the fix on 0 → 783 → 0. Same check on Fabric 1.21.1 (841 → 3949 → 3949 with the fix off, 841 → 2605 → 841 with the fix on) and Fabric 1.20.1 (2025 → 5133 → 5133 with the fix off, 2025 → 3789 → 2025 with the fix on); details in [docs/CACHE.md](docs/CACHE.md). NeoForge already removes the entry in `scheduleUnload`; the mod's prune and size cap still apply there.
### Changed
- Biome temperature cache counters are always on (a `LongAdder` add per lookup); `-Dmemoryleakfixcontinued.stats=true` is no longer needed and `/mlf stats` reads the counters on demand.
- [docs/CONFIG.md](docs/CONFIG.md), [docs/CACHE.md](docs/CACHE.md), [docs/BACKPORTS.md](docs/BACKPORTS.md) and [docs/LEAK_AUDIT_26.4.1.md](docs/LEAK_AUDIT_26.4.1.md) updated for the new fix, the command and the screen.
## 2.1.0 — 2026-12-30

### Added

- Per-fix JSON config at `config/memoryleakfix-continued.json`: `fixBiomeTemperatureCache`, `fixCrosshairTarget`, `biomeTemperatureCacheMode` (`per-biome` or `shared`), `biomeTemperatureCacheEntriesPerBiome` (16 – 65536, default 1024) and `biomeTemperatureCacheEviction` (`fifo` or `lru`). Invalid values are corrected and the file is rewritten; see [docs/CONFIG.md](docs/CONFIG.md).
- Cache statistics on demand: `-Dmemoryleakfixcontinued.stats=true` logs hits, misses and entry counts for the biome temperature cache.
- `scripts/smoke-test.sh`: builds a target, starts a dedicated server headless and checks the log for the active line, the config line, `Done (`, mixin apply failures and dependency errors.
- GitHub Actions workflow (`.github/workflows/ci.yml`) with one job per target: smoke test for the Fabric and NeoForge targets, build for Forge 1.20.1, jars uploaded as artifacts.
- Backports, each its own Gradle project and jar: Fabric 1.21.1, NeoForge 1.21.1, Fabric 1.20.1 and Forge 1.20.1 (`memoryleakfix-continued-2.1.0-<loader>-<minecraft>.jar`). The Forge jar uses SRG-named mixins with `remap = false` and is re-obfuscated to SRG by the Forge renamer.
- Documentation: [docs/CACHE.md](docs/CACHE.md), [docs/CONFIG.md](docs/CONFIG.md), [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md), [docs/BACKPORTS.md](docs/BACKPORTS.md), [docs/LEAK_AUDIT_26.4.1.md](docs/LEAK_AUDIT_26.4.1.md).

### Changed

- Biome temperature cache rewritten. Entries are keyed weakly by biome (a `WeakHashMap` per thread, so a biome that is no longer referenced takes its cache with it) and hold a bounded position-to-temperature map per biome; a shared mode is still available. Measured on a real 26.4.1 overworld (seed 20261230, 61 chunks, 3904 positions, 6 biomes): default per-biome FIFO with 1024 entries gives 39.7 % / 61.2 % / 96.5 % hit rate on random, spread and local access, about 72 KB per thread and 38.6 bytes per entry; correctness check over 600 temperature lookups with no mismatch.
- Crosshair target fix narrowed: the stale `crosshairPickEntity` and `hitResult` are cleared at the head of `Minecraft#pick(float)` on 26.4.1 and `GameRenderer#pick(float)` on 1.21.1 and 1.20.1, instead of every tick in `runTick`. On the normal path vanilla overwrites both fields right away; on the early-return paths the stale reference is dropped.
- Compatibility pass on 26.4.1 with Sodium 0.9.4, Lithium 0.27.1 and FerriteCore 9.0.0: no mixin overlap; all three start and run together with this mod. Notes in [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).
- Mod description in the metadata is now the same short sentence on every target; version and loader details live in the jar name, `fabric.mod.json` / `mods.toml` dependencies and this changelog.

### Audited

- 26.4.1 searched for new memory leaks (client rendering buffers and render targets, sound engine, chunk and level caches, GUI screens, server per-player and per-tick collections) by scanning the named jar for collection fields that grow without a matching removal and reading each candidate in decompiled form. No new unbounded leak was confirmed. Long-standing growth that also exists in 1.21.1 (`ChunkMap.chunkTypeCache`, `SectionStorage.storage`, `PlayerSocialManager.discoveredNamesToUUID`) is recorded in [docs/LEAK_AUDIT_26.4.1.md](docs/LEAK_AUDIT_26.4.1.md).

## 2.0.0 — Minecraft 26.4.1 (Fabric) — 2026-12-30

First release of Memory Leak Fix Continued, an unofficial fork of Memory Leak Fix 1.1.5 by FxMorin ported to Minecraft 26.4.1.

### Ported

- Biome temperature cache leak: the per-biome `ThreadLocal` cache in `Biome` is replaced by one bounded per-thread cache (1024 entries) shared by all biomes. Entries remember the biome they were computed for, so two biomes at the same coordinates never share a temperature.
- Crosshair target leak: `Minecraft.crosshairPickEntity` and `Minecraft.hitResult` are cleared at the start of `runTick(boolean)`.

### Removed

- Huge screenshot leak: fixed by Mojang, the old code path no longer exists.
- `TextureUtil.readResource` buffer leak: fixed upstream.
- `TagKey` strong interner: fixed upstream.
- Entity memory leak (MC-260605): fixed in 1.19.4.
- Drowned navigation leak: only affected 1.16.3 – 1.16.5.
- Architectury multi-loader build, the custom mixin config plugin, version annotations and reflection helpers.

### Changed

- Two plain loader projects that share the same mixins: Fabric (root, Fabric Loom 1.20, Fabric Loader 0.20.1+) and NeoForge (`neoforge/`, ModDevGradle 2.0, NeoForge 26.4.1.7-beta). Minecraft 26.4.1, Java 25.
- Separate jars per loader: `memoryleakfix-continued-2.0.0-fabric-26.4.1.jar` and `memoryleakfix-continued-2.0.0-neoforge-26.4.1.jar`.
- New mod id `memoryleakfixcontinued`, new package `dev.fall1ar.mlfcontinued`, new icon and description; the original `LICENSE` (LGPL-2.1-only) is kept unchanged and modified files say so in their headers.
- No Fabric API dependency; tested with Fabric API 0.170.1+26.4.1.
