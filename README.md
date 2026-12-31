# Memory Leak Fix Continued

<img src="docs/icon.png" alt="Memory Leak Fix Continued icon" width="128" align="right" />

**Unofficial continuation of [Memory Leak Fix](https://github.com/fxmorin/memoryLeakFix) by FxMorin, keeping its memory leak fixes alive on modern Minecraft.**

This project is not affiliated with, sponsored by or endorsed by the original author. The original mod is archived and was last updated for Minecraft 1.20.4; this fork keeps the fixes that are still needed, adapted to current Minecraft versions.

## What it fixes

Memory Leak Fix contained seven fixes. On current versions two of the original leaks are still there, plus one long-standing chunk cache that this fork fixes as well:

| Leak | Still present? | In this fork |
| --- | --- | --- |
| Per-biome temperature cache (a `ThreadLocal` map held by every `Biome` instance) | Yes | Fixed, reimplemented as a bounded per-biome cache |
| Stale crosshair target entity / hit result kept in `Minecraft` after the target is gone | Yes | Fixed, narrowed to `pick(float)` / `GameRenderer#pick` |
| `ChunkMap.chunkTypeCache` (one byte per chunk position ever loaded, never removed) | Yes, in 26.4.1, 1.21.1 and 1.20.1 | Fixed, entries are dropped when the chunk leaves the chunk map |
| Huge screenshot buffer never freed | Fixed by Mojang | Removed |
| `TextureUtil.readResource` buffer leak on exception | Fixed upstream | Removed |
| `TagKey` strong interner (1.18.2 only) | Fixed upstream (weak interner) | Removed |
| Entity memory leak (MC-260605, up to 1.19.3) | Fixed in 1.19.4 | Removed |
| Drowned navigation leak (1.16.3 – 1.16.5 only) | Not applicable since 1.16.5 | Removed |

The per-fix audit with the classes and methods that were checked is in [docs/AUDIT.md](docs/AUDIT.md). The search for new leaks in 26.4.1 is in [docs/LEAK_AUDIT_26.4.1.md](docs/LEAK_AUDIT_26.4.1.md).

## Supported versions

Every target is its own Gradle project and produces one jar named `memoryleakfix-continued-<version>-<loader>-<minecraft>.jar`.

| Minecraft | Loader | Java | Project | Jar |
| --- | --- | --- | --- | --- |
| 26.4.1 | Fabric (Loader 0.20.1+) | 25 | repository root | `memoryleakfix-continued-<version>-fabric-26.4.1.jar` |
| 26.4.1 | NeoForge (26.4.1.7-beta+) | 25 | `neoforge/` | `memoryleakfix-continued-<version>-neoforge-26.4.1.jar` |
| 1.21.1 | Fabric (Loader 0.16.14+) | 21 | `fabric-1.21.1/` | `memoryleakfix-continued-<version>-fabric-1.21.1.jar` |
| 1.21.1 | NeoForge (21.1.269+) | 21 | `neoforge-1.21.1/` | `memoryleakfix-continued-<version>-neoforge-1.21.1.jar` |
| 1.20.1 | Fabric (Loader 0.16.14+) | 17 | `fabric-1.20.1/` | `memoryleakfix-continued-<version>-fabric-1.20.1.jar` |
| 1.20.1 | Forge (47.4.32+) | 17 | `forge-1.20.1/` | `memoryleakfix-continued-<version>-forge-1.20.1.jar` |

Both the client and a dedicated server are supported. The Fabric jars need only Fabric Loader (no Fabric API); the NeoForge and Forge jars need only their loader. Which fixes apply on each version, and how each target was verified, is in [docs/BACKPORTS.md](docs/BACKPORTS.md).

## Configuration

Every fix can be switched off individually, and the biome temperature cache can be tuned, in `config/memoryleakfix-continued.json`:

```json
{
  "fixBiomeTemperatureCache": true,
  "fixCrosshairTarget": true,
  "fixChunkTypeCache": true,
  "biomeTemperatureCacheMode": "per-biome",
  "biomeTemperatureCacheEntriesPerBiome": 1024,
  "biomeTemperatureCacheEviction": "fifo"
}
```

The file is created with defaults on first start; out-of-range or unknown values are corrected and the file is rewritten. All fields are described in [docs/CONFIG.md](docs/CONFIG.md); the cache design and measurements are in [docs/CACHE.md](docs/CACHE.md).

Settings can be changed in game without editing the file or restarting:

- **Settings screen**: Mod Menu on Fabric, the config button of the mod on NeoForge, the mods screen on Forge. It toggles each fix and cycles the cache mode, eviction order and cache size, and saves the same `config/memoryleakfix-continued.json`.
- **`/mlf` command**: `status` and `stats` print the active settings, the biome temperature cache counters (lookups, hits, misses, hit rate, evictions, live maps, entries, bytes) and the size of `ChunkMap.chunkTypeCache` per dimension; `stats reset` zeroes the counters; `fix <name> on|off`, `cache mode`, `cache eviction` and `cache entries <n>` change the settings. Every change applies immediately and is saved to the file.

## What changed in 2.2.0

- **`ChunkMap.chunkTypeCache` leak fixed.** Vanilla keeps a byte for every chunk position a world has ever loaded and never removes it. The fix drops the entry when the chunk leaves the chunk map and clears the map if it ever passes 65,536 entries, without changing `isExistingChunkFull` (a missing entry only costs one disk read). Measured on a dedicated server: loading and unloading 768 forceloaded chunks leaves the map at 783 entries with the fix off and at 0 with the fix on (see [docs/CACHE.md](docs/CACHE.md#chunkmapchunktypecache)).
- **`/mlf` command** on every target: live cache statistics and switching fixes, cache mode, eviction and cache size at runtime, saved to the config file.
- **In-game settings screen** on Fabric (Mod Menu), NeoForge and Forge 1.20.1, writing the same config file.
- **Biome temperature cache counters are always on**, so `/mlf stats` works without a JVM flag.

## Installation

Download the jar for your Minecraft version and loader from [Releases](https://github.com/Fall1ar/memoryleakfix-continued/releases/latest) and put it in your `mods` folder. Do not install two jars of this mod at once.

## Building from source

Each target is built from its own directory:

```bash
./gradlew build                          # Fabric 26.4.1
cd neoforge && ./gradlew build           # NeoForge 26.4.1
cd fabric-1.21.1 && ./gradlew build      # Fabric 1.21.1
cd neoforge-1.21.1 && ./gradlew build    # NeoForge 1.21.1
cd fabric-1.20.1 && ./gradlew build      # Fabric 1.20.1
cd forge-1.20.1 && ./gradlew build       # Forge 1.20.1 (needs a Java 17 toolchain, see below)
```

The jars are written to `<project>/build/libs/`. For Forge 1.20.1, publish only `memoryleakfix-continued-<version>-forge-1.20.1.jar` (the SRG-renamed jar), not the `-unobfuscated` or `-sources` variants. If Gradle cannot find Java 17 for the Forge toolchain, point it there with `ORG_GRADLE_JAVA_INSTALLATIONS_PATHS=/path/to/jdk17 ./gradlew build`.

To run a development client or server, use `./gradlew runClient` or `./gradlew runServer` in any Fabric or NeoForge project (Forge 1.20.1 is verified on a production server, since its mixins use SRG names).

## Documentation

- [docs/AUDIT.md](docs/AUDIT.md) — which original fixes still apply and why
- [docs/CONFIG.md](docs/CONFIG.md) — configuration fields, the `/mlf` command and the settings screen
- [docs/CACHE.md](docs/CACHE.md) — cache design, measurements and the chunk type cache fix
- [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) — Sodium, Lithium, FerriteCore
- [docs/BACKPORTS.md](docs/BACKPORTS.md) — what applies on 1.21.1 and 1.20.1, and how each target was tested
- [docs/LEAK_AUDIT_26.4.1.md](docs/LEAK_AUDIT_26.4.1.md) — search for new leaks in 26.4.1

## Credits and license

- Original mod and fix ideas: [FxMorin](https://github.com/fxmorin) — [fxmorin/memoryLeakFix](https://github.com/fxmorin/memoryLeakFix), licensed under LGPL-2.1-only.
- Continuation, rewritten biome cache, chunk type cache fix, config, command, settings screen, backports, audit and new files: Fall1ar, 2026.

This fork is licensed under the GNU Lesser General Public License 2.1 only, the same license as the original. The original `LICENSE` file is kept unchanged. Files that contain code derived from the original carry a header stating that they were modified in 2026 by Fall1ar. The full source of this fork is public in this repository.
