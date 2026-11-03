package net.smartgo.smartcraft.fluid;

import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;
import net.smartgo.smartcraft.SmartCraft;
import org.joml.Vector3f;

public final class SmartWaterType extends FluidType {
    // New still frames are opaque; flow frames already contain alpha 189/255.
    private static final int STILL_TINT = 0x4DFFF0F6; // 77/255: ~30% final opacity.
    private static final int FLOW_TINT = 0x67FFF0F6;  // 103/255 * 189/255: ~30% final opacity.
    public SmartWaterType(Properties properties) { super(properties); }

    @Override public boolean isVaporizedOnPlacement(net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraftforge.fluids.FluidStack stack) {
        return false; // This dimensional water remains liquid in the warm Smart dimension.
    }

    @Override public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(new IClientFluidTypeExtensions() {
            private final ResourceLocation still = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/smart_water_still");
            private final ResourceLocation flowing = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/smart_water_flow");
            @Override public ResourceLocation getStillTexture() {
                return still;
            }
            @Override public ResourceLocation getFlowingTexture() {
                return flowing;
            }
            @Override public int getTintColor() { return ModFluids.USE_SHORE_WATER_GRADIENT ? SmartWaterColor.CORE : STILL_TINT; }
            @Override public int getTintColor(net.minecraft.world.level.material.FluidState state,
                    net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos pos) {
                if (ModFluids.USE_SHORE_WATER_GRADIENT) { return SmartWaterColor.color(level, pos); }
                if (!state.isSource()) { return FLOW_TINT; }
                // A source with horizontal current is drawn using the flow sprite too.
                var current = state.getFlow(level, pos);
                return Math.abs(current.x) + Math.abs(current.z) > 0.00001 ? FLOW_TINT : STILL_TINT;
            }
            @Override public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level,
                    int distance, float darkness, Vector3f original) {
                return new Vector3f(0.26F, 0.16F, 0.21F);
            }
        });
    }
}
