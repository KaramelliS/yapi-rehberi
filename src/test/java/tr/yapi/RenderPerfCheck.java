package tr.yapi;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import java.nio.file.*;
import java.util.*;

public class RenderPerfCheck implements ClientModInitializer {
    int phase,ticks;
    volatile int mode=-1;
    long phaseStart,lastFrame;
    final List<Double> samples=new ArrayList<>(),submitTimes=new ArrayList<>();
    LegacyBlueprint.Frame old;
    Blueprint.Frame same,adaptive;
    final String[] labels={"baseline","legacy80","smooth80","smooth40"};
    public void onInitializeClient(){
        Path cwd=Path.of("").toAbsolutePath();
        if(!cwd.toString().startsWith("/tmp/prizma-test-")||!Path.of(System.getProperty("user.home")).equals(cwd)||!Files.isRegularFile(cwd.resolve("test-demo.json")))return;
        LevelRenderEvents.BEFORE_GIZMOS.register(ctx->{
            int m=mode;
            if(m<0)return;
            long now=System.nanoTime();
            if(lastFrame!=0&&now-phaseStart>1_000_000_000L)samples.add((now-lastFrame)/1e6);
            lastFrame=now;
            long start=System.nanoTime();
            if(m>0){
                try(var scope=ctx.levelRenderer().collectPerFrameRenderThreadGizmos()){
                    if(m==1)LegacyBlueprint.draw(old,now);
                    else Blueprint.draw(m==2?same:adaptive,now);
                }
            }
            if(now-phaseStart>1_000_000_000L)submitTimes.add((System.nanoTime()-start)/1e6);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            try{
                if(!mc.isGameLoadFinished()||mc.gui.overlay()!=null||phase==99)return;
                if(phase==0&&++ticks>20){
                    var g=new Guide();String json=Files.readString(Path.of("test-demo.json"));g.activate(json);
                    TemplateStore.shared().save(json,"Orman Çardağı","orman, ahşap");
                    TemplateStore.shared().save(Files.readString(Path.of("test-villa.json")),"Villa Mavi","modern, havuz");
                    g.openWorkshop();phase=1;ticks=0;
                }else if(phase==1&&++ticks>20){
                    click(mc,"Şablonlar");phase=2;ticks=0;
                }else if(phase==2&&++ticks>20){
                    shot(mc,"smooth-library.png");
                    var settings=new LevelSettings("Vulkan QA",GameType.CREATIVE,LevelSettings.DifficultySettings.DEFAULT,true,WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("VulkanQA",settings,new WorldOptions(1402L,false,false),WorldPresets::createNormalWorldDimensions,mc.gui.screen());
                    phase=3;ticks=0;
                }else if(phase==3&&mc.player!=null&&mc.level!=null&&++ticks>110){
                    mc.gui.setScreen(null);
                    mc.player.setYRot(0);mc.player.setXRot(7);
                    var cells=new ArrayList<Plan.Cell>();
                    for(int x=0;x<10;x++)for(int z=0;z<8;z++)cells.add(new Plan.Cell(x,z,Items.STONE));
                    var book=new Plan.Book("Vulkan QA",List.of(new Plan.Layer(new Plan.Step("Kat","",0,List.of()),cells,Map.of(Items.STONE,80))),Map.of(Items.STONE,80),10,8);
                    var tracker=new Tracker(book,mc.player.blockPosition().offset(-4,1,4),0);
                    tracker.scan(p->Blocks.AIR.defaultBlockState());
                    var eye=mc.player.getEyePosition();
                    old=new LegacyBlueprint().capture(tracker,eye,80);
                    same=new Blueprint().capture(tracker,eye,80,18);
                    adaptive=new Blueprint().capture(tracker,eye,40,18);
                    if(old.ghosts().size()!=80||same.ghosts().size()!=80||adaptive.ghosts().size()!=40)throw new AssertionError("Render sample");
                    phase=4;ticks=0;start(0);
                    System.out.println("VULKAN_RENDER_CHECK ready 80/80/40");
                }else if(phase==4&&mode>=0&&System.nanoTime()-phaseStart>4_500_000_000L){
                    int m=mode;mode=-1;
                    var sorted=new ArrayList<>(samples);sorted.sort(Double::compare);
                    double avg=samples.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
                    double submit=submitTimes.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
                    double p95=sorted.isEmpty()?Double.NaN:sorted.get(Math.min(sorted.size()-1,(int)(sorted.size()*.95)));
                    System.out.printf(Locale.ROOT,"VULKAN_SAMPLE %s frames=%d fps=%.2f p95_ms=%.2f submit_ms=%.4f%n",labels[m],samples.size(),1000/avg,p95,submit);
                    if(m==1||m==3){
                        // Capture a frame with the selected overlay still active.
                        mode=m;shot(mc,m==1?"legacy-ghosts.png":"smooth-ghosts.png");mode=-1;
                    }
                    if(m==3){System.out.println("VULKAN_RENDER_CHECK PASSED");phase=99;mc.stop();}
                    else start(m+1);
                }
            }catch(Throwable e){e.printStackTrace();System.out.println("VULKAN_RENDER_CHECK FAILED");phase=99;mode=-1;mc.stop();}
        });
    }
    private void start(int m){samples.clear();submitTimes.clear();lastFrame=0;phaseStart=System.nanoTime();mode=m;}
    private static void click(Minecraft mc,String s){
        var b=mc.gui.screen().children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(x->x.active&&x.getMessage().getString().equals(s)).findFirst().orElseThrow();
        b.onPress(null);
    }
    private static void shot(Minecraft mc,String name){
        Screenshot.grab(Path.of("").toAbsolutePath().toFile(),name,mc.gameRenderer.mainRenderTarget(),1,c->System.out.println("VULKAN_SCREEN "+name+" "+c.getString()));
    }
}
