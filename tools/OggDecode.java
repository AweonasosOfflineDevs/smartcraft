import java.nio.*;
import java.nio.file.*;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Decodes an Ogg Vorbis file with Minecraft's own decoder (LWJGL stb_vorbis) into mono 32-bit float PCM, decimated to
 * about 11 kHz, for tools/convert-exio-songs.cjs. Usage: java -cp <lwjgl jars> tools/OggDecode.java in.ogg out.f32
 * Prints the output sample rate.
 */
public final class OggDecode {
    public static void main(String[] args) throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of(args[0]));
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var channels = stack.mallocInt(1); var rate = stack.mallocInt(1);
            ShortBuffer pcm = STBVorbis.stb_vorbis_decode_memory(data, channels, rate);
            if (pcm == null) throw new IllegalStateException("Not a decodable Ogg Vorbis file: " + args[0]);
            int ch = channels.get(0), sr = rate.get(0), step = Math.max(1, Math.round(sr / 11025F));
            int frames = pcm.remaining() / ch, out = frames / step;
            ByteBuffer result = ByteBuffer.allocate(out * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (int o = 0; o < out; o++) {
                float sum = 0;
                for (int s = 0; s < step; s++) for (int c = 0; c < ch; c++) sum += pcm.get((o * step + s) * ch + c);
                result.putFloat(sum / (step * ch * 32768F));
            }
            Files.write(Path.of(args[1]), result.array());
            MemoryUtil.memFree(pcm);
            System.out.println(sr / (float)step);
        } finally { MemoryUtil.memFree(data); }
    }
}
