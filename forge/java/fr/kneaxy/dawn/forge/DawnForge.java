package fr.kneaxy.dawn.forge;

import fr.kneaxy.dawn.LocalPeace;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.common.Mod;

/** Forge needs a class for each mod. The mod itself starts with the server, see Dawn. */
@Mod("kneaxydawn")
public final class DawnForge {
    public DawnForge() {
        // Another mod can refuse. The game asks the same question on every tick.
        LocalPeace.allowed = (mob, world) -> ForgeEventFactory.canEntityDespawn(mob, world) != Event.Result.DENY;
    }
}
