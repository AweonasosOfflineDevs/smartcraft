package net.smartgo.smartcraft.gametest;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.item.custom.AweonasoArmor;
import net.smartgo.smartcraft.item.custom.CharacterArmorProfile;
import net.smartgo.smartcraft.item.custom.CharacterArmorProtection;

/** Aweonaso armor (crafting table) and character armor (smithing table): recipes, kept NBT and protection. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmorForgingGameTests {
    private static final String TEMPLATE = "test/empty";

    private static TransientCraftingContainer grid() {
        AbstractContainerMenu menu = new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        };
        return new TransientCraftingContainer(menu, 3, 3);
    }
    private static ItemStack worn(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        stack.enchant(Enchantments.UNBREAKING, 3);
        stack.setDamageValue(123);
        stack.setHoverName(Component.literal("Vieja confiable"));
        return stack;
    }
    private static boolean sameStats(ItemStack before, ItemStack after) {
        return after.getEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION) == 4 && after.getEnchantmentLevel(Enchantments.UNBREAKING) == 3
                && after.getDamageValue() == before.getDamageValue() && after.getHoverName().getString().equals("Vieja confiable");
    }

    // 1. Netherite piece in the centre, Aweonanium in the corners, Darkgonita on the sides -> Aweonaso, same NBT.
    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public static void aweonasoCraftKeepsEnchantmentsAndWear(GameTestHelper helper) {
        var level = helper.getLevel();
        Item[][] pairs = {{Items.NETHERITE_HELMET, ModItems.AWEONASO_HELMET.get()}, {Items.NETHERITE_CHESTPLATE, ModItems.AWEONASO_CHESTPLATE.get()},
                {Items.NETHERITE_LEGGINGS, ModItems.AWEONASO_LEGGINGS.get()}, {Items.NETHERITE_BOOTS, ModItems.AWEONASO_BOOTS.get()}};
        for (Item[] pair : pairs) {
            var grid = grid();
            ItemStack netherite = worn(pair[0]);
            for (int i = 0; i < 9; i++) {
                ItemStack in = i == 4 ? netherite.copy() : i % 2 == 0 ? new ItemStack(ModItems.AWEONANIUM.get()) : new ItemStack(ModItems.DARKGONITA_LINGOTE.get());
                grid.setItem(i, in);
            }
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level);
            helper.assertTrue(recipe.isPresent(), "Recipe for " + pair[1]);
            ItemStack out = recipe.get().assemble(grid, level.registryAccess());
            helper.assertTrue(out.is(pair[1]), "Makes " + pair[1] + ", got " + out);
            helper.assertTrue(sameStats(netherite, out), "Keeps enchantments, wear and name: " + out.getTag());
            // a plain, unenchanted piece works too
            grid.setItem(4, new ItemStack(pair[0]));
            ItemStack plain = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().assemble(grid, level.registryAccess());
            helper.assertTrue(plain.is(pair[1]) && plain.getDamageValue() == 0 && !plain.isEnchanted(), "Plain piece -> plain Aweonaso");
        }
        helper.succeed();
    }

    // 2. Smithing table (no template): Aweonaso piece + the character's material -> that character's piece, same NBT.
    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public static void characterArmorIsSmithedFromAweonaso(GameTestHelper helper) {
        var level = helper.getLevel();
        Item[] aweonaso = {ModItems.AWEONASO_HELMET.get(), ModItems.AWEONASO_CHESTPLATE.get(), ModItems.AWEONASO_LEGGINGS.get(), ModItems.AWEONASO_BOOTS.get()};
        record Set(Item material, Item... pieces) {}
        List<Set> sets = List.of(
                new Set(ModItems.MALLA_FROG.get(), ModItems.CHEEMSFROGER_HAT.get(), ModItems.CHEEMSFROGER_ROBE.get(), ModItems.CHEEMSFROGER_TROUSERS.get(), ModItems.CHEEMSFROGER_BOOTS.get()),
                new Set(ModItems.QUESO_BLINDADO.get(), ModItems.KANNODI_HEAD.get(), ModItems.KANNODI_SUIT.get(), ModItems.KANNODI_TROUSERS.get(), ModItems.KANNODI_SHOES.get()),
                new Set(ModItems.PELOTA_100FPS.get(), ModItems.FRANCO_HEAD.get(), ModItems.FRANCO_JERSEY.get(), ModItems.FRANCO_SHORTS.get(), ModItems.FRANCO_CLEATS.get()),
                new Set(ModItems.NOTA_PERFECTA.get(), ModItems.EXIO_HEAD.get(), ModItems.EXIO_COAT.get(), ModItems.EXIO_PANTS.get(), ModItems.EXIO_BOOTS.get()));
        for (Set set : sets) for (int i = 0; i < 4; i++) {
            ItemStack base = worn(aweonaso[i]);
            var inputs = new SimpleContainer(ItemStack.EMPTY, base.copy(), new ItemStack(set.material()));
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, inputs, level);
            helper.assertTrue(recipe.isPresent(), "Smithing recipe for " + set.pieces()[i]);
            ItemStack out = recipe.get().assemble(inputs, level.registryAccess());
            helper.assertTrue(out.is(set.pieces()[i]), "Makes " + set.pieces()[i] + ", got " + out);
            helper.assertTrue(sameStats(base, out), "Keeps enchantments, wear and name: " + out.getTag());
        }
        // Netherite can't skip the Aweonaso step.
        var skip = new SimpleContainer(ItemStack.EMPTY, new ItemStack(Items.NETHERITE_HELMET), new ItemStack(ModItems.MALLA_FROG.get()));
        helper.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, skip, level).isEmpty(), "Netherite + material must not work");
        helper.succeed();
    }

    // 3. Stats: Aweonaso = Netherite +4 per piece and lasts longer; character pieces = Aweonaso +2 per piece.
    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public static void defenseLadder(GameTestHelper helper) {
        int[] netherite = {3, 8, 6, 3};
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            int aw = AweonasoArmor.MATERIAL.getDefenseForType(type);
            helper.assertTrue(aw == netherite[type.ordinal()] + 4, "Aweonaso " + type + " = Netherite + 4");
            helper.assertTrue(AweonasoArmor.MATERIAL.getDurabilityForType(type) > net.minecraft.world.item.ArmorMaterials.NETHERITE.getDurabilityForType(type), "Aweonaso lasts longer: " + type);
            helper.assertTrue(CharacterArmorProfile.CHEEMSFROGER.material().getDefenseForType(type) == aw + 2, "CheemsFroger " + type + " = Aweonaso + 2");
            for (var profile : CharacterArmorProfile.all())
                helper.assertTrue(profile.material().getDefenseForType(type) >= aw + 2, profile.character() + " " + type + " >= Aweonaso + 2");
            for (var profile : CharacterArmorProfile.all())
                helper.assertTrue(profile.material().getDurabilityForType(type) >= AweonasoArmor.MATERIAL.getDurabilityForType(type),
                        profile.character() + " durability never below Aweonaso (wear carries over)");
        }
        // Ranking, strongest first.
        var ranking = List.of(CharacterArmorProfile.KANNODI, CharacterArmorProfile.EXIO, CharacterArmorProfile.MATIASMANCO,
                CharacterArmorProfile.FRANCO, CharacterArmorProfile.CHEEMSFROGER);
        for (int i = 1; i < ranking.size(); i++)
            helper.assertTrue(ranking.get(i - 1).totalDefense() > ranking.get(i).totalDefense(),
                    ranking.get(i - 1).character() + " out-defends " + ranking.get(i).character());
        helper.succeed();
    }

    // Weapons: each sword hits harder than the last, all of them craftable; the Smartsword keeps the Aweonanium sword's NBT.
    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public static void smartWeaponsLadderAndRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertTrue(swordDamage(Items.NETHERITE_SWORD) == 8 && swordDamage(ModItems.DARKGONITA_SWORD.get()) == 11
                && swordDamage(ModItems.AWEONANIUM_SWORD.get()) == 13 && swordDamage(ModItems.SMARTSWORD.get()) == 24, "8 < 11 < 13 < 24");
        Item[][] sets = {{ModItems.DARKGONITA_LINGOTE.get(), ModItems.DARKGONITA_SWORD.get(), ModItems.DARKGONITA_PICKAXE.get(), ModItems.DARKGONITA_AXE.get(), ModItems.DARKGONITA_SHOVEL.get(), ModItems.DARKGONITA_HOE.get()},
                {ModItems.AWEONANIUM.get(), ModItems.AWEONANIUM_SWORD.get(), ModItems.AWEONANIUM_PICKAXE.get(), ModItems.AWEONANIUM_AXE.get(), ModItems.AWEONANIUM_SHOVEL.get(), ModItems.AWEONANIUM_HOE.get()}};
        String[] shapes = {"M  M  S  ", "MMM S  S ", "MM MS  S ", "M  S  S  ", "MM  S  S "};
        for (Item[] set : sets) for (int i = 0; i < shapes.length; i++) {
            var grid = grid();
            for (int slot = 0; slot < 9; slot++) {
                char c = shapes[i].charAt(slot);
                if (c != ' ') grid.setItem(slot, new ItemStack(c == 'M' ? set[0] : Items.STICK));
            }
            var made = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level);
            helper.assertTrue(made.isPresent() && made.get().assemble(grid, level.registryAccess()).is(set[i + 1]), "Recipe for " + set[i + 1]);
        }
        for (Item pickaxe : List.of(ModItems.DARKGONITA_PICKAXE.get(), ModItems.AWEONANIUM_PICKAXE.get()))
            helper.assertTrue(new ItemStack(pickaxe).isCorrectToolForDrops(net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState()), pickaxe + " mines obsidian");
        ItemStack sword = new ItemStack(ModItems.AWEONANIUM_SWORD.get()), other = new ItemStack(ModItems.DARKGONITA_SWORD.get());
        sword.enchant(Enchantments.SHARPNESS, 5);
        sword.setDamageValue(50);
        other.enchant(Enchantments.KNOCKBACK, 2);
        Item a = ModItems.AWEONANIUM.get(), b = net.smartgo.smartcraft.block.ModBlocks.DARKGONITA_BLOCK.get().asItem();
        ItemStack[] in = {new ItemStack(a), new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()), new ItemStack(a), new ItemStack(b), sword, new ItemStack(b), new ItemStack(a), other, new ItemStack(a)};
        var grid = grid();
        for (int i = 0; i < 9; i++) grid.setItem(i, in[i]);
        ItemStack out = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().assemble(grid, level.registryAccess());
        helper.assertTrue(out.is(ModItems.SMARTSWORD.get()) && out.getEnchantmentLevel(Enchantments.SHARPNESS) == 5
                && out.getEnchantmentLevel(Enchantments.KNOCKBACK) == 0 && out.getDamageValue() == 50, "Smartsword from the Aweonanium sword: " + out + out.getTag());
        helper.succeed();
    }
    /** As the tooltip shows it: the hand's 1 included. */
    private static double swordDamage(Item sword) {
        return 1 + new ItemStack(sword).getAttributeModifiers(EquipmentSlot.MAINHAND).get(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                .stream().mapToDouble(net.minecraft.world.entity.ai.attributes.AttributeModifier::getAmount).sum();
    }

    // 4. A full Aweonaso set's 36 points count past the vanilla cap: Netherite's damage / 1.8.
    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void aweonasoSetBeatsNetherite(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Aweonaso" + UUID.randomUUID().toString().substring(0, 6)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.AWEONASO_HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.AWEONASO_CHESTPLATE.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.AWEONASO_LEGGINGS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.AWEONASO_BOOTS.get()));
        player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        player.setHealth(200);
        player.doTick();
        helper.runAfterDelay(70, () -> {   // past the fake player's spawn protection
            helper.assertTrue(Math.abs(CharacterArmorProtection.setFactor(player) - 1.8) < 1e-6, "Full Aweonaso = 1.8x Netherite");
            float raw = 20, before = player.getHealth();
            player.hurt(level.damageSources().cactus(), raw);
            float taken = before - player.getHealth();
            float netherite = CombatRules.getDamageAfterAbsorb(raw, 20, 12);
            helper.assertTrue(Math.abs(taken - netherite / 1.8F) < .05F, "Takes Netherite's damage / 1.8: " + taken + " vs " + netherite);
            // one vanilla piece breaks the set: back to vanilla math
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            helper.assertTrue(CharacterArmorProtection.setFactor(player) == 0, "Mixed with Netherite = vanilla math");
            player.discard();
            helper.succeed();
        });
    }
}
