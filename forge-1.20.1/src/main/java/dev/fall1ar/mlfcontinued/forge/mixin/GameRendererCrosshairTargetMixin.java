/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge.mixin;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 1.20.1 build of the crosshair target fix. {@code GameRenderer#pick(float)} (SRG name
 * {@code m_109087_}) is the method that writes {@code crosshairPickEntity} and {@code hitResult} and
 * returns early without touching them when there is no camera entity or no level/player. Clearing
 * the fields at its head drops stale references while leaving the normal path unchanged. The field
 * references are written with their official names and renamed to SRG by the Forge renamer at build
 * time; the mixin target is written as its SRG name and not remapped.
 */
@Mixin(value = GameRenderer.class, remap = false)
public abstract class GameRendererCrosshairTargetMixin {
    @Inject(method = "m_109087_(F)V", at = @At("HEAD"), remap = false)
    private void memoryLeakFix$clearStaleTarget(float partialTick, CallbackInfo ci) {
        if (!MlfConfig.get().fixCrosshairTarget) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.crosshairPickEntity = null;
        minecraft.hitResult = null;
    }
}
