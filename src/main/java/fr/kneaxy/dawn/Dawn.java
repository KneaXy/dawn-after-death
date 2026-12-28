package fr.kneaxy.dawn;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.storage.FolderName;
import net.minecraft.world.storage.IServerWorldInfo;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.network.FMLNetworkConstants;
import org.apache.commons.lang3.tuple.Pair;

/**
 * After a player dies: back to dawn of the same day, clear weather, and a short time in Peaceful.
 * Works in single player and on servers. Every part can be changed or turned off in the config file.
 *
 * <p>Names such as func_241755_D_ are SRG names, the ones Minecraft 1.16.5 uses when running with Forge.
 */
@Mod("kneaxydawn")
public final class Dawn {
    static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue ENABLED;
    static final ForgeConfigSpec.BooleanValue CHANGE_TIME;
    static final ForgeConfigSpec.IntValue TIME_OF_DAY;
    static final ForgeConfigSpec.BooleanValue CLEAR_RAIN;
    static final ForgeConfigSpec.BooleanValue CLEAR_THUNDER;
    static final ForgeConfigSpec.BooleanValue CHANGE_DIFFICULTY;
    static final ForgeConfigSpec.EnumValue<Difficulty> TEMPORARY_DIFFICULTY;
    static final ForgeConfigSpec.IntValue SECONDS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ENABLED = builder
            .comment("Turns the whole mod on or off.")
            .define("enabled", true);

        builder.push("time");
        CHANGE_TIME = builder
            .comment("Changes the time of day after a player dies.")
            .define("changeTime", true);
        TIME_OF_DAY = builder
            .comment(
                "Time to set, within the current day. 0 = dawn, 6000 = noon, 12000 = sunset, 18000 = midnight.",
                "If the player dies earlier in the day than this, time moves forward.")
            .defineInRange("timeOfDay", 0, 0, 23999);
        builder.pop();

        builder.push("weather");
        CLEAR_RAIN = builder
            .comment("Stops the rain after a player dies. Without rain, a thunderstorm is not active either.")
            .define("clearRain", true);
        CLEAR_THUNDER = builder
            .comment("Stops the thunder after a player dies. If clearRain is false, the rain continues.")
            .define("clearThunder", true);
        builder.pop();

