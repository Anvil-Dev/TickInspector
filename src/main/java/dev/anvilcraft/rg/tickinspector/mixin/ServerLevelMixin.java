package dev.anvilcraft.rg.tickinspector.mixin;

import dev.anvilcraft.rg.tickinspector.TickInspectorServerRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Shadow
    @Final
    private PersistentEntitySectionManager<Entity> entityManager;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void tickInspector$deepFreeze(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (!TickInspectorServerRules.tickFreezeDeep) return;
        ServerLevel self = (ServerLevel) (Object) this;
        var tickManager = self.getServer().tickRateManager();
        if (tickManager.isFrozen() && !tickManager.isSteppingForward()) {
            // Keep chunk loading, block change broadcasts, and entity section/tracking sync alive
            // while skipping weather, scheduled ticks, raids, entities, and block entities.
            self.getChunkSource().tick(hasTimeLeft, true);
            this.entityManager.tick();
            ((ChunkMapAccessor) self.getChunkSource().chunkMap).tickInspector$sendEntityChanges();
            ci.cancel();
        }
    }
}
