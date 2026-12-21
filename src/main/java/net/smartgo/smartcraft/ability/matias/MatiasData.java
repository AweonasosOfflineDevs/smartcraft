package net.smartgo.smartcraft.ability.matias;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * Matiasmanco's memory, saved with the player (survives death and relog): abilities under observation (temporary,
 * with their end time), stolen abilities (permanent, no limit), the creature catalog, the chosen ability, the open
 * book (ultimate) and the temporary kits. Ability entries carry {@link MatiasAbilities.Ability#meta()} for the screen.
 */
public final class MatiasData {
    private MatiasData() {}
    private static final String KEY = "smartcraft_matias";

    public static CompoundTag root(Player player) {
        if (!player.getPersistentData().contains(Player.PERSISTED_NBT_TAG)) player.getPersistentData().put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY)) persisted.put(KEY, new CompoundTag());
        return persisted.getCompound(KEY);
    }
    public static boolean has(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(KEY);
    }
    private static CompoundTag sub(Player p, String name) {
        var r = root(p);
        if (!r.contains(name, Tag.TAG_COMPOUND)) r.put(name, new CompoundTag());
        return r.getCompound(name);
    }

    // ---------------------------------------------------------------- observed (temporary)
    /** id -> ability meta + "end" */
    public static CompoundTag observed(Player p) { return sub(p, "observed"); }
    public static boolean observing(Player p, String id, long now) {
        var o = observed(p);
        return o.contains(id) && o.getCompound(id).getLong("end") > now;
    }
    public static void observe(Player p, MatiasAbilities.Ability ability, long end) {
        var e = ability.meta();
        e.putLong("end", end);
        observed(p).put(ability.id(), e);
    }
    public static boolean pruneObserved(Player p, long now) {
        var o = observed(p);
        boolean changed = false;
        for (String k : new ArrayList<>(o.getAllKeys())) if (o.getCompound(k).getLong("end") <= now) { o.remove(k); changed = true; }
        return changed;
    }

    // ---------------------------------------------------------------- stolen (permanent)
    public static ListTag stolen(Player p) {
        var r = root(p);
        if (!r.contains("stolen", Tag.TAG_LIST)) r.put("stolen", new ListTag());
        return r.getList("stolen", Tag.TAG_COMPOUND);
    }
    public static boolean hasStolen(Player p, String id) {
        for (Tag t : stolen(p)) if (((CompoundTag) t).getString("id").equals(id)) return true;
        return false;
    }
    public static void addStolen(Player p, MatiasAbilities.Ability ability) {
        if (hasStolen(p, ability.id())) return;
        stolen(p).add(ability.meta());
    }

    // ---------------------------------------------------------------- catalog
    public static CompoundTag catalog(Player p) { return sub(p, "catalog"); }

    // ---------------------------------------------------------------- the chosen ability and the open book
    public static String selected(Player p) { return root(p).getString("active"); }
    public static void selected(Player p, String id) { root(p).putString("active", id); }
    /** The ability the open book holds ("" when closed), until when, and when it can open again. */
    public static String ultId(Player p) { return root(p).getString("ultId"); }
    public static long ultEnd(Player p) { return root(p).getLong("ultEnd"); }
    public static long ultReady(Player p) { return root(p).getLong("ultReady"); }
    public static void openUlt(Player p, String id, long end) { root(p).putString("ultId", id); root(p).putLong("ultEnd", end); }
    public static void closeUlt(Player p, long readyAt) { root(p).remove("ultId"); root(p).remove("ultEnd"); root(p).putLong("ultReady", readyAt); }
    public static boolean bookOpen(Player p) { return !ultId(p).isEmpty(); }
    /** Per-ability recharge inside the open book, id -> game time when it can be used again. */
    public static CompoundTag recharge(Player p) { return sub(p, "recharge"); }

    // ---------------------------------------------------------------- copies
    public static CompoundTag kits(Player p) { return sub(p, "kits"); }

    public static List<String> strings(ListTag list) {
        List<String> out = new ArrayList<>();
        for (Tag t : list) out.add(t.getAsString());
        return out;
    }
    public static ListTag list(Collection<String> values) {
        var l = new ListTag();
        for (String v : values) l.add(StringTag.valueOf(v));
        return l;
    }
}
