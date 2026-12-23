package net.smartgo.smartcraft.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.QuadTransformers;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
import net.smartgo.smartcraft.block.custom.SmartPipeBlock;
import net.smartgo.smartcraft.block.custom.SmartPipeShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Adaptive pipe model (loader "smartcraft:smart_pipe"). Picks its quads per neighbourhood mask:
 * the dark frame and the opaque neon water on the SOLID layer, the glass on TRIPWIRE (drawn after
 * the opaque layers, so it always blends over the neon and can never mask it). Translucent quads
 * are re-sorted whenever the camera moves; keeping the neon opaque leaves only the glass (one quad
 * per face of a merged run) to sort, which matters with the hundreds of thousands of pipes on the ring. The water quads are full-bright (max emissivity), which
 * is a rendering effect only; the light the block casts is its light level.
 */
public final class SmartPipeModel implements IDynamicBakedModel {
    public static final ModelProperty<Integer> MASK = new ModelProperty<>();
    private static final FaceBakery BAKERY = new FaceBakery();
    private static final ChunkRenderTypeSet LAYERS = ChunkRenderTypeSet.of(RenderType.solid(), RenderType.tripwire());

    private final TextureAtlasSprite frame, glass, water;
    private final ItemTransforms transforms;
    private final ResourceLocation location;
    private final Map<Integer, Built> cache = new ConcurrentHashMap<>();

    private static final int SOLID = 0, NEON = 1, GLASS = 2;
    // The neon is opaque: it shares the SOLID layer, so it never needs sorting (only the glass does).
    private static final RenderType[] LAYER_TYPES = {RenderType.solid(), RenderType.solid(), RenderType.tripwire()};

    /** Quads of one mask, per layer (SOLID, NEON, GLASS), split by cull face (null key = never culled). */
    private record Built(List<Map<Direction, List<BakedQuad>>> culled, List<List<BakedQuad>> free) {}

    SmartPipeModel(TextureAtlasSprite frame, TextureAtlasSprite glass, TextureAtlasSprite water,
                   ItemTransforms transforms, ResourceLocation location) {
        this.frame = frame; this.glass = glass; this.water = water; this.transforms = transforms; this.location = location;
    }

    private Built build(int mask) {
        List<Map<Direction, List<BakedQuad>>> culled = new ArrayList<>();
        List<List<BakedQuad>> free = new ArrayList<>();
        for (int i = 0; i < 3; i++) { culled.add(new EnumMap<>(Direction.class)); free.add(new ArrayList<>()); }
        for (var face : SmartPipeShape.drawn(mask)) {
            switch (face.material()) {
                case FRAME -> place(bake(face, face.from(), face.to(), frame, true), face, culled.get(SOLID), free.get(SOLID));
                case GLASS -> {
                    // Full-bright glass: its faint red sheen reads as the neon's glow spilling onto it.
                    BakedQuad quad = bake(face, face.from(), face.to(), glass, true);
                    QuadTransformers.settingMaxEmissivity().processInPlace(quad);
                    place(quad, face, culled.get(GLASS), free.get(GLASS));
                }
                case FLUID -> neon(face, culled.get(NEON), free.get(NEON));
            }
        }
        return new Built(culled, free);
    }

    private BakedQuad bake(SmartPipeShape.Face face, float[] from, float[] to, TextureAtlasSprite sprite, boolean shade) {
        var element = new BlockElementFace(face.cull(), -1, "", new BlockFaceUV(uv(face.direction(), from, to), 0));
        return BAKERY.bakeQuad(new Vector3f(from), new Vector3f(to), element, sprite, face.direction(),
                BlockModelRotation.X0_Y0, null, shade, location);
    }

    private static void place(BakedQuad quad, SmartPipeShape.Face face, Map<Direction, List<BakedQuad>> culled, List<BakedQuad> free) {
        if (face.cull() == null) { free.add(quad); }
        else { culled.computeIfAbsent(face.cull(), d -> new ArrayList<>()).add(quad); }
    }

    // ---------------------------------------------------------------- neon water

    /** Gradient stops, in pixels from the border of the merged water surface. */
    private static final float MID = 1.5F, CORE = 3.4F;
    private static final float[] RIM = {1.00F, 0.06F, 0.10F}, GLOW = {1.00F, 0.30F, 0.30F}, WHITE = {1.00F, 0.93F, 0.92F};

