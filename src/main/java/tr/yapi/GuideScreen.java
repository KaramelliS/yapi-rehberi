package tr.yapi;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import java.util.*;
import java.util.function.IntConsumer;

final class GuideScreen extends Screen {
    private static final int MINT=WorkshopUi.GREEN,WHITE=WorkshopUi.INK,DIM=WorkshopUi.DIM,GOLD=WorkshopUi.GOLD;
    private final Plan.Book book;
    private final Tracker tracker;
    private final Builder builder;
    private final IntConsumer remember;
    private final Runnable back;
    private final Supplies supply=new Supplies();
    private final Map<Item,Integer> bag=new HashMap<>();
    private final int total;
    private int stage,page,left,top,w,h,rows,shortage;
    private boolean missingOnly;
    private List<Item> items;
    private Map<Item,Integer> counts;
    private Theme.Action take;

    GuideScreen(Plan.Book book,int stage,IntConsumer remember,Tracker tracker,Builder builder) {
        this(book,stage,remember,tracker,builder,null);
    }
    GuideScreen(Plan.Book book,int stage,IntConsumer remember,Tracker tracker,Builder builder,Runnable back) {
        super(Component.literal(book.title()));
        this.back=back;
        this.book=book;
        this.builder=builder;
        this.tracker=tracker;
        this.stage=stage;
        this.remember=remember;
        total=book.counts().values().stream().mapToInt(i->i).sum();
    }

    private void go(int next) {
        stage=next;
        remember.accept(next);
        page=0;
        rebuildWidgets();
    }

    private Theme.Action button(String label,int x,int y,int size,int accent,Runnable action) {
        return addRenderableWidget(new Theme.Action(label,left+x,top+y,size,accent,action));
    }

    private int remaining(Item i) {
        return book.counts().get(i)-(tracker==null?0:tracker.placed.getOrDefault(i,0));
    }

    private int missing(Item i){return Math.max(0,remaining(i)-bag.getOrDefault(i,0));}

    private void refresh() {
        bag.clear();
        if(minecraft.player!=null) {
            var inv=minecraft.player.getInventory();
            for(int n=0;n<inv.getContainerSize();n++) {
                var stack=inv.getItem(n);
                if(!stack.isEmpty()) bag.merge(stack.getItem(),stack.getCount(),Integer::sum);
            }
        }
        shortage=0;
        for(var item:book.counts().keySet()) shortage+=missing(item);
        if(take!=null) take.active=!supply.busy() && shortage>0 && Supplies.allowed(minecraft);
    }

    private void collect() {
        var wanted=new LinkedHashMap<Item,Integer>();
        book.counts().keySet().forEach(i->wanted.put(i,remaining(i)));
        supply.start(minecraft,wanted);
        refresh();
        rebuildWidgets();
    }

    @Override public boolean isPauseScreen(){return !supply.busy();}

    @Override public void tick() {
        super.tick();
        boolean wasBusy=supply.busy();
        supply.tick(minecraft);
        int previous=shortage;
        refresh();
        if((wasBusy && !supply.busy()) || (stage<0 && missingOnly && previous!=shortage)) rebuildWidgets();
    }

    @Override protected void init() {
        w=Math.min(454,width-8);
        h=Math.min(337,height-8);
        left=(width-w)/2;
        top=(height-h)/2;
        take=null;
        if(back!=null)button("Atölye",w-63,4,56,0,()->{if(!supply.busy())back.run();});
        refresh();
        counts=stage<0?book.counts():book.layers().get(stage).counts();
        items=counts.keySet().stream().filter(i->stage>=0 || !missingOnly || missing(i)>0).toList();
        rows=Math.max(1,(h-(stage<0?139:158))/22);
        page=Math.min(page,(items.size()-1)/rows);
        if(page>0) button("<",w-52,h-49,20,0,()->{page--;rebuildWidgets();});
        if((page+1)*rows<items.size()) button(">",w-30,h-49,20,0,()->{page++;rebuildWidgets();});
        if(stage<0) {
            button("Hızlı kur [K]",w-108,42,92,GOLD,()->{
                if(!supply.busy()) minecraft.gui.setScreen(new BuildScreen(tracker,builder));
            });
            button(missingOnly?"Tümü":"Eksikler",10,h-26,69,0,()->{
                missingOnly=!missingOnly;page=0;rebuildWidgets();
            });
            take=button("Eksikleri al",85,h-26,w-199,MINT,this::collect);
            refresh();
        } else {
            button("Malzemeler",10,h-26,82,0,()->go(-1));
            if(stage>0) button("Geri",w-171,h-26,58,0,()->go(stage-1));
        }
        boolean last=stage==book.layers().size()-1;
        button(stage<0?(tracker==null?"Adımları gör":"Adıma git"):last?"Bitir":"Sonraki >",w-108,h-26,98,stage<0?0:MINT,()->{
            if(last){remember.accept(-1);onClose();}
            else go(stage<0 && tracker!=null && !tracker.complete()?tracker.focus:stage+1);
        });
    }

