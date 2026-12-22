package net.smartgo.smartcraft.gametest;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/** The game test server only: no wild mobs wandering into the tests, always night (the sun burns the test zombies). Its flat world is set up in build.gradle. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class GameTestWorld {
    private GameTestWorld() {}
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        server.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        server.overworld().setDayTime(14000);
    }

    private static final int WAIT_MS = 10, MAX_WAITS = 500;
    private static int waits;
    /**
     * This server never rests between ticks, so while an arena's chunks are still loading a test's clock would run on
     * without its mobs. The tests count game time: it stands still until every arena ticks (500 ticks in a row at most).
     * At the start of the tick, so that a test about to begin (its first tick is the next one) does not begin twice.
     */
    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.getServer() instanceof GameTestServer server)) return;
        var level = server.overworld();
        boolean loading = false;
        for (long chunk : level.getForcedChunks())
            if (!level.isPositionEntityTicking(new ChunkPos(chunk).getMiddleBlockPosition(0))) { loading = true; break; }
        if (!loading) { waits = 0; return; }
        if (waits >= MAX_WAITS) return;
        waits++;
        server.getWorldData().overworldData().setGameTime(level.getGameTime() - 1); // the level adds it back this tick
        try { Thread.sleep(WAIT_MS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
