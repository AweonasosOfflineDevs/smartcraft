package net.smartgo.smartcraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, SmartCraft.MOD_ID);
    public static final RegistryObject<EntityType<SmartZombie>> SMART_ZOMBIE = TYPES.register("smart_zombie",
            () -> EntityType.Builder.of(SmartZombie::new, MobCategory.MONSTER).sized(0.6F, 1.95F)
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":smart_zombie"));
    public static final RegistryObject<EntityType<SmartSkeleton>> SMART_SKELETON = TYPES.register("smart_skeleton",
            () -> EntityType.Builder.of(SmartSkeleton::new, MobCategory.MONSTER).sized(0.6F, 1.99F)
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":smart_skeleton"));
    public static final RegistryObject<EntityType<SmartCreeper>> SMART_CREEPER = TYPES.register("smart_creeper",
            () -> EntityType.Builder.of(SmartCreeper::new, MobCategory.MONSTER).sized(0.6F, 1.7F)
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":smart_creeper"));
    public static final RegistryObject<EntityType<Cownnodi>> COWNNODI = TYPES.register("cownnodi",
            () -> EntityType.Builder.of(Cownnodi::new, MobCategory.CREATURE).sized(0.9F, 1.4F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":cownnodi"));
    public static final RegistryObject<EntityType<Esocristian>> ESOCRISTIAN = TYPES.register("esocristian",
            () -> EntityType.Builder.of(Esocristian::new, MobCategory.CREATURE).sized(0.6F, 1.8F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":esocristian"));
    public static final RegistryObject<EntityType<Esocheems>> ESOCHEEMS = TYPES.register("esocheems",
            () -> EntityType.Builder.of(Esocheems::new, MobCategory.CREATURE).sized(0.75F, 1.25F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":esocheems"));

    /** The cuy (guinea pig): Overworld animal, six coat variants, tamed with seeds. */
    public static final RegistryObject<EntityType<Cuy>> CUY = TYPES.register("cuy",
            () -> EntityType.Builder.of(Cuy::new, MobCategory.CREATURE).sized(0.4F, 0.4F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":cuy"));

    /** Darkgo, the boss (spawn egg for now; three phases, see docs/darkgo.md). Fire immune, never despawns. */
    public static final RegistryObject<EntityType<Darkgo>> DARKGO = TYPES.register("darkgo",
            () -> EntityType.Builder.of(Darkgo::new, MobCategory.MONSTER).sized(0.7F, 2.1F).fireImmune()
                    .clientTrackingRange(16).updateInterval(1).build(SmartCraft.MOD_ID + ":darkgo"));

    /** Darkgo's copies in phase 3: the Rollback's checkpoint and the Copias corruptas (entity/DarkgoGhost). */
    public static final RegistryObject<EntityType<DarkgoGhost>> DARKGO_GHOST = TYPES.register("darkgo_ghost",
            () -> EntityType.Builder.<DarkgoGhost>of(DarkgoGhost::new, MobCategory.MISC).sized(0.7F, 2.1F).fireImmune().noSave()
                    .clientTrackingRange(10).updateInterval(1).build(SmartCraft.MOD_ID + ":darkgo_ghost"));

    /** TenkSit: peaceful frog-like blob of the Aweonaso Groove; drops Malla de Frog (docs/tenksit.md). */
    public static final RegistryObject<EntityType<Tenksit>> TENKSIT = TYPES.register("tenksit",
            () -> EntityType.Builder.of(Tenksit::new, MobCategory.CREATURE).sized(0.9F, 1.0F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":tenksit"));

    /** Alanreyes, rey de la Sapofuerte: player-sized shapeshifter, placed only by AlanreyesDirector (docs/alanreyes.md). */
    public static final RegistryObject<EntityType<Alanreyes>> ALANREYES = TYPES.register("alanreyes",
            () -> EntityType.Builder.of(Alanreyes::new, MobCategory.MONSTER).sized(0.6F, 1.8F).fireImmune()
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":alanreyes"));
    /** Alanreyes, rey de la Sapofuerte: the throne boss, four times his size. */
    public static final RegistryObject<EntityType<AlanreyesKing>> ALANREYES_KING = TYPES.register("alanreyes_rey",
            () -> EntityType.Builder.of(AlanreyesKing::new, MobCategory.MONSTER)
                    .sized(0.6F * AlanreyesBalance.KING_SCALE, 1.8F * AlanreyesBalance.KING_SCALE).fireImmune()
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":alanreyes_rey"));

    /** A head Alanreyes' eggs left alive, on spider legs (Piso 4). */
    public static final RegistryObject<EntityType<HeadCrawler>> HEAD_CRAWLER = TYPES.register("head_crawler",
            () -> EntityType.Builder.of(HeadCrawler::new, MobCategory.MONSTER).sized(0.5F, 0.5F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":head_crawler"));

    /** What comes out of the Rift in the ring's Sector VI: it steps from one place to another (docs/sector-6-contencion.md). */
    public static final RegistryObject<EntityType<RiftStalker>> RIFT_STALKER = TYPES.register("rift_stalker",
            () -> EntityType.Builder.of(RiftStalker::new, MobCategory.MONSTER).sized(0.7F, 2.3F).fireImmune()
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":rift_stalker"));

    /** The drones and the commander of the ring's Sector VIII (docs/sector-8-mando.md). */
    public static final RegistryObject<EntityType<SentinelDrone>> SENTINEL_DRONE = TYPES.register("sentinel_drone",
            () -> EntityType.Builder.of(SentinelDrone::new, MobCategory.MONSTER).sized(0.8F, 0.8F)
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":sentinel_drone"));
    public static final RegistryObject<EntityType<SmartCommander>> SMART_COMMANDER = TYPES.register("smart_commander",
            () -> EntityType.Builder.of(SmartCommander::new, MobCategory.MONSTER).sized(1.2F, 3.2F).fireImmune()
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":smart_commander"));
    /** The siege walker of the ring's hangar, and its machines while they move: the crane's load and the ship (docs/sector-1-hangar.md). */
    public static final RegistryObject<EntityType<SiegeWalker>> SIEGE_WALKER = TYPES.register("siege_walker",
            () -> EntityType.Builder.of(SiegeWalker::new, MobCategory.MONSTER).sized(5, 9).fireImmune()
                    .clientTrackingRange(10).updateInterval(1).build(SmartCraft.MOD_ID + ":siege_walker"));
    public static final RegistryObject<EntityType<SmartMachine>> SMART_MACHINE = TYPES.register("smart_machine",
            () -> EntityType.Builder.<SmartMachine>of(SmartMachine::new, MobCategory.MISC).sized(4, 4).fireImmune().noSave().noSummon()
                    .clientTrackingRange(16).updateInterval(1).build(SmartCraft.MOD_ID + ":smart_machine"));
    /** A keeper of the silence in the ring's Sector VII: blindfolded, it hunts by ear (docs/sector-7-archivo.md). */
    public static final RegistryObject<EntityType<SilentKeeper>> SILENT_KEEPER = TYPES.register("silent_keeper",
            () -> EntityType.Builder.of(SilentKeeper::new, MobCategory.MONSTER).sized(0.8F, 2.6F)
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":silent_keeper"));

    /** Smart guardian: what the factory of the ring's Sector V turns out; also a bigger, armoured one (docs/sector-5-fabrica.md). */
    public static final RegistryObject<EntityType<SmartGuardian>> SMART_GUARDIAN = TYPES.register("smart_guardian",
            () -> EntityType.Builder.of(SmartGuardian::new, MobCategory.MONSTER).sized(0.9F, 2.1F).fireImmune()
                    .clientTrackingRange(8).build(SmartCraft.MOD_ID + ":smart_guardian"));

    /** Alanreyes' silk cocoon around a player on Piso 3 (no AI, no attributes, not saved). */
    public static final RegistryObject<EntityType<SilkCocoon>> SILK_COCOON = TYPES.register("silk_cocoon",
            () -> EntityType.Builder.<SilkCocoon>of(SilkCocoon::new, MobCategory.MISC).sized(1.0F, 2.25F).fireImmune()
                    .clientTrackingRange(8).updateInterval(4).build(SmartCraft.MOD_ID + ":silk_cocoon"));

    /** La Pulga's ball after the kick (no AI, no attributes). */
    public static final RegistryObject<EntityType<PulgaBall>> PULGA_BALL = TYPES.register("pulga_ball",
            () -> EntityType.Builder.<PulgaBall>of(PulgaBall::new, MobCategory.MISC).sized(0.5F, 0.5F)
                    .clientTrackingRange(8).updateInterval(1).setShouldReceiveVelocityUpdates(true).build(SmartCraft.MOD_ID + ":pulga_ball"));

    /** Kannodi's Lactosil milk missile (no AI, no attributes). */
    public static final RegistryObject<EntityType<MilkMissile>> MILK_MISSILE = TYPES.register("milk_missile",
            () -> EntityType.Builder.<MilkMissile>of(MilkMissile::new, MobCategory.MISC).sized(0.35F, 0.35F)
                    .clientTrackingRange(8).updateInterval(1).setShouldReceiveVelocityUpdates(true).build(SmartCraft.MOD_ID + ":milk_missile"));
    /** Matiasmanco's thrown book (A Offliner's Secret). */
    public static final RegistryObject<EntityType<MatiasBook>> MATIAS_BOOK = TYPES.register("matias_book",
            () -> EntityType.Builder.<MatiasBook>of(MatiasBook::new, MobCategory.MISC).sized(0.5F, 0.5F)
                    .clientTrackingRange(8).updateInterval(1).setShouldReceiveVelocityUpdates(true).build(SmartCraft.MOD_ID + ":matias_book"));
    /** AngelWD's bomb in flight (thrown by him or by a player). */
    public static final RegistryObject<EntityType<AngelwdBomb>> ANGELWD_BOMB = TYPES.register("angelwd_bomb",
            () -> EntityType.Builder.<AngelwdBomb>of(AngelwdBomb::new, MobCategory.MISC).sized(0.25F, 0.25F)
                    .clientTrackingRange(4).updateInterval(10).build(SmartCraft.MOD_ID + ":angelwd_bomb"));

    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
        event.put(COWNNODI.get(), Cownnodi.createAttributes().build());
        event.put(ESOCRISTIAN.get(), Esocristian.createAttributes().build());
        event.put(ESOCHEEMS.get(), Esocheems.createAttributes().build());
        event.put(SMART_ZOMBIE.get(), net.minecraft.world.entity.monster.Zombie.createAttributes().build());
        event.put(SMART_SKELETON.get(), net.minecraft.world.entity.monster.AbstractSkeleton.createAttributes().build());
        event.put(SMART_CREEPER.get(), SmartCreeper.createAttributes().build());
        event.put(DARKGO.get(), Darkgo.createAttributes().build());
        event.put(CUY.get(), Cuy.createAttributes().build());
        event.put(ALANREYES.get(), Alanreyes.createAttributes().build());
        event.put(ALANREYES_KING.get(), AlanreyesKing.createAttributes().build());
        event.put(HEAD_CRAWLER.get(), HeadCrawler.createAttributes().build());
        event.put(RIFT_STALKER.get(), RiftStalker.createAttributes().build());
        event.put(SILENT_KEEPER.get(), SilentKeeper.createAttributes().build());
        event.put(SENTINEL_DRONE.get(), SentinelDrone.createAttributes().build());
        event.put(SMART_COMMANDER.get(), SmartCommander.createAttributes().build());
        event.put(SIEGE_WALKER.get(), SiegeWalker.createAttributes().build());
        event.put(SMART_GUARDIAN.get(), SmartGuardian.createAttributes().build());
        event.put(TENKSIT.get(), Tenksit.createAttributes().build());
    }
    @SubscribeEvent public static void spawns(SpawnPlacementRegisterEvent event) {
        event.register(SMART_ZOMBIE.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                net.minecraft.world.entity.monster.Monster::checkMonsterSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(SMART_SKELETON.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                net.minecraft.world.entity.monster.Monster::checkMonsterSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(SMART_CREEPER.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                net.minecraft.world.entity.monster.Monster::checkMonsterSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(COWNNODI.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Cownnodi::canSpawn, SpawnPlacementRegisterEvent.Operation.REPLACE);
        // Same Smart ground rules as Cownnodi, in the same biome.
        event.register(ESOCRISTIAN.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Cownnodi::canSpawn, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(TENKSIT.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Cownnodi::canSpawn, SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(ESOCHEEMS.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Cownnodi::canSpawn, SpawnPlacementRegisterEvent.Operation.REPLACE);
        // Like vanilla animals: on grass, in the light.
        event.register(CUY.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                net.minecraft.world.entity.animal.Animal::checkAnimalSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
    }
}