    private void label(GuiGraphicsExtractor g,String s,int x,int y,int color,int limit) {
        WorkshopUi.text(g,font,s,left+x,top+y,color,limit,WorkshopUi.NORMAL);
    }
    private void box(GuiGraphicsExtractor g,int x,int y,int width,int height,int color) {
        g.fill(left+x,top+y,left+x+width,top+y+height,color);
    }
    private void hint(GuiGraphicsExtractor g,String s) {
        g.setTooltipForNextFrame(Component.literal(s),g.mouseX(),g.mouseY());
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        WorkshopUi.rect(g,0,0,width,height,0x50000000);
        WorkshopUi.panel(g,left-1,top-1,w+2,h+2,WorkshopUi.BG,0xff59616e);
        box(g,0,0,w,28,WorkshopUi.SIDE);
        Theme.icon(g,Theme.CUBE,left+9,top+6);
        label(g,book.title(),31,10,WHITE,w-(back==null?141:201));
        int n=book.layers().size();
        label(g,stage<0?n+" ADIM":"ADIM  "+(stage+1)+" / "+n,w-(back==null?97:157),10,MINT,92);
        int progress=tracker==null?w*(stage+1)/n:w*tracker.done/total;
        box(g,0,27,w,2,WorkshopUi.LINE);
        if(progress>0) box(g,0,27,progress,2,MINT);
        if(stage<0) overview(g); else layer(g);
        if(items.size()>rows) label(g,(page+1)+" / "+((items.size()+rows-1)/rows),w-105,h-44,DIM,52);
        super.extractRenderState(g);
    }

    private void overview(GuiGraphicsExtractor g) {
        box(g,10,35,w-20,33,WorkshopUi.PANEL);
        boolean done=tracker!=null && tracker.complete();
        Theme.icon(g,done?Theme.CHECK:Theme.PIN,left+16,top+43);
        String headline=tracker==null?"1. Başlangıç köşesini seç":done?"Yapı tamamlandı":(tracker.focus+1)+". "+book.layers().get(tracker.focus).step().title();
        label(g,headline,39,41,GOLD,w-152);
        String note=tracker==null?"Zemine bak ve V ile işaretle.":done?"Tüm bloklar doğru yerde.":"R Döndür  •  V Taşı";
        label(g,note,39,54,WHITE,w-152);
        Theme.icon(g,Theme.BAG,left+10,top+71);
        label(g,(tracker==null?0:tracker.done)+"/"+total+" blok   "+book.width()+"×"+book.depth(),31,76,DIM,w-166);
        label(g,"Çanta / Kalan",w-142,76,DIM,86);
        label(g,"Eksik",w-46,76,GOLD,41);
        if(items.isEmpty()) label(g,"Tüm malzemeler hazır!",12,100,MINT,w-24);
        rows(g,10,89);
        String status=!supply.message.isEmpty()?supply.message:shortage==0?"Malzemeler hazır.":!Supplies.allowed(minecraft)?"Yaratıcı mod veya /give yetkisi gerekli.":shortage+" blok eksik";
        int span=items.size()>rows?w-122:w-20;
        label(g,status,11,h-43,shortage==0?MINT:GOLD,span);
        if(font.width(status)>span && g.mouseY()>=top+h-50 && g.mouseY()<top+h-30) hint(g,status);
    }

    private void layer(GuiGraphicsExtractor g) {
        var layer=book.layers().get(stage);
        Theme.icon(g,Theme.STEPS,left+10,top+31);
        label(g,layer.step().title(),31,35,GOLD,w-100);
        label(g,"Y +"+layer.step().y(),w-56,35,MINT,54);
        int iy=48;
        for(var line:font.split(Component.literal(layer.step().instruction()),w-20)) {
            if(iy>=88) break;
            g.text(font,line,left+10,top+iy,WHITE,false);
            iy+=10;
        }
        if(g.mouseY()>=top+48 && g.mouseY()<top+88 && iy>=88) hint(g,layer.step().instruction());
        label(g,(tracker==null?"Kuzey":tracker.direction())+" ↑   "+book.width()+" × "+book.depth(),10,90,DIM,w/2-14);
        int placed=tracker==null?0:tracker.layerTotals[stage];
        label(g,"Bu adım   "+placed+" / "+layer.cells().size(),w/2,90,DIM,w/2-8);
        rows(g,w/2,102);
        grid(g,layer);
        String note="Altın kare = hedef";
        if(tracker!=null && tracker.selection.active()!=null && tracker.selection.active().layer()==stage) {
            var form=tracker.selection.active().form();
            if(!form.label().isEmpty()) note=form.label();
        }
        label(g,note,10,h-44,GOLD,w/2-15);
    }

