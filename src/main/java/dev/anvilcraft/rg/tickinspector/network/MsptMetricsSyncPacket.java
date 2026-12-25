package dev.anvilcraft.rg.tickinspector.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.rg.tickinspector.TickInspector;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;

/**
 * S2C MSPT/TPS metrics packet broadcast when `syncServerMsptMetricsData` is enabled.
 */
public record MsptMetricsSyncPacket(
    double mspt,
    double tps,
    boolean frozen,
    boolean sprinting,
    long serverTickCount
) implements IClientboundPacket {
    public static final Type<MsptMetricsSyncPacket> TYPE = IPacket.type(TickInspector.id("mspt_metrics"));

    private static volatile double lastMspt = 0.0;
    private static volatile double lastTps = 20.0;
    private static volatile boolean lastFrozen = false;
    private static volatile boolean lastSprinting = false;

    public static final StreamCodec<RegistryFriendlyByteBuf, MsptMetricsSyncPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public @NotNull MsptMetricsSyncPacket decode(@NotNull RegistryFriendlyByteBuf buf) {
            return new MsptMetricsSyncPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarLong()
            );
        }

        @Override
        public void encode(@NotNull RegistryFriendlyByteBuf buf, @NotNull MsptMetricsSyncPacket p) {
            buf.writeDouble(p.mspt);
            buf.writeDouble(p.tps);
            buf.writeBoolean(p.frozen);
            buf.writeBoolean(p.sprinting);
            buf.writeVarLong(p.serverTickCount);
        }
    };

    @Override
    public @NotNull Type<MsptMetricsSyncPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        lastMspt = mspt;
        lastTps = tps;
        lastFrozen = frozen;
        lastSprinting = sprinting;
    }

    public static double getLastMspt() {
        return lastMspt;
    }

    public static double getLastTps() {
        return lastTps;
    }

    public static boolean isLastFrozen() {
        return lastFrozen;
    }

    public static boolean isLastSprinting() {
        return lastSprinting;
    }
}
