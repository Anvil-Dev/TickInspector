package dev.anvilcraft.rg.tickinspector.profiler;

import dev.anvilcraft.rg.api.server.TranslationUtil;
import dev.anvilcraft.rg.tickinspector.TickInspectorServerRules;
import dev.anvilcraft.rg.tickinspector.network.MsptMetricsSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Carpet-style `/profile health [ticks]` and `/profile entities [ticks]` sampler
 * built on NeoForge ServerTickEvent / LevelTickEvent.
 */
public final class TickProfiler {
    public enum Mode {
        NONE,
        HEALTH,
        ENTITIES
    }

    private static Mode currentMode = Mode.NONE;
    private static @Nullable CommandSourceStack targetSource;
    private static int remainingTicks = 0;
    private static int totalTicks = 0;

    private static long serverTickStartNs = 0L;
    private static long totalServerNs = 0L;
    private static final Map<Identifier, Long> LEVEL_START_NS = new HashMap<>();
    private static final Map<Identifier, Long> LEVEL_TOTAL_NS = new LinkedHashMap<>();
    private static final Map<Identifier, Long> LEVEL_ENTITY_SAMPLES = new LinkedHashMap<>();
    private static final Map<Identifier, Long> LEVEL_CHUNK_SAMPLES = new LinkedHashMap<>();
    private static final Map<String, Long> ENTITY_TYPE_COUNTS = new HashMap<>();

    private static int metricsSyncTick = 0;

    private TickProfiler() {
    }

    public static boolean start(@NotNull CommandSourceStack source, @NotNull Mode mode, int ticks) {
        if (currentMode != Mode.NONE) {
            source.sendFailure(TranslationUtil.trans("tick_inspector.command.profile.already_running", String.valueOf(remainingTicks)));
            return false;
        }
        currentMode = mode;
        targetSource = source;
        totalTicks = Math.clamp(ticks, 1, 72000);
        remainingTicks = totalTicks;
        serverTickStartNs = 0L;
        totalServerNs = 0L;
        LEVEL_START_NS.clear();
        LEVEL_TOTAL_NS.clear();
        LEVEL_ENTITY_SAMPLES.clear();
        LEVEL_CHUNK_SAMPLES.clear();
        ENTITY_TYPE_COUNTS.clear();
        source.sendSuccess(() -> TranslationUtil.trans(
            "tick_inspector.command.profile.started",
            mode.name().toLowerCase(Locale.ROOT),
            String.valueOf(totalTicks)
        ).withStyle(ChatFormatting.GRAY), false);
        return true;
    }

    public static void onServerTickPre(@NotNull ServerTickEvent.Pre event) {
        if (currentMode != Mode.NONE) {
            serverTickStartNs = System.nanoTime();
        }
    }

    public static void onLevelTickPre(@NotNull LevelTickEvent.Pre event) {
        if (currentMode == Mode.NONE || serverTickStartNs == 0L) return;
        if (event.getLevel() instanceof ServerLevel level) {
            LEVEL_START_NS.put(level.dimension().identifier(), System.nanoTime());
        }
    }

    public static void onLevelTickPost(@NotNull LevelTickEvent.Post event) {
        if (currentMode == Mode.NONE || serverTickStartNs == 0L) return;
        if (event.getLevel() instanceof ServerLevel level) {
            Identifier dim = level.dimension().identifier();
            Long start = LEVEL_START_NS.remove(dim);
            if (start != null) {
                LEVEL_TOTAL_NS.merge(dim, System.nanoTime() - start, Long::sum);
            }
            LEVEL_CHUNK_SAMPLES.merge(dim, (long) level.getChunkSource().getLoadedChunksCount(), Long::sum);

            long count = 0;
            for (Entity entity : level.getAllEntities()) {
                count++;
                if (currentMode == Mode.ENTITIES) {
                    Identifier typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
                    String key = dim + " | " + typeId;
                    ENTITY_TYPE_COUNTS.merge(key, 1L, Long::sum);
                }
            }
            LEVEL_ENTITY_SAMPLES.merge(dim, count, Long::sum);
        }
    }

