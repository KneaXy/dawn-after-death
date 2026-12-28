package fr.kneaxy.dawn;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * After a player dies: back to dawn of the same day, clear weather, and a short time of peace.
 * Server owners can also run their own commands.
 *
 * <p>The same code is used on Forge and Fabric. It is called by the mixins, on the server thread.
 */
public final class Dawn {
    static final Logger LOG = LogManager.getLogger("Dawn After Death");

    /** A player and the place where their commands run. */
    private record Place(ServerPlayer player, ServerLevel world, Vec3 position, Vec2 rotation) {
        static Place of(ServerPlayer player) {
            return new Place(player, player.serverLevel(), player.position(), player.getRotationVector());
        }
    }

    private static MinecraftServer server;
    /** For each death of this tick, world time at the start of that day. */
    private static final List<Long> dayStarts = new ArrayList<>();
    private static final List<Place> deaths = new ArrayList<>();
    private static final List<ServerPlayer> respawns = new ArrayList<>();
    /** Difficulty to put back, or null when the timer is not running. */
    private static Difficulty restore;
    /** Difficulty used while the timer is running. */
    private static Difficulty temporary = Difficulty.PEACEFUL;
    /** File that remembers the difficulty if the server stops before it is restored. */
    private static Path marker;
    private static int remaining;
    private static int ticks;

    private Dawn() {}

    private static Difficulty current() {
        return server.getWorldData().getDifficulty();
    }

    /** Fake players made by mods are subclasses. */
    private static boolean isReal(ServerPlayer player) {
        return player.getClass() == ServerPlayer.class && player.getServer() == server;
    }

    private static void start(MinecraftServer started) {
        // In single player, a new server starts every time a world is opened.
        clear();
        server = started;
        Config.start(server.getServerDirectory().toPath().resolve("config"));
        marker = server.getWorldPath(LevelResource.ROOT).resolve("kneaxy-dawn.restore");
        if (Files.isRegularFile(marker)) {
            try {
                // "HARD PEACEFUL": previous, then temporary difficulty.
                String[] saved = Files.readString(marker, StandardCharsets.US_ASCII).trim().split(" ");
                Difficulty previous = Difficulty.valueOf(saved[0]);
                temporary = saved.length > 1 ? Difficulty.valueOf(saved[1]) : Difficulty.PEACEFUL;
                restore = previous;
                finish();
            } catch (IOException | IllegalArgumentException error) {
                LOG.error("[Dawn After Death] Could not read the saved difficulty", error);
            }
        }
        LOG.info("[Dawn After Death] Ready: enabled={}, difficulty={}", Config.ENABLED.get(), current());
    }

    private static void clear() {
        server = null;
        restore = null;
        remaining = ticks = 0;
        dayStarts.clear();
        deaths.clear();
        respawns.clear();
        LocalPeace.clear();
    }

    /** At the end of each server tick. */
    public static void tick(MinecraftServer ticking) {
        if (server != ticking) start(ticking);
        if (++ticks % 100 == 0) Config.reload();
        if (restore != null && (current() != temporary || --remaining <= 0)) finish();
        applyDeaths();
        applyRespawns();
        LocalPeace.tick();
    }

    public static void stop(MinecraftServer stopping) {
        if (server != stopping) return;
        applyDeaths();
        finish();
        clear();
    }

    /** After a player died. Not called when another mod cancels the death. */
    public static void died(ServerPlayer player) {
        if (server == null || !isReal(player)) return;
        long now = server.overworld().getDayTime();
        dayStarts.add(now - Math.floorMod(now, 24000L));
        deaths.add(Place.of(player));
    }

    /** After a death only, not when coming back from the End. */
    public static void respawned(ServerPlayer old, ServerPlayer player) {
        if (server == null || !isReal(player)) return;
        // With an instant respawn, the commands of the death may still be waiting. The old player is gone by now.
        deaths.replaceAll(death ->
            death.player == old ? new Place(player, death.world, death.position, death.rotation) : death);
        respawns.add(player);
    }