    /**
     * Water as a neon tube: full-bright, deep red at the borders of the merged surface, warming to
     * near white towards the core. The face is cut at the gradient stops and each vertex coloured by
     * its distance to the nearest real border, so the colour is continuous across pipe joints.
     */
    private void neon(SmartPipeShape.Face face, Map<Direction, List<BakedQuad>> culled, List<BakedQuad> free) {
        int axis = face.direction().getAxis().ordinal(), u = (axis + 1) % 3, v = (axis + 2) % 3;
        int edges = face.edges();
        float[] f = face.from(), t = face.to();
        float[] cutsU = cuts(f[u], t[u], (edges & SmartPipeShape.EDGE_U_LOW) != 0, (edges & SmartPipeShape.EDGE_U_HIGH) != 0);
        float[] cutsV = cuts(f[v], t[v], (edges & SmartPipeShape.EDGE_V_LOW) != 0, (edges & SmartPipeShape.EDGE_V_HIGH) != 0);
        for (int i = 0; i + 1 < cutsU.length; i++) {
            for (int j = 0; j + 1 < cutsV.length; j++) {
                float[] from = f.clone(), to = t.clone();
                from[u] = cutsU[i]; to[u] = cutsU[i + 1];
                from[v] = cutsV[j]; to[v] = cutsV[j + 1];
                BakedQuad quad = bake(face, from, to, water, false);
                QuadTransformers.settingMaxEmissivity().processInPlace(quad);
                int[] data = quad.getVertices();
                int stride = data.length / 4;
                for (int k = 0; k < 4; k++) {
                    float[] p = {Float.intBitsToFloat(data[k * stride]) * 16, Float.intBitsToFloat(data[k * stride + 1]) * 16,
                            Float.intBitsToFloat(data[k * stride + 2]) * 16};
                    float d = 99;
                    if ((edges & SmartPipeShape.EDGE_U_LOW) != 0) { d = Math.min(d, p[u] - f[u]); }
                    if ((edges & SmartPipeShape.EDGE_U_HIGH) != 0) { d = Math.min(d, t[u] - p[u]); }
                    if ((edges & SmartPipeShape.EDGE_V_LOW) != 0) { d = Math.min(d, p[v] - f[v]); }
                    if ((edges & SmartPipeShape.EDGE_V_HIGH) != 0) { d = Math.min(d, t[v] - p[v]); }
                    data[k * stride + 3] = abgr(neonColour(d));   // BLOCK format: colour follows the position
                }
                place(quad, face, culled, free);
            }
        }
    }

    private static float[] cuts(float lo, float hi, boolean lowEdge, boolean highEdge) {
        java.util.TreeSet<Float> cuts = new java.util.TreeSet<>(List.of(lo, hi));
        for (float stop : new float[]{MID, CORE}) {
            if (lowEdge && lo + stop < hi) { cuts.add(lo + stop); }
            if (highEdge && hi - stop > lo) { cuts.add(hi - stop); }
        }
        float[] out = new float[cuts.size()];
        int i = 0;
        for (float c : cuts) { out[i++] = c; }
        return out;
    }

    static float[] neonColour(float d) {
        if (d <= 0) { return RIM; }
        if (d < MID) { return mix(RIM, GLOW, d / MID); }
        if (d < CORE) { return mix(GLOW, WHITE, (d - MID) / (CORE - MID)); }
        return WHITE;
    }

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static int abgr(float[] rgb) {
        int r = Math.round(rgb[0] * 255), g = Math.round(rgb[1] * 255), b = Math.round(rgb[2] * 255);
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    /** Vanilla's automatic UVs (BlockElement#uvsByFace), so textures line up across every piece. */
    private static float[] uv(Direction direction, float[] f, float[] t) {
        return switch (direction) {
            case DOWN -> new float[]{f[0], 16 - t[2], t[0], 16 - f[2]};
            case UP -> new float[]{f[0], f[2], t[0], t[2]};
            case NORTH -> new float[]{16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]};
            case SOUTH -> new float[]{f[0], 16 - t[1], t[0], 16 - f[1]};
            case WEST -> new float[]{f[2], 16 - t[1], t[2], 16 - f[1]};
            case EAST -> new float[]{16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]};
        };
    }

    @Override public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                                      @NotNull ModelData data, @Nullable RenderType renderType) {
        Integer mask = data.get(MASK);
        Built built = cache.computeIfAbsent(mask == null ? SmartPipeShape.SELF : mask, this::build);
        List<BakedQuad> out = new ArrayList<>();
        for (int layer = 0; layer < 3; layer++) {
            if (renderType != null && renderType != LAYER_TYPES[layer]) { continue; }
            out.addAll(side == null ? built.free().get(layer) : built.culled().get(layer).getOrDefault(side, List.of()));
        }
        return out;
    }

    @Override public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos,
                                                     @NotNull BlockState state, @NotNull ModelData modelData) {
        return ModelData.builder().with(MASK, SmartPipeBlock.mask(level, pos)).build();
    }

    @Override public @NotNull ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) { return LAYERS; }
    @Override public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) { return List.of(Sheets.translucentCullBlockSheet()); }
    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public @NotNull TextureAtlasSprite getParticleIcon() { return frame; }
    @Override public @NotNull ItemTransforms getTransforms() { return transforms; }
    @Override public @NotNull ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }

    /** JSON: {"loader": "smartcraft:smart_pipe", "textures": {"frame", "glass", "water", "particle"}}. */
    public static final class Loader implements IGeometryLoader<Geometry> {
        public static final Loader INSTANCE = new Loader();
        @Override public Geometry read(JsonObject json, JsonDeserializationContext context) { return new Geometry(); }
    }

    public static final class Geometry implements IUnbakedGeometry<Geometry> {
        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                                         ModelState state, ItemOverrides overrides, ResourceLocation location) {
            return new SmartPipeModel(sprites.apply(context.getMaterial("frame")), sprites.apply(context.getMaterial("glass")),
                    sprites.apply(context.getMaterial("water")), context.getTransforms(), location);
        }
    }
}
