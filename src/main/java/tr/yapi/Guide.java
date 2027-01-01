package tr.yapi;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;


public class Guide implements ClientModInitializer {
    private volatile Blueprint.Frame frame;
    private Blueprint.Frame cached;
    private Blueprint blueprint=new Blueprint();
    private final Builder builder=new Builder();
    private final AutoHand hand=new AutoHand();
    private KeyMapping handKey;
    private String last;
    private int stage=-1,ticks,prompt,renderBudget=40;
    private Plan.Book book;
    private ClientLevel world;
    private Tracker tracker;
    private Tracker.Target next;
    private Vec3 lastEye,lastLook;
    private net.minecraft.core.BlockPos captureCorner;
    private final WorkshopSettings settings=WorkshopSettings.load();

    Plan.Book book(){return book;}
    Tracker tracker(){return tracker;}
    String activeJson(){return last;}
    WorkshopSettings settings(){return settings;}
    void openWorkshop(){Minecraft.getInstance().gui.setScreen(new WorkshopScreen(this,WorkshopScreen.Tab.HOME));}
    void openMaterials(){
        Minecraft.getInstance().gui.setScreen(new GuideScreen(book,-1,value->stage=value,tracker,builder,this::openWorkshop));
    }
    void openBuild(){Minecraft.getInstance().gui.setScreen(new BuildScreen(tracker,builder));}
    void activate(String json)throws Exception{
        TemplateStore.publish(json);
        load();
        prompt=180;
    }

