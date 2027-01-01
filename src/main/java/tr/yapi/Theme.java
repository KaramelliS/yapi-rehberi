package tr.yapi;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared look for the materials, steps and quick-build tools. */
final class Theme {
    static final int CUBE=0,PIN=1,BAG=2,CHECK=3,STEPS=4;
    static void icon(GuiGraphicsExtractor g,int id,int x,int y){
        int mapped=switch(id){case PIN->WorkshopUi.POSITION;case BAG->WorkshopUi.MATERIALS;case CHECK->WorkshopUi.PROGRESS;case STEPS->WorkshopUi.LIBRARY;default->WorkshopUi.CUBE;};
        WorkshopUi.icon(g,mapped,x,y,16);
    }
    static class Action extends WorkshopUi.Action {
        Action(String text,int x,int y,int width,int accent,Runnable action){
            super(text,x,y,width,19,accent==0?0:(accent&0x00ff0000)>0x00cc0000?WorkshopUi.GOLD:WorkshopUi.GREEN,-1,false,action);
        }
    }
}
