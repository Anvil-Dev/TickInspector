package dev.anvilcraft.rg.tickinspector.mixin;

import dev.anvilcraft.rg.tickinspector.TickInspectorServerRules;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void tickInspector$deepFreeze(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (!TickInspectorServerRules.tickFreezeDeep) return;
        ServerLevel self = (ServerLevel) (Object) this;
        var tickManager = self.getServer().tickRateManager();
        if (tickManager.isFrozen() && !tickManager.isSteppingForward()) {
            ci.cancel();
        }
    }
}