    private void load() throws Exception {
        Path dir=TemplateStore.activeDir();
        Path file=dir.resolve("active.json");
        String json;
        if (Files.exists(file)) {
            if (Files.size(file)>6000000) throw new IllegalArgumentException("Dosya çok büyük");
            json=Files.readString(file);
        } else try(var in=Guide.class.getResourceAsStream("/demo.json")) {
            json=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        if(!json.equals(last)){
            book=Plan.read(json);
            blueprint=new Blueprint();
            stage=-1;
            tracker=null;next=null;lastEye=null;frame=cached=null;hand.reset();ticks=0;
            last=json;
        }
    }

    private KeyMapping bind(String label,int code) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(label,code,KeyMapping.Category.MISC));
    }

    public void onInitializeClient() {
        var open=bind("Yapı rehberini aç",InputConstants.KEY_B);
        var pin=bind("Yapı başlangıcını işaretle",InputConstants.KEY_V);
        var rotate=bind("Yapıyı sağa döndür",InputConstants.KEY_R);
        handKey=bind("Otomatik blok seçimi",InputConstants.KEY_J);
        var quick=bind("Hızlı yapı kurulumu",InputConstants.KEY_K);
        var toggle=bind("Yapı önizlemesini gizle veya göster",InputConstants.KEY_H);
        var save=bind("Etkin yapıyı şablon olarak kaydet",InputConstants.KEY_Y);
        var capture=bind("Dünyadaki yapıyı kopyala (iki köşe)",InputConstants.KEY_N);
        HudElementRegistry.addLast(Identifier.parse("yapirehberi:progress"),this::hud);
        LevelRenderEvents.BEFORE_GIZMOS.register(context->{
            var snapshot=frame;
            if(snapshot==null) return;
            try(var scope=context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
                Blueprint.draw(snapshot,System.nanoTime());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(world!=client.level) {
                frame=cached=null;
                hand.reset();
                builder.reset();
                tracker=null;next=null;lastEye=null;captureCorner=null;
                prompt=0;
                stage=-1;
                world=client.level;
            }
            boolean switchHand=handKey.consumeClick(), fast=quick.consumeClick(), show=open.consumeClick(), anchor=pin.consumeClick(), turn=rotate.consumeClick(), hide=toggle.consumeClick(),savePlan=save.consumeClick(),capturePlan=capture.consumeClick();
            if(client.player==null || world==null) {frame=null;return;}
            if(client.gui.screen()==null && prompt>0) prompt--;
            if(client.gui.screen()==null) try {
                if(switchHand) client.player.sendOverlayMessage(Component.literal(
                    hand.toggle()?"Otomatik blok seçimi açık":"Otomatik blok seçimi kapalı"));
                if(show || anchor || fast || savePlan || capturePlan) load();
                if(anchor) {
                    if(client.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
                        var origin=hit.getBlockPos().above();
                        if(book.layers().stream().anyMatch(l->world.isOutsideBuildHeight(origin.getY()+l.step().y())))
                            throw new IllegalArgumentException("Yapı dünya yüksekliğini aşıyor.");
                        tracker=new Tracker(book,origin,0);
                        next=null;lastEye=null;frame=cached=null;hand.reset();ticks=0;
                        stage=-1;
                    } else client.player.sendOverlayMessage(Component.literal("Başlangıç için bir zemin bloğuna bak."));
                }
                if(tracker!=null && turn) {
                    tracker=new Tracker(book,tracker.origin,tracker.rotation+1);
                    next=null;lastEye=null;frame=cached=null;hand.reset();ticks=0;
                }
                if(tracker!=null && hide) {
                    tracker.hidden=!tracker.hidden;
                    ticks=0;
                }
                if(capturePlan){
                    if(client.player.isShiftKeyDown()){
                        captureCorner=null;client.player.sendOverlayMessage(Component.literal("Yapı seçimi iptal edildi."));
                    }else if(client.hitResult instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK){
                        var pos=hit.getBlockPos().immutable();
                        if(captureCorner==null){
                            captureCorner=pos;
                            client.player.sendOverlayMessage(Component.literal("İlk köşe seçildi. Karşı köşeye bak ve N tuşuna bas."));
                        }else{
                            var result=WorldCapture.capture(captureCorner,pos,p->world.isLoaded(p)?world.getBlockState(p):null);
                            captureCorner=null;
                            new WorkshopScreen(this,WorkshopScreen.Tab.LIBRARY).saveCaptured(result);
                        }
                    }else client.player.sendOverlayMessage(Component.literal("Köşe için bir bloğa bak."));
                } else if(savePlan){
                    new WorkshopScreen(this,WorkshopScreen.Tab.LIBRARY).quickSave();
                } else if(fast) {
                    client.gui.setScreen(new BuildScreen(tracker,builder));
                } else if(show) {
                    ticks=0;
                    prompt=180;
                    if(stage>=0 && tracker!=null) stage=tracker.complete()?-1:tracker.focus;
                    openWorkshop();
                }
            } catch(Exception e) {
                client.player.sendSystemMessage(Component.literal("Yapı rehberi: "+e.getMessage()));
            }
            if(tracker==null || (tracker.hidden && client.gui.screen()==null)) {hand.reset();frame=null;return;}
            if(client.gui.screen()!=null && !show){frame=null;return;}
            Vec3 eye=client.player.getEyePosition();
            double reach=client.player.blockInteractionRange();
            boolean moved=lastEye==null||lastEye.distanceToSqr(eye)>.20;
            boolean invalid=false;
            if(next!=null){
                var old=tracker.states.get(next.pos());
                tracker.sample(next,p->world.isLoaded(p)?world.getBlockState(p):null);
                invalid=old!=tracker.states.get(next.pos())||SmartOrder.distance(next.pos(),eye)>reach;
                var click=tracker.selection.click();
                if(click!=null&&!click.repair()&&(!world.isLoaded(click.block())||world.getBlockState(click.block()).canBeReplaced()))invalid=true;
            }
            Vec3 look=client.player.getViewVector(1f);
            boolean scheduled=ticks++%4==0 || (ticks%2==0 && (lastLook==null||lastLook.dot(look)<.985));
            if(scheduled||moved||invalid) {
                tracker.refresh(p->world.isLoaded(p)?world.getBlockState(p):null);
                SmartOrder.extend(tracker,eye,reach,p->world.isLoaded(p)?world.getBlockState(p):null,settings.smart);
                tracker.selection=SmartOrder.choose(tracker.pending,tracker.states,eye,client.player.getViewVector(1f),
                    client.player.getInventory().getSelectedItem().getItem(),reach,next,tracker.focus,settings.smart,
                    target->SmartOrder.probe(world,client.player,target,tracker.states.get(target.pos())));
                next=tracker.selection.active();lastEye=eye;lastLook=look;
                if(ticks<=1||ticks%20==1)renderBudget=settings.ghostBudget(client.getFps());
                cached=blueprint.captureLocal(tracker,eye,reach,Math.min(settings.ghosts,renderBudget),settings.opacity);
            }
            if(!tracker.hidden) hand.update(client,next,next==null?null:tracker.states.get(next.pos()));
            frame=tracker.hidden || client.gui.hud.isHidden() || client.gui.screen()!=null?null:cached;
        });
    }

    private void hud(GuiGraphicsExtractor g) {
        var mc=Minecraft.getInstance();
        if(mc.gui.screen()!=null||mc.gui.hud.isHidden()||mc.level!=world||mc.player==null)return;
        var f=mc.font;
        if(tracker==null){
            if(prompt>0){
                WorkshopUi.panel(g,8,8,188,34,0xea181c24,WorkshopUi.LINE);
                WorkshopUi.icon(g,WorkshopUi.POSITION,14,18,14);
                WorkshopUi.text(g,f,"Başlangıç noktası",34,13,WorkshopUi.INK,154,WorkshopUi.BOLD);
                WorkshopUi.text(g,f,"Zemine bak ve V tuşuna bas",34,26,WorkshopUi.DIM,154,WorkshopUi.NORMAL);
            }return;
        }
        var t=tracker;if(t.hidden)return;
        var aim=mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK?t.issues.get(hit.getBlockPos()):null;
        var goal=aim!=null?aim:next!=null?next:t.selection.approach();
        var state=goal==null?null:t.states.get(goal.pos());
        boolean fix=Tracker.isError(state);
        var held=mc.player.getMainHandItem();
        int w=settings.compact?176:218, x=7,y=7;
        int ink=WorkshopUi.INK,dim=WorkshopUi.DIM,gold=WorkshopUi.GOLD;
        int accent=fix?(state==Tracker.State.WRONG?0xffff6268:0xffffaa52):next==null?dim:gold;
        int line=settings.compact?16:19, bottom=y+55+3*line;
        WorkshopUi.panel(g,x,y,w,bottom-y+17,0xed171d27,WorkshopUi.LINE);
        WorkshopUi.rect(g,x+1,y+1,w-2,3,WorkshopUi.FIELD);
        WorkshopUi.rect(g,x+1,y+1,(w-2)*t.done/t.targets.size(),3,WorkshopUi.GREEN);
        String step=t.complete()?"Tamamlandı": "Adım "+((goal==null?t.focus:goal.layer())+1)+"/"+book.layers().size();
        WorkshopUi.text(g,f,step+"    "+t.done+" / "+t.targets.size()+" blok",x+7,y+8,ink,w-14,WorkshopUi.BOLD);
        if(goal!=null){
            String title=fix?"Düzelt":next==null?"Yaklaş":"Sırada";
            row(g,title,goal.item().getDefaultInstance(),x,y+22,w,accent);
            String form=goal.form().label();
            WorkshopUi.text(g,f,goal.pos().toShortString()+"   "+form,x+7,y+23+line,dim,w-14,WorkshopUi.NORMAL);
            String cue;
            if(fix)cue="Burada: "+world.getBlockState(goal.pos()).getBlock().getName().getString()
                +(state==Tracker.State.TURN?" · yönü değiştir":" · yanlış blok");
            else if(next==null)cue=t.navigation(mc.player.getEyePosition(),mc.player.blockInteractionRange());
            else cue="Sarı nokta · "+t.selection.click().label()+"  "+t.selection.click().block().toShortString();
            WorkshopUi.text(g,f,cue,x+7,y+36+line,accent,w-14,WorkshopUi.NORMAL);
        }else WorkshopUi.text(g,f,t.navigation(mc.player.getEyePosition(),mc.player.blockInteractionRange()),x+8,y+30,WorkshopUi.GREEN,w-16,WorkshopUi.BOLD);
        row(g,"Elde",held,x,y+50+line,w,goal!=null&&held.is(goal.item())?WorkshopUi.GREEN:dim);
        row(g,"Son doğru",t.lastCorrect==null?net.minecraft.world.item.ItemStack.EMPTY:t.lastCorrect.item().getDefaultInstance(),
            x,y+51+2*line,w,WorkshopUi.GREEN);
        WorkshopUi.rect(g,x+5,bottom-1,w-10,1,WorkshopUi.LINE);
        WorkshopUi.text(g,f,"Yanlış "+t.materialErrors+"    Yön "+t.formErrors+"    B Menü",x+7,bottom+3,
            t.materialErrors+t.formErrors>0?WorkshopUi.RED:dim,w-14,WorkshopUi.NORMAL);
    }
    private void row(GuiGraphicsExtractor g,String label,net.minecraft.world.item.ItemStack stack,int x,int y,int w,int color){
        var font=Minecraft.getInstance().font;
        WorkshopUi.text(g,font,label,x+7,y+3,color,55,WorkshopUi.BOLD);
        if(!stack.isEmpty())g.item(stack,x+64,y);
        WorkshopUi.text(g,font,stack.isEmpty()?"—":stack.getHoverName().getString(),x+83,y+3,WorkshopUi.INK,w-88,WorkshopUi.NORMAL);
    }
}
