package fr.kneaxy.dawn.mixin;

import fr.kneaxy.dawn.Dawn;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Inject(method = "respawn", at = @At("RETURN"))
    private void dawn$respawned(
            ServerPlayer old, boolean keepEverything, CallbackInfoReturnable<ServerPlayer> info) {
        // keepEverything is true when coming back from the End, which is not a death.
        if (!keepEverything) Dawn.respawned(old, info.getReturnValue());
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void dawn$leaving(ServerPlayer player, CallbackInfo info) {
        Dawn.leaving(player.getServer());
    }
}
