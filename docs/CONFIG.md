# Configuration

Memory Leak Fix Continued reads `config/memoryleakfix-continued.json` (inside the game or server directory; on NeoForge the same `config` folder). The file is created with the defaults on first launch. The mod logs the active settings on startup:

```
Memory Leak Fix Continued is active (fixBiomeTemperatureCache=true, fixCrosshairTarget=true, biomeTemperatureCache=per-biome(1024, fifo))
```

Every fix can be switched off separately, so a pack or server admin can isolate a problem without removing the mod. The file is read once when the mod initialises, so a change needs a restart. Values that are missing or invalid fall back to the default and the corrected file is written back.

```json
{
  "fixBiomeTemperatureCache": true,
  "fixCrosshairTarget": true,
  "biomeTemperatureCacheMode": "per-biome",
  "biomeTemperatureCacheEntriesPerBiome": 1024,
  "biomeTemperatureCacheEviction": "fifo"
}
```

| Key | Default | Allowed values | Meaning |
| --- | --- | --- | --- |
| `fixBiomeTemperatureCache` | `true` | `true` / `false` | Replace the leaking per-biome temperature cache in `Biome.getTemperature` with the bounded cache described in [CACHE.md](CACHE.md). When `false`, vanilla behaviour is kept. |
| `fixCrosshairTarget` | `true` | `true` / `false` | Clear the stale `Minecraft.crosshairPickEntity` and `Minecraft.hitResult` at the start of `Minecraft.pick(float)`. When `false`, vanilla behaviour is kept. |
| `biomeTemperatureCacheMode` | `"per-biome"` | `"per-biome"`, `"shared"` | `per-biome`: one weak-keyed map per biome, released when the biome unloads; matches vanilla hit rates. `shared`: one map per thread for all biomes (2.0.0 behaviour), lowest memory. |
| `biomeTemperatureCacheEntriesPerBiome` | `1024` | 16 – 65536 | Maximum entries per biome map (`per-biome`) or per thread (`shared`). Out-of-range values are clamped. |
| `biomeTemperatureCacheEviction` | `"fifo"` | `"fifo"`, `"lru"` | `fifo` drops the oldest inserted position like vanilla; `lru` drops the least recently used one. Measurements in [CACHE.md](CACHE.md) show FIFO is equal or better. |

## Why the crosshair fix hooks `pick(float)`

In 26.4.1 `Minecraft.pick(float)` overwrites `crosshairPickEntity` and `hitResult` on its normal path, but returns early (leaving the previous values in place) when there is no camera entity or no level/player. `tick()` calls `pick(1.0F)` every frame, so clearing the two fields at the head of `pick` is enough to drop the reference to a despawned or unloaded entity as soon as the next pick runs, and it does not change the values other mods read during the tick. The 2.0.0 build cleared them at the head of `runTick(boolean)`, which is wider than necessary; this is narrower and behaves the same on the normal path.

## Statistics

Start with `-Dmemoryleakfixcontinued.stats=true` to enable cache counters. See [CACHE.md](CACHE.md#statistics-for-server-owners).
