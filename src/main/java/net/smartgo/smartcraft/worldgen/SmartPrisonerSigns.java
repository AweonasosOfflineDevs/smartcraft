package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

/** The sign by each cell of the Prison: a number, a (made up) name and what they are in for. */
final class SmartPrisonerSigns {
    private SmartPrisonerSigns() {}
    private static final String[] FIRST = {"Tuki", "Brayan", "Don Ramiro", "Pelusa", "Chato", "Yulisa", "Memo", "Cachalote", "Lucho", "Pancracio", "Zully", "Toribio", "Mechas", "Ñato", "Fefa", "Wilmer"};
    private static final String[] LAST = {"del Lag", "Sinwifi", "Pixeles", "el Offline", "Tres Lunas", "Quispe", "Medio Bloque", "de la Banda", "el Mudo", "Sincuenta", "Bugeado", "Rompecubos"};
    /** Crimes in the language files: message.smartcraft.prison.crime.0 to this one, not included. */
    private static final int CRIMES = 16;

    static void write(LevelAccessor level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) { return; }
        int h = SmartMonumentShape.hash(pos.getX(), pos.getY(), pos.getZ());
        SignText text = new SignText().setMessage(0, Component.translatable("message.smartcraft.prison.number", h % 9000 + 1000))
                .setMessage(1, Component.literal(FIRST[(h >> 3) % FIRST.length])).setMessage(2, Component.literal(LAST[(h >> 8) % LAST.length]))
                .setMessage(3, Component.translatable("message.smartcraft.prison.crime." + (h >> 13) % CRIMES)).setColor(DyeColor.WHITE).setHasGlowingText(true);
        CompoundTag tag = sign.saveWithoutMetadata();
        SignText.DIRECT_CODEC.encodeStart(NbtOps.INSTANCE, text).result().ifPresent(front -> tag.put("front_text", front));
        tag.putBoolean("is_waxed", true);
        sign.load(tag);
    }
}
