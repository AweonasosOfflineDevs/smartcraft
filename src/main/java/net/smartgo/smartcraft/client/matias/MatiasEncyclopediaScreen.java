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
 * <p>All the art is in the atlas textures/gui/matias_encyclopedia.png (1024x512), drawn by tools/matias-book-textures.cjs,
 * where each piece's place is listed. The page coordinates used here start 6 pixels inside the cover (MARGIN).
 */
public final class MatiasEncyclopediaScreen extends Screen {
    /** The book's cover, and the bookmarks that stick out over it. */
    private static final int W = 412, H = 262, MARGIN = 6, TABS = 14, OPEN = 22, ROWS = 5;
    private static final int INK = 0xFF231820, INK_SOFT = 0xFF66544A, PURPLE = 0xFF5B2A86, PURPLE_DARK = 0xFF3A1A5C, GREY = 0xFF77726D, GREY_SOFT = 0xFF8F8A84, WHITE = 0xFFFFFFFF, PAPER = 0xECCFA1;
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
        s = size();
        ox = (width - W * s) / 2 + MARGIN * s; oy = (height - (H + TABS) * s) / 2 + (TABS + MARGIN) * s;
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
            art(g, -MARGIN, -MARGIN, 0, 0, W, H);
            if (tab == 0) abilities(g, mx, my); else creatures(g, mx, my);
            float fade = 1 - (t - OPEN) / 5F;
            if (fade > 0) { int a = (int) (fade * 255) << 24; g.fill(17, 14, 198, 234, a | PAPER); g.fill(202, 14, 383, 234, a | PAPER); }
        }
        pose.popPose();
    }
    /** As large as fits, in whole screen pixels per texture pixel, so the art and the letters stay sharp. */
    private float size() {
        float fit = Math.min((width - 8) / (float) W, (height - 6) / (float) (H + TABS));
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        float whole = (float) (Math.floor(fit * gui) / gui);
        return whole >= fit * .7F ? whole : fit;
    }
    /** One piece of the atlas at its own size; the second one stretches it. */
    private static void art(GuiGraphics g, int x, int y, int u, int v, int w, int h) { g.blit(MatiasClient.GUI, x, y, u, v, w, h, 1024, 512); }
    private static void art(GuiGraphics g, int x, int y, int w, int h, int u, int v, int uw, int vh) { g.blit(MatiasClient.GUI, x, y, w, h, u, v, uw, vh, 1024, 512); }
    /** The cover swings open around the spine, then three pages turn from right to left. */
    private void opening(GuiGraphics g, float t) {
        float cover = Mth.clamp(t / 8F, 0, 1);
        if (cover < 1) {
            float angle = cover * Mth.PI;
            float c = Mth.cos(angle);
            // the right page waits under the cover
            art(g, 200, -MARGIN, 206, 0, 206, H);
            int w = Math.max(1, (int) (206 * Math.abs(c)));
            if (c > 0) art(g, 200, -MARGIN, w, H, 0, 262, 206, 250);
            else art(g, 200 - w, -MARGIN, w, H, 0, 0, 206, H);
            int shade = (int) ((1 - Math.abs(c)) * 120) << 24;
            g.fill(c > 0 ? 200 : 200 - w, -4, c > 0 ? 200 + w : 200, 254, shade);
            return;
        }
        art(g, -MARGIN, -MARGIN, 0, 0, W, H);
        float flip = (t - 8) / 4F;
        if (flip >= 3) return;
        float angle = Mth.frac(flip) * Mth.PI, c = Mth.cos(angle);
        int w = Math.max(1, (int) (188 * Math.abs(c)));
        int shade = (int) ((1 - Math.abs(c)) * 90) << 24;
        int x = c > 0 ? 201 : 199 - w;
        art(g, x, 9, w, 230, 212, 270, 188, 230);
        g.fill(x, 12, x + w, 236, shade);
    }
    private void tabs(GuiGraphics g) {
        if (!(abilitiesTab && creaturesTab)) return;
        tab(g, 16, "Habilidades", 0);
        tab(g, 100, "Criaturas", 1);
    }
    /** A leather bookmark behind the book; the open one stands taller. */
    private void tab(GuiGraphics g, int x, String text, int index) {
        boolean on = index == tab;
        int w = font.width(text) + 16, y = on ? -MARGIN - TABS : -MARGIN - TABS + 3, u = 780 + index * 52 + (on ? 0 : 26);
        art(g, x, y, u, 140, 8, 20);
        art(g, x + 8, y, w - 16, 20, u + 8, 140, 8, 20);
        art(g, x + w - 8, y, u + 16, 140, 8, 20);
        g.drawString(font, text, x + 8, y + 5, on ? WHITE : 0xFFB9ACC8, false);
        hit(x, y, x + w, -MARGIN, () -> { if (tab != index) { tab = index; page = 0; rightScroll = 0; chosen = ""; click(); } });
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
            wrap(g, "Aún no hay nada. Con el casco, cada habilidad que veas usar queda aquí 1 minuto (gris); golpea a su dueño con el libro (J) para que sea permanente.", 24, 74, 162, INK_SOFT, .85F);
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
        int top = 107, bottom = 211, ink = e.temporary ? GREY : INK;
        g.enableScissor(sx(202), sy(top), sx(392), sy(bottom));
        int y = top + 2 - rightScroll;
        y = ribbon(g, "Descripción", y, e.temporary);
        y = wrap(g, text(e.meta, "desc"), 217, y, 161, ink, .85F) + 3;
        y = ribbon(g, "Información", y, e.temporary);
        y = bulletWrap(g, "Origen: " + origin(e.id()), y, ink, e.temporary);
        y = bulletWrap(g, "Tipo: " + text(e.meta, "type"), y, ink, e.temporary);
        y = bulletWrap(g, "Efecto: " + text(e.meta, "effect"), y, ink, e.temporary);
        y = bulletWrap(g, "Alcance: " + text(e.meta, "range"), y, ink, e.temporary);
        y += 3;
        y = ribbon(g, "Estado", y, e.temporary);
        boolean open = MatiasClient.bookOpen() && MatiasClient.data.getString("ultId").equals(e.id());
        if (e.temporary) {
            art(g, 216, y, 824, 104, 11, 11);
            y = wrap(g, "Observada · se borra en " + MatiasClient.time(e.meta.getLong("end") - MatiasClient.now()), 231, y + 2, 146, GREY, .85F);
        } else {
            art(g, 216, y, 810, 104, 11, 11);
            y = wrap(g, "Robada permanentemente", 231, y + 2, 146, INK, .85F);
        }
        // With the book open: this ability's own recharge.
        long recharge = MatiasClient.data.getCompound("recharge").getLong(e.id()) - MatiasClient.now();
        if (MatiasClient.bookOpen() && recharge > 0) y = wrap(g, "En recarga · " + (recharge + 19) / 20 + " s", 231, y + 2, 146, GREY, .85F);
        else if (MatiasClient.bookOpen()) y = wrap(g, "Disponible", 231, y + 2, 146, PURPLE_DARK, .85F);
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
        int bx0 = 213, by0 = 214, bx1 = 385, by1 = 234;
        boolean hover = !selected && mx >= bx0 && mx < bx1 && my >= by0 && my < by1;
        art(g, bx0, by0, 590, 22 * (e.temporary ? selected || hover ? 4 : 3 : selected ? 2 : hover ? 1 : 0), 172, 20);
        // shrink the text until it fits in two lines, so every word stays inside the box
        float scale = .8F;
        var lines = font.split(Component.literal(hint), (int) ((bx1 - bx0 - 10) / scale));
        while (lines.size() > 2 && scale > .55F) {
            scale -= .05F;
            lines = font.split(Component.literal(hint), (int) ((bx1 - bx0 - 10) / scale));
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
            wrap(g, "Ninguna todavía. Con los pantalones puestos, cada criatura nueva que veas queda registrada aquí.", 24, 74, 162, INK_SOFT, .85F);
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
        int top = 107, bottom = 233;
        g.enableScissor(sx(202), sy(top), sx(392), sy(bottom));
        int y = top + 2 - rightScroll;
        String stats = e.getString("stats");
        y = wrap(g, stats.isEmpty() ? "Estadísticas: no identificado" : stats, 217, y, 161, INK_SOFT, .8F) + 3;
        String[] titles = {"Resistencias", "Debilidades", "Comportamiento", "Características", "Habilidad robable", "Consejos"};
        for (int i = 0; i < MatiasCatalog.SECTIONS.size(); i++) {
            y = ribbon(g, titles[i], y, false);
            var list = e.getList(MatiasCatalog.SECTIONS.get(i), Tag.TAG_STRING);
            if (list.isEmpty()) { text(g, "No identificado", 218, y, GREY, .85F); y += 9; }
            for (Tag t : list) y = bulletWrap(g, t.getAsString(), y, INK, false);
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
            int barY = top + (int) ((bottom - top - 2 - barH) * (rightScroll / (float) rightMax));
            bar(g, 383, top + 1, bottom - top - 2, barY - top, barH);
        }
    }

    /** A scroll bar: the track, and the thumb at some height of it. */
    private static void bar(GuiGraphics g, int x, int y, int h, int thumbY, int thumbH) {
        for (int i = 0; i < 2; i++) {
            int u = 780 + i * 8, yy = i == 0 ? y : y + thumbY, hh = i == 0 ? h : thumbH;
            art(g, x, yy, u, 70, 6, 4);
            art(g, x, yy + 4, 6, hh - 8, u, 74, 6, 8);
            art(g, x, yy + hh - 4, u, 82, 6, 4);
        }
    }

    // ================================================================== shared pieces
    private record Row(String id, String name, String sub, boolean grey, String timer, boolean star) {}
    private void header(GuiGraphics g, String section) {
        art(g, 19, 13, 810, 170, 30, 30);
        text(g, "Offlinepedia de Matiasmanco", 53, 18, INK, .9F);
        text(g, "§oConocimiento es poder...", 53, 30, PURPLE, .8F);
        g.fill(24, 47, 98, 48, 0xFF9C7A50); g.fill(112, 47, 186, 48, 0xFF9C7A50);
        g.fill(18, 47, 22, 48, 0x809C7A50); g.fill(188, 47, 192, 48, 0x809C7A50);
        art(g, 100, 42, 810, 90, 11, 11);
        art(g, 21, 54, 420, 144, 168, 14);
        text(g, section, 29, 57, INK, .9F);
    }
    private void list(GuiGraphics g, int count, java.util.function.IntFunction<Row> row, float mx, float my) {
        int pages = Math.max(1, (count + ROWS - 1) / ROWS);
        page = Mth.clamp(page, 0, pages - 1);
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i;
            if (index >= count) break;
            var r = row.apply(index);
            int x0 = 21, y0 = 70 + i * 29, x1 = x0 + 160, y1 = y0 + 27;
            boolean on = r.id.equals(chosen), hover = mx >= x0 && mx < x1 && my >= y0 && my < y1;
            art(g, x0, y0, 420, 28 * (r.grey ? on || hover ? 4 : 3 : on ? 2 : hover ? 1 : 0), 160, 27);
            portrait(g, r.id, x0 + 1, y0 + 1, r.grey);
            text(g, cut(r.name, (x1 - x0 - 34 - (r.timer != null ? 22 : 0)) / .95F), x0 + 30, y0 + 5, r.grey ? GREY : INK, .95F);
            text(g, cut(r.sub, (x1 - x0 - (r.star ? 46 : 34)) / .8F), x0 + 30, y0 + 16, r.grey ? GREY_SOFT : INK_SOFT, .8F);
            if (r.timer != null) text(g, r.timer, x1 - 24, y0 + 6, GREY, .8F);
            if (r.star) art(g, x1 - 13, y0 + 14, 838, 104, 9, 9);
            hit(x0, y0, x1, y1, () -> { if (!chosen.equals(r.id)) { chosen = r.id; rightScroll = 0; click(); } });
        }
        if (pages > 1) bar(g, 184, 70, 143, 143 * page / pages, 143 / pages);
        // pagination
        int y = 217;
        boolean prev = page > 0, next = page < pages - 1;
        art(g, 66, y, 780, 90 + 16 * (!prev ? 2 : mx >= 62 && mx < 82 && my >= y - 2 && my < y + 16 ? 1 : 0), 11, 14);
        art(g, 133, y, 794, 90 + 16 * (!next ? 2 : mx >= 128 && mx < 148 && my >= y - 2 && my < y + 16 ? 1 : 0), 11, 14);
        centered(g, Component.literal((page + 1) + " / " + pages).getVisualOrderText(), 105, y + 4, INK, 1);
        if (prev) hit(62, y - 2, 82, y + 16, () -> { page--; click(); });
        if (next) hit(128, y - 2, 148, y + 16, () -> { page++; click(); });
    }
    private void banner(GuiGraphics g, String name, boolean grey) {
        art(g, 213, 13, 590, grey ? 132 : 112, 172, 18);
        centered(g, Component.literal(cut(name, 160)).getVisualOrderText(), 299, 18, WHITE, 1);
    }
    /** The creature itself, in a dark frame; characters get their card icon. */
    private void picture(GuiGraphics g, String id, boolean grey) {
        int x0 = 215, y0 = 35, x1 = 383, y1 = 103;
        art(g, x0, y0, 420, grey ? 230 : 160, 168, 68);
        var r = new Random(id.hashCode());
        for (int i = 0; i < 18; i++) {
            int px = x0 + 2 + r.nextInt(x1 - x0 - 4), py = y0 + 2 + r.nextInt(y1 - y0 - 4);
            float tw = .5F + .5F * Mth.sin((ticks + i * 7) * .15F);
            g.fill(px, py, px + 1, py + 1, ((int) (tw * 200) << 24) | (grey ? 0xD0D0D0 : i % 3 == 0 ? 0xFFFFFF : 0xD79BFF));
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
                if (model instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) dragon(g, model, (x0 + x1) / 2 + 4, y1 - 20, 9, .7F);
                else try { InventoryScreen.renderEntityInInventoryFollowsMouse(g, (x0 + x1) / 2, y1 - 9, scale, (x0 + x1) / 2F - mx, y1 - 40 - my, model); }
                catch (RuntimeException ignored) {}
            } else g.renderItem(new ItemStack(Items.BOOK), (x0 + x1) / 2 - 8, (y0 + y1) / 2 - 8);
        }
        g.disableScissor();
        g.pose().pushPose();
        g.pose().translate(0, 0, 200); // over the model
        if (grey) g.fill(x0, y0, x1, y1, 0x66A09B94);
        art(g, x0 - 5, y0 - 5, 590, grey ? 240 : 160, 178, 78);
        g.pose().popPose();
    }
    /** The dragon ignores where it is told to look (it faces away by default), so the camera goes round it instead. */
    private static void dragon(GuiGraphics g, LivingEntity model, int x, int y, int scale, float turn) {
        try { InventoryScreen.renderEntityInInventory(g, x, y, scale, new org.joml.Quaternionf().rotateZ(Mth.PI).rotateX(-.15F).rotateY(turn), null, model); }
        catch (RuntimeException ignored) {}
    }
    private void emptyRight(GuiGraphics g, String title) {
        banner(g, title, true);
        art(g, 270, 78, 60, 76, 0, 262, 206, 250);
    }
    private int ribbon(GuiGraphics g, String title, int y, boolean grey) {
        int w = font.width(title) + 10, v = grey ? 14 : 0;
        art(g, 213, y, 172, 1, 780, grey ? 32 : 30, 172, 1);
        art(g, 213, y, 780, v, w, 12);
        art(g, 213 + w, y, 912, v, 40, 12);
        g.drawString(font, title, 218, y + 2, WHITE, false);
        return y + 15;
    }
    private int bulletWrap(GuiGraphics g, String line, int y, int color, boolean grey) {
        art(g, 217, y + 1, grey ? 832 : 824, 90, 5, 5);
        return wrap(g, line, 226, y, 152, color, .85F);
    }
    private static String text(CompoundTag meta, String key) { var v = meta.getString(key); return v.isEmpty() ? "No identificado" : v; }

    // ================================================================== icons and names
    /** The creature's face in a small dark frame (25x25); its egg when it has no model, a character's card icon for players. */
    private void portrait(GuiGraphics g, String id, int x, int y, boolean grey) {
        int u = grey ? 54 : 0;
        art(g, x + 2, y + 2, 806 + u, 40, 21, 21);
        var model = id.startsWith("player:") ? null : model(id);
        boolean drawn = false;
        if (model != null) {
            g.enableScissor(sx(x + 2), sy(y + 2), sx(x + 23), sy(y + 23));
            float w = model.getBbWidth(), h = model.getBbHeight();
            // Tall ones are shown from the chest up; wide and small ones whole.
            float seen = h > w * 1.4F ? Math.max(w * 1.5F, h * .5F) : Math.max(w * 1.25F, h) * 1.1F, middle = h > w * 1.4F ? h - seen * .46F : h / 2;
            int scale = Math.max(1, Math.round(21 / seen));
            if (model instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) { dragon(g, model, x + 13, y + 20, 5, .4F); drawn = true; }
            else try { InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 13, Math.round(y + 12.5F + middle * scale), scale, -14, -4, model); drawn = true; }
            catch (RuntimeException ignored) {}
            g.disableScissor();
        }
        if (!drawn) icon(g, id, x + 4, y + 4);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (grey) g.fill(x + 2, y + 2, x + 23, y + 23, 0x99BDB8B1);
        art(g, x, y, 780 + u, 40, 25, 25);
        g.pose().popPose();
    }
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
            default -> art(g, x, y, size, size, 780, 170, 24, 24);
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
    /** The text, cut with an ellipsis if it is longer than width. */
    private String cut(String text, float width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, (int) width - font.width("...")).stripTrailing() + "...";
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
