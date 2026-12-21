package net.smartgo.smartcraft.network;

import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;

public final class AbilityNetwork {
    private static final String VERSION="12";
    public static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID,"abilities"),()->VERSION,VERSION::equals,VERSION::equals);
    private AbilityNetwork() {}
    public record Use(String character,int permission,boolean self) {}
    /** empowered: CheemsFroger gave himself ADMINISTRATOR (bigger areas, shorter cooldown). */
    public record State(int cooldown,boolean fullSet,int muted,int timeout,int casting,int castingPermission,boolean empowered) {}
    public record Visual(int entityId,int timeout,int mute,int admin,boolean frozen,String label,int labelTicks,int color,
            double x,double y,double z,float height) {
        static Visual read(FriendlyByteBuf b) { return new Visual(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),
                b.readBoolean(),b.readUtf(32),b.readVarInt(),b.readInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat()); }
        void write(FriendlyByteBuf b) {b.writeVarInt(entityId);b.writeVarInt(timeout);b.writeVarInt(mute);b.writeVarInt(admin);
            b.writeBoolean(frozen);b.writeUtf(label,32);b.writeVarInt(labelTicks);b.writeInt(color);
            b.writeDouble(x);b.writeDouble(y);b.writeDouble(z);b.writeFloat(height);}
    }
    public record Preview(int permission,boolean self) {}
    public record Cancel() {}
    public record TargetInfo(int entityId,int permission,boolean valid,boolean locked,String reason,String name,int kind,
            float health,float maxHealth,float distance,int duration,int count) {
        static TargetInfo read(FriendlyByteBuf b){return new TargetInfo(b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean(),b.readUtf(24),b.readUtf(128),
                b.readVarInt(),b.readFloat(),b.readFloat(),b.readFloat(),b.readVarInt(),b.readVarInt());}
        void write(FriendlyByteBuf b){b.writeVarInt(entityId);b.writeVarInt(permission);b.writeBoolean(valid);b.writeBoolean(locked);b.writeUtf(reason,24);b.writeUtf(name,128);
            b.writeVarInt(kind);b.writeFloat(health);b.writeFloat(maxHealth);b.writeFloat(distance);b.writeVarInt(duration);b.writeVarInt(count);}
    }
    public record AreaVisual(java.util.UUID id,int permission,double x,double y,double z,int duration,float radius) {
        static AreaVisual read(FriendlyByteBuf b){return new AreaVisual(b.readUUID(),b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readVarInt(),b.readFloat());}
        void write(FriendlyByteBuf b){b.writeUUID(id);b.writeVarInt(permission);b.writeDouble(x);b.writeDouble(y);b.writeDouble(z);b.writeVarInt(duration);b.writeFloat(radius);}
    }
    public record Notice(int permission,int count,String name,boolean resisted,int result) {
        public Notice {if(name.length()>96)name=name.substring(0,96);}
        static Notice read(FriendlyByteBuf b){return new Notice(b.readVarInt(),b.readVarInt(),b.readUtf(128),b.readBoolean(),b.readVarInt());}
        void write(FriendlyByteBuf b){b.writeVarInt(permission);b.writeVarInt(count);b.writeUtf(name,128);b.writeBoolean(resisted);b.writeVarInt(result);}
    }
    /** radius: the area this cast covers (bigger when the caster is self-administrator). */
    public record CastVisual(int caster,int target,int permission,int stage,int duration,double x,double y,double z,float radius) {
        static CastVisual read(FriendlyByteBuf b){return new CastVisual(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat());}
        void write(FriendlyByteBuf b){b.writeVarInt(caster);b.writeVarInt(target);b.writeVarInt(permission);b.writeVarInt(stage);b.writeVarInt(duration);b.writeDouble(x);b.writeDouble(y);b.writeDouble(z);b.writeFloat(radius);}
    }
    /**
     * Kannodi HUD state, sent only to the owner. phase = LactoblastAbility.Phase ordinal.
     * Passives: EUFORIA remaining/cooldown, nails reserve (current/max) and nails cooldown.
     */
    public record KannodiState(int cooldown,boolean fullSet,int phase,int phaseRemaining,
            int euforia,int euforiaCooldown,float charge,float maxCharge,int nailsCooldown) {
        static KannodiState read(FriendlyByteBuf b){return new KannodiState(b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readVarInt(),
                b.readVarInt(),b.readVarInt(),b.readFloat(),b.readFloat(),b.readVarInt());}
        void write(FriendlyByteBuf b){b.writeVarInt(cooldown);b.writeBoolean(fullSet);b.writeVarInt(phase);b.writeVarInt(phaseRemaining);
            b.writeVarInt(euforia);b.writeVarInt(euforiaCooldown);b.writeFloat(charge);b.writeFloat(maxCharge);b.writeVarInt(nailsCooldown);}
    }
    /** Kannodi passive visuals for him and every watcher. kind = KannodiPassives.FX_*; value/duration depend on the kind. */
    public record KannodiFx(int entity,int kind,float value,int duration) {}
    /** Kannodi asks to release the Clavos de la Venganza (validated on the server). */
    public record KannodiNails() {}
    /** Franco passives FX: momentum (self + watchers), dodge, foul knock-down / its end (on the fouled mob). */
    /** Exio's ultimate HUD state (owner only). phase = ExioUltimate.Phase ordinal; song index and pattern seed for the challenge. */
    /** ...and the piece passives: parry reserve and guard left, combo stacks and ticks left, flip cooldown, the blessing. */
    public record ExioState(int cooldown,boolean fullSet,int phase,int remaining,int song,long seed,int hits,
                            float parry,int guard,int combo,int comboLeft,int flipCooldown,boolean blessed) {
        static ExioState read(FriendlyByteBuf b){return new ExioState(b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readLong(),b.readVarInt(),
                b.readFloat(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean());}
        void write(FriendlyByteBuf b){b.writeVarInt(cooldown);b.writeBoolean(fullSet);b.writeVarInt(phase);b.writeVarInt(remaining);b.writeVarInt(song);b.writeLong(seed);b.writeVarInt(hits);
            b.writeFloat(parry);b.writeVarInt(guard);b.writeVarInt(combo);b.writeVarInt(comboLeft);b.writeVarInt(flipCooldown);b.writeBoolean(blessed);}
    }
    /** Exio: V on guard (chest), the second jump in the air (boots). Client -> server, validated there. */
    public record ExioParry() {}
    public record ExioFlip() {}
    /** Exio's current critical points (owner only): entity ids and zones (ExioUltimate.FRONT..RIGHT). */
    public record ExioPoints(int[] entities,byte[] zones) {
        static ExioPoints read(FriendlyByteBuf b){int n=b.readVarInt();int[] e=new int[n];byte[] z=new byte[n];for(int i=0;i<n;i++){e[i]=b.readVarInt();z[i]=b.readByte();}return new ExioPoints(e,z);}
        void write(FriendlyByteBuf b){b.writeVarInt(entities.length);for(int i=0;i<entities.length;i++){b.writeVarInt(entities[i]);b.writeByte(zones[i]);}}
    }
    /** The ultimate / challenge ended (owner only): ExioUltimate.END_* decides the music fade. */
    public record ExioEnd(int reason) {}
    public static final int EXIO_FX_START=0,EXIO_FX_CRIT=1,EXIO_FX_BLESSING=2,EXIO_FX_PARRY_STANCE=3,EXIO_FX_PARRY=4,EXIO_FX_FLIP=5;
    /** Exio FX for everyone around: start burst, crit impact (value = true damage dealt, normal = the normal hit's damage). */
    public record ExioFx(int entity,int kind,double x,double y,double z,float value,float normal) {}
    /** Client -> server: challenge verdict. */
    public record ExioChallenge(boolean success,int misses) {}
    /** Client -> server: melee strike on the critical point of this entity (validated on the server). */
    public record ExioStrike(int entity) {}
    /** Exio swung during the duel: step of the 5-strike combo (client -> server, cosmetic). */
    public record ExioCombo(int step) {}
    /** Exio's combo swing for the players watching him (server -> client, cosmetic). */
    public record ExioSwing(int entity,int step) {}
    /** Darkgo's duel (to the target): words to type (space separated) and the time for all of them. */
    public record DarkgoDuel(int darkgo,int session,String words,int ticks) {}
    /** The target's answer to word {@code index} (judged by the server). */
    public record DarkgoWord(int darkgo,int session,int index,String typed) {}
    /** The duel's typing is over (exchange starting, or cancelled): closes the screen. */
    public record DarkgoDuelEnd(int session) {}
    /** The duel target blocks a blow (target + watchers): crossed forearms for {@code ticks}. */
    public record DarkgoBlock(int entity,int ticks) {}
    /** Darkgo throws a blow at this player: their camera turns to his face for {@code ticks}. */
    public record DarkgoLook(int darkgo,int ticks) {}
    /** Darkgo's Forcejeo: space presses of the grappled player since the last packet (judged by the server). */
    public record DarkgoGrip(int darkgo,int presses) {}
    public record DarkgoForce(int darkgo,int round,boolean hit) {}
    /** Alanreyes' grab: space presses of the held player since the last packet (judged by the server). */
    public record AlanreyesGrip(int alan,int presses) {}
    /** Darkgo's ground warnings, bolts and spikes (DarkgoAttacks.FX_*), for everyone who sees him. */
    public record DarkgoFx(int kind,double x,double y,double z,double x2,double z2,float size,int ticks) {}
    public record FrancoFx(int entity,int kind,float value,int duration,boolean boss) {}
    /** Lactoblast visuals for the caster and every watcher. phase IDLE = ended/cancelled; elapsed = ticks since activation. */
    public record LactoblastVisual(int caster,int phase,int elapsed,double x,double y,double z) {
        static LactoblastVisual read(FriendlyByteBuf b){return new LactoblastVisual(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble());}
        void write(FriendlyByteBuf b){b.writeVarInt(caster);b.writeVarInt(phase);b.writeVarInt(elapsed);b.writeDouble(x);b.writeDouble(y);b.writeDouble(z);}
    }
    /** La Pulga HUD state, sent only to Franco. phase = PulgaAbility.Phase ordinal; opportunity 0 = no dribble prompt. */
    public record PulgaState(int cooldown,boolean fullSet,int phase,int phaseRemaining,int combo,float damage,
            int opportunity,int opportunityTarget,int opportunityRemaining) {
        static PulgaState read(FriendlyByteBuf b){return new PulgaState(b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readFloat(),
                b.readVarInt(),b.readVarInt(),b.readVarInt());}
        void write(FriendlyByteBuf b){b.writeVarInt(cooldown);b.writeBoolean(fullSet);b.writeVarInt(phase);b.writeVarInt(phaseRemaining);b.writeVarInt(combo);
            b.writeFloat(damage);b.writeVarInt(opportunity);b.writeVarInt(opportunityTarget);b.writeVarInt(opportunityRemaining);}
    }
    /** La Pulga visuals for Franco and every watcher. event = PulgaAbility.Event ordinal; elapsed = ticks into the phase. */
    public record PulgaVisual(int caster,int phase,int elapsed,int combo,int event,int target,float side,double x,double y,double z) {
        static PulgaVisual read(FriendlyByteBuf b){return new PulgaVisual(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),
                b.readVarInt(),b.readFloat(),b.readDouble(),b.readDouble(),b.readDouble());}
        void write(FriendlyByteBuf b){b.writeVarInt(caster);b.writeVarInt(phase);b.writeVarInt(elapsed);b.writeVarInt(combo);b.writeVarInt(event);
            b.writeVarInt(target);b.writeFloat(side);b.writeDouble(x);b.writeDouble(y);b.writeDouble(z);}
    }
    /** Franco's requests: kind 0 = take the shot, 1 = dribble the open prompt {@code opportunity}. */
    public record PulgaAction(int kind,int opportunity) {}
    /** An entity entered/left a slow-motion field (factor 1 = normal). */
    public record SlowVisual(int entity,float factor) {}

    public static void register() {
        // La Pulga: R starts the play; everything else goes through PulgaAction.
        CharacterAbilities.register(CharacterAbilities.FRANCO,(player,selection)->PulgaAbility.begin(player));
        CharacterAbilities.register(CharacterAbilities.CHEEMS,(player,selection)->selection.choice()>=0
                && selection.choice()<AdministrativePermission.values().length
                && AbilityCasting.begin(player,AdministrativePermission.values()[selection.choice()],selection.self()));
        // Lactoblast has no client parameters: aim, origins, damage and range are all server-side.
        CharacterAbilities.register(CharacterAbilities.EXIO,(player,selection)->ExioUltimate.begin(player));
        // Lactosil (choice = the aimed entity) or, once evolved, Lactoblast; LactosilAbility decides.
        CharacterAbilities.register(CharacterAbilities.KANNODI,(player,selection)->LactosilAbility.begin(player,selection.choice()));
        CHANNEL.registerMessage(0,Use.class,(m,b)->{b.writeUtf(m.character(),64);b.writeVarInt(m.permission());b.writeBoolean(m.self());},
                b->new Use(b.readUtf(64),b.readVarInt(),b.readBoolean()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{
                ServerPlayer player=context.getSender();if(player==null)return;
                if(!CharacterAbilities.activate(player,m.character(),new CharacterAbilities.Selection(m.permission(),m.self()))
                        && CharacterAbilities.CHEEMS.equals(m.character()))
                    AbilityPresentation.rejected(player);
                syncPlayer(player);
            });context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1,State.class,(m,b)->{b.writeVarInt(m.cooldown);b.writeBoolean(m.fullSet);b.writeVarInt(m.muted);
                    b.writeVarInt(m.timeout);b.writeVarInt(m.casting);b.writeVarInt(m.castingPermission);b.writeBoolean(m.empowered);},
                b->new State(b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean()),(m,c)->{
                    c.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            ()->()->net.smartgo.smartcraft.client.ability.AbilityClient.state(m)));
                    c.get().setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2,Visual.class,Visual::write,Visual::read,(m,c)->{
            c.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    ()->()->net.smartgo.smartcraft.client.ability.AbilityClient.visual(m)));
            c.get().setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3,Preview.class,(m,b)->{b.writeVarInt(m.permission);b.writeBoolean(m.self);},
                b->new Preview(b.readVarInt(),b.readBoolean()),(m,c)->{
                    var context=c.get();context.enqueueWork(()->{if(context.getSender()!=null)AbilityPresentation.preview(context.getSender(),m.permission,m.self);});
                    context.setPacketHandled(true);
                },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(4,TargetInfo.class,TargetInfo::write,TargetInfo::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.AbilityClient.target(m)));
        client(5,AreaVisual.class,AreaVisual::write,AreaVisual::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.AbilityClient.area(m)));
        client(6,Notice.class,Notice::write,Notice::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.AbilityClient.notice(m)));
        client(7,CastVisual.class,CastVisual::write,CastVisual::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.AbilityClient.cast(m)));
        CHANNEL.registerMessage(8,Cancel.class,(m,b)->{},b->new Cancel(),(m,c)->{
            var context=c.get();context.enqueueWork(()->{if(context.getSender()!=null)AbilityCasting.cancel(context.getSender());});context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(9,KannodiState.class,KannodiState::write,KannodiState::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.KannodiClient.state(m)));
        client(10,LactoblastVisual.class,LactoblastVisual::write,LactoblastVisual::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.KannodiClient.visual(m)));
        client(11,PulgaState.class,PulgaState::write,PulgaState::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.PulgaClient.state(m)));
        client(12,PulgaVisual.class,PulgaVisual::write,PulgaVisual::read,m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                ()->()->net.smartgo.smartcraft.client.ability.PulgaClient.visual(m)));
        CHANNEL.registerMessage(13,PulgaAction.class,(m,b)->{b.writeVarInt(m.kind);b.writeVarInt(m.opportunity);},
                b->new PulgaAction(b.readVarInt(),b.readVarInt()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{
                ServerPlayer player=context.getSender();if(player==null)return;
                if(m.kind()==0)PulgaAbility.shoot(player);else if(m.kind()==1)PulgaAbility.dribble(player,m.opportunity());
                syncPlayer(player);
            });context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(14,SlowVisual.class,(m,b)->{b.writeVarInt(m.entity);b.writeFloat(m.factor);},b->new SlowVisual(b.readVarInt(),b.readFloat()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.SlowdownClient.slow(m)));
        client(15,KannodiFx.class,(m,b)->{b.writeVarInt(m.entity);b.writeVarInt(m.kind);b.writeFloat(m.value);b.writeVarInt(m.duration);},
                b->new KannodiFx(b.readVarInt(),b.readVarInt(),b.readFloat(),b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.KannodiPassivesClient.fx(m)));
        CHANNEL.registerMessage(16,KannodiNails.class,(m,b)->{},b->new KannodiNails(),(m,c)->{
            var context=c.get();context.enqueueWork(()->{
                ServerPlayer player=context.getSender();if(player==null)return;
                KannodiPassives.releaseNails(player);syncPlayer(player);
            });context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(18,ExioState.class,ExioState::write,ExioState::read,
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.ExioClient.state(m)));
        client(19,ExioPoints.class,ExioPoints::write,ExioPoints::read,
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.ExioClient.points(m)));
        client(20,ExioEnd.class,(m,b)->b.writeVarInt(m.reason),b->new ExioEnd(b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.ExioClient.end(m)));
        client(21,ExioFx.class,(m,b)->{b.writeVarInt(m.entity);b.writeVarInt(m.kind);b.writeDouble(m.x);b.writeDouble(m.y);b.writeDouble(m.z);b.writeFloat(m.value);b.writeFloat(m.normal);},
                b->new ExioFx(b.readVarInt(),b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readFloat()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.ExioClient.fx(m)));
        CHANNEL.registerMessage(22,ExioChallenge.class,(m,b)->{b.writeBoolean(m.success);b.writeVarInt(m.misses);},b->new ExioChallenge(b.readBoolean(),b.readVarInt()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();if(player!=null)ExioUltimate.challengeResult(player,m.success(),m.misses());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(23,ExioStrike.class,(m,b)->b.writeVarInt(m.entity),b->new ExioStrike(b.readVarInt()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();if(player!=null)ExioUltimate.strike(player,m.entity());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(24,ExioCombo.class,(m,b)->b.writeVarInt(m.step),b->new ExioCombo(b.readVarInt()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();if(player!=null)ExioUltimate.comboSwing(player,m.step());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(25,ExioSwing.class,(m,b)->{b.writeVarInt(m.entity);b.writeVarInt(m.step);},b->new ExioSwing(b.readVarInt(),b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.ExioMoves.remote(m.entity(),m.step())));
        client(26,DarkgoDuel.class,(m,b)->{b.writeVarInt(m.darkgo);b.writeVarInt(m.session);b.writeUtf(m.words,256);b.writeVarInt(m.ticks);},
                b->new DarkgoDuel(b.readVarInt(),b.readVarInt(),b.readUtf(256),b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.DarkgoDuelClient.open(m)));
        CHANNEL.registerMessage(27,DarkgoWord.class,(m,b)->{b.writeVarInt(m.darkgo);b.writeVarInt(m.session);b.writeVarInt(m.index);b.writeUtf(m.typed,32);},
                b->new DarkgoWord(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readUtf(32)),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();
                if(player!=null&&player.level().getEntity(m.darkgo()) instanceof net.smartgo.smartcraft.entity.Darkgo darkgo)
                    darkgo.submitWord(player,m.session(),m.index(),m.typed());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(28,DarkgoDuelEnd.class,(m,b)->b.writeVarInt(m.session),b->new DarkgoDuelEnd(b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.DarkgoDuelClient.end(m)));
        client(29,DarkgoBlock.class,(m,b)->{b.writeVarInt(m.entity);b.writeVarInt(m.ticks);},b->new DarkgoBlock(b.readVarInt(),b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.DarkgoDuelClient.block(m)));
        client(30,DarkgoFx.class,(m,b)->{b.writeVarInt(m.kind);b.writeDouble(m.x);b.writeDouble(m.y);b.writeDouble(m.z);b.writeDouble(m.x2);b.writeDouble(m.z2);b.writeFloat(m.size);b.writeVarInt(m.ticks);},
                b->new DarkgoFx(b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.DarkgoFxClient.fx(m)));
        client(31,DarkgoLook.class,(m,b)->{b.writeVarInt(m.darkgo);b.writeVarInt(m.ticks);},b->new DarkgoLook(b.readVarInt(),b.readVarInt()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.DarkgoDuelClient.look(m)));
        CHANNEL.registerMessage(36,DarkgoForce.class,(m,b)->{b.writeVarInt(m.darkgo);b.writeVarInt(m.round);b.writeBoolean(m.hit);},b->new DarkgoForce(b.readVarInt(),b.readVarInt(),b.readBoolean()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();
                if(player!=null&&player.level().getEntity(m.darkgo()) instanceof net.smartgo.smartcraft.entity.Darkgo darkgo)darkgo.forcePress(player,m.round(),m.hit());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(34,DarkgoGrip.class,(m,b)->{b.writeVarInt(m.darkgo);b.writeVarInt(m.presses);},b->new DarkgoGrip(b.readVarInt(),b.readVarInt()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();
                if(player!=null&&player.level().getEntity(m.darkgo()) instanceof net.smartgo.smartcraft.entity.Darkgo darkgo)darkgo.grapplePress(player,m.presses());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(35,AlanreyesGrip.class,(m,b)->{b.writeVarInt(m.alan);b.writeVarInt(m.presses);},b->new AlanreyesGrip(b.readVarInt(),b.readVarInt()),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();
                if(player!=null&&player.level().getEntity(m.alan()) instanceof net.smartgo.smartcraft.entity.Alanreyes alan)alan.grabPress(player,m.presses());
                else if(player!=null&&player.level().getEntity(m.alan()) instanceof net.smartgo.smartcraft.entity.HeadCrawler crawler)crawler.tearPress(player,m.presses());});
            context.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(32,ExioParry.class,(m,b)->{},b->new ExioParry(),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();if(player!=null&&!ExioPassives.guard(player))syncPlayer(player);});
            context.setPacketHandled(true);},Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(33,ExioFlip.class,(m,b)->{},b->new ExioFlip(),(m,c)->{
            var context=c.get();context.enqueueWork(()->{ServerPlayer player=context.getSender();if(player!=null&&!ExioPassives.flip(player))syncPlayer(player);});
            context.setPacketHandled(true);},Optional.of(NetworkDirection.PLAY_TO_SERVER));
        client(17,FrancoFx.class,(m,b)->{b.writeVarInt(m.entity);b.writeVarInt(m.kind);b.writeFloat(m.value);b.writeVarInt(m.duration);b.writeBoolean(m.boss);},
                b->new FrancoFx(b.readVarInt(),b.readVarInt(),b.readFloat(),b.readVarInt(),b.readBoolean()),
                m->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->net.smartgo.smartcraft.client.ability.FrancoPassivesClient.fx(m)));
    }
    public static void exioPoints(ServerPlayer player,java.util.Map<java.util.UUID,Integer> points,java.util.Map<java.util.UUID,LivingEntity> entities) {
        int[] ids=new int[points.size()];byte[] zones=new byte[points.size()];int i=0;
        for(var e:points.entrySet()){LivingEntity entity=entities.get(e.getKey());ids[i]=entity==null?-1:entity.getId();zones[i++]=(byte)(int)e.getValue();}
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new ExioPoints(ids,zones));
    }
    public static void exioEnd(ServerPlayer player,int reason){CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new ExioEnd(reason));}
    public static void exioFx(ServerPlayer player,int kind,net.minecraft.world.phys.Vec3 at,float value,float normal) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->player),new ExioFx(player.getId(),kind,at.x,at.y,at.z,value,normal));
    }
    public static void exioSwing(ServerPlayer player,int step) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(()->player),new ExioSwing(player.getId(),step));
    }
    public static void darkgoDuel(ServerPlayer player,int darkgo,int session,String words,int ticks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new DarkgoDuel(darkgo,session,words,ticks));
    }
    public static void darkgoDuelEnd(ServerPlayer player,int session){CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new DarkgoDuelEnd(session));}
    public static void darkgoFx(net.minecraft.world.entity.Entity darkgo,int kind,double x,double y,double z,double x2,double z2,float size,int ticks) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(()->darkgo),new DarkgoFx(kind,x,y,z,x2,z2,size,ticks));
    }
    public static void darkgoLook(net.minecraft.world.entity.Entity darkgo,net.minecraft.world.entity.Entity target,int ticks) {
        if(target instanceof ServerPlayer player)CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new DarkgoLook(darkgo.getId(),ticks));
    }
    public static void darkgoBlock(LivingEntity target,int ticks) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->target),new DarkgoBlock(target.getId(),ticks));
    }
    public static void francoFx(LivingEntity entity,int kind,float value,int duration) { francoFxAt(entity,kind,value,duration,false); }
    public static void francoFxAt(LivingEntity entity,int kind,float value,int duration,boolean boss) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->entity),new FrancoFx(entity.getId(),kind,value,duration,boss));
    }
    public static void francoFxTo(ServerPlayer watcher,LivingEntity entity,int kind,float value,int duration,boolean boss) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->watcher),new FrancoFx(entity.getId(),kind,value,duration,boss));
    }
    public static void kannodiFx(LivingEntity entity,int kind,float value,int duration) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->entity),new KannodiFx(entity.getId(),kind,value,duration));
    }
    public static void kannodiFxTo(ServerPlayer watcher,LivingEntity entity,int kind,float value,int duration) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->watcher),new KannodiFx(entity.getId(),kind,value,duration));
    }
    public static void pulga(ServerPlayer caster,PulgaAbility.Phase phase,int elapsed,int combo,PulgaAbility.Event event,int target,float side,net.minecraft.world.phys.Vec3 at) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->caster),
                new PulgaVisual(caster.getId(),phase.ordinal(),elapsed,combo,event.ordinal(),target,side,at.x,at.y,at.z));
    }
    public static void pulgaTo(ServerPlayer watcher,ServerPlayer caster,PulgaAbility.Phase phase,int elapsed,int combo) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->watcher),new PulgaVisual(caster.getId(),phase.ordinal(),elapsed,combo,
                PulgaAbility.Event.STATE.ordinal(),-1,0,caster.getX(),caster.getY(),caster.getZ()));
    }
    /** Impact blast, for everyone around the impact point (the ball may be far from Franco). */
    public static void pulgaBlast(ServerPlayer caster,net.minecraft.world.phys.Vec3 at) {
        CHANNEL.send(PacketDistributor.NEAR.with(PacketDistributor.TargetPoint.p(at.x,at.y,at.z,96,caster.level().dimension())),
                new PulgaVisual(caster.getId(),PulgaAbility.Phase.IDLE.ordinal(),0,0,PulgaAbility.Event.BLAST.ordinal(),-1,0,at.x,at.y,at.z));
    }
    public static void slow(net.minecraft.world.entity.Entity entity,float factor) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->entity),new SlowVisual(entity.getId(),factor));
    }
    public static void slowTo(ServerPlayer watcher,net.minecraft.world.entity.Entity entity,float factor) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->watcher),new SlowVisual(entity.getId(),factor));
    }
    public static void lactoblast(ServerPlayer caster,LactoblastAbility.Phase phase,int elapsed,net.minecraft.world.phys.Vec3 anchor) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->caster),
                new LactoblastVisual(caster.getId(),phase.ordinal(),elapsed,anchor.x,anchor.y,anchor.z));
    }
    public static void lactoblastTo(ServerPlayer watcher,ServerPlayer caster,LactoblastAbility.Phase phase,int elapsed,net.minecraft.world.phys.Vec3 anchor) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->watcher),
                new LactoblastVisual(caster.getId(),phase.ordinal(),elapsed,anchor.x,anchor.y,anchor.z));
    }
    private static <T> void client(int id,Class<T> type,java.util.function.BiConsumer<T,FriendlyByteBuf> encoder,
            java.util.function.Function<FriendlyByteBuf,T> decoder,java.util.function.Consumer<T> handler) {
        CHANNEL.registerMessage(id,type,encoder,decoder,(message,supplier)->{
            supplier.get().enqueueWork(()->handler.accept(message));supplier.get().setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public static void syncPlayer(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new State(
                CharacterAbilities.cooldown(player,CharacterAbilities.CHEEMS),CharacterAbilities.fullSet(player,CharacterAbilities.CHEEMS),
                AdministrativeEffects.remaining(player,AdministrativePermission.MUTE),AdministrativeEffects.remaining(player,AdministrativePermission.TIMEOUT),
                AbilityCasting.remaining(player),AbilityCasting.permission(player),AdministrativeEffects.empowered(player)));
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new KannodiState(
                CharacterAbilities.cooldown(player,CharacterAbilities.KANNODI),CharacterAbilities.fullSet(player,CharacterAbilities.KANNODI),
                LactoblastAbility.phase(player).ordinal(),LactoblastAbility.phaseRemaining(player),
                KannodiPassives.euforiaRemaining(player),KannodiPassives.euforiaCooldown(player),KannodiPassives.charge(player),
                KannodiBalance.NAILS_MAX_CHARGE,KannodiPassives.nailsCooldown(player)));
        var dribbleTarget=PulgaAbility.opportunityTarget(player);
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new PulgaState(
                CharacterAbilities.cooldown(player,CharacterAbilities.FRANCO),CharacterAbilities.fullSet(player,CharacterAbilities.FRANCO),
                PulgaAbility.phase(player).ordinal(),PulgaAbility.phaseRemaining(player),PulgaAbility.combo(player),PulgaAbility.storedDamage(player),
                PulgaAbility.opportunity(player),dribbleTarget==null?-1:dribbleTarget.getId(),PulgaAbility.opportunityRemaining(player)));
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new ExioState(
                CharacterAbilities.cooldown(player,CharacterAbilities.EXIO),CharacterAbilities.fullSet(player,CharacterAbilities.EXIO),
                ExioUltimate.phase(player).ordinal(),ExioUltimate.remaining(player),ExioUltimate.song(player),ExioUltimate.seed(player),ExioUltimate.hits(player),
                ExioPassives.parryCharge(player),ExioPassives.guardRemaining(player),ExioPassives.comboStacks(player),ExioPassives.comboLeft(player),
                ExioPassives.flipCooldown(player),ExioUltimate.blessed(player)));
        var target=AbilityCasting.target(player);
        if(target!=null)target(player,AbilityPresentation.describe(player,target,AdministrativePermission.values()[AbilityCasting.permission(player)],true));
    }
    public static void target(ServerPlayer player,TargetInfo packet){CHANNEL.send(PacketDistributor.PLAYER.with(()->player),packet);}
    public static void notice(ServerPlayer player,Notice packet){CHANNEL.send(PacketDistributor.PLAYER.with(()->player),packet);}
    public static void area(net.minecraft.server.level.ServerLevel level,AreaVisual packet){CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension),packet);}
    public static void areaTo(ServerPlayer player,AreaVisual packet){CHANNEL.send(PacketDistributor.PLAYER.with(()->player),packet);}
    public static void cast(ServerPlayer player,LivingEntity target,AdministrativePermission permission,int stage) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(()->player.level().dimension()),new CastVisual(player.getId(),target.getId(),permission.ordinal(),stage,
                permission.castTicks,target.getX(),target.getY(),target.getZ(),(float)AbilityBalance.radius(permission,AdministrativeEffects.empowered(player))));
    }
    /** Stage 3: the caster strikes the cinematic pose before charging. */
    public static void pose(ServerPlayer player,LivingEntity target,AdministrativePermission permission,int duration) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(()->player.level().dimension()),new CastVisual(player.getId(),target.getId(),permission.ordinal(),3,
                duration,target.getX(),target.getY(),target.getZ(),(float)AbilityBalance.radius(permission,AdministrativeEffects.empowered(player))));
    }
    public static void cancelCast(ServerPlayer player,AdministrativePermission permission) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(()->player.level().dimension()),new CastVisual(player.getId(),-1,permission.ordinal(),2,0,0,0,0,0));
    }
    private static Visual snapshot(LivingEntity entity) {
        return new Visual(entity.getId(),AdministrativeEffects.remaining(entity,AdministrativePermission.TIMEOUT),
                AdministrativeEffects.remaining(entity,AdministrativePermission.MUTE),AdministrativeEffects.remaining(entity,AdministrativePermission.ADMIN),
                AdministrativeEffects.frozen(entity),AdministrativeEffects.label(entity),AdministrativeEffects.labelRemaining(entity),
                AdministrativeEffects.labelColor(entity),entity.getX(),entity.getY(),entity.getZ(),entity.getDimensions(entity.getPose()).height);
    }
    public static void syncEntity(LivingEntity entity) {CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->entity),snapshot(entity));}
    public static void syncEntityTo(LivingEntity entity,ServerPlayer player) {CHANNEL.send(PacketDistributor.PLAYER.with(()->player),snapshot(entity));}
}
