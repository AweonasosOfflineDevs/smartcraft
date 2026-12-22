package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.custom.SmartizadorBlock;
import net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity;
import net.smartgo.smartcraft.block.entity.SmartRitual;
import org.joml.Matrix4f;

public class SmartizadorRenderer implements BlockEntityRenderer<SmartizadorBlockEntity> {
    private final BlockRenderDispatcher blocks;
    public SmartizadorRenderer(BlockEntityRendererProvider.Context context) { blocks = context.getBlockRenderDispatcher(); }

    @Override public void render(SmartizadorBlockEntity machine, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        if (!machine.isRitualActive()) { return; }
        float ticks = Math.min(SmartRitual.DURATION, machine.ritualTime(partialTick));
        float progress = ticks / SmartRitual.DURATION;
        double machineHeight = SmartRitual.machineHeight(ticks);
        SmartRitualEffects.observe(machine, ticks);
        pose.pushPose();
        pose.translate(0.5, machineHeight, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(ticks * 1.9F) * progress * 14));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.cos(ticks * 1.5F) * progress * 14));
        pose.translate(-0.5, -0.5, -0.5);
        renderBlock(machine.getBlockState().setValue(SmartizadorBlock.RITUAL, false), pose, buffers, 0xF000F0);
        pose.popPose();

        for (int i = 0; i < 4; i++) {
            float lift = Mth.clamp(ticks / SmartRitual.HEAD_LIFT_END, 0, 1);
            double orbit = SmartRitual.orbitAngle(ticks);
            double startAngle = Math.atan2(SmartRitual.CORNERS[i][1], SmartRitual.CORNERS[i][0]);
            double angle = startAngle + orbit;
            double collapse = Mth.clamp((ticks - SmartRitual.IMPLOSION_START) / (SmartRitual.DURATION - SmartRitual.IMPLOSION_START), 0, 1);
            double radius = Mth.lerp(lift, (float) Math.sqrt(2), 3.0F) * (1 - collapse * 0.7);
            double y = SmartRitual.headHeight(ticks);
            pose.pushPose();
            pose.translate(0.5 + Math.cos(angle) * radius, y, 0.5 + Math.sin(angle) * radius);
            pose.mulPose(Axis.YP.rotationDegrees((float) (-angle * 180 / Math.PI) + Math.max(0, ticks - SmartRitual.MACHINE_LIFT_END) * 5));
            pose.translate(-0.5, -0.5, -0.5);
            renderBlock(machine.ritualHead(i), pose, buffers, 0xF000F0);
            pose.popPose();
        }
        renderSkyLight(machine, pose, buffers, ticks, machineHeight);
        if (ticks > SmartRitual.MACHINE_LIFT_END) { renderRays(pose, buffers, ticks, progress, machineHeight); }
    }

    private void renderBlock(BlockState state, PoseStack pose, MultiBufferSource buffers, int light) {
        blocks.renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
    }

    private static void renderSkyLight(SmartizadorBlockEntity machine, PoseStack pose, MultiBufferSource buffers,
                                       float ticks, double machineHeight) {
        float opening = Mth.clamp(ticks / SmartRitual.HEAD_LIFT_END, 0, 1);
        var level = net.minecraft.client.Minecraft.getInstance().level;
        float cloudHeight = level != null ? level.effects().getCloudHeight() : Float.NaN;
        double sky = Math.max(machineHeight + 64, Float.isNaN(cloudHeight) ? 128 : cloudHeight - 2 - machine.getBlockPos().getY());
        VertexConsumer vertices = buffers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        Matrix4f matrix = pose.last().pose();
        int segments = 64;
        float inner = 5 * opening;
        float outer = 15 * opening;
        for (int i = 0; i < segments; i++) {
            double a = i * Math.PI * 2 / segments;
            double b = (i + 1) * Math.PI * 2 / segments;
            int glow = (int) (190 * opening);
            lightVertex(vertices, matrix, 0, sky, 0, 255, glow);
            lightVertex(vertices, matrix, Math.cos(a) * inner, sky, Math.sin(a) * inner, 245, glow);
            lightVertex(vertices, matrix, Math.cos(b) * inner, sky, Math.sin(b) * inner, 245, glow);
            lightVertex(vertices, matrix, 0, sky, 0, 255, glow);
            lightVertex(vertices, matrix, Math.cos(a) * inner, sky, Math.sin(a) * inner, 245, glow);
            lightVertex(vertices, matrix, Math.cos(a) * outer, sky, Math.sin(a) * outer, 220, 0);
            lightVertex(vertices, matrix, Math.cos(b) * outer, sky, Math.sin(b) * outer, 220, 0);
            lightVertex(vertices, matrix, Math.cos(b) * inner, sky, Math.sin(b) * inner, 245, glow);
        }
        if (ticks >= SmartRitual.MACHINE_LIFT_END) {
            float descent = Mth.clamp((ticks - SmartRitual.MACHINE_LIFT_END) / 16, 0, 1);
            double bottom = Mth.lerp(descent, sky, machineHeight);
            float pulse = 0.93F + 0.07F * Mth.sin(ticks * 0.3F);
            lightColumn(vertices, matrix, bottom, sky, 0.08, 0.4, (int) (230 * pulse));
            lightColumn(vertices, matrix, bottom, sky, 0.22, 0.9, (int) (65 * pulse));
            lightColumn(vertices, matrix, bottom, sky, 0.42, 1.6, (int) (20 * pulse));
        }
        pose.popPose();
    }

    private static void lightColumn(VertexConsumer vertices, Matrix4f matrix, double bottom, double top,
                                    double bottomRadius, double topRadius, int alpha) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            double b = (i + 1) * Math.PI * 2 / 24;
            lightVertex(vertices, matrix, Math.cos(a) * bottomRadius, bottom, Math.sin(a) * bottomRadius, 255, alpha);
            lightVertex(vertices, matrix, Math.cos(a) * topRadius, top, Math.sin(a) * topRadius, 245, alpha);
            lightVertex(vertices, matrix, Math.cos(b) * topRadius, top, Math.sin(b) * topRadius, 245, alpha);
            lightVertex(vertices, matrix, Math.cos(b) * bottomRadius, bottom, Math.sin(b) * bottomRadius, 255, alpha);
            // The column must also be visible when the player stands inside it.
            lightVertex(vertices, matrix, Math.cos(b) * bottomRadius, bottom, Math.sin(b) * bottomRadius, 255, alpha);
            lightVertex(vertices, matrix, Math.cos(b) * topRadius, top, Math.sin(b) * topRadius, 245, alpha);
            lightVertex(vertices, matrix, Math.cos(a) * topRadius, top, Math.sin(a) * topRadius, 245, alpha);
            lightVertex(vertices, matrix, Math.cos(a) * bottomRadius, bottom, Math.sin(a) * bottomRadius, 255, alpha);
        }
    }

    private static void lightVertex(VertexConsumer vertices, Matrix4f matrix, double x, double y, double z, int blue, int alpha) {
        vertices.vertex(matrix, (float) x, (float) y, (float) z).color(255, 250, blue, alpha).endVertex();
    }

    private static void renderRays(PoseStack pose, MultiBufferSource buffers, float ticks, float progress, double machineHeight) {
        RandomSource random = RandomSource.create(432L);
        VertexConsumer vertices = buffers.getBuffer(RenderType.lightning());
        float strength = Mth.clamp((ticks - SmartRitual.MACHINE_LIFT_END) / 200, 0, 1);
        pose.pushPose();
        pose.translate(0.5, machineHeight, 0.5);
        for (int ray = 0; ray < 80; ray++) {
            pose.pushPose();
            pose.mulPose(Axis.XP.rotationDegrees(random.nextFloat() * 360 + ticks * 0.8F));
            pose.mulPose(Axis.YP.rotationDegrees(random.nextFloat() * 360 + ticks));
            pose.mulPose(Axis.ZP.rotationDegrees(random.nextFloat() * 360 + progress * 90));
            Matrix4f matrix = pose.last().pose();
            float length = (18 + random.nextFloat() * 46) * strength;
            float width = (1.0F + random.nextFloat() * 3.5F) * strength;
            int alpha = (int) (255 * strength);
            // Degenerate quad forms a triangular beam, like the dragon death rays.
            vertices.vertex(matrix, 0, 0, 0).color(255, 255, 255, alpha).endVertex();
            vertices.vertex(matrix, -width, length, 0).color(255, 25, 45, 0).endVertex();
            vertices.vertex(matrix, width, length, 0).color(255, 25, 45, 0).endVertex();
            vertices.vertex(matrix, 0, 0, 0).color(255, 255, 255, alpha).endVertex();
            pose.popPose();
        }
        pose.popPose();
    }

    @Override public boolean shouldRenderOffScreen(SmartizadorBlockEntity machine) { return machine.isRitualActive(); }
    @Override public int getViewDistance() { return 128; }
}
