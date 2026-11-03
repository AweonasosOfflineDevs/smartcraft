package net.smartgo.smartcraft.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.entity.SmartRitual;
import net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartRitualEffects {
    private static final long WHITE_HOLD_MS = 800;
    private static final long WHITE_FADE_MS = 1200;
    private static long flashAt;
    private static Vec3 center;
    private static Level observedLevel;
    private static Level skyLevel;
    private static float skyShade;
    private static float previousSkyShade;

    @SubscribeEvent public static void tickSky(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) { return; }
        var level = Minecraft.getInstance().level;
        if (level != skyLevel) {
            skyLevel = level;
            skyShade = previousSkyShade = 0;
        }
        previousSkyShade = skyShade;
        skyShade = Mth.approach(skyShade, level == null ? 0 : SmartRitualAudio.skyOmenStrength(), 0.025F);
    }

    @SubscribeEvent public static void shadeSky(net.minecraftforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) { return; }
        float strength = Mth.lerp(event.getPartialTick(), previousSkyShade, skyShade);
        if (strength < 0.001F || event.getCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) { return; }
        // Draw before terrain: only the celestial background is shaded, never the player's view.
        com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.disableCull();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
        try {
            var buffer = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
            buffer.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                    com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            var matrix = event.getPoseStack().last().pose();
            for (int row = 0; row < 16; row++) {
                for (int col = 0; col < 32; col++) {
                    for (int corner = 0; corner < 4; corner++) {
                        double latitude = -Math.PI / 2 + (row + (corner >= 2 ? 1 : 0)) * Math.PI / 16;
                        double longitude = (col + (corner == 1 || corner == 2 ? 1 : 0)) * Math.PI * 2 / 32;
                        double horizontal = Math.cos(latitude) * 100;
                        float alpha = strength * (0.7F + 0.16F * (float) Math.sin(latitude));
                        buffer.vertex(matrix, (float) (Math.sin(longitude) * horizontal), (float) (Math.sin(latitude) * 100),
                                (float) (Math.cos(longitude) * horizontal)).color(0.025F, 0.02F, 0.045F, alpha).endVertex();
                    }
                }
            }
            com.mojang.blaze3d.vertex.Tesselator.getInstance().end();
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            com.mojang.blaze3d.systems.RenderSystem.enableCull();
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
            com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        }
    }

    public static void observe(SmartizadorBlockEntity machine, float ticks) {
        SmartRitualAudio.observe(machine);
        if (ticks < SmartRitual.DURATION - 12) { return; }
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 position = new Vec3(machine.getBlockPos().getX() + 0.5,
                machine.getBlockPos().getY() + SmartRitual.machineHeight(ticks), machine.getBlockPos().getZ() + 0.5);
        if (minecraft.player == null || minecraft.player.distanceToSqr(position) > 64 * 64) { return; }
        flashAt = Util.getMillis() + (long) ((SmartRitual.DURATION - ticks) * 50);
        center = position;
        observedLevel = machine.getLevel();
    }

    @SubscribeEvent public static void renderFlash(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (center == null || minecraft.level != observedLevel || minecraft.player == null) { return; }
        long offset = Util.getMillis() - flashAt;
        if (offset < -600 || offset > WHITE_HOLD_MS + WHITE_FADE_MS) { return; }
        float alpha = offset < 0 ? 1 + offset / 600.0F
                : offset <= WHITE_HOLD_MS ? 1.0F : 1 - (offset - WHITE_HOLD_MS) / (float) WHITE_FADE_MS;
        float distance = (float) minecraft.player.position().distanceTo(center);
        alpha *= Mth.clamp((64 - distance) / 32, 0, 1);
        int color = ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | 0xFFFFFF;
        event.getGuiGraphics().fill(0, 0, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight(), color);
    }
}
