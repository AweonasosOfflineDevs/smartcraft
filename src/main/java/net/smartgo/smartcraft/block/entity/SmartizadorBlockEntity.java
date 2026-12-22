package net.smartgo.smartcraft.block.entity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.ItemStackHandler;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.item.custom.SmartcoreItem;
import net.smartgo.smartcraft.menu.SmartizadorMenu;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Containers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.smartgo.smartcraft.block.custom.SmartizadorBlock;
public class SmartizadorBlockEntity extends BlockEntity implements MenuProvider {
    private int charge;
    private long ritualStarted = -1;
    private boolean refundCore;
    private boolean ringFormed;
    private BlockState[] ritualHeads = new BlockState[4];

    public boolean isRitualActive() { return ritualStarted >= 0; }
    public float ritualTime(float partialTick) {
        return level == null || !isRitualActive() ? 0 : Math.max(0, level.getGameTime() - ritualStarted + partialTick);
    }
    public BlockState ritualHead(int index) {
        return ritualHeads[index] == null ? ModBlocks.SMART.get().defaultBlockState() : ritualHeads[index];
    }
    public void markRingFormed() { ringFormed = true; setChanged(); }
    public void closeRing() {
        if (level == null || level.isClientSide || !ringFormed) { return; }
        var facing = getBlockState().getValue(SmartizadorBlock.FACING);
        new SmartRingStructure(level).deactivate(SmartRingLayout.originFromMachine(worldPosition, facing), facing);
        ringFormed = false;
        setChanged();
    }