    /** Restores the difficulty right away when the last player leaves. */
    public static void leaving(MinecraftServer from) {
        if (server == null || server != from || server.getPlayerCount() > 1) return;
        applyDeaths();
        finish();
    }

    private static void applyDeaths() {
        if (deaths.isEmpty()) return;
        long dayStart = dayStarts.get(dayStarts.size() - 1);
        List<Place> places = List.copyOf(deaths);
        dayStarts.clear();
        deaths.clear();
        if (!Config.ENABLED.get()) return;
        begin(dayStart);
        for (Place place : places) run(Config.ON_DEATH.get(), place);
    }

    private static void applyRespawns() {
        if (respawns.isEmpty()) return;
        List<ServerPlayer> players = List.copyOf(respawns);
        respawns.clear();
        if (!Config.ENABLED.get()) return;
        for (ServerPlayer player : players) {
            if (Config.CHANGE_DIFFICULTY.get() && Config.PEACE_MODE.get() == Config.PeaceMode.LOCAL) {
                LocalPeace.start(player, Config.LOCAL_RADIUS.get(), Config.SECONDS.get() * 20);
            }
            run(Config.ON_RESPAWN.get(), Place.of(player));
        }
    }

    /** Runs commands as the player, at this place, with the permissions of the server console. */
    private static void run(List<String> commands, Place place) {
        for (String command : commands) {
            CommandSourceStack source = server.createCommandSourceStack()
                .withEntity(place.player)
                .withLevel(place.world)
                .withPosition(place.position)
                .withRotation(place.rotation)
                .withSuppressedOutput(); // no chat or console message for each command
            if (server.getCommands().performPrefixedCommand(source, command) <= 0) {
                LOG.warn("[Dawn After Death] Command had no effect: {}", command);
            }
        }
    }

    private static void begin(long dayStart) {
        ServerLevel world = server.overworld();
        // Only the clock changes. Game time, scheduled ticks and world age keep advancing.
        if (Config.CHANGE_TIME.get()) world.setDayTime(dayStart + Config.TIME_OF_DAY.get());
        clearWeather((ServerLevelData) world.getLevelData());
        if (Config.CHANGE_DIFFICULTY.get() && Config.PEACE_MODE.get() == Config.PeaceMode.WORLD) lowerDifficulty();
    }

    private static void clearWeather(ServerLevelData data) {
        boolean rain = Config.CLEAR_RAIN.get();
        boolean thunder = Config.CLEAR_THUNDER.get();
        // A zero timer with its state off lets the next weather tick draw a natural dry interval.
        if (rain || thunder) data.setClearWeatherTime(0);
        if (rain) {
            data.setRainTime(0);
            data.setRaining(false);
        }
        if (thunder) {
            data.setThunderTime(0);
            data.setThundering(false);
        }
    }

    private static void lowerDifficulty() {
        if (restore != null && current() != temporary) finish();
        if (restore == null) {
            Difficulty previous = current();
            Difficulty wanted = Config.TEMPORARY_DIFFICULTY.get();
            if (previous.getId() <= wanted.getId()) return; // already as easy
            try {
                Files.writeString(marker, previous.name() + " " + wanted.name(), StandardCharsets.US_ASCII);
            } catch (IOException error) {
                LOG.error("[Dawn After Death] Could not save the difficulty, leaving it unchanged", error);
                return;
            }
            restore = previous;
            temporary = wanted;
            server.setDifficulty(wanted, true);
            if (current() != wanted) { // hardcore worlds always stay on Hard
                finish();
                return;
            }
        }
        remaining = Config.SECONDS.get() * 20;
    }

    private static void finish() {
        if (restore == null) return;
        // Leave manual difficulty changes made during the timer alone.
        if (current() == temporary) server.setDifficulty(restore, true);
        if (current() == temporary && restore != temporary) {
            remaining = 1; // try again
            return;
        }
        restore = null;
        remaining = 0;
        try {
            Files.deleteIfExists(marker);
        } catch (IOException error) {
            LOG.error("[Dawn After Death] Could not delete the saved difficulty", error);
        }
    }
}
