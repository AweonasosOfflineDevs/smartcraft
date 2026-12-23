package net.smartgo.smartcraft.client;

import java.util.function.Consumer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

/**
 * Sky geometry that stays on the graphics card. The sky used to be worked out again, vertex by vertex, in every frame,
 * and that was over half of what drawing the Smart dimension cost the processor. Now it is built once; what changes from
 * frame to frame is only the matrix and the shader colour (RenderSystem.setShaderColor), which multiplies the vertices'.
 */
final class SmartSkyMesh {
    private VertexBuffer buffer;

    boolean built() { return buffer != null; }

    void build(VertexFormat format, Consumer<BufferBuilder> quads) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, format);
        quads.accept(builder);
        if (buffer == null) { buffer = new VertexBuffer(VertexBuffer.Usage.STATIC); }
        buffer.bind(); buffer.upload(builder.end()); VertexBuffer.unbind();
    }

    /** Draws it exactly where the Tesselator would have, with its vertices transformed by this matrix. */
    void draw(Matrix4f pose, ShaderInstance shader) {
        buffer.bind();
        buffer.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose), RenderSystem.getProjectionMatrix(), shader);
        VertexBuffer.unbind();
    }
}