    private void syncRitual() {
        setChanged();
        if (level != null) {
            BlockState state = level.getBlockState(worldPosition);
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    public boolean startRitual(Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel server) || isRitualActive()
                || !player.getItemInHand(hand).is(ModItems.UNSTABLE_SMARTCORE.get())) { return false; }
        var facing = getBlockState().getValue(SmartizadorBlock.FACING);
        BlockPos origin = SmartRingLayout.originFromMachine(worldPosition, facing);
        SmartRingStructure structure = new SmartRingStructure(level);
        if (structure.isIntact(origin, facing)) {
            if (structure.hasAllPortal(origin, facing)) { return false; }
            if (structure.activate(origin, facing)) {
                if (!player.getAbilities().instabuild) { player.getItemInHand(hand).shrink(1); }
                server.playSound(null, worldPosition, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.4F, 1.2F);
                return true;
            }
        }
        if (!SmartRitual.validBase(level, worldPosition, false)) {
            player.displayClientMessage(Component.translatable("ritual.smartcraft.invalid_base"), true);
            return false;
        }
        if (!SmartRitual.hasRoom(level, worldPosition, getBlockState().getValue(SmartizadorBlock.FACING))) {
            player.displayClientMessage(Component.translatable("ritual.smartcraft.no_room"), true);
            return false;
        }
        for (int i = 0; i < 4; i++) {
            BlockPos corner = SmartRitual.corner(worldPosition, i);
            ritualHeads[i] = level.getBlockState(corner);
            level.setBlock(corner, Blocks.AIR.defaultBlockState(), 3);
        }
        refundCore = !player.getAbilities().instabuild;
        if (refundCore) { player.getItemInHand(hand).shrink(1); }
        ritualStarted = level.getGameTime();
        SmartRitualWeather.maintain(server, worldPosition);
        level.setBlock(worldPosition, getBlockState().setValue(SmartizadorBlock.RITUAL, true), 3);
        syncRitual();
        server.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.8F, 0.7F);
        return true;
    }

    public void tickRitual() {
        if (!(level instanceof ServerLevel server)) { return; }
        if (!isRitualActive()) {
            if (ringFormed && level.getGameTime() % 20 == 0) {
                var facing = getBlockState().getValue(SmartizadorBlock.FACING);
                BlockPos origin = SmartRingLayout.originFromMachine(worldPosition, facing);
                SmartRingStructure structure = new SmartRingStructure(level);
                if (!structure.isIntact(origin, facing) || !structure.hasAllPortal(origin, facing)) {
                    structure.deactivate(origin, facing);
                    ringFormed = false;
                    setChanged();
                }
            }
            return;
        }
        var facing = getBlockState().getValue(SmartizadorBlock.FACING);
        if (!SmartRitual.validBase(level, worldPosition, true) || !SmartRitual.hasRoom(level, worldPosition, facing)) {
            abortRitual();
            return;
        }
        int ticks = (int) ritualTime(0);
        if (ticks % 20 == 0) { SmartRitualWeather.maintain(server, worldPosition); }
        if (ticks % 4 == 0 && ticks < SmartRitual.DURATION) {
            server.sendParticles(ParticleTypes.END_ROD, worldPosition.getX() + 0.5, worldPosition.getY() + SmartRitual.machineHeight(ticks),
                    worldPosition.getZ() + 0.5, 8, 1.4, 1.7, 1.4, 0.025);
        }
        if (ticks % 20 == 0 && ticks < SmartRitual.DURATION) {
            server.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS,
                    1.25F, 0.5F + ticks / (float) SmartRitual.DURATION);
        }
        if (ticks >= SmartRitual.MACHINE_LIFT_END && ticks < SmartRitual.DURATION
                && ticks % (ticks < 360 ? 60 : 30) == 0) { ritualLightning(server); }
        if (ticks >= SmartRitual.DURATION) {
            SmartRitual.build(level, worldPosition, facing, ritualHeads);
            ritualStarted = -1;
            refundCore = false;
            SmartRitualWeather.release(server, worldPosition);
            level.setBlock(worldPosition, getBlockState().setValue(SmartizadorBlock.RITUAL, false), 3);
            syncRitual();
            server.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 4.0F, 0.65F);
            server.playSound(null, worldPosition, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.BLOCKS, 4.0F, 0.55F);
            server.playSound(null, worldPosition, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.4F, 1.2F);
            server.sendParticles(ParticleTypes.FLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 3,
                    worldPosition.getZ() + 0.5, 1, 0, 0, 0, 0);
        }
    }

    private void ritualLightning(ServerLevel server) {
        double angle = server.random.nextDouble() * Math.PI * 2;
        int x = worldPosition.getX() + (int) (Math.cos(angle) * 18);
        int z = worldPosition.getZ() + (int) (Math.sin(angle) * 18);
        BlockPos column = new BlockPos(x, worldPosition.getY(), z);
        if (!server.hasChunkAt(column)) { return; }
        var bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(server);
        if (bolt != null) {
            // Keep the cinematic strike above terrain, clear of rods and copper.
            int y = server.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) + 8;
            bolt.moveTo(x + 0.5, y, z + 0.5);
            bolt.setVisualOnly(true);
            server.addFreshEntity(bolt);
        }
    }

    public void abortRitual() {
        if (level == null || level.isClientSide || !isRitualActive()) { return; }
        ritualStarted = -1;
        if (level instanceof ServerLevel server) { SmartRitualWeather.release(server, worldPosition); }
        for (int i = 0; i < 4; i++) {
            BlockPos corner = SmartRitual.corner(worldPosition, i);
            BlockState head = ritualHead(i);
            if (level.getBlockState(corner).isAir()) { level.setBlock(corner, head, 3); }
            else { Containers.dropItemStack(level, corner.getX(), corner.getY(), corner.getZ(), new ItemStack(head.getBlock())); }
        }
        if (refundCore) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                    worldPosition.getZ() + 0.5, new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()));
        }
        refundCore = false;
        if (level.getBlockState(worldPosition).is(ModBlocks.SMARTIZADOR.get())) {
            level.setBlock(worldPosition, getBlockState().setValue(SmartizadorBlock.RITUAL, false), 3);
        }
        syncRitual();
    }

    @Override public AABB getRenderBoundingBox() { return new AABB(worldPosition).expandTowards(0, 256, 0).inflate(68); }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    public final ItemStackHandler inventory = new ItemStackHandler(2) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 ? stack.is(ModBlocks.SMART.get().asItem()) : stack.is(ModItems.SMARTCORE.get());
        }
        @Override public int getSlotLimit(int slot) { return slot == 1 ? 1 : 64; }
    };
    public final ContainerData data = new ContainerData() {
        @Override public int get(int index) { return charge; }
        @Override public void set(int index, int value) { charge = Math.max(0, Math.min(20, value)); }
        @Override public int getCount() { return 1; }
    };
    public SmartizadorBlockEntity(BlockPos pos, BlockState state) { super(ModBlockEntities.SMARTIZADOR.get(), pos, state); }
    public void refill() {
        if (level == null || level.isClientSide || isRitualActive()) { return; }
        ItemStack core = inventory.getStackInSlot(1);
        int oldCharge = charge, oldDamage = core.getDamageValue(), oldCount = core.getCount();
        charge = SmartcoreItem.refill(core, charge);
        if (charge != oldCharge || core.getDamageValue() != oldDamage || core.getCount() != oldCount) { setChanged(); }
    }
    public boolean consume() {
        if (level == null || level.isClientSide || isRitualActive() || charge <= 0 || inventory.getStackInSlot(0).isEmpty()) { return false; }
        inventory.extractItem(0, 1, false); charge--; refill(); setChanged(); return true;
    }
    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag); tag.put("Inventory", inventory.serializeNBT()); tag.putInt("Charge", charge);
        tag.putLong("RitualStarted", ritualStarted);
        tag.putBoolean("RefundCore", refundCore);
        tag.putBoolean("RingFormed", ringFormed);
        for (int i = 0; i < 4; i++) { tag.put("RitualHead" + i, NbtUtils.writeBlockState(ritualHead(i))); }
    }
    @Override public void load(CompoundTag tag) {
        super.load(tag); inventory.deserializeNBT(tag.getCompound("Inventory")); charge = Math.max(0, Math.min(20, tag.getInt("Charge")));
        ritualStarted = tag.contains("RitualStarted") ? tag.getLong("RitualStarted") : -1;
        refundCore = tag.getBoolean("RefundCore");
        ringFormed = tag.getBoolean("RingFormed");
        for (int i = 0; i < 4; i++) {
            ritualHeads[i] = tag.contains("RitualHead" + i)
                    ? NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("RitualHead" + i))
                    : ModBlocks.SMART.get().defaultBlockState();
        }
    }
    @Override public Component getDisplayName() { return Component.translatable("block.smartcraft.smartizador"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { refill(); return new SmartizadorMenu(id, inv, this); }
}
