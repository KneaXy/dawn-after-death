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
import net.minecraft.world.storage.FolderName;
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
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.network.FMLNetworkConstants;
import org.apache.commons.lang3.tuple.Pair;

/**
 * After a player dies: back to dawn of the same day, clear weather, and a short time in Peaceful.
 *
 * <p>Names such as func_241755_D_ are SRG names, the ones Minecraft 1.16.5 uses when running with Forge.
 */
@Mod("kneaxydawn")
public final class Dawn {
    /** Time spent in Peaceful: 60 ticks, about 3 seconds. */
    static final int PEACE_TICKS = 60;

    private static final class Death {
        final LivingDeathEvent event;
        /** World time at the start of the day the player died in. */
        final long dawn;

        Death(LivingDeathEvent event, long now) {
            this.event = event;
            this.dawn = now - Math.floorMod(now, 24000L);
        }
    }

    private final List<Death> deaths = new ArrayList<>();
    private MinecraftServer server;
    /** Difficulty to put back, or null when the timer is not running. */
    private Difficulty restore;
    /** File that remembers the difficulty if the server stops before it is restored. */
    private Path marker;
    private int remaining;

    public Dawn() {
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
        if (!e.getServer().func_71262_S()) return; // dedicated servers only
        server = e.getServer();
        marker = server.func_240776_a_(FolderName.field_237253_i_).resolve("kneaxy-dawn.restore");
        if (Files.isRegularFile(marker)) {
            try {
                restore = Difficulty.valueOf(
                    new String(Files.readAllBytes(marker), StandardCharsets.US_ASCII).trim());
                finish();
            } catch (IOException | IllegalArgumentException err) {
                log("Recovery marker unreadable: " + err);
            }
        }
        log("Ready. Same-day dawn, natural weather reset, Peaceful for " + PEACE_TICKS + " ticks. Difficulty="
            + current());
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

    private void begin(long morning) {
        // Reset the clock within the current day. GameTime, scheduled ticks and world age keep advancing.
        server.func_241755_D_().func_241114_a_(morning);
        // Do not use forced clear time: in 1.16.5 it leaves both countdowns at 1.
        // Zero timers with both states off let the next Overworld weather tick
        // draw independent natural dry intervals and allow seasonal adjustments.
        server.func_241755_D_().func_241113_a_(0, 0, false, false);
        log("Death: DayTime=" + morning + ", rain and thunder cleared, natural weather cycle");

        if (restore != null && current() != Difficulty.PEACEFUL) finish();
        if (restore == null) {
            Difficulty prior = current();
            if (prior == Difficulty.PEACEFUL) return;
            try {
                Files.write(
                    marker,
                    prior.name().getBytes(StandardCharsets.US_ASCII),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            } catch (IOException err) {
                log("Could not save previous difficulty; skipping Peaceful: " + err);
                return;
            }
            restore = prior;
            server.func_147139_a(Difficulty.PEACEFUL, true);
            if (current() != Difficulty.PEACEFUL) {
                finish();
                return;
            }
        }
        remaining = PEACE_TICKS;
        log("Peaceful until timer ends. Return to " + restore);
    }

    private void finish() {
        if (restore == null) return;
        // Leave manual difficulty changes made during the timer alone.
        if (current() == Difficulty.PEACEFUL) server.func_147139_a(restore, true);
        if (current() == Difficulty.PEACEFUL && restore != Difficulty.PEACEFUL) {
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
            if (!death.event.isCanceled()) target = death.dawn;
        }
        deaths.clear();
        if (target != null) begin(target);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (server == null || e.phase != TickEvent.Phase.END) return;
        if (restore != null && (current() != Difficulty.PEACEFUL || --remaining <= 0)) finish();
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
