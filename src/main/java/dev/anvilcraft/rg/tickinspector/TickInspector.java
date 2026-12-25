package dev.anvilcraft.rg.tickinspector;

import com.mojang.logging.LogUtils;
import dev.anvilcraft.lib.v2.network.register.NetworkRegistrar;
import dev.anvilcraft.rg.tickinspector.command.TickInspectorCommands;
import dev.anvilcraft.rg.tickinspector.lifetime.LifeTimeTracker;
import dev.anvilcraft.rg.tickinspector.profiler.TickProfiler;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

@Mod(TickInspector.MOD_ID)
public class TickInspector {
    public static final String MOD_ID = "tick_inspector";
    public static final String NETWORK_VERSION = "1";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TickInspector(@NotNull IEventBus modEventBus, @SuppressWarnings("unused") @NotNull ModContainer modContainer) {
        modEventBus.addListener(this::registerPayloads);

        NeoForge.EVENT_BUS.addListener(TickProfiler::onServerTickPre);
        NeoForge.EVENT_BUS.addListener(TickProfiler::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(TickProfiler::onLevelTickPre);
        NeoForge.EVENT_BUS.addListener(TickProfiler::onLevelTickPost);
        NeoForge.EVENT_BUS.addListener(TickProfiler::onServerStopped);

        NeoForge.EVENT_BUS.addListener(LifeTimeTracker::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(LifeTimeTracker::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(LifeTimeTracker::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(LifeTimeTracker::onMobDespawn);
        NeoForge.EVENT_BUS.addListener(LifeTimeTracker::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(LifeTimeTracker::onServerStopped);

        NeoForge.EVENT_BUS.addListener(TickInspectorCommands::register);
    }

    private void registerPayloads(@NotNull RegisterPayloadHandlersEvent event) {
        NetworkRegistrar.register(event.registrar(NETWORK_VERSION).optional(), MOD_ID);
    }

    public static @NotNull Identifier id(@NotNull String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
