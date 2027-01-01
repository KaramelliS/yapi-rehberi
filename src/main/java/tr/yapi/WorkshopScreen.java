package tr.yapi;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.world.phys.Vec3;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.text.NumberFormat;
import java.util.*;
import static tr.yapi.WorkshopUi.*;

/** Three-column workshop: navigation, searchable plan table and selected-plan inspector. */
final class WorkshopScreen extends Screen {
    enum Tab { HOME, LIBRARY, PROGRESS, SETTINGS }
    private final Guide guide;
    private final TemplateStore store=TemplateStore.shared();
    private final Map<Path,TemplatePreview> previews=new LinkedHashMap<>(16,.75f,true);
    private final List<Row> cards=new ArrayList<>();
    private List<TemplateStore.Entry> all=List.of(),filtered=List.of();
    private TemplateStore.Entry selected;
    private TemplatePreview activePreview,selectedPreview;
    private Tab tab;
    private boolean favorites,history,sidebar,detail,settingsMore;
    private String query="",status="",deleteId="",category="";
    private int sort=0;
    private int x,y,w,h,navW,mainX,mainW,top,listW,detailX,detailW,rows,page,rowH,tableY,footerY,actionY;
    private WorkshopUi.Action prev,next,load,edit,favorite,delete,copy,export;
    private EditBox search;
    private static final Locale TR=Locale.forLanguageTag("tr");
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd MMM yyyy",TR);
    WorkshopScreen(Guide guide,Tab tab){super(Component.literal("Yapı Atölyesi"));this.guide=guide;this.tab=tab;}
    private void switchTab(Tab t){tab=t;status="";deleteId="";rebuildWidgets();}
    private WorkshopUi.Action button(String text,int xx,int yy,int ww,int hh,int color,int icon,Runnable action){
        return addRenderableWidget(new WorkshopUi.Action(text,x+xx,y+yy,ww,hh,color,icon,false,action));
    }
    private void nav(String text,int icon,int xx,int yy,int ww,int hh,boolean active,Runnable run){
        addRenderableWidget(new WorkshopUi.Action(text,x+xx,y+yy,ww,hh,active?GREEN:0,icon,sidebar,run));
    }
    private void box(GuiGraphicsExtractor g,int xx,int yy,int ww,int hh,int color){rect(g,x+xx,y+yy,ww,hh,color);}
    private void panel(GuiGraphicsExtractor g,int xx,int yy,int ww,int hh,int fill,int edge){WorkshopUi.panel(g,x+xx,y+yy,ww,hh,fill,edge);}
    private void text(GuiGraphicsExtractor g,String s,int xx,int yy,int color,int limit){text(g,s,xx,yy,color,limit,NORMAL);}
    private void text(GuiGraphicsExtractor g,String s,int xx,int yy,int color,int limit,FontDescription.Resource f){WorkshopUi.text(g,font,s,x+xx,y+yy,color,limit,f);}
    private void symbol(GuiGraphicsExtractor g,int icon,int xx,int yy,int sz){WorkshopUi.icon(g,icon,x+xx,y+yy,sz);}
    private String num(int n){return NumberFormat.getIntegerInstance(TR).format(n);}
    private String dims(TemplateStore.Meta m){return m.width()+" × "+m.height()+" × "+m.depth();}
    private String date(long n){return n<=0?"—":DATE.format(Instant.ofEpochMilli(n).atZone(ZoneId.systemDefault()));}
    private String fold(String s){return s.toLowerCase(TR);}
    private void report(Exception e){status="Hata: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
    @Override protected void init(){
        int mx=width>=550?Math.max(8,width/34):5,my=height>=300?Math.max(8,height/34):5;
        w=Math.min(920,width-2*mx);h=Math.min(500,height-2*my);x=(width-w)/2;y=(height-h)/2;
        sidebar=w>=400&&h>=185;navW=sidebar?Math.min(120,Math.max(78,w/7)):0;
        mainX=sidebar?navW+9:8;mainW=w-mainX-8;top=sidebar?35:55;
        footerY=h-18;
        detail=tab==Tab.LIBRARY&&w>=410&&h>=208;
        detailW=detail?Math.min(230,Math.max(122,(mainW*34)/100)):0;
        detailX=w-detailW-8;listW=mainW-(detail?detailW+7:0);
        cards.clear();
        button("Kapat",w-22,5,17,18,0,CLOSE,this::onClose);
        if(sidebar){
            int yy=37;
            nav("Genel",HOME,5,yy,navW-10,23,tab==Tab.HOME,()->switchTab(Tab.HOME));
            nav("Şablonlar",LIBRARY,5,yy+26,navW-10,23,tab==Tab.LIBRARY,()->switchTab(Tab.LIBRARY));
            nav("Malzemeler",MATERIALS,5,yy+52,navW-10,23,false,guide::openMaterials);
            nav("İlerleme",PROGRESS,5,yy+78,navW-10,23,tab==Tab.PROGRESS,()->switchTab(Tab.PROGRESS));
            nav("Ayarlar",SETTINGS,5,yy+104,navW-10,23,tab==Tab.SETTINGS,()->switchTab(Tab.SETTINGS));
        }else{
            int bw=(w-16-4*3)/5;int yy=29;
            nav("Genel",HOME,8,yy,bw,20,tab==Tab.HOME,()->switchTab(Tab.HOME));
            nav("Şablonlar",LIBRARY,11+bw,yy,bw,20,tab==Tab.LIBRARY,()->switchTab(Tab.LIBRARY));
            nav("Malzeme",MATERIALS,14+2*bw,yy,bw,20,false,guide::openMaterials);
            nav("İlerleme",PROGRESS,17+3*bw,yy,bw,20,tab==Tab.PROGRESS,()->switchTab(Tab.PROGRESS));
            nav("Ayarlar",SETTINGS,20+4*bw,yy,bw,20,tab==Tab.SETTINGS,()->switchTab(Tab.SETTINGS));
        }
        switch(tab){case HOME->initHome();case LIBRARY->initLibrary();case PROGRESS->initProgress();case SETTINGS->initSettings();}
    }
    void quickSave(){form(null,guide.activeJson(),guide.book().title(),"");}
    void saveCaptured(WorldCapture.Result result){
        var save=new SaveScreen(this,null,result.json(),"Kopyalanan yapı","dünya");
        save.status=result.blocks()+" blok · "+result.skipped()+" atlandı. Temel biçimler korunur.";
        minecraft.gui.setScreen(save);
    }
    private void initHome(){
        if(activePreview==null)activePreview=TemplatePreview.make(guide.book(),guide.activeJson());
        int bw=(mainW-6)/2;int yy=footerY-44;
        button("+ Şablon olarak kaydet",mainX,yy,bw,19,GREEN,SAVE,this::quickSave);
        button("Kütüphaneyi aç",mainX+bw+6,yy,bw,19,0,LIBRARY,()->switchTab(Tab.LIBRARY));
        button("Malzemeler / adımlar",mainX,yy+23,bw,19,0,MATERIALS,guide::openMaterials);
        button("Hızlı kurulum [K]",mainX+bw+6,yy+23,bw,19,GOLD,PLAY,guide::openBuild);
    }
    private void initProgress(){
        int bw=(mainW-6)/2;
        button("Oyuna dön",mainX,footerY-23,bw,19,GREEN,PLAY,this::onClose);
        button("Malzemeler",mainX+bw+6,footerY-23,bw,19,0,MATERIALS,guide::openMaterials);
    }
    private void initLibrary(){
        boolean shortScreen=h<190,large=listW>=270&&!shortScreen,topSearch=large&&w>=550;
        int filterY=top+(shortScreen?0:21);
        int sw=topSearch?Math.min(195,w/3):Math.max(48,listW-(large?0:114));
        int sx=topSearch?w-sw-29:mainX,sy=topSearch?5:filterY;
        search=WorkshopUi.input(font,x+sx,y+sy,sw,18,"Şablon ara","Şablonlarda ara...");
        search.setMaxLength(64);search.setValue(query);addRenderableWidget(search);
        int fy=large&&!topSearch?filterY+22:filterY;
        if(large){
            int f=(listW-12)/4;
            button("Tümü",mainX,fy,f,18,!favorites&&!history&&category.isEmpty()?GREEN:0,LIST,()->filter(false,false,""));
            button("Favoriler",mainX+f+4,fy,f,18,favorites?GREEN:0,STAR,()->filter(true,false,""));
            button("Tür: "+(category.isEmpty()?"Tümü":category),mainX+2*(f+4),fy,f,18,!category.isEmpty()?GREEN:0,0,this::cycleCategory);
            button(history?"Kütüphane":"Geçmiş",mainX+3*(f+4),fy,listW-3*(f+4),18,history?GOLD:0,CLOCK,()->filter(false,!history,""));
        }else{
            button(favorites?"Tümü":"Favoriler",mainX+sw+4,fy,52,18,favorites?GREEN:0,STAR,()->filter(!favorites,false,"")).active=!history;
            button(history?"Kütüphane":"Geçmiş",mainX+sw+60,fy,54,18,history?GOLD:0,CLOCK,()->filter(false,!history,""));
        }
        int headerY=fy+21;
        tableY=headerY+(shortScreen?0:16);
        actionY=footerY-45;
        rowH=26;
        int rowEnd=actionY-17;
        rows=Math.max(1,(rowEnd-tableY)/rowH);
        if(rows==1&&tableY+rowH>rowEnd)rowH=Math.max(17,rowEnd-tableY);
        if(large){
            int hw=listW>=305?listW*54/100:listW*65/100;
            int bx=listW>=305?listW*80/100:hw;
            addRenderableWidget(new Column("Ad"+(sort==1?" ↑":""),x+mainX,y+headerY,hw,()->{sort=sort==1?0:1;page=0;selected=null;refreshCards();}));
            addRenderableWidget(new Column("Blok"+(sort==2?" ↓":""),x+mainX+bx,y+headerY,listW-bx,()->{sort=sort==2?0:2;page=0;selected=null;refreshCards();}));
        }
        prev=button("<",mainX+listW-42,actionY-16,18,14,0,LEFT,()->{page--;selected=null;refreshCards();});
        next=button(">",mainX+listW-21,actionY-16,18,14,0,RIGHT,()->{page++;selected=null;refreshCards();});
        if(detail){
            int bw=(listW-4)/2;
            button("+ Kaydet",mainX,actionY,bw,19,GREEN,SAVE,this::quickSave);
            button("İçe aktar",mainX+bw+4,actionY,listW-bw-4,19,0,IMPORT,this::openImport);
            button("Dünyadan kopyala",mainX,actionY+23,bw,19,0,CAPTURE,this::captureHint);
            export=button("Dışa aktar",mainX+bw+4,actionY+23,listW-bw-4,19,0,EXPORT,this::exportSelected);
            int dx=detailX+5,dw=detailW-10,half=(dw-4)/2,third=(dw-8)/3;
            load=button("Yükle",dx,actionY,half,19,GREEN,PLAY,this::loadSelected);
            favorite=button("Favori",dx+half+4,actionY,dw-half-4,19,GOLD,STAR,this::favoriteSelected);
            edit=button("Düzenle",dx,actionY+23,third,19,0,EDIT,this::editSelected);
            copy=button("Kopyala",dx+third+4,actionY+23,third,19,0,COPY,this::copySelected);
            delete=button("Sil",dx+2*(third+4),actionY+23,dw-2*(third+4),19,RED,TRASH,this::deleteSelected);
        }else{
            int bw=(mainW-12)/4;
            button("+ Kaydet",mainX,actionY,bw,19,GREEN,SAVE,this::quickSave);
            load=button("Yükle",mainX+bw+4,actionY,bw,19,GREEN,PLAY,this::loadSelected);
            edit=button("Düzenle",mainX+2*(bw+4),actionY,bw,19,0,EDIT,this::editSelected);
            favorite=button("Favori",mainX+3*(bw+4),actionY,bw,19,GOLD,STAR,this::favoriteSelected);
            copy=button("Kopyala",mainX,actionY+23,bw,19,0,COPY,this::copySelected);
            export=button("Dışa aktar",mainX+bw+4,actionY+23,bw,19,0,EXPORT,this::exportSelected);
            button("İçe aktar",mainX+2*(bw+4),actionY+23,bw,19,0,IMPORT,this::openImport);
            delete=button("Sil",mainX+3*(bw+4),actionY+23,bw,19,RED,TRASH,this::deleteSelected);
        }
        reload();
        search.setResponder(q->{query=q;page=0;deleteId="";refreshCards();});
    }
    private void filter(boolean fav,boolean hist,String cat){
        favorites=fav;history=hist;category=cat;selected=null;page=0;deleteId="";status="";rebuildWidgets();
    }
    private void cycleCategory(){
        String[] cats={"","ev","şato","dekor","anıt","modern"};
        int at=Arrays.asList(cats).indexOf(category);
        filter(false,false,cats[(at+1)%cats.length]);
    }
    private void captureHint(){
        if(minecraft.player!=null)minecraft.player.sendOverlayMessage(Component.literal("Bir köşeye bak ve N'ye bas. Karşı köşede N'ye tekrar bas."));
        onClose();
    }
    private void openImport(){minecraft.gui.setScreen(new ImportScreen(this));}
    private void reload(){
        try{if(!history)store.seed();all=history?store.history():store.list();}catch(Exception e){all=List.of();report(e);}
        refreshCards();
    }
    private void refreshCards(){
        for(Row c:cards)removeWidget(c);cards.clear();
        String q=fold(query.strip());
        var stream=all.stream().filter(e->!favorites||e.meta().favorite())
            .filter(e->category.isEmpty()||fold(e.meta().name()+" "+e.meta().tags()).contains(category))
            .filter(e->fold(e.meta().name()+" "+e.meta().tags()).contains(q));
        if(sort==1)stream=stream.sorted(Comparator.comparing(e->fold(e.meta().name())));
        else if(sort==2)stream=stream.sorted(Comparator.comparingInt((TemplateStore.Entry e)->e.meta().blocks()).reversed());
        filtered=stream.toList();
        page=Math.max(0,Math.min(page,Math.max(0,(filtered.size()-1)/rows)));
        int start=page*rows,end=Math.min(filtered.size(),start+rows);
        if(selected!=null){
            String id=selected.meta().id();
            selected=filtered.stream().filter(e->e.meta().id().equals(id)).findFirst().orElse(null);
        }
        if(selected==null && start<end)selected=filtered.get(start);
        for(int i=start;i<end;i++){
            var e=filtered.get(i);
            cards.add(addRenderableWidget(new Row(e,preview(e),i,x+mainX,y+tableY+(i-start)*rowH,listW,rowH-2)));
        }
        selectedPreview=selected==null?null:preview(selected);
        prev.active=page>0;next.active=end<filtered.size();updateActions();
    }
    private TemplatePreview preview(TemplateStore.Entry e){
        if(previews.containsKey(e.plan()))return previews.get(e.plan());
        try{
            String json=TemplateStore.read(e.plan());
            var p=TemplatePreview.make(Plan.read(json),json);previews.put(e.plan(),p);
            // Keep at most 24 CPU previews; GPU resources are released on screen changes.
            if(previews.size()>24){var old=previews.entrySet().iterator().next();old.getValue().release();previews.remove(old.getKey());}
            return p;
        }catch(Exception ex){return null;}
    }
    private void select(TemplateStore.Entry e){selected=e;deleteId="";selectedPreview=preview(e);updateActions();}
    private void updateActions(){
        boolean exists=selected!=null,writable=exists&&!selected.history();
        load.active=copy.active=export.active=exists;
        edit.active=favorite.active=delete.active=writable;
        favorite.setMessage(Component.literal(writable&&selected.meta().favorite()?"Favoriden çıkar":"Favori"));
        delete.setMessage(Component.literal(writable&&deleteId.equals(selected.meta().id())?"Onayla: sil":"Sil"));
    }
    private void loadSelected(){
        if(selected==null)return;
        try{
            String json=TemplateStore.read(selected.plan());
            guide.activate(json);
            try{store.touch(selected);}catch(Exception e){if(minecraft.player!=null)minecraft.player.sendSystemMessage(Component.literal("Son kullanım kaydedilemedi."));}
            if(minecraft.player!=null)minecraft.player.sendOverlayMessage(Component.literal("Şablon yüklendi. Zemine bakıp V ile konumlandır."));
            onClose();
        }catch(Exception e){report(e);}
    }
    private void editSelected(){if(selected!=null&&!selected.history())form(selected,null,selected.meta().name(),selected.meta().tags());}
    private void copySelected(){
        if(selected==null)return;
        try{form(null,TemplateStore.read(selected.plan()),selected.meta().name()+" - kopya",selected.history()?"":selected.meta().tags());}
        catch(Exception e){report(e);}
    }
    private void favoriteSelected(){
        if(selected==null||selected.history())return;
        try{selected=store.edit(selected,selected.meta().name(),selected.meta().tags(),!selected.meta().favorite());
            status=selected.meta().favorite()?"Favorilere eklendi.":"Favorilerden çıkarıldı.";reload();}
        catch(Exception e){report(e);}
    }
    private void deleteSelected(){
        if(selected==null||selected.history())return;
        if(!deleteId.equals(selected.meta().id())){deleteId=selected.meta().id();status="Silmek için tekrar onayla. Etkin plan değişmez.";updateActions();return;}
        try{store.delete(selected);var cached=previews.remove(selected.plan());if(cached!=null)cached.release();selected=null;deleteId="";status="Şablon silindi.";reload();}
        catch(Exception e){report(e);}
    }
    private void exportSelected(){
        if(selected==null)return;
        try{
            String safe=selected.meta().name().replaceAll("[^\\p{L}\\p{N}_-]+","-").replaceAll("^-+|-+$","");
            if(safe.length()<3)safe="sablon-"+safe;
            Path dir=Path.of(System.getProperty("user.home"),".yapi-rehberi","exports");
            Files.createDirectories(dir);
            Path file=Files.createTempFile(dir,safe+"-",".json");
            try{Files.writeString(file,TemplateStore.read(selected.plan()));}catch(Exception e){Files.deleteIfExists(file);throw e;}
            status="JSON dışa aktarıldı: "+file.getFileName();
            if(minecraft.player!=null)minecraft.player.sendSystemMessage(Component.literal(file.toString()));
        }catch(Exception e){report(e);}
    }
    @Override public void onFilesDrop(List<Path> paths){
        if(tab!=Tab.LIBRARY||paths.size()!=1){status="Şablonlar sekmesine tek bir plan JSON dosyası bırak.";return;}
        try{
            Path p=paths.getFirst();
            if(!p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))throw new IllegalArgumentException("JSON planı gerekli");
            String json=TemplateStore.read(p);var book=Plan.read(json);
            form(null,json,book.title(),"");
        }catch(Exception e){report(e);}
    }
    private void form(TemplateStore.Entry edit,String json,String name,String tags){
        minecraft.gui.setScreen(new SaveScreen(this,edit,json,name,tags));
    }
    private int settingsRows(){return h>=260?5:3;}
    private int settingsTop(){return top+(h>=190?28:17);}
    private int settingsRowHeight(){return Math.max(22,Math.min(36,(footerY-30-settingsTop())/settingsRows()));}
    private String[] settingNames(){return new String[]{"Hedef sıralaması","İlerleme göstergesi","Hologram yoğunluğu","Blok saydamlığı","Adaptif performans"};}
    private String[] settingNotes(){return new String[]{"Yakın bölge, destek ve görüş hattı","Ekrandaki bilgi miktarı","1–160 görünür hedef","Düşük değer = daha saydam","FPS düşerse çizim yükünü azaltır"};}
    private void initSettings(){
        int row=settingsRowHeight(),yy=settingsTop(),bw=Math.min(155,mainW*50/100);
        var cfg=guide.settings();
        String[] values={cfg.smart?"Sıralama: Akıllı / bölgesel":"Sıralama: Sabit plan sırası",
            cfg.compact?"HUD: Minimal":"HUD: Ayrıntılı",
            "Hologram: "+cfg.ghosts+" blok","Opaklık: %"+cfg.opacity,
            cfg.adaptive?"Adaptif: Açık":"Adaptif: Kapalı"};
        int[] icons={PROGRESS,LIST,EYE,POSITION,SETTINGS};
        Runnable[] actions={
            ()->{cfg.smart=!cfg.smart;saveSettings();},
            ()->{cfg.compact=!cfg.compact;saveSettings();},
            ()->{int n=cfg.ghosts;cfg.ghosts=n<=1?12:n<=12?24:n<=24?40:n<=40?80:n<=80?160:1;saveSettings();},
            ()->{int n=cfg.opacity;cfg.opacity=n<12?12:n<18?18:n<25?25:n<35?35:n<45?45:6;saveSettings();},
            ()->{cfg.adaptive=!cfg.adaptive;saveSettings();}
        };
        int start=settingsRows()==5||!settingsMore?0:3;
        int end=settingsRows()==5?5:settingsMore?5:3;
        for(int i=start;i<end;i++){
            int color=i==0&&cfg.smart||i==1&&cfg.compact||i==4&&cfg.adaptive?GREEN:0;
            button(values[i],mainX+mainW-bw,yy+(i-start)*row,bw,19,color,icons[i],actions[i]);
        }
        if(settingsRows()!=5){
            button(settingsMore?"Genel ayarlar":"Görsel ayarlar",mainX,footerY-24,mainW/2-3,19,0,SETTINGS,()->{settingsMore=!settingsMore;rebuildWidgets();});
        }else button("Varsayılana dön",mainX,footerY-24,mainW/2-3,19,0,SETTINGS,()->{
            cfg.smart=true;cfg.compact=false;cfg.ghosts=40;cfg.opacity=18;cfg.adaptive=true;saveSettings();
        });
        button("Kapat",mainX+mainW/2+3,footerY-24,mainW/2-3,19,GREEN,CLOSE,this::onClose);
    }
    private void saveSettings(){try{guide.settings().save();status="Ayarlar kaydedildi.";}catch(Exception e){report(e);}rebuildWidgets();}
    @Override public boolean isPauseScreen(){return true;}
    @Override public void removed(){
        super.removed();
        if(activePreview!=null)activePreview.release();
        for(var p:previews.values())p.release();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g){
        // Keep the game visible behind a restrained, nearly opaque graphite workspace.
        rect(g,0,0,width,height,0x50000000);
        panel(g,-1,-1,w+2,h+2,BG,0xff59616e);
        box(g,1,1,w-2,26,0xff1d222c);
        box(g,1,27,w-2,1,LINE);
        symbol(g,CUBE,8,5,18);text(g,"Yapı Atölyesi",31,7,INK,w-76,TITLE);
        if(w>=450)text(g,"v"+net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("yapirehberi").orElseThrow().getMetadata().getVersion().getFriendlyString()+"  ·  Yapı Rehberi",135,10,DIM,tab==Tab.LIBRARY&&w>=550?w-135-Math.min(195,w/3)-34:w-174);
        if(sidebar){
            box(g,1,28,navW-1,footerY-28,SIDE);box(g,navW,28,1,footerY-28,LINE);
            if(footerY>=200){text(g,"KISAYOLLAR",12,footerY-55,MUTED,navW-18,BOLD);text(g,"V  Başlangıç",12,footerY-40,DIM,navW-18);text(g,"Y  Kaydet",12,footerY-26,DIM,navW-18);}
        }
        switch(tab){case HOME->home(g);case LIBRARY->library(g);case PROGRESS->progress(g);case SETTINGS->settings(g);}
        statusbar(g);
        super.extractRenderState(g);
    }
    private void heading(GuiGraphicsExtractor g,String title,String caption,int icon,int limit){
        symbol(g,icon,mainX,top,15);
        text(g,title,mainX+19,top-1,INK,limit-19,TITLE);
        if(caption!=null&&!caption.isBlank()&&h>=190)text(g,caption,mainX+19,top+14,DIM,limit-19);
    }
    private void home(GuiGraphicsExtractor g){
        heading(g,"Genel bakış","Etkin plan ve inşaat oturumu",HOME,mainW);
        var b=guide.book();var t=guide.tracker();
        int total=b.counts().values().stream().mapToInt(i->i).sum(),done=t==null?0:t.done;
        int py=top+30,ph=Math.max(15,footerY-50-py);
        boolean split=mainW>=270;
        int pw=split?(mainW*51)/100:0,tx=split?mainX+pw+7:mainX,tw=split?mainW-pw-7:mainW;
        if(split){
            panel(g,mainX,py,pw,ph,FIELD,LINE);
            if(activePreview!=null)activePreview.draw(g,x+mainX+3,y+py+3,pw-6,ph-6);
        }
        panel(g,tx,py,tw,ph,PANEL,LINE);
        int line=Math.max(10,Math.min(15,(ph-25)/6));
        int yy=py+6;int span=tw-14;
        text(g,"ETKİN YAPI",tx+7,yy,MUTED,span,BOLD);yy+=line;
        text(g,b.title(),tx+7,yy,INK,span,BOLD);yy+=line;
        int bh=b.layers().stream().mapToInt(l->l.step().y()).max().orElse(0)+1;
        if(yy+8<py+ph){text(g,b.width()+" × "+bh+" × "+b.depth()+"  ·  "+num(total)+" blok",tx+7,yy,DIM,span);yy+=line;}
        if(yy+8<py+ph){text(g,num(done)+" / "+num(total)+" tamamlandı",tx+7,yy,GREEN,span);yy+=line;}
        if(yy+5<py+ph){
            box(g,tx+7,yy,span,5,FIELD);if(total>0)box(g,tx+7,yy,span*done/total,5,GREEN);yy+=10;
        }
        if(yy+9<py+ph){text(g,t==null?"V  ·  Başlangıç noktası seç":t.origin.toShortString()+"  ·  "+(t.rotation*90)+"°",tx+7,yy,GOLD,span);yy+=line;}
        if(yy+9<py+ph)text(g,"N  ·  Dünyadan yapı kopyala",tx+7,yy,DIM,span);
    }
    private void library(GuiGraphicsExtractor g){
        if(h>=190)heading(g,"Şablon Kütüphanesi",null,LIBRARY,listW);
        int n=filtered.size(),pages=Math.max(1,(n+rows-1)/rows);
        if(n==0){
            panel(g,mainX,tableY,listW,Math.max(18,actionY-19-tableY),PANEL,LINE);
            text(g,history?"Geçmişte plan yok.":"Eşleşen şablon yok.",mainX+7,tableY+6,DIM,listW-14,BOLD);
            if(actionY-tableY>43)text(g,"Kaydet veya JSON dosyası bırak.",mainX+7,tableY+19,DIM,listW-14);
        }
        if(listW<270&&h>=190)text(g,"AD / BOYUT / BLOK",mainX+3,tableY-12,MUTED,listW-6,BOLD);
        if(listW>=305&&h>=190){int d=mainX+listW*54/100;box(g,d,tableY-16,listW*26/100,14,PANEL);text(g,"Boyut",d+5,tableY-13,DIM,listW*26/100-8,BOLD);}
        String summary=n+" şablon  ·  "+(page+1)+"/"+pages;
        text(g,summary,mainX+2,actionY-13,DIM,listW-47);
        if(detail){
            int py=top-2,dh=footerY-py-2,dx=detailX+7,dw=detailW-14;
            panel(g,detailX,py,detailW,dh,PANEL,LINE);
            if(selected==null){text(g,"Şablon seçin",dx,py+9,DIM,dw,BOLD);return;}
            var m=selected.meta();
            text(g,m.name(),dx,py+7,INK,dw-14,BOLD);
            if(m.favorite())symbol(g,STAR,detailX+detailW-17,py+5,12);
            text(g,m.tags().isBlank()?"Etiket yok":m.tags(),dx,py+21,GREEN,dw);
            int iy=py+34,available=actionY-iy;
            int meta=available>=150?77:available>=119?64:available>=80?43:26;
            int ih=Math.max(12,available-meta-5);
            panel(g,dx,iy,dw,ih,FIELD,LINE);
            if(selectedPreview!=null)selectedPreview.draw(g,x+dx+1,y+iy+1,dw-2,ih-2);
            int yy=iy+ih+5;
            text(g,"Boyut",dx,yy,MUTED,dw);text(g,dims(m),dx,yy+11,INK,dw,BOLD);yy+=24;
            if(yy+9<actionY){text(g,num(m.blocks())+" blok",dx,yy,GREEN,dw,BOLD);yy+=13;}
            if(yy+9<actionY){text(g,"Son kullanım: "+date(m.used()),dx,yy,DIM,dw);yy+=12;}
            if(yy+9<actionY){text(g,"Oluşturma: "+date(m.created()),dx,yy,DIM,dw);yy+=12;}
            if(yy+9<actionY)text(g,selected.history()?"MCP geçmişi · salt okunur":"Yerel şablon",dx,yy,MUTED,dw);
        }
    }
    private void progress(GuiGraphicsExtractor g){
        heading(g,"İnşaat ilerlemesi","Yakın, destekli hedefler ve malzeme durumu",PROGRESS,mainW);
        var t=guide.tracker();var b=guide.book();int total=b.counts().values().stream().mapToInt(i->i).sum(),done=t==null?0:t.done;
        int yy=top+30,hh=Math.max(20,footerY-30-yy);
        panel(g,mainX,yy,mainW,hh,PANEL,LINE);
        text(g,b.title(),mainX+8,yy+7,INK,mainW-16,BOLD);
        text(g,num(done)+" / "+num(total)+"   ·   %"+(total==0?0:done*100/total),mainX+8,yy+23,GREEN,mainW-16);
        box(g,mainX+8,yy+36,mainW-16,5,FIELD);if(total>0)box(g,mainX+8,yy+36,(mainW-16)*done/total,5,GREEN);
        int ty=yy+48;
        if(t==null){if(ty+9<yy+hh)text(g,"V ile başlangıç noktası seç; rehber burada hedefleri gösterecek.",mainX+8,ty,DIM,mainW-16);return;}
        int count=Math.min(t.selection.ready().size(),Math.max(0,(yy+hh-ty)/20));
        if(count==0&&minecraft.player!=null&&ty+9<yy+hh)
            text(g,t.navigation(minecraft.player.getEyePosition(),minecraft.player.blockInteractionRange()),mainX+8,ty,GOLD,mainW-16);
        for(int i=0;i<count&&i<3;i++){
            var target=t.selection.ready().get(i);int ry=ty+i*20;
            if(i==0)box(g,mainX+5,ry-2,mainW-10,18,SELECT);
            g.item(target.item().getDefaultInstance(),x+mainX+8,y+ry-1);
            String v=target.item().getDefaultInstance().getHoverName().getString();
            text(g,(i+1)+". "+v,mainX+28,ry+3,i==0?GREEN:INK,mainW-36-100,BOLD);
            text(g,target.pos().toShortString(),mainX+Math.max(88,mainW-99),ry+3,DIM,90);
        }
    }
    private void settings(GuiGraphicsExtractor g){
        heading(g,"Ayarlar","Grafik ve inşaat tercihleri",SETTINGS,mainW);
        int row=settingsRowHeight(),yy=settingsTop(),bw=Math.min(155,mainW*50/100),xx=mainX+5;
        var names=settingNames();var notes=settingNotes();
        int start=settingsRows()==5||!settingsMore?0:3;
        int end=settingsRows()==5?5:settingsMore?5:3;
        for(int i=start;i<end;i++){int ry=yy+(i-start)*row;
            if(i>start)box(g,mainX,ry-4,mainW,1,LINE);
            text(g,names[i],xx,ry+1,INK,mainW-bw-12,BOLD);
            if(row>=28)text(g,notes[i],xx,ry+13,DIM,mainW-bw-12);
        }
    }
    private void statusbar(GuiGraphicsExtractor g){
        box(g,1,footerY,w-2,17,0xff1b2029);box(g,1,footerY,w-2,1,LINE);
        if(!status.isEmpty()){
            symbol(g,INFO,6,footerY+3,11);
            text(g,status,21,footerY+5,status.startsWith("Hata:")?RED:GOLD,w-28);
            if(g.mouseY()>=y+footerY&&g.mouseY()<=y+h)g.setTooltipForNextFrame(Component.literal(status),g.mouseX(),g.mouseY());
            return;
        }
        var b=guide.book();var t=guide.tracker();
        int total=b.counts().values().stream().mapToInt(i->i).sum(),done=t==null?0:t.done;
        int modeW=Math.min(100,w/4),leftW=Math.min(w/3,180);
        symbol(g,LIBRARY,7,footerY+3,12);text(g,b.title(),23,footerY+5,GREEN,leftW-25);
        box(g,leftW,footerY+4,1,10,LINE);
        text(g,"İlerleme: %"+(total==0?0:done*100/total)+"  ·  Kalan: "+num(total-done),leftW+7,footerY+5,DIM,w-leftW-modeW-14);
        text(g,guide.settings().smart?"Doğal sıra":"Klasik sıra",w-modeW+5,footerY+5,GREEN,modeW-9,BOLD);
    }
    private final class Column extends Button{
        Column(String name,int x,int y,int w,Runnable click){super(x,y,w,14,Component.literal(name),b->click.run(),DEFAULT_NARRATION);}
        @Override protected void extractContents(GuiGraphicsExtractor g){
            rect(g,getX(),getY(),getWidth(),getHeight(),isHovered()?0xff303a46:PANEL);
            WorkshopUi.text(g,font,getMessage().getString(),getX()+5,getY()+3,DIM,getWidth()-10,BOLD);
        }
    }
    private final class Row extends Button{
        final TemplateStore.Entry entry;final TemplatePreview thumb;final int index;
        Row(TemplateStore.Entry e,TemplatePreview p,int index,int xx,int yy,int ww,int hh){
            super(xx,yy,ww,hh,Component.literal(e.meta().name()),b->select(e),DEFAULT_NARRATION);
            entry=e;thumb=p;this.index=index;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g){
            int xx=getX(),yy=getY(),ww=getWidth(),hh=getHeight();var m=entry.meta();
            boolean sel=selected!=null&&entry.meta().id().equals(selected.meta().id());
            WorkshopUi.panel(g,xx,yy,ww,hh,sel?SELECT:isHovered()?0xff303a46:index%2==0?PANEL:0xff1c222b,sel?0xff699c80:0xff333b46);
            if(sel)rect(g,xx+1,yy+2,2,hh-4,GREEN);
            if(m.favorite())WorkshopUi.icon(g,STAR,xx+4,yy+(hh-10)/2,10);
            int tw=Math.min(40,Math.max(18,hh*3/2)),tx=xx+16;
            if(thumb!=null)thumb.draw(g,tx,yy+2,tw,hh-4);else WorkshopUi.icon(g,LIBRARY,tx+4,yy+(hh-12)/2,12);
            int nameX=tx+tw+5;
            if(ww>=305){
                int split=xx+ww*54/100,bx=xx+ww*80/100;
                WorkshopUi.text(g,font,m.name(),nameX,yy+2,INK,split-nameX-4,BOLD);
                WorkshopUi.text(g,font,m.tags().isBlank()?"Etiket yok":m.tags(),nameX,yy+hh-12,DIM,split-nameX-4,NORMAL);
                WorkshopUi.text(g,font,dims(m),split+5,yy+(hh-9)/2,DIM,bx-split-8,NORMAL);
                WorkshopUi.text(g,font,num(m.blocks()),bx+5,yy+(hh-9)/2,GREEN,xx+ww-bx-8,BOLD);
            }else if(ww>=270){
                int split=xx+ww*65/100;
                WorkshopUi.text(g,font,m.name(),nameX,yy+3,INK,split-nameX-4,BOLD);
                WorkshopUi.text(g,font,m.tags().isBlank()?dims(m):m.tags(),nameX,yy+hh-12,DIM,split-nameX-4,NORMAL);
                WorkshopUi.text(g,font,num(m.blocks())+" blok",split,yy+3,GREEN,xx+ww-split-4,BOLD);
                WorkshopUi.text(g,font,dims(m),split,yy+hh-12,DIM,xx+ww-split-4,NORMAL);
            }else{
                WorkshopUi.text(g,font,m.name(),nameX,yy+2,INK,xx+ww-nameX-4,BOLD);
                if(hh>=20)WorkshopUi.text(g,font,dims(m)+" · "+num(m.blocks())+" blok",nameX,yy+hh-12,DIM,xx+ww-nameX-4,NORMAL);
            }
            if(isHovered())g.setTooltipForNextFrame(Component.literal(m.name()+" | "+dims(m)+" | "+num(m.blocks())+" blok | "+m.tags()),g.mouseX(),g.mouseY());
        }
    }
    private static final class SaveScreen extends Screen{
        final WorkshopScreen parent;final TemplateStore.Entry editing;final String json,initialName,initialTags;
        EditBox name,tags;int x,y,w,h;String status="";
        SaveScreen(WorkshopScreen parent,TemplateStore.Entry editing,String json,String name,String tags){
            super(Component.literal(editing==null?"Şablon kaydet":"Şablonu düzenle"));
            this.parent=parent;this.editing=editing;this.json=json;initialName=name;initialTags=tags;
        }
        @Override protected void init(){
            String n=name==null?initialName:name.getValue(),t=tags==null?initialTags:tags.getValue();
            w=Math.min(310,width-16);h=Math.min(159,height-12);x=(width-w)/2;y=(height-h)/2;
            name=WorkshopUi.input(font,x+12,y+38,w-24,19,"Şablon adı","Şablon adı");
            name.setMaxLength(48);name.setValue(n);addRenderableWidget(name);
            tags=WorkshopUi.input(font,x+12,y+74,w-24,19,"Etiketler","ev, ortaçağ, dekor...");
            tags.setMaxLength(80);tags.setValue(t);addRenderableWidget(tags);
            int bw=(w-30)/2;
            addRenderableWidget(new WorkshopUi.Action("Vazgeç",x+12,y+h-25,bw,19,0,CLOSE,false,this::onClose));
            addRenderableWidget(new WorkshopUi.Action("Kaydet",x+18+bw,y+h-25,bw,19,GREEN,SAVE,false,this::save));
            setInitialFocus(name);
        }
        private void save(){
            if(name.getValue().isBlank()){status="Bir şablon adı gir.";return;}
            try{
                var e=editing==null?parent.store.save(json,name.getValue(),tags.getValue()):
                    parent.store.edit(editing,name.getValue(),tags.getValue(),editing.meta().favorite());
                parent.tab=Tab.LIBRARY;parent.history=false;parent.favorites=false;parent.category="";parent.query="";parent.page=0;
                parent.status="Şablon kaydedildi: "+e.meta().name();parent.selected=e;parent.activePreview=null;
                minecraft.gui.setScreen(parent);
            }catch(Exception e){status="Kaydedilemedi: "+e.getMessage();}
        }
        @Override public void onClose(){minecraft.gui.setScreen(parent);}
        @Override public void extractRenderState(GuiGraphicsExtractor g){
            rect(g,0,0,width,height,0x80000000);WorkshopUi.panel(g,x,y,w,h,BG,0xff59616e);
            rect(g,x+1,y+1,w-2,24,PANEL);rect(g,x+1,y+25,w-2,1,LINE);
            WorkshopUi.icon(g,SAVE,x+8,y+5,15);
            WorkshopUi.text(g,font,getTitle().getString(),x+28,y+6,INK,w-35,TITLE);
            WorkshopUi.text(g,font,"Şablon adı",x+12,y+27,DIM,w-24,BOLD);
            WorkshopUi.text(g,font,"Etiketler (virgülle ayır)",x+12,y+63,DIM,w-24,BOLD);
            WorkshopUi.text(g,font,status.isEmpty()?"Etkin plan korunur. Dünya değiştirilmez.":status,x+12,y+100,status.isEmpty()?DIM:GOLD,w-24,NORMAL);
            super.extractRenderState(g);
        }
    }
    private static final class ImportScreen extends Screen{
        final WorkshopScreen parent;EditBox path;int x,y,w,h;String status="";
        ImportScreen(WorkshopScreen parent){super(Component.literal("Plan içe aktar"));this.parent=parent;}
        @Override protected void init(){
            String old=path==null?"":path.getValue();
            w=Math.min(330,width-16);h=116;x=(width-w)/2;y=(height-h)/2;
            path=WorkshopUi.input(font,x+10,y+40,w-20,19,"JSON dosya yolu","/home/.../yapi.json");
            path.setMaxLength(1024);path.setValue(old);addRenderableWidget(path);
            int bw=(w-26)/2;
            addRenderableWidget(new WorkshopUi.Action("Vazgeç",x+10,y+h-24,bw,19,0,CLOSE,false,this::onClose));
            addRenderableWidget(new WorkshopUi.Action("Dosyayı aç",x+16+bw,y+h-24,bw,19,GREEN,IMPORT,false,()->{try{read(Path.of(path.getValue()));}catch(Exception e){status="Hata: "+e.getMessage();}}));
            setInitialFocus(path);
        }
        private void read(Path file)throws Exception{
            if(!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))throw new IllegalArgumentException("JSON dosyası gerekli.");
            String json=TemplateStore.read(file);var b=Plan.read(json);parent.form(null,json,b.title(),"");
        }
        @Override public void onFilesDrop(List<Path> files){try{if(files.size()!=1)throw new IllegalArgumentException("Tek dosya seçin.");read(files.getFirst());}catch(Exception e){status="Hata: "+e.getMessage();}}
        @Override public void onClose(){minecraft.gui.setScreen(parent);}
        @Override public void extractRenderState(GuiGraphicsExtractor g){
            rect(g,0,0,width,height,0x80000000);WorkshopUi.panel(g,x,y,w,h,BG,LINE);
            WorkshopUi.icon(g,IMPORT,x+8,y+6,15);WorkshopUi.text(g,font,"Plan içe aktar",x+28,y+7,INK,w-34,TITLE);
            WorkshopUi.text(g,font,"JSON dosyası bırak veya dosya yolunu gir.",x+10,y+27,DIM,w-20,NORMAL);
            WorkshopUi.text(g,font,status.isEmpty()?"Dosya doğrulanır, sonra kayıt ekranı açılır.":status,x+10,y+66,status.isEmpty()?DIM:RED,w-20,NORMAL);
            super.extractRenderState(g);
        }
    }
}
