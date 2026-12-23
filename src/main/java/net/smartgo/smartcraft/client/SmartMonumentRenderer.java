package net.smartgo.smartcraft.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import org.joml.Matrix4f;

/**
 * Draws the sky ring as true 3D geometry from any altitude. A coarse mesh, baked off-thread and
 * split into tiles, fills everything beyond the real chunks; chunk by chunk it hands off to the real
 * blocks only once they are loaded, generated, compiled and clearly visible through the fog.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartMonumentRenderer {
    private static final ResourceLocation CORE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/smart_moon.png");
    private static final ResourceLocation RING_IMAGE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/ring_structure.png");
    /** Plain white: the haze pass paints the ring's own geometry with the fog colour. */
    private static final ResourceLocation HAZE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/haze.png");
    /** Aerial perspective: the veil grows from HAZE_START blocks away and is complete at HAZE_START + HAZE_RANGE. */
    private static final float HAZE_START = 100, HAZE_RANGE = 800;
    /**
     * Aerial perspective blends the ring into the sky behind it: distant things grow lighter and take the
     * sky's colour. These are the sky colours around the ring, measured in each biome (the fog colour is no
     * use here: in the fractured lands it is a dark violet, which turned the ring into a black stain).
     */
    private static final float[] FOREST_SKY = {0.36F, 0.06F, 0.15F}, FRACTURED_SKY = {0.55F, 0.18F, 0.34F};
    /** Veil strength: light in the forest, stronger in the fractured mist; the structure always shows through. */
    private static final float FOREST_VEIL = 0.35F, FRACTURED_VEIL = 0.55F;
    /** The planet (core) takes only this share of the veil, so it never vanishes into the mist. */
    private static final float CORE_VEIL = 0.3F;
    /**
     * Above the cloud sea (on the ring) the haze no longer depends on how far the whole ring is, but on how far
     * each part of it is, like terrain fog: it starts at HIGH_FOG_NEAR blocks and is complete at HIGH_FOG_FAR,
     * the same distances the terrain fog uses up there (SmartMonumentClouds), so real blocks and the projection
     * fade alike. It stops at HIGH_VEIL (lighter in the forest), so the structure always shows through.
     */
    public static final float HIGH_FOG_NEAR = 8, HIGH_FOG_FAR = 280;
    private static final float FOREST_HIGH_VEIL = 0.8F, FRACTURED_HIGH_VEIL = 0.9F;
    /** Colour of the distant haze, which is also the terrain fog's colour above the clouds. */
    public static float[] hazeColour(float fractured) {
        return new float[]{Mth.lerp(fractured, FOREST_SKY[0], FRACTURED_SKY[0]), Mth.lerp(fractured, FOREST_SKY[1], FRACTURED_SKY[1]),
                Mth.lerp(fractured, FOREST_SKY[2], FRACTURED_SKY[2])};
    }
    /**
     * Where the terrain fog must end above the clouds: terrain fog is linear up to fully opaque, so ending it
     * this far makes it reach exactly the veil's cap at HIGH_FOG_FAR, as the projection does.
     */
    public static float highFogEnd(float fractured) {
        return HIGH_FOG_NEAR + (HIGH_FOG_FAR - HIGH_FOG_NEAR) / Mth.lerp(fractured, FOREST_HIGH_VEIL, FRACTURED_HIGH_VEIL);
    }
    /** Haze above the clouds at a given distance, between 0 and the biome's cap. */
    private static float highVeil(double distance, float fractured) {
        return Mth.clamp((float) ((distance - HIGH_FOG_NEAR) / (HIGH_FOG_FAR - HIGH_FOG_NEAR)), 0, 1)
                * Mth.lerp(fractured, FOREST_HIGH_VEIL, FRACTURED_HIGH_VEIL);
    }
    /** Crimson mist cloud over the projection in the fractured lands, feathered into the background. */
    private static final ResourceLocation MIST_CLOUD = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/ring_niebla.png");
    /**
     * Strength of that cloud. It is drawn additively: its dark body adds nothing and only its glowing red
     * streaks light up over the ring, so it never darkens the structure or fills the hole with a dark disc.
     */
    private static final float MIST_CLOUD_OPACITY = 0.55F;
    /**
     * Decoration distance: farther than this from the ring's centre, the projection keeps the apparent
     * size it has from here (a fixed backdrop in the sky, never shrinking). Closer, it follows true
     * perspective and grows as you approach. Must exceed RADIUS + MARGIN plus the largest render
     * distance (512), so real blocks never appear while the projection is enlarged.
     */
    static final double DECOR_DISTANCE = 1500;
    private static final java.util.function.Supplier<net.minecraft.client.renderer.texture.TextureAtlasSprite> FAR_STONE = () -> farSprite("smart_ring_far_stone"),
            FAR_LIGHT = () -> farSprite("smart_ring_far_light");

    private static net.minecraft.client.renderer.texture.TextureAtlasSprite farSprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/" + name));
    }

    /**
     * Colour of one far-view cell. Masonry keeps a slight tone per material, so the giant blocks still
     * read; lattice joints are a darker shade (a 4-block cell cannot draw a 1-block line, so a softer
     * shade stands for it); window openings are the dark hall interior; lights are tinted neon.
     */
    static float[] farTint(BlockState state) {
        if (state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_PIPE.get())) { return new float[]{1F, 0.42F, 0.45F}; }
        if (state.getLightEmission() >= 7) { return new float[]{1F, 0.24F, 0.30F}; }
        if (state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)) { return new float[]{0.30F, 0.27F, 0.31F}; }
        float tone = state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get()) ? 0.68F
                : state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_BROKEN_PAVEMENT.get()) ? 1F
                : state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_ANCIENT_PAVEMENT.get()) ? 0.96F
                : state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_POLISHED_STONE.get()) ? 0.86F
                : state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_PILLAR.get()) ? 0.88F : 0.92F;
        return new float[]{tone, tone, tone};
    }
    /** Tiles are TILE x TILE_HEIGHT x TILE: the band is far taller than vanilla draws vertically, so tiles split by height too. */
    private static final int TILE = 64, TILE_HEIGHT = 64, SAMPLES = 8;
    /** Time each frame may spend sending baked tiles to the graphics card. */
    private static final long UPLOAD_BUDGET_NANOS = 3_000_000L;
    /** Each tile looks at the real blocks once every so many ticks, a few tiles in each. */
    private static final int CHECK_EVERY = 4;
    /** Ticks after which a loaded chunk counts as built even if none of its samples has a block: the coarse plan is not exact. */
    private static final int SETTLED = 80;
    private static final List<Tile> tiles = new ArrayList<>();
    private static final ArrayDeque<Baked> uploads = new ArrayDeque<>();
    private static CompletableFuture<List<Baked>> bake;
    private static int clock;
    private static ClientLevel observed;
    private static float nearCore, previousNearCore;
    private static float meshFade, previousMeshFade;
    private static boolean baked;
    /** Distance at which real terrain is still essentially unfogged; refreshed every frame. */
    private static double clearDistance = 48;

    /** A tile as the worker leaves it: its visible faces, sorted by column. */
    private static final class Baked {
        long[] cells = new long[256];
        byte[] sides = new byte[256];
        int[] colours = new int[256];
        boolean[] glows = new boolean[256];
        int faces, glowing;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        final List<Column> columns = new ArrayList<>();
        void add(long cell, int side, int colour, boolean glow) {
            if (faces == cells.length) {
                cells = java.util.Arrays.copyOf(cells, faces * 2); sides = java.util.Arrays.copyOf(sides, faces * 2);
                colours = java.util.Arrays.copyOf(colours, faces * 2); glows = java.util.Arrays.copyOf(glows, faces * 2);
            }
            cells[faces] = cell; sides[faces] = (byte) side; colours[faces] = colour; glows[faces++] = glow;
            if (glow) { glowing++; }
        }
    }

    /** The part of a tile in one chunk: the unit that is handed off to the real blocks. */
    private static final class Column {
        final int chunkX, chunkZ;
        /** Its range of faces in the tile's buffer, and in that of the glowing ones. */
        int first, faces, glowFirst, glowing;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        BlockPos[] samples;
        float near, previousNear;
        /** Whether the real blocks may take over; ticks the chunk has been loaded; ticks it has only been waiting for compilation. */
        boolean ready;
        int loaded, waiting;
        Column(int chunkX, int chunkZ) { this.chunkX = chunkX; this.chunkZ = chunkZ; }
        float hidden(float partialTick) { return Mth.lerp(partialTick, previousNear, near); }
    }

    private static final class Tile {
        final VertexBuffer buffer;
        /** Only the glowing faces, drawn again after the veil so the lights pierce the mist; null when the tile has none. */
        final VertexBuffer glow;
        final int faces, glowing;
        final Column[] columns;
        /** Extent of everything in the tile, in world coordinates, and its centre, for its distance haze. */
        final int minX, minY, minZ, maxX, maxY, maxZ;
        final double cx, cy, cz;
        /** Whether nothing of it is handed off, not even in part; whether it is on the screen in this frame. */
        boolean whole = true, inView;
        Tile(VertexBuffer buffer, VertexBuffer glow, Baked from) {
            this.buffer = buffer; this.glow = glow; faces = from.faces; glowing = from.glowing; columns = from.columns.toArray(Column[]::new);
            minX = from.minX; minY = from.minY; minZ = from.minZ; maxX = from.maxX; maxY = from.maxY + 1; maxZ = from.maxZ;
            cx = (minX + maxX) * 0.5; cy = (minY + maxY) * 0.5; cz = (minZ + maxZ) * 0.5;
        }
        void look(org.joml.FrustumIntersection frustum) {
            float x = SmartMonument.CENTER.getX() + 0.5F, y = SmartMonument.CENTER.getY() + 0.5F, z = SmartMonument.CENTER.getZ() + 0.5F;
            inView = frustum.testAab(minX - x, minY - y, minZ - z, maxX - x, maxY - y, maxZ - z);
        }
    }

    public static void clearMeshes() {
        for (Tile tile : tiles) { if (tile.buffer != null) { tile.buffer.close(); } if (tile.glow != null) { tile.glow.close(); } }
        tiles.clear(); uploads.clear();
        if (bake != null) { bake.cancel(false); bake = null; }
        baked = false; meshFade = previousMeshFade = 0;
    }

    private static boolean meshReady() { return baked; }

    /** Starts the expensive plan and face computation on a worker thread; the render thread only uploads. */
    private static void startBake() {
        if (bake == null && !baked && uploads.isEmpty()) { bake = CompletableFuture.supplyAsync(SmartMonumentRenderer::bake); }
    }

    private static List<Baked> bake() {
        Map<BlockPos, BlockState> plan = SmartMonument.blueprint();
        Map<Long, Map<Long, List<Map.Entry<BlockPos, BlockState>>>> grouped = new HashMap<>();
        for (var entry : plan.entrySet()) {
            BlockPos p = entry.getKey();
            long key = ((long) (Math.floorDiv(p.getX(), TILE) & 0x1FFFFF) << 42) | ((long) (Math.floorDiv(p.getY(), TILE_HEIGHT) & 0x1FFFFF) << 21)
                    | (Math.floorDiv(p.getZ(), TILE) & 0x1FFFFF);
            grouped.computeIfAbsent(key, ignored -> new HashMap<>())
                    .computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4), ignored -> new ArrayList<>()).add(entry);
        }
        int step = SmartMonument.LOD_STEP;
        Direction[] sides = Direction.values();
        var beside = new BlockPos.MutableBlockPos();
        List<Baked> result = new ArrayList<>(grouped.size());
        for (var chunks : grouped.values()) {
            Baked tile = new Baked();
            for (var chunk : chunks.entrySet()) {
                Column column = new Column(net.minecraft.world.level.ChunkPos.getX(chunk.getKey()), net.minecraft.world.level.ChunkPos.getZ(chunk.getKey()));
                column.first = tile.faces; column.glowFirst = tile.glowing;
                List<BlockPos> samples = new ArrayList<>();
                for (var entry : chunk.getValue()) {
                    BlockPos p = entry.getKey();
                    BlockState state = entry.getValue();
                    column.minY = Math.min(column.minY, p.getY()); column.maxY = Math.max(column.maxY, p.getY() + step - 1);
                    tile.minX = Math.min(tile.minX, p.getX()); tile.maxX = Math.max(tile.maxX, p.getX() + step);
                    tile.minZ = Math.min(tile.minZ, p.getZ()); tile.maxZ = Math.max(tile.maxZ, p.getZ() + step);
                    // A few real-block samples per chunk (the coarse plan is not exact: some have only air behind,
                    // as where the ring is torn or a sector opens something); the core marker is handled separately.
                    // Hall filler only exists in the coarse plan: real blocks there are air, never use it as a sample.
                    if (samples.size() < SAMPLES && !p.equals(SmartMonument.CORE_MARKER) && !state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)) { samples.add(p); }
                    // One dedicated far-view material for the whole ring, the same in every biome: a soft, low-detail
                    // stone (or a plain light for anything glowing), tinted per cell. It never depends on block textures.
                    boolean glow = state.getLightEmission() >= 7;
                    float[] tint = farTint(state);
                    for (Direction face : sides) {
                        if (plan.containsKey(beside.setWithOffset(p, face.getStepX() * step, face.getStepY() * step, face.getStepZ() * step))) { continue; }
                        float shade = glow ? 1 : face == Direction.UP ? 0.9F : face == Direction.DOWN ? 0.55F : face.getAxis() == Direction.Axis.X ? 0.60F : 0.72F;
                        tile.add(p.asLong(), face.ordinal(), (int) (shade * tint[0] * 255) << 16 | (int) (shade * tint[1] * 255) << 8 | (int) (shade * tint[2] * 255), glow);
                    }
                }
                column.faces = tile.faces - column.first; column.glowing = tile.glowing - column.glowFirst;
                column.samples = samples.toArray(BlockPos[]::new);
                tile.minY = Math.min(tile.minY, column.minY); tile.maxY = Math.max(tile.maxY, column.maxY);
                tile.columns.add(column);
            }
            result.add(tile);
        }
        // The million-cell coarse plan is not needed any more.
        SmartMonument.releaseBlueprint();
        return result;
    }

    private static void continueBake() {
        if (bake != null && bake.isDone()) {
            try { uploads.addAll(bake.join()); }
            catch (RuntimeException failure) { com.mojang.logging.LogUtils.getLogger().error("Could not bake the Smart monument mesh", failure); baked = true; }
            bake = null;
        }
        if (uploads.isEmpty()) { return; }
        var builder = Tesselator.getInstance().getBuilder();
        var stone = FAR_STONE.get();
        var light = FAR_LIGHT.get();
        long begin = System.nanoTime();
        do {
            Baked tile = uploads.poll();
            VertexBuffer mesh = tile.faces == 0 ? null : upload(builder, tile, false, stone, light);
            tiles.add(new Tile(mesh, tile.glowing == 0 ? null : upload(builder, tile, true, stone, light), tile));
        } while (!uploads.isEmpty() && System.nanoTime() - begin < UPLOAD_BUDGET_NANOS);
        if (uploads.isEmpty()) { baked = true; }
    }

    private static VertexBuffer upload(BufferBuilder builder, Baked tile, boolean glowing, net.minecraft.client.renderer.texture.TextureAtlasSprite stone,
            net.minecraft.client.renderer.texture.TextureAtlasSprite light) {
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int step = SmartMonument.LOD_STEP;
        for (int i = 0; i < tile.faces; i++) {
            if (glowing && !tile.glows[i]) { continue; }
            var sprite = tile.glows[i] ? light : stone;
            float x = BlockPos.getX(tile.cells[i]) - SmartMonument.CENTER.getX() - 0.5F;
            float y = BlockPos.getY(tile.cells[i]) - SmartMonument.CENTER.getY() - 0.5F;
            float z = BlockPos.getZ(tile.cells[i]) - SmartMonument.CENTER.getZ() - 0.5F;
            int colour = tile.colours[i], red = colour >> 16 & 255, green = colour >> 8 & 255, blue = colour & 255;
            float[][] corners = CORNERS[tile.sides[i]];
            for (int k = 0; k < 4; k++) {
                builder.vertex(x + corners[k][0] * step, y + corners[k][1] * step, z + corners[k][2] * step)
                        .uv(k < 2 ? sprite.getU0() : sprite.getU1(), k == 0 || k == 3 ? sprite.getV1() : sprite.getV0()).color(red, green, blue, 255).endVertex();
            }
        }
        var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind(); buffer.upload(builder.end()); VertexBuffer.unbind();
        return buffer;
    }
    /** The corners of each side of a cube of one block. */
    private static final float[][][] CORNERS = new float[6][][];
    static { for (Direction face : Direction.values()) { CORNERS[face.ordinal()] = corners(face, 0, 0, 0, 1); } }

    private static double depthFar() { return Minecraft.getInstance().gameRenderer.getDepthFar(); }

    /** Real blocks may replace a column only where they are drawn, and look like the projection does. */
    private static boolean ready(ClientLevel level, Column column, Vec3 camera, double clear) {
        var minecraft = Minecraft.getInstance();
        column.loaded = level.getChunkSource().hasChunk(column.chunkX, column.chunkZ) ? Math.min(column.loaded + CHECK_EVERY, 1000) : 0;
        // Vanilla only draws sections up to the render distance, counted in sections on each axis, VERTICALLY too
        // (LevelRenderer.getRelativeFrom); Embeddium, those whose nearest side is within it. Out of that real blocks are
        // simply not drawn; inside it they are, right up to the edge, so the projection must leave there too.
        int reach = minecraft.options.getEffectiveRenderDistance();
        double nearX = Math.max(Math.max((column.chunkX << 4) - camera.x, camera.x - ((column.chunkX << 4) + 16)), 0);
        double nearZ = Math.max(Math.max((column.chunkZ << 4) - camera.z, camera.z - ((column.chunkZ << 4) + 16)), 0);
        int sectionX = net.minecraft.util.Mth.floor(camera.x) >> 4, sectionY = net.minecraft.util.Mth.floor(camera.y) >> 4, sectionZ = net.minecraft.util.Mth.floor(camera.z) >> 4;
        boolean drawn = Math.abs(column.chunkX - sectionX) <= reach && Math.abs(column.chunkZ - sectionZ) <= reach
                && Math.abs((column.minY >> 4) - sectionY) <= reach && Math.abs((column.maxY >> 4) - sectionY) <= reach
                && nearX * nearX + nearZ * nearZ < reach * reach * 256.0;
        double dx = (column.chunkX << 4) + 8 - camera.x, dz = (column.chunkZ << 4) + 8 - camera.z;
        double flat = Math.sqrt(dx * dx + dz * dz), far = depthFar() * 0.7;
        double dy = Math.max(Math.abs(column.minY - camera.y), Math.abs(column.maxY + 1 - camera.y));
        // Terrain fog is cylindrical: whichever of horizontal or vertical distance is larger.
        if (!drawn || Math.max(flat, dy) > clear || flat * flat + dy * dy > far * far
                // Sections are compiled once the chunks around theirs are there.
                || column.loaded == 0 || !level.getChunkSource().hasChunk(column.chunkX - 1, column.chunkZ) || !level.getChunkSource().hasChunk(column.chunkX + 1, column.chunkZ)
                || !level.getChunkSource().hasChunk(column.chunkX, column.chunkZ - 1) || !level.getChunkSource().hasChunk(column.chunkX, column.chunkZ + 1)
                || column.loaded < SETTLED && !built(level, column.samples)) { column.waiting = 0; return false; }
        // Vanilla only compiles sections it can see (frustum and occlusion culling): sections behind the
        // camera, or far above or below the view, stay uncompiled. Requiring those kept nearby parts drawn
        // forever. Only what lies in front of the camera must be compiled, so no hole ever shows there.
        boolean compiled = true;
        for (int section = column.minY >> 4; compiled && section <= column.maxY >> 4; section++) {
            compiled = compiledIfVisible(minecraft, new BlockPos((column.chunkX << 4) + 8, (section << 4) + 8, (column.chunkZ << 4) + 8), camera);
        }
        // Sections hidden behind walls are never compiled either: after 2 s with everything else in place,
        // hand off anyway (they are out of sight, and anything that comes into view compiles within frames).
        column.waiting = compiled ? 0 : Math.min(column.waiting + CHECK_EVERY, 1000);
        return compiled || column.waiting > 40;
    }

    private static boolean compiledIfVisible(Minecraft minecraft, BlockPos pos, Vec3 camera) {
        var look = minecraft.gameRenderer.getMainCamera().getLookVector();
        Vec3 to = Vec3.atCenterOf(pos).subtract(camera);
        double length = to.length();
        // Roughly the view cone (wider than any usual field of view); everything else is out of sight anyway.
        boolean visible = length < 1 || (to.x * look.x() + to.y * look.y() + to.z * look.z()) / length > 0.2;
        return !visible || minecraft.levelRenderer.isChunkCompiled(pos);
    }

    /** A coarse cell covers LOD_STEP blocks vertically; any of them, in any of the cells, proves the chunk is generated. */
    private static boolean built(ClientLevel level, BlockPos[] cells) {
        for (BlockPos cell : cells) { for (int dy = 0; dy < SmartMonument.LOD_STEP; dy++) { if (!level.isEmptyBlock(cell.above(dy))) { return true; } } }
        return false;
    }

    /** Draw the core in the world (with real depth, so players stand visibly on it) whenever it fits the far plane. */
    private static boolean coreReady(ClientLevel level, Vec3 camera) {
        return Vec3.atCenterOf(SmartMonument.CENTER).distanceTo(camera) <= DECOR_DISTANCE
                && Vec3.atCenterOf(SmartMonument.CENTER).distanceTo(camera) + SmartMonument.CORE_HALF_SIZE * 1.8 < depthFar() * 0.9;
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) { return; }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != observed) {
            clearMeshes(); observed = level; nearCore = previousNearCore = 0;
        }
        if (level == null || !level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        startBake();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        previousMeshFade = meshFade;
        meshFade = Mth.approach(meshFade, meshReady() ? 1 : 0, 0.05F);
        // Above the cloud sea, on the ring, real blocks and projection fade into the same haze over the same distances
        // (highVeil): the real ones take over as far as they are drawn. Before, they only did where they were nearly free
        // of fog, and past that the coarse ring showed behind them, through the halls and gaps of the broken spans.
        double clear = SmartMonument.highAltitude(camera) >= 0.999F ? Double.MAX_VALUE : clearDistance;
        // While enlarged as decoration the projection no longer matches the real ring: keep it whole.
        boolean decoration = Vec3.atCenterOf(SmartMonument.CENTER).distanceTo(camera) > DECOR_DISTANCE;
        double reach = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
        clock++;
        for (int i = 0; i < tiles.size(); i++) {
            Tile tile = tiles.get(i);
            double dx = Math.max(Math.max(tile.minX - camera.x, camera.x - tile.maxX), 0), dz = Math.max(Math.max(tile.minZ - camera.z, camera.z - tile.maxZ), 0);
            boolean away = decoration || dx * dx + dz * dz > reach * reach;
            if (away && tile.whole) { continue; }
            boolean check = away || (i + clock) % CHECK_EVERY == 0, whole = true;
            for (Column column : tile.columns) {
                if (away) { column.ready = false; column.loaded = column.waiting = 0; } else if (check) { column.ready = ready(level, column, camera, clear); }
                column.previousNear = column.near;
                column.near = Mth.approach(column.near, column.ready ? 1 : 0, 0.1F);
                whole &= column.near == 0 && column.previousNear == 0;
            }
            tile.whole = whole;
        }
        previousNearCore = nearCore;
        nearCore = Mth.approach(nearCore, coreReady(level, camera) ? 1 : 0, 0.1F);
    }

    public static void renderDistant(ClientLevel level, PoseStack pose, Camera camera, double time, float partialTick, Matrix4f projection) {
        continueBake();
        float mesh = Mth.lerp(partialTick, previousMeshFade, meshFade);
        Vec3 relative = Vec3.atCenterOf(SmartMonument.CENTER).subtract(camera.getPosition());
        // Fit even a two-chunk view distance's far plane without changing angular size.
        float scale = (float) (48 / Math.max((SmartMonument.RADIUS + SmartMonument.MARGIN) * 2.2, relative.length()));
        pose.pushPose();
        // View bobbing is a small translation folded into the projection matrix (GameRenderer.bobView). This
        // mesh is drawn about 1/scale times smaller than the world, so that translation swung it 1/scale times
        // too far: the ring wobbled against the real blocks while walking. Cancel the excess and keep only
        // scale x the bob, which is the true parallax of something this far away.
        var minecraft = Minecraft.getInstance();
        if (minecraft.options.bobView().get() && minecraft.getCameraEntity() instanceof net.minecraft.world.entity.player.Player player) {
            float walked = player.walkDist - player.walkDistO;
            float phase = -(player.walkDist + walked * partialTick) * (float) Math.PI;
            float bob = Mth.lerp(partialTick, player.oBob, player.bob);
            float bobX = Mth.sin(phase) * bob * 0.5F, bobY = -Math.abs(Mth.cos(phase) * bob);
            pose.last().pose().set(new Matrix4f().translation(-bobX * (1 - scale), -bobY * (1 - scale), 0).mul(pose.last().pose()));
        }
        pose.translate(relative.x * scale, relative.y * scale, relative.z * scale);
        // Same direction, but beyond DECOR_DISTANCE the geometry is enlarged in proportion to the distance,
        // so its apparent size stays that of DECOR_DISTANCE; at or within it, grow = 1 (true size).
        float grow = (float) Math.max(1, relative.length() / DECOR_DISTANCE);
        pose.scale(scale * grow, scale * grow, scale * grow);
        float cloud = SmartMonument.cloudStrength(camera.getPosition());
        // Biome blend (0 forest, 1 fractured lands) and the aerial-perspective veil it sets; both thin out above the cloud sea.
        float fractured = level.effects() instanceof SmartDimensionSky sky ? sky.ruinsBlend(level, partialTick) : 0;
        float high = SmartMonument.highAltitude(camera.getPosition());
        float mist = fractured * (1 - high);
        // Below the clouds the whole ring is one distant backdrop: one veil for all of it. Above them each tile
        // takes the haze of its own distance (see highVeil), matching the terrain fog there.
        float groundVeil = Mth.clamp(((float) relative.length() - HAZE_START) / HAZE_RANGE, 0, 1)
                * Mth.lerp(fractured, FOREST_VEIL, FRACTURED_VEIL);
        float veil = Mth.lerp(high, groundVeil, highVeil(relative.length(), fractured));
        boolean enlarged = relative.length() > DECOR_DISTANCE;
        Vec3 eye = camera.getPosition();
        float[] skyColour = hazeColour(fractured);
        if (mesh < 0.995F) {
            // Brief placeholder while the mesh is still being prepared.
            pose.pushPose(); orientPanorama(pose, camera.getPosition()); pose.mulPose(Axis.ZP.rotationDegrees(-12));
            drawRingImage(pose, (1 - mesh) * 0.66F * (1 - cloud * 0.7F) * (1 - veil));
            pose.popPose();
        }
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        var shader = GameRenderer.getPositionTexColorShader();
        Matrix4f matrix = pose.last().pose();
        var frustum = new org.joml.FrustumIntersection(new Matrix4f(projection).mul(matrix));
        for (Tile tile : tiles) { tile.look(frustum); }
        float atmosphere = Mth.clamp((float) ((relative.length() - 800) / 15000), 0, 0.25F);
        float opacity = 1 - Mth.lerp(partialTick, previousNearCore, nearCore);
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull();
        RenderSystem.colorMask(false, false, false, false);
        try {
            // Depth-only pass avoids seeing the backs of distant ruins through their front faces.
            if (mesh > 0.005F) {
                pass(matrix, projection, shader, false, partialTick, 1, 1, 1, tile -> 1);
            }
            if (opacity > 0.005F) { renderCore(pose, time, 1); }
        } finally { RenderSystem.colorMask(true, true, true, true); }
        RenderSystem.depthMask(false);
        RenderSystem.enableCull(); RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        float shown = mesh * (1 - cloud * 0.7F);
        pass(matrix, projection, shader, false, partialTick, 1, 0.96F, 1, tile -> shown * (0.97F - atmosphere));
        // Aerial perspective: one flat coat of the sky colour around the ring, over the same geometry (same depth, so
        // it only covers the visible faces), partly see-through so the structure still reads. The mesh's vertex
        // colours (per-material tint and per-face shading) must not reach it, or the veil would copy the ring's own
        // pattern (dark stone, bright red pipes) instead of softening it: the position-tex shader reads only position
        // and UV from the buffer.
        RenderSystem.setShaderTexture(0, HAZE);
        if (veil > 0.005F || high > 0) {
            pass(matrix, projection, GameRenderer.getPositionTexShader(), false, partialTick, skyColour[0], skyColour[1], skyColour[2], tile -> shown
                    * (high <= 0 || enlarged ? veil : Mth.lerp(high, groundVeil, highVeil(Math.sqrt(eye.distanceToSqr(tile.cx, tile.cy, tile.cz)), fractured))));
        }
        // Lights pierce the mist, as glowing things do in the Nether: the glowing faces are drawn again on top of the
        // veil (same depth), at full strength, so the red pipes and resonators stay vivid from any distance.
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        pass(matrix, projection, shader, true, partialTick, 1, 1, 1, tile -> shown);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        // The planet stays clearly visible in every biome: it takes only a small share of the veil.
        if (opacity > 0.005F) { renderCore(pose, time, opacity * 0.55F * (1 - cloud * 0.7F) * (1 - veil * CORE_VEIL)); }
        drawMistCloud(pose, camera.getPosition(), mist * MIST_CLOUD_OPACITY * (1 - cloud * 0.7F), skyColour);
        pose.popPose();
        // This pass runs inside the sky renderer, before terrain: leave no compressed-depth values behind.
        RenderSystem.depthMask(true); RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.depthMask(false); RenderSystem.disableDepthTest(); RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /**
     * One coat over all the tiles in view. The shader is set up once and only its colour changes from tile to tile. A tile
     * with some chunks handed off to the real blocks is drawn in ranges, leaving those out.
     */
    private static void pass(Matrix4f matrix, Matrix4f projection, net.minecraft.client.renderer.ShaderInstance shader, boolean glow, float partialTick,
            float red, float green, float blue, java.util.function.ToDoubleFunction<Tile> opacity) {
        for (int i = 0; i < 12; i++) { shader.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i)); }
        if (shader.MODEL_VIEW_MATRIX != null) { shader.MODEL_VIEW_MATRIX.set(matrix); }
        if (shader.PROJECTION_MATRIX != null) { shader.PROJECTION_MATRIX.set(projection); }
        if (shader.COLOR_MODULATOR != null) { shader.COLOR_MODULATOR.set(red, green, blue, 1F); }
        shader.apply();
        var type = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type();
        for (Tile tile : tiles) {
            VertexBuffer buffer = glow ? tile.glow : tile.buffer;
            if (buffer == null || !tile.inView) { continue; }
            float all = (float) opacity.applyAsDouble(tile);
            if (all < 0.005F) { continue; }
            buffer.bind();
            if (tile.whole) { draw(shader, type, red, green, blue, all, 0, glow ? tile.glowing : tile.faces); continue; }
            int from = 0, count = 0;
            float was = 0;
            for (Column column : tile.columns) {
                float hidden = column.hidden(partialTick), alpha = hidden > 0.995F ? 0 : all * (1 - hidden);
                int first = glow ? column.glowFirst : column.first, faces = glow ? column.glowing : column.faces;
                if (alpha != was) { draw(shader, type, red, green, blue, was, from, count); from = first; count = 0; was = alpha; }
                count += faces;
            }
            draw(shader, type, red, green, blue, was, from, count);
        }
        shader.clear();
        VertexBuffer.unbind();
    }
    /** Draws a range of the faces of the buffer that is bound. */
    private static void draw(net.minecraft.client.renderer.ShaderInstance shader, VertexFormat.IndexType type, float red, float green, float blue, float alpha, int first, int faces) {
        if (faces == 0 || alpha < 0.005F) { return; }
        if (shader.COLOR_MODULATOR != null) { shader.COLOR_MODULATOR.set(red, green, blue, alpha); shader.COLOR_MODULATOR.upload(); }
        com.mojang.blaze3d.platform.GlStateManager._drawElements(VertexFormat.Mode.QUADS.asGLMode, faces * 6, type.asGLType, (long) first * 6 * type.bytes);
    }

    private static void orientPanorama(PoseStack pose, Vec3 observer) {
        // Use observer POSITION, never camera rotation. Looking around cannot turn or flatten the ring.
        double dx = observer.x - SmartMonument.CENTER.getX() - 0.5;
        double dz = observer.z - SmartMonument.CENTER.getZ() - 0.5;
        float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
        double horizontal = Math.max(0.001, Math.hypot(dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(SmartMonument.CENTER.getY() + 0.5 - observer.y, horizontal));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
    }

    /**
     * The ring_niebla cloud, facing the observer over the whole ring and drawn on top of the projection.
     * Blended into the background: the quad is a grid whose vertex alpha falls off smoothly towards the
     * rim (hiding the image's hard, ragged edge), and whose colour leans further towards the sky colour
     * the nearer it is to the rim, so the cloud dissolves into its surroundings. Drawn additively, so it
     * only adds its glowing streaks and never darkens the ring.
     */
    private static void drawMistCloud(PoseStack pose, Vec3 observer, float alpha, float[] fog) {
        // The cloud turns to face the observer around the ring's vertical axis. Near that axis (in the middle of the
        // ring) the direction to the observer swings round with every step, so the cloud spun over the projection as
        // if the ring moved: fade it out there. From inside the ring's footprint it is not needed anyway.
        double fromAxis = Math.hypot(observer.x - SmartMonument.CENTER.getX() - 0.5, observer.z - SmartMonument.CENTER.getZ() - 0.5);
        alpha *= smooth(250, 700, (float) fromAxis);
        if (alpha < 0.005F) { return; }
        pose.pushPose();
        orientPanorama(pose, observer);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, MIST_CLOUD);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableDepthTest(); RenderSystem.disableCull();
        // Additive: the cloud's dark body adds nothing, only its glowing streaks light the ring up.
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float width = SmartMonument.RADIUS * 1.3F, height = width * 0.5F;   // the image is 2:1
        int columns = 16, rows = 8;
        var matrix = pose.last().pose();
        int[][] corners = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                for (int[] corner : corners) {
                    float u = (column + corner[0]) / (float) columns, v = (row + corner[1]) / (float) rows;
                    float rim = (float) Math.hypot(u * 2 - 1, v * 2 - 1);   // 0 at the heart, 1 at the middle of each side
                    float feather = 1 - smooth(0.45F, 0.95F, rim);
                    float toFog = 0.25F + 0.7F * smooth(0.2F, 0.9F, rim);
                    buffer.vertex(matrix, (u * 2 - 1) * width, (1 - v * 2) * height, 0).uv(u, v)
                            .color(Mth.lerp(toFog, 1, Math.min(1, fog[0] * 2.2F)), Mth.lerp(toFog, 1, Math.min(1, fog[1] * 2.2F)),
                                    Mth.lerp(toFog, 1, Math.min(1, fog[2] * 2.2F)), alpha * feather).endVertex();
                }
            }
        }
        Tesselator.getInstance().end();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        pose.popPose();
    }
    private static float smooth(float from, float to, float value) {
        float t = Mth.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void drawRingImage(PoseStack pose, float alpha) {
        if (alpha < 0.005F) { return; }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, RING_IMAGE);
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float width = SmartMonument.RADIUS * 1.03F, height = width * 0.5F;
        var matrix = pose.last().pose();
        buffer.vertex(matrix,-width,-height,0).uv(0,1).color(0.86F,0.80F,0.85F,alpha).endVertex();
        buffer.vertex(matrix,width,-height,0).uv(1,1).color(0.86F,0.80F,0.85F,alpha).endVertex();
        buffer.vertex(matrix,width,height,0).uv(1,0).color(0.86F,0.80F,0.85F,alpha).endVertex();
        buffer.vertex(matrix,-width,height,0).uv(0,0).color(0.86F,0.80F,0.85F,alpha).endVertex();
        Tesselator.getInstance().end();
    }

    @SubscribeEvent public static void renderNearbyCore(RenderLevelStageEvent event) {
        var minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || minecraft.level == null
                || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        // Terrain fog is active here: measure how far real blocks stay essentially unfogged.
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        clearDistance = fogStart <= -1000 ? 40 : fogStart < 0 ? fogEnd * 0.45
                : fogStart + (fogEnd - fogStart) * (fogStart > fogEnd * 0.5 ? 0.15 : 0.3);
        if (event.getCamera().getFluidInCamera() != FogType.NONE) { return; }
        float opacity = Mth.lerp(event.getPartialTick(), previousNearCore, nearCore);
        if (opacity < 0.005F) { return; }
        Vec3 relative = Vec3.atCenterOf(SmartMonument.CENTER).subtract(event.getCamera().getPosition());
        var pose = event.getPoseStack();
        pose.pushPose(); pose.translate(relative.x, relative.y, relative.z);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(opacity > 0.99F);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        try { renderCore(pose, minecraft.level.getGameTime() + event.getPartialTick(), opacity); }
        finally {
            pose.popPose(); RenderSystem.depthMask(true); RenderSystem.disableBlend();
            RenderSystem.enableCull(); RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    private static void renderCore(PoseStack pose, double time, float alpha) {
        // Darkgo's summoning (DarkgoSummonClient): the planet shakes and reddens, bursts into fragments, stays gone
        // during the fight and grows back afterwards.
        float scale = DarkgoSummonClient.coreScale(time), heat = DarkgoSummonClient.coreHeat(time);
        RenderSystem.enableCull(); RenderSystem.setShaderTexture(0, CORE);
        if (scale > 0.001F) {
            pose.pushPose();
            var shake = DarkgoSummonClient.coreShake(time);
            pose.translate(shake.x, shake.y, shake.z);
            // Same orientation the collision uses, so the visible faces are the solid ones.
            pose.mulPose(net.smartgo.smartcraft.dimension.SmartCore.rotation(time));
            pose.scale(scale, scale, scale);
            drawCube(pose, SmartMonument.CORE_HALF_SIZE, 1, 1 - heat * 0.6F, 1 - heat * 0.65F, alpha);
            pose.popPose();
        }
        DarkgoSummonClient.fragments(time, (offset, spin, half, fade) -> {
            pose.pushPose();
            pose.translate(offset.x, offset.y, offset.z);
            pose.mulPose(net.smartgo.smartcraft.dimension.SmartCore.rotation(time));
            pose.mulPose(spin);
            drawCube(pose, half, 1, 0.55F, 0.5F, alpha * fade);
            pose.popPose();
        });
        RenderSystem.disableCull();
    }

    private static void drawCube(PoseStack pose, float half, float r, float g, float b, float alpha) {
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Direction face : Direction.values()) {
            float brightness = face == Direction.UP ? 1 : face == Direction.DOWN ? 0.65F : face.getAxis() == Direction.Axis.X ? 0.85F : 0.92F;
            float[][] corners = corners(face, -half, -half, -half, half * 2);
            float[][] uv = {{0,1},{0,0},{1,0},{1,1}};
            for (int i = 0; i < 4; i++) {
                buffer.vertex(pose.last().pose(), corners[i][0], corners[i][1], corners[i][2])
                        .uv(uv[i][0], uv[i][1]).color(brightness * r, brightness * 0.94F * g, brightness * 0.97F * b, alpha).endVertex();
            }
        }
        Tesselator.getInstance().end();
    }

    private static float[][] corners(Direction face, float x, float y, float z, float size) {
        float xx = x + size, yy = y + size, zz = z + size;
        return switch (face) {
            case NORTH -> new float[][]{{x,y,z},{x,yy,z},{xx,yy,z},{xx,y,z}};
            case SOUTH -> new float[][]{{xx,y,zz},{xx,yy,zz},{x,yy,zz},{x,y,zz}};
            case WEST -> new float[][]{{x,y,zz},{x,yy,zz},{x,yy,z},{x,y,z}};
            case EAST -> new float[][]{{xx,y,z},{xx,yy,z},{xx,yy,zz},{xx,y,zz}};
            case UP -> new float[][]{{x,yy,z},{x,yy,zz},{xx,yy,zz},{xx,yy,z}};
            case DOWN -> new float[][]{{x,y,zz},{x,y,z},{xx,y,z},{xx,y,zz}};
        };
    }
}
