package fr.kneaxy.dawn;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.IWorld;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.Event;

/** Keeps monsters away from the places where players just respawned, without changing the difficulty. */
final class LocalPeace {
    private static final class Zone {
        final ServerWorld world;
        final AxisAlignedBB box;
        int remaining;

        Zone(ServerWorld world, AxisAlignedBB box, int remaining) {
            this.world = world;
            this.box = box;
            this.remaining = remaining;
        }
    }

    // Spawn checks can also come from world generation threads.
    private final List<Zone> zones = new CopyOnWriteArrayList<>();

    /** The zone does not follow the player, so it cannot be used to clear an area while walking. */
    void start(ServerPlayerEntity player, int radius, int ticks) {
        AxisAlignedBB box = new AxisAlignedBB(player.func_213303_ch(), player.func_213303_ch()).func_186662_g(radius);
        Zone zone = new Zone(player.func_71121_q(), box, ticks);
        zones.add(zone);
        clean(zone);
    }

    void clear() {
        zones.clear();
    }

    void tick() {
        for (Zone zone : zones) {
            if (--zone.remaining <= 0) {
                zones.remove(zone);
            } else if (zone.remaining % 10 == 0) {
                // Some chunks load after the respawn, and monsters can walk in.
                clean(zone);
            }
        }
    }

    boolean covers(Entity entity, IWorld world, double x, double y, double z) {
        for (Zone zone : zones) {
            if (zone.world == world && zone.box.func_197744_e(x, y, z) && isMonster(entity)) return !isListed(entity);
        }
        return false;
    }

    private static void clean(Zone zone) {
        for (MobEntity mob : zone.world.func_217357_a(MobEntity.class, zone.box)) {
            if (canRemove(mob)) mob.func_70106_y();
        }
    }

    private static boolean isMonster(Entity entity) {
        return entity instanceof IMob || entity.func_200600_R().func_220339_d() == EntityClassification.MONSTER;
    }

    private static boolean canRemove(MobEntity mob) {
        return isMonster(mob)
            && mob.func_184222_aU() // false for bosses
            && !mob.func_145818_k_() // has a custom name
            && !mob.func_104002_bU() // marked as persistent
            && !mob.func_213392_I() // cannot despawn right now
            && mob.func_213397_c(Double.MAX_VALUE) // false if the game would not remove it now, however far the players are
            && !isListed(mob)
            // Another mod can refuse. The game asks the same question on every tick.
            && ForgeEventFactory.canEntityDespawn(mob) != Event.Result.DENY
            && !isOwned(mob);
    }

    private static boolean isListed(Entity entity) {
        String id = String.valueOf(entity.func_200600_R().getRegistryName());
        for (String pattern : Dawn.NEVER_REMOVE.get()) {
            if (id.matches(Pattern.quote(pattern.trim()).replace("*", "\\E.*\\Q"))) return true;
        }
        return false;
    }

    /** Mods have their own tamed creatures, so look at the saved data instead of the class. */
    private static boolean isOwned(MobEntity mob) {
        CompoundNBT data = mob.func_189511_e(new CompoundNBT());
        for (String key : new String[] {"Owner", "OwnerUUID", "OwnerId"}) {
            if (data.func_186855_b(key) || !data.func_74779_i(key).isEmpty()) return true;
        }
        return false;
    }
}
