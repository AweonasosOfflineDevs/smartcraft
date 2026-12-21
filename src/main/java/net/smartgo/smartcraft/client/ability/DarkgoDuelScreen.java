package net.smartgo.smartcraft.client.ability;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Darkgo's Duelo de Teclas, the target's side: type each word before time runs out. A wrong letter (or space) fails
 * the word and moves on to the next one; finishing a word moves on too. Each answer goes to the server, which judges
 * it; a word not answered in time counts as failed. The world stays visible (Darkgo is right in front) and the game
 * keeps running; Escape does not close it.
 */
public final class DarkgoDuelScreen extends Screen {
    private static final int PENDING = 0, OK = 1, FAILED = 2;
    private final int darkgo, session, total;
    private final String[] words;
    private final int[] result;
    private final String[] answers;
    private final StringBuilder typed = new StringBuilder();
    private int left, index, closeIn = -1, shake, flash;
    private boolean lastOk;

    DarkgoDuelScreen(int darkgo, int session, String[] words, int ticks) {
        super(Component.literal("Duelo de Teclas"));
        this.darkgo = darkgo; this.session = session; this.words = words;
        this.total = Math.max(1, ticks); this.left = this.total;
        this.result = new int[words.length]; this.answers = new String[words.length];
    }
    int session() { return session; }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public void tick() {
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        if (closeIn >= 0) { if (--closeIn < 0) onClose(); return; }
        if (--left <= 0) { left = 0; timeUp(); }
    }
    @Override public boolean charTyped(char c, int modifiers) {
        if (closeIn >= 0 || index >= words.length) return true;
        if (c == ' ') { if (typed.length() > 0) answer(false); return true; }
        if (!Character.isLetterOrDigit(c)) return true;
        typed.append(Character.toLowerCase(c));
        String word = words[index], now = typed.toString();
        if (!word.startsWith(now)) answer(false);
        else if (now.length() == word.length()) answer(true);
        else sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.6F + .1F * now.length());
        return true;
    }
    private void answer(boolean ok) {
        result[index] = ok ? OK : FAILED;
        answers[index] = typed.toString();
        AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.DarkgoWord(darkgo, session, index, answers[index]));
        typed.setLength(0);
        index++;
        lastOk = ok; flash = 5;
        if (ok) sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4F);
        else { sound(SoundEvents.NOTE_BLOCK_BASS.value(), .6F); shake = 6; }
        if (index >= words.length) closeIn = 10;
    }
    private void timeUp() {
        for (int i = index; i < words.length; i++) result[i] = FAILED;
        index = words.length;
        sound(SoundEvents.NOTE_BLOCK_BASS.value(), .5F);
        closeIn = 12;
    }
    /** The server ended the typing (exchange starting or duel cancelled). */
    void serverEnded() {
        if (closeIn < 0) { for (int i = index; i < words.length; i++) result[i] = FAILED; index = words.length; }
        closeIn = Math.min(closeIn < 0 ? 6 : closeIn, 6);
    }
    private int count(int state) { int n = 0; for (int r : result) if (r == state) n++; return n; }
    private float jolt(float partial) { return shake > 0 ? Mth.sin((shake - partial) * 2.4F) * shake * .6F : 0; }
    private void sound(SoundEvent event, float pitch) {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch));
    }

    @Override public void renderBackground(GuiGraphics g) {}
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int cx = width / 2, y = height / 2 + 34;
        g.fillGradient(0, y - 40, width, y - 20, 0x00000000, 0xA0100818);
        g.fill(0, y - 20, width, y + 40, 0xA0100818);
        g.fillGradient(0, y + 40, width, y + 56, 0xA0100818, 0x00000000);
        g.drawCenteredString(font, "§l¡DUELO! §r§7Escribe las palabras", cx, y - 32, 0xD9B8FF);
        // Time bar: white, turning red as it runs out.
        float k = closeIn >= 0 && index >= words.length && left > 0 ? left / (float)total : Mth.clamp((left - partial) / total, 0, 1);
        int bar = 220, bx = cx - bar / 2, by = y - 16;
        g.fill(bx - 1, by - 1, bx + bar + 1, by + 4, 0xFF000000);
        int r = 255, gb = (int)(255 * k);
        g.fill(bx, by, bx + Math.round(bar * k), by + 3, 0xFF000000 | r << 16 | gb << 8 | gb);
        // Only the current word, big; answered, it vanishes and the next one is there at once.
        if (index < words.length) {
            String w = words[index], done = typed.toString(), rest = w.substring(done.length());
            float scale = 3;
            int ww = Math.round(font.width(w) * scale);
            g.pose().pushPose();
            g.pose().translate(cx - ww / 2F + jolt(partial), y - 2, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, done, 0, 0, 0x5CFF7A);
            g.drawString(font, rest, font.width(done), 0, 0xFFFFFF);
            if ((System.currentTimeMillis() / 250) % 2 == 0 && !rest.isEmpty())
                g.fill(font.width(done), 9, font.width(done) + font.width(rest.substring(0, 1)), 10, 0xFFFFFFFF);
            g.pose().popPose();
        } else g.drawCenteredString(font, "§l" + (count(OK) == words.length ? "§a¡Todas!" : "§f" + count(OK) + " / " + words.length), cx, y + 6, 0xFFFFFF);
        // Flash of the last answer around the word, and one dot per word.
        if (flash > 0) {
            int c = (lastOk ? 0x5CFF7A : 0xFF5050) | (int)(0x60 * (flash - partial) / 5) << 24;
            g.fill(cx - 90, y - 6, cx + 90, y + 28, c);
        }
        int dots = words.length * 12;
        for (int i = 0; i < words.length; i++) {
            int dx = cx - dots / 2 + i * 12 + 3;
            int c = result[i] == OK ? 0xFF5CFF7A : result[i] == FAILED ? 0xFFFF5050 : i == index ? 0xFFFFFFFF : 0xFF555555;
            g.fill(dx, y + 31, dx + 6, y + 37, c);
        }
        g.drawCenteredString(font, "§7Fallada = golpe · acertada = bloqueo", cx, y + 42, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partial);
    }
}
