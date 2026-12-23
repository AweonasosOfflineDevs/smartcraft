package net.smartgo.smartcraft.gametest;

import java.util.HashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPlant;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV17;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/** The colours of the ring's sectors: inside only, each its own, and the same in worlds that had them all dark. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartSectorColourGameTests {
    /** {x0, x1, z0, z1}: a slice of each sector that goes through the band, from the hole to the outside. */
    private static final int[][] SLICES = {{576, 800, 48, 100}, {576, 720, 312, 372}, {20, 110, 600, 800}};

    @GameTest(template = "test/empty", batch = "smart_colours", timeoutTicks = 400)
    public static void sectorsAreColouredOnlyInside(GameTestHelper helper) {
        for (int s = 0; s < SLICES.length; s++) {
            int[] r = SLICES[s];
            var own = SectorColour.values()[s];
            Map<BlockPos, BlockState> now = new java.util.HashMap<>(), before = new java.util.HashMap<>();
            ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(r[0], 0, r[2])), high = new ChunkPos(SmartMonument.CENTER.offset(r[1], 0, r[3]));
            for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { var chunk = new ChunkPos(x, z); if (!LegacySmartMonumentV17.differs(chunk)) { continue; } now.putAll(SmartMonument.blueprint(chunk)); before.putAll(LegacySmartMonumentV17.chunk(chunk)); } }
            helper.assertTrue(now.keySet().equals(before.keySet()), own + ": colour adds and removes nothing");
            int walls = 0, lights = 0, red = 0, seen = 0;
            for (var cell : now.entrySet()) {
                BlockPos pos = cell.getKey();
                BlockState is = cell.getValue(), was = before.get(pos);
                if (is.is(ModBlocks.SMART_RESONATOR.get()) && SmartMonumentPalette.sectorAt(pos.getX(), pos.getY(), pos.getZ()) == s + 1) { red++; }
                if (is == was) { continue; }
                boolean lamp = own == SectorColour.TURQUOISE && is.is(ModBlocks.SMART_LAMP.get());
                helper.assertTrue(lamp || own.all().contains(is.getBlock()), own + ": painted with something else at " + pos + ": " + is);
                // Lights have a relief: they are set in a wall that goes on behind them.
                helper.assertTrue(lamp || is.is(own.light()) || is.isSolidRender(helper.getLevel(), pos) == was.isSolidRender(helper.getLevel(), pos), own + ": a wall stays as solid as it was at " + pos);
                if (lamp || is.is(own.light())) { lights++; } else { walls++; }
                // From outside nothing shows: no coloured block has the sky beside it.
                int x = pos.getX() - SmartMonument.CENTER.getX(), z = pos.getZ() - SmartMonument.CENTER.getZ();
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    int nx = x + side.getStepX(), nz = z + side.getStepZ();
                    if (nx <= r[0] || nx >= r[1] || nz <= r[2] || nz >= r[3] || !LegacySmartMonumentV17.differs(new ChunkPos(pos.relative(side))) || now.containsKey(pos.relative(side))) { continue; }
                    seen++;
                    helper.assertTrue(SmartMonumentPalette.sectorAt(pos.getX() + side.getStepX(), pos.getY(), pos.getZ() + side.getStepZ()) == s + 1, own + ": colour shows outside at " + pos);
                }
            }
            helper.assertTrue(walls > 3000 && lights > 100 && seen > 1000, own + ": walls " + walls + ", lights " + lights + ", in sight " + seen);
            helper.assertTrue(red < lights, own + ": its lights are its own: " + red + " red, " + lights + " coloured");
        }
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_colours", timeoutTicks = 100)
    public static void airKnowsItsSector(GameTestHelper helper) {
        int[][] places = {{720, 64, 0, 1}, {720, 20, 60, 1}, {650, 66, 336, 2}, {384, 20, 600, 2}, {0, -60, 720, 3}, {0, -130, 720, 3}, {-220, -130, 700, 3},
                {0, 40, 0, 0}, {720, 130, 0, 0}, {0, 20, 720, 0}, {-720, -160, 0, 5}, {-660, -200, 220, 5}, {-720, -60, 0, 0}, {900, 60, 0, 0}, {0, -260, 720, 0}, {-384, -90, 600, 4}, {-600, -140, 384, 4}, {-537, -127, 536, 4}, {-384, -80, -600, 6}, {-600, -140, -384, 6}, {-537, -127, -537, 6}, {384, 30, -600, 8}, {600, 40, -384, 8}, {536, 40, -537, 8}, {536, 25, -537, 8}, {536, 120, -537, 0}, {0, -60, -720, 7}, {220, -10, -700, 7}, {-220, -120, -700, 7}, {0, 20, -720, 0}, {-537, -60, 536, 0}};
        for (int[] p : places) {
            int sector = SmartMonumentPalette.sectorAt(SmartMonument.CENTER.getX() + p[0], SmartMonument.CENTER.getY() + p[1], SmartMonument.CENTER.getZ() + p[2]);
            helper.assertTrue(sector == p[3], "At " + p[0] + " " + p[1] + " " + p[2] + " the sector should be " + p[3] + ", found " + sector);
        }
        helper.succeed();
    }

    /** A dark plant already running gets its colour: walls, the lights that were on and the new ones; the player's blocks stay. */
    @GameTest(template = "test/empty", batch = "smart_colours_upgrade", timeoutTicks = 400)
    public static void runningPlantGainsItsColour(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(640, 0, 360));
        var old = LegacySmartMonumentV17.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        var cells = SmartMonumentSectorTwo.circuits(chunk);
        level.getChunk(chunk.x, chunk.z);
        for (var cell : old.entrySet()) { level.setBlock(cell.getKey(), cell.getValue(), 2 | 16); }
        Block red = ModBlocks.SMART_RESONATOR.get(), light = SectorColour.TURQUOISE.light();
        var relit = new HashSet<BlockPos>();
        int fresh = 0;
        for (var cell : cells) {
            if (!cell.on().is(light)) { continue; }
            helper.assertTrue(plan.get(cell.pos()) != null && plan.get(cell.pos()).is(ModBlocks.SMART_LAMP.get()), "Every light of the plant is built dark: " + cell.pos());
            if (old.get(cell.pos()).is(ModBlocks.SMART_LAMP.get())) { level.setBlock(cell.pos(), red.defaultBlockState(), 2 | 16); } else { fresh++; }
            relit.add(cell.pos());
        }
        helper.assertTrue(fresh > 3 && relit.size() > fresh, "Lights old and new: " + relit.size() + ", " + fresh);
        BlockPos kept = plan.keySet().stream().filter(pos -> plan.get(pos).is(SectorColour.TURQUOISE.bricks())).findFirst().orElseThrow();
        level.setBlock(kept, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16);
        CompoundTag circuits = new CompoundTag();
        circuits.putInt("Open", SmartPlant.CIRCUITS.all());
        circuits.putLongArray("Chunks", new long[]{chunk.toLong()});
        circuits.putIntArray("Circuits", new int[]{SmartPlant.CIRCUITS.all()});
        level.getDataStorage().set("smartcraft_plant", SmartCircuits.Data.load(circuits));
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 17);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 17 chunk must be upgraded");
        helper.assertTrue(level.getBlockState(kept).is(Blocks.GOLD_BLOCK), "The player's block stays");
        for (BlockPos pos : relit) { helper.assertTrue(level.getBlockState(pos).is(light), "The light at " + pos + " shines in the plant's colour, found " + level.getBlockState(pos)); }
        for (var cell : plan.entrySet()) {
            if (cell.getKey().equals(kept) || relit.contains(cell.getKey())) { continue; }
            helper.assertTrue(level.getBlockState(cell.getKey()).is(cell.getValue().getBlock()), "Not brought up to date: " + cell.getKey());
        }
        for (var cell : plan.entrySet()) { level.setBlock(cell.getKey(), cell.getValue(), 2 | 16); }
        level.getDataStorage().set("smartcraft_plant", new SmartCircuits.Data());
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}
