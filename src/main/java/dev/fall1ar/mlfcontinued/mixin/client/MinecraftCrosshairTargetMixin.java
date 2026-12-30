/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code Minecraft#crosshairPickEntity} and {@code Minecraft#hitResult} keep pointing at whatever the
 * player looked at last, even after the level is closed or the entity is gone. That pins the entity
 * (and anything it references) in memory for as long as the client stays open.
 *
 * <p>In 1.20.4 the original mod cleared both fields in {@code updateScreenAndTick} right before
 * {@code runTick}. That method no longer exists; in 26.4.1 the frame loop is {@code runTick(boolean)},
 * which re-picks the target every frame via {@code pick(float)}, so clearing at its head is the
 * equivalent hook.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftCrosshairTargetMixin {

    @Shadow
    public Entity crosshairPickEntity;

    @Shadow
    public HitResult hitResult;

    @Inject(method = "runTick", at = @At("HEAD"))
    private void memoryLeakFix$clearStaleTarget(boolean advanceGameTime, CallbackInfo ci) {
        this.crosshairPickEntity = null;
        this.hitResult = null;
    }
}
