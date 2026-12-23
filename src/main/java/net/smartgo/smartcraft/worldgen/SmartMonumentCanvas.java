package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.RotateBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.CENTER;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Paints the rooms of the ring with boxes instead of column by column. Coordinates are relative to the ring's centre.
 * It only ever writes inside its own area (one chunk, or the coarse grid of the distant mesh), so every piece can be
 * described whole and each chunk still gets just its own share.
 */
final class SmartMonumentCanvas {
    /** What goes in a cell; null leaves it as it is, air empties it. */
    @FunctionalInterface interface Paint { BlockState at(int x, int y, int z); }

    static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private final Map<BlockPos, BlockState> blocks;
    final int minX, maxX, minZ, maxZ, step;

    SmartMonumentCanvas(Map<BlockPos, BlockState> blocks, int minX, int maxX, int minZ, int maxZ, int step) {
        this.blocks = blocks; this.minX = minX; this.maxX = maxX; this.minZ = minZ; this.maxZ = maxZ; this.step = step;
    }
    /** Up to version 21 the western sectors' stairs lacked their first step (SmartMonumentFrame.climb): one could go down them, but not up. */
    boolean stepless;
    /** From version 24 on the hangar has its mission (SmartMonumentLaunch): its walker can go, and the load of its northern crane moves. */
    boolean launch;
    boolean preview() { return step > 1; }
    /** Whether any of this area is within the given bounds. */
    boolean touches(int x0, int x1, int z0, int z1) { return maxX >= x0 && minX <= x1 && maxZ >= z0 && minZ <= z1; }

    private Boolean[] inside;
    /** From now on (or no longer) writes nothing in the band's own walls, nor outside it. */
    void clip(boolean on) { inside = on ? new Boolean[(maxX - minX + 1) * (maxZ - minZ + 1)] : null; }
    private boolean clipped(int x, int z) {
        if (inside == null) { return false; }
        int i = (x - minX) * (maxZ - minZ + 1) + z - minZ;
        if (inside[i] == null) { inside[i] = interior(x, z); }
        return !inside[i];
    }
    void set(int x, int y, int z, BlockState state) {
        if (state == null || x < minX || x > maxX || z < minZ || z > maxZ || clipped(x, z)) { return; }
        if (step > 1 && (Math.floorMod(x, step) != 0 || Math.floorMod(z, step) != 0)) { return; }
        if (powered != null) { powered.remove(new BlockPos(x + CENTER.getX(), y + CENTER.getY(), z + CENTER.getZ())); }
        if (state.isAir()) { clear(blocks, x + CENTER.getX(), y, z + CENTER.getZ()); }
        else { putState(blocks, x + CENTER.getX(), y, z + CENTER.getZ(), state); }
    }
    void set(int x, int y, int z, Block block) { set(x, y, z, block.defaultBlockState()); }
    private Map<BlockPos, SmartMonumentSectorTwo.Powered> powered;
    /** From now on, also notes down the cells painted with {@link #power}. */
    void record(Map<BlockPos, SmartMonumentSectorTwo.Powered> cells) { powered = cells; }
    boolean has(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }
    /** A cell that the plant's circuit {@code circuit} switches from {@code off}, as it is built, to {@code on}. */
    void power(int x, int y, int z, int circuit, BlockState on, BlockState off) {
        if (!has(x, z) || clipped(x, z)) { return; }
        set(x, y, z, off);
        if (powered != null) { BlockPos pos = new BlockPos(x + CENTER.getX(), y + CENTER.getY(), z + CENTER.getZ()); powered.put(pos, new SmartMonumentSectorTwo.Powered(pos, circuit, off, on)); }
    }
    BlockState get(int x, int y, int z) { return blocks.get(new BlockPos(x + CENTER.getX(), y + CENTER.getY(), z + CENTER.getZ())); }

    /** Corners in any order, both included. */
    void paint(int xa, int xb, int ya, int yb, int za, int zb, Paint paint) {
        int x0 = Math.max(Math.min(xa, xb), minX), x1 = Math.min(Math.max(xa, xb), maxX);
        int z0 = Math.max(Math.min(za, zb), minZ), z1 = Math.min(Math.max(za, zb), maxZ);
        int y0 = Math.min(ya, yb), y1 = Math.max(ya, yb);
        for (int x = x0 + Math.floorMod(-x0, step); x <= x1; x += step) {
            for (int z = z0 + Math.floorMod(-z0, step); z <= z1; z += step) {
                for (int y = y0; y <= y1; y++) { set(x, y, z, paint.at(x, y, z)); }
            }
        }
    }
    void box(int xa, int xb, int ya, int yb, int za, int zb, BlockState state) { paint(xa, xb, ya, yb, za, zb, (x, y, z) -> state); }
    void box(int xa, int xb, int ya, int yb, int za, int zb, Block block) { box(xa, xb, ya, yb, za, zb, block.defaultBlockState()); }
    void air(int xa, int xb, int ya, int yb, int za, int zb) { box(xa, xb, ya, yb, za, zb, AIR); }

