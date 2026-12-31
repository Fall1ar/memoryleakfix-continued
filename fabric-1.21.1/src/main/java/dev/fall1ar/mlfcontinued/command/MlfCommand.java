/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.fall1ar.mlfcontinued.cache.BiomeTemperatureCache;
import dev.fall1ar.mlfcontinued.cache.ChunkTypeCache;
import dev.fall1ar.mlfcontinued.cache.ChunkTypeCacheView;
import dev.fall1ar.mlfcontinued.config.MlfConfig;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The {@code /mlf} command: live statistics of the caches and switching the fixes and the cache mode
 * without editing the config file and restarting the game.
 *
 * <pre>
 * /mlf status                      current config and chunk type cache sizes
 * /mlf stats [reset]               biome temperature cache counters, chunk type cache sizes
 * /mlf fix &lt;fix&gt; on|off            biomeTemperatureCache, crosshairTarget, chunkTypeCache
 * /mlf cache mode per-biome|shared
 * /mlf cache eviction fifo|lru
 * /mlf cache entries &lt;16..65536&gt;
 * </pre>
 *
 * Every change applies immediately (the mixins read the config on every call) and is written to
 * {@code config/memoryleakfix-continued.json} right away, so the file, the in-game screen and the
 * command always agree. Changing anything requires permission level 2 (gamemasters); {@code status}
 * and {@code stats} are readable by everyone who can run commands.
 *
 * <p>Shared by the 1.20.1 and 1.21.1 Fabric builds, the NeoForge 1.21.1 build and the Forge 1.20.1
 * build (which registers it from its own entrypoint). The 26.4.1 command in the root source set is the
 * same, with the 26.4.1 permission and argument APIs.
 */
public final class MlfCommand {
    private static final SuggestionProvider<CommandSourceStack> FIX_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(MlfConfig.FIXES, builder);

