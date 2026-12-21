package net.smartgo.smartcraft.gametest;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.entity.Alanreyes;
import net.smartgo.smartcraft.entity.AlanreyesDirector;
import net.smartgo.smartcraft.worldgen.*;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon.*;

/** Floor tracking, the protection of the Sapofuerte and where Alanreyes may appear. */
@GameTestHolder("smartcraft_dungeon")
@PrefixGameTestTemplate(false)
public final class SapofuerteGameTests {
    /** Every room and well resolves to its own floor, in every rotation and depth; the tower is not a floor. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void levelAtFollowsTheFloors(GameTestHelper helper) {
        for (long seed : new long[] {5, 77, 9001}) for (int descent : new int[] {0, 9}) for (var rotation : Rotation.values()) {
            var site = new Site(new BlockPos(1000, 40, -2000), rotation, SmartUndergroundDungeon.withDescent(SmartUndergroundDungeon.layout(seed), descent));
            for (var room : site.layout().rooms()) {
                var feet = site.world(new BlockPos(room.x(), room.floor() + 1 - (room.style() == SmartUndergroundDungeon.THRONE ? SmartUndergroundDungeon.THRONE_SINK : 0), room.z()));
                helper.assertTrue(SmartUndergroundDungeon.levelAt(site, feet) == room.level(),
                        "Room " + room.id() + " of level " + room.level() + " read as " + SmartUndergroundDungeon.levelAt(site, feet));
                helper.assertTrue(site.local(feet).equals(new BlockPos(room.x(), feet.getY() - site.bottom().getY(), room.z())), "local() must invert world()");
            }
            for (var well : site.layout().wells()) {
                // Half-way down the shaft the player already counts as being on the floor below.
                int y = (site.layout().floor(well.level()) + site.layout().floor(well.level() + 1)) / 2;
                helper.assertTrue(SmartUndergroundDungeon.levelAt(site, site.world(new BlockPos(well.x(), y, well.z()))) == well.level() + 1,
                        "A player falling down a well belongs to the floor below");
            }
            helper.assertTrue(SmartUndergroundDungeon.levelAt(site, site.entranceFeet()) == -1, "The tower is not a floor");
            helper.assertTrue(SmartUndergroundDungeon.levelAt(site, site.world(new BlockPos(150, -11, 0))) == -1, "Outside the footprint");
        }
        helper.succeed();
    }

    /** Walls of a generated Sapofuerte survive explosions and are protected; furnishings are not. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 2400)
    public static void generatedWallsResistExplosions(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var found = generatedCorridor(level);
        helper.assertTrue(found != null, "No Sapofuerte in the search area");
        var site = found.site(); var wall = found.wall();
        var wallState = level.getBlockState(wall);
        helper.assertTrue(!wallState.isAir() && SapofuerteProtection.isProtected(level, wall, wallState), "Maze wall must be protected: " + wallState);
        level.explode(null, wall.getX() + 0.5, wall.getY() + 0.5, wall.getZ() + 0.5, 6, Level.ExplosionInteraction.TNT);
        helper.assertTrue(level.getBlockState(wall).equals(wallState), "An explosion broke the maze wall");
        // The ceiling and floor of the corridor held as well.
        var feet = found.feet();
        helper.assertTrue(!level.getBlockState(feet.below()).isAir() && !level.getBlockState(feet.above(SmartUndergroundDungeon.MAZE_HEIGHT)).isAir(),
                "The explosion opened the corridor's floor or ceiling");
        // A chest of the complex stays breakable.
        for (var t : site.layout().treasures()) {
            var p = site.world(t.local());
            if (!level.isLoaded(p) || !level.getBlockState(p).is(Blocks.CHEST)) continue;
            helper.assertTrue(!SapofuerteProtection.isProtected(level, p, level.getBlockState(p)), "Chests must stay breakable");
            break;
        }
        // A block placed by a player is never protected.
        level.setBlock(feet, Blocks.COBBLESTONE.defaultBlockState(), 3);
        helper.assertTrue(!SapofuerteProtection.isProtected(level, feet, level.getBlockState(feet)), "Player blocks are not protected");
        level.setBlock(feet, Blocks.AIR.defaultBlockState(), 3);
        helper.succeed();
    }

    /** Alanreyes appears in a corridor of the quarry's floor, within reach and out of their sight. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 2400)
    public static void alanreyesAppearsOutOfSight(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var found = generatedCorridor(level);
        helper.assertTrue(found != null, "No Sapofuerte in the search area");
        var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        var feet = found.feet();
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        player.setYHeadRot(0);
        int misses = 0;
        for (float yaw = 0; yaw < 360; yaw += 45) {
            player.setYRot(yaw); player.setYHeadRot(yaw);
            var spot = AlanreyesDirector.spot(level, found.site(), 1, player, List.of(player));
            if (spot == null) { misses++; continue; }
            double d = Math.hypot(spot.x - player.getX(), spot.z - player.getZ());
            helper.assertTrue(d >= 10 && d <= 26, "Spot out of reach: " + d);
            helper.assertTrue(!Alanreyes.sees(player, spot, 1.8), "The quarry can see the spot " + spot);
            helper.assertTrue(SmartUndergroundDungeon.levelAt(found.site(), BlockPos.containing(spot)) == 1, "Spot on another floor");
        }
        helper.assertTrue(misses < 8, "No hidden corridor spot around the player at all");
        helper.succeed();
    }

    /** Piso 3: a piston door rises in an opening near the player, and it cannot be broken. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void pistonDoorsShutOpeningsOnPisoThree(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var found = generatedCorridor(level, net.smartgo.smartcraft.worldgen.SapofuerteDoors.LEVEL);
        helper.assertTrue(found != null, "No Sapofuerte in the search area");
        var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        var feet = found.feet();
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        var centre = new ChunkPos(feet);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) level.getChunk(centre.x + x, centre.z + z);
        helper.assertTrue(net.smartgo.smartcraft.worldgen.SapofuerteDoors.close(level, found.site(), List.of(player)), "No opening to shut near the player");
        helper.succeedWhen(() -> {
            int metal = 0;
            for (var pos : BlockPos.betweenClosed(feet.offset(-24, -1, -24), feet.offset(24, 4, 24))) {
                if (!net.smartgo.smartcraft.worldgen.SapofuerteDoors.isDoor(level, pos)) continue;
                var state = level.getBlockState(pos);
                if (!state.isAir()) {
                    metal++;
                    helper.assertTrue(net.smartgo.smartcraft.worldgen.SapofuerteProtection.isProtected(level, pos, state), "Door block not protected");
                }
            }
            helper.assertTrue(metal >= 6, "The door has not risen: " + metal + " blocks");
        });
    }

    /**
     * La Capullera: imprisoning builds the chamber if this complex predates it, wraps the player in a cocoon in the
     * middle, the spawners and the lever cannot be broken, the tunnel reaches a maze corridor, blows tear the cocoon
     * open, and the hidden lever sinks the metal wall.
     */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void capulleraWrapsAndLetsOut(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var found = generatedCorridor(level, SapofuerteCocoonChamber.LEVEL);
        helper.assertTrue(found != null, "No Sapofuerte in the search area");
        var site = found.site();
        // A fake player does not load chunks: keep the chamber's chunks ticking so the cocoon is there.
        var box = SapofuerteCocoonChamber.interior(site).inflate(16);
        List<ChunkPos> forced = new ArrayList<>();
        for (int cx = ((int) Math.floor(box.minX)) >> 4; cx <= ((int) Math.floor(box.maxX)) >> 4; cx++)
            for (int cz = ((int) Math.floor(box.minZ)) >> 4; cz <= ((int) Math.floor(box.maxZ)) >> 4; cz++) {
                level.setChunkForced(cx, cz, true); forced.add(new ChunkPos(cx, cz));
            }
        helper.runAfterDelay(5, () -> capullera(helper, level, found, forced));
    }
    private static void capullera(GameTestHelper helper, ServerLevel level, Corridor found, List<ChunkPos> forced) {
        var site = found.site();
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "capullo_test"));
        var feet = found.feet();
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        helper.assertTrue(SapofuerteCocoonChamber.imprison(level, site, player), "Could not imprison");
        // In the chamber, counted as Piso 3, wrapped.
        helper.assertTrue(SmartUndergroundDungeon.levelAt(site, player.blockPosition()) == SapofuerteCocoonChamber.LEVEL, "Chamber is not Piso 3");
        helper.assertTrue(SapofuerteCocoonChamber.interior(site).contains(player.position()), "Player not inside the chamber");
        var cocoons = level.getEntitiesOfClass(net.smartgo.smartcraft.entity.SilkCocoon.class, player.getBoundingBox().inflate(1));
        helper.assertTrue(cocoons.size() == 1 && cocoons.get(0).occupantId() == player.getId(), "No cocoon around the player");
        helper.assertTrue(net.smartgo.smartcraft.entity.SilkCocoon.wrapped(player), "Player not wrapped");
        // Unbreakable spawners and lever; the chamber's way out is shut.
        for (int k = 0; k < 4; k++) {
            var spawner = SapofuerteCocoonChamber.spawner(site, k);
            helper.assertTrue(level.getBlockState(spawner).is(Blocks.SPAWNER), "Missing spawner " + k);
            helper.assertTrue(SapofuerteProtection.isProtected(level, spawner, level.getBlockState(spawner)), "Spawner " + k + " can be broken");
        }
        var lever = SapofuerteCocoonChamber.lever(site);
        helper.assertTrue(level.getBlockState(lever).is(Blocks.LEVER), "Missing lever");
        helper.assertTrue(SapofuerteProtection.isProtected(level, lever, level.getBlockState(lever)), "Lever can be broken");
        helper.assertTrue(!SapofuerteCocoonChamber.open(level, site), "The way out starts open");
        // The tunnel: walkable from the doorway to the middle of the last maze cell.
        int f = site.layout().floor(SapofuerteCocoonChamber.LEVEL);
        for (int x = SapofuerteCocoonChamber.CX - SapofuerteCocoonChamber.HALF - 2; x >= SmartUndergroundDungeon.MAZE_MIN_X + 139; x--) {
            var at = site.world(new BlockPos(x, f + 1, SapofuerteCocoonChamber.CZ));
            helper.assertTrue(level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir(), "Tunnel blocked at local x " + x);
        }
        // A friend tears it open from outside.
        var friend = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "amigo_test"));
        var cocoon = cocoons.get(0);
        for (int k = 0; k < 7; k++) cocoon.hurt(friend.damageSources().playerAttack(friend), 1);
        helper.assertTrue(cocoon.isRemoved() && !net.smartgo.smartcraft.entity.SilkCocoon.wrapped(player), "The cocoon did not burst");
        // The cobweb hiding the lever tears with one bare-handed punch.
        BlockPos web = null;
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (level.getBlockState(lever.relative(d)).is(Blocks.COBWEB)) web = lever.relative(d);
        helper.assertTrue(web != null, "No cobweb in front of the lever");
        net.minecraftforge.common.ForgeHooks.onLeftClickBlock(friend, web, net.minecraft.core.Direction.UP,
                net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        helper.assertTrue(level.getBlockState(web).isAir(), "The cobweb did not tear with one punch");
        // The lever sinks the wall; once nobody is inside, everything goes back: wall shut, lever down, cobweb back.
        level.setBlock(lever, level.getBlockState(lever).setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), 3);
        boolean[] opened = {false};
        var tornWeb = web;
        helper.succeedWhen(() -> {
            if (SapofuerteCocoonChamber.open(level, site)) opened[0] = true;
            helper.assertTrue(opened[0], "The lever did not open the way out");
            helper.assertTrue(!SapofuerteCocoonChamber.open(level, site), "The way out did not shut again");
            helper.assertTrue(level.getBlockState(tornWeb).is(Blocks.COBWEB), "The cobweb did not grow back");
            helper.assertTrue(!level.getBlockState(lever).getValue(net.minecraft.world.level.block.LeverBlock.POWERED), "The lever is still up");
            for (var c : forced) level.setChunkForced(c.x, c.z, false);
        });
    }

    /**
     * Alanreyes' way to his quarry on Piso 3 (the doors keep it open): between any two corridor cells there is one, as
     * long as the walk at least, made only of real openings (or steps inside a room).
     */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void alanreyesWayThroughPisoThree(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        Site found = null;
        for (int gx = 128; gx < 192 && found == null; gx++) for (int gz = 128; gz < 192 && found == null; gz++)
            found = SmartDungeonGeneration.site(level, gx, gz).orElse(null);
        helper.assertTrue(found != null, "No Sapofuerte in the search area");
        var site = found;
        var maze = site.layout().mazes().stream().filter(m -> m.level() == SapofuerteDoors.LEVEL).findFirst().orElseThrow();
        int p = maze.pitch(), f = site.layout().floor(SapofuerteDoors.LEVEL);
        var random = new Random(7);
        for (int k = 0; k < 30; k++) {
            int ai = random.nextInt(maze.nx()), aj = random.nextInt(maze.nz()), bi = random.nextInt(maze.nx()), bj = random.nextInt(maze.nz());
            if (maze.solid().get(maze.index(ai, aj)) || maze.solid().get(maze.index(bi, bj)) || ai == bi && aj == bj) continue;
            var from = site.world(new BlockPos(maze.x0() + ai * p + p / 2, f + 1, maze.z0() + aj * p + p / 2));
            var to = site.world(new BlockPos(maze.x0() + bi * p + p / 2, f + 1, maze.z0() + bj * p + p / 2));
            var path = SapofuerteDoors.path(site, maze, from, to);
            helper.assertTrue(path.size() >= Math.abs(ai - bi) + Math.abs(aj - bj), "No way from " + ai + "," + aj + " to " + bi + "," + bj);
            for (long e : path) {
                int i = (int) ((e / 2) >> 32), j = (int) (e / 2); boolean east = (e & 1) == 1;
                int ni = east ? i + 1 : i, nj = east ? j : j + 1;
                boolean inRoom = site.layout().roomAt(SapofuerteDoors.LEVEL, maze.x0() + i * p + p / 2, maze.z0() + j * p + p / 2)
                        .flatMap(r -> site.layout().roomAt(SapofuerteDoors.LEVEL, maze.x0() + ni * p + p / 2, maze.z0() + nj * p + p / 2).filter(r::equals)).isPresent();
                helper.assertTrue(maze.open(i, j, east ? 1 : 0, east ? 0 : 1) || inRoom, "The way crosses a wall at " + i + "," + j);
            }
        }
        helper.succeed();
    }

    /**
     * Piso 4: a block a player puts in a corridor is one Alanreyes may break, the maze's own walls are not. Hit there,
     * he does not run: he drops the disguise and rears up at whoever hit him. Hit on Piso 3 or Piso 2, he still runs.
     */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void alanreyesStandsHisGroundOnPisoFour(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var found = generatedCorridor(level, SapofuerteCocoonChamber.LEVEL + 1);
        helper.assertTrue(found != null, "No Sapofuerte in the search area");
        var feet = found.feet();
        level.setBlock(feet, Blocks.COBBLESTONE.defaultBlockState(), 3);
        helper.assertTrue(SapofuerteProtection.placedByPlayer(level, feet, level.getBlockState(feet)), "A player's block in a corridor is not breakable for him");
        level.setBlock(feet, Blocks.AIR.defaultBlockState(), 3);
        helper.assertTrue(!SapofuerteProtection.placedByPlayer(level, found.wall(), level.getBlockState(found.wall())), "He could break the maze's wall");
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "pega_test"));
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        var face = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "cara_test"));
        // Not added to the world: a fake player is not tracked on a floor, so he would leave at once.
        for (int lvl : new int[] {SapofuerteCocoonChamber.LEVEL + 1, SapofuerteCocoonChamber.LEVEL, 1}) {
            var alan = net.smartgo.smartcraft.entity.ModEntities.ALANREYES.get().create(level);
            alan.moveTo(feet.getX() + 3.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
            alan.disguiseAs(face);
            alan.stalk(found.site().key(), lvl, null);
            alan.hurt(player.damageSources().playerAttack(player), 4);
            if (lvl == SapofuerteCocoonChamber.LEVEL + 1) {
                helper.assertTrue(alan.disguise().isEmpty(), "He kept the disguise");
                helper.assertTrue(alan.mode() == Alanreyes.Mode.REVEAL && alan.attack() == Alanreyes.REARING, "He did not rear up: " + alan.mode());
                helper.assertTrue(player.getUUID().equals(alan.hunted()), "He is not going for whoever hit him");
            } else {
                helper.assertTrue(alan.mode() == Alanreyes.Mode.FLEE && alan.disguise().isPresent(), "On Piso " + (lvl + 1) + " he should still run: " + alan.mode());
            }
            alan.discard();
        }
        // Piso 4, as a chest: small, still; opening it gets him on your face.
        var chest = net.smartgo.smartcraft.entity.ModEntities.ALANREYES.get().create(level);
        chest.moveTo(feet.getX() + 0.3, feet.getY(), feet.getZ() + 1.7, 37, 0);
        chest.disguiseAs(face);
        chest.stalk(found.site().key(), SapofuerteCocoonChamber.LEVEL + 1, null);
        chest.becomeThing(0);
        helper.assertTrue(chest.thing() == Blocks.CHEST && chest.mode() == Alanreyes.Mode.HIDE, "Not a chest");
        helper.assertTrue(chest.getBbWidth() < 1 && chest.getBbHeight() < 1 && chest.getYRot() % 90 == 0, "The chest is not chest-shaped or square");
        chest.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        // The trap chest (2026-12-20): no leap, he is on the face of whoever opened it at once (the jumpscare).
        helper.assertTrue(chest.thing() == null && chest.mode() == Alanreyes.Mode.GRAB && chest.disguise().isEmpty(), "Opening it did not spring him: " + chest.mode());
        helper.assertTrue(chest.heldId() == player.getId() && chest.attack() == Alanreyes.STINGING, "He is not on the face of whoever opened it: held " + chest.heldId() + ", attack " + chest.attack());
        chest.discard();
        // The eggs: milk does nothing; dying with them, the head crawls off wearing their face; torn off the face, it falls.
        net.smartgo.smartcraft.entity.AlanreyesEggs.lay(player);
        helper.assertTrue(player.hasEffect(net.smartgo.smartcraft.entity.AlanreyesEggs.EGGS.get()), "No eggs");
        player.curePotionEffects(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MILK_BUCKET));
        helper.assertTrue(player.hasEffect(net.smartgo.smartcraft.entity.AlanreyesEggs.EGGS.get()), "Milk cured the eggs");
        var crawler = net.smartgo.smartcraft.entity.AlanreyesEggs.hatch(player);
        helper.assertTrue(crawler != null && crawler.isAlive() && crawler.face().orElse(null) == player.getUUID(), "No head crawler wearing their face");
        var victim = net.minecraftforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "victima_test"));
        victim.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        helper.assertTrue(crawler.startRiding(victim, true) && crawler.victim() == victim, "It could not cling to a face");
        for (int k = 0; k < 20 && crawler.isPassenger(); k++) crawler.tearPress(victim, 1);
        helper.assertTrue(!crawler.isPassenger() && crawler.stunned(), "Mashing space did not tear it off");
        crawler.discard();
        helper.succeed();
    }

    private record Corridor(Site site, BlockPos feet, BlockPos wall) {}

    /** A generated maze corridor on Piso 2 (level 1) with its corner post, chunks loaded around it. */
    private static Corridor generatedCorridor(ServerLevel level) { return generatedCorridor(level, 1); }
    private static Corridor generatedCorridor(ServerLevel level, int lvl) {
        for (int gx = 128; gx < 192; gx++) for (int gz = 128; gz < 192; gz++) {
            var selected = SmartDungeonGeneration.site(level, gx, gz);
            if (selected.isEmpty()) continue;
            var site = selected.get();
            var maze = site.layout().mazes().stream().filter(m -> m.level() == lvl).findFirst().orElseThrow();
            int p = maze.pitch(), floor = site.layout().floor(lvl);
            for (int i = 8; i < maze.nx() - 8; i++) for (int j = 8; j < maze.nz() - 8; j++) {
                if (maze.solid().get(maze.index(i, j))) continue;
                int cx = maze.x0() + i * p, cz = maze.z0() + j * p;
                boolean inRoom = false;
                for (int dx = -1; dx <= p + 1 && !inRoom; dx++) for (int dz = -1; dz <= p + 1 && !inRoom; dz++)
                    inRoom = site.layout().roomAt(lvl, cx + dx, cz + dz).isPresent();
                if (inRoom) continue;
                var feet = site.world(new BlockPos(cx + p / 2, floor + 1, cz + p / 2));
                var centre = new ChunkPos(feet);
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.getChunk(centre.x + x, centre.z + z);
                var wall = site.world(new BlockPos(cx, floor + 2, cz));
                var planned = SmartUndergroundDungeon.slice(site, new ChunkPos(wall)).get(wall);
                if (planned == null || !level.getBlockState(wall).is(planned.getBlock()) || !level.getBlockState(feet).isAir()) continue;
                return new Corridor(site, feet, wall);
            }
        }
        return null;
    }
}
