package net.smartgo.smartcraft.ability.matias;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraftforge.registries.ForgeRegistries;
import net.smartgo.smartcraft.ability.AdministrativeEffects;

/**
 * The Archivo viviente: what Matiasmanco learns of a creature the first time he sees it. Only facts the game can
 * answer are written (attributes, immunities the entity itself reports, its kind and type); a section with nothing
 * known shows «No identificado» in the screen. Any mod can add knowledge with {@link #register} (for one type id, or
 * "*" for all) without touching the rest.
 *
 * <p>Entry: name (json), mod, stats, and the lists resist, weak, behaviour, special, abilities, tips.
 */
public final class MatiasCatalog {
    private MatiasCatalog() {}
    public static final List<String> SECTIONS = List.of("resist", "weak", "behaviour", "special", "abilities", "tips");
    /** Adds what a provider knows; it writes into the lists of the entry (use {@link #add}). */
    private static final Map<String, List<BiConsumer<LivingEntity, CompoundTag>>> PROVIDERS = new HashMap<>();
    public static void register(String typeIdOrStar, BiConsumer<LivingEntity, CompoundTag> provider) {
        PROVIDERS.computeIfAbsent(typeIdOrStar, k -> new ArrayList<>()).add(provider);
    }
    public static void add(CompoundTag entry, String section, String line) {
        if (!entry.contains(section, Tag.TAG_LIST)) entry.put(section, new ListTag());
        var list = entry.getList(section, Tag.TAG_STRING);
        for (Tag t : list) if (t.getAsString().equals(line)) return;
        list.add(StringTag.valueOf(line));
    }

