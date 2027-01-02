package dev.anvilcraft.rg.tickinspector.lifetime;

import dev.anvilcraft.rg.api.server.TranslationUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Carpet TIS Addition style `/lifetime` entity lifetime tracker built on NeoForge entity lifecycle events.
 */
public final class LifeTimeTracker {
    private static boolean tracking = false;
    private static boolean realtimeMode = false;
    private static long startTick = 0L;
    private static long startTimeMs = 0L;
    private static long endTick = 0L;
    private static long endTimeMs = 0L;
    private static long currentTick = 0L;

    private static final Set<Identifier> FILTERED_TYPES = new HashSet<>();
    private static final Map<UUID, Long> SPAWN_TICKS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> DEATH_OR_DESPAWN_REASON = new ConcurrentHashMap<>();
    private static final Map<Identifier, EntityStats> STATS = new ConcurrentHashMap<>();

    private LifeTimeTracker() {
    }

    public static boolean isTracking() {
        return tracking;
    }

    public static boolean toggleRealtime() {
        realtimeMode = !realtimeMode;
        return realtimeMode;
    }

    public static void start(long serverTick) {
        tracking = true;
        startTick = serverTick;
        currentTick = serverTick;
        startTimeMs = System.currentTimeMillis();
        endTick = 0L;
        endTimeMs = 0L;
        SPAWN_TICKS.clear();
        DEATH_OR_DESPAWN_REASON.clear();
        STATS.clear();
    }

    public static void stop() {
        if (tracking) {
            tracking = false;
            endTick = currentTick;
            endTimeMs = System.currentTimeMillis();
        }
    }

    public static void setFilter(@NotNull Identifier entityTypeId) {
        FILTERED_TYPES.add(entityTypeId);
    }

    public static void clearFilter(@Nullable Identifier entityTypeId) {
        if (entityTypeId == null) {
            FILTERED_TYPES.clear();
        } else {
            FILTERED_TYPES.remove(entityTypeId);
        }
    }

    private static boolean matchesFilter(@NotNull Identifier entityTypeId) {
        return FILTERED_TYPES.isEmpty() || FILTERED_TYPES.contains(entityTypeId);
    }

    public static void onServerTickPost(@NotNull ServerTickEvent.Post event) {
        currentTick = event.getServer().getTickCount();
    }

