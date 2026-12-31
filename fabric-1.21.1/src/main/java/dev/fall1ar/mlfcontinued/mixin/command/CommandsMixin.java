/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.command;

import com.mojang.brigadier.CommandDispatcher;
import dev.fall1ar.mlfcontinued.command.MlfCommand;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Registers the {@code /mlf} command without depending on a loader command event, so the mod keeps
 * working on a plain Fabric install. On 1.20.1 and 1.21.1 the {@code Commands} constructor fills its
 * own dispatcher, so the command is added once the constructor has returned. The Forge 1.20.1 build
 * does not compile this class; it registers the command from {@code RegisterCommandsEvent} instead.
 */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Shadow
    @Final
    private CommandDispatcher<CommandSourceStack> dispatcher;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void memoryLeakFix$registerCommand(Commands.CommandSelection commandSelection,
            CommandBuildContext context, CallbackInfo ci) {
        MlfCommand.register(this.dispatcher);
    }
}
