package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.ability.ExioBalance;
import net.smartgo.smartcraft.ability.ExioSongs;
import net.smartgo.smartcraft.ability.ExioUltimate;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Exio's challenge: the first 3 s of the song as a small osu!-like map. Hit circles with approach circles appear on
 * the beat; click them (mouse buttons or Z/X with the cursor on the circle) when the approach circle closes.
 * Own drawing only (no osu! assets). The pattern comes from the song's tempo and the server's seed.
 */
public final class ExioChallengeScreen extends Screen {
    private static final float FIELD_W = 512, FIELD_H = 384, CIRCLE = 38;
    private static final double LENGTH = ExioBalance.CHALLENGE_TICKS / 20.0;
    private static final class Note {
        final double time; final float x, y; final int number;
        int result = -1; double judgedAt;
        Note(double time, float x, float y, int number) { this.time = time; this.x = x; this.y = y; this.number = number; }
        boolean judged() { return result >= 0; }
    }
    private final ExioSongs.Song song;
    private final List<Note> notes = new ArrayList<>();
    private final long start = System.nanoTime();
    private int combo, maxCombo, misses, great, good;
    private boolean sent; private double sentAt; private int verdict = -1; // 1 pass, 0 fail
    private float scale, ox, oy;

    ExioChallengeScreen(ExioSongs.Song song, long seed) {
        super(Component.literal("Exio"));
        this.song = song;
        Random rnd = new Random(seed);
        double step = song.beat();
        while (step < .28) step *= 2;
        while (step > .62) step /= 2;
        double t = song.firstBeat();
        while (t < ExioBalance.FIRST_NOTE) t += step;
        float x = 256 + (rnd.nextFloat() - .5F) * 160, y = 192 + (rnd.nextFloat() - .5F) * 100, angle = rnd.nextFloat() * Mth.TWO_PI;
        int n = 1;
        for (; t <= LENGTH - .12 && notes.size() < 9; t += step) {
            notes.add(new Note(t, x, y, n++));
            angle += (rnd.nextFloat() - .5F) * 2.4F;
            float dist = 80 + rnd.nextFloat() * 60;
            x += Mth.cos(angle) * dist; y += Mth.sin(angle) * dist;
            // Bounce off the playfield edges.
            if (x < 50 || x > FIELD_W - 50) { angle = Mth.PI - angle; x = Mth.clamp(x, 50, FIELD_W - 50); }
            if (y < 50 || y > FIELD_H - 50) { angle = -angle; y = Mth.clamp(y, 50, FIELD_H - 50); }
        }
    }
    private double now() { return (System.nanoTime() - start) / 1.0E9; }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void init() {
        scale = Math.min(width * .78F / FIELD_W, height * .74F / FIELD_H);
        ox = (width - FIELD_W * scale) / 2; oy = (height - FIELD_H * scale) / 2 + 6;
    }
    private float sx(float x) { return ox + x * scale; }
    private float sy(float y) { return oy + y * scale; }