    public static void onEntityJoinLevel(@NotNull EntityJoinLevelEvent event) {
        if (!tracking || event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        Identifier typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (!matchesFilter(typeId)) return;

        SPAWN_TICKS.put(entity.getUUID(), currentTick);
        String reason = event.loadedFromDisk() ? "chunk_load" : "natural_or_spawn";
        STATS.computeIfAbsent(typeId, ignored -> new EntityStats()).recordSpawn(reason);
    }

    public static void onLivingDeath(@NotNull LivingDeathEvent event) {
        if (!tracking || event.getEntity().level().isClientSide()) return;
        DEATH_OR_DESPAWN_REASON.put(event.getEntity().getUUID(), "death:" + event.getSource().getMsgId());
    }

    public static void onMobDespawn(@NotNull MobDespawnEvent event) {
        if (!tracking || event.getEntity().level().isClientSide()) return;
        if (event.getResult() == MobDespawnEvent.Result.ALLOW) {
            DEATH_OR_DESPAWN_REASON.put(event.getEntity().getUUID(), "despawn");
        }
    }

    public static void onEntityLeaveLevel(@NotNull EntityLeaveLevelEvent event) {
        if (!tracking || event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        Identifier typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (!matchesFilter(typeId)) return;

        Long spawnTick = SPAWN_TICKS.remove(entity.getUUID());
        String customReason = DEATH_OR_DESPAWN_REASON.remove(entity.getUUID());
        String removalReason;
        if (customReason != null) {
            removalReason = customReason;
        } else if (entity.getRemovalReason() != null) {
            removalReason = entity.getRemovalReason().name().toLowerCase(Locale.ROOT);
        } else {
            removalReason = "removed";
        }
        Long lifetime = spawnTick != null ? Math.max(0L, currentTick - spawnTick) : null;
        STATS.computeIfAbsent(typeId, ignored -> new EntityStats()).recordRemoval(removalReason, lifetime);
    }

    public static void printSummary(@NotNull CommandSourceStack source) {
        double hours = getElapsedHours();
        Component state = TranslationUtil.trans(
            tracking ? "tick_inspector.command.state.running" : "tick_inspector.command.state.stopped"
        );
        Component mode = TranslationUtil.trans(
            realtimeMode ? "tick_inspector.command.mode.realtime" : "tick_inspector.command.mode.gametime"
        );
        source.sendSuccess(() -> TranslationUtil.trans(
            "tick_inspector.command.lifetime.summary.header",
            state,
            mode,
            String.format(Locale.ROOT, "%.2f", hours * 60.0)
        ).withStyle(ChatFormatting.GOLD), false);

        if (STATS.isEmpty()) {
            source.sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.summary.empty").withStyle(ChatFormatting.GRAY), false);
            return;
        }

        STATS.entrySet().stream()
            .sorted(Comparator.comparingLong((Map.Entry<Identifier, EntityStats> e) -> e.getValue().totalSpawns).reversed())
            .limit(15)
            .forEach(entry -> {
                EntityStats s = entry.getValue();
                double spawnRate = hours > 0 ? s.totalSpawns / hours : 0.0;
                double removalRate = hours > 0 ? s.totalRemovals / hours : 0.0;
                source.sendSuccess(() -> TranslationUtil.trans(
                    "tick_inspector.command.lifetime.summary.row",
                    entry.getKey().toString(),
                    String.valueOf(s.totalSpawns),
                    String.format(Locale.ROOT, "%.0f", spawnRate),
                    String.valueOf(s.totalRemovals),
                    String.format(Locale.ROOT, "%.0f", removalRate),
                    String.format(Locale.ROOT, "%.1f", s.avgLifetime())
                ).withStyle(ChatFormatting.AQUA), false);
            });
    }

    public static void printDetail(@NotNull CommandSourceStack source, @NotNull Identifier typeId, @Nullable String section) {
        EntityStats s = STATS.get(typeId);
        if (s == null) {
            source.sendFailure(TranslationUtil.trans("tick_inspector.command.lifetime.detail.none", typeId.toString()));
            return;
        }
        double hours = getElapsedHours();
        source.sendSuccess(() -> TranslationUtil.trans("tick_inspector.command.lifetime.detail.header", typeId.toString()).withStyle(ChatFormatting.GOLD), false);

        if (section == null || section.equals("spawning")) {
            source.sendSuccess(() -> TranslationUtil.trans(
                "tick_inspector.command.lifetime.detail.spawning",
                String.valueOf(s.totalSpawns),
                String.format(Locale.ROOT, "%.1f", hours > 0 ? s.totalSpawns / hours : 0.0)
            ).withStyle(ChatFormatting.GREEN), false);
            s.spawnReasons.forEach((reason, count) -> source.sendSuccess(() -> Component.literal(
                "    - " + reason + ": " + count
            ).withStyle(ChatFormatting.GRAY), false));
        }

        if (section == null || section.equals("removal")) {
            source.sendSuccess(() -> TranslationUtil.trans(
                "tick_inspector.command.lifetime.detail.removal",
                String.valueOf(s.totalRemovals),
                String.format(Locale.ROOT, "%.1f", hours > 0 ? s.totalRemovals / hours : 0.0)
            ).withStyle(ChatFormatting.RED), false);
            s.removalReasons.forEach((reason, count) -> source.sendSuccess(() -> Component.literal(
                "    - " + reason + ": " + count
            ).withStyle(ChatFormatting.GRAY), false));
        }

        if (section == null || section.equals("lifetime")) {
            source.sendSuccess(() -> TranslationUtil.trans(
                "tick_inspector.command.lifetime.detail.lifetime",
                String.valueOf(s.minLifetime == Long.MAX_VALUE ? 0 : s.minLifetime),
                String.format(Locale.ROOT, "%.1f", s.avgLifetime()),
                String.valueOf(s.maxLifetime)
            ).withStyle(ChatFormatting.YELLOW), false);
        }
    }

    public static @NotNull Set<Identifier> getRecordedTypes() {
        return STATS.keySet();
    }

    private static double getElapsedHours() {
        if (startTimeMs == 0L) {
            return 0.0;
        }
        if (realtimeMode) {
            long end = tracking ? System.currentTimeMillis() : endTimeMs;
            long elapsedMs = Math.max(1L, end - startTimeMs);
            return elapsedMs / 3_600_000.0;
        }
        long end = tracking ? currentTick : endTick;
        long elapsedTicks = Math.max(1L, end - startTick);
        return elapsedTicks / 72_000.0;
    }

    public static void onServerStopped(@NotNull ServerStoppedEvent event) {
        tracking = false;
        startTick = 0L;
        startTimeMs = 0L;
        endTick = 0L;
        endTimeMs = 0L;
        SPAWN_TICKS.clear();
        DEATH_OR_DESPAWN_REASON.clear();
        STATS.clear();
    }

    private static final class EntityStats {
        long totalSpawns = 0L;
        long totalRemovals = 0L;
        long lifetimeSamples = 0L;
        long totalLifetimeTicks = 0L;
        long minLifetime = Long.MAX_VALUE;
        long maxLifetime = 0L;
        final Map<String, Long> spawnReasons = new ConcurrentHashMap<>();
        final Map<String, Long> removalReasons = new ConcurrentHashMap<>();

        void recordSpawn(String reason) {
            totalSpawns++;
            spawnReasons.merge(reason, 1L, Long::sum);
        }

        void recordRemoval(String reason, @Nullable Long lifetime) {
            totalRemovals++;
            removalReasons.merge(reason, 1L, Long::sum);
            if (lifetime != null) {
                lifetimeSamples++;
                totalLifetimeTicks += lifetime;
                if (lifetime < minLifetime) minLifetime = lifetime;
                if (lifetime > maxLifetime) maxLifetime = lifetime;
            }
        }

        double avgLifetime() {
            return lifetimeSamples == 0L ? 0.0 : (double) totalLifetimeTicks / lifetimeSamples;
        }
    }
}
