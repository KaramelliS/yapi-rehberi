package tr.yapi;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** A quiet graphite interface, isolated from the vanilla HUD and resource packs. */
final class WorkshopUi {
    static final int BG=0xf9181c24,SIDE=0xff1a1e26,PANEL=0xff20252e,FIELD=0xff141921,
        LINE=0xff3d4653,INK=0xffedf1f5,DIM=0xffb8c2cf,MUTED=0xff929eae,
        GREEN=0xff8fdeb4,SELECT=0xff284439,GOLD=0xffe9c27d,RED=0xfff08d90;
    static final FontDescription.Resource NORMAL=new FontDescription.Resource(Identifier.parse("yapirehberi:ui"));
    static final FontDescription.Resource BOLD=new FontDescription.Resource(Identifier.parse("yapirehberi:ui_bold"));
    static final FontDescription.Resource TITLE=new FontDescription.Resource(Identifier.parse("yapirehberi:ui_title"));
    static final Identifier ICONS=Identifier.parse("yapirehberi:textures/gui/outline.png");
    static final int CUBE=0,HOME=1,LIBRARY=2,MATERIALS=3,PROGRESS=4,SETTINGS=5,SEARCH=6,STAR=7,
        SAVE=8,IMPORT=9,EXPORT=10,EDIT=11,COPY=12,TRASH=13,CLOSE=14,LEFT=15,RIGHT=16,
        PLAY=17,CLOCK=18,POSITION=19,CAPTURE=20,EYE=21,LIST=22,INFO=23;
    static Component component(String s,FontDescription.Resource f){
        return Component.literal(s).withStyle(style->style.withFont(f));
    }
    static int width(Font f,String s,FontDescription.Resource kind){return f.width(component(s,kind));}
    static String fit(Font f,String s,int limit,FontDescription.Resource kind){
        if(limit<=0)return "";
        if(width(f,s,kind)<=limit)return s;
        String tail="…";
        if(width(f,tail,kind)>limit)return "";
        int end=s.length();
        while(end>0){end=s.offsetByCodePoints(end,-1);String t=s.substring(0,end)+tail;if(width(f,t,kind)<=limit)return t;}
        return tail;
    }
    static void text(GuiGraphicsExtractor g,Font f,String s,int x,int y,int color,int max,FontDescription.Resource kind){
        if(max>0)g.text(f,component(fit(f,s,max,kind),kind),x,y,color,false);
    }
    static void rect(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){
        if(w>0&&h>0)g.fill(x,y,x+w,y+h,color);
    }
    static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,int fill,int edge){
        if(w<4||h<4)return;
        rect(g,x+1,y,w-2,h,edge);rect(g,x,y+1,w,h-2,edge);
        rect(g,x+2,y+1,w-4,h-2,fill);rect(g,x+1,y+2,w-2,h-4,fill);
    }
    static void icon(GuiGraphicsExtractor g,int icon,int x,int y,int size){
        if(icon<0)return;
        // Texture coordinates are normalized. Atlas rendered from continuous outlines at 4x resolution.
        smoothBlit(g,ICONS,x,y,x+size,y+size,icon/24f,(icon+1)/24f,0f,1f);
    }
    static void smoothBlit(GuiGraphicsExtractor g,Identifier id,int x,int y,int x2,int y2,float u0,float u1,float v0,float v1){
        var texture=Minecraft.getInstance().getTextureManager().getTexture(id);
        g.blit(texture.textureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
            x,y,x2,y2,u0,u1,v0,v1);
    }
    static EditBox input(Font f,int x,int y,int w,int h,String label,String hint){
        var e=new EditBox(f,x,y,Math.max(24,w),h,Component.literal(label));
        e.setTextShadow(false);e.setTextColor(INK);
        e.setHint(component(hint,NORMAL));
        // Vanilla keeps accurate editing and accessibility; the formatted display uses the mod's own font.
        e.addFormatter((s,offset)->FormattedCharSequence.forward(s,Style.EMPTY.withFont(NORMAL)));
        return e;
    }
    static class Action extends Button {
        final int accent,icon;final boolean nav;
        Action(String text,int x,int y,int w,int h,int accent,int icon,boolean nav,Runnable run){
            super(x,y,Math.max(14,w),h,Component.literal(text),b->run.run(),DEFAULT_NARRATION);
            this.accent=accent;this.icon=icon;this.nav=nav;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean hot=active&&(isHovered()||isFocused()),primary=accent==GREEN;
            int fill=!active?0xff1d2129:nav?(primary?SELECT:hot?0xff272e38:SIDE):
                primary?(hot?0xff365b45:0xff2b4938):accent==RED?(hot?0xff553338:0xff392a30):hot?0xff323a46:PANEL;
            int edge=!active?0xff2a303a:primary?(hot?0xffa2eac5:0xff568c70):accent==RED?0xff75484f:hot?0xff667382:LINE;
            if(nav&&!primary){rect(g,x,y,w,h,fill);}
            else panel(g,x,y,w,h,fill,edge);
            if(nav&&primary)rect(g,x,y+2,2,h-4,GREEN);
            Font f=Minecraft.getInstance().font;
            String value=getMessage().getString();
            var kind=primary?BOLD:NORMAL;
            boolean iconOnly=icon>=0&&w<24;
            boolean drawIcon=icon>=0&&(nav||w>=width(f,value,kind)+23||iconOnly);
            int iconSize=Math.min(12,h-4),available=w-(drawIcon?iconSize+5:0)-8;
            String label=iconOnly?"":fit(f,value,available,kind);
            int tw=width(f,label,kind);
            int start=iconOnly?x+(w-iconSize)/2:nav?x+7:x+Math.max(3,(w-tw-(drawIcon?iconSize+4:0))/2);
            if(drawIcon)icon(g,icon,start,y+(h-iconSize)/2,iconSize);
            text(g,f,label,start+(drawIcon?iconSize+4:0),y+(h-9)/2,
                !active?MUTED:primary?GREEN:accent==RED?RED:accent==GOLD?GOLD:INK,available,kind);
        }
    }
}
