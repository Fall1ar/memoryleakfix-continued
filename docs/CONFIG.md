# Configuration

Memory Leak Fix Continued reads `config/memoryleakfix-continued.json` (inside the game or server directory; on NeoForge and Forge the same `config` folder). The file is created with the defaults on first launch. The mod logs the active settings on startup:

```
Config ./config/memoryleakfix-continued.json: fixBiomeTemperatureCache=true, fixCrosshairTarget=true, fixChunkTypeCache=true, biomeTemperatureCache=per-biome(1024, fifo)
Memory Leak Fix Continued is active (unofficial fork of Memory Leak Fix by FxMorin).
```

Every fix can be switched off separately, so a pack or server admin can isolate a problem without removing the mod. Values that are missing or invalid fall back to the default and the corrected file is written back.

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

| Key | Default | Allowed values | Meaning |
| --- | --- | --- | --- |
| `fixBiomeTemperatureCache` | `true` | `true` / `false` | Replace the leaking per-biome temperature cache in `Biome.getTemperature` with the bounded cache described in [CACHE.md](CACHE.md). When `false`, vanilla behaviour is kept. |
| `fixCrosshairTarget` | `true` | `true` / `false` | Clear the stale `Minecraft.crosshairPickEntity` and `Minecraft.hitResult` at the start of `Minecraft.pick(float)` (26.4.1) or `GameRenderer.pick(float)` (1.21.1, 1.20.1). When `false`, vanilla behaviour is kept. |
| `fixChunkTypeCache` | `true` | `true` / `false` | Drop the `ChunkMap.chunkTypeCache` entry of a chunk when it leaves the chunk map, and clear the map if it ever grows past 65,536 entries. When `false`, vanilla behaviour is kept (one byte per chunk position ever loaded, never removed). |
| `biomeTemperatureCacheMode` | `"per-biome"` | `"per-biome"`, `"shared"` | `per-biome`: one weak-keyed map per biome, released when the biome unloads; matches vanilla hit rates. `shared`: one map per thread for all biomes (2.0.0 behaviour), lowest memory. |
| `biomeTemperatureCacheEntriesPerBiome` | `1024` | 16 – 65536 | Maximum entries per biome map (`per-biome`) or per thread (`shared`). Out-of-range values are clamped. |
| `biomeTemperatureCacheEviction` | `"fifo"` | `"fifo"`, `"lru"` | `fifo` drops the oldest inserted position like vanilla; `lru` drops the least recently used one. Measurements in [CACHE.md](CACHE.md) show FIFO is equal or better. |

## Changing settings in game

The file is read once when the mod initialises, so a change made to the file by hand takes effect after a restart. Two in-game ways avoid that, and both write the same `config/memoryleakfix-continued.json`, so the file, the screen and the command always agree:

- **Settings screen.** On Fabric (all three Fabric jars) it opens from Mod Menu. On NeoForge it is the config button of the mod in the mod list. On Forge 1.20.1 it opens from the mods screen. The screen has a button for each of the three fixes, the cache mode, the eviction order and the cache size (cycles through 64, 256, 1024, 4096 and 16384), plus Done. Every click applies immediately and saves the file.
- **`/mlf` command.** Works on a dedicated server console and in game; changing anything needs permission level 2 (gamemasters), `status` and `stats` are readable by anyone who can run commands.

```
/mlf status                       active fixes, cache settings and chunk type cache size per dimension
/mlf stats                        biome temperature cache counters and chunk type cache size
/mlf stats reset                  zero the biome temperature cache counters
/mlf fix <fix> on|off             biomeTemperatureCache, crosshairTarget or chunkTypeCache
/mlf cache mode per-biome|shared
/mlf cache eviction fifo|lru
/mlf cache entries <16..65536>
```

`/mlf status` and `/mlf stats` print, for example:

```
Fixes: biomeTemperatureCache=on, crosshairTarget=on, chunkTypeCache=on
Biome temperature cache: mode=per-biome, entriesPerBiome=1024, eviction=fifo
Chunk type cache: total=0 entries (minecraft:overworld=0, minecraft:the_nether=0, minecraft:the_end=0), fix=on, cap=65536
Biome temperature cache: lookups=0 hits=0 misses=0 hitRate=0.0% evictions=0 mapsCreated=0 currentThreadMaps=0 currentThreadEntries=0 currentThreadBytes=0
```

The biome temperature cache counters are kept per session and are always on (a `LongAdder` add on a lookup miss or a hit); `currentThread*` describes the thread that ran the command, which on a server console is the server thread. The chunk type cache size is read straight from the running chunk map, so `/mlf stats` shows the effect of the `chunkTypeCache` fix live: with the fix on the number follows the chunks that are loaded, with it off the number only grows.

## Why the crosshair fix hooks `pick(float)`

In 26.4.1 `Minecraft.pick(float)` overwrites `crosshairPickEntity` and `hitResult` on its normal path, but returns early (leaving the previous values in place) when there is no camera entity or no level/player. `tick()` calls `pick(1.0F)` every frame, so clearing the two fields at the head of `pick` is enough to drop the reference to a despawned or unloaded entity as soon as the next pick runs, and it does not change the values other mods read during the tick. The 2.0.0 build cleared them at the head of `runTick(boolean)`, which is wider than necessary; this is narrower and behaves the same on the normal path.

## Statistics

See [CACHE.md](CACHE.md#statistics-for-server-owners) for the counters and the `/mlf stats` output.
