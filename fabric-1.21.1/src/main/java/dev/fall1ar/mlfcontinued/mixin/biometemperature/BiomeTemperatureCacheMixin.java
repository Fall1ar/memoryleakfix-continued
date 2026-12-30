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
 * Vanilla gives every {@link Biome} its own {@code ThreadLocal} temperature cache
 * ({@code Biome#temperatureCache}). Every thread that ever asks a biome for its temperature keeps
 * that biome's 1024-entry map in its {@code ThreadLocalMap}, and because the key is a
 * {@code ThreadLocal} held by the biome itself, those maps linger after the biome is gone.
 *
 * <p>In Minecraft 1.20.1 and 1.21.1 the entry point is {@code Biome#getTemperature(BlockPos)} (the
 * {@code seaLevel} parameter was added in 1.21.2). This mixin replaces the per-biome map with the
 * cache in {@link BiomeTemperatureCache}: a weak-keyed map per biome (released together with the
 * biome) or, when configured, one bounded map per thread shared by all biomes. Every lookup is
 * scoped to the exact biome that was asked. Set {@code fixBiomeTemperatureCache} to {@code false}
 * in {@code config/memoryleakfix-continued.json} to get vanilla behaviour back.
 */
@Mixin(Biome.class)
public abstract class BiomeTemperatureCacheMixin {
    @Inject(method = "getTemperature(Lnet/minecraft/core/BlockPos;)F", at = @At("HEAD"), cancellable = true)
    private void memoryLeakFix$cachedTemperature(BlockPos pos, CallbackInfoReturnable<Float> cir) {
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
        float temperature = ((BiomeTemperatureAccessor) this).memoryLeakFix$getHeightAdjustedTemperature(pos);
        BiomeTemperatureCache.put(self, key, temperature);
        cir.setReturnValue(temperature);
    }
}
