package net.smartgo.smartcraft.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartReliefBlock;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Relief block model (see {@link SmartReliefBlock}). Two relief blocks side by side skip the faces they
 * share, which leaves a slot between their sunken carvings, open wherever it reaches an exposed surface.
 * Looking into it would show straight through the blocks. This wrapper closes those openings: on each
 * exposed face it adds a thin flat strip, POCKET pixels wide, along the edge shared with a relief
 * neighbour (culled like the face itself, so buried blocks still draw nothing).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SmartReliefModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> NEIGHBOURS = new ModelProperty<>();
    private static final FaceBakery BAKERY = new FaceBakery();
    /** Lifted 0.005 px off the face: the strip lies over corner pieces that reach the face exactly. */
    private static final float LIFT = 0.005F;

    private final float pocket;
    private final ResourceLocation location;
    private final Map<Integer, Map<Direction, List<BakedQuad>>> strips = new ConcurrentHashMap<>();

    private SmartReliefModel(BakedModel original, float pocket, ResourceLocation location) {
        super(original); this.pocket = pocket; this.location = location;
    }

    /** Depth (px) up to which each model's carvings leave the block open near a face, measured from its .bbmodel. */
    @SubscribeEvent public static void wrap(ModelEvent.ModifyBakingResult event) {
        wrap(event, ModBlocks.SMART_FLOATING_STONE.get(), 2.0F);
        wrap(event, ModBlocks.SMART_RESONATOR.get(), 2.0F);
        for (var colour : net.smartgo.smartcraft.block.SectorColour.values()) { wrap(event, colour.light(), 2.0F); }
        wrap(event, ModBlocks.SMART_RUNE_BRICKS.get(), 1.5F);
    }

    private static void wrap(ModelEvent.ModifyBakingResult event, Block block, float pocket) {
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            var key = BlockModelShaper.stateToModelLocation(state);
            BakedModel model = event.getModels().get(key);
            if (model != null && !(model instanceof SmartReliefModel)) { event.getModels().put(key, new SmartReliefModel(model, pocket, key)); }
        }
    }

    @Override public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos,
                                                     @NotNull BlockState state, @NotNull ModelData data) {
        int mask = 0;
        for (Direction direction : Direction.values()) {
            if (level.getBlockState(pos.relative(direction)).getBlock() instanceof SmartReliefBlock) { mask |= 1 << direction.ordinal(); }
        }
        return ModelData.builder().with(NEIGHBOURS, mask).build();
    }

    @Override public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                                      @NotNull ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        Integer mask = data.get(NEIGHBOURS);
        if (side == null || mask == null || mask == 0) { return quads; }
        List<BakedQuad> extra = strips.computeIfAbsent(mask, this::build).get(side);
        if (extra == null || extra.isEmpty()) { return quads; }
        List<BakedQuad> out = new ArrayList<>(quads.size() + extra.size());
        out.addAll(quads); out.addAll(extra);
        return out;
    }

    private Map<Direction, List<BakedQuad>> build(int mask) {
        Map<Direction, List<BakedQuad>> result = new EnumMap<>(Direction.class);
        var sprite = originalModel.getParticleIcon(ModelData.EMPTY);
        for (Direction face : Direction.values()) {
            List<BakedQuad> list = new ArrayList<>();
            int axis = face.getAxis().ordinal();
            for (Direction neighbour : Direction.values()) {
                if ((mask & 1 << neighbour.ordinal()) == 0 || neighbour.getAxis() == face.getAxis()) { continue; }
                int band = neighbour.getAxis().ordinal();
                float[] from = {0, 0, 0}, to = {16, 16, 16};
                float plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 16 + LIFT : -LIFT;
                from[axis] = plane; to[axis] = plane;
                if (neighbour.getAxisDirection() == Direction.AxisDirection.POSITIVE) { from[band] = 16 - pocket; } else { to[band] = pocket; }
                float[] uvFrom = from.clone(), uvTo = to.clone();
                uvFrom[axis] = uvTo[axis] = Math.max(0, Math.min(16, plane));
                var element = new BlockElementFace(face, -1, "", new BlockFaceUV(uv(face, uvFrom, uvTo), 0));
                list.add(BAKERY.bakeQuad(new Vector3f(from), new Vector3f(to), element, sprite, face, BlockModelRotation.X0_Y0, null, true, location));
            }
            result.put(face, list);
        }
        return result;
    }

    /** Vanilla's automatic UVs (BlockElement#uvsByFace). */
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
}
