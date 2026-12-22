package net.smartgo.smartcraft.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoSummoning;
import net.smartgo.smartcraft.worldgen.SmartMonument;

/** Darkgo's summoning in the real monument arena: beam, explosion, descent, fight, and the planet reforming. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class DarkgoSummoningGameTests {
    @GameTest(template = "test/empty", batch = "darkgo_summoning", timeoutTicks = 6000)
    public static void headOnTheArenaResonatorSummonsDarkgo(GameTestHelper helper) {
        var smart = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        helper.assertTrue(smart != null, "Smart dimension must load");
        ChunkPos chunk = new ChunkPos(SmartMonument.CORE_MARKER);
        smart.setChunkForced(chunk.x, chunk.z, true);
        // The test server ticks far faster than a game: the arena must be up and ticking before the ritual starts.
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) smart.getChunk(chunk.x + x, chunk.z + z);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(smart.isPositionEntityTicking(DarkgoSummoning.HEAD), "The arena is loaded"))
                .thenExecute(() -> summon(helper, smart, chunk));
    }
    private static void summon(GameTestHelper helper, net.minecraft.server.level.ServerLevel smart, ChunkPos chunk) {
        DarkgoSummoning.reset(smart);
        var resonatorBefore = smart.getBlockState(SmartMonument.CORE_MARKER);
        smart.setBlock(SmartMonument.CORE_MARKER, ModBlocks.SMART_RESONATOR.get().defaultBlockState(), 3);
        smart.setBlock(DarkgoSummoning.HEAD, Blocks.AIR.defaultBlockState(), 3);

        helper.assertTrue(DarkgoSummoning.start(smart), "The ritual starts");
        helper.assertTrue(smart.getBlockState(DarkgoSummoning.HEAD).is(ModBlocks.DARKGO.get()), "The head sits on the resonator");
        helper.assertTrue(!DarkgoSummoning.start(smart), "Only one summoning at a time");
        helper.runAfterDelay(DarkgoSummoning.EXPLODE_TICK + 5, () ->
                helper.assertTrue(smart.isEmptyBlock(DarkgoSummoning.HEAD), "The head is spent when the planet explodes"));
        int landed = DarkgoSummoning.APPEAR_TICK + (int) Math.ceil(264 / DarkgoSummoning.DESCENT_SPEED) + 20;
        helper.runAfterDelay(landed, () -> {
            helper.assertTrue(DarkgoSummoning.phase(smart) == DarkgoSummoning.Phase.FIGHT, "The fight has started: " + DarkgoSummoning.phase(smart));
            var bosses = smart.getEntitiesOfClass(Darkgo.class, new net.minecraft.world.phys.AABB(DarkgoSummoning.HEAD).inflate(16, 8, 16));
            helper.assertTrue(bosses.size() == 1, "Darkgo landed in the arena: " + bosses.size());
            Darkgo darkgo = bosses.get(0);
            helper.assertTrue(!darkgo.isNoAi() && !darkgo.isNoGravity() && !darkgo.isInvulnerable(), "He fights once he lands");
            darkgo.discard();
        });
        helper.runAfterDelay(landed + 5, () -> {
            helper.assertTrue(DarkgoSummoning.phase(smart) == DarkgoSummoning.Phase.REFORM, "Darkgo gone: the planet reforms");
            DarkgoSummoning.reset(smart);
            smart.setBlock(SmartMonument.CORE_MARKER, resonatorBefore, 3);
            smart.setChunkForced(chunk.x, chunk.z, false);
            helper.succeed();
        });
    }
}
