package net.smartgo.smartcraft.client.ability;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Presentation only: projected ground rings, moderation markers and spectral cast geometry. */
final class ModerationWorld {
    private record Area(AbilityNetwork.AreaVisual packet,long received){}
    private record Cast(AbilityNetwork.CastVisual packet,long received){}
    private record Heights(Vec3 center,double radius,double[] y,long sampled){}
    private static final Map<UUID,Area> AREAS=new HashMap<>();
    private static final Map<Integer,Cast> CASTS=new HashMap<>();
    private static final List<Cast> BURSTS=new ArrayList<>();
    private static final Map<Object,Heights> TERRAIN=new HashMap<>();
    private static final int SEGMENTS=72;
    private ModerationWorld(){}
    static void clear(){AREAS.clear();CASTS.clear();BURSTS.clear();TERRAIN.clear();AMBIENT.clear();}
    static void area(AbilityNetwork.AreaVisual packet){if(packet.duration()<=0){AREAS.remove(packet.id());TERRAIN.remove(packet.id());}else AREAS.put(packet.id(),new Area(packet,AbilityClient.now()));}
    static void cast(AbilityNetwork.CastVisual packet){
        if(packet.permission()<0||packet.permission()>=5)return;
        if(packet.stage()==0)CASTS.put(packet.caster(),new Cast(packet,AbilityClient.now()));
        else {CASTS.remove(packet.caster());if(packet.stage()==1)BURSTS.add(new Cast(packet,AbilityClient.now()));}
    }
    static void render(RenderLevelStageEvent event){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;
        if(AREAS.isEmpty()&&CASTS.isEmpty()&&BURSTS.isEmpty()&&AbilityClient.MARKS.isEmpty()&&!AbilityClient.currentTarget())return;
        long now=AbilityClient.now();float partial=event.getPartialTick();
        AREAS.values().removeIf(area->now-area.received>=area.packet.duration());
        CASTS.values().removeIf(cast->now-cast.received>cast.packet.duration()+20);
        BURSTS.removeIf(cast->now-cast.received>24);
        if(now%100==0)TERRAIN.entrySet().removeIf(e->now-e.getValue().sampled>60);
        PoseStack pose=event.getPoseStack();Vec3 camera=event.getCamera().getPosition();
        pose.pushPose();pose.translate(-camera.x,-camera.y,-camera.z);
        var buffers=mc.renderBuffers().bufferSource();VertexConsumer vertices=buffers.getBuffer(ModerationRenderType.SPECTRAL);
        for(Area area:AREAS.values()){
            var packet=area.packet;if(packet.permission()<0||packet.permission()>=5)continue;
            var permission=AdministrativePermission.values()[packet.permission()];Vec3 center=new Vec3(packet.x(),packet.y(),packet.z());
            if(camera.distanceToSqr(center)>96*96)continue;
            float remain=packet.duration()-(now-area.received)-partial,alpha=Math.min(.78F,remain/18F);
            ring(vertices,pose,packet.id(),center,packet.radius(),permission.color,alpha,true);
        }
        var target=AbilityClient.currentTarget()?AbilityClient.targetInfo:null;
        var selected=AbilityClient.aiming();
        if(target!=null&&selected!=null&&target.entityId()>=0){
            Entity entity=mc.level.getEntity(target.entityId());
            if(entity!=null){Vec3 center=entity.getPosition(partial);int color=target.locked()?ModerationUi.GOLD:target.valid()?ModerationUi.LIME:ModerationUi.RED;
                brackets(vertices,pose,entity,center,event,color);
                if(AbilityClient.radius(selected)>0)ring(vertices,pose,"preview",center,AbilityClient.radius(selected),target.valid()?selected.color:ModerationUi.RED,.76F,true);
            }
        }
        for(var mark:AbilityClient.MARKS.values()){
            var v=mark.visual();Entity entity=mc.level.getEntity(v.entityId());Vec3 position=entity==null?new Vec3(v.x(),v.y(),v.z()):entity.getPosition(partial);
            if(camera.distanceToSqr(position)>64*64)continue;
            int timeout=AbilityClient.remaining(v.timeout(),mark),mute=AbilityClient.remaining(v.mute(),mark),admin=AbilityClient.remaining(v.admin(),mark);
            double top=position.y+Math.max(1,v.height());
            if(admin>0){crown(vertices,pose,new Vec3(position.x,top+.45+Math.sin((now+partial)*.12)*.045,position.z),1);ambient(mc,position,now,v.entityId());}
            if(mute>0)mutedIcon(vertices,pose,new Vec3(position.x,top+.6+(admin>0?.45:0),position.z),event,.95F,.6F);
            if(timeout>0)glyph(vertices,pose,new Vec3(position.x,top+.55+(mute>0?.5:0)+(admin>0?.45:0),position.z),event,AdministrativePermission.TIMEOUT,0x69DFFF,.9F,.45F);
            if(AbilityClient.remaining(v.labelTicks(),mark)>0&&v.label().equals("SIN PERMISOS"))
                glyph(vertices,pose,new Vec3(position.x,top+.5,position.z),event,AdministrativePermission.STRIP,0xFFA54C,.9F,.48F);
        }
        for(Cast cast:CASTS.values()){
            var p=AdministrativePermission.values()[cast.packet.permission()];Entity entity=mc.level.getEntity(cast.packet.target());
            Vec3 position=entity==null?new Vec3(cast.packet.x(),cast.packet.y(),cast.packet.z()):entity.getPosition(partial);
            float progress=Mth.clamp((now-cast.received+partial)/Math.max(1,cast.packet.duration()),0,1);
            if(camera.distanceToSqr(position)>96*96)continue;
            double height=entity==null?1.8:entity.getBbHeight();
            if(p==AdministrativePermission.BAN)hammer(vertices,pose,position,height,progress);
            else if(p==AdministrativePermission.MUTE)mutedIcon(vertices,pose,new Vec3(position.x,position.y+height+1,position.z),event,.45F+.5F*progress,.75F);
            else glyph(vertices,pose,new Vec3(position.x,position.y+height+1,position.z),event,p,p.color,.45F+.4F*progress,.65F);
        }
        for(Cast burst:BURSTS){var p=AdministrativePermission.values()[burst.packet.permission()];Vec3 position=new Vec3(burst.packet.x(),burst.packet.y(),burst.packet.z());
            float age=(now-burst.received+partial)/24F;if(camera.distanceToSqr(position)>96*96)continue;
            ring(vertices,pose,burst,position,(burst.packet.radius()>0?burst.packet.radius():2.3)*Math.min(1,age*2.5),p.color,(1-age)*.75F,false);
        }
        // Font buffers may switch RenderTypes; all geometry is submitted before text.
        for(var mark:AbilityClient.MARKS.values()){
            var v=mark.visual();int timeout=AbilityClient.remaining(v.timeout(),mark),mute=AbilityClient.remaining(v.mute(),mark),admin=AbilityClient.remaining(v.admin(),mark),label=AbilityClient.remaining(v.labelTicks(),mark);
            if(timeout==0&&mute==0&&admin==0&&label==0)continue;
            Entity entity=mc.level.getEntity(v.entityId());Vec3 pos=entity==null?new Vec3(v.x(),v.y(),v.z()):entity.getPosition(partial);
            if(camera.distanceToSqr(pos)>64*64)continue;
            List<String> lines=new ArrayList<>();if(timeout>0)lines.add((v.frozen()?"TIMEOUT ":"SLOW ")+((timeout+19)/20)+" s");
            if(mute>0)lines.add("MUTED");if(admin>0)lines.add("ADMINISTRATOR");
            if(label>0&&!v.label().isEmpty()&&!lines.contains(v.label())&&!(timeout>0&&v.label().equals("TIMEOUT")))lines.add(v.label());
            for(int i=0;i<lines.size();i++)text(pose,buffers,event,new Vec3(pos.x,pos.y+Math.max(1,v.height())+1.1+i*.24,pos.z),lines.get(i),v.color()==0?ModerationUi.LIME:v.color(),.022F);
        }
        if(target!=null&&selected!=null&&target.entityId()>=0){var entity=mc.level.getEntity(target.entityId());if(entity!=null&&entity!=mc.player){
            var pos=entity.getPosition(partial);int color=target.locked()?ModerationUi.GOLD:target.valid()?ModerationUi.LIME:ModerationUi.RED;
            text(pose,buffers,event,new Vec3(pos.x,pos.y+entity.getBbHeight()+.45,pos.z),target.locked()?"OBJETIVO FIJADO":target.valid()?"OBJETIVO VALIDO":"OBJETIVO INVALIDO",color,.021F);
        }}
        buffers.endBatch();pose.popPose();
    }
    private static void ambient(Minecraft mc,Vec3 pos,long now,int id){
        // Once per entity every four game ticks, not once per rendered frame.
        if(now%4!=0||AMBIENT.getOrDefault(id,-1L)==now)return;AMBIENT.put(id,now);
        double angle=now*.24+id;int c=(now/4)%2==0?0xF8D86C:0x86EE74;
        mc.level.addParticle(new DustParticleOptions(new Vector3f((c>>16&255)/255F,(c>>8&255)/255F,(c&255)/255F),.9F),pos.x+Math.cos(angle)*.48,pos.y+.2+(now%32)/24.0,pos.z+Math.sin(angle)*.48,0,.018,0);
        if(AMBIENT.size()>256)AMBIENT.entrySet().removeIf(e->now-e.getValue()>80);
    }
    private static final Map<Integer,Long> AMBIENT=new HashMap<>();
    private static void ring(VertexConsumer out,PoseStack pose,Object key,Vec3 center,double radius,int color,float alpha,boolean fill){
        if(radius<=.05||alpha<=0)return;var mc=Minecraft.getInstance();long now=AbilityClient.now();Heights heights=TERRAIN.get(key);
        if(heights==null||heights.center.distanceToSqr(center)>.09||Math.abs(heights.radius-radius)>.12||now-heights.sampled>=6){
            double[] y=new double[SEGMENTS+1];for(int i=0;i<=SEGMENTS;i++){
                double a=i*Math.PI*2/SEGMENTS,x=center.x+Math.cos(a)*radius,z=center.z+Math.sin(a)*radius;
                var hit=mc.level.clip(new ClipContext(new Vec3(x,center.y+3,z),new Vec3(x,center.y-32,z),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,mc.player));
                y[i]=hit.getType()==HitResult.Type.MISS?center.y+.03:hit.getLocation().y+.035;
            }
            heights=new Heights(center,radius,y,now);TERRAIN.put(key,heights);
        }
        Matrix4f matrix=pose.last().pose();
        for(int i=0;i<SEGMENTS;i++){
            double a=i*Math.PI*2/SEGMENTS,b=(i+1)*Math.PI*2/SEGMENTS;
            Vec3 one=new Vec3(center.x+Math.cos(a)*(radius-.055),heights.y[i],center.z+Math.sin(a)*(radius-.055));
            Vec3 two=new Vec3(center.x+Math.cos(a)*(radius+.055),heights.y[i],center.z+Math.sin(a)*(radius+.055));
            Vec3 three=new Vec3(center.x+Math.cos(b)*(radius+.055),heights.y[i+1],center.z+Math.sin(b)*(radius+.055));
            Vec3 four=new Vec3(center.x+Math.cos(b)*(radius-.055),heights.y[i+1],center.z+Math.sin(b)*(radius-.055));
            if(i%6!=5)quad(out,matrix,one,two,three,four,color,alpha);
            if(fill)quad(out,matrix,new Vec3(center.x,center.y+.025,center.z),one,four,new Vec3(center.x,center.y+.025,center.z),color,alpha*.035F);
        }
    }
    private static void brackets(VertexConsumer out,PoseStack pose,Entity entity,Vec3 position,RenderLevelStageEvent event,int color){
        if(entity==Minecraft.getInstance().player)return;
        float w=Math.max(.65F,entity.getBbWidth()+.22F),h=entity.getBbHeight()+.2F,arm=Math.min(.25F,w*.28F),t=.027F;
        pose.pushPose();pose.translate(position.x,position.y+h/2,position.z);pose.mulPose(event.getCamera().rotation());
        for(int sx:new int[]{-1,1})for(int sy:new int[]{-1,1}){
            float x=sx*w/2,y=sy*h/2;
            rect(out,pose.last().pose(),Math.min(x,x-sx*arm),y-t/2,arm,t,color,.95F);
            rect(out,pose.last().pose(),x-t/2,Math.min(y,y-sy*arm),t,arm,color,.95F);
        }
        pose.popPose();
    }
    private static void glyph(VertexConsumer out,PoseStack pose,Vec3 position,RenderLevelStageEvent event,AdministrativePermission permission,int color,float alpha,float size){
        pose.pushPose();pose.translate(position.x,position.y,position.z);pose.mulPose(event.getCamera().rotation());boolean[][] pixels=ModerationUi.glyph(permission);
        for(int y=0;y<20;y++)for(int x=0;x<20;x++)if(pixels[y][x])rect(out,pose.last().pose(),(x-10)*size/20,(10-y)*size/20,size/20,size/20,color,alpha);
        pose.popPose();
    }
    /** Muted: a pixel-art microphone crossed out in red, outlined in black (16 x 16, 0 = empty). */
    private static final int[][] MUTED_ICON=mutedIconPixels();
    private static int[][] mutedIconPixels(){
        int K=0x101010,L=0xD8D8D8,G=0x9A9A9A,D=0x5C5C5C,R=0xE0261C;int[][] p=new int[16][16];
        for(int y=1;y<=8;y++)for(int x=6;x<=9;x++)if(!((y==1||y==8)&&(x==6||x==9)))p[y][x]=x==6||y==1?L:G; // capsule
        for(int y=6;y<=9;y++){p[y][4]=D;p[y][11]=D;}                                                         // holder
        for(int x=5;x<=10;x++)p[10][x]=D;
        for(int y=11;y<=12;y++){p[y][7]=D;p[y][8]=D;}                                                         // stem
        for(int x=5;x<=10;x++)p[13][x]=D;                                                                    // base
        for(int i=1;i<=14;i++){p[i][15-i]=R;if(i<14)p[i+1][15-i]=R;}                                          // slash
        int[][] out=new int[16][];for(int y=0;y<16;y++)out[y]=p[y].clone();
        for(int y=0;y<16;y++)for(int x=0;x<16;x++)if(p[y][x]==0){
            boolean edge=false;
            for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){int nx=x+d[0],ny=y+d[1];if(nx>=0&&ny>=0&&nx<16&&ny<16&&p[ny][nx]!=0)edge=true;}
            if(edge)out[y][x]=K;
        }
        return out;
    }
    private static void mutedIcon(VertexConsumer out,PoseStack pose,Vec3 position,RenderLevelStageEvent event,float alpha,float size){
        pose.pushPose();pose.translate(position.x,position.y,position.z);pose.mulPose(event.getCamera().rotation());
        float px=size/16;
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){int c=MUTED_ICON[y][x];if(c!=0)rect(out,pose.last().pose(),(x-8)*px,(8-y)*px-px,px,px,c,alpha);}
        pose.popPose();
    }
    private static void crown(VertexConsumer out,PoseStack pose,Vec3 position,float alpha){
        pose.pushPose();pose.translate(position.x,position.y,position.z);pose.mulPose(Axis.YP.rotation((AbilityClient.now()%360)*.017F));
        box(out,pose,-.3,-.08,-.3,.3,.03,-.23,0xF8D86C,alpha);box(out,pose,-.3,-.08,.23,.3,.03,.3,0xF8D86C,alpha);
        box(out,pose,-.3,-.08,-.23,-.23,.03,.23,0xF8D86C,alpha);box(out,pose,.23,-.08,-.23,.3,.03,.23,0xF8D86C,alpha);
        for(double x:new double[]{-.26,0,.26}){box(out,pose,x-.035,.02,-.3,x+.035,.19,-.23,0xFFEAA0,alpha);box(out,pose,x-.035,.02,.23,x+.035,.19,.3,0xFFEAA0,alpha);}
        pose.popPose();
    }
    private static void hammer(VertexConsumer out,PoseStack pose,Vec3 position,double height,float progress){
        double drop=progress<.45?3.6:3.6*(1-Math.pow((progress-.45)/.55,2));
        pose.pushPose();pose.translate(position.x,position.y+height-.25+drop,position.z);pose.mulPose(Axis.ZP.rotationDegrees(-32+progress*32));
        box(out,pose,-.07,-1.05,-.07,.07,.25,.07,0x6BF39A,.6F);
        box(out,pose,-.66,.05,-.3,.66,.51,.3,0xFF586D,.65F);
        box(out,pose,-.78,0,-.36,-.58,.57,.36,0xFF9D9F,.8F);box(out,pose,.58,0,-.36,.78,.57,.36,0xFF9D9F,.8F);
        pose.popPose();
    }
    private static void box(VertexConsumer out,PoseStack p,double x,double y,double z,double X,double Y,double Z,int color,float alpha){
        Matrix4f m=p.last().pose();Vec3 a=new Vec3(x,y,z),b=new Vec3(X,y,z),c=new Vec3(X,Y,z),d=new Vec3(x,Y,z),e=new Vec3(x,y,Z),f=new Vec3(X,y,Z),g=new Vec3(X,Y,Z),h=new Vec3(x,Y,Z);
        quad(out,m,a,b,c,d,color,alpha);quad(out,m,f,e,h,g,color,alpha);quad(out,m,e,a,d,h,color,alpha);quad(out,m,b,f,g,c,color,alpha);quad(out,m,d,c,g,h,color,alpha);quad(out,m,e,f,b,a,color,alpha);
    }
    private static void rect(VertexConsumer out,Matrix4f matrix,float x,float y,float w,float h,int color,float alpha){quad(out,matrix,new Vec3(x,y,0),new Vec3(x+w,y,0),new Vec3(x+w,y+h,0),new Vec3(x,y+h,0),color,alpha);}
    private static void quad(VertexConsumer out,Matrix4f matrix,Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color,float alpha){
        int r=color>>16&255,g=color>>8&255,blue=color&255,A=(int)(Math.max(0,Math.min(1,alpha))*255);
        for(Vec3 v:new Vec3[]{a,b,c,d})out.vertex(matrix,(float)v.x,(float)v.y,(float)v.z).color(r,g,blue,A).endVertex();
    }
    private static void text(PoseStack pose,MultiBufferSource buffers,RenderLevelStageEvent event,Vec3 position,String text,int color,float scale){
        var font=Minecraft.getInstance().font;pose.pushPose();pose.translate(position.x,position.y,position.z);pose.mulPose(event.getCamera().rotation());pose.scale(-scale,-scale,scale);
        font.drawInBatch(text,-font.width(text)/2F,0,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0xC00C1610,15728880);pose.popPose();
    }
}