    private void rows(GuiGraphicsExtractor g,int start,int y) {
        for(int i=page*rows;i<Math.min(items.size(),(page+1)*rows);i++,y+=22) {
            Item item=items.get(i);
            var stack=minecraft.player==null?null:item.getDefaultInstance();
            String display=stack==null?net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath().replace('_',' '):stack.getHoverName().getString();
            int need=stage<0?remaining(item):counts.get(item);
            int held=bag.getOrDefault(item,0);
            int deficit=missing(item);
            String amount=stage<0?held+" / "+need:"×"+need;
            int end=w-(stage<0?62:15)-font.width(amount);
            boolean hot=g.mouseX()>=left+start && g.mouseX()<left+w-10 && g.mouseY()>=top+y && g.mouseY()<top+y+20;
            box(g,start,y,w-start-10,20,hot?0xff303a46:WorkshopUi.PANEL);
            box(g,start,y,2,20,stage<0?(deficit==0?MINT:GOLD):Blueprint.swatch(i));
            if(stage<0) {
                int all=book.counts().get(item);
                int fill=(w-start-12)*(all-deficit)/all;
                if(fill>0) box(g,start+2,y+19,fill,1,WorkshopUi.GREEN);
                if(deficit==0) Theme.icon(g,Theme.CHECK,left+w-39,top+y+2);
                else label(g,"-"+deficit,w-49,y+6,GOLD,40);
            }
            if(stack!=null)g.item(stack,left+start+5,top+y+2);
            label(g,display,start+25,y+6,WHITE,end-start-28);
            label(g,amount,end,y+6,stage<0 && deficit>0?WHITE:MINT,w);
            if(hot) hint(g,display+" | Toplam "+book.counts().get(item)+" | Eksik "+deficit);
        }
    }

    private void grid(GuiGraphicsExtractor g,Plan.Layer layer) {
        int size=Math.max(1,Math.min(26,Math.min((w/2-18)/book.width(),(h-157)/book.depth())));
        int x0=left+10+(w/2-18-size*book.width())/2;
        int z0=top+103+(h-157-size*book.depth())/2;
        g.fill(x0,z0,x0+book.width()*size,z0+book.depth()*size,WorkshopUi.FIELD);
        if(size>=4) {
            for(int x=0;x<book.width();x++) g.fill(x0+x*size,z0,x0+x*size+1,z0+book.depth()*size,WorkshopUi.LINE);
            for(int z=0;z<book.depth();z++) g.fill(x0,z0+z*size,x0+book.width()*size,z0+z*size+1,WorkshopUi.LINE);
        }
        boolean marked=false;
        for(var cell:layer.cells()) {
            int x=x0+cell.x()*size,z=z0+cell.z()*size;
            int edge=size>=4?1:0;
            var pos=tracker==null?null:tracker.position(cell,layer.step().y());
            var state=tracker==null?Tracker.State.EMPTY:tracker.states.getOrDefault(pos,Tracker.State.UNKNOWN);
            boolean target=tracker!=null
                ? tracker.selection.active()!=null&&pos.equals(tracker.selection.active().pos())
                : !marked && state!=Tracker.State.CORRECT && state!=Tracker.State.UNKNOWN;
            marked|=target;
            int color=switch(state) {
                case CORRECT -> 0xff28604d;
                case WRONG -> 0xffe3424c;
                case TURN -> 0xffff902f;
                case UNKNOWN -> 0xff667481;
                default -> Blueprint.swatch(items.indexOf(cell.item()));
            };
            g.fill(x+edge,z+edge,x+size,z+size,target?GOLD:color);
            if(target && size>=9) g.fill(x+3,z+3,x+size-2,z+size-2,color);
            if(cell.form().facing()!=null && size>=4) {
                // The plan is north-up in local coordinates, regardless of world rotation.
                int dx=cell.form().facing().getStepX(),dz=cell.form().facing().getStepZ();
                int mx=x+size/2,mz=z+size/2;
                int rad=Math.max(1,(size-2)/3);
                for(int k=-rad;k<=rad;k++) {
                    int u=mx+dx*(rad-Math.abs(k))-dz*k,v=mz+dz*(rad-Math.abs(k))+dx*k;
                    g.fill(u,v,u+1,v+1,0xff111c2d);
                }
            } else if(size>=17 && minecraft.player!=null) g.item(cell.item().getDefaultInstance(),x+(size-16)/2,z+(size-16)/2);
            if(g.mouseX()>=x && g.mouseX()<x+size && g.mouseY()>=z && g.mouseY()<z+size)
                hint(g,(minecraft.player==null?net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(cell.item()).getPath():cell.item().getDefaultInstance().getHoverName().getString())
                    +(pos==null?"  X +"+cell.x()+"  Z +"+cell.z():"  "+pos.toShortString())+"  "
                    +cell.form().rotate(tracker==null?0:tracker.rotation).label());
        }
    }
}
