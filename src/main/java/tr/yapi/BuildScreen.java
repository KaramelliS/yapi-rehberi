package tr.yapi;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

final class BuildScreen extends Screen {
    private static final int TEXT=WorkshopUi.INK, MINT=WorkshopUi.GREEN, GOLD=WorkshopUi.GOLD, WARN=WorkshopUi.RED;
    private final Tracker tracker;
    private final Builder builder;
    private Construction.Survey survey;
    private int x,y,w;
    private enum Mode { REVIEW,CLEAR,UNDO,WAIT,RESULT,ERROR }
    private Mode mode=Mode.REVIEW;
    private String message="";
    String status(){return mode+" "+message;}
    private boolean launched;

    BuildScreen(Tracker tracker,Builder builder) {
        super(Component.literal("Hızlı kurulum"));
        this.tracker=tracker;
        this.builder=builder;
    }

    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean shouldCloseOnEsc(){return mode!=Mode.WAIT;}

    private void button(String label,int dx,int dy,int size,int accent,Runnable click) {
        addRenderableWidget(new Theme.Action(label,x+dx,y+dy,size,accent,click));
    }
    private void show(Mode next) {mode=next;rebuildWidgets();}
    private <T> void await(CompletableFuture<T> task,Consumer<T> success) {
        mode=Mode.WAIT;
        task.whenCompleteAsync((result,error)->{
            if(minecraft.gui.screen()!=this) return;
            if(error==null) success.accept(result);
            else {
                while(error.getCause()!=null) error=error.getCause();
                message=error.getMessage()==null?"İşlem tamamlanamadı.":error.getMessage();
                show(Mode.ERROR);
            }
        },minecraft);
    }
    private void scan() {
        message="Alan denetleniyor…";
        await(builder.scan(minecraft,tracker),s->{survey=s;show(Mode.REVIEW);});
        rebuildWidgets();
    }
    private void submit(boolean clear,boolean undo) {
        if(mode==Mode.WAIT) return;
        message=undo?"Önceki alan yükleniyor…":"Yapı kuruluyor…";
        await(undo?builder.undo(minecraft):builder.install(minecraft,tracker,survey,clear),s->{
            message=s;
            show(Mode.RESULT);
        });
        rebuildWidgets();
    }

    @Override protected void init() {
        w=Math.min(width-8,386);
        x=(width-w)/2;
        y=(height-212)/2;
        if(!launched) {
            launched=true;
            if(tracker==null) {message="Esc ile çık. Zemine bakıp V ile köşeyi seç, sonra B ile geri dön.";mode=Mode.ERROR;}
            else {scan();return;}
        }
        if(mode==Mode.WAIT) return;
        boolean confirm=mode==Mode.CLEAR || mode==Mode.UNDO;
        button(confirm?"Vazgeç":"Kapat",confirm?w-86:10,184,76,0,()->{if(confirm && survey!=null) scan();else onClose();});
        if(confirm) {
            button(mode==Mode.UNDO?"Geri almayı onayla":"Temizle ve kur",10,184,153,WARN,()->submit(true,mode==Mode.UNDO));
            return;
        }
        if(builder.undoName()!=null) button("Son işlemi geri al",10,156,130,0,()->show(Mode.UNDO));
        if(mode==Mode.ERROR && tracker!=null) button("Yeniden tara",w-120,184,110,0,this::scan);
        if(mode!=Mode.REVIEW || survey.protectedAt()!=null) return;
        if(survey.removalCount()>0) button("Alanı temizle…",w-127,184,117,GOLD,()->show(Mode.CLEAR));
        if(survey.collisions()==0 && !survey.build().isEmpty()) {
            boolean free=survey.removalCount()==0;
            button(free?"Tümünü kur":"Silmeden kur",free?w-127:87,184,free?117:w-219,MINT,()->submit(false,false));
        }
    }

    private void text(GuiGraphicsExtractor g,String str,int dy,int color) {
        WorkshopUi.text(g,font,str,x+14,y+dy,color,w-28,WorkshopUi.NORMAL);
    }
    private void paragraph(GuiGraphicsExtractor g,String str,int dy,int color) {
        for(var line:font.split(Component.literal(str),w-28)) {
            if(dy>146) break;
            g.text(font,line,x+14,y+dy,color,false);
            dy+=11;
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        g.fill(x-1,y-1,x+w+1,y+213,0xff59616e);
        g.fill(x,y,x+w,y+212,WorkshopUi.BG);
        g.fill(x,y,x+w,y+30,WorkshopUi.SIDE);
        Theme.icon(g,Theme.CUBE,x+10,y+7);
        WorkshopUi.text(g,font,"Hızlı kurulum",x+33,y+8,TEXT,w-42,WorkshopUi.TITLE);
        text(g,tracker==null?"Yapı Rehberi":tracker.book.title(),40,MINT);
        if(mode==Mode.REVIEW) {
            text(g,"Alan  "+survey.min().toShortString()+"  →  "+survey.max().toShortString(),56,TEXT);
            text(g,"Yerleşim  "+survey.build().size()+"     Doğru  "+survey.matching()+"     Su  "+survey.water(),73,TEXT);
            text(g,"Hedefteki engel  "+survey.collisions()+"     İç alanda  "+survey.extra().size(),89,GOLD);
            if(survey.protectedAt()!=null) paragraph(g,"Korunan blok bulundu. İşlem durdu. Konum "+survey.protectedAt().toShortString(),110,WARN);
            else if(survey.removalCount()>0) paragraph(g,"Alan temizlensin mi? Temizlik "+survey.removalCount()+" mevcut bloğu kaldırır. "+
                (survey.collisions()>0?"Engeller varken silmeden kurulum yapılamaz.":"Silmeden kur seçeneği mevcut blokları korur."),109,GOLD);
            else paragraph(g,survey.build().isEmpty()?"Yapı zaten tamamlanmış.":"Alan hazır. Hiçbir blok silinmeyecek. Envanterinden malzeme harcanmaz.",108,MINT);
        } else if(mode==Mode.CLEAR) {
            text(g,"Temizliği onaylıyor musun?",60,WARN);
            text(g,survey.min().toShortString()+"  →  "+survey.max().toShortString(),78,TEXT);
            paragraph(g,"Bu sınırlar içindeki "+survey.removalCount()+" blok eşya düşürmeden silinecek veya değiştirilecek. Eski yapı parçaları da kaybolabilir. "+
              "Ardından "+survey.build().size()+" blok yerleştirilecek. Altındaki zemin korunur.",96,GOLD);
        } else if(mode==Mode.UNDO) {
            text(g,"Son kurulum geri alınsın mı?",65,WARN);
            paragraph(g,"Geri alınacak yapı: "+builder.undoName()+". Havuz suyu yerine oluşan veya konan normal buz da geri alınır. Diğer konumlar değiştiyse işlem durur.",85,TEXT);
        } else paragraph(g,message,68,mode==Mode.ERROR?WARN:MINT);
        if((mode==Mode.REVIEW || mode==Mode.RESULT) && builder.undoName()!=null)
            text(g,"Geri alma bu oturumdaki son kurulum için geçerli.",143,GOLD);
        super.extractRenderState(g);
    }
}
