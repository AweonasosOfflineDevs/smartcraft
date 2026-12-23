package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.client.model.data.ModelData;
import net.smartgo.smartcraft.worldgen.SmartMonumentLaunch.Piece;

/** Draws a machine made of blocks as an entity: only the faces that can be seen, once worked out. */
final class SmartBlockShapes {
    private record Face(double x, double y, double z, BakedQuad quad, boolean glows, boolean clear) {}
    private final List<Piece> pieces;
    private List<Face> faces;
    private Object models;
    SmartBlockShapes(List<Piece> pieces) { this.pieces = pieces; }

    private void bake() {
        var shaper = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
        if (faces != null && models == shaper.getModelManager()) { return; }
        models = shaper.getModelManager();
        faces = new ArrayList<>();
        Map<BlockPos, Piece> all = new HashMap<>();
        for (Piece piece : pieces) { all.put(cell(piece), piece); }
        RandomSource random = RandomSource.create();
        for (Piece piece : pieces) {
            // The pipes join in the world with those beside them: here they are a plain strip of light.
            var state = piece.state().is(net.smartgo.smartcraft.block.ModBlocks.SMART_PIPE.get()) ? Blocks.WHITE_CONCRETE.defaultBlockState() : piece.state();
            var model = shaper.getBlockModel(state);
            boolean glows = piece.state().getLightEmission() > 0, clear = piece.state().is(Blocks.TINTED_GLASS);
            for (int side = 0; side <= 6; side++) {
                Direction way = side == 6 ? null : Direction.values()[side];
                Piece beside = way == null ? null : all.get(cell(piece).relative(way));
                if (beside != null && (beside.state().canOcclude() || beside.state().is(piece.state().getBlock()))) { continue; }
                random.setSeed(42);
                for (BakedQuad quad : model.getQuads(state, way, random, ModelData.EMPTY, null)) { faces.add(new Face(piece.x() - 0.5, piece.y(), piece.z() - 0.5, quad, glows, clear)); }
            }
        }
    }
    private static BlockPos cell(Piece piece) { return BlockPos.containing(piece.x(), piece.y(), piece.z()); }
    /** Around the middle of its underside, as the pose says. */
    void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        bake();
        for (boolean clear : new boolean[]{false, true}) {
            RenderType type = clear ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet();
            VertexConsumer buffer = null;
            for (Face face : faces) {
                if (face.clear != clear) { continue; }
                if (buffer == null) { buffer = buffers.getBuffer(type); }
                pose.pushPose();
                pose.translate(face.x, face.y, face.z);
                buffer.putBulkData(pose.last(), face.quad, 1, 1, 1, face.glows ? LightTexture.FULL_BRIGHT : light, overlay);
                pose.popPose();
            }
        }
    }
}
