package net.smartgo.smartcraft.client.ability;

import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID,value=Dist.CLIENT)
public final class AbilityClient {
    public static final KeyMapping KEY=new KeyMapping("key.smartcraft.special",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_J,"key.categories.smartcraft");
    static int cooldown,muted,timeout,casting,castingPermission=-1;
    /** Length of the cooldown in progress (it is shorter while self-administrator), for the HUD bar. */
    static int cooldownTotal=AbilityBalance.COOLDOWN;
    /** CheemsFroger gave himself ADMINISTRATOR: bigger areas (see AbilityBalance.radius). */
    private static boolean empowered;
    /** The flag comes with the ability state; the effect itself (synched on its own) says when it ran out. */
    static boolean empowered(){var p=Minecraft.getInstance().player;return empowered&&p!=null&&p.hasEffect(ModAbilityEffects.ADMINISTRATOR.get());}
    static double radius(AdministrativePermission permission){return AbilityBalance.radius(permission,empowered());}
    static AdministrativePermission selected;
    static AbilityNetwork.TargetInfo targetInfo;
    static long targetReceived;
    private static boolean heldBefore,ignoreHeld,requestPending;
    private static long pendingUntil;
    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;
    record Mark(AbilityNetwork.Visual visual,long received) {}
    static final Map<Integer,Mark> MARKS=new HashMap<>();
    private record Frozen(net.minecraft.world.entity.LivingEntity entity,boolean updates,int tick) {}
    private static final Map<Integer,Frozen> FROZEN=new HashMap<>();
    private AbilityClient() {}
    public static long now(){var level=Minecraft.getInstance().level;return level==null?0:level.getGameTime();}
    /** A character ultimate Matiasmanco borrowed is running and needs its own keys (J, clicks). */
    public static boolean borrowedBusy(){return ExioClient.running()||PulgaClient.active()||KannodiClient.locked()||casting>0||selected!=null;}
    public static boolean keyHeld(){
        var mc=Minecraft.getInstance();var key=KEY.getKey();
        if(key.getType()==InputConstants.Type.MOUSE)return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),key.getValue())==GLFW.GLFW_PRESS;
        return key.getType()==InputConstants.Type.KEYSYM?InputConstants.isKeyDown(mc.getWindow().getWindow(),key.getValue()):KEY.isDown();
    }
    public static void ignoreHeldKey(){ignoreHeld=true;}
    public static void sound(SoundEvent event,float volume,float pitch){Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event,pitch,volume));}
    public static void sound(net.minecraft.core.Holder<SoundEvent> event,float volume,float pitch){sound(event.value(),volume,pitch);}
    private static void thaw(int id){Frozen frozen=FROZEN.remove(id);if(frozen!=null)frozen.entity.canUpdate(frozen.updates);}
    private static void thawAll(){for(int id:new ArrayList<>(FROZEN.keySet()))thaw(id);}
    private static void freeze(AbilityNetwork.Visual v){
        var level=Minecraft.getInstance().level;if(level==null)return;var entity=level.getEntity(v.entityId());
        if(!v.frozen()||v.timeout()<=0){thaw(v.entityId());return;}
        if(entity instanceof net.minecraft.world.entity.LivingEntity living&&!(entity instanceof net.minecraft.world.entity.player.Player)){
            FROZEN.computeIfAbsent(v.entityId(),id->new Frozen(living,living.canUpdate(),living.tickCount));living.canUpdate(false);living.setDeltaMovement(Vec3.ZERO);
        }
    }
    public static void state(AbilityNetwork.State state){
        boolean finished=casting>0&&state.casting()==0;
        if(state.cooldown()>cooldown)cooldownTotal=Math.max(1,state.cooldown());
        empowered=state.empowered();
        cooldown=state.cooldown();muted=state.muted();timeout=state.timeout();casting=state.casting();castingPermission=state.castingPermission();
        requestPending=false;
        if(!state.fullSet()||cooldown>0||muted>0||timeout>0||casting>0)selected=null;
        if(finished&&selected==null)targetInfo=null;
    }
    private static void ensureLevel(){var level=Minecraft.getInstance().level;if(level!=lastLevel){thawAll();MARKS.clear();ModerationWorld.clear();ModerationHud.clear();ModerationCinematic.clear();KannodiClient.clear();PulgaClient.clear();SlowdownClient.clear();KannodiPassivesClient.clear();FrancoPassivesClient.clear();ExioClient.clear();selected=null;targetInfo=null;lastLevel=level;}}
    public static void visual(AbilityNetwork.Visual visual){
        ensureLevel();
        if(Minecraft.getInstance().level==null)return;freeze(visual);
        if(visual.timeout()==0&&visual.mute()==0&&visual.admin()==0&&visual.labelTicks()==0)MARKS.remove(visual.entityId());
        else MARKS.put(visual.entityId(),new Mark(visual,now()));
    }
    public static void target(AbilityNetwork.TargetInfo info){
        ensureLevel();
        if(info.locked()||selected!=null&&selected.ordinal()==info.permission()){targetInfo=info;targetReceived=now();}
    }
    public static void area(AbilityNetwork.AreaVisual info){ensureLevel();if(Minecraft.getInstance().level!=null)ModerationWorld.area(info);}
    public static void cast(AbilityNetwork.CastVisual info){ensureLevel();if(Minecraft.getInstance().level==null)return;
        if(info.stage()==3){ModerationCinematic.pose(info.caster(),info.duration());return;}
        if(info.stage()==2)ModerationCinematic.stop(info.caster());
        ModerationWorld.cast(info);}
    public static void notice(AbilityNetwork.Notice info){requestPending=false;ModerationHud.notice(info);}
    public static boolean ready(){var p=Minecraft.getInstance().player;return p!=null&&p.isAlive()&&!p.isSpectator()&&cooldown<=0&&muted<=0&&timeout<=0&&casting<=0&&CharacterAbilities.fullSet(p,CharacterAbilities.CHEEMS);}
    public static void select(AdministrativePermission permission){
        if(!ready())return;selected=permission;targetInfo=null;requestPending=false;preview();sound(SoundEvents.EXPERIENCE_ORB_PICKUP,.18F,1.35F);
    }
    public static void cancel(){if(selected!=null)sound(SoundEvents.UI_BUTTON_CLICK,.18F,.7F);selected=null;targetInfo=null;requestPending=false;}
    static AdministrativePermission aiming(){return casting>0&&castingPermission>=0?AdministrativePermission.values()[castingPermission]:selected;}
    static boolean currentTarget(){return targetInfo!=null&&aiming()!=null&&targetInfo.permission()==aiming().ordinal()&&now()-targetReceived<20;}
    private static void preview(){var mc=Minecraft.getInstance();if(selected!=null&&mc.player!=null)AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Preview(selected.ordinal(),selected==AdministrativePermission.ADMIN&&mc.player.isShiftKeyDown()));}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();
        ensureLevel();
        if(mc.player==null||mc.level==null){cooldown=muted=timeout=casting=0;thawAll();selected=null;targetInfo=null;MARKS.clear();heldBefore=false;return;}
        if(!mc.isPaused()){cooldown=Math.max(0,cooldown-1);muted=Math.max(0,muted-1);timeout=Math.max(0,timeout-1);casting=Math.max(0,casting-1);}
        for(int id:new ArrayList<>(FROZEN.keySet())){Mark m=MARKS.get(id);if(m==null||remaining(m.visual.timeout(),m)<=0)thaw(id);}
        MARKS.entrySet().removeIf(entry->{var m=entry.getValue();return remaining(m.visual.timeout(),m)==0&&remaining(m.visual.mute(),m)==0&&remaining(m.visual.admin(),m)==0&&remaining(m.visual.labelTicks(),m)==0;});
        if(selected!=null&&!ready())cancel();
        if(requestPending&&now()>pendingUntil)requestPending=false;
        if(selected!=null&&now()%4==0&&mc.screen==null&&!requestPending)preview();
        boolean held=keyHeld();if(!held)ignoreHeld=false;
        while(KEY.consumeClick()){}
        if(held&&!heldBefore&&!ignoreHeld&&mc.screen==null&&mc.isWindowActive()){
            // Kannodi owns R while its full set is worn or Lactoblast runs; otherwise CheemsFroger behaves as before.
            if(net.smartgo.smartcraft.client.matias.MatiasClient.handlesKey()){ignoreHeld=true;}
            else if(PulgaClient.handlesKey()){PulgaClient.press();ignoreHeld=true;}
            else if(ExioClient.handlesKey()){ExioClient.press();ignoreHeld=true;}
            else if(KannodiClient.handlesKey()){KannodiClient.press();ignoreHeld=true;}
            else if(casting>0){AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Cancel());ignoreHeld=true;}
            else if(selected!=null){cancel();ignoreHeld=true;}
            else if(ready()){mc.setScreen(new RolesRadialScreen());sound(SoundEvents.BOOK_PAGE_TURN,.3F,1.3F);}
        }
        heldBefore=held;
    }
    @SubscribeEvent public static void confirm(InputEvent.InteractionKeyMappingTriggered event){
        var mc=Minecraft.getInstance();if(mc.screen!=null)return;
        if(PulgaClient.click(event))return;
        if(ExioClient.click(event))return;
        if(LactosilClient.click(event))return;
        if(KannodiClient.locked()){event.setCanceled(true);event.setSwingHand(false);return;}
        if(casting>0){event.setCanceled(true);event.setSwingHand(false);if(event.isUseItem())AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Cancel());return;}
        if(muted>0||timeout>0){if(event.isAttack()||event.isUseItem()&&mc.player!=null&&AdministrativeCombatEvents.offensiveItem(mc.player.getMainHandItem())){event.setCanceled(true);event.setSwingHand(false);}return;}
        if(selected==null)return;event.setCanceled(true);event.setSwingHand(false);
        if(event.isUseItem()){cancel();return;}
        if(event.isAttack()&&ready()&&!requestPending){
            requestPending=true;pendingUntil=now()+20;
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Use(CharacterAbilities.CHEEMS,selected.ordinal(),selected==AdministrativePermission.ADMIN&&mc.player.isShiftKeyDown()));
        }
    }
    @SubscribeEvent public static void input(MovementInputUpdateEvent event){if(timeout<=0)return;var input=event.getInput();input.forwardImpulse=input.leftImpulse=0;input.up=input.down=input.left=input.right=input.jumping=false;}
    static int remaining(int duration,Mark mark){return (int)Math.max(0,duration-(now()-mark.received));}
    @SubscribeEvent public static void renderEntity(RenderLivingEvent.Pre<?,?> event){Frozen frozen=FROZEN.get(event.getEntity().getId());if(frozen!=null){var e=event.getEntity();e.tickCount=frozen.tick;e.yRotO=e.getYRot();e.xRotO=e.getXRot();e.yBodyRotO=e.yBodyRot;e.yHeadRotO=e.yHeadRot;}}
    @SubscribeEvent public static void world(RenderLevelStageEvent event){if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_PARTICLES)ModerationWorld.render(event);}
    @SubscribeEvent public static void crosshair(RenderGuiOverlayEvent.Pre event){if(aiming()!=null&&event.getOverlay().id().equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.CROSSHAIR.id()))event.setCanceled(true);}
    @Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
    public static final class Registration{
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event){event.register(KEY);}
        @SubscribeEvent public static void hud(RegisterGuiOverlaysEvent event){event.registerAboveAll("character_ability",(gui,g,partial,width,height)->ModerationHud.render(g,partial,width,height));
            event.registerAboveAll("kannodi_ability",(gui,g,partial,width,height)->KannodiClient.render(g,partial,width,height));
            event.registerAboveAll(ModerationCinematic.OVERLAY.getPath(),(gui,g,partial,width,height)->ModerationCinematic.renderBars(g,partial,width,height));}
    }
}
