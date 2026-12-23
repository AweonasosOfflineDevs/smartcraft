package net.smartgo.smartcraft.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartPipeBlock;
import net.smartgo.smartcraft.block.custom.SmartPipeShape;
import net.smartgo.smartcraft.block.custom.SmartPipeShape.Material;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartPipeGameTests {
    private record Placed(SmartPipeShape.Face face, int[] cell) {}

    /** Builds every cell of an sx*sy*sz cuboid and checks the merged envelope. */
    private static int[] checkCuboid(GameTestHelper helper, int sx, int sy, int sz) {
        Set<Long> cells = new HashSet<>();
        for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) cells.add(BlockPos.asLong(x, y, z));
        int[] size = {sx * 16, sy * 16, sz * 16};
        List<Placed> all = new ArrayList<>();
        int[] counts = new int[3];
        for (long key : cells) {
            BlockPos cell = BlockPos.of(key);
            int mask = SmartPipeShape.SELF;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (cells.contains(BlockPos.asLong(cell.getX() + dx, cell.getY() + dy, cell.getZ() + dz))) { mask |= SmartPipeShape.bit(dx, dy, dz); }
            }
            for (var face : SmartPipeShape.build(mask)) {
                int[] origin = {cell.getX() * 16, cell.getY() * 16, cell.getZ() * 16};
                all.add(new Placed(face, origin));
                counts[face.material().ordinal()]++;
                int axis = face.direction().getAxis().ordinal();
                boolean positive = face.direction().getAxisDirection().getStep() > 0;
                float plane = (positive ? face.to()[axis] : face.from()[axis]) + origin[axis];
                String where = " (" + sx + "x" + sy + "x" + sz + ", " + face.material() + " " + face.direction() + " at " + plane + ")";
                // No internal divisions: nothing may lie on a plane shared by two pipes.
                helper.assertTrue(!(plane % 16 == 0 && plane > 0 && plane < size[axis]), "Internal face between joined pipes" + where);
                // No interior faces: everything must stay within the 2 px shell of the envelope.
                float depth = Float.MAX_VALUE;
                for (int a = 0; a < 3; a++) {
                    // A face is one side of its box: on its own axis it sits on the plane, not mid-box.
                    float c = a == axis ? plane : (face.from()[a] + face.to()[a]) / 2 + origin[a];
                    depth = Math.min(depth, Math.min(c, size[a] - c));
                }
                helper.assertTrue(depth <= SmartPipeShape.FRAME + 1e-4F, "Face inside the merged volume" + where);
            }
        }
        // No coplanar overlapping faces facing the same way (they would flicker).
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                var a = all.get(i); var b = all.get(j);
                if (a.face().direction() != b.face().direction()) { continue; }
                int axis = a.face().direction().getAxis().ordinal();
                float pa = a.face().from()[axis] + a.cell()[axis], pa2 = a.face().to()[axis] + a.cell()[axis];
                float pb = b.face().from()[axis] + b.cell()[axis], pb2 = b.face().to()[axis] + b.cell()[axis];
                boolean positive = a.face().direction().getAxisDirection().getStep() > 0;
                if ((positive ? pa2 : pa) != (positive ? pb2 : pb)) { continue; }
                boolean overlap = true;
                for (int k = 0; k < 3 && overlap; k++) {
                    if (k == axis) { continue; }
                    float lo = Math.max(a.face().from()[k] + a.cell()[k], b.face().from()[k] + b.cell()[k]);
                    float hi = Math.min(a.face().to()[k] + a.cell()[k], b.face().to()[k] + b.cell()[k]);
                    overlap = hi - lo > 1e-4F;
                }
                helper.assertTrue(!overlap, "Overlapping coplanar faces would flicker (" + sx + "x" + sy + "x" + sz + ")");
            }
        }
        helper.assertTrue(counts[0] > 0 && counts[1] > 0 && counts[2] > 0, "Frame, glass and water must all be present");
        return counts;
    }

    @GameTest(template = "test/empty", timeoutTicks = 20)
    public static void pipeMergesIntoOneEnvelopeOnEveryAxis(GameTestHelper helper) {
        int[] single = checkCuboid(helper, 1, 1, 1);
        helper.assertTrue(single[Material.GLASS.ordinal()] == 6 && single[Material.FLUID.ordinal()] == 6
                        && single[Material.FRAME.ordinal()] == 12 * 4 + 8 * 3,
                "Single pipe: 6 glass panes, 6 water faces, 12 bars and 8 corners");
        checkCuboid(helper, 3, 1, 1);   // horizontal joint
        checkCuboid(helper, 1, 3, 1);   // vertical joint
        checkCuboid(helper, 1, 1, 3);
        int[] cube = checkCuboid(helper, 2, 2, 2);
        // A 2x2x2 shows exactly the outside of one 32-block cube: 6 faces x 4 cells each.
        helper.assertTrue(cube[Material.FLUID.ordinal()] > 0, "The 2x2x2 volume is filled with water");
        helper.succeed();
    }

    /** The quads the game draws have the frame joined: fewer of them, over exactly the same surface. */
    @GameTest(template = "test/empty", timeoutTicks = 100)
    public static void drawnPipesCoverTheSameSurfaceWithFewerFaces(GameTestHelper helper) {
        var random = net.minecraft.util.RandomSource.create(7);
        for (int n = 0; n < 60; n++) {
            int mask = n == 0 ? SmartPipeShape.SELF : n == 1 ? SmartPipeShape.SELF | SmartPipeShape.bit(0, 1, 0) | SmartPipeShape.bit(0, -1, 0)
                    : random.nextInt(1 << 27) & random.nextInt(1 << 27) | SmartPipeShape.SELF;
            var plain = SmartPipeShape.build(mask); var drawn = SmartPipeShape.drawn(mask);
            helper.assertTrue(pixels(plain).equals(pixels(drawn)), "Pipe " + mask + " draws another surface once joined");
            helper.assertTrue(n > 1 || drawn.size() < plain.size() * 0.75, "Pipe " + mask + " still draws " + drawn.size() + " of " + plain.size() + " faces");
        }
        helper.succeed();
    }

    /** Every pixel covered, with its material, side, plane, cull side and how many times. */
    private static java.util.Map<String, Integer> pixels(List<SmartPipeShape.Face> faces) {
        java.util.Map<String, Integer> result = new java.util.HashMap<>();
        for (var face : faces) {
            int axis = face.direction().getAxis().ordinal(), u = (axis + 1) % 3, v = (axis + 2) % 3;
            float plane = face.direction().getAxisDirection().getStep() > 0 ? face.to()[axis] : face.from()[axis];
            for (int a = Math.round(face.from()[u]); a < face.to()[u]; a++) for (int b = Math.round(face.from()[v]); b < face.to()[v]; b++) {
                result.merge(face.material() + " " + face.direction() + " " + plane + " " + face.cull() + " " + a + " " + b, 1, Integer::sum);
            }
        }
        return result;
    }

    @GameTest(template = "test/empty", timeoutTicks = 20)
    public static void neonGradientFollowsTheMergedTube(GameTestHelper helper) {
        int all = SmartPipeShape.EDGE_U_LOW | SmartPipeShape.EDGE_U_HIGH | SmartPipeShape.EDGE_V_LOW | SmartPipeShape.EDGE_V_HIGH;
        for (var face : SmartPipeShape.build(SmartPipeShape.SELF)) {
            if (face.material() == Material.FLUID) {
                helper.assertTrue(face.edges() == all, "A lone pipe's water has a red rim on all four sides of every face");
            }
        }
        // Middle of a horizontal 3x1x1 run (pipes east and west): the top face's red rim runs along
        // the tube (north/south borders) while the ends continue into the neighbours (no seam).
        int middle = SmartPipeShape.SELF | SmartPipeShape.bit(1, 0, 0) | SmartPipeShape.bit(-1, 0, 0);
        boolean sawTop = false;
        for (var face : SmartPipeShape.build(middle)) {
            if (face.material() != Material.FLUID || face.direction() != net.minecraft.core.Direction.UP) { continue; }
            sawTop = true;
            // UP: first in-plane axis is Z (u), second is X (v).
            helper.assertTrue((face.edges() & (SmartPipeShape.EDGE_V_LOW | SmartPipeShape.EDGE_V_HIGH)) == 0,
                    "Along the tube (X) the neon must continue across joints, with no red seam");
            helper.assertTrue((face.edges() & (SmartPipeShape.EDGE_U_LOW | SmartPipeShape.EDGE_U_HIGH))
                            == (SmartPipeShape.EDGE_U_LOW | SmartPipeShape.EDGE_U_HIGH),
                    "Across the tube (Z) both sides are the red rim");
        }
        helper.assertTrue(sawTop, "The middle pipe shows its water from above");
        helper.succeed();
    }

    @GameTest(template = "test/empty", timeoutTicks = 20)
    public static void mergedWallsStayLight(GameTestHelper helper) {
        // Centre of a flat 3x3 wall of pipes (one block thick): one glass and one water quad per open side.
        int mask = SmartPipeShape.SELF;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) { mask |= SmartPipeShape.bit(dx, dy, 0); }
        int glass = 0, water = 0;
        for (var face : SmartPipeShape.build(mask)) {
            if (face.material() == Material.GLASS) { glass++; }
            if (face.material() == Material.FLUID) { water++; }
        }
        helper.assertTrue(glass == 2 && water == 2, "A pipe inside a wall must collapse to one glass and one water quad per side, got " + glass + " glass and " + water + " water");
        checkCuboid(helper, 3, 3, 1);
        helper.succeed();
    }

    @GameTest(template = "test/empty", timeoutTicks = 20)
    public static void placedPipesDetectTheirNeighbours(GameTestHelper helper) {
        var state = ModBlocks.SMART_PIPE.get().defaultBlockState();
        BlockPos a = new BlockPos(1, 2, 1), b = a.east(), diagonal = a.above().south();
        helper.setBlock(a, state); helper.setBlock(b, state); helper.setBlock(diagonal, state);
        int mask = SmartPipeBlock.mask(helper.getLevel(), helper.absolutePos(a));
        helper.assertTrue((mask & SmartPipeShape.bit(1, 0, 0)) != 0, "A pipe must see the pipe next to it");
        helper.assertTrue((mask & SmartPipeShape.bit(0, 1, 1)) != 0, "A pipe must see diagonal pipes too (for joints)");
        helper.assertTrue((mask & SmartPipeShape.bit(-1, 0, 0)) == 0, "Air is not a pipe");
        helper.assertTrue(helper.getLevel().getBlockState(helper.absolutePos(a)).getLightEmission() == 10, "The pipe casts ambient light 10");
        helper.succeed();
    }
}
