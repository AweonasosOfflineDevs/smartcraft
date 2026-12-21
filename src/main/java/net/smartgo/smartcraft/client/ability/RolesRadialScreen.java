package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.smartgo.smartcraft.ability.AdministrativePermission;
import org.lwjgl.glfw.GLFW;

/** Hold the configured key, hover a sector, release to aim. The center is a safe cancel zone. */
public final class RolesRadialScreen extends Screen {
    private final long opened=Util.getMillis();
    private double mouseX,mouseY;
    private int hovered=-1,lastSound=-1;
    private boolean chosen;
    public RolesRadialScreen(){super(Component.literal("Abuso de roles"));}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){mouseX=width/2.0;mouseY=height/2.0;GLFW.glfwSetCursorPos(minecraft.getWindow().getWindow(),minecraft.getWindow().getScreenWidth()/2.0,minecraft.getWindow().getScreenHeight()/2.0);}
    private float radius(){return Math.min(115,Math.min(width*.32F,height*.34F));}
    private int sector(double x,double y){double dx=x-width/2.0,dy=y-height/2.0,r=Math.sqrt(dx*dx+dy*dy);if(r<radius()*.35||r>radius()*1.12)return -1;return (int)(((Math.toDegrees(Math.atan2(dy,dx))+486)%360)/72);}
    private void release(){if(chosen)return;chosen=true;if(hovered>=0&&AbilityClient.ready())AbilityClient.select(AdministrativePermission.values()[hovered]);else AbilityClient.cancel();minecraft.setScreen(null);}
    @Override public void tick(){if(!minecraft.isWindowActive()||!AbilityClient.ready()){onClose();return;}if(!AbilityClient.keyHeld())release();}
    @Override public void mouseMoved(double x,double y){mouseX=x;mouseY=y;hovered=sector(x,y);super.mouseMoved(x,y);}
    @Override public boolean keyReleased(int key,int scan,int modifiers){if(AbilityClient.KEY.matches(key,scan)){release();return true;}return super.keyReleased(key,scan,modifiers);}
    @Override public boolean mouseReleased(double x,double y,int button){if(AbilityClient.KEY.matchesMouse(button)){hovered=sector(x,y);release();return true;}return super.mouseReleased(x,y,button);}
    @Override public boolean mouseClicked(double x,double y,int button){if(button==1&&!AbilityClient.KEY.matchesMouse(button)){onClose();return true;}return true;}
    @Override public void onClose(){chosen=true;AbilityClient.cancel();AbilityClient.ignoreHeldKey();minecraft.setScreen(null);}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        mouseX=mx;mouseY=my;hovered=sector(mx,my);
        if(hovered!=lastSound){if(hovered>=0)AbilityClient.sound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,.13F,1.65F);lastSound=hovered;}
        float t=Math.min(1,(Util.getMillis()-opened)/150F),ease=1-(float)Math.pow(1-t,3),scale=.82F+.18F*ease;
        int cx=width/2,cy=height/2;float radius=radius();
        g.fill(0,0,width,height,ModerationUi.alpha(0x07100D,.48F*ease));
        g.pose().pushPose();g.pose().translate(cx,cy,0);g.pose().scale(scale,scale,1);g.pose().translate(-cx,-cy,0);
        for(int i=0;i<5;i++){
            var p=AdministrativePermission.values()[i];int color=i==hovered?p.color:0x35483F;
            wedge(g,cx,cy,radius*.36F,radius,i,ModerationUi.alpha(i==hovered?0x2C4033:0x15211D,ease*.96F));
            wedge(g,cx,cy,radius-2,radius,i,ModerationUi.alpha(color,ease*(i==hovered?1:.65F)));
            double a=Math.toRadians(-90+i*72);int size=Math.max(18,(int)(radius*.26));
            int x=cx+(int)(Math.cos(a)*radius*.69)-size/2,y=cy+(int)(Math.sin(a)*radius*.69)-size/2;
            ModerationUi.icon(g,p,x+1,y+2,size,ModerationUi.alpha(0x000000,ease*.55F));
            ModerationUi.icon(g,p,x,y,size,ModerationUi.alpha(i==hovered?p.color:0xB9C9B6,ease));
        }
        int center=(int)(radius*.56);ModerationUi.panel(g,cx-center/2,cy-center/2,center,center,ModerationUi.LIME,ease);
        ModerationUi.hat(g,cx-center/2+5,cy-center/2+4,center-9,ease);
        g.pose().popPose();
        g.drawCenteredString(font,"OFFLINE / MODERATION",cx,(int)(cy-radius-34),ModerationUi.alpha(ModerationUi.MUTED,ease));
        g.drawCenteredString(font,title,cx,(int)(cy-radius-21),ModerationUi.alpha(ModerationUi.LIME,ease));
        int cardW=Math.min(width-20,290),y=(int)(cy+radius+8);y=Math.min(y,height-47);
        int color=hovered>=0?AdministrativePermission.values()[hovered].color:ModerationUi.LIME;
        ModerationUi.panel(g,cx-cardW/2,y,cardW,40,color,ease);
        g.drawCenteredString(font,hovered>=0?ModerationUi.name(AdministrativePermission.values()[hovered]):"ABUSO DE ROLES",cx,y+5,ModerationUi.alpha(color,ease));
        String detail=hovered>=0?ModerationUi.description(AdministrativePermission.values()[hovered]):"Centro o ESC: cancelar sin gastar recarga";
        g.drawCenteredString(font,detail,cx,y+17,ModerationUi.alpha(ModerationUi.TEXT,ease));
        g.drawCenteredString(font,"Suelta ["+AbilityClient.KEY.getTranslatedKeyMessage().getString()+"] para apuntar",cx,y+29,ModerationUi.alpha(ModerationUi.MUTED,ease));
    }
    private static void wedge(GuiGraphics g,int x,int y,float inner,float outer,int index,int color){
        g.flush();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.disableCull();RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var m=g.pose().last().pose();var b=Tesselator.getInstance().getBuilder();b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        int alpha=color>>>24,r=color>>16&255,green=color>>8&255,blue=color&255;
        for(int j=0;j<24;j++){double a=Math.toRadians(-90+index*72-34+j*68.0/24),z=Math.toRadians(-90+index*72-34+(j+1)*68.0/24);
            for(double[] point:new double[][]{{Math.cos(a)*inner,Math.sin(a)*inner},{Math.cos(a)*outer,Math.sin(a)*outer},{Math.cos(z)*outer,Math.sin(z)*outer},{Math.cos(z)*inner,Math.sin(z)*inner}})
                b.vertex(m,x+Math.round(point[0]),y+Math.round(point[1]),0).color(r,green,blue,alpha).endVertex();
        }
        BufferUploader.drawWithShader(b.end());RenderSystem.enableCull();RenderSystem.disableBlend();
    }
    public static void icon(GuiGraphics g,AdministrativePermission p,int x,int y,int color){ModerationUi.icon(g,p,x,y,20,color);}
}
