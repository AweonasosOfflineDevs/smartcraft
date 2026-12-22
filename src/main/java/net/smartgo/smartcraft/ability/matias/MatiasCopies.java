package net.smartgo.smartcraft.ability.matias;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.item.custom.CharacterArmorItem;

/**
 * The temporary copies: the chest's Integración (1 minute, from whatever hits him) and the ultimate (2 minutes, from
 * the chosen target). Each is a kit of traits read from the source when it is taken, so it keeps working if the
 * source dies. Every tick the union of the live kits is applied; anything no kit asks for any more is taken away
 * (attribute modifiers with fixed UUIDs, flight, effects), so nothing stacks and nothing stays behind.
 *
 * <p>Traits: armor piece passives of SmartCraft characters (through {@link CharacterAbilities#wears}), attribute
 * modifiers of any mod's armor, stats over his own, fire/water/fall/freeze immunity, flight, immunity to harmful
 * effects, and (ultimate only) the source's stealable ability, usable with J while the copy lasts.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class MatiasCopies {
    private MatiasCopies() {}
    public static final String INTEGRATION = "integration", ABILITY = "ability", ULTIMATE = "ultimate";
    public static final String FIRE = "fire", WATER = "water", FLY = "fly", NO_FALL = "no_fall", NO_FREEZE = "no_freeze", NIGHT = "night", CLIMB = "climb", SCARY = "scary";
    /** On-hit effects a stolen ability can give for a while ("hits" list of a kit). */
    public static final String HIT_KNOCK = "knock", HIT_HUNGER = "hunger", HIT_WITHER = "wither", HIT_POISON = "poison";

    /** Pieces ("character:slot") copied by each player, per side (the client only knows its own). */
    private static final Map<UUID, Set<String>> SERVER_PIECES = new ConcurrentHashMap<>(), CLIENT_PIECES = new ConcurrentHashMap<>();
    /** Attribute keys ("attr#op") each player has modifiers of ours on. */
    private static final Map<UUID, Set<String>> APPLIED = new HashMap<>();
    /** Flag saved with the player: a copy gave them flight. Vanilla saves mayfly too, so memory alone would forget to take it back. */
    private static final String COPY_FLIGHT = "copyFlight";
    /** Kits read from a specimen by creature id (null: cannot be made), least recently used out first; building a modded boss is slow. */
    private static final Map<String, CompoundTag> CREATURE_KITS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, CompoundTag> eldest) { return size() > 256; }
    };

    /** Hook of CharacterAbilities.wears: a copied piece counts as worn for its passive. */
    public static boolean copiedPiece(LivingEntity entity, EquipmentSlot slot, String character) {
        if (!(entity instanceof Player)) return false;
        var set = (entity.level().isClientSide ? CLIENT_PIECES : SERVER_PIECES).get(entity.getUUID());
        return set != null && set.contains(character + ":" + slot.getName());
    }
    /** Client: the pieces the server says this player copied. */
    public static void clientPieces(UUID player, Collection<String> pieces) {
        if (pieces.isEmpty()) CLIENT_PIECES.remove(player); else CLIENT_PIECES.put(player, Set.copyOf(pieces));
    }

    // ---------------------------------------------------------------- building a kit
    /** Reads what can be copied from this entity now. withAbility: the ultimate also takes its stealable ability. */
    public static CompoundTag read(LivingEntity source, ServerPlayer into, boolean withAbility, long end) {
        var kit = new CompoundTag();
        kit.putLong("end", end);
        kit.putString("name", Component.Serializer.toJson(source.getDisplayName()));
        Set<String> pieces = new TreeSet<>(), flags = new TreeSet<>(), immune = new TreeSet<>();
        Map<String, Double> attrs = new TreeMap<>();
        // Armor of any mod: its attribute modifiers; SmartCraft character pieces: also their passives.
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            var stack = source.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof CharacterArmorItem armor && armor.getEquipmentSlot() == slot) pieces.add(armor.character() + ":" + slot.getName());
            stack.getAttributeModifiers(slot).forEach((attribute, modifier) -> {
                var id = ForgeRegistries.ATTRIBUTES.getKey(attribute);
                if (id != null) attrs.merge(id + "#" + modifier.getOperation().toValue(), modifier.getAmount(), Double::sum);
            });
        }
        // A creature's own stats (not a player's: those are their armor, read above).
        if (!(source instanceof Player)) {
            stat(attrs, source, into, Attributes.MAX_HEALTH, MatiasBalance.CAP_HEALTH);
            stat(attrs, source, into, Attributes.ARMOR, MatiasBalance.CAP_ARMOR);
            stat(attrs, source, into, Attributes.ARMOR_TOUGHNESS, MatiasBalance.CAP_TOUGHNESS);
            stat(attrs, source, into, Attributes.ATTACK_DAMAGE, MatiasBalance.CAP_ATTACK);
            stat(attrs, source, into, Attributes.KNOCKBACK_RESISTANCE, MatiasBalance.CAP_KNOCKBACK);
        }
        if (source.fireImmune()) flags.add(FIRE);
        if (source.canBreatheUnderwater() || source.getMobType() == MobType.WATER) flags.add(WATER);
        if (source instanceof FlyingMob || source instanceof FlyingAnimal || source instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || source instanceof net.minecraft.world.entity.boss.wither.WitherBoss || source instanceof net.minecraft.world.entity.ambient.Bat
                || source instanceof net.minecraft.world.entity.monster.Vex || source instanceof net.minecraft.world.entity.monster.Phantom
                || source instanceof net.minecraft.world.entity.monster.Blaze) flags.add(FLY);
        if (source.getType().is(EntityTypeTags.FALL_DAMAGE_IMMUNE)) flags.add(NO_FALL);
        if (!source.canFreeze() || source.getType().is(EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)) flags.add(NO_FREEZE);
        if (source instanceof net.minecraft.world.entity.ambient.Bat || source instanceof net.minecraft.world.entity.monster.Spider
                || source instanceof net.minecraft.world.entity.monster.warden.Warden) flags.add(NIGHT);
        if (!(source instanceof Player)) for (MobEffect effect : ForgeRegistries.MOB_EFFECTS) {
            if (effect.getCategory() != MobEffectCategory.HARMFUL || effect.isInstantenous()) continue;
            if (!source.canBeAffected(new MobEffectInstance(effect))) {
                var id = ForgeRegistries.MOB_EFFECTS.getKey(effect);
                if (id != null) immune.add(id.toString());
            }
        }
        MatiasAbilities.extraTraits(source, flags);
        kit.put("pieces", MatiasData.list(pieces));
        kit.put("flags", MatiasData.list(flags));
        kit.put("immune", MatiasData.list(immune));
        var a = new CompoundTag();
        attrs.forEach(a::putDouble);
        kit.put("attrs", a);
        if (withAbility) {
            var ability = MatiasAbilities.idFor(source);
            if (ability != null) kit.putString("ability", ability);
        }
        return kit;
    }
    private static void stat(Map<String, Double> attrs, LivingEntity source, Player into, Attribute attribute, double cap) {
        var theirs = source.getAttribute(attribute);
        var mine = into.getAttribute(attribute);
        if (theirs == null || mine == null) return;
        // added on top of what you already have: a share of the creature's own value
        double bonus = Math.min(cap, theirs.getValue() * MatiasBalance.STAT_SHARE);
        if (bonus <= 0) return;
        var id = ForgeRegistries.ATTRIBUTES.getKey(attribute);
        if (id != null) attrs.merge(id + "#0", bonus, Double::sum);
    }

    /** Puts a kit in a slot (replacing what was there: copying again never stacks) and applies it at once. */
    public static void give(ServerPlayer player, String slot, CompoundTag kit, @Nullable LivingEntity source) {
        MatiasData.kits(player).put(slot, kit);
        // The source's good effects come along for what is left of them (at most the copy's length).
        if (source != null) {
            int left = (int) Math.max(0, kit.getLong("end") - CharacterAbilities.now(player));
            for (var effect : source.getActiveEffects())
                if (effect.getEffect().isBeneficial()) player.addEffect(new MobEffectInstance(effect.getEffect(), Math.min(effect.getDuration(), left), effect.getAmplifier()));
        }
        apply(player);
        MatiasNetwork.sync(player);
    }
    public static void clear(ServerPlayer player, String slot) {
        if (!MatiasData.kits(player).contains(slot)) return;
        MatiasData.kits(player).remove(slot);
        apply(player);
        MatiasNetwork.sync(player);
    }
    @Nullable public static CompoundTag kit(Player player, String slot) {
        var kits = MatiasData.kits(player);
        return kits.contains(slot, Tag.TAG_COMPOUND) ? kits.getCompound(slot) : null;
    }

    /**
     * The four pieces of a SmartCraft character as a kit (their passives, their extra attributes, and with the four the
     * set itself, so that character's own ultimate works for Matiasmanco while the open book lasts).
     */
    /**
     * A creature's stats and traits for the open book, read from a specimen of its kind that never enters the world.
     * Null for an id that is not a creature, or one that cannot be made.
     */
    @Nullable public static CompoundTag creatureKit(String id, ServerPlayer into, long end) {
        if (!CREATURE_KITS.containsKey(id)) CREATURE_KITS.put(id, readCreature(id, into));
        var cached = CREATURE_KITS.get(id);
        if (cached == null) return null;
        var kit = cached.copy();
        kit.putLong("end", end);
        return kit;
    }
    @Nullable private static CompoundTag readCreature(String id, ServerPlayer into) {
        var key = ResourceLocation.tryParse(id);
        var type = key == null ? null : ForgeRegistries.ENTITY_TYPES.getValue(key);
        if (type == null || !ForgeRegistries.ENTITY_TYPES.containsKey(key)) return null;
        try {
            if (!(type.create(into.level()) instanceof LivingEntity specimen)) return null;
            // Never added to the world, so never removed either (a boss's remove() tidies up his real fight).
            return read(specimen, into, false, 0);
        } catch (RuntimeException e) {
            return null;
        }
    }
    public static CompoundTag characterKit(String character, long end) {
        var kit = new CompoundTag();
        kit.putLong("end", end);
        var profile = net.smartgo.smartcraft.item.custom.CharacterArmorProfile.all().stream().filter(p -> p.character().equals(character)).findFirst().orElse(null);
        String shown = profile == null ? character : Character.toUpperCase(character.charAt(0)) + character.substring(1);
        kit.putString("name", Component.Serializer.toJson(Component.literal("Armadura de " + shown)));
        List<String> pieces = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) pieces.add(character + ":" + slot.getName());
        kit.put("pieces", MatiasData.list(pieces));
        var attrs = new CompoundTag();
        if (profile != null) for (var list : profile.extras().values()) for (var extra : list) {
            var id = ForgeRegistries.ATTRIBUTES.getKey(extra.attribute());
            if (id != null) { String k = id + "#" + extra.operation().toValue(); attrs.putDouble(k, attrs.getDouble(k) + extra.amount()); }
        }
        kit.put("attrs", attrs);
        return kit;
    }

    // ---------------------------------------------------------------- applying
    /** Applies the union of the live kits and removes what is no longer asked for. */
    public static void apply(ServerPlayer player) {
        var kits = MatiasData.kits(player);
        Set<String> pieces = new HashSet<>(), flags = new HashSet<>(), immune = new HashSet<>(), hits = new HashSet<>();
        Map<String, Double> attrs = new HashMap<>();
        for (String slot : kits.getAllKeys()) {
            var kit = kits.getCompound(slot);
            hits.addAll(MatiasData.strings(kit.getList("hits", Tag.TAG_STRING)));
            pieces.addAll(MatiasData.strings(kit.getList("pieces", Tag.TAG_STRING)));
            flags.addAll(MatiasData.strings(kit.getList("flags", Tag.TAG_STRING)));
            immune.addAll(MatiasData.strings(kit.getList("immune", Tag.TAG_STRING)));
            var a = kit.getCompound("attrs");
            for (String k : a.getAllKeys()) attrs.merge(k, a.getDouble(k), Double::sum);
        }
        if (pieces.isEmpty()) SERVER_PIECES.remove(player.getUUID()); else SERVER_PIECES.put(player.getUUID(), pieces);
        // Attributes: one modifier per attribute and operation, fixed UUID, transient (not saved).
        var before = APPLIED.getOrDefault(player.getUUID(), Set.of());
        for (String key : before) if (!attrs.containsKey(key)) modifier(player, key, 0, false);
        for (var e : attrs.entrySet()) modifier(player, e.getKey(), e.getValue(), true);
        if (attrs.isEmpty()) APPLIED.remove(player.getUUID()); else APPLIED.put(player.getUUID(), new HashSet<>(attrs.keySet()));
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        // Flight given by a copy (never touches creative or spectator flight).
        boolean fly = flags.contains(FLY);
        if (fly && !player.getAbilities().mayfly) { player.getAbilities().mayfly = true; MatiasData.root(player).putBoolean(COPY_FLIGHT, true); player.onUpdateAbilities(); }
        else if (!fly) revokeFlight(player);
        STATE.put(player.getUUID(), new Live(flags, immune, hits));
    }
    /** Takes back the flight a copy gave, if it did (creative and spectator keep their own). */
    private static void revokeFlight(ServerPlayer player) {
        var root = MatiasData.root(player);
        if (!root.getBoolean(COPY_FLIGHT)) return;
        root.remove(COPY_FLIGHT);
        if (player.isCreative() || player.isSpectator()) return;
        player.getAbilities().mayfly = false; player.getAbilities().flying = false; player.onUpdateAbilities();
    }
    private record Live(Set<String> flags, Set<String> immune, Set<String> hits) {}
    private static final Map<UUID, Live> STATE = new HashMap<>();
    public static boolean has(Player player, String flag) { var s = STATE.get(player.getUUID()); return s != null && s.flags.contains(flag); }

    private static void modifier(ServerPlayer player, String key, double amount, boolean add) {
        int hash = key.lastIndexOf('#');
        var name = ResourceLocation.tryParse(key.substring(0, hash));
        var attribute = name == null ? null : ForgeRegistries.ATTRIBUTES.getValue(name);
        if (attribute == null) return;
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        int op = Integer.parseInt(key.substring(hash + 1));
        UUID id = UUID.nameUUIDFromBytes(("smartcraft:matias_copy:" + key).getBytes(StandardCharsets.UTF_8));
        var old = instance.getModifier(id);
        if (old != null && add && old.getAmount() == amount) return;
        if (old != null) instance.removeModifier(id);
        if (add) instance.addTransientModifier(new AttributeModifier(id, "Copia de Matiasmanco", amount, AttributeModifier.Operation.fromValue(op)));
    }

    // ---------------------------------------------------------------- every tick
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var kits = MatiasData.kits(player);
        if (kits.isEmpty()) {
            if (STATE.containsKey(player.getUUID()) || APPLIED.containsKey(player.getUUID()) || MatiasData.root(player).getBoolean(COPY_FLIGHT)) { apply(player); STATE.remove(player.getUUID()); }
            return;
        }
        long now = CharacterAbilities.now(player);
        boolean changed = false;
        for (String slot : new ArrayList<>(kits.getAllKeys())) {
            if (kits.getCompound(slot).getLong("end") > now) continue;
            kits.remove(slot);
            changed = true;
            player.displayClientMessage(Component.literal(slot.equals(INTEGRATION) ? "La integración terminó" : "El efecto de la habilidad terminó").withStyle(ChatFormatting.GRAY), true);
        }
        if (changed || !STATE.containsKey(player.getUUID())) { apply(player); MatiasNetwork.sync(player); }
        var live = STATE.get(player.getUUID());
        if (live == null) return;
        if (live.flags.contains(FIRE)) { if (player.isOnFire()) player.clearFire(); refresh(player, MobEffects.FIRE_RESISTANCE, 0); }
        if (live.flags.contains(WATER)) refresh(player, MobEffects.WATER_BREATHING, 0);
        if (live.flags.contains(NIGHT)) refresh(player, MobEffects.NIGHT_VISION, 0);
        if (live.flags.contains(NO_FREEZE)) player.setTicksFrozen(0);
        if (live.flags.contains(NO_FALL) || live.flags.contains(FLY)) player.fallDistance = 0;
        for (String id : live.immune) {
            var name = ResourceLocation.tryParse(id);
            var effect = name == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(name);
            if (effect != null && player.hasEffect(effect)) player.removeEffect(effect);
        }
    }
    private static void refresh(ServerPlayer player, MobEffect effect, int amplifier) {
        var have = player.getEffect(effect);
        int length = effect == MobEffects.NIGHT_VISION ? 300 : 60;
        if (have == null || have.getDuration() < length - 20) player.addEffect(new MobEffectInstance(effect, length, amplifier, true, false, true));
    }

    /** On-hit effects of a stolen ability (melee hits only). */
    @SubscribeEvent
    public static void hit(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getSource().getDirectEntity() != p) return;
        var live = STATE.get(p.getUUID());
        if (live == null || live.hits.isEmpty()) return;
        var t = event.getEntity();
        if (live.hits.contains(HIT_KNOCK)) { var d = t.position().subtract(p.position()).normalize(); t.push(d.x * 1.2, 0.45, d.z * 1.2); t.hurtMarked = true; }
        if (live.hits.contains(HIT_HUNGER)) t.addEffect(new MobEffectInstance(MobEffects.HUNGER, 200, 1));
        if (live.hits.contains(HIT_WITHER)) t.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
        if (live.hits.contains(HIT_POISON)) t.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1));
    }
    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && (has(p, NO_FALL) || has(p, FLY))) event.setCanceled(true);
    }
    @SubscribeEvent
    public static void effect(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var live = STATE.get(p.getUUID());
        var id = ForgeRegistries.MOB_EFFECTS.getKey(event.getEffectInstance().getEffect());
        if (live != null && id != null && live.immune.contains(id.toString())) event.setResult(Event.Result.DENY);
    }
    /** Copies end with death (no copy carries over to the next life). */
    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !MatiasData.kits(p).isEmpty()) {
            for (String k : new ArrayList<>(MatiasData.kits(p).getAllKeys())) MatiasData.kits(p).remove(k);
            apply(p);
            MatiasNetwork.sync(p);
        }
    }
    @SubscribeEvent
    public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        // Before the player is saved; a copy still running gives it back at login.
        if (event.getEntity() instanceof ServerPlayer p) revokeFlight(p);
        var id = event.getEntity().getUUID();
        SERVER_PIECES.remove(id); APPLIED.remove(id); STATE.remove(id);
    }
    @SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        SERVER_PIECES.clear(); CLIENT_PIECES.clear(); APPLIED.clear(); STATE.clear(); CREATURE_KITS.clear();
    }
}
