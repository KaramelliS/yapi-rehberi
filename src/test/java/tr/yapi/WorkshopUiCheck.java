package tr.yapi;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import java.nio.file.*;

public class WorkshopUiCheck implements ClientModInitializer {
    int phase,ticks;
    Guide guide;
    TemplateStore store;
    String villa;
    public void onInitializeClient(){
        Path cwd=Path.of("").toAbsolutePath();
        if(!cwd.toString().startsWith("/tmp/prizma-test-")||!Path.of(System.getProperty("user.home")).equals(cwd)||!Files.isRegularFile(cwd.resolve("test-demo.json")))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            try{
                if(!mc.isGameLoadFinished()||mc.gui.overlay()!=null||phase==99)return;
                if(++ticks<24)return;ticks=0;
                switch(phase++){
                    case 0 -> {
                        guide=new Guide();store=TemplateStore.shared();
                        String demo=Files.readString(Path.of("test-demo.json"));
                        villa=Files.readString(Path.of("test-villa.json"));
                        guide.activate(demo);store.save(demo,"Orman Çardağı","orman, ahşap");store.save(villa,"Villa Mavi","modern, havuz");
                        guide.openWorkshop();
                    }
                    case 1 -> {shot(mc,"workshop-home.png");click(mc,"Şablonlar");}
                    case 2 -> {shot(mc,"workshop-library.png");click(mc,"+ Kaydet");}
                    case 3 -> {shot(mc,"workshop-save.png");field(mc,0).setValue("Deneme Atölyesi");field(mc,1).setValue("test, ev");click(mc,"Kaydet");}
                    case 4 -> {
                        if(store.list().size()!=8)throw new AssertionError("Save from GUI failed");
                        field(mc,0).setValue("Deneme");click(mc,"Favori");click(mc,"Düzenle");
                    }
                    case 5 -> {field(mc,0).setValue("Deneme Kule");click(mc,"Kaydet");}
                    case 6 -> {if(!store.list().getFirst().meta().name().equals("Deneme Kule")||!store.list().getFirst().meta().favorite())throw new AssertionError("Rename or favorite failed");field(mc,0).setValue("Deneme");click(mc,"Kopyala");}
                    case 7 -> click(mc,"Kaydet");
                    case 8 -> {if(store.list().size()!=9)throw new AssertionError("Copy failed");click(mc,"Sil");click(mc,"Onayla: sil");}
                    case 9 -> {
                        if(store.list().size()!=8)throw new AssertionError("Delete failed");
                        field(mc,0).setValue("Villa");click(mc,"Dışa aktar");
                        try(var files=Files.list(Path.of(System.getProperty("user.home"),".yapi-rehberi","exports"))){if(files.count()!=1)throw new AssertionError("Export failed");}
                        click(mc,"Yükle");
                        if(!villa.equals(guide.activeJson()))throw new AssertionError("Load failed");
                        guide.openWorkshop();
                    }
                    case 10 -> {click(mc,"Ayarlar");}
                    case 11 -> {shot(mc,"workshop-settings.png");click(mc,"HUD: Ayrıntılı");if(!guide.settings().compact)throw new AssertionError("Settings toggle failed");}
                    case 12 -> {
                        click(mc,"Genel");click(mc,"Malzemeler");
                    }
                    case 13 -> {shot(mc,"workshop-materials.png");click(mc,"Atölye");}
                    case 14 -> {click(mc,"İlerleme");shot(mc,"workshop-progress.png");}
                    case 15 -> {
                        Path fixtures=Path.of("preview-fixtures");
                        if(Files.isDirectory(fixtures)){
                            try(var files=Files.list(fixtures)){
                                for(Path f:files.filter(p->p.toString().endsWith(".json")).toList()){
                                    String json=Files.readString(f);var book=Plan.read(json);store.save(json,book.title(),"örnek yapı");
                                }
                            }
                        }
                        click(mc,"Şablonlar");
                    }
                    case 16 -> {
                        field(mc,0).setValue("Hazır");
                        shot(mc,"workshop-library-full.png");
                        click(mc,"Yükle");
                        boolean ready=false;
                        for(var entry:store.list()){
                            if(entry.meta().tags().equals("Hazır") && TemplateStore.read(entry.plan()).equals(guide.activeJson()))ready=true;
                        }
                        if(!ready)throw new AssertionError("Starter load");
                        System.out.println("WORKSHOP_UI PASSED");phase=99;mc.stop();
                    }
                }
            }catch(Throwable t){t.printStackTrace();System.out.println("WORKSHOP_UI FAILED");phase=99;mc.stop();}
        });
    }
    private static EditBox field(Minecraft mc,int i){return mc.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList().get(i);}
    private static void click(Minecraft mc,String name){
        var b=mc.gui.screen().children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(x->x.getMessage().getString().equals(name)&&x.active).findFirst().orElseThrow(()->new AssertionError("Button not found: "+name));
        b.onPress(null);
    }
    private static void shot(Minecraft mc,String name){Screenshot.grab(Path.of("").toAbsolutePath().toFile(),name,mc.gameRenderer.mainRenderTarget(),1,c->System.out.println("WORKSHOP_SCREEN "+name+" "+c.getString()));}
}
