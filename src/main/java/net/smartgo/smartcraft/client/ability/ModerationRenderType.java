package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.RenderType;

/** Transparent magic must depth-test against terrain without hiding later transparent geometry. */
final class ModerationRenderType extends RenderType {
    /** Additive (lightning blending): overlapping layers add up and read as glowing energy. */
    static final RenderType GLOW=create("smartcraft_glow",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,8192,false,true,CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    /** Opaque vertex-coloured geometry with depth (La Pulga's ball). No culling: depth sorts the back faces out. */
    static final RenderType SOLID=create("smartcraft_solid_color",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,4096,false,false,CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));
    static final RenderType SPECTRAL=create("smartcraft_moderation",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,2048,false,true,CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    /** Additive and drawn through blocks: Franco's helmet marks on enemies behind walls. */
    static final RenderType XRAY=create("smartcraft_xray",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,2048,false,true,CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL).setDepthTestState(NO_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    private ModerationRenderType(String name,VertexFormat format,VertexFormat.Mode mode,int size,
            boolean crumbling,boolean sorting,Runnable setup,Runnable clear){super(name,format,mode,size,crumbling,sorting,setup,clear);}
}
