package dev.anvilcraft.rg.tickinspector.mixin;

import dev.anvilcraft.rg.tickinspector.TickInspectorServerRules;
import net.minecraft.world.ticks.LevelTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LevelTicks.class)
public abstract class LevelTicksMixin {
    @ModifyVariable(method = "tick", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int tickInspector$modifyTileTickLimit(int maxAllowedTicks) {
        int configured = TickInspectorServerRules.tileTickLimit;
        return configured > 0 ? configured : maxAllowedTicks;
    }
}
