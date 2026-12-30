# Memory Leak Fix Continued

<img src="docs/icon.png" alt="Memory Leak Fix Continued icon" width="128" align="right" />

**Unofficial continuation of [Memory Leak Fix](https://github.com/fxmorin/memoryLeakFix) by FxMorin, keeping its memory leak fixes alive on modern Minecraft.**

This project is not affiliated with, sponsored by or endorsed by the original author. The original mod is archived and was last updated for Minecraft 1.20.4; this fork keeps the fixes that are still needed, adapted to current Minecraft versions.

## What it fixes

Memory Leak Fix contained seven fixes. On current versions only two of the original leaks are still there, and those are the two this fork implements:

| Leak | Still present? | In this fork |
| --- | --- | --- |
| Per-biome temperature cache (a `ThreadLocal` map held by every `Biome` instance) | Yes | Fixed, reimplemented as a bounded per-biome cache |
| Stale crosshair target entity / hit result kept in `Minecraft` after the target is gone | Yes | Fixed, narrowed to `pick(float)` / `GameRenderer#pick` |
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

Since 2.1.0 every fix can be switched off individually, and the biome temperature cache can be tuned, in `config/memoryleakfix-continued.json`:

```json
{
  "fixBiomeTemperatureCache": true,
  "fixCrosshairTarget": true,
  "biomeTemperatureCacheMode": "per-biome",
  "biomeTemperatureCacheEntriesPerBiome": 1024,
  "biomeTemperatureCacheEviction": "fifo"
}
```

The file is created with defaults on first start; out-of-range or unknown values are corrected and the file is rewritten. All fields are described in [docs/CONFIG.md](docs/CONFIG.md); the cache design and measurements are in [docs/CACHE.md](docs/CACHE.md).

## What changed in 2.1.0

- **Per-fix config** (see above) on every target.
- **Smarter biome temperature cache.** Keys are held weakly per biome, capacity and eviction are configurable, and the cache reports hit/miss statistics with `-Dmemoryleakfixcontinued.stats=true`. Measured on a real 26.4.1 overworld: 39.7 % / 61.2 % / 96.5 % hit rate on random, spread and local access patterns at the default 1024 entries per biome, about 72 KB per thread.
- **Crosshair fix narrowed.** Instead of clearing the fields every tick, the fix clears them at the head of the method that fills them (`Minecraft#pick(float)` on 26.4.1, `GameRenderer#pick(float)` on 1.21.1 and 1.20.1). On the normal path vanilla overwrites both fields immediately, so nothing other code reads changes; on the early-return paths the stale reference is dropped.
- **Compatibility pass** with Sodium 0.9.4, Lithium 0.27.1 and FerriteCore 9.0.0 on 26.4.1: no mixin conflicts, all three run together with this mod. Notes are in [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).
- **Automated smoke check.** `scripts/smoke-test.sh` builds a target, starts a dedicated server, waits for it to finish loading and checks the log for the active line, the config line, mixin failures and dependency errors. GitHub Actions runs it for every Fabric and NeoForge target and builds the Forge target (`.github/workflows/ci.yml`).
- **Backports** to 1.21.1 (Fabric, NeoForge) and 1.20.1 (Fabric, Forge), each with its own build project and jar.
- **Leak audit of 26.4.1** for new leaks in client rendering, the sound engine, chunk and level caches, GUI screens and server collections: no new unbounded leak was confirmed.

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
- [docs/CONFIG.md](docs/CONFIG.md) — configuration fields
- [docs/CACHE.md](docs/CACHE.md) — biome temperature cache design and measurements
- [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) — Sodium, Lithium, FerriteCore
- [docs/BACKPORTS.md](docs/BACKPORTS.md) — what applies on 1.21.1 and 1.20.1, and how each target was tested
- [docs/LEAK_AUDIT_26.4.1.md](docs/LEAK_AUDIT_26.4.1.md) — search for new leaks in 26.4.1

## Credits and license

- Original mod and fix ideas: [FxMorin](https://github.com/fxmorin) — [fxmorin/memoryLeakFix](https://github.com/fxmorin/memoryLeakFix), licensed under LGPL-2.1-only.
- Continuation, rewritten biome cache, config, backports, audit and new files: Fall1ar, 2026.

This fork is licensed under the GNU Lesser General Public License 2.1 only, the same license as the original. The original `LICENSE` file is kept unchanged. Files that contain code derived from the original carry a header stating that they were modified in 2026 by Fall1ar. The full source of this fork is public in this repository.
