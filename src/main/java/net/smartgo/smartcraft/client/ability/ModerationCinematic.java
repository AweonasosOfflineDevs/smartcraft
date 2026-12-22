package net.smartgo.smartcraft.client.ability;

import java.util.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Mage pose played right after confirming a permission and before it charges (server stage 3).
 * Every client poses the caster; the caster's own client also gets a close frontal shot with letterbox bars.
 */
@Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID,value=Dist.CLIENT)
public final class ModerationCinematic {
    static final ResourceLocation OVERLAY=ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID,"ability_cinematic");
    /** Letterbox height per bar (fraction of screen). */
    private static final float BAR=.11F;
    /** Camera: degrees away from straight-on-the-face (towards the casting hand), pitch, and zoomed FOV. */
    private static final float CAMERA_ANGLE=14, CAMERA_DRIFT=8, CAMERA_PITCH=6, CAMERA_FOV=32;
    /** Pose timeline (fractions of the shot): wind-up, snap out, start relaxing. */
    private static final float WINDUP=.18F, THRUST=.1F, RELEASE=.86F;
    private static final HumanoidModel.ArmPose CAST=HumanoidModel.ArmPose.create("SMARTCRAFT_CAST",false,ModerationCinematic::pose);
    /** Framing of a shot: degrees away from the face (towards the main hand), slow orbit, pitch and zoomed FOV. */
    record Framing(float angle,float drift,float pitch,float fov){}
    static final Framing MAGE=new Framing(CAMERA_ANGLE,CAMERA_DRIFT,CAMERA_PITCH,CAMERA_FOV);
    private record Shot(long start,int duration){}
    private static final Map<Integer,Shot> POSES=new HashMap<>();
    private static boolean active,rotated;
    private static Shot shot;
    private static Framing framing=MAGE;
    /** Who started the running shot: a cancel from another ability must not cut it. */
    private static Object owner;
    private static float startYaw,savedYRot,savedYRotO,savedXRot,savedXRotO;
    private static CameraType savedCamera;
    private ModerationCinematic() {}

    /** Server confirmed the permission: strike the pose (and film it if it is us). */
    static void pose(int caster,int duration) {
        var mc=Minecraft.getInstance();if(mc.level==null||duration<=0)return;
        Shot s=new Shot(AbilityClient.now(),duration);POSES.put(caster,s);
        if(mc.player!=null&&caster==mc.player.getId())start(s,MAGE,ModerationCinematic.class);
    }
    /**
     * Same shot (camera, zoom, letterbox, hidden HUD) for another ability that animates the body itself.
     * {@code elapsed} ticks of the shot already passed (late packet).
     */
    static void film(Object who,int elapsed,int duration,Framing f) {
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||elapsed>=duration)return;
        start(new Shot(AbilityClient.now()-Math.max(0,elapsed),duration),f,who);
    }
    /** End the shot, only if {@code who} started it. */
    static void cut(Object who){if(active&&owner==who)end();}
    private static void start(Shot s,Framing f,Object who) {
        var mc=Minecraft.getInstance();
        if(!active)savedCamera=mc.options.getCameraType();
        active=true;shot=s;framing=f;owner=who;startYaw=mc.player.getYRot();
        // Front camera on purpose: camera mods such as Better Third Person take over THIRD_PERSON_BACK, copy the
        // (temporarily turned) player rotation and write it back when the shot ends, leaving the view turned ~156°.
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }
    /** Cast cancelled during the pose. */
    static void stop(int caster) {
        POSES.remove(caster);
        var player=Minecraft.getInstance().player;if(player!=null&&player.getId()==caster)cut(ModerationCinematic.class);
    }
    static void clear(){POSES.clear();end();}
    static boolean active(){return active;}
    /** The running shot was started by {@code who}. */
    static boolean filming(Object who){return active&&owner==who;}
    private static void end() {
        restoreView();
        if(active&&savedCamera!=null)Minecraft.getInstance().options.setCameraType(savedCamera);
        active=false;shot=null;savedCamera=null;owner=null;framing=MAGE;
    }
    private static float progress(Shot s,float partial){return (AbilityClient.now()-s.start+partial)/s.duration;}
    private static float smooth(float k){k=Mth.clamp(k,0,1);return k*k*(3-2*k);}
    private static float backOut(float k){k=Mth.clamp(k,0,1)-1;return 1+2.70158F*k*k*k+1.70158F*k*k;}
    /** 0 -> 1 -> 0 envelope used by the bars and the zoom. */
    private static float envelope(float t){return smooth(Math.min(t/.12F,(1-t)/.12F));}

    // ---------- Camera: orbit the shot by rotating the view only while the camera is set up ----------
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event) {
        var mc=Minecraft.getInstance();
        if(event.phase==TickEvent.Phase.END){restoreView();return;}
        if(!active)return;
        var player=mc.player;
        if(player==null||mc.level==null||!player.isAlive()){end();return;}
        float t=progress(shot,event.renderTickTime);
        if(t>=1){end();return;}
        // Almost straight at the face, slightly towards the casting hand so the arm reads in profile.
        float side=player.getMainArm()==HumanoidArm.RIGHT?-1:1;
        // THIRD_PERSON_FRONT already adds 180° to the yaw and flips the pitch.
        float yaw=startYaw-side*(framing.angle()+framing.drift()*smooth(t));
        savedYRot=player.getYRot();savedYRotO=player.yRotO;savedXRot=player.getXRot();savedXRotO=player.xRotO;rotated=true;
        player.setYRot(yaw);player.yRotO=yaw;player.setXRot(-framing.pitch());player.xRotO=-framing.pitch();
    }
    /** Fired right after Camera.setup: put the player's real view back before anything else reads it. */
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void camera(ViewportEvent.ComputeCameraAngles event){restoreView();}
    private static void restoreView() {
        if(!rotated)return;rotated=false;
        var player=Minecraft.getInstance().player;if(player==null)return;
        player.setYRot(savedYRot);player.yRotO=savedYRotO;player.setXRot(savedXRot);player.xRotO=savedXRotO;
    }
    /** Push in to a waist-up close-up. */
    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov event) {
        if(!active||!event.usedConfiguredFov())return;
        float t=Mth.clamp(progress(shot,(float)event.getPartialTick()),0,1);
        event.setFOV(Mth.lerp(envelope(t),event.getFOV(),framing.fov()));
    }
    @SubscribeEvent public static void highlight(RenderHighlightEvent.Block event){if(active)event.setCanceled(true);}

    // ---------- HUD: hide the interface and draw the letterbox ----------
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void hideHud(RenderGuiOverlayEvent.Pre event) {
        if(active&&!event.getOverlay().id().equals(OVERLAY))event.setCanceled(true);
    }
    static void renderBars(GuiGraphics g,float partial,int width,int height) {
        if(!active)return;
        int bar=Math.round(height*BAR*envelope(Mth.clamp(progress(shot,partial),0,1)));
        if(bar<=0)return;
        g.fill(0,0,width,bar,0xFF000000);g.fill(0,height-bar,width,height,0xFF000000);
    }

    // ---------- Pose: wind-up over the head, snap the casting arm out to the side, other arm down and back ----------
    @SubscribeEvent public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player=event.getEntity();Shot s=POSES.get(player.getId());if(s==null)return;
        if(progress(s,event.getPartialTick())>=1){POSES.remove(player.getId());return;}
        // Square the body to the head so the pose faces the same way as the shot.
        player.yBodyRot=player.yBodyRotO=player.getYHeadRot();
        var model=event.getRenderer().getModel();model.rightArmPose=CAST;model.leftArmPose=CAST;
    }
    private static void pose(HumanoidModel<?> model,LivingEntity entity,HumanoidArm arm) {
        Shot s=POSES.get(entity.getId());if(s==null)return;
        float time=AbilityClient.now()-s.start+Minecraft.getInstance().getFrameTime();
        float t=Mth.clamp(time/s.duration,0,1);
        ModelPart part=arm==HumanoidArm.RIGHT?model.rightArm:model.leftArm;
        float out=arm==HumanoidArm.RIGHT?1:-1,weight=t<RELEASE?1:1-smooth((t-RELEASE)/(1-RELEASE));
        float x,y,z;
        if(arm==entity.getMainArm()) {
            // Extended: horizontal, swung out to the side and a little forward; faint trembling with power.
            float tremble=Mth.sin(time*2.3F)*.035F;
            float outX=-Mth.HALF_PI+.05F+tremble,outY=.95F*out,outZ=.1F*out,backX=-2.8F;
            if(t<WINDUP){float k=smooth(t/WINDUP);x=Mth.lerp(k,part.xRot,backX);y=Mth.lerp(k,part.yRot,.2F*out);z=Mth.lerp(k,part.zRot,.3F*out);}
            else{float k=backOut((t-WINDUP)/THRUST);x=Mth.lerp(k,backX,outX);y=Mth.lerp(k,.2F*out,outY);z=Mth.lerp(k,.3F*out,outZ);}
        } else {
            // Off hand: angled down and out, slightly behind, like the sketch.
            float k=smooth(t/(WINDUP+THRUST));x=Mth.lerp(k,part.xRot,.35F);y=Mth.lerp(k,part.yRot,0);z=Mth.lerp(k,part.zRot,.75F*out);
        }
        part.xRot=Mth.lerp(weight,part.xRot,x);part.yRot=Mth.lerp(weight,part.yRot,y);part.zRot=Mth.lerp(weight,part.zRot,z);
    }
}