        builder.push("difficulty");
        CHANGE_DIFFICULTY = builder
            .comment("Lowers the difficulty for a short time after a player dies, then restores it.")
            .define("changeDifficulty", true);
        TEMPORARY_DIFFICULTY = builder
            .comment(
                "Difficulty used during that time. It is never raised: nothing changes if the world is already as easy.",
                "Only PEACEFUL removes monsters.")
            .defineEnum(
                "temporaryDifficulty", Difficulty.PEACEFUL, Difficulty.PEACEFUL, Difficulty.EASY, Difficulty.NORMAL);
        SECONDS = builder
            .comment("How long it lasts, in seconds.")
            .defineInRange("seconds", 3, 1, 3600);
        builder.pop();
        SPEC = builder.build();
    }
    private static final class Death {
        final LivingDeathEvent event;
        /** World time at the start of the day the player died in. */
        final long dayStart;

        Death(LivingDeathEvent event, long now) {
            this.event = event;
            this.dayStart = now - Math.floorMod(now, 24000L);
        }
    }

    private final List<Death> deaths = new ArrayList<>();
    private MinecraftServer server;
    /** Difficulty to put back, or null when the timer is not running. */
    private Difficulty restore;
    /** Difficulty used while the timer is running. */
    private Difficulty temporary = Difficulty.PEACEFUL;
    /** File that remembers the difficulty if the server stops before it is restored. */
    private Path marker;
    private int remaining;

    public Dawn() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC, "dawn-after-death.toml");
        // Players can join without the mod.
        ModLoadingContext.get().registerExtensionPoint(
            ExtensionPoint.DISPLAYTEST,
            () -> Pair.of(() -> FMLNetworkConstants.IGNORESERVERONLY, (remote, side) -> true));
        MinecraftForge.EVENT_BUS.register(this);
    }

    private Difficulty current() {
        return server.func_240793_aU_().func_176130_y();
    }

    private static void log(String message) {
        System.out.println("[KneaXy Dawn] " + message);
    }

    @SubscribeEvent
    public void onStart(FMLServerStartedEvent e) {
        // In single player, a new server starts every time a world is opened.
        server = e.getServer();
        restore = null;
        remaining = 0;
        deaths.clear();
        marker = server.func_240776_a_(FolderName.field_237253_i_).resolve("kneaxy-dawn.restore");
        if (Files.isRegularFile(marker)) {
            try {
                // "HARD PEACEFUL": previous, then temporary difficulty. Versions before 1.3.0 only wrote the first.
                String[] saved = new String(Files.readAllBytes(marker), StandardCharsets.US_ASCII).trim().split(" ");
                Difficulty previous = Difficulty.valueOf(saved[0]);
                temporary = saved.length > 1 ? Difficulty.valueOf(saved[1]) : Difficulty.PEACEFUL;
                restore = previous;
                finish();
            } catch (IOException | IllegalArgumentException err) {
                log("Recovery marker unreadable: " + err);
            }
        }
        log("Ready. Enabled=" + ENABLED.get() + ", difficulty=" + current());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (server == null
            || !(event.getEntityLiving() instanceof ServerPlayerEntity)
            || event.getEntityLiving() instanceof FakePlayer
            || event.getEntityLiving().func_184102_h() != server
            || !server.func_213162_bc()) {
            return;
        }
        // Wait until event dispatch has finished so a later cancellation is honored.
        deaths.add(new Death(event, server.func_241755_D_().func_72820_D()));
    }

    private void begin(long dayStart) {
        if (!ENABLED.get()) return;
        ServerWorld world = server.func_241755_D_();
        if (CHANGE_TIME.get()) {
            // Only the clock changes. GameTime, scheduled ticks and world age keep advancing.
            world.func_241114_a_(dayStart + TIME_OF_DAY.get());
        }
        clearWeather((IServerWorldInfo) world.func_72912_H());
        log("Death: DayTime=" + world.func_72820_D() + ", rain=" + world.func_72912_H().func_76059_o()
            + ", thunder=" + world.func_72912_H().func_76061_m());
        if (CHANGE_DIFFICULTY.get()) lowerDifficulty();
    }

    private static void clearWeather(IServerWorldInfo info) {
        boolean rain = CLEAR_RAIN.get();
        boolean thunder = CLEAR_THUNDER.get();
        // Do not use forced clear time: in 1.16.5 it leaves both countdowns at 1.
        // A zero timer with its state off lets the next Overworld weather tick
        // draw a natural dry interval and allow seasonal adjustments.
        if (rain || thunder) info.func_230391_a_(0);
        if (rain) {
            info.func_76080_g(0);
            info.func_76084_b(false);
        }
        if (thunder) {
            info.func_76090_f(0);
            info.func_76069_a(false);
        }
    }

    private void lowerDifficulty() {
        if (restore != null && current() != temporary) finish();
        if (restore == null) {
            Difficulty prior = current();
            Difficulty wanted = TEMPORARY_DIFFICULTY.get();
            if (prior.func_151525_a() <= wanted.func_151525_a()) return; // already as easy
            try {
                Files.write(
                    marker,
                    (prior.name() + " " + wanted.name()).getBytes(StandardCharsets.US_ASCII),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            } catch (IOException err) {
                log("Could not save previous difficulty; leaving it unchanged: " + err);
                return;
            }
            restore = prior;
            temporary = wanted;
            server.func_147139_a(wanted, true);
            if (current() != wanted) { // hardcore worlds always stay on Hard
                finish();
                return;
            }
        }
        remaining = SECONDS.get() * 20;
        log("Difficulty=" + temporary + " for " + SECONDS.get() + " s. Return to " + restore);
    }

    private void finish() {
        if (restore == null) return;
        // Leave manual difficulty changes made during the timer alone.
        if (current() == temporary) server.func_147139_a(restore, true);
        if (current() == temporary && restore != temporary) {
            log("Difficulty restore pending");
            remaining = 1;
            return;
        }
        log("Timer cleared. Difficulty=" + current());
        restore = null;
        remaining = 0;
        try {
            Files.deleteIfExists(marker);
        } catch (IOException ex) {
            log("Cannot clear marker: " + ex);
        }
    }

    private void applyDeaths() {
        if (deaths.isEmpty()) return;
        Long target = null;
        for (Death death : deaths) {
            if (!death.event.isCanceled()) target = death.dayStart;
        }
        deaths.clear();
        if (target != null) begin(target);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (server == null || e.phase != TickEvent.Phase.END) return;
        if (restore != null && (current() != temporary || --remaining <= 0)) finish();
        applyDeaths();
    }

    /** Restores the difficulty right away when the last player leaves. */
    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (server != null && e.getPlayer().func_184102_h() == server && server.func_71233_x() <= 1) {
            applyDeaths();
            finish();
        }
    }

    @SubscribeEvent
    public void onStop(FMLServerStoppingEvent e) {
        if (server != null && server == e.getServer()) {
            applyDeaths();
            finish();
            server = null;
            deaths.clear();
        }
    }
}
