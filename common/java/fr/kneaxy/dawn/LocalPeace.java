package fr.kneaxy.dawn;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;

/** Keeps monsters away from the places where players just respawned, without changing the difficulty. */
public final class LocalPeace {
    private static final class Zone {
        final ServerLevel world;
        final AABB box;
        int remaining;

        Zone(ServerLevel world, AABB box, int remaining) {
            this.world = world;
            this.box = box;
            this.remaining = remaining;
        }
    }

    // Spawn checks can also come from world generation threads.
    private static final List<Zone> ZONES = new CopyOnWriteArrayList<>();

    /** False if another mod does not want the game to remove this monster. Only Forge has a common way to ask. */
    public static BiPredicate<Mob, ServerLevel> allowed = (mob, world) -> true;

    private LocalPeace() {}

    /** The zone does not follow the player, so it cannot be used to clear an area while walking. */
    static void start(ServerPlayer player, int radius, int ticks) {
        Zone zone = new Zone(
            player.serverLevel(), new AABB(player.position(), player.position()).inflate(radius), ticks);
        ZONES.add(zone);
        clean(zone);
    }

    static void clear() {
        ZONES.clear();
    }

    static void tick() {
        for (Zone zone : ZONES) {
            if (--zone.remaining <= 0) {
                ZONES.remove(zone);
            } else if (zone.remaining % 10 == 0) {
                // Some chunks load after the respawn, and monsters can walk in.
                clean(zone);
            }
        }
    }

    /** True if this monster must not appear here for now. */
    public static boolean blocks(EntityType<?> type, LevelAccessor world, BlockPos pos) {
        for (Zone zone : ZONES) {
            if (zone.world == world && zone.box.contains(pos.getX() + .5, pos.getY(), pos.getZ() + .5)) {
                return type.getCategory() == MobCategory.MONSTER && !isListed(type);
            }
        }
        return false;
    }

    private static void clean(Zone zone) {
        for (Mob mob : zone.world.getEntitiesOfClass(Mob.class, zone.box)) {
            if (canRemove(mob, zone.world)) mob.discard();
        }
    }

    private static boolean canRemove(Mob mob, ServerLevel world) {
        return (mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER)
            && mob.canChangeDimensions() // false for bosses
            && !mob.hasCustomName()
            && !mob.isPersistenceRequired()
            && !mob.requiresCustomPersistence() // cannot despawn right now
            // False if the game would not remove it now, however far the players are.
            // It is always false for wardens, which are not permanent: they leave by digging into the ground.
            && (mob instanceof Warden || mob.removeWhenFarAway(Double.MAX_VALUE))
            && !isListed(mob.getType())
            && allowed.test(mob, world)
            && !isOwned(mob);
    }

    private static boolean isListed(EntityType<?> type) {
        String id = EntityType.getKey(type).toString();
        for (String pattern : Config.NEVER_REMOVE.get()) {
            if (id.matches(Pattern.quote(pattern.trim()).replace("*", "\\E.*\\Q"))) return true;
        }
        return false;
    }

    /** Mods have their own tamed creatures, so look at the saved data instead of the class. */
    private static boolean isOwned(Mob mob) {
        CompoundTag data = mob.saveWithoutId(new CompoundTag());
        for (String key : new String[] {"Owner", "OwnerUUID", "OwnerId"}) {
            if (data.hasUUID(key) || !data.getString(key).isEmpty()) return true;
        }
        return false;
    }
}