    public static CompoundTag describe(LivingEntity e) {
        var entry = new CompoundTag();
        var key = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        entry.putString("name", Component.Serializer.toJson(e.getType().getDescription()));
        entry.putString("mod", key == null ? "?" : key.getNamespace());
        for (String s : SECTIONS) entry.put(s, new ListTag());
        // ---------------------------------------------------------------- stats
        var stats = new StringBuilder();
        stat(stats, e, Attributes.MAX_HEALTH, "Vida");
        stat(stats, e, Attributes.ARMOR, "Armadura");
        stat(stats, e, Attributes.ATTACK_DAMAGE, "Ataque");
        stat(stats, e, Attributes.MOVEMENT_SPEED, "Velocidad");
        entry.putString("stats", stats.toString());
        // ---------------------------------------------------------------- resistances
        if (e.fireImmune()) add(entry, "resist", "Inmune al fuego y la lava");
        if (e.getType().is(EntityTypeTags.FALL_DAMAGE_IMMUNE)) add(entry, "resist", "No recibe daño de caída");
        if (!e.canFreeze() || e.getType().is(EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)) add(entry, "resist", "No se congela");
        if (e.canBreatheUnderwater()) add(entry, "resist", "Respira bajo el agua");
        if (e.getAttribute(Attributes.KNOCKBACK_RESISTANCE) != null && e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) > 0)
            add(entry, "resist", "Resiste el empuje (" + Math.round(Math.min(1, e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) * 100) + " %)");
        if (e.getAttribute(Attributes.ARMOR_TOUGHNESS) != null && e.getAttributeValue(Attributes.ARMOR_TOUGHNESS) > 0)
            add(entry, "resist", "Dureza de armadura " + fmt(e.getAttributeValue(Attributes.ARMOR_TOUGHNESS)));
        if (e instanceof net.minecraft.world.entity.monster.EnderMan) add(entry, "resist", "Las flechas y proyectiles no le dan");
        List<String> immune = new ArrayList<>();
        for (var effect : ForgeRegistries.MOB_EFFECTS) {
            if (effect.getCategory() != MobEffectCategory.HARMFUL || effect.isInstantenous()) continue;
            if (!e.canBeAffected(new MobEffectInstance(effect))) immune.add(effect.getDisplayName().getString());
        }
        if (!immune.isEmpty()) add(entry, "resist", "Inmune a: " + String.join(", ", immune));
        // ---------------------------------------------------------------- weaknesses
        if (e.getMobType() == MobType.UNDEAD) { add(entry, "weak", "No-muerto: Castigo le hace daño extra"); add(entry, "weak", "Las pociones de curación lo dañan y las de daño lo curan"); }
        if (e.getMobType() == MobType.ARTHROPOD) add(entry, "weak", "Artrópodo: Perdición de los artrópodos le hace daño extra");
        if (e.getMobType() == MobType.WATER) add(entry, "weak", "Acuático: Empalamiento le hace daño extra");
        if (e.isSensitiveToWater()) add(entry, "weak", "El agua le hace daño");
        if (e.getType().is(EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) add(entry, "weak", "La nieve polvo le hace daño extra");
        if (e instanceof net.minecraft.world.entity.monster.Blaze) add(entry, "weak", "Las bolas de nieve le hacen daño");
        // ---------------------------------------------------------------- behaviour
        if (e instanceof Enemy) add(entry, "behaviour", "Hostil: ataca al verte");
        else if (e instanceof NeutralMob) add(entry, "behaviour", "Neutral: ataca si lo provocas");
        else if (e instanceof Animal || e instanceof WaterAnimal || e instanceof net.minecraft.world.entity.ambient.AmbientCreature) add(entry, "behaviour", "Pasivo");
        if (e instanceof TamableAnimal) add(entry, "behaviour", "Domesticable");
        if (e instanceof RangedAttackMob) add(entry, "behaviour", "Ataca a distancia");
        if (e instanceof FlyingMob || e instanceof FlyingAnimal) add(entry, "behaviour", "Vuela");
        // ---------------------------------------------------------------- special
        if (AdministrativeEffects.boss(e)) add(entry, "special", "Jefe");
        if (e.getMobType() != MobType.UNDEFINED) add(entry, "special", "Tipo: " + type(e.getMobType()));
        // ---------------------------------------------------------------- the stealable ability
        String id = MatiasAbilities.idFor(e);
        var ability = id == null ? null : MatiasAbilities.get(id, (ServerLevel) e.level());
        if (ability != null) add(entry, "abilities", ability.name().getString() + ": " + ability.description());
        // ---------------------------------------------------------------- tips (only from what is known above)
        if (e.fireImmune()) add(entry, "tips", "No uses fuego contra él");
        if (e.getMobType() == MobType.UNDEAD) add(entry, "tips", "Lleva una espada con Castigo");
        if (e.isSensitiveToWater()) add(entry, "tips", "Pelea bajo la lluvia o tírale agua");
        if (e instanceof RangedAttackMob) add(entry, "tips", "Acorta la distancia o cúbrete tras un bloque");
        if (e instanceof net.minecraft.world.entity.monster.EnderMan) add(entry, "tips", "Usa armas cuerpo a cuerpo y no lo mires si no quieres pelear");
        // ---------------------------------------------------------------- what other code knows
        for (var p : PROVIDERS.getOrDefault("*", List.of())) p.accept(e, entry);
        if (key != null) for (var p : PROVIDERS.getOrDefault(key.toString(), List.of())) p.accept(e, entry);
        return entry;
    }
    private static void stat(StringBuilder out, LivingEntity e, Attribute attribute, String name) {
        if (e.getAttribute(attribute) == null) return;
        if (out.length() > 0) out.append(" · ");
        out.append(name).append(' ').append(fmt(e.getAttributeValue(attribute)));
    }
    private static String fmt(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v); }
    private static String type(MobType t) {
        if (t == MobType.UNDEAD) return "no-muerto";
        if (t == MobType.ARTHROPOD) return "artrópodo";
        if (t == MobType.ILLAGER) return "illager";
        if (t == MobType.WATER) return "acuático";
        return "otro";
    }

    // SmartCraft knowledge (facts from the mod's own code).
    static {
        register("smartcraft:darkgo", (e, d) -> { add(d, "special", "Jefe de tres fases"); add(d, "behaviour", "Usa La Fuerza para atraerte"); });
        register("smartcraft:alanreyes", (e, d) -> { add(d, "special", "Se disfraza de objetos y cofres en la Sapofuerte"); });
        register("smartcraft:rift_stalker", (e, d) -> add(d, "behaviour", "Sale de la grieta del anillo; aparece a tu espalda"));
        register("smartcraft:sentinel_drone", (e, d) -> add(d, "behaviour", "Apunta un segundo antes de disparar; escóndete y falla"));
        register("smartcraft:smart_commander", (e, d) -> { add(d, "special", "Jefe del Centro de mando"); add(d, "behaviour", "A media vida se escuda hasta que caen sus cuatro drones"); });
        register("smartcraft:silent_keeper", (e, d) -> add(d, "behaviour", "Es ciego: caza por el oído. Agachado no te oye"));
        register("smartcraft:siege_walker", (e, d) -> { add(d, "special", "Jefe del Hangar"); add(d, "behaviour", "Golpea sus patas: se arrodilla y deja a la vista el resonador de abajo"); });
        register("smartcraft:smart_guardian", (e, d) -> add(d, "behaviour", "Sale de la fábrica del anillo; el acorazado golpea el suelo"));
        register("smartcraft:smart_creeper", (e, d) -> add(d, "behaviour", "Lanza bombas"));
        register("smartcraft:smart_skeleton", (e, d) -> add(d, "behaviour", "Dispara con un M16"));
    }
}
