# New memory leaks in Minecraft 26.4.1 — audit

This audit looks for memory leaks that are *new* in Minecraft 26.4.1, in the areas listed in issue #3: client rendering buffers and render targets, the sound engine, chunk and level caches, GUI screens, and server-side per-player and per-tick collections.

The short answer: **no new unbounded leak was confirmed in 26.4.1.** The scan produced about 250 candidate fields; every one that survived a first pass was read in decompiled form and turned out to be bounded, cleared elsewhere, or pre-existing in older versions. Details are below, including the one class of growth that is real but not new (`ChunkMap.chunkTypeCache`, fixed in 2.2.0), and what could not be checked here.

## How the scan works

The scan is static. It reads the 26.4.1 merged named jar (`minecraft-merged-deobf-26.4.1.jar`) with `javap -p -c` and looks for fields of collection or map type that receive entries (add/put/offer/push) in a class where no matching removal (remove/clear/poll/pop/evict) happens in the class or its inner classes. That is a heuristic, not a leak detector: it flags anything that grows, and it misses arrays and ring buffers, native memory, and cases where the removal lives in another class. Every hit was therefore decompiled with Vineflower 1.12.0 and read by hand, following the callers that fill and empty it.

Where the same pattern also exists in the 1.21.1 named jar, it is reported as pre-existing rather than new.

## What was checked

| Area | Packages and classes scanned |
| --- | --- |
| Client rendering | `client.renderer`, `client.renderer.*`, `client.multiplayer`, `com.mojang.blaze3d.*`, `com.mojang.renderpearl.*` |
| Sound engine | `client.sounds`, `client.resources` |
| Client GUI | `client.gui`, `client.gui.screens.*`, `client.gui.components.*`, `Screenshot`, `Options`, `KeyMapping` |
| Client globals | `Minecraft`, `client.multiplayer.*`, `client.renderer.*` caches |
| Server level and chunks | `server.level`, `world.level.chunk`, `world.level.Level`, `world.level.biome`, `world.level.entity`, `world.level.entity.ai.navigation`, `server.level.*` |
| Server per-player | `server.network`, `server.players`, `MinecraftServer` |
| World data | `world.level.saveddata.*`, `world.level.gameevent.*`, `world.level.pathfinder.*`, `world.level.border.*`, `world.waypoints.*`, `world.ticks.*` |

## Candidates that are not leaks

| Candidate | Why it is not a leak |
| --- | --- |
| `ServerLevel.navigatingMobs` | Added and removed in `ServerLevel$EntityCallbacks.onTrackingStart` / `onTrackingEnd`. |
| `ServerLevel.players` | Removed in `EntityCallbacks.onTrackingEnd`. |
| `PersistentEntitySectionManager.knownUuids` | Removed by the inner section class when an entity leaves. |
| `ClientLevel.globallyRenderedBlockEntities` | The level extractor drops entries whose block entity `isRemoved()` during extraction. |
| `PostPass.customUniforms` | Freed in `PostPass.close()`. |
| `RenderPipelines.DYNAMIC_PIPELINES_CACHE` | Keys are a small fixed set (`EndPortalParameters`, `EntityParameters`, `GuiParameters`) and it is only called from `ShaderManager`. |
| `RenderRegionCache.sectionCopyCache` | One cache per region rebuild; the instance is discarded with the region. |
| `SkinTextureDownloader.textures` | Closed in `close()`; the `SkinManager.TextureCache` keeps only distinct skins. |
| `SectionBufferBuilder.bakedQuadCache`, `bakedQuads` | The builder is created per section build and lives only for that build. |
| `SectionBufferBuilderPool`, `SectionBufferBuilderPack` | Fixed-size pool of packs, each holding one `ByteBufferBuilder` per layer, closed on shutdown. |
| `SoundEngine.preloadQueue` | Cleared by `preloadQueue::clear` when preloading finishes; the other `SoundEngine` maps are balanced by `stop`/`remove`. |
| `TrackingItemStackRenderState.modelIdentityElements` | A new instance is created for every GUI item every frame (`GuiGraphicsExtractor`). |
| `ShaderManager.postChains` | The `PostChainCache` closes old chains on reload. |
| `GlDebug.MESSAGE_BUFFER` | An `EvictingQueue` capped at 10 entries. |
| `FrameBufferCache` | Destroys the FBO when the texture is closed and in `removeAssociatedFbo`. |
| `GuiItemAtlas` | Its `DynamicAtlasAllocator` reclaims space; bounded by the atlas size. |
| `PlayerSkinRenderCache` | Guava cache with `expireAfterAccess` of 5 minutes. |
| `ChunkAccess.blockEntities`, `pendingBlockEntities` | Removed through `removeBlockEntity` in the chunk subclasses. |
| `BulkSectionAccess.acquiredSections` | Short-lived, one instance per operation, released as the access closes. |
| `MinecraftServer.levels`, `tickables` | Filled at startup only. |
| `ChunkGeneratorStructureState.ringPositions`, `placementsForStructure` | Finite: one entry per structure and ring. |
| `LevelChunkTicks.pendingTicks`, `ProtoChunkTicks` | Per-chunk and dropped with the chunk. |
| `GuiRenderState` lists (`itemModelIdentities`, `strata`, …) | `reset()` clears them every frame. |
| `PathTypeCache` | Fixed direct-mapped table of 4096 slots, not a growing map. |
| `LevelTargetBundle`, `CloudRenderer`, `RenderTarget` (render targets) | `LevelTargetBundle` holds a fixed set of handles (main, sky, clouds, depth bounds, two transmittance slots), replaced as a unit, not a growing list. `CloudRenderer` closes its old ring buffer when the size changes and both buffers in `close()`. `RenderTarget` and the `blaze3d` buffers all have a close/destroy path. |
| `ServerLevel.pathTypesByPosCache` | Backed by `PathTypeCache` above, which is fixed-size. |
| `MinecraftServer.tickables` / `ServerLevel` entity tick lists | Filled at startup or per tick and drained each tick. |
| `ChunkMap.pendingUnloads`, `chunksToEagerlySave`, `nextChunkSaveTime`, `updatingChunkMap`, `visibleChunkMap` | Removed on unload/save completion or swapped in whole on unload. |

