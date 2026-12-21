package net.smartgo.smartcraft.client.ability;

import java.util.EnumMap;
import net.minecraft.client.gui.GuiGraphics;
import net.smartgo.smartcraft.ability.AdministrativePermission;

/** Crisp, code-native pixel art shared by the wheel, HUD and world-space symbols. */
public final class ModerationUi {
    public static final int LIME=0xB7F56A,RED=0xFF6979,GOLD=0xF8D86C,TEXT=0xE8EDD8,MUTED=0x9CA89D;
    private static final EnumMap<AdministrativePermission,boolean[][]> GLYPHS=new EnumMap<>(AdministrativePermission.class);
    static {
        for(var permission:AdministrativePermission.values()) {
            boolean[][] p=new boolean[20][20];GLYPHS.put(permission,p);
            switch(permission) {
                case TIMEOUT->{for(int a=0;a<360;a+=6){double angle=Math.toRadians(a);rect(p,9+(int)(Math.cos(angle)*8),9+(int)(Math.sin(angle)*8),2,2);}
                    rect(p,9,4,2,7);rect(p,9,9,6,2);}
                case MUTE->{rect(p,7,1,5,10);rect(p,4,7,2,6);rect(p,13,7,2,6);rect(p,5,12,9,2);rect(p,9,14,2,4);rect(p,6,17,8,2);
                    line(p,1,18,18,1,false);line(p,0,18,17,1,false);line(p,2,18,19,1,false);line(p,2,19,19,2,true);}
                case STRIP->{rect(p,2,4,10,2);rect(p,2,6,2,6);rect(p,10,6,2,6);line(p,3,12,7,17,true);line(p,10,12,7,17,true);
                    line(p,14,1,14,12,true);rect(p,11,12,7,2);rect(p,13,14,3,5);line(p,0,17,17,0,false);line(p,2,18,19,1,false);}
                case ADMIN->{rect(p,2,10,16,6);rect(p,3,17,14,2);line(p,1,3,5,12,true);line(p,18,3,14,12,true);
                    line(p,9,1,5,11,true);line(p,10,1,14,11,true);rect(p,8,1,4,3);rect(p,0,2,3,3);rect(p,17,2,3,3);}
                case BAN->{rect(p,3,2,12,6);rect(p,1,1,4,8);rect(p,13,1,4,8);rect(p,8,8,3,9);rect(p,2,17,16,2);}
            }
        }
    }
    private ModerationUi() {}
    public static boolean[][] glyph(AdministrativePermission p){return GLYPHS.get(p);}
    private static void rect(boolean[][] p,int x,int y,int w,int h){for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)if(i>=0&&i<20&&j>=0&&j<20)p[j][i]=true;}
    private static void line(boolean[][] p,int x,int y,int ex,int ey,boolean value){int n=Math.max(Math.abs(ex-x),Math.abs(ey-y));for(int i=0;i<=n;i++){int px=Math.round(x+(ex-x)*i/(float)Math.max(1,n)),py=Math.round(y+(ey-y)*i/(float)Math.max(1,n));if(px>=0&&px<20&&py>=0&&py<20)p[py][px]=value;}}
    public static void icon(GuiGraphics g,AdministrativePermission p,int x,int y,int size,int color){
        boolean[][] pixels=glyph(p);for(int j=0;j<20;j++)for(int i=0;i<20;i++)if(pixels[j][i])g.fill(x+i*size/20,y+j*size/20,x+(i+1)*size/20,y+(j+1)*size/20,color);
    }
    public static int alpha(int color,float alpha){return ((int)(Math.max(0,Math.min(1,alpha))*255)<<24)|(color&0xFFFFFF);}
    public static void panel(GuiGraphics g,int x,int y,int w,int h,int border,float opacity){
        int bg=alpha(0x111918,opacity*.93F),edge=alpha(border,opacity*.65F);
        g.fill(x+2,y,x+w-2,y+h,bg);g.fill(x,y+2,x+w,y+h-2,bg);
        g.fill(x+2,y,x+w-2,y+1,edge);g.fill(x+2,y+h-1,x+w-2,y+h,edge);
        g.fill(x,y+2,x+1,y+h-2,edge);g.fill(x+w-1,y+2,x+w,y+h-2,edge);
        g.fill(x+1,y+1,x+3,y+3,edge);g.fill(x+w-3,y+1,x+w-1,y+3,edge);
        g.fill(x+1,y+h-3,x+3,y+h-1,edge);g.fill(x+w-3,y+h-3,x+w-1,y+h-1,edge);
    }
    public static void hat(GuiGraphics g,int x,int y,int size,float opacity){
        g.pose().pushPose();g.pose().translate(x,y,0);g.pose().scale(size/24F,size/24F,1);
        g.fill(1,18,23,21,alpha(0x497528,opacity));g.fill(3,17,21,19,alpha(LIME,opacity));
        for(int row=0;row<15;row++){int half=1+row/3;g.fill(12-half,2+row,13+half,3+row,alpha(row<5?0xD4FF8A:row<11?LIME:0x7DB744,opacity));}
        g.fill(7,14,18,17,alpha(0x32462A,opacity));g.fill(12,14,15,17,alpha(GOLD,opacity));g.pose().popPose();
    }
    public static String name(AdministrativePermission p){return switch(p){case BAN->"BAN";case ADMIN->"ADMINISTRADOR";case STRIP->"QUITAR PERMISOS";case MUTE->"MUTE";case TIMEOUT->"TIMEOUT";};}
    public static String description(AdministrativePermission p){return switch(p){
        case BAN->"Ejecuta un mob o hiere a un jugador/boss.";case ADMIN->"Mejora a un aliado o a ti mismo.";
        case STRIP->"Debilita ataque y defensa en un radio de 8.";case MUTE->"Bloquea la ofensiva en un radio de 8.";case TIMEOUT->"Congela enemigos en un radio de 6.";};}
}