    private MlfCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mlf")
                .then(Commands.literal("status").executes(MlfCommand::status))
                .then(Commands.literal("stats")
                        .executes(MlfCommand::stats)
                        .then(Commands.literal("reset").executes(MlfCommand::resetStats)))
                .then(Commands.literal("fix")
                        .requires(MlfCommand::isGamemaster)
                        .then(Commands.argument("fix", StringArgumentType.word())
                                .suggests(FIX_SUGGESTIONS)
                                .then(Commands.literal("on").executes(context -> setFix(context, true)))
                                .then(Commands.literal("off").executes(context -> setFix(context, false)))))
                .then(Commands.literal("cache")
                        .requires(MlfCommand::isGamemaster)
                        .then(Commands.literal("mode")
                                .then(Commands.literal(MlfConfig.MODE_PER_BIOME)
                                        .executes(context -> setMode(context, MlfConfig.MODE_PER_BIOME)))
                                .then(Commands.literal(MlfConfig.MODE_SHARED)
                                        .executes(context -> setMode(context, MlfConfig.MODE_SHARED))))
                        .then(Commands.literal("eviction")
                                .then(Commands.literal(MlfConfig.EVICTION_FIFO)
                                        .executes(context -> setEviction(context, MlfConfig.EVICTION_FIFO)))
                                .then(Commands.literal(MlfConfig.EVICTION_LRU)
                                        .executes(context -> setEviction(context, MlfConfig.EVICTION_LRU))))
                        .then(Commands.literal("entries")
                                .then(Commands.argument("count", IntegerArgumentType.integer(
                                                MlfConfig.MIN_CACHE_ENTRIES, MlfConfig.MAX_CACHE_ENTRIES))
                                        .executes(MlfCommand::setEntries)))));
    }

    /** Permission level 2 (gamemasters), the pre-26.x equivalent of {@code LEVEL_GAMEMASTERS}. */
    private static boolean isGamemaster(CommandSourceStack source) {
        return source.hasPermission(2);
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        MlfConfig config = MlfConfig.get();
        source.sendSystemMessage(Component.literal("Memory Leak Fix Continued (config/" + MlfConfig.FILE_NAME + ")"));
        source.sendSystemMessage(Component.literal("Fixes: " + fixesLine(config)));
        source.sendSystemMessage(Component.literal("Biome temperature cache: mode=" + config.biomeTemperatureCacheMode
                + ", entriesPerBiome=" + config.biomeTemperatureCacheEntriesPerBiome
                + ", eviction=" + config.biomeTemperatureCacheEviction));
        source.sendSystemMessage(Component.literal(chunkTypeCacheLine(source.getServer())));
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        source.sendSystemMessage(Component.literal("Biome temperature cache: "
                + BiomeTemperatureCache.snapshot().summary()));
        source.sendSystemMessage(Component.literal(chunkTypeCacheLine(source.getServer())));
        return 1;
    }

    private static int resetStats(CommandContext<CommandSourceStack> context) {
        BiomeTemperatureCache.resetStats();
        context.getSource().sendSuccess(() -> Component.literal("Biome temperature cache counters reset."), false);
        return 1;
    }

    private static int setFix(CommandContext<CommandSourceStack> context, boolean enabled) {
        String fix = StringArgumentType.getString(context, "fix");
        MlfConfig config = MlfConfig.get();
        if (!config.setFixEnabled(fix, enabled)) {
            context.getSource().sendFailure(Component.literal("Unknown fix '" + fix + "'. Known fixes: "
                    + String.join(", ", MlfConfig.FIXES)));
            return 0;
        }
        boolean saved = MlfConfig.save();
        context.getSource().sendSuccess(() -> Component.literal("fix " + fix + " is now "
                + (enabled ? "on" : "off") + saveNote(saved)), true);
        return 1;
    }

    private static int setMode(CommandContext<CommandSourceStack> context, String mode) {
        MlfConfig.get().biomeTemperatureCacheMode = mode;
        boolean saved = MlfConfig.save();
        context.getSource().sendSuccess(() -> Component.literal("Biome temperature cache mode is now " + mode
                + saveNote(saved)), true);
        return 1;
    }

    private static int setEviction(CommandContext<CommandSourceStack> context, String eviction) {
        MlfConfig.get().biomeTemperatureCacheEviction = eviction;
        boolean saved = MlfConfig.save();
        context.getSource().sendSuccess(() -> Component.literal("Biome temperature cache eviction is now "
                + eviction + saveNote(saved)), true);
        return 1;
    }

    private static int setEntries(CommandContext<CommandSourceStack> context) {
        int count = IntegerArgumentType.getInteger(context, "count");
        MlfConfig.get().biomeTemperatureCacheEntriesPerBiome = count;
        boolean saved = MlfConfig.save();
        context.getSource().sendSuccess(() -> Component.literal("Biome temperature cache entries is now " + count
                + saveNote(saved)), true);
        return 1;
    }

    private static String saveNote(boolean saved) {
        return saved ? " (saved to config/" + MlfConfig.FILE_NAME + ")." : " (could not write the config file).";
    }

    private static String fixesLine(MlfConfig config) {
        StringBuilder builder = new StringBuilder();
        for (String fix : MlfConfig.FIXES) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(fix).append('=').append(config.isFixEnabled(fix) ? "on" : "off");
        }
        return builder.toString();
    }

    private static String chunkTypeCacheLine(MinecraftServer server) {
        int total = 0;
        StringBuilder perLevel = new StringBuilder();
        for (ServerLevel level : server.getAllLevels()) {
            int size = chunkTypeCacheSize(level);
            total += size;
            if (perLevel.length() > 0) {
                perLevel.append(", ");
            }
            perLevel.append(level.dimension().location()).append('=').append(size);
        }
        return "Chunk type cache: total=" + total + " entries (" + perLevel + "), fix="
                + (MlfConfig.get().fixChunkTypeCache ? "on" : "off") + ", cap=" + ChunkTypeCache.MAX_ENTRIES;
    }

    private static int chunkTypeCacheSize(ServerLevel level) {
        return ((ChunkTypeCacheView) (Object) level.getChunkSource().chunkMap).memoryLeakFix$chunkTypeCacheSize();
    }
}
