/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.biometemperature;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Calls the private {@code Biome#getHeightAdjustedTemperature(BlockPos, int)} from the cache mixin. */
@Mixin(Biome.class)
public interface BiomeTemperatureAccessor {

    @Invoker("getHeightAdjustedTemperature")
    float memoryLeakFix$getHeightAdjustedTemperature(BlockPos pos, int seaLevel);
}
