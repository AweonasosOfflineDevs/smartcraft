package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartTerminalBlock;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartLaserFences;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorEight;
import org.joml.Matrix4f;

/** Draws the beams of the Command Centre's corridor, until the terminal at its end is unlocked. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartLaserClient {
    private SmartLaserClient() {}
    private static final double SEEN = 110;

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) { return; }
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        Vec3 eye = event.getCamera().getPosition();
        if (SmartMonumentSectorEight.corridor().getCenter().distanceTo(eye) > SEEN) { return; }
        var terminal = mc.level.getBlockState(SmartMonumentSectorEight.terminal(SmartMonumentSectorEight.LASERS));
        if (!terminal.is(ModBlocks.SMART_TERMINAL.get()) || terminal.getValue(SmartTerminalBlock.LIT)) { return; }
        double time = mc.level.getGameTime() + (mc.isPaused() ? 0 : event.getPartialTick());
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f pose = event.getPoseStack().last().pose();
        for (var beam : SmartLaserFences.beams(time)) {
            Vec3 from = beam.from().subtract(eye), to = beam.to().subtract(eye);
            if (!beam.live()) { bar(buffer, pose, from, to, 0.012, 1, 0.3F, 0.3F, 0.35F); continue; }
            bar(buffer, pose, from, to, 0.11, 1, 0.05F, 0.08F, 0.22F);
            bar(buffer, pose, from, to, 0.055, 1, 0.12F, 0.12F, 0.6F);
            bar(buffer, pose, from, to, 0.02, 1, 0.85F, 0.8F, 1);
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
    /** A square bar from one place to another, both on a line along one of the axes. */
    private static void bar(BufferBuilder buffer, Matrix4f pose, Vec3 from, Vec3 to, double r, float red, float green, float blue, float alpha) {
        Vec3 way = to.subtract(from).normalize(), one = Math.abs(way.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), other = way.cross(one).normalize();
        Vec3[] ring = {one.add(other).scale(r), one.subtract(other).scale(r), one.add(other).scale(-r), other.subtract(one).scale(r)};
        for (int i = 0; i < 4; i++) {
            Vec3 a = ring[i], b = ring[(i + 1) % 4];
            for (Vec3 at : new Vec3[]{from.add(a), from.add(b), to.add(b), to.add(a)}) { buffer.vertex(pose, (float) at.x, (float) at.y, (float) at.z).color(red, green, blue, alpha).endVertex(); }
        }
    }
}
