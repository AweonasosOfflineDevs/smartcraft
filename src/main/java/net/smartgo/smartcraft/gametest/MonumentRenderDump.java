package net.smartgo.smartcraft.gametest;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.worldgen.SmartMonument;

/**
 * Development aid: when SMARTCRAFT_RENDER_DIR is set, draws orthographic pictures of the ring
 * (real blocks and the distant coarse mesh) with the mod's textures, to check its look without a
 * client. Without the variable it does nothing.
 */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MonumentRenderDump {
    private static final int PX = 4;   // pixels per block in the real-block pictures
    private static final Map<Block, int[][]> TEXTURES = new HashMap<>();

    @GameTest(template = "test/empty", batch = "smart_render", timeoutTicks = 2000)
    public static void dumpMonumentPictures(GameTestHelper helper) {
        String dir = System.getenv("SMARTCRAFT_RENDER_DIR");
        if (dir == null || dir.isBlank()) { helper.succeed(); return; }
        try {
            new File(dir).mkdirs();
            int cx = SmartMonument.CENTER.getX(), cz = SmartMonument.CENTER.getZ(), cy = SmartMonument.CENTER.getY();
            int r = SmartMonument.RADIUS;
            Map<Long, Map<BlockPos, BlockState>> chunks = new HashMap<>();
            // 1. Outer wall seen from the east (looking west), around 2..14 degrees: real blocks.
            int z0 = cz + 20, z1 = cz + 200, deck = cy + (int) Math.floor(r * 0.16);
            int yTop = deck + 30, yBottom = deck - 200;
            BufferedImage wall = new BufferedImage((z1 - z0) * PX, (yTop - yBottom) * PX, BufferedImage.TYPE_INT_RGB);
            for (int z = z0; z < z1; z++) {
                for (int y = yBottom; y < yTop; y++) {
                    BlockState found = null;
                    for (int x = cx + r + 2; x > cx + r - 120 && found == null; x--) { found = get(chunks, x, y, z); }
                    paint(wall, z - z0, yTop - 1 - y, found, 0.82F, x -> x);
                }
            }
            ImageIO.write(wall, "png", new File(dir, "wall_real.png"));
            // 2. Underside seen from below: real blocks.
            int x0 = cx + r - 110, x1 = cx + r + 4;
            BufferedImage under = new BufferedImage((x1 - x0) * PX, (z1 - z0) * PX, BufferedImage.TYPE_INT_RGB);
            for (int x = x0; x < x1; x++) {
                for (int z = z0; z < z1; z++) {
                    BlockState found = null; int depth = 0;
                    for (int y = deck - 330; y < deck + 10 && found == null; y++) { found = get(chunks, x, y, z); depth = y; }
                    // Deeper (closer to the viewer below) is a little brighter, so terraces read.
                    float shade = found == null ? 0 : 0.55F + 0.25F * Math.max(0, Math.min(1, (deck - 120 - depth) / 60F));
                    paint(under, x - x0, z - z0, found, shade, v -> v);
                }
            }
            ImageIO.write(under, "png", new File(dir, "underside_real.png"));
            // 3. Distant coarse mesh of the east half, seen from the east, one pixel per block.
            var plan = SmartMonument.blueprint();
            int step = SmartMonument.LOD_STEP;
            Map<Long, BlockPos> front = new HashMap<>();
            for (var p : plan.keySet()) {
                if (p.getX() < cx) { continue; }
                long key = ((long) Math.floorDiv(p.getZ(), step) << 32) | (Math.floorDiv(p.getY(), step) & 0xFFFFFFFFL);
                var old = front.get(key);
                if (old == null || p.getX() > old.getX()) { front.put(key, p); }
            }
            int pz0 = cz - r - 60, pz1 = cz + r + 60, py0 = cy - 600, py1 = cy + 400;
            BufferedImage lod = new BufferedImage((pz1 - pz0) / 2, (py1 - py0) / 2, BufferedImage.TYPE_INT_RGB);
            for (var p : front.values()) {
                BlockState state = plan.get(p);
                for (int dz = 0; dz < step; dz += 2) {
                    for (int dy = 0; dy < step; dy += 2) {
                        int px = (p.getZ() + dz - pz0) / 2, py = (py1 - 1 - p.getY() - dy) / 2;
                        if (px < 0 || py < 0 || px >= lod.getWidth() || py >= lod.getHeight()) { continue; }
                        lod.setRGB(px, py, lodColour(state, -1, 0));
                    }
                }
            }
            ImageIO.write(lod, "png", new File(dir, "projection_east.png"));
            // 4. Distant mesh, close crop of the same wall as picture 1, 4 px per block.
            BufferedImage crop = new BufferedImage((z1 - z0) * PX, (yTop - yBottom) * PX, BufferedImage.TYPE_INT_RGB);
            for (var p : front.values()) {
                for (int dz = 0; dz < step; dz++) {
                    for (int dy = 0; dy < step; dy++) {
                        int z = p.getZ() + dz, y = p.getY() + dy;
                        if (z < z0 || z >= z1 || y < yBottom || y >= yTop) { continue; }
                        for (int i = 0; i < PX; i++) for (int j = 0; j < PX; j++) {
                            crop.setRGB((z - z0) * PX + i, (yTop - 1 - y) * PX + j, lodColour(plan.get(p), (dz * PX + i) * 64 / (step * PX), (dy * PX + j) * 64 / (step * PX)));
                        }
                    }
                }
            }
            ImageIO.write(crop, "png", new File(dir, "wall_projection.png"));
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        }
        helper.succeed();
    }

    private static BlockState get(Map<Long, Map<BlockPos, BlockState>> chunks, int x, int y, int z) {
        var chunk = new ChunkPos(new BlockPos(x, 0, z));
        return chunks.computeIfAbsent(chunk.toLong(), k -> SmartMonument.blueprint(chunk)).get(new BlockPos(x, y, z));
    }

    /** Same material as SmartMonumentRenderer's far view. */
    private static int lodColour(BlockState state, int u, int v) {
        // Mirrors SmartMonumentRenderer.farTint and its fixed haze, as seen from the ground (about 53 %).
        boolean lit = state.getLightEmission() >= 7;
        float[] tint;
        if (state.is(ModBlocks.SMART_PIPE.get())) { tint = new float[]{1F, 0.42F, 0.45F}; }
        else if (lit) { tint = new float[]{1F, 0.24F, 0.30F}; }
        else if (state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)) { tint = new float[]{0.30F, 0.27F, 0.31F}; }
        else {
            float tone = state.is(ModBlocks.SMART_STONE.get()) ? 0.68F : state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get()) ? 1F
                    : state.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get()) ? 0.96F : state.is(ModBlocks.SMART_POLISHED_STONE.get()) ? 0.86F
                    : state.is(ModBlocks.SMART_PILLAR.get()) ? 0.88F : 0.92F;
            tint = new float[]{tone, tone, tone};
        }
        float shade = lit ? 1 : 0.66F;
        int[][] t = named(lit ? "smart_ring_far_light" : "smart_ring_far_stone");
        int c = u < 0 ? average(t) : t[Math.floorMod(v, t.length)][Math.floorMod(u, t.length)];
        float haze = 0.53F;
        float[] veil = {0.32F * 1.4F * shade, 0.11F * 1.4F * shade, 0.21F * 1.4F * shade};
        int r = (int) Math.min(255, ((c >> 16) & 255) * shade * tint[0] * (1 - haze) + 255 * veil[0] * haze);
        int g = (int) Math.min(255, ((c >> 8) & 255) * shade * tint[1] * (1 - haze) + 255 * veil[1] * haze);
        int b = (int) Math.min(255, (c & 255) * shade * tint[2] * (1 - haze) + 255 * veil[2] * haze);
        return r << 16 | g << 8 | b;
    }

    private static final Map<String, int[][]> NAMED = new HashMap<>();
    private static int[][] named(String name) {
        return NAMED.computeIfAbsent(name, n -> {
            try (var in = MonumentRenderDump.class.getResourceAsStream("/assets/smartcraft/textures/block/" + n + ".png")) {
                BufferedImage image = ImageIO.read(in);
                int size = image.getWidth();
                int[][] grid = new int[size][size];
                for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) { grid[y][x] = image.getRGB(x, y) & 0xFFFFFF; }
                return grid;
            } catch (Exception failure) { throw new RuntimeException(failure); }
        });
    }

    private static void paint(BufferedImage image, int bx, int by, BlockState state, float shade, java.util.function.IntUnaryOperator unused) {
        for (int i = 0; i < PX; i++) {
            for (int j = 0; j < PX; j++) {
                int colour;
                if (state == null) { colour = 0x2a0f1e; }
                else if (state.getBlock() == ModBlocks.SMART_PIPE.get()) {
                    // Neon: red rim, white core.
                    boolean rim = i == 0 || j == 0 || i == PX - 1 || j == PX - 1;
                    colour = rim ? 0xff3a46 : 0xffe0dc;
                } else {
                    int[][] t = texture(state.getBlock());
                    colour = scale(t[j * 32 / PX + 32 / PX / 2][i * 32 / PX + 32 / PX / 2], state.getLightEmission() >= 7 ? 1 : shade);
                }
                image.setRGB(bx * PX + i, by * PX + j, colour);
            }
        }
    }

    private static int average(int[][] t) {
        long r = 0, g = 0, b = 0;
        for (int[] row : t) for (int c : row) { r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; }
        long n = (long) t.length * t[0].length;
        return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    private static int scale(int c, float s) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * s)), g = Math.min(255, (int) (((c >> 8) & 255) * s)), b = Math.min(255, (int) ((c & 255) * s));
        return r << 16 | g << 8 | b;
    }

    /** 32x32 RGB grid of a block's texture, from the mod resources; grey when it is not a mod texture. */
    private static int[][] texture(Block block) {
        return TEXTURES.computeIfAbsent(block, b -> {
            int[][] grid = new int[32][32];
            for (int[] row : grid) { java.util.Arrays.fill(row, 0x505050); }
            var key = ForgeRegistries.BLOCKS.getKey(b);
            if (key == null) { return grid; }
            for (String name : new String[]{key.getPath(), key.getPath() + "_side"}) {
                try (var in = MonumentRenderDump.class.getResourceAsStream("/assets/" + key.getNamespace() + "/textures/block/" + name + ".png")) {
                    if (in == null) { continue; }
                    BufferedImage image = ImageIO.read(in);
                    int w = image.getWidth(), h = Math.min(image.getHeight(), w);
                    for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                        grid[y][x] = image.getRGB(x * w / 32, y * h / 32) & 0xFFFFFF;
                    }
                    return grid;
                } catch (Exception ignored) { }
            }
            return grid;
        });
    }
}
