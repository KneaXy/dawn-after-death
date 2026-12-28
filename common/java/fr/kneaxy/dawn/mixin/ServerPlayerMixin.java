package fr.kneaxy.dawn.mixin;

import fr.kneaxy.dawn.Dawn;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    /** At the end, so a death cancelled by Forge is not counted: the method returns earlier. */
    @Inject(method = "die", at = @At("TAIL"))
    private void dawn$died(DamageSource source, CallbackInfo info) {
        Dawn.died((ServerPlayer) (Object) this);
    }
}
