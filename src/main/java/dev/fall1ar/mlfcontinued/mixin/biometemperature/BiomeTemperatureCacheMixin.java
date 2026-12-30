/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.biometemperature;

import dev.fall1ar.mlfcontinued.cache.BiomeTemperatureCache;
import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla gives every {@link Biome} its own {@code ThreadLocal} temperature cache. Every thread that
 * ever asks a biome for its temperature keeps that biome's 1024-entry map in its {@code ThreadLocalMap},
 * and because the key is a {@code ThreadLocal} held by the biome itself, those maps linger after the
 * biome (for example the dynamic biome registry of an unloaded world) is gone.
 *
 * <p>This replaces the per-biome {@code ThreadLocal} with the cache in {@link BiomeTemperatureCache}:
 * a single thread-local container that keeps a weak-keyed map per biome (released together with the
 * biome) or, when configured, the bounded shared map of 2.0.0. Every lookup is scoped to the exact biome
 * that was asked, so two biomes at the same coordinates (different dimensions, world generation) can
 * never read each other's temperature. Set {@code fixBiomeTemperatureCache} to {@code false} in
 * {@code config/memoryleakfix-continued.json} to get vanilla behaviour back.
 */
@Mixin(Biome.class)
public abstract class BiomeTemperatureCacheMixin {

    @Inject(method = "getTemperature", at = @At("HEAD"), cancellable = true)
    private void memoryLeakFix$cachedTemperature(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        if (!MlfConfig.get().fixBiomeTemperatureCache) {
            return;
        }
        Biome self = (Biome) (Object) this;
        long key = pos.asLong();
        float cached = BiomeTemperatureCache.get(self, key);
        if (!Float.isNaN(cached)) {
            cir.setReturnValue(cached);
            return;
        }
        float temperature = ((BiomeTemperatureAccessor) this).memoryLeakFix$getHeightAdjustedTemperature(pos, seaLevel);
        BiomeTemperatureCache.put(self, key, temperature);
        cir.setReturnValue(temperature);
    }
}
