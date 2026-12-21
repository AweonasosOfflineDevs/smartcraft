package net.smartgo.smartcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartCore;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;

/**
 * Makes the spinning core solid for the local player. Player movement is client-authoritative,
 * so the correction runs here, at the end of the player tick and before its position is sent.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartCorePhysics {
    private static boolean riding;

    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.CLIENT
                || !(event.player instanceof LocalPlayer player) || player != Minecraft.getInstance().player) { return; }
        if (!player.level().dimension().equals(SmartDimensionTravel.SMART) || player.isSpectator() || player.noPhysics) {
            riding = false; return;
        }
        // Entities tick before the level clock advances, and the end-of-tick position is drawn
        // one tick later: match the angle the renderer will show for this position.
        double time = player.level().getGameTime() + 2;
        // While Darkgo's summoning has blown the planet up, there is nothing to stand on.
        if (!DarkgoSummonClient.coreSolid(time)) { riding = false; return; }
        if (riding && !player.getAbilities().flying) {
            Vec3 feet = player.position(), carried = SmartCore.carry(feet);
            player.setPos(carried.x, carried.y, carried.z);
        }
        boolean floor = false;
        for (int pass = 0; pass < 3; pass++) {
            var contact = SmartCore.contact(player.getBoundingBox(), time);
            if (contact == null) { break; }
            Vec3 pos = player.position().add(contact.push());
            player.setPos(pos.x, pos.y, pos.z);
            Vec3 motion = player.getDeltaMovement(), n = contact.normal();
            double into = motion.dot(n);
            if (into < 0) { player.setDeltaMovement(motion.subtract(n.scale(into))); }
            if (contact.floor()) {
                floor = true;
                if (player.getDeltaMovement().y < 0) { player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1)); }
            }
        }
        if (!floor && player.getDeltaMovement().y <= 0) {
            // Still resting on the top face after being carried, without having sunk into it this tick.
            var below = SmartCore.contact(player.getBoundingBox().move(0, -0.05, 0), time);
            floor = below != null && below.floor();
        }
        if (floor) { player.setOnGround(true); player.resetFallDistance(); }
        riding = floor;
    }
}
