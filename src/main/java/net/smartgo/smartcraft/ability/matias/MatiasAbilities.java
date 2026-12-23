package net.smartgo.smartcraft.ability.matias;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;

/**
 * One stealable ability per creature (the user's rule). It is what Matiasmanco's ultimate gives him: hold J 2 s with
 * it chosen and, for 3 minutes, tapping J uses it (each with its own short recharge). Ids: the entity type id
 * ("minecraft:creeper"), or "player:character" for a player in a full SmartCraft set. The vanilla list was approved by
 * the user on 2026-12-20 (docs/matiasmanco-definitiva.md). Creatures of other mods get an «Esencia» built from what can
 * be read safely; integrations can call {@link #register} without a hard dependency.
 *
 * <p>Nothing here breaks blocks or hurts Matiasmanco himself: his projectiles are tagged and their explosions spare
 * blocks and him; summoned allies never target him or other players.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class MatiasAbilities {
    private MatiasAbilities() {}

    @FunctionalInterface public interface Cast { boolean run(ServerPlayer player); }
    /** type, effect and range are what the encyclopedia shows under «Información»; recharge is between two uses. */
    public record Ability(String id, Component name, String type, String effect, String range, String description, int recharge, Cast cast) {
        public String nameJson() { return Component.Serializer.toJson(name); }
        public CompoundTag meta() {
            var t = new CompoundTag();
            t.putString("id", id); t.putString("name", nameJson()); t.putString("type", type); t.putString("effect", effect);
            t.putString("range", range); t.putString("desc", description); t.putInt("recharge", recharge);
            return t;
        }
    }
    public static final String ATTACK = "Ataque", AREA = "Ataque en área", BUFF = "Mejora", SUMMON = "Invocación",
            MOVE = "Movilidad", DEFENSE = "Defensa", HEAL = "Curación", CONTROL = "Control", UTILITY = "Utilidad";
    public static final String MELEE = "Cuerpo a cuerpo", SHORT = "Corto", MEDIUM = "Medio", LONG = "Largo", SELF = "Personal", AROUND = "Área a tu alrededor";

    private static final Map<String, Ability> KNOWN = new HashMap<>();
    private static final Map<String, Ability> GENERIC = new ConcurrentHashMap<>();
    private static final Map<String, BiConsumer<LivingEntity, Set<String>>> TRAITS = new HashMap<>();
    private static final Map<UUID, int[]> VITALS = new HashMap<>();
    private static final String SAFE = "smartcraft_matias_safe", BOOSTED = "smartcraft_matias_boost", MINION_OWNER = "smartcraft_matias_minion_owner", MINION_UNTIL = "smartcraft_matias_minion_until";

    /** Default recharge by kind (ticks); timed buffs recharge about as long as they last. */
    static int recharge(String type) {
        return switch (type) {
            case ATTACK -> 60; case AREA -> 100; case CONTROL -> 120; case MOVE -> 40;
            case SUMMON -> 400; case BUFF, DEFENSE -> 300; default -> 200;
        };
    }
    public static void register(String id, String name, String type, String range, String effect, String description, Cast cast) {
        KNOWN.put(id, new Ability(id, Component.literal(name), type, effect, range, description, recharge(type), cast));
    }
    /** Changes the recharge of a registered ability. */
    public static void recharge(String id, int ticks) {
        var a = KNOWN.get(id);
        if (a != null) KNOWN.put(id, new Ability(a.id(), a.name(), a.type(), a.effect(), a.range(), a.description(), ticks, a.cast()));
    }
    public static void registerTraits(String id, BiConsumer<LivingEntity, Set<String>> traits) { TRAITS.put(id, traits); }
    static void extraTraits(LivingEntity source, Set<String> flags) {
        var key = ForgeRegistries.ENTITY_TYPES.getKey(source.getType());
        var t = key == null ? null : TRAITS.get(key.toString());
        if (t != null) t.accept(source, flags);
    }

    @Nullable public static String idFor(LivingEntity entity) {
        if (entity instanceof Player p) {
            for (String c : List.of(CharacterAbilities.KANNODI, CharacterAbilities.FRANCO, CharacterAbilities.EXIO, CharacterAbilities.CHEEMS, CharacterAbilities.MATIAS))
                if (worn(p, c)) return "player:" + c;
            return null;
        }
        var key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key == null ? null : key.toString();
    }
    private static boolean worn(Player p, String c) {
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) if (!CharacterAbilities.worn(p, slot, c)) return false;
        return true;
    }
    @Nullable public static Ability get(String id, ServerLevel level) {
        var known = KNOWN.get(id);
        if (known != null) return known;
        if (id.startsWith("player:")) return null;
        return GENERIC.computeIfAbsent(id, k -> { var like = modpack(k, level); return like != null ? like : generic(k, level); });
    }

    // ================================================================== hits as strong as the real creature
    /** Multiplier of the hits being dealt right now: 1 outside a modpack creature's ability. Server thread only. */
    private static float boost = 1;
    /** A hit of {@link MatiasBalance#BOOST_REFERENCE} becomes the creature's real attack, the others in proportion; never weaker than before. */
    public static float boostFor(double attack) { return (float) Mth.clamp(attack / MatiasBalance.BOOST_REFERENCE, 1, MatiasBalance.BOOST_HIT_CAP); }
    /** Runs an ability with its hits multiplied, including what it does later (volleys, landings) and its projectiles. */
    public static boolean boosted(float by, java.util.function.BooleanSupplier run) {
        float before = boost;
        boost = by;
        try { return run.getAsBoolean(); } finally { boost = before; }
    }
    static float scaled(float amount) { return scaled(amount, boost); }
    private static float scaled(float amount, float by) { return by <= 1 ? amount : Math.max(amount, Math.min(MatiasBalance.BOOST_HIT_CAP, amount * by)); }
    /** Adds a projectile of an ability to the world; it remembers the multiplier for when it lands. */
    private static void launch(ServerPlayer p, Entity e) {
        if (boost > 1) e.getPersistentData().putFloat(BOOSTED, boost);
        p.level().addFreshEntity(e);
    }
    @SubscribeEvent
    public static void boostedProjectile(LivingHurtEvent event) {
        var direct = event.getSource().getDirectEntity();
        if (direct == null || direct instanceof LivingEntity || event.getEntity() == event.getSource().getEntity()) return;
        float by = direct.getPersistentData().getFloat(BOOSTED);
        if (by > 1) event.setAmount(scaled(event.getAmount(), by));
    }

    // ================================================================== the modpack's creatures
    // Bosses: their own name, made of abilities that already exist. The rest: by what their id says they are.
    private record Boss(String name, String desc, String... bases) {}
    private static final Map<String, Boss> BOSSES = new HashMap<>();
    private static void boss(String name, String desc, String bases, String... ids) {
        for (String id : ids) BOSSES.put(id, new Boss(name, desc, bases.split(",")));
    }
    static {
        boss("Llamas del alma", "Ignis: ráfagas y bolas de fuego del alma.", "minecraft:blaze,minecraft:ghast", "cataclysm:ignis");
        boss("Erupción de lava", "Netherite Monstrosity: salto que aplasta en llamas y lava que estalla.", "minecraft:magma_cube,minecraft:ghast", "cataclysm:netherite_monstrosity");
        boss("Puños del vacío", "Ender Guardian: te teletransportas y el vacío muerde desde el suelo.", "minecraft:enderman,minecraft:evoker", "cataclysm:ender_guardian");
        boss("Láser y misiles", "The Harbinger: láser cargado y misiles teledirigidos.", "minecraft:guardian,minecraft:shulker", "cataclysm:the_harbinger");
        boss("Tentáculo abisal", "The Leviathan: un tentáculo atrae al enemigo y un rayo lo golpea.", "minecraft:frog,minecraft:guardian", "cataclysm:the_leviathan");
        boss("Tormenta de arena", "Ancient Remnant: embestida y rugido que aturde.", "minecraft:hoglin,minecraft:ravager", "cataclysm:ancient_remnant", "cataclysm:modern_remnant");
        boss("Salto fantasmal", "Maledictus: salto con impacto y forma espectral.", "minecraft:slime,minecraft:vex", "cataclysm:maledictus");
        boss("Ancla de tormenta", "Scylla: un ancla atrae al enemigo y caen tridentes.", "minecraft:frog,minecraft:drowned", "cataclysm:scylla");
        boss("Escudo en llamas", "Ignited Revenant: escudo de huesos y fuego.", "minecraft:turtle,minecraft:blaze", "cataclysm:ignited_revenant");
        boss("Furia ígnea", "Ignited Berserker: golpe brutal.", "minecraft:piglin_brute", "cataclysm:ignited_berserker");
        boss("Ojo vigilante", "The Watcher: rayo láser.", "minecraft:guardian", "cataclysm:the_watcher");
        boss("Puño de golem", "Ender Golem: manda al enemigo al cielo.", "minecraft:iron_golem", "cataclysm:ender_golem");
        boss("Misiles de alma", "Night Lich: lluvia de cráneos y aura de marchitez.", "minecraft:wither", "bosses_of_mass_destruction:lich");
        boss("Pilares de obsidiana", "Obsidilith: el suelo se alza contra el enemigo; resistencia de piedra.", "minecraft:evoker,minecraft:turtle", "bosses_of_mass_destruction:obsidilith");
        boss("Láser y puño", "Nether Gauntlet: láser y puñetazo que lanza.", "minecraft:guardian,minecraft:iron_golem", "bosses_of_mass_destruction:gauntlet");
        boss("Esporas del vacío", "Void Blossom: espinas venenosas alrededor y curación.", "minecraft:pufferfish,minecraft:axolotl", "bosses_of_mass_destruction:void_blossom");
        boss("Tajo de hierro", "Ferrous Wroughtnaut: hachazo enorme y rugido que empuja.", "minecraft:vindicator,minecraft:ravager", "mowziesmobs:ferrous_wroughtnaut");
        boss("Aliento de hielo", "Frostmaw: nieve que ralentiza y flechas heladas.", "minecraft:snow_golem,minecraft:stray", "mowziesmobs:frostmaw");
        boss("Rayo solar", "Umvuthi: rayo de sol y su manada te protege.", "minecraft:guardian,minecraft:wolf", "mowziesmobs:umvuthi");
        boss("Escupitajo ácido", "Naga: escupitajo y picada desde el aire.", "minecraft:llama,minecraft:phantom", "mowziesmobs:naga");
        boss("Columnas de piedra", "Tongbi: salto que levanta la piedra alrededor.", "minecraft:slime", "mowziesmobs:sculptor");
        boss("Corona del rey muerto", "The Dead King: filo marchito y colmillos del suelo.", "minecraft:wither_skeleton,minecraft:evoker", "irons_spellbooks:dead_king");
        boss("Magia de evocador", "Colmillos y vex.", "minecraft:evoker", "irons_spellbooks:archevoker", "irons_spellbooks:cultist", "illagerinvasion:invoker", "skarrier_mobs:sorcerer");
        boss("Magia de hielo", "Cryomancer: nieve y flechas heladas.", "minecraft:snow_golem,minecraft:stray", "irons_spellbooks:cryomancer", "friendsandfoes:iceologer");
        boss("Magia de fuego", "Ráfagas de fuego y una bola explosiva.", "minecraft:blaze,minecraft:ghast", "irons_spellbooks:pyromancer", "illagerinvasion:firecaller", "aether:sun_spirit", "netherman:azazel", "netherman:azazel_human");
        boss("Levantar a los muertos", "Necromancer: tres zombis aliados.", "summon:zombie", "irons_spellbooks:necromancer", "illagerinvasion:necromancer", "raided:necromancer", "skarrier_mobs:grave_construct");
        boss("Bendición", "Priest: te cura y te protege.", "minecraft:cow,minecraft:turtle", "irons_spellbooks:priest");
        boss("Brebajes", "Apothecarist: pociones que dañan y te curan.", "minecraft:witch", "irons_spellbooks:apothecarist");
        boss("Ancla fantasma", "Captain Cornelia: tridentes y rayo del abismo.", "minecraft:drowned,minecraft:guardian", "aquamirae:captain_cornelia");
        boss("Madre del laberinto", "Maze Mother: tinta y tridentes.", "minecraft:squid,minecraft:drowned", "aquamirae:maze_mother");
        boss("Embestida de piedra", "Slider: embestida y caparazón de piedra.", "minecraft:hoglin,minecraft:turtle", "aether:slider");
        boss("Juicio de la valquiria", "Valkyrie Queen: picada desde el aire y rayo.", "minecraft:phantom,minecraft:guardian", "aether:valkyrie_queen", "raided:electromancer");
        boss("Biblioteca maldita", "Paimon: vex y colmillos.", "minecraft:vex,minecraft:evoker", "wrathofpaimon:paimon");
        boss("Calabazas del señor", "Lord Pumpkinhead: bola explosiva y hachazo.", "minecraft:ghast,minecraft:vindicator", "born_in_chaos_v1:lord_pumpkinhead", "born_in_chaos_v1:lord_pumpkinhead_withouta_horse", "born_in_chaos_v1:lord_pumpkinhead_head");
        boss("Ejército de huesos", "Supreme Bonescaller: tres esqueletos aliados.", "summon:skeleton", "born_in_chaos_v1:supreme_bonescaller", "born_in_chaos_v1:supreme_bonescaller_stage_2", "born_in_chaos_v1:supreme_bonescaller_not_despawn");
        boss("Cadenas de Krampus", "Krampus: rugido que aturde y empuja.", "minecraft:ravager", "born_in_chaos_v1:krampus");
        boss("Madre de arañas", "Spiders Mother: arañas de cueva aliadas.", "summon:cave_spider", "born_in_chaos_v1:mother_spider");
        boss("Guardián de la feria", "Fairkeeper: rugido y caparazón.", "minecraft:ravager,minecraft:turtle", "dungeonnowloading:fairkeeper_boros", "dungeonnowloading:fairkeeper_ouros");
        boss("Golpe de Garhold", "Garhold: manda al enemigo al cielo.", "minecraft:iron_golem", "dungeonnowloading:garhold");
        boss("Mandíbulas de energía", "Endorah: cráneos y marchitez.", "minecraft:wither", "skarrier_mobs:endorah_body");
        boss("Pisotón colosal", "Colossadon: rugido y aplastamiento.", "minecraft:ravager,minecraft:slime", "skarrier_mobs:colossadon", "phantasm:behemoth", "hadean_breathe:hadean_smasher");
        boss("Devorador", "The Devourer of Gods: embestida y picada.", "minecraft:hoglin,minecraft:phantom", "dog:devourer_head", "dog:devourer_tail");
        boss("Espadazo", "P.E.K.K.A: golpe enorme.", "minecraft:vindicator", "mpekka:pekka");
        boss("Grito de guerra", "Big Orc Boss: la horda ataca y un hachazo.", "minecraft:zombified_piglin,minecraft:vindicator", "orcz:bigorcboss");
        boss("Bola de fuego infernal", "Hadean Ghast: bola explosiva.", "minecraft:ghast", "hadean_breathe:hadean_ghast");
        boss("Mordisco del vacío", "Void Leviathan: rayo y picada.", "minecraft:guardian,minecraft:phantom", "enlightened_end:void_leviathan");
        boss("Escudos de fuego", "Wildfire: caparazón y ráfagas de fuego.", "minecraft:turtle,minecraft:blaze", "friendsandfoes:wildfire");
        boss("Ilusiones", "Sorcerer: invisible y ciega a todos alrededor.", "minecraft:illusioner", "illagerinvasion:sorcerer");
        boss("Muralla", "Basher: caparazón y hachazo.", "minecraft:turtle,minecraft:vindicator", "illagerinvasion:basher");
        boss("Reina de la colonia", "Lepismas y saltos del vacío.", "minecraft:silverfish,minecraft:endermite", "ender_beetles:endermite_queen", "arphex:termite_tunneler_king");
    }
    /** Everyone else: what the id says (enderman variants teleport, spiders climb...). First match wins. */
    private static final String[][] LIKE = {
            {"enderman|endermen|ender_golem|enderling|ender_trapper|warphopper", "minecraft:enderman"},
            {"endermite|beetle_grub|ender_beetle|scarab", "minecraft:endermite"},
            {"ant_|_ant|scorpioid|solifuge|roach|locust|dragonfly|fly_|_fly|arthropleura|flytrap|aechor|cave_spider|widow|tarantula|scorpion|hornet|wasp|gadfly|centipede|leech|mosquito|tick", "minecraft:cave_spider"},
            {"spider|arachn|trisector|long_legs|crawler|stalker", "minecraft:spider"},
            {"wither_skeleton", "minecraft:wither_skeleton"},
            {"stray|frost|freeze|ice|snow|yeti|cryo", "minecraft:stray"},
            {"skeleton|bone|draugr|koboleton|forgotten|archer|bowman", "minecraft:skeleton"},
            {"husk|mummy|desert", "minecraft:husk"},
            {"drowned|deepling|fish|eel|angler|shark|lionfish|scuttler|maw|cod|grouper", "minecraft:drowned"},
            {"zombie|undead|ghoul|carcass|corpse|zombi", "minecraft:zombie"},
            {"creeper|demoman|bomb", "minecraft:creeper"},
            {"blaze|fire|flame|inferno|ignit|seared|incinerat|magma|hellamander|salamander", "minecraft:blaze"},
            {"ghast", "minecraft:ghast"},
            {"slime|sludge|gloop|ooze|swet|blob|squelch", "minecraft:slime"},
            {"witch|alchemist|apothec|doctor", "minecraft:witch"},
            {"evoker|invoker|sorcerer|warlock|wizard|mage|summoner|caller|priest|cultist|preacher|necro", "minecraft:evoker"},
            {"illusion", "minecraft:illusioner"},
            {"pillager|crossbow|skirmisher|hunter|ranger", "minecraft:pillager"},
            {"guardian|watcher|eye|sentry|harbinger", "minecraft:guardian"},
            {"turtle|tortoise|oretoise|crab|shell|beetle|bulwark|armored", "minecraft:turtle"},
            {"mantis|vindicator|basher|marauder|legioner|knight|berserker|brute|orc|goblin|bruiser|savage|guard|warrior|soldier|smasher|lumberjack|thrasher", "minecraft:vindicator"},
            {"ravager|beast|behemoth|colossus|rhino|savager", "minecraft:ravager"},
            {"tormentor|diabolos|voidlasher|tendril|phantom|wraith|spirit|ghost|spectre|specter|soul|apparition|banshee|wisp|wisper|shade|vex|wex|moth|imp", "minecraft:vex"},
            {"shulker", "minecraft:shulker"},
            {"piglin", "minecraft:piglin"},
            {"hoglin|boar|charger|gore|stampede", "minecraft:hoglin"},
            {"golem|construct|statue|totem", "minecraft:iron_golem"},
            {"wolf|hound|dog|fox", "minecraft:wolf"},
            {"bee|hornet", "minecraft:bee"},
            {"bear|mauler|snapper", "minecraft:polar_bear"},
            {"frog|ribbit|toad|lilytad|tongue", "minecraft:frog"},
            {"squid|octo|ink|kraken|squig", "minecraft:squid"},
            {"valkyrie|bat|dragling|drake|wyvern|bird|moa|zephyr|whale|flying|flier", "minecraft:phantom"},
            {"rabbit|bunny|aerbunny", "minecraft:rabbit"},
            {"cow|moobloom|phyg|sheep|sheepuff|pig|goat", "minecraft:cow"},
            {"silverfish|termite|larva|maggot|swarm|grub|worm", "minecraft:silverfish"},
            {"villager|trader|maid|merchant", "minecraft:wandering_trader"},
    };
    private static final Map<String, java.util.regex.Pattern> LIKE_PATTERNS = new HashMap<>();
    /** An element by what the id says (its biome, its matter), checked in this order; its extra hits after the copied ability. */
    private record Element(String adjective, String extra, java.util.regex.Pattern words, java.util.function.BiConsumer<ServerPlayer, Integer> apply) {}
    private static final List<Element> ELEMENTS = new ArrayList<>();
    private static void element(String adjective, String extra, String words, java.util.function.BiConsumer<ServerPlayer, Integer> apply) {
        ELEMENTS.add(new Element(adjective, extra, java.util.regex.Pattern.compile(words), apply));
    }
    static List<LivingEntity> foes(ServerPlayer p, double r) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> e != p && e.isAlive() && !friend(p, e));
    }
    static {
        element("luminoso", "los enemigos cercanos brillan y tú te curas", "sun|holy|priest|valkyrie|light|glow|lantern|angel|bless|crystal", (p, t) -> {
            for (var e : foes(p, 8)) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60 + 30 * t, t >= 3 ? 1 : 0));
        });
        element("ígneo", "prende fuego a los enemigos cercanos", "fire|flame|blaze|ignis|ignit|magma|lava|inferno|crimson|nether|seared|pyro|hell|azazel|incinerat|ember|cinder|burn|scorch|wildfire", (p, t) -> {
            for (var e : foes(p, 6)) e.setSecondsOnFire(2 + 2 * t);
        });
        element("helado", "congela y ralentiza a los enemigos cercanos", "ice|icy|snow|frost|freez|cryo|yeti|cold|frozen|glacier|polar|iceologer|maw", (p, t) -> {
            for (var e : foes(p, 6)) { e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60 + 30 * t, Math.min(3, t - 1))); e.setTicksFrozen(e.getTicksRequiredToFreeze() + 40 * t); }
        });
        element("eléctrico", "un rayo cae sobre el enemigo más cercano", "thunder|electr|zap|storm|lightning|spark|volt|tesla|harbinger|gauntlet", (p, t) -> {
            foes(p, 16).stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).ifPresent(e -> {
                var bolt = EntityType.LIGHTNING_BOLT.create(p.level());
                if (bolt == null) return;
                bolt.moveTo(e.position());
                // Only for show: a real bolt burns bases and turns villagers and creepers. 5 is what it would hit for.
                bolt.setVisualOnly(true);
                p.level().addFreshEntity(bolt);
                hurt(p, e, t >= 3 ? 5 + 2 * t : 5);
            });
        });
        element("de arena", "ciega y frena a los enemigos cercanos", "desert|sand|badlands|savanna|scarab|remnant|mummy|dune|husk|kobol|wadjet|scorpion", (p, t) -> {
            for (var e : foes(p, 6)) { e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30 + 20 * t, 0)); e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40 + 20 * t, 0)); }
        });
        element("maldito", "marchita a los enemigos cercanos", "soul|wither|grave|undead|bone|necro|lich|dead|draugr|corpse|carcass|banshee|wraith|ghost|spectre|specter|tomb|curse|cursed|maledict|reaper|skull", (p, t) -> {
            for (var e : foes(p, 6)) e.addEffect(new MobEffectInstance(MobEffects.WITHER, 40 + 30 * t, Math.min(2, t - 1)));
        });
        element("venenoso", "envenena a los enemigos cercanos", "poison|venom|spore|toxic|hornet|wasp|sludge|swamp|ooze|gloop|acid|plague|rot|fester|leech|mantis|widow|centipede|blossom|flore|naga", (p, t) -> {
            for (var e : foes(p, 6)) e.addEffect(new MobEffectInstance(MobEffects.POISON, 60 + 30 * t, Math.min(2, t - 1)));
        });
        element("acuático", "respiras bajo el agua y nadas veloz", "coral|sea|ocean|water|tidal|aqua|drown|deepling|leviathan|scylla|cornelia|fish|eel|crab|squid|octo|whale|shark|abyss|kraken|lilytad|frog|ribbit", (p, t) -> {
            p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 400 + 200 * t, 0));
            p.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 200 + 100 * t, 0));
        });
        element("del viento", "lanza por los aires a los enemigos cercanos", "wind|whirl|zephyr|sky|hill|cloud|aer|gust|bird|moa|phantom|wing|dragling|drake", (p, t) -> {
            for (var e : foes(p, 6)) { e.push(0, 0.4 + 0.2 * t, 0); e.hurtMarked = true; }
        });
        element("sombrío", "oscurece y debilita a los enemigos cercanos", "cave|dark|shadow|night|sculk|deep|shade|stalk|tormentor|voidlasher|diabolos|nightmare|dread|abomination|horror", (p, t) -> {
            for (var e : foes(p, 8)) { e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60 + 30 * t, 0)); e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60 + 30 * t, Math.min(2, t - 1))); }
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0));
        });
        element("del vacío", "hace levitar a los enemigos cercanos", "void|(^|_)end($|_)|ender|warp|shulker|rift|chorus|endorah|eidolon|bluk|blob", (p, t) -> {
            for (var e : foes(p, 6)) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 20 + 15 * t, 0));
        });
        element("pétreo", "tu piel se endurece unos segundos", "stone|rock|golem|iron|obsid|construct|garhold|copper|tuff|earth|boulder|colossus|colossadon|statue|bulwark|rhino|armored|knight|guard|basher|sculptor|pekka|smasher|behemoth", (p, t) -> {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100 + 40 * t, Math.min(2, t - 1)));
        });
        element("salvaje", "te da fuerza unos segundos", ".", (p, t) -> p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100 + 40 * t, Math.min(2, t - 1))));
    }
    /** tier: how strong the creature is, 1 (small) to 4 (boss), by its health and attack. boost: what its real attack does to the hits. */
    private record Strength(int tier, double attack, float boost) {}
    private static Strength strengthOf(String id, ServerLevel level) {
        double health = 20, attack = 3;
        try {
            var key = ResourceLocation.tryParse(id);
            var type = key == null ? null : ForgeRegistries.ENTITY_TYPES.getValue(key);
            var sample = type == null ? null : type.create(level);
            if (sample instanceof LivingEntity living) {
                health = living.getMaxHealth();
                var a = living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                if (a != null) attack = a.getValue();
            }
        } catch (RuntimeException ignored) {}
        double power = health + attack * 4;
        return new Strength(power < 25 ? 1 : power < 70 ? 2 : power < 180 ? 3 : 4, attack, boostFor(attack));
    }
    private static final java.util.regex.Pattern SHOWN_DAMAGE = java.util.regex.Pattern.compile("\\((\\d+)\\)");
    /** The «(14)» of an effect text, as it hits with this multiplier. */
    private static String shownDamage(String effect, float by) {
        return by <= 1 ? effect : SHOWN_DAMAGE.matcher(effect).replaceAll(m -> "(" + Math.round(scaled(Integer.parseInt(m.group(1)), by)) + ")");
    }
    private static final String[] LEVELS = {"", "I", "II", "III", "IV"};
    /** The copied ability, plus its element and its strength: two enderman of different biomes steal differently. */
    private static Ability flavored(String id, String path, Component name, String type, String effect, String range, String desc, int recharge, Cast cast, int tier, Strength strength) {
        Element element = ELEMENTS.get(ELEMENTS.size() - 1);
        for (var e : ELEMENTS) if (e.words().matcher(path).find()) { element = e; break; }
        final Element el = element;
        Component flavoredName = Component.empty().append(name).append(" " + el.adjective());
        return new Ability(id, flavoredName, type, shownDamage(effect, strength.boost()) + " + " + el.adjective() + " " + LEVELS[tier], range,
                desc + " Extra " + el.adjective() + " (nivel " + LEVELS[tier] + "): " + el.extra() + "."
                        + (strength.boost() > 1 ? " Golpea según su ataque real (" + Math.round(strength.attack()) + "), hasta " + (int) MatiasBalance.BOOST_HIT_CAP + " por golpe." : ""),
                recharge, p -> {
                    if (!boosted(strength.boost(), () -> cast.run(p))) return false;
                    el.apply().accept(p, tier);
                    return true;
                });
    }
    @Nullable private static Ability modpack(String id, ServerLevel level) {
        if (id.startsWith("minecraft:") || id.startsWith("smartcraft:")) return null;
        String path = id.substring(id.indexOf(':') + 1);
        String shown = shown(path);
        var strength = strengthOf(id, level);
        var b = BOSSES.get(id);
        if (b != null) {
            List<Cast> casts = new ArrayList<>();
            Ability first = null;
            int recharge = 0;
            List<String> effects = new ArrayList<>();
            for (String base : b.bases()) {
                if (base.startsWith("summon:")) {
                    var key = ResourceLocation.tryBuild("minecraft", base.substring(7));
                    if (key == null) continue;
                    var type = ForgeRegistries.ENTITY_TYPES.getValue(key);
                    @SuppressWarnings("unchecked") var mob = (EntityType<? extends Mob>) type;
                    casts.add(p -> summon(p, mob, 3, 400));
                    effects.add("3 aliados 20 s");
                    recharge = Math.max(recharge, 400);
                    continue;
                }
                var a = KNOWN.get(base);
                if (a == null) continue;
                if (first == null) first = a;
                casts.add(a.cast());
                effects.add(a.effect());
                recharge = Math.max(recharge, a.recharge());
            }
            if (casts.isEmpty()) return null;
            String type = first == null ? SUMMON : first.type(), range = first == null ? AROUND : first.range();
            // With its mod installed, the boss's own attacks, one after another; without it (or if none works), the imitation.
            var real = MatiasForeign.names(id);
            String effect = real.isEmpty() ? String.join(" + ", effects) : String.join(" → ", real);
            String desc = real.isEmpty() ? b.desc() : b.desc() + (real.size() > 1 ? " Son sus ataques de verdad: cada uso lanza el siguiente." : " Es su ataque de verdad.");
            return flavored(id, path, Component.literal(b.name()), type, effect, range, desc, Math.max(recharge, 200), p -> {
                if (MatiasForeign.cast(p, id)) return true;
                voiced(p, id);
                boolean done = false;
                for (Cast cast : casts) done |= cast.run(p);
                return done;
            }, Math.max(3, strength.tier()), strength);
        }
        for (String[] rule : LIKE) {
            var pattern = LIKE_PATTERNS.computeIfAbsent(rule[0], r -> java.util.regex.Pattern.compile(r));
            if (!pattern.matcher(path).find()) continue;
            var a = KNOWN.get(rule[1]);
            if (a == null) return null;
            String desc = a.description();
            int colon = desc.indexOf(": ");
            return flavored(id, path, a.name(), a.type(), a.effect(), a.range(), shown + ": " + (colon >= 0 ? desc.substring(colon + 2) : desc), a.recharge(), p -> { if (!a.cast().run(p)) return false; voiced(p, id); return true; }, strength.tier(), strength);
        }
        return null;
    }
    /** The imitation also sounds like the creature. */
    private static void voiced(ServerPlayer p, String id) { MatiasForeign.voice(id).ifPresent(s -> sound(p, s)); }
    private static String shown(String path) {
        var out = new StringBuilder();
        for (String w : path.split("_")) if (!w.isEmpty()) out.append(out.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return out.toString();
    }

    // ================================================================== the generic «Esencia»
    private static Ability generic(String id, ServerLevel level) {
        var key = ResourceLocation.tryParse(id);
        var type = key == null ? null : ForgeRegistries.ENTITY_TYPES.getValue(key);
        Component creature = type == null ? Component.literal(id) : type.getDescription();
        boolean ranged = false, flying = false, fire = type != null && type.fireImmune(), hostile = false;
        float attack = 6, by = 1;
        try {
            Entity sample = type == null ? null : type.create(level);
            if (sample != null) {
                ranged = sample instanceof RangedAttackMob;
                hostile = sample instanceof Enemy;
                flying = sample instanceof FlyingMob || sample instanceof net.minecraft.world.entity.animal.FlyingAnimal;
                if (sample instanceof LivingEntity living && living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) != null) {
                    double real = living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                    attack = (float) Mth.clamp(real * 2, 6, MatiasBalance.BOOST_HIT_CAP);
                    by = boostFor(real);
                }
                // never added to the world: not removed either (a modded boss's remove() may tidy up a real fight)
            }
        } catch (RuntimeException ignored) {}
        Component name = Component.translatable("ability.smartcraft.matias.essence", creature);
        final float hit = attack, boost = by;
        if (ranged && fire) return new Ability(id, name, ATTACK, "Tres ráfagas de fuego", LONG, "Esencia de una criatura de fuego que ataca a distancia: tres ráfagas de bolas de fuego.", 80, p -> boosted(boost, () -> volleys(p, 3, 8, q -> smallFireballs(q, 3))));
        if (ranged) return new Ability(id, name, ATTACK, "Ráfagas de flechas", LONG, "Esencia de una criatura que ataca a distancia: tres ráfagas de flechas.", 80, p -> boosted(boost, () -> volleys(p, 3, 6, q -> arrows(q, 5, false, 0))));
        if (flying) return new Ability(id, name, MOVE, "Vuelo corto", SELF, "Esencia de una criatura voladora: 8 s de vuelo.", 200, p -> timed(p, name, 160, List.of(MatiasCopies.FLY, MatiasCopies.NO_FALL), List.of()));
        if (hostile) return new Ability(id, name, ATTACK, "Embestida (" + (int) hit + " de daño)", SHORT, "Esencia de su forma de pelear: embestida que golpea lo que hay delante.", 60, p -> dash(p, 1.4, false, hit, 0.4));
        return new Ability(id, name, BUFF, "Vitalidad", SELF, "Esencia de una criatura pacífica: Regeneración y Velocidad unos segundos.", 300, p -> buff(p, new MobEffectInstance(MobEffects.REGENERATION, 200, 0), new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 0)));
    }

    // ================================================================== the list
    static {
        // ---------------------------------------------------------------- SmartCraft
        register("smartcraft:smart_zombie", "Tajo de netherita", ATTACK, MELEE, "Tajo pesado (14)", "Guneitor: un tajo pesado de espada que golpea a lo que hay delante.", p -> strike(p, 3.5, 14, 0.6));
        register("smartcraft:smart_skeleton", "Ráfaga M16", ATTACK, LONG, "3 ráfagas de M16", "DavidSleepo: tres ráfagas de M16 hacia donde apuntas.", p -> volleys(p, 3, 5, MatiasAbilities::m16));
        register("smartcraft:smart_creeper", "Bomba de AngelWD", AREA, MEDIUM, "Bomba en área (12)", "AngelWD: una bomba que estalla donde apuntas, sin romper bloques ni dañarte.", p -> blast(p, aimPoint(p, 24), 4.5, 12));
        register("smartcraft:rift_stalker", "Paso por la grieta", MOVE, "16 bloques", "Aparece y golpea alrededor (7)", "Acechador de la grieta: sales donde apuntas y lo que haya a 3 bloques recibe el golpe.", p -> blink(p, 16) && blast(p, p.position(), 3, 7));
        register("smartcraft:sentinel_drone", "Disparo de dron", ATTACK, LONG, "Rayo preciso (8)", "Dron centinela: un rayo rojo y fino que golpea justo donde apuntas.", p -> blast(p, aimPoint(p, 32), 1.2, 8));
        register("smartcraft:smart_commander", "Bombardeo de mando", AREA, LONG, "Bombas en área (13)", "Comandante Smart: ordenas un bombardeo donde apuntas, a 5 bloques a la redonda, sin romper nada ni dañarte.", p -> blast(p, aimPoint(p, 32), 5, 13));
        register("smartcraft:silent_keeper", "Silencio en la sala", AREA, AROUND, "Daño alrededor (11) + sigilo", "Custodio del silencio: el libro cae y todo a 4 bloques recibe el golpe; tú quedas invisible unos segundos.", p -> blast(p, p.position(), 4, 11) && buff(p, new MobEffectInstance(MobEffects.INVISIBILITY, 100)));
        register("smartcraft:siege_walker", "Cañón de asedio", ATTACK, LONG, "Explosión (12)", "Caminante de asedio: un cañonazo donde apuntas que golpea a 3 bloques a la redonda, sin romper nada.", p -> blast(p, aimPoint(p, 40), 3, 12));
        register("smartcraft:smart_guardian", "Golpe de guardián", AREA, AROUND, "Pisotón en área (12)", "Guardián Smart: golpeas el suelo como el acorazado y todo a 5 bloques sale despedido.", p -> blast(p, p.position(), 5, 12));
        register("smartcraft:darkgo", "Tajo de la Realidad (miniatura)", AREA, AROUND, "Espada de energía · 20 de daño en 10 bloques", "Darkgo: como en su Tajo de la Realidad, un brazo de energía oscura sale detrás de ti con su espada pixelada, la alza y corta a tu alrededor. 20 de daño a todo enemigo a 10 bloques.", p -> darkgo(p));
        register("smartcraft:darkgo_ghost", "Sombra de Darkgo", BUFF, SELF, "Invisible y veloz", "Te vuelves sombra: invisible y veloz unos segundos.", p -> buff(p, new MobEffectInstance(MobEffects.INVISIBILITY, 160), new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1)));
        register("smartcraft:alanreyes", "Cambiaformas", UTILITY, SELF, "Invisible, los mobs te pierden", "Alanreyes: desapareces a la vista y los mobs pierden tu rastro.", p -> vanish(p));
        register("smartcraft:alanreyes_rey", "Seda del rey", CONTROL, LONG, "Encapulla al objetivo", "Alanreyes rey: hilos de seda que encapullan al objetivo (inmóvil y débil).", p -> silk(p));
        register("smartcraft:head_crawler", "Salto a la cara", ATTACK, MEDIUM, "Salto + ceguera", "Cabeza araña: saltas sobre el objetivo y lo dejas ciego.", p -> faceLeap(p));
        register("smartcraft:cuy", "Patitas de cuy", BUFF, SELF, "Velocidad II", "Velocidad II unos segundos.", p -> buff(p, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 1)));
        register("smartcraft:tenksit", "Rebote de TenkSit", BUFF, SELF, "Salto III", "Salto III unos segundos.", p -> buff(p, new MobEffectInstance(MobEffects.JUMP, 200, 2)));
        register("smartcraft:cownnodi", "Leche de Cownnodi", HEAL, SELF, "Cura y limpia efectos", "Te curas y quitas los efectos negativos.", p -> milk(p, 8));
        // ---------------------------------------------------------------- characters (a player in a full set)
        register("player:kannodi", "Lactoblast", AREA, LONG, "La definitiva de Kannodi, tal cual", "Kannodi: usas su Lactoblast de verdad (directo, sin pasar por Lactosil), con su propia recarga. Mientras el libro está abierto llevas sus 4 piezas: sus pasivas, pieza con pieza.", p -> milkRain(p));
        register("player:franco", "La Pulga", ATTACK, SHORT, "La definitiva de Franco, tal cual", "Franco: usas su La Pulga de verdad (la carrera y el golpe final), con su propia recarga. Mientras el libro está abierto llevas sus 4 piezas: sus pasivas, pieza con pieza.", p -> volleys(p, 3, 8, q -> dash(q, 1.7, false, 8, 0.3)));
        register("player:exio", "Definitiva del duelista", BUFF, MELEE, "La definitiva de Exio, tal cual", "Exio: usas su Definitiva del duelista de verdad (el desafío de ritmo), con su propia recarga. Mientras el libro está abierto llevas sus 4 piezas: sus pasivas, pieza con pieza.", p -> { VITALS.put(p.getUUID(), new int[] {3, (int) (CharacterAbilities.now(p) + 160)}); sound(p, SoundEvents.AMETHYST_BLOCK_CHIME); return true; });
        register("player:cheemsfroger", "Abuso de roles", CONTROL, LONG, "La definitiva de CheemsFroger, tal cual", "CheemsFroger: usas su Abuso de roles de verdad (sale su rueda de roles), con su propia recarga. Mientras el libro está abierto llevas sus 4 piezas: sus pasivas, pieza con pieza.", p -> mute(p));
        register("player:matiasmanco", "A Offliner's Secret", HEAL, SELF, "Curación", "Otro Matiasmanco: lees su libro y te curas.", p -> { p.heal(10); sound(p, SoundEvents.BOOK_PAGE_TURN); return true; });

        // ---------------------------------------------------------------- vanilla: hostiles
        register("minecraft:zombie", "Superfuerza", BUFF, SELF, "Fuerza II 15 s + golpes que empujan", "Zombi: durante 15 s tienes Fuerza II y tus golpes empujan fuerte.", p -> strength(p, "Superfuerza", MatiasCopies.HIT_KNOCK));
        register("minecraft:zombie_villager", "Superfuerza", BUFF, SELF, "Fuerza II 15 s + golpes que empujan", "Aldeano zombi: durante 15 s tienes Fuerza II y tus golpes empujan fuerte.", p -> strength(p, "Superfuerza", MatiasCopies.HIT_KNOCK));
        register("minecraft:husk", "Superfuerza árida", BUFF, SELF, "Fuerza II 15 s + golpes que dan hambre", "Husk: durante 15 s tienes Fuerza II, tus golpes empujan y dan Hambre.", p -> strength(p, "Superfuerza árida", MatiasCopies.HIT_KNOCK, MatiasCopies.HIT_HUNGER));
        register("minecraft:drowned", "Tridentes", ATTACK, LONG, "3 tridentes + nado 15 s", "Ahogado: lanzas 3 tridentes y durante 15 s nadas rápido y respiras bajo el agua.", p -> { tridents(p); p.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 300)); return timed(p, Component.literal("Tridentes"), 300, List.of(MatiasCopies.WATER), List.of()); });
        register("minecraft:skeleton", "Ráfaga de flechas", ATTACK, LONG, "3 ráfagas de 5 flechas", "Esqueleto: tres ráfagas seguidas de cinco flechas en abanico.", p -> volleys(p, 3, 6, q -> arrows(q, 5, false, 0)));
        register("minecraft:stray", "Flechas heladas", ATTACK, LONG, "3 ráfagas que ralentizan", "Esqueleto errante: tres ráfagas de flechas que ralentizan.", p -> volleys(p, 3, 6, q -> arrows(q, 5, true, 0)));
        register("minecraft:wither_skeleton", "Filo marchito", BUFF, MELEE, "Golpes con Wither II 15 s", "Esqueleto wither: durante 15 s tus golpes dan Wither II y eres inmune al wither.", p -> timed(p, Component.literal("Filo marchito"), 300, List.of(), List.of(MatiasCopies.HIT_WITHER), "minecraft:wither"));
        register("minecraft:creeper", "Kamikaze", AREA, MEDIUM, "Te lanzas y explotas (16)", "Creeper: marcas un enemigo, te lanzas hacia él y ¡PUM!, una explosión en área que no te daña ni rompe bloques.", p -> kamikaze(p));
        register("minecraft:spider", "Trepadora", MOVE, SELF, "Trepar paredes 20 s", "Araña: durante 20 s subes paredes, ves en la oscuridad y saltas lejos.", p -> { p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400)); p.addEffect(new MobEffectInstance(MobEffects.JUMP, 400, 1)); return timed(p, Component.literal("Trepadora"), 400, List.of(MatiasCopies.CLIMB, MatiasCopies.NO_FALL), List.of()); });
        register("minecraft:cave_spider", "Colmillos venenosos", BUFF, MELEE, "Golpes envenenados 15 s", "Araña de cueva: durante 15 s tus golpes envenenan.", p -> timed(p, Component.literal("Colmillos venenosos"), 300, List.of(), List.of(MatiasCopies.HIT_POISON)));
        register("minecraft:enderman", "Teletransporte", MOVE, LONG, "A donde apuntes, sin límite", "Enderman: apareces en el bloque al que apuntas, tan lejos como alcance tu vista (la distancia de renderizado).", p -> blinkFar(p));
        register("minecraft:endermite", "Salto del vacío", MOVE, SHORT, "Teletransporte al azar", "Endermite: un teletransporte corto al azar para escapar.", p -> randomTeleport(p));
        register("minecraft:silverfish", "Plaga", SUMMON, AROUND, "4 lepismas aliadas 20 s", "Lepisma: salen 4 lepismas aliadas que atacan a tu objetivo.", p -> summon(p, EntityType.SILVERFISH, 4, 400));
        register("minecraft:blaze", "Ráfaga ígnea", ATTACK, LONG, "3 ráfagas de fuego + inmune al fuego", "Blaze: tres ráfagas de tres bolas de fuego; mientras dura eres inmune al fuego.", p -> { timed(p, Component.literal("Ráfaga ígnea"), 100, List.of(MatiasCopies.FIRE), List.of()); return volleys(p, 3, 8, q -> smallFireballs(q, 3)); });
        register("minecraft:ghast", "Bola de fuego", AREA, LONG, "Bola explosiva", "Ghast: una bola de fuego grande que explota sin romper bloques.", p -> largeFireball(p));
        register("minecraft:slime", "Aplastamiento", AREA, AROUND, "Salto y golpe al caer (12)", "Slime: saltas muy alto y al caer dañas a todos alrededor.", p -> slam(p, false));
        register("minecraft:magma_cube", "Aplastamiento de magma", AREA, AROUND, "Salto y golpe ardiente (12)", "Cubo de magma: saltas muy alto y al caer dañas y quemas a todos alrededor.", p -> slam(p, true));
        register("minecraft:witch", "Brebajes", AREA, MEDIUM, "3 pociones + curación", "Bruja: lanzas tres pociones (veneno, lentitud y daño) y te curas un poco.", p -> potions(p));
        register("minecraft:pillager", "Ballesta perforante", ATTACK, LONG, "3 virotes que atraviesan", "Saqueador: tres virotes que atraviesan a varios enemigos.", p -> arrows(p, 3, false, 4));
        register("minecraft:vindicator", "Hachazo", ATTACK, MELEE, "Golpe enorme (20)", "Vindicador: un hachazo enorme.", p -> strike(p, 3.5, 20, 0.5));
        register("minecraft:evoker", "Colmillos y vex", SUMMON, MEDIUM, "Colmillos + 2 vex 20 s", "Evocador: una línea de colmillos y dos vex aliados durante 20 s.", p -> { fangs(p); return summon(p, EntityType.VEX, 2, 400); });
        register("minecraft:vex", "Forma espectral", MOVE, SELF, "Vuelo 6 s que daña al atravesar", "Vex: durante 6 s vuelas y dañas a los enemigos que atraviesas.", p -> spectral(p));
        register("minecraft:illusioner", "Ilusión", CONTROL, AROUND, "Invisible + ceguera alrededor", "Ilusionista: te vuelves invisible y ciegas a los enemigos cercanos.", p -> { aura(p, 10, new MobEffectInstance(MobEffects.BLINDNESS, 120)); return buff(p, new MobEffectInstance(MobEffects.INVISIBILITY, 200)); });
        register("minecraft:ravager", "Rugido", CONTROL, AROUND, "Aturde y empuja", "Devastador: aturdes y empujas a todos a tu alrededor.", p -> roar(p));
        register("minecraft:guardian", "Rayo láser", ATTACK, LONG, "Carga 1 s y golpea (14)", "Guardián: cargas un rayo un segundo y golpea fuerte a lo que apuntas.", p -> chargedBeam(p, 14, false));
        register("minecraft:elder_guardian", "Maldición del océano", CONTROL, LONG, "Rayo + Fatiga minera III", "Guardián anciano: un rayo y Fatiga minera III a los enemigos cercanos.", p -> { aura(p, 12, new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 600, 2)); return chargedBeam(p, 12, true); });
        register("minecraft:phantom", "Picada", ATTACK, MEDIUM, "Picada que golpea (10)", "Phantom: te lanzas en picada hacia donde miras y golpeas al pasar.", p -> dash(p, 1.9, true, 10, 0.2));
        register("minecraft:shulker", "Balas de levitación", CONTROL, LONG, "3 balas teledirigidas", "Shulker: tres balas teledirigidas que hacen levitar.", p -> shulkerBullets(p));
        register("minecraft:piglin", "Ballesta dorada", ATTACK, LONG, "3 virotes rápidos", "Piglin: tres virotes rápidos.", p -> volleys(p, 3, 4, q -> arrows(q, 1, false, 0)));
        register("minecraft:piglin_brute", "Hachazo de oro", ATTACK, MELEE, "Golpe muy fuerte (18)", "Piglin bruto: un hachazo muy fuerte.", p -> strike(p, 3.5, 18, 0.5));
        register("minecraft:zombified_piglin", "Furia de la horda", BUFF, AROUND, "Fuerza + Velocidad, la horda ataca", "Piglin zombi: 15 s de Fuerza y Velocidad, y los piglins zombi cercanos atacan a tu objetivo.", p -> horde(p));
        register("minecraft:hoglin", "Embestida", ATTACK, SHORT, "Lanza por los aires (10)", "Hoglin: corres y lanzas por los aires a lo que choques.", p -> dash(p, 1.6, false, 10, 1.0));
        register("minecraft:zoglin", "Embestida", ATTACK, SHORT, "Lanza por los aires (10)", "Zoglin: corres y lanzas por los aires a lo que choques.", p -> dash(p, 1.6, false, 10, 1.0));
        register("minecraft:warden", "Estallido sónico", ATTACK, LONG, "Ignora armadura y paredes (16)", "Warden: un estallido que atraviesa paredes y enemigos e ignora la armadura.", p -> sonicBoom(p));
        // ---------------------------------------------------------------- vanilla: bosses
        register("minecraft:wither", "Cráneos del Wither", AREA, LONG, "3 ráfagas de cráneos + aura 10 s", "Wither: ráfagas de cráneos y un aura que marchita a los enemigos cercanos durante 10 s.", p -> { witherAura(p); return volleys(p, 3, 8, MatiasAbilities::witherSkulls); });
        register("minecraft:ender_dragon", "Aliento de dragón", AREA, LONG, "Nube de aliento dañina", "Dragón del Ender: una bola de aliento que deja una nube que daña.", p -> dragonBreath(p));
        // ---------------------------------------------------------------- vanilla: neutral and passive
        register("minecraft:iron_golem", "Lanzamiento", ATTACK, MELEE, "Manda al enemigo al cielo (12)", "Golem de hierro: un golpe que manda al enemigo al cielo.", p -> strike(p, 3.5, 12, 1.6));
        register("minecraft:snow_golem", "Tormenta de nieve", CONTROL, MEDIUM, "Nieve que ralentiza 3 s", "Golem de nieve: una lluvia de bolas de nieve que ralentiza donde apuntas.", p -> snowStorm(p));
        register("minecraft:wolf", "Manada", SUMMON, AROUND, "2 lobos aliados 30 s", "Lobo: dos lobos aliados te acompañan 30 s.", p -> summon(p, EntityType.WOLF, 2, 600));
        register("minecraft:bee", "Aguijón", ATTACK, MELEE, "Picadura venenosa", "Abeja: picas y envenenas a lo que tienes delante.", p -> { lookTarget(p, 4).ifPresent(t -> t.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 1))); return strike(p, 3, 6, 0.2); });
        register("minecraft:polar_bear", "Zarpazo", ATTACK, MELEE, "Golpe que empuja (10)", "Oso polar: un zarpazo fuerte que empuja.", p -> strike(p, 3.5, 10, 0.7));
        register("minecraft:llama", "Escupitajo", ATTACK, MEDIUM, "Un escupitajo", "Llama: escupes a lo que apuntas.", p -> spit(p));
        register("minecraft:trader_llama", "Escupitajo", ATTACK, MEDIUM, "Un escupitajo", "Llama del comerciante: escupes a lo que apuntas.", p -> spit(p));
        register("minecraft:goat", "Embestida", CONTROL, SHORT, "Empujón enorme", "Cabra: un empujón enorme hacia delante.", p -> dash(p, 1.5, false, 6, 0.9));
        register("minecraft:fox", "Salto de zorro", MOVE, SELF, "Salto alto y largo", "Zorro: un salto alto y largo.", p -> leap(p, 1.2, 0.9));
        register("minecraft:frog", "Lengua", CONTROL, MEDIUM, "Atrae al enemigo", "Rana: atraes al enemigo hacia ti con la lengua.", p -> pull(p, 14, 2));
        register("minecraft:squid", "Tinta", CONTROL, AROUND, "Ceguera alrededor", "Calamar: ciegas a los que están a tu alrededor.", p -> aura(p, 7, new MobEffectInstance(MobEffects.BLINDNESS, 120)));
        register("minecraft:glow_squid", "Destello", UTILITY, AROUND, "Brillo a través de paredes", "Calamar brillante: los seres cercanos brillan y se ven a través de las paredes.", p -> aura(p, 32, new MobEffectInstance(MobEffects.GLOWING, 300)));
        register("minecraft:pufferfish", "Púas", AREA, AROUND, "Veneno alrededor", "Pez globo: envenenas a todos a tu alrededor.", p -> aura(p, 5, new MobEffectInstance(MobEffects.POISON, 160, 1)));
        register("minecraft:bat", "Ecolocalización", UTILITY, AROUND, "Seres brillan + visión nocturna", "Murciélago: brillan todos los seres cercanos y ves en la oscuridad.", p -> { buff(p, new MobEffectInstance(MobEffects.NIGHT_VISION, 600)); return aura(p, 32, new MobEffectInstance(MobEffects.GLOWING, 300)); });
        register("minecraft:dolphin", "Gracia del delfín", MOVE, SELF, "Nado rapidísimo", "Delfín: nadas rapidísimo y respiras bajo el agua.", p -> buff(p, new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 600), new MobEffectInstance(MobEffects.WATER_BREATHING, 600)));
        register("minecraft:turtle", "Caparazón", DEFENSE, SELF, "Resistencia III", "Tortuga: Resistencia III unos segundos.", p -> buff(p, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 120, 2)));
        register("minecraft:axolotl", "Hacerse el muerto", HEAL, SELF, "Regeneración II", "Ajolote: Regeneración II.", p -> buff(p, new MobEffectInstance(MobEffects.REGENERATION, 200, 1)));
        register("minecraft:cat", "Siete vidas", DEFENSE, SELF, "Sin caída, velocidad, creepers huyen", "Gato: 20 s sin daño de caída, con velocidad, y los creepers huyen de ti.", p -> sevenLives(p));
        register("minecraft:ocelot", "Siete vidas", DEFENSE, SELF, "Sin caída, velocidad, creepers huyen", "Ocelote: 20 s sin daño de caída, con velocidad, y los creepers huyen de ti.", p -> sevenLives(p));
        for (String horse : List.of("horse", "donkey", "mule", "skeleton_horse", "zombie_horse", "camel"))
            register("minecraft:" + horse, "Galope", MOVE, SELF, "Carrera larga", "Montura: una carrera larga y rápida (Velocidad III 10 s).", p -> { buff(p, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 2)); return dash(p, 1.4, false, 0, 0); });
        register("minecraft:rabbit", "Brinco", BUFF, SELF, "Salto III", "Conejo: Salto III.", p -> buff(p, new MobEffectInstance(MobEffects.JUMP, 300, 2)));
        register("minecraft:chicken", "Plumas", MOVE, SELF, "Caída lenta", "Gallina: caída lenta.", p -> buff(p, new MobEffectInstance(MobEffects.SLOW_FALLING, 400)));
        register("minecraft:parrot", "Plumas", MOVE, SELF, "Caída lenta", "Loro: caída lenta.", p -> buff(p, new MobEffectInstance(MobEffects.SLOW_FALLING, 400)));
        register("minecraft:cow", "Leche", HEAL, SELF, "Cura y limpia efectos", "Vaca: te quitas los efectos malos y te curas.", p -> milk(p, 6));
        register("minecraft:mooshroom", "Estofado", HEAL, SELF, "Cura y limpia efectos", "Champiñaca: te quitas los efectos malos y te curas.", p -> milk(p, 8));
        register("minecraft:strider", "Paso de lava", DEFENSE, SELF, "Resistencia al fuego larga", "Lavagante: resistencia al fuego larga.", p -> buff(p, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200)));
        register("minecraft:allay", "Recolector", UTILITY, AROUND, "Atrae objetos", "Allay: atraes los objetos sueltos a tu alrededor.", p -> collect(p));
        register("minecraft:villager", "Héroe de la aldea", UTILITY, SELF, "Descuentos", "Aldeano: los aldeanos te hacen descuento.", p -> buff(p, new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 2400)));
        register("minecraft:wandering_trader", "Mercader escurridizo", UTILITY, SELF, "Invisibilidad", "Comerciante errante: te vuelves invisible.", p -> buff(p, new MobEffectInstance(MobEffects.INVISIBILITY, 300)));
        for (String simple : List.of("pig", "sheep", "panda", "sniffer", "cod", "salmon", "tropical_fish", "tadpole"))
            register("minecraft:" + simple, "Buena comida", HEAL, SELF, "Saturación", "Un buff pequeño: saturación y un poco de vida.", p -> { p.getFoodData().eat(6, 0.8F); p.heal(2); sound(p, SoundEvents.GENERIC_EAT); return true; });
        // ---------------------------------------------------------------- recharges that differ from their kind
        recharge("minecraft:creeper", 200);
        recharge("minecraft:slime", 100); recharge("minecraft:magma_cube", 100);
        recharge("minecraft:vex", 200);
        recharge("minecraft:spider", 400);
        recharge("minecraft:warden", 120);
        recharge("minecraft:wither", 240);
        recharge("minecraft:ender_dragon", 160);
        recharge("minecraft:evoker", 400);
        recharge("smartcraft:darkgo", MatiasBalance.DARKGO_SWORD_RECHARGE);
    }

    // ================================================================== Exio's copied vital points
    @SubscribeEvent
    public static void vitalHit(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getSource().getDirectEntity() != p) return;
        var v = VITALS.get(p.getUUID());
        if (v == null) return;
        if (v[0] <= 0 || CharacterAbilities.now(p) > v[1]) { VITALS.remove(p.getUUID()); return; }
        v[0]--;
        var target = event.getEntity();
        target.setHealth(Math.max(0.5F, target.getHealth() - 6));
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 12, .3, .3, .3, .2);
    }

    // ================================================================== scheduler and states (server tick)
    private record Task(UUID player, long at, float boost, Consumer<ServerPlayer> run) {}
    private static final List<Task> TASKS = new ArrayList<>();
    private record Rush(UUID target, long start, float boost) {}
    private static final Map<UUID, Rush> RUSHES = new HashMap<>();
    /** Slime slam: start, burns (1/0), has left the ground (1/0), multiplier of its hits (float bits). */
    private static final Map<UUID, long[]> SLAMS = new HashMap<>();
    private record Minion(UUID owner, long end) {}
    private static final Map<UUID, Minion> MINIONS = new HashMap<>();

    static void later(ServerPlayer p, int ticks, Consumer<ServerPlayer> run) { TASKS.add(new Task(p.getUUID(), CharacterAbilities.now(p) + ticks, boost, run)); }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        long now = server.overworld().getGameTime();
        if (!TASKS.isEmpty()) {
            for (var task : new ArrayList<>(TASKS)) {
                if (task.at > now) continue;
                TASKS.remove(task);
                ServerPlayer p = server.getPlayerList().getPlayer(task.player);
                if (p == null) for (var level : server.getAllLevels()) if (level.getPlayerByUUID(task.player) instanceof ServerPlayer found) p = found;
                if (p == null || !p.isAlive()) continue;
                final var player = p;
                boosted(task.boost, () -> { task.run.accept(player); return true; });
            }
        }
        for (var it = RUSHES.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            var p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !p.isAlive()) { it.remove(); continue; }
            var target = ((ServerLevel) p.level()).getEntity(e.getValue().target);
            long age = now - e.getValue().start;
            Vec3 at = target instanceof LivingEntity l && l.isAlive() ? l.position().add(0, l.getBbHeight() / 2, 0) : null;
            if (at == null || p.position().add(0, 1, 0).distanceTo(at) < 2.6 || age > 40) {
                it.remove();
                boosted(e.getValue().boost, () -> blast(p, p.position().add(0, 1, 0), 4.5, 16));
                p.fallDistance = 0;
                continue;
            }
            var dir = at.subtract(p.position().add(0, 1, 0)).normalize();
            p.setDeltaMovement(dir.scale(1.1).add(0, 0.08, 0));
            p.hurtMarked = true;
            p.fallDistance = 0;
            ((ServerLevel) p.level()).sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY(1), p.getZ(), 4, .3, .4, .3, .01);
        }
        for (var it = SLAMS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            var p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !p.isAlive()) { it.remove(); continue; }
            long[] s = e.getValue();
            long age = now - s[0];
            if (!p.onGround()) s[2] = 1;
            if (s[2] == 1 && p.onGround() && age > 4 || age > 100) {
                it.remove();
                var level = (ServerLevel) p.level();
                for (var t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(4.5, 2, 4.5), t -> !friend(p, t))) {
                    hurt(p, t, scaled(12, Float.intBitsToFloat((int) s[3])));
                    if (s[1] == 1) t.setSecondsOnFire(4);
                    var push = t.position().subtract(p.position()).normalize();
                    t.push(push.x * 0.8, 0.5, push.z * 0.8);
                }
                level.sendParticles(s[1] == 1 ? ParticleTypes.FLAME : ParticleTypes.ITEM_SLIME, p.getX(), p.getY() + 0.2, p.getZ(), 60, 2.5, .2, 2.5, .1);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 2, 0.5F);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8F, 1.4F);
                p.fallDistance = 0;
            }
        }
        if (now % 20 == 0 && !MINIONS.isEmpty()) {
            for (var it = MINIONS.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                Entity mob = null;
                for (var level : server.getAllLevels()) { mob = level.getEntity(e.getKey()); if (mob != null) break; }
                if (mob == null) { it.remove(); continue; }
                var owner = server.getPlayerList().getPlayer(e.getValue().owner);
                if (owner == null || now > e.getValue().end) {
                    ((ServerLevel) mob.level()).sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(0.5), mob.getZ(), 8, .2, .2, .2, .02);
                    mob.discard();
                    it.remove();
                    continue;
                }
                if (mob instanceof Mob m && (m.getTarget() == null || !m.getTarget().isAlive() || m.getTarget() == owner)) {
                    var foe = m.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(16), t -> t instanceof Enemy && !MINIONS.containsKey(t.getUUID()) && t.isAlive())
                            .stream().min(Comparator.comparingDouble(t -> t.distanceToSqr(owner)));
                    m.setTarget(foe.orElse(null));
                    if (foe.isEmpty() && m.distanceTo(owner) > 6) m.getNavigation().moveTo(owner, 1.2);
                }
            }
        }
    }
    /** A summoned ally enters the world: new, or saved in a chunk that unloaded with it (gone if its time passed meanwhile). */
    @SubscribeEvent
    public static void minionJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
        var tag = mob.getPersistentData();
        if (!tag.contains(MINION_UNTIL)) return;
        long until = tag.getLong(MINION_UNTIL);
        if (CharacterAbilities.now(mob) > until || !tag.hasUUID(MINION_OWNER)) event.setCanceled(true);
        else MINIONS.put(mob.getUUID(), new Minion(tag.getUUID(MINION_OWNER), until));
    }
    @SubscribeEvent
    public static void death(LivingDeathEvent event) { if (event.getEntity() instanceof ServerPlayer p) VITALS.remove(p.getUUID()); }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { VITALS.remove(event.getEntity().getUUID()); }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        TASKS.clear(); RUSHES.clear(); SLAMS.clear(); MINIONS.clear(); VITALS.clear(); GENERIC.clear();
    }
    @SubscribeEvent
    public static void minionTarget(LivingChangeTargetEvent event) {
        var m = MINIONS.get(event.getEntity().getUUID());
        var t = event.getNewTarget();
        if (m == null || t == null) return;
        if (t.getUUID().equals(m.owner) || MINIONS.containsKey(t.getUUID()) || t instanceof Player) event.setCanceled(true);
    }
    @SubscribeEvent
    public static void minionHit(LivingAttackEvent event) {
        var src = event.getSource().getEntity();
        if (src == null) return;
        var m = MINIONS.get(src.getUUID());
        if (m != null && (event.getEntity().getUUID().equals(m.owner) || event.getEntity() instanceof Player)) event.setCanceled(true);
    }
    @SubscribeEvent
    public static void detonate(ExplosionEvent.Detonate event) {
        var direct = event.getExplosion().getDirectSourceEntity();
        var caster = MatiasForeign.caster(event.getExplosion(), event.getLevel());
        if (caster == null && (direct == null || !isSafe(direct))) return;
        event.getAffectedBlocks().clear();
        var owner = caster != null ? caster : event.getExplosion().getIndirectSourceEntity();
        // Some mods' own explosions light fires without asking.
        if (owner instanceof ServerPlayer p && event.getLevel() instanceof ServerLevel level) MatiasForeign.clean(p, level, event.getExplosion().getPosition());
        event.getAffectedEntities().removeIf(e -> e == owner || owner instanceof ServerPlayer p && friend(p, e));
    }
    @SubscribeEvent
    public static void creepersFlee(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 10 != 0 || !MatiasCopies.has(p, MatiasCopies.SCARY)) return;
        for (var creeper : p.level().getEntitiesOfClass(Creeper.class, p.getBoundingBox().inflate(10))) {
            creeper.setSwellDir(-1);
            if (creeper.getTarget() == p) creeper.setTarget(null);
            var away = creeper.position().subtract(p.position()).normalize().scale(8).add(creeper.position());
            creeper.getNavigation().moveTo(away.x, away.y, away.z, 1.4);
        }
    }

    // ================================================================== building blocks
    static void sound(ServerPlayer p, SoundEvent s) { p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, 1, 1); }
    static Vec3 look(ServerPlayer p) { return p.getViewVector(1); }
    static boolean friend(ServerPlayer p, Entity e) {
        return e == p || e instanceof TamableAnimal t && t.isOwnedBy(p) || e instanceof Player o && !p.canHarmPlayer(o)
                || MINIONS.containsKey(e.getUUID()) && MINIONS.get(e.getUUID()).owner.equals(p.getUUID());
    }
    static Optional<LivingEntity> lookTarget(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), end = eye.add(look(p).scale(range));
        var block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, p.getBoundingBox().expandTowards(look(p).scale(range)).inflate(1.5),
                e -> e instanceof LivingEntity l && l.isAlive() && !friend(p, e) && !e.isSpectator());
        return hit == null ? Optional.empty() : Optional.of((LivingEntity) hit.getEntity());
    }
    static Vec3 aimPoint(ServerPlayer p, double range) {
        var t = lookTarget(p, range);
        if (t.isPresent()) return t.get().position().add(0, t.get().getBbHeight() * 0.5, 0);
        Vec3 eye = p.getEyePosition(), end = eye.add(look(p).scale(range));
        var block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return block.getType() == HitResult.Type.MISS ? end : block.getLocation();
    }
    static void hurt(ServerPlayer p, LivingEntity t, float amount) {
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), scaled(amount));
    }
    static boolean isSafe(Entity e) { return e.getPersistentData().getBoolean(SAFE); }
    static <T extends Entity> T safe(T e) { e.getPersistentData().putBoolean(SAFE, true); return e; }
    private static boolean buff(ServerPlayer p, MobEffectInstance... effects) {
        for (var e : effects) p.addEffect(e);
        sound(p, SoundEvents.ILLUSIONER_PREPARE_MIRROR);
        return true;
    }
    /** A timed kit (flags like flight or climbing, on-hit effects, effect immunities) for this ability. */
    private static boolean timed(ServerPlayer p, Component name, int ticks, List<String> flags, List<String> hits, String... immune) {
        var kit = new CompoundTag();
        kit.putLong("end", CharacterAbilities.now(p) + ticks);
        kit.putString("name", Component.Serializer.toJson(name));
        kit.put("flags", MatiasData.list(flags));
        kit.put("hits", MatiasData.list(hits));
        kit.put("immune", MatiasData.list(List.of(immune)));
        MatiasCopies.give(p, MatiasCopies.ABILITY, kit, null);
        return true;
    }
    private static boolean strength(ServerPlayer p, String name, String... hits) {
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 1));
        sound(p, SoundEvents.ZOMBIE_AMBIENT);
        return timed(p, Component.literal(name), 300, List.of(), List.of(hits));
    }
    private static boolean volleys(ServerPlayer p, int count, int gap, Consumer<ServerPlayer> shot) {
        shot.accept(p);
        for (int i = 1; i < count; i++) later(p, i * gap, shot);
        return true;
    }
    private static boolean aura(ServerPlayer p, double r, MobEffectInstance effect) {
        for (var t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> !friend(p, e))) t.addEffect(new MobEffectInstance(effect));
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY(1), p.getZ(), 40, Math.min(r, 8) / 3, .5, Math.min(r, 8) / 3, .05);
        sound(p, SoundEvents.SQUID_SQUIRT);
        return true;
    }
    static boolean strike(ServerPlayer p, double reach, float damage, double launch) {
        var look = look(p);
        var flat = new Vec3(look.x, 0, look.z).normalize();
        var level = (ServerLevel) p.level();
        for (var t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach), e -> !friend(p, e))) {
            var to = t.position().subtract(p.position());
            if (to.length() > reach + t.getBbWidth() || to.normalize().dot(flat) < 0.4) continue;
            hurt(p, t, damage);
            t.push(flat.x * 0.6, launch, flat.z * 0.6);
            t.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + flat.x * 1.5, p.getY(0.6), p.getZ() + flat.z * 1.5, 3, .4, .2, .4, 0);
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP);
        return true;
    }
    static boolean dash(ServerPlayer p, double speed, boolean free, float damage, double launch) {
        var look = look(p);
        var v = free ? look.scale(speed) : new Vec3(look.x, 0, look.z).normalize().scale(speed).add(0, 0.2, 0);
        p.setDeltaMovement(v);
        p.hurtMarked = true;
        p.fallDistance = 0;
        if (damage > 0) {
            var path = p.getBoundingBox().expandTowards(v.scale(4)).inflate(1);
            for (var t : p.level().getEntitiesOfClass(LivingEntity.class, path, e -> !friend(p, e))) { hurt(p, t, damage); t.push(v.x * 0.5, 0.35 + launch, v.z * 0.5); t.hurtMarked = true; }
        }
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY(0.3), p.getZ(), 10, .3, .1, .3, .02);
        sound(p, SoundEvents.PLAYER_ATTACK_KNOCKBACK);
        return true;
    }
    private static boolean leap(ServerPlayer p, double forward, double up) {
        var look = look(p);
        p.setDeltaMovement(new Vec3(look.x, 0, look.z).normalize().scale(forward).add(0, up, 0));
        p.hurtMarked = true;
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 30, 0, false, false));
        sound(p, SoundEvents.FOX_AGGRO);
        return true;
    }
    private static boolean blink(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), dir = look(p);
        var hit = p.level().clip(new ClipContext(eye, eye.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 to = hit.getLocation().subtract(dir.scale(0.8));
        for (double dy = -1.6; dy <= 1.2; dy += 0.4) {
            var feet = new Vec3(to.x, to.y - 1.0 + dy, to.z);
            var box = p.getBoundingBox().move(feet.subtract(p.position()));
            if (p.level().noCollision(p, box)) {
                ((ServerLevel) p.level()).sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY(1), p.getZ(), 30, .3, .6, .3, .3);
                p.teleportTo(feet.x, feet.y, feet.z);
                p.fallDistance = 0;
                p.level().playSound(null, feet.x, feet.y, feet.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1);
                return true;
            }
        }
        return false;
    }
    /** As far as he can see: the server's view distance (beyond it nothing is loaded). Only onto a block he aims at. */
    private static boolean blinkFar(ServerPlayer p) {
        double range = Math.max(64, p.server.getPlayerList().getViewDistance() * 16);
        Vec3 eye = p.getEyePosition(), dir = look(p);
        var hit = p.level().clip(new ClipContext(eye, eye.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) {
            p.displayClientMessage(Component.literal("Apunta a un bloque para teletransportarte").withStyle(net.minecraft.ChatFormatting.GRAY), true);
            return false;
        }
        return blink(p, eye.distanceTo(hit.getLocation()) + 0.5);
    }
    private static boolean randomTeleport(ServerPlayer p) {
        var r = p.getRandom();
        for (int i = 0; i < 16; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 16, y = Mth.clamp(p.getY() + r.nextInt(8) - 4, p.level().getMinBuildHeight(), p.level().getMaxBuildHeight() - 1), z = p.getZ() + (r.nextDouble() - 0.5) * 16;
            if (p.randomTeleport(x, y, z, true)) { p.fallDistance = 0; p.level().playSound(null, x, y, z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1, 1); return true; }
        }
        return false;
    }
    static Vec3 spread(ServerPlayer p, float angle) { return look(p).yRot(angle * Mth.DEG_TO_RAD); }
    private static boolean smallFireballs(ServerPlayer p, int n) {
        for (int i = 0; i < n; i++) {
            var d = spread(p, (i - (n - 1) / 2F) * 6);
            var ball = safe(new SmallFireball(p.level(), p, d.x, d.y, d.z));
            ball.setPos(p.getX() + d.x, p.getEyeY() - 0.2 + d.y, p.getZ() + d.z);
            launch(p, ball);
        }
        sound(p, SoundEvents.BLAZE_SHOOT);
        return true;
    }
    private static boolean largeFireball(ServerPlayer p) {
        var d = look(p);
        var ball = safe(new LargeFireball(p.level(), p, d.x, d.y, d.z, 2));
        ball.setPos(p.getX() + d.x * 1.5, p.getEyeY() - 0.2 + d.y * 1.5, p.getZ() + d.z * 1.5);
        launch(p, ball);
        sound(p, SoundEvents.GHAST_SHOOT);
        return true;
    }
    private static void witherSkulls(ServerPlayer p) {
        for (int i = -1; i <= 1; i++) {
            var d = spread(p, i * 8);
            var skull = safe(new WitherSkull(p.level(), p, d.x, d.y, d.z));
            skull.setPos(p.getX() + d.x, p.getEyeY() + d.y, p.getZ() + d.z);
            launch(p, skull);
        }
        sound(p, SoundEvents.WITHER_SHOOT);
    }
    private static void witherAura(ServerPlayer p) {
        for (int i = 0; i < 10; i++) later(p, i * 20, q -> {
            for (var t : q.level().getEntitiesOfClass(LivingEntity.class, q.getBoundingBox().inflate(6), e -> !friend(q, e))) t.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1));
            ((ServerLevel) q.level()).sendParticles(ParticleTypes.SMOKE, q.getX(), q.getY(1), q.getZ(), 30, 3, .5, 3, .01);
        });
    }
    private static boolean dragonBreath(ServerPlayer p) {
        var d = look(p);
        var ball = safe(new DragonFireball(p.level(), p, d.x, d.y, d.z));
        ball.setPos(p.getX() + d.x * 1.5, p.getEyeY() + d.y * 1.5, p.getZ() + d.z * 1.5);
        launch(p, ball);
        sound(p, SoundEvents.ENDER_DRAGON_SHOOT);
        return true;
    }
    private static boolean shulkerBullets(ServerPlayer p) {
        List<LivingEntity> targets = new ArrayList<>();
        lookTarget(p, 24).ifPresent(targets::add);
        p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(20), e -> !friend(p, e) && e instanceof Enemy && !targets.contains(e))
                .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(p))).limit(3).forEach(targets::add);
        if (targets.isEmpty()) return false;
        for (int i = 0; i < 3; i++) launch(p, new ShulkerBullet(p.level(), p, targets.get(i % targets.size()), Direction.Axis.Y));
        sound(p, SoundEvents.SHULKER_SHOOT);
        return true;
    }
    private static boolean fangs(ServerPlayer p) {
        var dir = new Vec3(look(p).x, 0, look(p).z).normalize();
        float yaw = (float) Mth.atan2(dir.z, dir.x);
        for (int i = 1; i <= 12; i++) {
            double x = p.getX() + dir.x * i * 1.25, z = p.getZ() + dir.z * i * 1.25;
            launch(p, new EvokerFangs(p.level(), x, p.getY(), z, yaw, i, p));
        }
        sound(p, SoundEvents.EVOKER_CAST_SPELL);
        return true;
    }
    private static boolean sonicBoom(ServerPlayer p) {
        var level = (ServerLevel) p.level();
        Vec3 eye = p.getEyePosition(), dir = look(p);
        for (int i = 1; i < 20; i++) { var at = eye.add(dir.scale(i)); level.sendParticles(ParticleTypes.SONIC_BOOM, at.x, at.y, at.z, 1, 0, 0, 0, 0); }
        for (var t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(dir.scale(20)).inflate(2), e -> !friend(p, e))) {
            var to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > 20.5 || to.normalize().dot(dir) < 0.9) continue;
            t.invulnerableTime = 0;
            t.hurt(p.damageSources().sonicBoom(p), scaled(16));
            t.push(dir.x * 1.5, 0.4, dir.z * 1.5);
        }
        sound(p, SoundEvents.WARDEN_SONIC_BOOM);
        return true;
    }
    static boolean blast(ServerPlayer p, Vec3 at, double r, float damage) {
        var level = (ServerLevel) p.level();
        for (var t : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r), e -> !friend(p, e))) {
            double d = t.position().distanceTo(at);
            if (d > r + 1) continue;
            t.invulnerableTime = 0;
            t.hurt(p.damageSources().playerAttack(p), (float) (scaled(damage) * (1 - Math.min(d, r) / (r + 1))));
            var push = t.position().subtract(at).normalize();
            t.push(push.x * 1.2, 0.6, push.z * 1.2);
            t.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2, 1);
        return true;
    }
    private static boolean kamikaze(ServerPlayer p) {
        var t = lookTarget(p, 24);
        if (t.isEmpty()) { p.displayClientMessage(Component.literal("Apunta a un enemigo para el Kamikaze").withStyle(net.minecraft.ChatFormatting.GRAY), true); return false; }
        RUSHES.put(p.getUUID(), new Rush(t.get().getUUID(), CharacterAbilities.now(p), boost));
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CREEPER_PRIMED, SoundSource.PLAYERS, 1.5F, 0.8F);
        return true;
    }
    static boolean slam(ServerPlayer p, boolean fire) {
        p.setDeltaMovement(p.getDeltaMovement().x, 1.5, p.getDeltaMovement().z);
        p.hurtMarked = true;
        SLAMS.put(p.getUUID(), new long[] {CharacterAbilities.now(p), fire ? 1 : 0, 0, Float.floatToIntBits(boost)});
        sound(p, SoundEvents.SLIME_JUMP);
        return true;
    }
    private static boolean arrows(ServerPlayer p, int n, boolean slow, int pierce) {
        for (int i = 0; i < n; i++) {
            var arrow = new Arrow(p.level(), p);
            if (slow) arrow.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1));
            if (pierce > 0) { arrow.setPierceLevel((byte) pierce); arrow.setShotFromCrossbow(true); }
            arrow.shootFromRotation(p, p.getXRot(), p.getYRot() + (i - (n - 1) / 2F) * 5, 0, pierce > 0 ? 3.2F : 3, 1);
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            launch(p, arrow);
        }
        sound(p, pierce > 0 ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT);
        return true;
    }
    private static void tridents(ServerPlayer p) {
        for (int i = -1; i <= 1; i++) {
            var t = new ThrownTrident(p.level(), p, new ItemStack(Items.TRIDENT));
            t.shootFromRotation(p, p.getXRot(), p.getYRot() + i * 6, 0, 2.5F, 1);
            t.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            launch(p, t);
        }
        sound(p, SoundEvents.TRIDENT_THROW);
    }
    private static boolean snowStorm(ServerPlayer p) {
        var at = aimPoint(p, 24);
        var r = p.getRandom();
        for (int i = 0; i < 30; i++) later(p, i * 2, q -> {
            var ball = new Snowball(q.level(), at.x + (r.nextDouble() - .5) * 6, at.y + 6, at.z + (r.nextDouble() - .5) * 6);
            ball.setOwner(q);
            ball.setDeltaMovement(0, -1, 0);
            q.level().addFreshEntity(ball);
            if (r.nextInt(5) == 0) for (var t : q.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(3.5), e -> !friend(q, e)))
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
        });
        sound(p, SoundEvents.SNOW_GOLEM_SHOOT);
        return true;
    }
    private static boolean spit(ServerPlayer p) {
        var spit = new LlamaSpit(EntityType.LLAMA_SPIT, p.level());
        spit.setOwner(p);
        spit.setPos(p.getX(), p.getEyeY() - 0.1, p.getZ());
        var d = look(p);
        spit.shoot(d.x, d.y, d.z, 1.5F, 1);
        launch(p, spit);
        sound(p, SoundEvents.LLAMA_SPIT);
        return true;
    }
    private static boolean potions(ServerPlayer p) {
        Potion[] kinds = {Potions.STRONG_POISON, Potions.STRONG_SLOWNESS, Potions.STRONG_HARMING};
        for (int i = 0; i < 3; i++) {
            var potion = new ThrownPotion(p.level(), p);
            potion.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), kinds[i]));
            potion.shootFromRotation(p, p.getXRot() - 10, p.getYRot() + (i - 1) * 10, 0, 0.9F, 1);
            launch(p, potion);
        }
        p.heal(4);
        sound(p, SoundEvents.WITCH_THROW);
        return true;
    }
    private static boolean chargedBeam(ServerPlayer p, float damage, boolean elder) {
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.BUBBLE_POP, p.getX(), p.getEyeY(), p.getZ(), 20, .4, .4, .4, .02);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 1, elder ? 0.7F : 1);
        later(p, 20, q -> {
            // Read now: he may have changed dimension while it charged.
            var level = (ServerLevel) q.level();
            var t = lookTarget(q, 20);
            Vec3 from = q.getEyePosition(), to = t.map(e -> e.getBoundingBox().getCenter()).orElse(aimPoint(q, 20));
            for (int i = 0; i <= 24; i++) { var at = from.lerp(to, i / 24.0); level.sendParticles(ParticleTypes.GLOW, at.x, at.y, at.z, 1, 0, 0, 0, 0); }
            t.ifPresent(e -> { e.invulnerableTime = 0; e.hurt(q.damageSources().indirectMagic(q, q), scaled(damage)); });
        });
        return true;
    }
    private static boolean roar(ServerPlayer p) {
        for (var t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6), e -> !friend(p, e))) {
            hurt(p, t, 6);
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 5));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 2));
            var push = t.position().subtract(p.position()).normalize();
            t.push(push.x * 1.6, 0.5, push.z * 1.6);
            t.hurtMarked = true;
        }
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.POOF, p.getX(), p.getY(0.5), p.getZ(), 40, 2, .5, 2, .1);
        sound(p, SoundEvents.RAVAGER_ROAR);
        return true;
    }
    private static boolean pull(ServerPlayer p, double range, float damage) {
        var t = lookTarget(p, range);
        if (t.isEmpty()) return false;
        var v = p.position().subtract(t.get().position());
        t.get().setDeltaMovement(v.normalize().scale(Math.min(2.2, v.length() * 0.28)).add(0, 0.35, 0));
        t.get().hurtMarked = true;
        if (damage > 0) hurt(p, t.get(), damage);
        sound(p, SoundEvents.FROG_TONGUE);
        return true;
    }
    private static boolean collect(ServerPlayer p) {
        for (var item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(16))) { item.setPos(p.getX(), p.getY() + 0.5, p.getZ()); item.setNoPickUpDelay(); }
        sound(p, SoundEvents.ALLAY_ITEM_TAKEN);
        return true;
    }
    private static boolean milk(ServerPlayer p, float heal) {
        p.heal(heal);
        p.getActiveEffects().stream().filter(e -> !e.getEffect().isBeneficial()).map(MobEffectInstance::getEffect).toList().forEach(p::removeEffect);
        sound(p, SoundEvents.COW_MILK);
        return true;
    }
    private static boolean vanish(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200));
        for (var m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p)) m.setTarget(null);
        sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE);
        return true;
    }
    private static boolean spectral(ServerPlayer p) {
        timed(p, Component.literal("Forma espectral"), 120, List.of(MatiasCopies.FLY, MatiasCopies.NO_FALL), List.of());
        for (int i = 1; i <= 12; i++) later(p, i * 10, q -> {
            for (var t : q.level().getEntitiesOfClass(LivingEntity.class, q.getBoundingBox().inflate(0.8), e -> !friend(q, e))) hurt(q, t, 5);
            ((ServerLevel) q.level()).sendParticles(ParticleTypes.SOUL, q.getX(), q.getY(0.5), q.getZ(), 4, .3, .4, .3, .01);
        });
        sound(p, SoundEvents.VEX_CHARGE);
        return true;
    }
    private static boolean sevenLives(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1));
        sound(p, SoundEvents.CAT_HISS);
        return timed(p, Component.literal("Siete vidas"), 400, List.of(MatiasCopies.NO_FALL, MatiasCopies.SCARY), List.of());
    }
    private static boolean horde(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 1));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 1));
        var t = lookTarget(p, 32);
        if (t.isPresent()) for (var z : p.level().getEntitiesOfClass(ZombifiedPiglin.class, p.getBoundingBox().inflate(24))) {
            z.setTarget(t.get());
            z.setPersistentAngerTarget(t.get().getUUID());
            z.startPersistentAngerTimer();
        }
        sound(p, SoundEvents.ZOMBIFIED_PIGLIN_ANGRY);
        return true;
    }
    private static boolean summon(ServerPlayer p, EntityType<? extends Mob> type, int count, int ticks) {
        var level = (ServerLevel) p.level();
        var target = lookTarget(p, 24).orElse(null);
        long end = CharacterAbilities.now(p) + ticks;
        for (int i = 0; i < count; i++) {
            var mob = type.create(level);
            if (mob == null) continue;
            double a = i * Math.PI * 2 / count;
            mob.moveTo(p.getX() + Math.cos(a) * 1.5, p.getY() + (mob instanceof Vex ? 1 : 0), p.getZ() + Math.sin(a) * 1.5, p.getYRot(), 0);
            if (mob instanceof Wolf wolf) wolf.tame(p);
            if (mob instanceof Vex vex) vex.setLimitedLife(ticks);
            mob.setPersistenceRequired();
            // Joining the world registers it (minionJoin).
            mob.getPersistentData().putUUID(MINION_OWNER, p.getUUID());
            mob.getPersistentData().putLong(MINION_UNTIL, end);
            level.addFreshEntity(mob);
            if (target != null) mob.setTarget(target);
            level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(0.5), mob.getZ(), 6, .2, .2, .2, .02);
        }
        sound(p, SoundEvents.EVOKER_PREPARE_SUMMON);
        return true;
    }
    private static boolean silk(ServerPlayer p) {
        var t = lookTarget(p, 20);
        if (t.isEmpty()) return false;
        t.get().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 6));
        t.get().addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 2));
        var level = (ServerLevel) p.level();
        Vec3 from = p.getEyePosition(), to = t.get().getBoundingBox().getCenter();
        for (int i = 0; i <= 16; i++) { var at = from.lerp(to, i / 16.0); level.sendParticles(ParticleTypes.WHITE_ASH, at.x, at.y, at.z, 2, .05, .05, .05, 0); }
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL, to.x, to.y, to.z, 30, .4, .7, .4, 0);
        sound(p, SoundEvents.WOOL_PLACE);
        return true;
    }
    private static boolean faceLeap(ServerPlayer p) {
        var t = lookTarget(p, 10);
        if (t.isEmpty()) return leap(p, 1.0, 0.5);
        var v = t.get().position().subtract(p.position());
        p.setDeltaMovement(v.normalize().scale(Math.min(1.6, v.length() * 0.25)).add(0, 0.4, 0));
        p.hurtMarked = true;
        t.get().addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80));
        hurt(p, t.get(), 4);
        sound(p, SoundEvents.SPIDER_AMBIENT);
        return true;
    }
    /** Darkgo's Tajo de la Realidad in miniature: the arm and sword come out behind him (client), and the sweep lands. */
    private static boolean darkgo(ServerPlayer p) {
        MatiasNetwork.sword(p);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.9F, 0.6F);
        later(p, MatiasBalance.DARKGO_SWORD_HIT - 6, q -> q.level().playSound(null, q.getX(), q.getY(), q.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2F, 0.5F));
        later(p, MatiasBalance.DARKGO_SWORD_HIT, q -> {
            var level = (ServerLevel) q.level();
            float r = MatiasBalance.DARKGO_SWORD_RADIUS;
            for (var t : level.getEntitiesOfClass(LivingEntity.class, q.getBoundingBox().inflate(r, 4, r), e -> e != q && !friend(q, e) && e.distanceToSqr(q) <= r * r)) {
                t.invulnerableTime = 0;
                hurt(q, t, MatiasBalance.DARKGO_SWORD_DAMAGE);
                t.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80));
            }
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, q.getX(), q.getY(1), q.getZ(), 16, r * .5, .3, r * .5, 0);
            level.playSound(null, q.getX(), q.getY(), q.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2, 0.5F);
            level.playSound(null, q.getX(), q.getY(), q.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8F, 1.4F);
        });
        return true;
    }
    private static boolean milkRain(ServerPlayer p) {
        var at = aimPoint(p, 24);
        var level = (ServerLevel) p.level();
        for (var t : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(4), e -> !friend(p, e))) {
            hurt(p, t, 10);
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 3, at.z, 80, 2.5, 1.5, 2.5, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 1.5F, 0.8F);
        return true;
    }
    private static boolean mute(ServerPlayer p) {
        var t = lookTarget(p, 25);
        if (t.isEmpty()) return false;
        t.get().addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 3));
        t.get().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 1));
        t.get().addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 160, 2));
        sound(p, SoundEvents.NOTE_BLOCK_BASS.value());
        return true;
    }
    private static void m16(ServerPlayer p) {
        var level = (ServerLevel) p.level();
        for (int i = 0; i < 3; i++) {
            Vec3 eye = p.getEyePosition(), dir = look(p).add(p.getRandom().nextGaussian() * .03, p.getRandom().nextGaussian() * .03, p.getRandom().nextGaussian() * .03).normalize();
            Vec3 end = eye.add(dir.scale(32));
            var block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
            var hit = ProjectileUtil.getEntityHitResult(level, p, eye, end, p.getBoundingBox().expandTowards(dir.scale(32)).inflate(1), e -> e instanceof LivingEntity && !friend(p, e));
            if (hit != null) { hurt(p, (LivingEntity) hit.getEntity(), 5); end = hit.getLocation(); }
            for (double d = 1; d < eye.distanceTo(end); d += .8) { var at = eye.add(dir.scale(d)); level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0); }
        }
        level.playSound(null, p.getX(), p.getY(), p.getZ(), net.smartgo.smartcraft.sound.ModSounds.M16_SHOT.get(), SoundSource.PLAYERS, 2, 1);
    }
}
