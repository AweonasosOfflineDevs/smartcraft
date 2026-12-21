package net.smartgo.smartcraft.client.matias;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.smartgo.smartcraft.ability.matias.MatiasCatalog;
import net.smartgo.smartcraft.ability.matias.MatiasNetwork.Kind;
import net.smartgo.smartcraft.client.ability.AbilityClient;
import net.smartgo.smartcraft.client.ability.CharacterIcons;
import net.smartgo.smartcraft.client.ability.ModerationUi;

/**
 * Matiasmanco's encyclopedia (N). It opens like a book: the cover swings open and a few pages turn, then the spread
 * shows. Habilidades (helmet): stolen abilities crisp and permanent, observed ones grey with the time they have left
 * (they vanish when it runs out); the right page shows the chosen one and lets him pick it for the ultimate.
 * Criaturas (pants): the Archivo viviente; unknown sections read «No identificado». Without a piece its tab is hidden.
 *
 * <p>Atlas textures/gui/matias_encyclopedia.png: spread (0,0) 400x250, closed cover (0,256) 200x250, loose page
 * (208,256) 186x226, slot frame (400,0) 24, arrows (430,0)/(444,0) 12x14, check (460,0) and clock (472,0) 10,
 * diamond (484,0) 9, emblem (400,32) 24.
 */
public final class MatiasEncyclopediaScreen extends Screen {
    private static final int W = 400, H = 250, OPEN = 22, ROWS = 5;
    private static final int INK = 0xFF3B2A1A, INK_SOFT = 0xFF7A6240, PURPLE = 0xFF5B2A86, PURPLE_DARK = 0xFF3A1A5C, GREY = 0xFF8A8580, WHITE = 0xFFFFFFFF;
    private final boolean abilitiesTab, creaturesTab;
    private int tab, page, rightScroll, ticks;
    private String chosen = "";
    private float ox, oy, s = 1;
    private record Hit(float x0, float y0, float x1, float y1, Runnable action) {}
    private final List<Hit> hits = new ArrayList<>();
    private static final Map<EntityType<?>, LivingEntity> MODELS = new HashMap<>();

    public MatiasEncyclopediaScreen(boolean abilities, boolean creatures) {
        super(Component.literal("Offlinepedia"));
        abilitiesTab = abilities; creaturesTab = creatures;
        tab = abilities ? 0 : 1;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        ticks++;
        if (ticks == 3 || ticks == 10 || ticks == 14 || ticks == 18) AbilityClient.sound(SoundEvents.BOOK_PAGE_TURN, .6F, .9F + ticks * .02F);
    }