    /**
     * A flight of stairs climbing towards {@code up}: its first (lowest) step at (x, y, z), {@code width} columns
     * further to the side {@code across}. {@code under} blocks of masonry hold each step.
     */
    void flight(int x, int y, int z, Direction up, Direction across, int width, int steps, int under) {
        for (int i = 0; i < steps; i++) {
            int sx = x + up.getStepX() * i, sz = z + up.getStepZ() * i, ex = sx + across.getStepX() * (width - 1), ez = sz + across.getStepZ() * (width - 1);
            box(sx, ex, y + i, y + i, sz, ez, stairs(up));
            if (under > 0) { box(sx, ex, y + i - under, y + i - 1, sz, ez, polished()); }
        }
    }

    // ---------------------------------------------------------------- states

    static BlockState stairs(Direction up) { return ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, up); }
    static BlockState seat(Direction back) { return ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, back); }
    static BlockState slab() { return ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState(); }
    static BlockState topSlab() { return slab().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP); }
    static BlockState table() { return ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP); }
    static BlockState banner(boolean red, Direction facing) {
        return (red ? Blocks.RED_WALL_BANNER : Blocks.BLACK_WALL_BANNER).defaultBlockState().setValue(WallBannerBlock.FACING, facing);
    }
    static BlockState horizontal(Block block, Direction facing) { return block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing); }
    static BlockState head(Block block, Direction facing) { return block.defaultBlockState().setValue(RotateBlock.FACING, facing); }
    static BlockState barrel(Direction facing) { return Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, facing); }
    static BlockState chest(Direction facing) { return horizontal(Blocks.CHEST, facing); }
    static BlockState wall(int x, int y, int z, boolean faceX) { return cube(x, z, y, faceX, 1, false, false).defaultBlockState(); }
    static BlockState glass() { return Blocks.RED_STAINED_GLASS.defaultBlockState(); }
    static BlockState water() { return ModBlocks.SMART_WATER.get().defaultBlockState(); }
    static BlockState metal() { return ModBlocks.SMART_RUINED_METAL.get().defaultBlockState(); }
    static BlockState leaves() { return ModBlocks.SMART_CRIMSON_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }

    void bed(int x, int y, int z, Direction towardsHead) {
        BlockState bed = horizontal(Blocks.RED_BED, towardsHead);
        set(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
        set(x + towardsHead.getStepX(), y, z + towardsHead.getStepZ(), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    // ---------------------------------------------------------------- furniture shared by the hangar and the towers

    /** The faces that watch over the halls: characters of the Offline, on pedestals. */
    static Block hero(int index) {
        Block[] heroes = {ModBlocks.SMARTGO.get(), ModBlocks.SMART.get(), ModBlocks.DARKGO.get(), ModBlocks.GLINK_SMART.get(), ModBlocks.MR_SMART.get(),
                ModBlocks.SMARTY.get(), ModBlocks.SMARTROX.get(), ModBlocks.SMARTTLER.get(), ModBlocks.SMARTGHOST.get(), ModBlocks.SMARTLINKED.get(),
                ModBlocks.SMARTDEL_CALAMAR.get(), ModBlocks.SMARTSMILE.get(), ModBlocks.SMART_18WN.get(), ModBlocks.SMART_2807.get(),
                ModBlocks.SMART_CASTILLO.get(), ModBlocks.SMART_CD.get(), ModBlocks.SMART_CPSITO.get(), ModBlocks.SMART_DEL_OXXO.get(),
                ModBlocks.SMART_ELPEPE.get(), ModBlocks.SMART_FALOPA.get(), ModBlocks.SMART_FIXION.get(), ModBlocks.SMART_FLOYD.get(),
                ModBlocks.SMART_KEK.get(), ModBlocks.SMART_MASTER_7PRO.get(), ModBlocks.SMART_MIZUNO.get(), ModBlocks.SMART_MOMARDOPAPU.get(),
                ModBlocks.SMART_NAVIDAD.get(), ModBlocks.SMART_NONSITO.get(), ModBlocks.SMART_SANS.get(), ModBlocks.SMART_SUPER_IDOL.get(),
                ModBlocks.SMART_ZAD.get(), ModBlocks.SMART_ZAMN.get()};
        return heroes[Math.floorMod(index, heroes.length)];
    }
    /** A bust: a 3x3 foot, a pillar with a light in it and the face of a character on top; y is the first free layer. */
    void bust(int x, int y, int z, Direction facing, int hero) {
        box(x - 1, x + 1, y, y, z - 1, z + 1, slab());
        set(x, y, z, polished()); set(x, y + 1, z, glow()); set(x, y + 2, z, pillarBlock()); set(x, y + 3, z, head(hero(hero), facing));
    }

    /**
     * A colossal guardian, 30 blocks high and 15 wide, looking towards {@code front}: feet, legs, a torso with a burning
     * core, broad shoulders, arms and a visored head. {@code complete} false leaves it without head and right arm.
     */
    void guardian(int cx, int y, int cz, Direction front, boolean complete) {
        Direction side = front.getClockWise();
        for (int f = -2; f <= 3; f++) {
            for (int s = -7; s <= 7; s++) {
                int x = cx + front.getStepX() * f + side.getStepX() * s, z = cz + front.getStepZ() * f + side.getStepZ() * s;
                if (x < minX || x > maxX || z < minZ || z > maxZ) { continue; }
                for (int k = 0; k < 30; k++) { set(x, y + k, z, guardianCell(f, s, k, complete)); }
                if (f == 3 && Math.abs(s) >= 4 && Math.abs(s) <= 5) { set(x, y - 1, z, glow()); }   // lit from below
            }
        }
    }
    static BlockState guardianCell(int f, int s, int k, boolean complete) {
        int a = Math.abs(s);
        BlockState metal = metal(), trim = polished().defaultBlockState(), dark = joint().defaultBlockState(), light = glow().defaultBlockState();
        if (k <= 1) { return a >= 1 && a <= 3 && f >= -1 ? trim : null; }
        if (k <= 10) { return a >= 1 && a <= 3 && Math.abs(f) <= 1 ? k == 6 ? trim : a == 2 && f == 1 && k > 6 ? dark : metal : armCell(f, s, k, complete); }
        if (k <= 12) { return a <= 3 && Math.abs(f) <= 1 ? k == 12 && f == 1 && a <= 1 ? light : dark : armCell(f, s, k, complete); }
        if (k <= 22) {
            if (a <= 4 && Math.abs(f) <= 2) {
                if (f == 2 && a <= 1 && k >= 17 && k <= 19) { return light; }
                if (f == 2 && (a <= 2 && k >= 16 && k <= 20)) { return dark; }
                if (Math.abs(f) == 2 && a == 4) { return null; }
                return k == 13 || k == 22 || a == 4 ? trim : metal;
            }
            return armCell(f, s, k, complete);
        }
        if (!complete) { return null; }
        if (k == 23) { return a <= 1 && Math.abs(f) <= 1 ? dark : null; }
        if (a > 2 || f < -2 || f > 2) { return null; }
        if (k == 29) { return a <= 1 && f <= 1 ? pipe().defaultBlockState() : null; }
        if (f == 2 && k == 26) { return a == 0 ? dark : light; }
        return k == 24 || k == 28 ? trim : f == 2 && k == 27 ? dark : metal;
    }
    private static BlockState armCell(int f, int s, int k, boolean complete) {
        int a = Math.abs(s);
        if (a < 5 || !complete && s > 0) { return null; }
        if (k >= 19) { return Math.abs(f) <= 2 && (k < 22 || a < 7) ? (k == 19 ? pipe() : k == 21 ? Blocks.RED_CONCRETE : polished()).defaultBlockState() : null; }
        if (a > 6 || Math.abs(f) > 1 || k < 6) { return null; }
        return (k <= 8 ? polished() : k == 13 ? joint() : ModBlocks.SMART_RUINED_METAL.get()).defaultBlockState();
    }

    /** A giant sword standing on its point: {@code high} blocks, its flat side facing along x when {@code faceX}. */
    void sword(int x, int y, int z, boolean faceX, int high) {
        int guard = high - 5, dx = faceX ? 0 : 1, dz = faceX ? 1 : 0;
        for (int k = 0; k < high; k++) {
            if (k < guard) {
                set(x, y + k, z, pipe());
                if (k > 1) { set(x + dx, y + k, z + dz, polished()); set(x - dx, y + k, z - dz, polished()); }
            } else if (k == guard) {
                for (int i = -3; i <= 3; i++) { set(x + dx * i, y + k, z + dz * i, Math.abs(i) == 3 ? glow() : ModBlocks.SMART_RUINED_METAL.get()); }
            } else { set(x, y + k, z, k == high - 1 ? glow() : pillarBlock()); }
        }
    }

    /** A Woodafa tree in a raised stone planter with glowing moss. */
    void tree(int x, int y, int z, int high) {
        planter(x - 3, x + 3, y, z - 3, z + 3);
        paint(x - 4, x + 4, y + high - 3, y + high + 3, z - 4, z + 4, (px, py, pz) -> {
            double r = Math.pow(px - x, 2) + Math.pow((py - y - high) * 1.3, 2) + Math.pow(pz - z, 2);
            return r < 17 && !(r > 11 && hash(px, py, pz) % 4 == 0) ? leaves() : null;
        });
        box(x, x, y + 1, y + high, z, z, ModBlocks.SMART_CRIMSON_LOG.get());
    }
    /** A stone planter one block high, bordered, full of glowing moss and sprouts. */
    void planter(int x0, int x1, int y, int z0, int z1) {
        paint(x0, x1, y, y + 1, z0, z1, (x, py, z) -> {
            boolean rim = x == x0 || x == x1 || z == z0 || z == z1;
            if (py == y) { return (rim ? polished() : ModBlocks.SMART_CRUST.get()).defaultBlockState(); }
            int h = hash(x, z, 301) % 5;
            return rim ? null : h == 0 ? ModBlocks.SMART_CRIMSON_MOSS.get().defaultBlockState() : h <= 2 ? ModBlocks.SMART_CRIMSON_SPROUTS.get().defaultBlockState() : null;
        });
    }
    /** Crates, barrels and metal boxes piled over a rectangle, highest in the middle; a few barrels hold supplies. */
    void crates(int x0, int x1, int y, int z0, int z1, int high, int salt) {
        paint(x0, x1, y, y + high - 1, z0, z1, (x, py, z) -> {
            int column = 1 + hash(Math.floorDiv(x, 2), Math.floorDiv(z, 2), salt) % high, k = py - y;
            if (k >= column || hash(Math.floorDiv(x, 2), Math.floorDiv(z, 2), salt + 1) % 5 == 0) { return null; }
            int h = hash(Math.floorDiv(x, 2), k * 31 + Math.floorDiv(z, 2), salt + 2) % 6;
            return h <= 1 ? metal() : h <= 3 ? ModBlocks.SMART_CRIMSON_PLANKS.get().defaultBlockState() : h == 4 ? bricks().defaultBlockState()
                    : ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get().defaultBlockState();
        });
    }
    /** A round-cornered glass tank of Smart water: {@code half} blocks to each side of a centre block, {@code high} high. */
    void tank(int cx, int y, int cz, int half, int high, int fill) {
        paint(cx - half, cx + half, y, y + high, cz - half, cz + half, (x, py, z) -> {
            int a = Math.max(Math.abs(x - cx), Math.abs(z - cz)), b = Math.min(Math.abs(x - cx), Math.abs(z - cz)), k = py - y;
            boolean corner = a == half && b == half;
            if (corner) { return pillarBlock().defaultBlockState(); }
            if (k == 0 || k == high) { return (a == half ? polished() : k == 0 ? glow() : joint()).defaultBlockState(); }
            if (a == half) { return k == high / 2 ? metal() : Blocks.TINTED_GLASS.defaultBlockState(); }
            return k <= fill ? water() : AIR;
        });
    }
    /** A control desk {@code width} blocks long whose screens look towards {@code viewer}, the operator's side. */
    void console(int x, int y, int z, Direction viewer, int width) {
        Direction along = viewer.getClockWise();
        for (int i = 0; i < width; i++) {
            int px = x + along.getStepX() * i, pz = z + along.getStepZ() * i;
            set(px, y, pz, polished());
            set(px, y + 1, pz, i % 3 == 1 ? glow().defaultBlockState() : stairs(viewer.getOpposite()));
            if (i % 3 == 1) { set(px + viewer.getStepX() * 2, y, pz + viewer.getStepZ() * 2, seat(viewer)); }
        }
    }
    /** A lamp hanging from the ceiling block at {@code top}: a chain, then a glowing cage. */
    void lamp(int x, int top, int z, int chain) {
        for (int i = 1; i <= chain; i++) { set(x, top - i, z, Blocks.CHAIN); }
        int y = top - chain - 1;
        paint(x - 1, x + 1, y - 2, y, z - 1, z + 1, (px, py, pz) -> {
            int away = Math.abs(px - x) + Math.abs(pz - z);
            if (py == y - 1) { return away == 2 ? pillarBlock().defaultBlockState() : glow().defaultBlockState(); }
            return away == 0 ? polished().defaultBlockState() : away == 1 ? (py == y ? slab() : topSlab()) : null;
        });
    }
}
