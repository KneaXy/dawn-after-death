package fr.kneaxy.dawn.mixin;

import fr.kneaxy.dawn.Dawn;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class ServerMixin {
    @Inject(method = "tickServer", at = @At("TAIL"))
    private void dawn$tick(BooleanSupplier hasTime, CallbackInfo info) {
        Dawn.tick((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void dawn$stop(CallbackInfo info) {
        Dawn.stop((MinecraftServer) (Object) this);
    }
}