    // ================================================================== frame
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        s = Math.min(1, Math.min((width - 16) / (float) W, (height - 34) / (float) H));
        ox = (width - W * s) / 2; oy = (height - H * s) / 2 + 8 * s;
        float mx = (mouseX - ox) / s, my = (mouseY - oy) / s;
        hits.clear();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(ox, oy, 0);
        pose.scale(s, s, 1);
        float t = ticks + partial;
        if (t < OPEN) opening(g, t);
        else {
            tabs(g);
            g.blit(MatiasClient.GUI, 0, 0, 0, 0, W, H, 512, 512);
            if (tab == 0) abilities(g, mx, my); else creatures(g, mx, my);
            float fade = 1 - (t - OPEN) / 5F;
            if (fade > 0) { int a = (int) (fade * 255) << 24; g.fill(10, 8, 198, 238, a | 0xEADBB6); g.fill(202, 8, 390, 238, a | 0xEADBB6); }
        }
        pose.popPose();
    }
    /** The cover swings open around the spine, then three pages turn from right to left. */
    private void opening(GuiGraphics g, float t) {
        float cover = Mth.clamp(t / 8F, 0, 1);
        if (cover < 1) {
            float angle = cover * Mth.PI;
            float c = Mth.cos(angle);
            // the right page waits under the cover
            g.blit(MatiasClient.GUI, 200, 0, 200, 0, 200, H, 512, 512);
            if (c > 0) {
                int w = Math.max(1, (int) (200 * c));
                g.blit(MatiasClient.GUI, 200, 0, w, H, 0, 256, 200, 250, 512, 512);
                g.fill(200, 0, 200 + w, H, (int) ((1 - c) * 120) << 24);
            } else {
                int w = Math.max(1, (int) (200 * -c));
                g.blit(MatiasClient.GUI, 200 - w, 0, w, H, 0, 0, 200, H, 512, 512);
                g.fill(200 - w, 0, 200, H, (int) ((1 + c) * 120) << 24);
            }
            return;
        }
        g.blit(MatiasClient.GUI, 0, 0, 0, 0, W, H, 512, 512);
        float flip = (t - 8) / 4F;
        if (flip >= 3) return;
        float angle = Mth.frac(flip) * Mth.PI, c = Mth.cos(angle);
        int w = Math.max(1, (int) (186 * Math.abs(c)));
        int shade = (int) ((1 - Math.abs(c)) * 90) << 24;
        if (c > 0) { g.blit(MatiasClient.GUI, 202, 8, w, 226, 208, 256, 186, 226, 512, 512); g.fill(202, 8, 202 + w, 234, shade); }
        else { g.blit(MatiasClient.GUI, 198 - w, 8, w, 226, 208, 256, 186, 226, 512, 512); g.fill(198 - w, 8, 198, 234, shade); }
    }
    private void tabs(GuiGraphics g) {
        if (!(abilitiesTab && creaturesTab)) return;
        tab(g, 16, "Habilidades", 0, 0xFF5D3790);
        tab(g, 100, "Criaturas", 1, 0xFF3E6B3A);
    }
    private void tab(GuiGraphics g, int x, String text, int index, int color) {
        int w = font.width(text) + 14, y = index == tab ? -15 : -12;
        g.fill(x, y, x + w, 2, index == tab ? color : (color & 0xFFFFFF) | 0xAA000000);
        g.fill(x, y, x + w, y + 1, 0xFF1B0C2D);
        g.drawString(font, text, x + 7, y + 4, index == tab ? WHITE : 0xFFCFC2E0, false);
        hit(x, y, x + w, 2, () -> { if (tab != index) { tab = index; page = 0; rightScroll = 0; chosen = ""; click(); } });
    }

    // ================================================================== Habilidades
    private record Entry(CompoundTag meta, boolean temporary) { String id() { return meta.getString("id"); } }
    private List<Entry> abilityEntries() {
        // First the ones he is learning (grey, about to fade; never one he already stole), then the stolen ones.
        List<Entry> list = new ArrayList<>();
        var observed = MatiasClient.data.getCompound("observed");
        long now = MatiasClient.now();
        List<String> keys = new ArrayList<>(observed.getAllKeys());
        keys.sort(Comparator.comparingLong(k -> -observed.getCompound(k).getLong("end")));
        for (String k : keys) {
            var o = observed.getCompound(k);
            if (o.getLong("end") > now && MatiasClient.stolen(k) == null) list.add(new Entry(o, true));
        }
        for (Tag t : MatiasClient.data.getList("stolen", Tag.TAG_COMPOUND)) list.add(new Entry((CompoundTag) t, false));
        return list;
    }
    private void abilities(GuiGraphics g, float mx, float my) {
        var entries = abilityEntries();
        int permanent = (int) entries.stream().filter(e -> !e.temporary).count();
        header(g, "Habilidades registradas (" + permanent + "/∞)");
        if (entries.isEmpty()) {
            wrap(g, "Aún no hay nada. Con el casco, cada habilidad que veas usar queda aquí 1 minuto (gris); golpea a su dueño con el libro (J) para que sea permanente.", 24, 76, 162, INK_SOFT, .85F);
            emptyRight(g, "Ninguna habilidad");
            return;
        }
        if (chosen.isEmpty() || entries.stream().noneMatch(e -> e.id().equals(chosen))) chosen = entries.get(0).id();
        list(g, entries.size(), i -> {
            var e = entries.get(i);
            long left = e.meta.getLong("end") - MatiasClient.now();
            return new Row(e.id(), MatiasClient.name(e.meta.getString("name")).getString(), origin(e.id()), e.temporary, e.temporary ? MatiasClient.time(left) : null,
                    e.id().equals(MatiasClient.data.getString("active")));
        }, mx, my);
        var e = entries.stream().filter(x -> x.id().equals(chosen)).findFirst().orElse(entries.get(0));
        // ---- right page
        banner(g, MatiasClient.name(e.meta.getString("name")).getString(), e.temporary);
        picture(g, e.id(), e.temporary);
        // scrollable sheet between the picture and the action box
        int top = 106, bottom = 211, ink = e.temporary ? GREY : INK;
        g.enableScissor(sx(202), sy(top), sx(390), sy(bottom));
        int y = top + 2 - rightScroll;
        y = ribbon(g, "Descripción", y, e.temporary);
        y = wrap(g, text(e.meta, "desc"), 216, y, 166, ink, .85F) + 3;
        y = ribbon(g, "Información", y, e.temporary);
        y = bulletWrap(g, "Origen: " + origin(e.id()), y, ink);
        y = bulletWrap(g, "Tipo: " + text(e.meta, "type"), y, ink);
        y = bulletWrap(g, "Efecto: " + text(e.meta, "effect"), y, ink);
        y = bulletWrap(g, "Alcance: " + text(e.meta, "range"), y, ink);
        y += 3;
        y = ribbon(g, "Estado", y, e.temporary);
        boolean open = MatiasClient.bookOpen() && MatiasClient.data.getString("ultId").equals(e.id());
        if (e.temporary) {
            g.blit(MatiasClient.GUI, 216, y, 472, 0, 10, 10, 512, 512);
            y = wrap(g, "Observada · se borra en " + MatiasClient.time(e.meta.getLong("end") - MatiasClient.now()), 230, y + 1, 152, GREY, .85F);
        } else {
            g.blit(MatiasClient.GUI, 216, y, 460, 0, 10, 10, 512, 512);
            y = wrap(g, "Robada permanentemente", 230, y + 1, 152, INK, .85F);
        }
        // With the book open: this ability's own recharge.
        long recharge = MatiasClient.data.getCompound("recharge").getLong(e.id()) - MatiasClient.now();
        if (MatiasClient.bookOpen() && recharge > 0) y = wrap(g, "En recarga · " + (recharge + 19) / 20 + " s", 230, y + 2, 152, GREY, .85F);
        else if (MatiasClient.bookOpen()) y = wrap(g, "Disponible", 230, y + 2, 152, PURPLE_DARK, .85F);
        y += 2;
        g.disableScissor();
        scrollbar(g, y, top, bottom);
        // ---- the action box
        boolean selected = e.id().equals(MatiasClient.data.getString("active"));
        String hint = open ? "En el libro: toca J para usarla · mantén J para cerrar el libro"
                : MatiasClient.bookOpen() ? "Clic: pasar el libro a esta y usarla con J"
                : selected ? (e.temporary ? "Elegida: golpea a su dueño con el libro (J) para robarla antes de que se borre" : "Elegida para la definitiva · mantén J 2 s para abrir el libro")
                : e.temporary ? "Clic: elegirla para robarla (luego golpea a su dueño con el libro)"
                : "Clic aquí: elegirla para la definitiva";
        int bx0 = 214, by0 = 214, bx1 = 386, by1 = 234;
        boolean hover = !selected && mx >= bx0 && mx < bx1 && my >= by0 && my < by1;
        g.fill(bx0, by0, bx1, by1, hover ? 0xFF8E64C8 : e.temporary ? 0xFF9C978F : PURPLE);
        g.fill(bx0 + 1, by0 + 1, bx1 - 1, by1 - 1, selected ? (e.temporary ? 0xFFE4E0D9 : 0xFFE3D2F7) : hover ? 0xFFE9DCF9 : e.temporary ? 0xFFD8D3CB : 0xFFD9C3F2);
        // shrink the text until it fits in two lines, so every word stays inside the box
        float scale = .8F;
        var lines = font.split(Component.literal(hint), (int) ((bx1 - bx0 - 8) / scale));
        while (lines.size() > 2 && scale > .55F) {
            scale -= .05F;
            lines = font.split(Component.literal(hint), (int) ((bx1 - bx0 - 8) / scale));
        }
        float lineH = 9 * scale;
        float ty = (by0 + by1) / 2F - (lines.size() * lineH - scale) / 2F;
        for (var line : lines) { centered(g, line, (bx0 + bx1) / 2F, ty, e.temporary ? GREY : PURPLE_DARK, scale); ty += lineH; }
        if (!selected) hit(bx0, by0, bx1, by1, () -> { MatiasClient.send(Kind.SELECT, e.id()); click(); });
    }

    // ================================================================== Criaturas
    private void creatures(GuiGraphics g, float mx, float my) {
        var catalog = MatiasClient.data.getCompound("catalog");
        header(g, "Criaturas registradas (" + catalog.size() + ")");
        if (catalog.isEmpty()) {
            wrap(g, "Ninguna todavía. Con los pantalones puestos, cada criatura nueva que veas queda registrada aquí.", 24, 76, 162, INK_SOFT, .85F);
            emptyRight(g, "Archivo vacío");
            return;
        }
        List<String> ids = new ArrayList<>(catalog.getAllKeys());
        ids.sort((a, b) -> MatiasClient.name(catalog.getCompound(a).getString("name")).getString().compareToIgnoreCase(MatiasClient.name(catalog.getCompound(b).getString("name")).getString()));
        if (chosen.isEmpty() || !catalog.contains(chosen)) chosen = ids.get(0);
        list(g, ids.size(), i -> new Row(ids.get(i), MatiasClient.name(catalog.getCompound(ids.get(i)).getString("name")).getString(),
                modName(catalog.getCompound(ids.get(i)).getString("mod")), false, null, false), mx, my);
        var e = catalog.getCompound(chosen);
        banner(g, MatiasClient.name(e.getString("name")).getString(), false);
        picture(g, chosen, false);
        // scrollable sheet under the picture
        int top = 106, bottom = 236;
        g.enableScissor(sx(202), sy(top), sx(390), sy(bottom));
        int y = top + 2 - rightScroll;
        String stats = e.getString("stats");
        y = wrap(g, stats.isEmpty() ? "Estadísticas: no identificado" : stats, 216, y, 168, INK_SOFT, .8F) + 3;
        String[] titles = {"Resistencias", "Debilidades", "Comportamiento", "Características", "Habilidad robable", "Consejos"};
        for (int i = 0; i < MatiasCatalog.SECTIONS.size(); i++) {
            y = ribbon(g, titles[i], y, false);
            var list = e.getList(MatiasCatalog.SECTIONS.get(i), Tag.TAG_STRING);
            if (list.isEmpty()) { text(g, "No identificado", 222, y, GREY, .85F); y += 9; }
            for (Tag t : list) y = bulletWrap(g, t.getAsString(), y, INK);
            y += 3;
        }
        g.disableScissor();
        scrollbar(g, y, top, bottom);
    }
    private int rightMax;
    /** Records how far the right sheet can scroll (y = where its content ended) and draws the bar when it overflows. */
    private void scrollbar(GuiGraphics g, int y, int top, int bottom) {
        int content = y + rightScroll - top;
        rightMax = Math.max(0, content - (bottom - top));
        rightScroll = Mth.clamp(rightScroll, 0, rightMax);
        if (rightMax > 0) {
            int barH = Math.max(12, (bottom - top) * (bottom - top) / Math.max(1, content));
            int barY = top + (int) ((bottom - top - barH) * (rightScroll / (float) rightMax));
            g.fill(386, top, 388, bottom, 0x30000000);
            g.fill(386, barY, 388, barY + barH, 0xFF7A4FC0);
        }
    }

    // ================================================================== shared pieces
    private record Row(String id, String name, String sub, boolean grey, String timer, boolean star) {}
    private void header(GuiGraphics g, String section) {
        g.blit(MatiasClient.GUI, 22, 14, 400, 32, 24, 24, 512, 512);
        text(g, "Offlinepedia de Matiasmanco", 50, 17, INK, .9F);
        text(g, "§oConocimiento es poder...", 50, 29, PURPLE, .8F);
        g.fill(24, 45, 103, 46, 0xFF9C8458); g.fill(114, 45, 186, 46, 0xFF9C8458);
        g.blit(MatiasClient.GUI, 104, 41, 484, 0, 9, 9, 512, 512);
        g.fill(22, 52, 188, 65, 0xFF6A5539);
        g.fill(23, 53, 187, 64, 0xFF8B7350);
        text(g, section, 27, 55, 0xFFF4E9D2, .85F);
    }
    private void list(GuiGraphics g, int count, java.util.function.IntFunction<Row> row, float mx, float my) {
        int pages = Math.max(1, (count + ROWS - 1) / ROWS);
        page = Mth.clamp(page, 0, pages - 1);
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i;
            if (index >= count) break;
            var r = row.apply(index);
            int x0 = 22, y0 = 69 + i * 29, x1 = 188, y1 = y0 + 27;
            boolean on = r.id.equals(chosen), hover = mx >= x0 && mx < x1 && my >= y0 && my < y1;
            int border = r.grey ? 0xFFA8A39B : on ? 0xFF7B4FB8 : 0xFFB39B6E, fill = r.grey ? (on ? 0xFFDAD6CF : 0xFFCFCBC4) : on ? 0xFFD4BDEE : hover ? 0xFFE3D3B0 : 0xFFDCCA9F;
            g.fill(x0, y0, x1, y1, border);
            g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
            if (on && !r.grey) g.fill(x0, y0, x0 + 2, y1, 0xFF7B4FB8);
            g.blit(MatiasClient.GUI, x0 + 2, y0 + 2, 400, 0, 23, 23, 512, 512);
            icon(g, r.id, x0 + 5, y0 + 5);
            if (r.grey) g.fill(x0 + 3, y0 + 3, x0 + 24, y0 + 24, 0x99C8C4BE);
            text(g, font.plainSubstrByWidth(r.name, (int) ((x1 - x0 - 34 - (r.timer != null ? 22 : 0)) / .95F)), x0 + 29, y0 + 5, r.grey ? GREY : INK, .95F);
            text(g, font.plainSubstrByWidth(r.sub, (int) ((x1 - x0 - 34) / .8F)), x0 + 29, y0 + 16, r.grey ? 0xFFA09B94 : INK_SOFT, .8F);
            if (r.timer != null) text(g, r.timer, x1 - 24, y0 + 6, GREY, .8F);
            if (r.star) text(g, "★", x1 - 10, y0 + 15, 0xFFB07CFF, 1);
            hit(x0, y0, x1, y1, () -> { if (!chosen.equals(r.id)) { chosen = r.id; rightScroll = 0; click(); } });
        }
        // pagination
        int y = 216;
        boolean prev = page > 0, next = page < pages - 1;
        g.blit(MatiasClient.GUI, 66, y, 430, 0, 12, 14, 512, 512);
        g.blit(MatiasClient.GUI, 132, y, 444, 0, 12, 14, 512, 512);
        if (!prev) g.fill(66, y, 78, y + 14, 0x99EADBB6);
        if (!next) g.fill(132, y, 144, y + 14, 0x99EADBB6);
        centered(g, Component.literal((page + 1) + " / " + pages).getVisualOrderText(), 105, y + 4, INK, 1);
        if (prev) hit(62, y - 2, 82, y + 16, () -> { page--; click(); });
        if (next) hit(128, y - 2, 148, y + 16, () -> { page++; click(); });
    }
    private void banner(GuiGraphics g, String name, boolean grey) {
        g.fill(214, 13, 386, 31, grey ? 0xFF6E6A66 : 0xFF2A1240);
        g.fill(215, 14, 385, 30, grey ? 0xFF9A958F : 0xFF5D3790);
        g.fill(215, 14, 385, 15, grey ? 0xFFB5B0AA : 0xFF8A5CC8);
        centered(g, Component.literal(font.plainSubstrByWidth(name, 160)).getVisualOrderText(), 300, 18, WHITE, 1);
    }
    /** The creature itself, in a dark frame; characters get their card icon. */
    private void picture(GuiGraphics g, String id, boolean grey) {
        int x0 = 216, y0 = 34, x1 = 384, y1 = 102;
        g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xFF6B4A2A);
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFFB08A50);
        g.fillGradient(x0, y0, x1, y1, grey ? 0xFF3A3836 : 0xFF140A24, grey ? 0xFF5A5652 : 0xFF46246E);
        var r = new Random(id.hashCode());
        for (int i = 0; i < 18; i++) {
            int px = x0 + 2 + r.nextInt(x1 - x0 - 4), py = y0 + 2 + r.nextInt(y1 - y0 - 4);
            float tw = .5F + .5F * Mth.sin((ticks + i * 7) * .15F);
            g.fill(px, py, px + 1, py + 1, ((int) (tw * 200) << 24) | (grey ? 0xD0D0D0 : 0xE6C8FF));
        }
        g.enableScissor(sx(x0), sy(y0), sx(x1), sy(y1));
        if (id.startsWith("player:")) bigIcon(g, id, (x0 + x1) / 2 - 24, (y0 + y1) / 2 - 24);
        else {
            var model = model(id);
            if (model != null) {
                float size = Math.max(model.getBbHeight(), model.getBbWidth() * 0.9F);
                int scale = Mth.clamp((int) (54 / size), 3, 34);
                float mx = (float) (Minecraft.getInstance().mouseHandler.xpos() * width / Minecraft.getInstance().getWindow().getScreenWidth() - ox) / s;
                float my = (float) (Minecraft.getInstance().mouseHandler.ypos() * height / Minecraft.getInstance().getWindow().getScreenHeight() - oy) / s;
                try { InventoryScreen.renderEntityInInventoryFollowsMouse(g, (x0 + x1) / 2, y1 - 6, scale, (x0 + x1) / 2F - mx, y1 - 40 - my, model); }
                catch (RuntimeException ignored) {}
            } else g.renderItem(new ItemStack(Items.BOOK), (x0 + x1) / 2 - 8, (y0 + y1) / 2 - 8);
        }
        g.disableScissor();
        if (grey) g.fill(x0, y0, x1, y1, 0x66A09B94);
    }
    private void emptyRight(GuiGraphics g, String title) {
        banner(g, title, true);
        g.blit(MatiasClient.GUI, 276, 90, 0, 256, 48, 60, 200, 250, 512, 512);
    }
    private int ribbon(GuiGraphics g, String title, int y, boolean grey) {
        int w = font.width(title) + 12, color = grey ? 0xFF8A8580 : 0xFF4B2A78;
        g.fill(214, y, 214 + w, y + 11, color);
        for (int i = 0; i < 6; i++) g.fill(214 + w + i, y + i / 2, 214 + w + i + 1, y + 11 - i / 2, color);
        g.fill(214 + w + 8, y + 10, 386, y + 11, grey ? 0x40000000 : 0x404B2A78);
        g.drawString(font, title, 218, y + 2, WHITE, false);
        return y + 14;
    }
    private int bulletWrap(GuiGraphics g, String line, int y, int color) {
        g.blit(MatiasClient.GUI, 217, y, 4, 4, 484, 0, 9, 9, 512, 512);
        return wrap(g, line, 225, y, 158, color, .85F);
    }
    private static String text(CompoundTag meta, String key) { var v = meta.getString(key); return v.isEmpty() ? "No identificado" : v; }

    // ================================================================== icons and names
    private void icon(GuiGraphics g, String id, int x, int y) {
        if (id.startsWith("player:")) { smallIcon(g, id, x, y, 16); return; }
        g.renderItem(egg(id), x, y);
    }
    private static ItemStack egg(String id) {
        var type = EntityType.byString(id).orElse(null);
        var egg = type == null ? null : SpawnEggItem.byId(type);
        if (egg != null) return new ItemStack(egg);
        if (type == EntityType.WITHER) return new ItemStack(Items.WITHER_SKELETON_SKULL);
        if (type == EntityType.ENDER_DRAGON) return new ItemStack(Items.DRAGON_HEAD);
        if (type == EntityType.IRON_GOLEM) return new ItemStack(Items.CARVED_PUMPKIN);
        return new ItemStack(Items.BOOK);
    }
    private void smallIcon(GuiGraphics g, String id, int x, int y, int size) {
        switch (id.substring(7)) {
            case "kannodi" -> CharacterIcons.cow(g, x, y, size);
            case "franco" -> CharacterIcons.astolfo(g, x, y, size);
            case "exio" -> CharacterIcons.rushia(g, x, y, size);
            case "cheemsfroger" -> ModerationUi.hat(g, x, y, size, 1);
            default -> g.blit(MatiasClient.GUI, x, y, size, size, 400, 32, 24, 24, 512, 512);
        }
    }
    private void bigIcon(GuiGraphics g, String id, int x, int y) { smallIcon(g, id, x, y, 48); }
    private LivingEntity model(String id) {
        var mc = Minecraft.getInstance();
        var type = EntityType.byString(id).orElse(null);
        if (type == null || mc.level == null) return null;
        var cached = MODELS.get(type);
        if (cached != null && cached.level() == mc.level) return cached;
        try {
            if (type.create(mc.level) instanceof LivingEntity living) { MODELS.put(type, living); return living; }
        } catch (RuntimeException ignored) {}
        return null;
    }
    static String origin(String id) {
        if (id.startsWith("player:")) {
            String c = id.substring(7);
            return "Jugador con la armadura de " + switch (c) { case "kannodi" -> "Kannodi"; case "franco" -> "Franco"; case "exio" -> "Exio"; case "cheemsfroger" -> "CheemsFroger"; case "matiasmanco" -> "Matiasmanco"; default -> c; };
        }
        return EntityType.byString(id).map(t -> t.getDescription().getString()).orElse(id);
    }
    private static String modName(String namespace) {
        if (namespace.equals("minecraft")) return "Minecraft";
        if (namespace.equals("smartcraft")) return "SmartCraft";
        return net.minecraftforge.fml.ModList.get().getModContainerById(namespace).map(m -> m.getModInfo().getDisplayName()).orElse(namespace);
    }

    // ================================================================== text helpers (local coordinates)
    private void text(GuiGraphics g, String text, float x, float y, int color, float scale) {
        g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }
    private void centered(GuiGraphics g, FormattedCharSequence text, float cx, float y, int color, float scale) {
        g.pose().pushPose(); g.pose().translate(cx, y, 0); g.pose().scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text) / 2, 0, color, false);
        g.pose().popPose();
    }
    private int wrap(GuiGraphics g, String text, int x, int y, int width, int color, float scale) {
        return wrapLimited(g, text, x, y, width, color, scale, 99);
    }
    private int wrapLimited(GuiGraphics g, String text, int x, int y, int width, int color, float scale, int max) {
        var lines = font.split(Component.literal(text), (int) (width / scale));
        float yy = y;
        for (int i = 0; i < lines.size() && i < max; i++) {
            g.pose().pushPose(); g.pose().translate(x, yy, 0); g.pose().scale(scale, scale, 1);
            g.drawString(font, lines.get(i), 0, 0, color, false);
            g.pose().popPose();
            yy += 9 * scale + .5F;
        }
        return (int) Math.ceil(yy);
    }
    private int sx(float x) { return (int) (ox + x * s); }
    private int sy(float y) { return (int) (oy + y * s); }
    private void hit(float x0, float y0, float x1, float y1, Runnable action) { hits.add(new Hit(x0, y0, x1, y1, action)); }
    private void click() { AbilityClient.sound(SoundEvents.BOOK_PAGE_TURN, .5F, 1.2F); }

    // ================================================================== input
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (ticks < OPEN) { ticks = OPEN; return true; }
        float mx = (float) ((mouseX - ox) / s), my = (float) ((mouseY - oy) / s);
        for (var h : List.copyOf(hits)) if (mx >= h.x0 && mx < h.x1 && my >= h.y0 && my < h.y1) { h.action.run(); return true; }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        float mx = (float) ((mouseX - ox) / s);
        if (mx > 200) rightScroll = Mth.clamp(rightScroll - (int) (delta * 12), 0, rightMax);
        else page = Math.max(0, page - (int) Math.signum(delta));
        return true;
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        var mc = Minecraft.getInstance();
        if (net.smartgo.smartcraft.client.ability.KannodiPassivesClient.NAILS_KEY.matches(key, scan) || mc.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT) { page = Math.max(0, page - 1); return true; }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) { page++; return true; }
        return super.keyPressed(key, scan, mods);
    }
}
