package net.smartgo.smartcraft.client.ability;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.network.AbilityNetwork;

final class ModerationHud {
    private static final class Entry{final AbilityNetwork.Notice notice;final long received;boolean sounded;
        Entry(AbilityNetwork.Notice notice,long received){this.notice=notice;this.received=received;sounded=received<=AbilityClient.now();}}
    private static final Deque<Entry> LOG=new ArrayDeque<>();
    private static final long WARN_DELAY=12;
    private ModerationHud(){}
    static void clear(){LOG.clear();}
    static void notice(AbilityNetwork.Notice notice){
        // The "warned" line follows the "no roles" one a moment later, like a second log entry.
        long delay=notice.result()==AbilityPresentation.NOTICE_WARNED?WARN_DELAY:0;
        while(LOG.size()>=3)LOG.removeFirst();LOG.addLast(new Entry(notice,AbilityClient.now()+delay));
        if(delay==0)AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK,.18F,notice.result()==0?1.25F:.65F);
    }
    static void render(GuiGraphics g,float partial,int width,int height){
        var mc=Minecraft.getInstance();if(mc.player==null||mc.options.hideGui)return;
        renderLog(g,width);
        if(mc.screen instanceof RolesRadialScreen)return;
        int pieces=0;for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
            if(CharacterAbilities.wears(mc.player,slot,CharacterAbilities.CHEEMS))pieces++;
        if(pieces>0||AbilityClient.cooldown>0||AbilityClient.casting>0)renderSet(g,width,height,pieces);
        if(AbilityClient.aiming()!=null)renderTarget(g,width,height);
    }
    private static void renderSet(GuiGraphics g,int width,int height,int pieces){
        // Compact card in the bottom-right corner; shrinks on narrow (high GUI scale) screens so it never dominates.
        var font=Minecraft.getInstance().font;int w=158,h=32;
        float scale=net.minecraft.util.Mth.clamp(width/640F,.6F,.85F);
        g.pose().pushPose();g.pose().translate(width-6-w*scale,height-6-h*scale,0);g.pose().scale(scale,scale,1);
        renderSetCard(g,font,w,h,pieces);
        g.pose().popPose();
    }
    private static void renderSetCard(GuiGraphics g,net.minecraft.client.gui.Font font,int w,int h,int pieces){
        int x=0,y=0;
        int color=AbilityClient.ready()?ModerationUi.LIME:AbilityClient.casting>0?ModerationUi.GOLD:0x58695D;
        ModerationUi.panel(g,x,y,w,h,color,1);ModerationUi.hat(g,x+4,y+4,22,1);
        g.drawString(font,"ABUSO DE ROLES",x+30,y+4,ModerationUi.LIME,false);
        for(int i=0;i<4;i++)g.fill(x+w-24+i*5,y+6,x+w-21+i*5,y+9,i<pieces?0xFFB7F56A:0xFF3F4A42);
        String text;float progress;
        if(AbilityClient.casting>0){text=ModerationUi.name(AbilityClient.aiming())+" · "+String.format(Locale.ROOT,"%.1f s",AbilityClient.casting/20F);
            progress=net.minecraft.util.Mth.clamp(1-AbilityClient.casting/(float)AbilityClient.aiming().castTicks,0,1);}
        else if(AbilityClient.cooldown>0){text="Recarga · "+((AbilityClient.cooldown+19)/20)+" s";progress=1-AbilityClient.cooldown/(float)AbilityClient.cooldownTotal;}
        else if(pieces<4){text="Conjunto incompleto";progress=pieces/4F;}
        else if(AbilityClient.muted>0){text="MUTED · "+((AbilityClient.muted+19)/20)+" s";progress=0;}
        else if(AbilityClient.timeout>0){text="TIMEOUT · "+((AbilityClient.timeout+19)/20)+" s";progress=0;}
        else {text="Disponible ["+AbilityClient.KEY.getTranslatedKeyMessage().getString()+"]";progress=1;}
        g.drawString(font,font.plainSubstrByWidth(text,w-36),x+30,y+15,ModerationUi.TEXT,false);
        g.fill(x+30,y+26,x+w-6,y+28,0xFF344138);
        g.fill(x+30,y+26,x+30+(int)((w-36)*Math.max(0,Math.min(1,progress))),y+28,0xFF000000|color);
    }
    private static void renderTarget(GuiGraphics g,int width,int height){
        var font=Minecraft.getInstance().font;var p=AbilityClient.aiming();
        var info=AbilityClient.currentTarget()?AbilityClient.targetInfo:null;
        int color=info==null?ModerationUi.MUTED:info.locked()?ModerationUi.GOLD:info.valid()?ModerationUi.LIME:ModerationUi.RED;
        int cx=width/2,cy=height/2;
        for(int sign:new int[]{-1,1}){g.fill(cx+sign*9-(sign<0?0:4),cy-9,cx+sign*9+(sign<0?4:0),cy-7,color|0xFF000000);g.fill(cx+sign*9-(sign<0?0:4),cy+7,cx+sign*9+(sign<0?4:0),cy+9,color|0xFF000000);}
        g.fill(cx-4,cy,cx+5,cy+1,0xFFE9F9E7);g.fill(cx,cy-4,cx+1,cy+5,0xFFE9F9E7);
        int x=8,y=Math.max(12,Math.min(height/2-40,height-180)),w=Math.min(174,width/2-18);
        ModerationUi.panel(g,x,y,w,81,color,.96F);
        String state=info==null?"BUSCANDO OBJETIVO":info.locked()?"OBJETIVO FIJADO":info.valid()?"OBJETIVO VALIDO":"OBJETIVO INVALIDO";
        g.drawString(font,state,x+7,y+6,color,false);
        g.drawString(font,font.plainSubstrByWidth(info==null||info.entityId()<0?"Apunta a una entidad":info.name(),w-14),x+7,y+18,ModerationUi.TEXT,false);
        if(info!=null&&info.entityId()>=0){
            String kind=switch(info.kind()){case 0->"Jugador";case 2->"Boss";default->"Mob normal";};
            g.drawString(font,kind+" · "+String.format(Locale.ROOT,"%.1f",info.distance())+" bloques",x+7,y+29,ModerationUi.MUTED,false);
            g.fill(x+7,y+42,x+w-65,y+45,0xFF3C403B);float health=info.maxHealth()<=0?0:Math.min(1,info.health()/info.maxHealth());
            g.fill(x+7,y+42,x+7+(int)((w-72)*health),y+45,0xFF000000|color);
            g.drawString(font,String.format(Locale.ROOT,"%.0f/%.0f HP",info.health(),info.maxHealth()),x+w-61,y+39,ModerationUi.TEXT,false);
        }
        String duration=info==null?"":info.duration()>0?((info.duration()+19)/20)+" s":p==AdministrativePermission.BAN?"Ejecucion / dano":"";
        g.drawString(font,ModerationUi.name(p)+(duration.isEmpty()?"":" · "+duration),x+7,y+51,p.color,false);
        String detail;
        if(info!=null&&!info.valid())detail=switch(info.reason()){case "range"->"Fuera de alcance / sin vision";case "ally"->"No puedes afectar aliados";case "enemy"->"Selecciona un aliado";case "pvp"->"PvP desactivado";case "protected"->"Protegido o incompatible";default->"Apunta a una entidad";};
        else if(info!=null&&info.kind()==2&&p==AdministrativePermission.TIMEOUT)detail="Ralentizacion, no congelacion";
        else if(AbilityClient.radius(p)>0)detail="Radio "+(int)AbilityClient.radius(p)+(AbilityClient.empowered()?" (ADMIN)":"")+" · "+(info==null?"?":info.count())+" enemigos";
        else detail=p==AdministrativePermission.ADMIN?"Agachado + clic: sobre ti":"Alcance maximo: 25 bloques";
        g.drawString(font,font.plainSubstrByWidth(detail,w-14),x+7,y+64,ModerationUi.MUTED,false);
        g.drawCenteredString(font,AbilityClient.casting>0?"[Clic derecho] Cancelar lanzamiento":"[Clic izquierdo] Ejecutar  ·  [Clic derecho] Cancelar",width/2,height-103,ModerationUi.MUTED);
    }
    private static void renderLog(GuiGraphics g,int width){
        long now=AbilityClient.now();LOG.removeIf(entry->now-entry.received>100);if(LOG.isEmpty())return;
        var font=Minecraft.getInstance().font;int w=Math.min(218,width-20),x=width-w-8,y=38;
        g.drawString(font,"OFFLINE / MODERATION LOG",x+5,y-12,ModerationUi.MUTED,false);
        for(Entry entry:LOG){var n=entry.notice;if(entry.received>now)continue;
            if(!entry.sounded){entry.sounded=true;AbilityClient.sound(SoundEvents.NOTE_BLOCK_BELL.value(),.35F,.8F);}
            float alpha=Math.min(1,(100-(now-entry.received))/20F);
            AdministrativePermission permission=n.permission()>=0&&n.permission()<5?AdministrativePermission.values()[n.permission()]:null;
            int color=n.result()==AbilityPresentation.NOTICE_NO_ROLES?ModerationUi.RED:n.result()==AbilityPresentation.NOTICE_WARNED?ModerationUi.GOLD
                    :permission==null?ModerationUi.RED:permission.color;
            ModerationUi.panel(g,x,y,w,38,color,alpha);
            if(permission!=null)ModerationUi.icon(g,permission,x+6,y+8,20,ModerationUi.alpha(color,alpha));
            String title=n.result()==AbilityPresentation.NOTICE_NO_ROLES?"ERROR · "+ModerationUi.name(permission)
                    :n.result()==AbilityPresentation.NOTICE_WARNED?"WARN":permission==null?"MODERACION":ModerationUi.name(permission),body;
            if(n.result()==AbilityPresentation.NOTICE_NO_ROLES)body="No tienes los roles necesarios para banear a "+n.name()+".";
            else if(n.result()==AbilityPresentation.NOTICE_WARNED)body=n.name()+" ha sido warneado.";
            else if(n.result()==1)body="Objetivo o habilidad no disponibles.";
            else if(n.result()==2)body="Lanzamiento cancelado. Sin recarga.";
            else body=switch(permission){case BAN->n.name()+(n.resisted()?" resistio el BAN.":" ha sido baneado.");
                case ADMIN->n.name()+" recibio permisos de administrador.";case MUTE->n.count()+" entidades silenciadas.";
                case STRIP->n.count()+" entidades sin permisos.";case TIMEOUT->n.count()+" entidades en aislamiento temporal.";};
            int tx=x+(permission==null?7:32);g.drawString(font,title,tx,y+6,ModerationUi.alpha(color,alpha),false);
            var lines=font.split(net.minecraft.network.chat.Component.literal(body),w-(tx-x)-7);
            for(int i=0;i<Math.min(2,lines.size());i++)g.drawString(font,lines.get(i),tx,y+17+i*9,ModerationUi.alpha(ModerationUi.TEXT,alpha),false);
            y+=42;
        }
    }
}
