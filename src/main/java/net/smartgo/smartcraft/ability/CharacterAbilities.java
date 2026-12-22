package net.smartgo.smartcraft.ability;

import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.smartgo.smartcraft.item.custom.CharacterArmorItem;

/** Common gate for all present and future character specials, including MUTE. */
public final class CharacterAbilities {
    public static final String CHEEMS = "cheemsfroger";
    public static final String KANNODI = "kannodi";
    public static final String FRANCO = "franco";
    public static final String EXIO = "exio";
    private static final String DATA = "smartcraft_abilities";
    /**
     * Each character can own up to two specials. PRIMARY is bound to the special key (J). SECONDARY is reserved:
     * Kannodi's second special is still undesigned, so nothing is registered there yet and no key sends it.
     * To add one: register(character, Slot.SECONDARY, ...), give it its own cooldown key (see cooldownKey) and a
     * client key that calls activate(player, character, Slot.SECONDARY, selection).
     */
    public enum Slot { PRIMARY, SECONDARY }
    private static final Map<String, BiFunction<ServerPlayer, Selection, Boolean>> SPECIALS = new HashMap<>();
    public record Selection(int choice, boolean self) {}
    private CharacterAbilities() {}
    private static String key(String character, Slot slot) { return slot == Slot.PRIMARY ? character : character + ":" + slot.name().toLowerCase(Locale.ROOT); }
    public static void register(String character, BiFunction<ServerPlayer, Selection, Boolean> special) { register(character, Slot.PRIMARY, special); }
    public static void register(String character, Slot slot, BiFunction<ServerPlayer, Selection, Boolean> special) {
        if (SPECIALS.putIfAbsent(key(character, slot), special) != null) throw new IllegalStateException(key(character, slot));
    }
    public static boolean registered(String character, Slot slot) { return SPECIALS.containsKey(key(character, slot)); }
    /** Cooldown key of a special (PRIMARY keeps the historical key: the character id). */
    public static String cooldownKey(String character, Slot slot) { return key(character, slot); }
    public static final String MATIAS = "matiasmanco";
    /**
     * The piece is worn, or Matiasmanco copied its passive (chest Integración or his ultimate): every piece passive
     * asks here, so a copied one works like the real thing while the copy lasts.
     */
    public static boolean wears(LivingEntity entity, EquipmentSlot slot, String character) {
        return worn(entity, slot, character) || net.smartgo.smartcraft.ability.matias.MatiasCopies.copiedPiece(entity, slot, character);
    }
    /** Only the piece really worn. */
    public static boolean worn(LivingEntity entity, EquipmentSlot slot, String character) {
        return entity.getItemBySlot(slot).getItem() instanceof CharacterArmorItem armor
                && armor.getEquipmentSlot() == slot && armor.character().equals(character);
    }
    public static boolean fullSet(LivingEntity entity, String character) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) if (!wears(entity, slot, character)) return false;
        return true;
    }
    public static long now(LivingEntity entity) { return entity.getServer().overworld().getGameTime(); }
    private static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(DATA)) persisted.put(DATA, new CompoundTag());
        return persisted.getCompound(DATA);
    }
    public static int cooldown(Player player, String character) {
        return (int)Math.max(0, Math.min(Integer.MAX_VALUE, data(player).getLong(character) - now(player)));
    }
    public static void startCooldown(Player player, String character, int ticks) {
        data(player).putLong(character, now(player) + ticks);
    }
    public static boolean canUse(ServerPlayer player, String character) {
        return player.isAlive() && !player.isSpectator() && fullSet(player, character)
                && cooldown(player, character) == 0 && !AdministrativeEffects.blocksSpecial(player) && !AbilityCasting.isCasting(player) && !LactoblastAbility.active(player) && !net.smartgo.smartcraft.ability.matias.MatiasOpening.active(player) && !PulgaAbility.active(player);
    }
    public static boolean activate(ServerPlayer player, String character, Selection selection) {
        return activate(player, character, Slot.PRIMARY, selection);
    }
    public static boolean activate(ServerPlayer player, String character, Slot slot, Selection selection) {
        BiFunction<ServerPlayer, Selection, Boolean> ability = SPECIALS.get(key(character, slot));
        if (ability == null || !player.isAlive() || player.isSpectator() || !fullSet(player, character)
                || cooldown(player, key(character, slot)) > 0 || AdministrativeEffects.blocksSpecial(player)
                || AbilityCasting.isCasting(player) || LactoblastAbility.active(player) || net.smartgo.smartcraft.ability.matias.MatiasOpening.active(player) || PulgaAbility.active(player)) return false;
        return ability.apply(player, selection);
    }
}