    // ------------------------------------------------------------------ input
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 || button == 1) hit(mx, my);
        return true;
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_X) {
            double mx = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
            double my = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
            hit(mx, my); return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    private void hit(double mx, double my) {
        if (sent) return;
        double now = now();
        Note next = null;
        for (Note n : notes) if (!n.judged()) { next = n; break; }
        if (next == null || now < next.time - ExioBalance.APPROACH) return;
        float r = CIRCLE * scale;
        if (Mth.square(mx - sx(next.x)) + Mth.square(my - sy(next.y)) > r * r) return; // clicking empty space does nothing
        double diff = Math.abs(now - next.time);
        if (now < next.time - ExioBalance.WINDOW_MISS) return; // far too early: ignored, like osu!'s note lock
        if (diff <= ExioBalance.WINDOW_300) judge(next, 300, now);
        else if (diff <= ExioBalance.WINDOW_100) judge(next, 100, now);
        else judge(next, 0, now);
    }
    private void judge(Note n, int result, double now) {
        n.result = result; n.judgedAt = now;
        if (result > 0) {
            combo++; maxCombo = Math.max(maxCombo, combo);
            if (result == 300) great++; else good++;
            AbilityClient.sound(SoundEvents.NOTE_BLOCK_HAT, .55F, result == 300 ? 1.4F : 1.1F);
        } else {
            misses++;
            if (combo >= 2) AbilityClient.sound(SoundEvents.NOTE_BLOCK_BASS, .6F, .6F);
            combo = 0;
        }
    }
    private void update() {
        double now = now();
        for (Note n : notes) if (!n.judged() && now > n.time + ExioBalance.WINDOW_MISS) judge(n, 0, now);
        boolean done = notes.stream().allMatch(Note::judged) && now >= LENGTH;
        if (done && !sent) {
            sent = true; sentAt = now;
            boolean pass = misses <= ExioBalance.CHALLENGE_MAX_MISSES;
            verdict = pass ? 1 : 0;
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.ExioChallenge(pass, misses));
            AbilityClient.sound(pass ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, .6F, pass ? 1.6F : 1F);
        }
        if (sent && now - sentAt > .8) onClose();
    }
    /** The server ended the challenge (fail, timeout, death...). */
    void serverEnded(int reason) {
        if (!sent) { sent = true; sentAt = now(); verdict = 0; }
        if (reason != ExioUltimate.END_FAILED) onClose();
    }
    @Override public void onClose() {
        if (!sent) { sent = true; AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.ExioChallenge(false, 99)); }
        minecraft.setScreen(null);
    }

    // ------------------------------------------------------------------ drawing
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        update();
        double now = now();
        g.fill(0, 0, width, height, 0xC0060A12);
        // Playfield frame.
        int fx0 = (int)sx(0), fy0 = (int)sy(0), fx1 = (int)sx(FIELD_W), fy1 = (int)sy(FIELD_H);
        g.fill(fx0, fy0, fx1, fy1, 0x22FFFFFF);
        g.renderOutline(fx0 - 1, fy0 - 1, fx1 - fx0 + 2, fy1 - fy0 + 2, 0x40FFFFFF);
        // Notes: later ones underneath.
        float r = CIRCLE * scale;
        for (int i = notes.size() - 1; i >= 0; i--) {
            Note n = notes.get(i);
            float cx = sx(n.x), cy = sy(n.y);
            if (n.judged()) {
                double t = now - n.judgedAt;
                if (t > .5) continue;
                float k = (float)(t / .5), fade = 1 - k;
                if (n.result > 0) ring(g, cx, cy, r * (1 + .4F * k), r * (1 + .4F * k) + 3, ModerationUi.alpha(ExioClient.WHITE, .7F * fade));
                String label = n.result == 300 ? "300" : n.result == 100 ? "100" : "✕";
                int color = n.result == 300 ? ExioClient.CYAN : n.result == 100 ? 0x7CF07C : 0xFF4D5E;
                g.pose().pushPose(); g.pose().translate(cx, cy - 4 - 10 * k, 0); g.pose().scale(1.6F, 1.6F, 1);
                g.drawString(font, label, -font.width(label) / 2, -4, ModerationUi.alpha(color, fade), true);
                g.pose().popPose();
                continue;
            }
            double until = n.time - now;
            if (until > ExioBalance.APPROACH) continue;
            float appear = Mth.clamp((float)((ExioBalance.APPROACH - until) / .18), 0, 1);
            float late = until < 0 ? 1 - Mth.clamp((float)(-until / ExioBalance.WINDOW_MISS), 0, 1) : 1;
            float alpha = appear * late;
            disc(g, cx, cy, r, ModerationUi.alpha(0x1E7FA8, .92F * alpha));
            ring(g, cx, cy, r - 3 * scale, r, ModerationUi.alpha(ExioClient.WHITE, alpha));
            String num = String.valueOf(n.number);
            g.pose().pushPose(); g.pose().translate(cx, cy, 0); g.pose().scale(1.5F, 1.5F, 1);
            g.drawString(font, num, -font.width(num) / 2, -4, ModerationUi.alpha(ExioClient.WHITE, alpha), true);
            g.pose().popPose();
            if (until > 0) {
                float ar = r * (1 + 2.6F * (float)(until / ExioBalance.APPROACH));
                ring(g, cx, cy, ar - 2.2F, ar, ModerationUi.alpha(ExioClient.CYAN, .9F * appear));
            }
        }
        // Top: song and progress.
        String title = "♪ " + song.name();
        g.drawString(font, title, fx0, fy0 - 22, 0xFFFFFFFF, true);
        String acc = String.format(Locale.ROOT, "%d × 300   %d × 100   %d ✕", great, good, misses);
        g.drawString(font, acc, fx1 - font.width(acc), fy0 - 22, 0xFFD8E8F0, true);
        float progress = (float)Mth.clamp(now / LENGTH, 0, 1);
        g.fill(fx0, fy0 - 10, fx1, fy0 - 6, 0x50FFFFFF);
        g.fill(fx0, fy0 - 10, fx0 + (int)((fx1 - fx0) * progress), fy0 - 6, 0xFF000000 | ExioClient.CYAN);
        // Bottom: combo and the rule.
        g.pose().pushPose(); g.pose().translate(fx0, fy1 + 6, 0); g.pose().scale(2, 2, 1);
        g.drawString(font, combo + "x", 0, 0, 0xFFFFFFFF, true);
        g.pose().popPose();
        String hint = "Clic o Z/X sobre los círculos · máx. " + ExioBalance.CHALLENGE_MAX_MISSES + " fallo";
        g.drawString(font, hint, fx1 - font.width(hint), fy1 + 10, 0xFF9CA8B0, false);
        if (verdict >= 0) {
            String text = verdict == 1 ? "¡DUELO ACEPTADO!" : "FALLASTE";
            g.pose().pushPose(); g.pose().translate(width / 2F, height / 2F - 10, 0); g.pose().scale(3, 3, 1);
            g.drawString(font, text, -font.width(text) / 2, 0, verdict == 1 ? 0xFF000000 | ExioClient.CYAN : 0xFFFF4D5E, true);
            g.pose().popPose();
        }
        // Cursor.
        disc(g, mouseX, mouseY, 5, 0xFFFFE27A);
        ring(g, mouseX, mouseY, 6, 8, 0x80FFFFFF);
    }

    /** Filled circle / ring with the GUI's own matrix (flushes the batched GUI geometry first to keep the order). */
    private static void disc(GuiGraphics g, float cx, float cy, float r, int argb) { ring(g, cx, cy, 0, r, argb); }
    private static void ring(GuiGraphics g, float cx, float cy, float r0, float r1, int argb) {
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int a = argb >>> 24, red = argb >> 16 & 255, green = argb >> 8 & 255, blue = argb & 255;
        int segments = Math.max(24, (int)(r1 * .9F));
        for (int i = 0; i <= segments; i++) {
            float angle = i * Mth.TWO_PI / segments, c = Mth.cos(angle), s = Mth.sin(angle);
            b.vertex(m, cx + c * r1, cy + s * r1, 0).color(red, green, blue, a).endVertex();
            b.vertex(m, cx + c * r0, cy + s * r0, 0).color(red, green, blue, a).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.disableBlend();
    }
}
