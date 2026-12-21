package net.smartgo.smartcraft.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.smartgo.smartcraft.item.ModItems;

/**
 * AngelWD's bomb in flight, thrown by him or by a player (item bomba_angelwd): it flies like a snowball and explodes
 * where it lands, with SmartCreeper.THROWN_POWER (weaker than a creeper) and without breaking blocks.
 */
public class AngelwdBomb extends ThrowableItemProjectile {
    public AngelwdBomb(EntityType<? extends AngelwdBomb> type, Level level) { super(type, level); }
    public AngelwdBomb(Level level, LivingEntity thrower) { super(ModEntities.ANGELWD_BOMB.get(), thrower, level); }

    @Override protected Item getDefaultItem() { return ModItems.BOMBA_ANGELWD.get(); }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide && tickCount % 2 == 0) level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.25, getZ(), 0, 0.02, 0);
    }

    @Override protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level().isClientSide) return;
        level().explode(this, getX(), getY(), getZ(), SmartCreeper.THROWN_POWER, Level.ExplosionInteraction.NONE);
        discard();
    }
}