## Growth that is real but not new

These exist in 26.4.1 and in 1.21.1 alike (checked in the 1.21.1 named jar). They are not regressions of 26.4.1, so they are recorded here rather than opened as new leaks.

- **`ChunkMap.chunkTypeCache`** (`Long2ByteOpenHashMap`): filled by `markPosition` / `markPositionReplaceable` when a chunk position is written to disk or upgraded, read by `isExistingChunkFull`, and never removed or cleared in either version. One entry per chunk position ever saved or loaded, so it grows with the number of distinct chunks a world touches. Each entry is a long key plus a byte value in an open-addressing map (about 12 bytes per entry plus the table), so the total stays small (a few megabytes for a heavily explored world), but it is unbounded in principle and never shrinks. **Fixed in 2.2.0** (`fixChunkTypeCache`, on by default): entries are dropped when a chunk leaves the chunk map and the map is cleared if it ever passes 65,536 entries. Measured on a 26.4.1 dedicated server: 768 force-loaded chunks leave 783 entries with the fix off and 0 with the fix on after they unload (see [CACHE.md](CACHE.md#chunkmapchunktypecache)).
- **`SectionStorage.storage`** (`Long2ObjectMap<Optional<R>>`): holds per-section data (POI and similar) keyed by section position; entries are added on load and never removed until the server stops, in 26.4.1 and 1.21.1 alike. Same scale as above: it tracks the sections that were ever loaded in the session, not the chunks currently loaded.
- **`PlayerSocialManager.discoveredNamesToUUID`** (`HashMap<String, UUID>`): every player name seen in the tab list is remembered for the session and never dropped when a player leaves. Bounded by distinct names seen, a few dozen bytes each; pre-existing.
- **`SkinManager` texture caches**: keyed by skin, bounded by the number of distinct skins downloaded in a session; pre-existing.

`chunkTypeCache` was the one that was cheap to fix without touching any code path other than the cache itself, so it is fixed in 2.2.0 (see above). The other three are still open: each is small and long-standing, and a fix would change Mojang code paths outside the scope of Memory Leak Fix.

## What could not be checked here

- **GPU-side behaviour.** The sandbox has no Vulkan or GLX device, so a client cannot reach the title screen. Render target and buffer lifetime was reviewed statically (every `RenderTarget`, `ByteBufferBuilder`, `MappableRingBuffer`, `CommandEncoder` and similar has a close path, and `LevelTargetBundle` replaces its targets as a unit on resize) but not observed at runtime.
- **Heap-dump measurement.** A running server can be started here, but driving it through many chunks or many players long enough to produce a meaningful heap delta was not done; all conclusions above are static.
- **Leaks that span classes in a way the heuristic cannot see** (for example a list handed to another object that clears it). Where a candidate looked like this, the callers were followed by hand, as noted in the table.

## Conclusion

For 26.4.1, the audit found no new unbounded leak in the checked areas. The existing fixes in this mod (biome temperature cache, crosshair target, and the earlier fixes kept from the original) remain the leaks worth fixing, and the one long-standing chunk cache that could be bounded safely, `ChunkMap.chunkTypeCache`, is fixed in 2.2.0. No separate issues were opened for #3 because no new leak met the bar of a confirmed, reproducible finding; the other long-standing growth points above are documented here with their code locations for a future follow-up.
