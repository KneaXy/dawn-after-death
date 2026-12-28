package fr.kneaxy.dawn.mixin;

import fr.kneaxy.dawn.LocalPeace;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Used by the game for natural spawns and for spawners. */
@Mixin(SpawnPlacements.class)
public abstract class SpawnPlacementsMixin {
    @Inject(method = "checkSpawnRules", at = @At("HEAD"), cancellable = true)
    private static void dawn$keepAway(
            EntityType<?> type, ServerLevelAccessor world, MobSpawnType reason, BlockPos pos, RandomSource random,
            CallbackInfoReturnable<Boolean> info) {
        if (LocalPeace.blocks(type, world, pos)) info.setReturnValue(false);
    }
}
