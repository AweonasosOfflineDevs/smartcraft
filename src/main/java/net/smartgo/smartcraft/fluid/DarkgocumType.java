package net.smartgo.smartcraft.fluid;

import java.util.function.Consumer;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;
import net.smartgo.smartcraft.SmartCraft;
import org.joml.Vector3f;

public final class DarkgocumType extends FluidType {
    public DarkgocumType(Properties properties) { super(properties); }
    @Override public boolean isVaporizedOnPlacement(net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraftforge.fluids.FluidStack stack) { return false; }
    @Override public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(new IClientFluidTypeExtensions() {
            private final ResourceLocation still = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/darkgocum_still");
            private final ResourceLocation flowing = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/darkgocum_flow");
            @Override public ResourceLocation getStillTexture() { return still; }
            @Override public ResourceLocation getFlowingTexture() { return flowing; }
            // Keep texture colors, with 75% opacity (25% transparency) on both sides.
            @Override public int getTintColor() { return 0xBFFFFFFF; }
            @Override public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level,
                    int distance, float darkness, Vector3f original) {
                return new Vector3f(0.055F, 0.05F, 0.065F);
            }
            @Override public void modifyFogRender(Camera camera, FogRenderer.FogMode mode,
                    float renderDistance, float partialTick, float nearDistance, float farDistance, FogShape shape) {
                // Keep the dark underwater atmosphere without the opaque lava-like wall.
                RenderSystem.setShaderFogStart(2.0F);
                RenderSystem.setShaderFogEnd(16.0F);
                RenderSystem.setShaderFogShape(FogShape.SPHERE);
            }
            @Override public int getTintColor(net.minecraft.world.level.material.FluidState state,
                    net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos pos) {
                return getTintColor();
            }
        });
    }
}
