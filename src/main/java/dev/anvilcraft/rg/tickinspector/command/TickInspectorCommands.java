package dev.anvilcraft.rg.tickinspector.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.anvilcraft.rg.api.RGValidator;
import dev.anvilcraft.rg.tickinspector.TickInspectorServerRules;
import dev.anvilcraft.rg.tickinspector.lifetime.LifeTimeTracker;
import dev.anvilcraft.rg.tickinspector.profiler.TickProfiler;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerTickRateManager;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Registers `/profile`, `/lifetime`, and `/tickwarp` commands governed by RollingGate rules.
 */
public final class TickInspectorCommands {
    private TickInspectorCommands() {
    }

    public static void register(@NotNull RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        registerProfile(dispatcher);
        registerLifeTime(dispatcher);
        registerTickWarp(dispatcher);
    }

    private static void registerProfile(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("profile")
                .requires(RGValidator.CommandRuleValidator.requirePermission(() -> TickInspectorServerRules.commandProfile))
                .executes(ctx -> TickProfiler.start(ctx.getSource(), TickProfiler.Mode.HEALTH, 100) ? 1 : 0)
                .then(Commands.literal("health")
                    .executes(ctx -> TickProfiler.start(ctx.getSource(), TickProfiler.Mode.HEALTH, 100) ? 1 : 0)
                    .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 72000))
                        .executes(ctx -> TickProfiler.start(
                            ctx.getSource(),
                            TickProfiler.Mode.HEALTH,
                            IntegerArgumentType.getInteger(ctx, "ticks")
                        ) ? 1 : 0)))
                .then(Commands.literal("entities")
                    .executes(ctx -> TickProfiler.start(ctx.getSource(), TickProfiler.Mode.ENTITIES, 100) ? 1 : 0)
                    .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 72000))
                        .executes(ctx -> TickProfiler.start(
                            ctx.getSource(),
                            TickProfiler.Mode.ENTITIES,
                            IntegerArgumentType.getInteger(ctx, "ticks")
                        ) ? 1 : 0)))
        );
    }

    private static void registerLifeTime(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("lifetime")
                .requires(RGValidator.CommandRuleValidator.requirePermission(() -> TickInspectorServerRules.commandLifeTime))
                .executes(ctx -> {
                    LifeTimeTracker.printSummary(ctx.getSource());
                    return 1;
                })
                .then(Commands.literal("tracking")
                    .then(Commands.literal("start").executes(ctx -> {
                        LifeTimeTracker.start(ctx.getSource().getServer().getTickCount());
                        ctx.getSource().sendSuccess(() -> Component.literal("LifeTime tracking started.").withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    }))
                    .then(Commands.literal("stop").executes(ctx -> {
                        LifeTimeTracker.stop();
                        ctx.getSource().sendSuccess(() -> Component.literal("LifeTime tracking stopped.").withStyle(ChatFormatting.YELLOW), false);
                        return 1;
                    }))
                    .then(Commands.literal("restart").executes(ctx -> {
                        LifeTimeTracker.start(ctx.getSource().getServer().getTickCount());
                        ctx.getSource().sendSuccess(() -> Component.literal("LifeTime tracking restarted.").withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    })))
                .then(Commands.literal("realtime").executes(ctx -> {
                    boolean rt = LifeTimeTracker.toggleRealtime();
                    ctx.getSource().sendSuccess(() -> Component.literal("LifeTime rate mode: " + (rt ? "realtime" : "gametime"))
                        .withStyle(ChatFormatting.AQUA), false);
                    return 1;
                }))
                .then(Commands.literal("filter")
                    .then(Commands.literal("clear").executes(ctx -> {
                        LifeTimeTracker.clearFilter(null);
                        ctx.getSource().sendSuccess(() -> Component.literal("Cleared all lifetime filters.").withStyle(ChatFormatting.YELLOW), false);
                        return 1;
                    }))
                    .then(Commands.argument("entity_type", StringArgumentType.string())
                        .then(Commands.literal("set").executes(ctx -> {
                            Identifier id = parseEntityId(StringArgumentType.getString(ctx, "entity_type"));
                            LifeTimeTracker.setFilter(id);
                            ctx.getSource().sendSuccess(() -> Component.literal("Added lifetime filter: " + id).withStyle(ChatFormatting.GREEN), false);
                            return 1;
                        }))
                        .then(Commands.literal("clear").executes(ctx -> {
                            Identifier id = parseEntityId(StringArgumentType.getString(ctx, "entity_type"));
                            LifeTimeTracker.clearFilter(id);
                            ctx.getSource().sendSuccess(() -> Component.literal("Removed lifetime filter: " + id).withStyle(ChatFormatting.YELLOW), false);
                            return 1;
                        }))))
                .then(Commands.argument("entity_type", StringArgumentType.string())
                    .executes(ctx -> {
                        Identifier id = parseEntityId(StringArgumentType.getString(ctx, "entity_type"));
                        LifeTimeTracker.printDetail(ctx.getSource(), id, null);
                        return 1;
                    })
                    .then(Commands.literal("spawning").executes(ctx -> {
                        LifeTimeTracker.printDetail(ctx.getSource(), parseEntityId(StringArgumentType.getString(ctx, "entity_type")), "spawning");
                        return 1;
                    }))
                    .then(Commands.literal("removal").executes(ctx -> {
                        LifeTimeTracker.printDetail(ctx.getSource(), parseEntityId(StringArgumentType.getString(ctx, "entity_type")), "removal");
                        return 1;
                    }))
                    .then(Commands.literal("lifetime").executes(ctx -> {
                        LifeTimeTracker.printDetail(ctx.getSource(), parseEntityId(StringArgumentType.getString(ctx, "entity_type")), "lifetime");
                        return 1;
                    })))
        );
    }

    private static void registerTickWarp(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("tickwarp")
                .requires(RGValidator.CommandRuleValidator.requirePermission(() -> TickInspectorServerRules.commandTickWarp))
                .then(Commands.literal("stop").executes(ctx -> {
                    ServerTickRateManager manager = ctx.getSource().getServer().tickRateManager();
                    if (manager.isSprinting()) {
                        manager.stopSprinting(ctx.getSource());
                        return 1;
                    }
                    ctx.getSource().sendFailure(Component.literal("No active tick warp to stop."));
                    return 0;
                }))
                .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 720000))
                    .executes(ctx -> {
                        int ticks = IntegerArgumentType.getInteger(ctx, "ticks");
                        ServerTickRateManager manager = ctx.getSource().getServer().tickRateManager();
                        manager.requestGameToSprint(ticks);
                        ctx.getSource().sendSuccess(() -> Component.literal("Warping " + ticks + " ticks...")
                            .withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    }))
        );
    }

    private static @NotNull Identifier parseEntityId(@NotNull String raw) {
        return raw.contains(":") ? Identifier.parse(raw) : Identifier.withDefaultNamespace(raw);
    }
}