    public static void onServerTickPost(@NotNull ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        if (TickInspectorServerRules.syncServerMsptMetricsData && ++metricsSyncTick % 20 == 0) {
            double mspt = server.getAverageTickTimeNanos() / 1_000_000.0;
            if (TickInspectorServerRules.yeetIdleMspt && server.getPlayerList().getPlayerCount() == 0) {
                mspt = 0.0;
            }
            double targetRate = server.tickRateManager().tickrate();
            double tps = mspt <= 0.0 ? targetRate : Math.min(targetRate, 1000.0 / mspt);
            MsptMetricsSyncPacket pkt = new MsptMetricsSyncPacket(
                mspt,
                tps,
                server.tickRateManager().isFrozen(),
                server.tickRateManager().isSprinting(),
                server.getTickCount()
            );
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.connection.hasChannel(MsptMetricsSyncPacket.TYPE)) {
                    PacketDistributor.sendToPlayer(player, pkt);
                }
            }
        }

        if (currentMode == Mode.NONE) return;
        if (serverTickStartNs == 0L) {
            // Skip the partial tick in which /profile was executed so every sampled tick is complete
            return;
        }
        totalServerNs += (System.nanoTime() - serverTickStartNs);
        serverTickStartNs = 0L;

        remainingTicks--;
        if (remainingTicks <= 0) {
            finish(server);
        }
    }

    private static void finish(@NotNull MinecraftServer server) {
        CommandSourceStack source = targetSource;
        Mode mode = currentMode;
        int sampled = Math.max(1, totalTicks);
        currentMode = Mode.NONE;
        targetSource = null;

        if (source == null) return;

        double avgMspt = (totalServerNs / 1_000_000.0) / sampled;
        double targetRate = server.tickRateManager().tickrate();
        double estTps = avgMspt <= 0.0 ? targetRate : Math.min(targetRate, 1000.0 / avgMspt);

        if (mode == Mode.HEALTH) {
            source.sendSuccess(() -> TranslationUtil.trans(
                "tick_inspector.command.profile.health.header",
                String.format(Locale.ROOT, "%.3f", avgMspt),
                String.format(Locale.ROOT, "%.1f", estTps),
                String.valueOf(sampled)
            ).withStyle(ChatFormatting.GOLD), false);

            long levelsNs = 0L;
            for (Map.Entry<Identifier, Long> entry : LEVEL_TOTAL_NS.entrySet()) {
                Identifier dim = entry.getKey();
                long ns = entry.getValue();
                levelsNs += ns;
                double dimMs = (ns / 1_000_000.0) / sampled;
                double avgEntities = LEVEL_ENTITY_SAMPLES.getOrDefault(dim, 0L) / (double) sampled;
                double avgChunks = LEVEL_CHUNK_SAMPLES.getOrDefault(dim, 0L) / (double) sampled;
                source.sendSuccess(() -> TranslationUtil.trans(
                    "tick_inspector.command.profile.health.dim",
                    dim.toString(),
                    String.format(Locale.ROOT, "%.3f", dimMs),
                    String.format(Locale.ROOT, "%.1f", avgEntities),
                    String.format(Locale.ROOT, "%.0f", avgChunks)
                ).withStyle(ChatFormatting.AQUA), false);
            }

            double overheadMs = Math.max(0.0, (totalServerNs - levelsNs) / 1_000_000.0 / sampled);
            source.sendSuccess(() -> TranslationUtil.trans(
                "tick_inspector.command.profile.health.overhead",
                String.format(Locale.ROOT, "%.3f", overheadMs)
            ).withStyle(ChatFormatting.GRAY), false);
        } else if (mode == Mode.ENTITIES) {
            source.sendSuccess(() -> TranslationUtil.trans(
                "tick_inspector.command.profile.entities.header",
                String.valueOf(sampled),
                String.format(Locale.ROOT, "%.3f", avgMspt)
            ).withStyle(ChatFormatting.GOLD), false);

            ENTITY_TYPE_COUNTS.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .limit(15)
                .forEach(entry -> {
                    double avgCount = entry.getValue() / (double) sampled;
                    source.sendSuccess(() -> TranslationUtil.trans(
                        "tick_inspector.command.profile.entities.row",
                        entry.getKey(),
                        String.format(Locale.ROOT, "%.1f", avgCount)
                    ).withStyle(ChatFormatting.YELLOW), false);
                });
        }
    }

    public static void onServerStopped(@NotNull ServerStoppedEvent event) {
        currentMode = Mode.NONE;
        targetSource = null;
        remainingTicks = 0;
        serverTickStartNs = 0L;
        LEVEL_START_NS.clear();
        LEVEL_TOTAL_NS.clear();
        LEVEL_ENTITY_SAMPLES.clear();
        LEVEL_CHUNK_SAMPLES.clear();
        ENTITY_TYPE_COUNTS.clear();
    }
}
