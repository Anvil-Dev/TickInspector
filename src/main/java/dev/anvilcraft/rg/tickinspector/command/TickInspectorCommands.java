package dev.anvilcraft.rg.tickinspector.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.anvilcraft.rg.api.RGValidator;
import dev.anvilcraft.rg.api.server.TranslationUtil;
import dev.anvilcraft.rg.tickinspector.TickInspectorServerRules;
import dev.anvilcraft.rg.tickinspector.lifetime.LifeTimeTracker;
import dev.anvilcraft.rg.tickinspector.profiler.TickProfiler;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerTickRateManager;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Registers `/profile`, `/lifetime`, and `/tickwarp` commands governed by RollingGate rules.
 */
public final class TickInspectorCommands {
    private static final SuggestionProvider<CommandSourceStack> ENTITY_TYPE_SUGGESTIONS =
        SuggestionProviders.serverOnly((server, ctx, builder) ->
            SuggestionContext.suggestResource(BuiltInRegistries.ENTITY_TYPE.keySet(), builder)
        );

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
                    .then(Commands.argument("ticks", IntegerArgument.integer(1, 72000))
                        .executes(ctx -> TickProfiler.start(
                            ctx.getSource(),
                            TickProfiler.Mode.HEALTH,
                            IntegerArgument.getInteger(ctx, "ticks")
                        ) ? 1 : 0)))
                .then(Commands.literal("entities")
                    .executes(ctx -> TickProfiler.start(ctx.getSource(), TickProfiler.Mode.ENTITIES, 100) ? 1 : 0)
                    .then(Commands.argument("ticks", IntegerArgument.integer(1, 72000))
                        .executes(ctx -> TickProfiler.start(
                            ctx.getSource(),
                            TickProfiler.Mode.ENTITIES,
                            IntegerArgument.getInteger(ctx, "ticks")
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
                        ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.started").withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    }))
                    .then(Commands.literal("stop").executes(ctx -> {
                        LifeTimeTracker.stop();
                        ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.stopped").withStyle(ChatFormatting.YELLOW), false);
                        return 1;
                    }))
                    .then(Commands.literal("restart").executes(ctx -> {
                        LifeTimeTracker.start(ctx.getSource().getServer().getTickCount());
                        ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.restarted").withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    })))
                .then(Commands.literal("realtime").executes(ctx -> {
                    boolean rt = LifeTimeTracker.toggleRealtime();
                    Component mode = TranslationUtil.trans(
                        rt ? "tick_inspector.command.mode.realtime" : "tick_inspector.command.mode.gametime"
                    );
                    ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.mode", mode)
                        .withStyle(ChatFormatting.AQUA), false);
                    return 1;
                }))
                .then(Commands.literal("filter")
                    .then(Commands.literal("clear").executes(ctx -> {
                        LifeTimeTracker.clearFilter(null);
                        ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.filter.cleared_all").withStyle(ChatFormatting.YELLOW), false);
                        return 1;
                    }))
                    .then(Commands.argument("entity_type", IdentifierArgument.id())
                        .suggests(ENTITY_TYPE_SUGGESTIONS)
                        .then(Commands.literal("set").executes(ctx -> {
                            Identifier id = IdentifierArgument.getId(ctx, "entity_type");
                            LifeTimeTracker.setFilter(id);
                            ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.filter.added", id.toString()).withStyle(ChatFormatting.GREEN), false);
                            return 1;
                        }))
                        .then(Commands.literal("clear").executes(ctx -> {
                            Identifier id = IdentifierArgument.getId(ctx, "entity_type");
                            LifeTimeTracker.clearFilter(id);
                            ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.filter.removed", id.toString()).withStyle(ChatFormatting.YELLOW), false);
                            return 1;
                        }))))
                .then(Commands.argument("entity_type", IdentifierArgument.id())
                    .suggests(ENTITY_TYPE_SUGGESTIONS)
                    .executes(ctx -> {
                        Identifier id = IdentifierArgument.getId(ctx, "entity_type");
                        LifeTimeTracker.printDetail(ctx.getSource(), id, null);
                        return 1;
                    })
                    .then(Commands.literal("spawning").executes(ctx -> {
                        LifeTimeTracker.printDetail(ctx.getSource(), IdentifierArgument.getId(ctx, "entity_type"), "spawning");
                        return 1;
                    }))
                    .then(Commands.literal("removal").executes(ctx -> {
                        LifeTimeTracker.printDetail(ctx.getSource(), IdentifierArgument.getId(ctx, "entity_type"), "removal");
                        return 1;
                    }))
                    .then(Commands.literal("lifetime").executes(ctx -> {
                        LifeTimeTracker.printDetail(ctx.getSource(), IdentifierArgument.getId(ctx, "entity_type"), "lifetime");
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
                    ctx.getSource().sendFailure(TranslationUtil.trans("tick_inspector.command.tickwarp.none"));
                    return 0;
                }))
                .then(Commands.argument("ticks", IntegerArgument.integer(1, 720000))
                    .executes(ctx -> {
                        int ticks = IntegerArgument.getInteger(ctx, "ticks");
                        ServerTickRateManager manager = ctx.getSource().getServer().tickRateManager();
                        manager.requestGameToSprint(ticks);
                        ctx.getSource().sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.tickwarp.started", String.valueOf(ticks))
                            .withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    }))
        );
    }
}
