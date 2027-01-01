package tr.yapi;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.world.level.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.Minecraft;
import java.nio.file.*;

// Only loaded by a separate test jar in an isolated temporary game directory.
public class WorldCheck implements ClientModInitializer {
    int phase,ticks;
    final Builder builder=new Builder();
    Tracker tracker;
    final AutoHand hand=new AutoHand();
    final Tracker.Target stone=new Tracker.Target(BlockPos.ZERO,Items.STONE,0,Form.ANY);
    final Tracker.Target glass=new Tracker.Target(BlockPos.ZERO.above(),Items.GLASS,0,Form.ANY);
    final Tracker.Target log=new Tracker.Target(BlockPos.ZERO.below(),Items.OAK_LOG,0,Form.ANY);
    public void onInitializeClient() {
        if(!Files.isRegularFile(Path.of("test-villa.json")) || !Path.of("").toAbsolutePath().toString().startsWith("/tmp/prizma-test-")) return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            try {
                if(phase==0 && mc.isGameLoadFinished() && mc.gui.screen()!=null && mc.gui.overlay()==null && ++ticks>25) {
                    phase=1;ticks=0;
                    System.out.println("WORLD_CHECK creating");
                    var settings=new LevelSettings("Build test",GameType.CREATIVE,LevelSettings.DifficultySettings.DEFAULT,true,WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("BuildTest",settings,new WorldOptions(1402L,false,false),WorldPresets::createNormalWorldDimensions,mc.gui.screen());
                } else if(phase==1 && mc.player!=null && mc.level!=null && ++ticks>90) {
                    phase=2;
                    var book=Plan.read(Files.readString(Path.of("test-villa.json")));
                    var anchor=mc.player.blockPosition().offset(8,36,0);
                    tracker=new Tracker(book,anchor,1);
                    mc.gui.setScreen(new GuideScreen(book,-1,n->{},tracker,builder));
                    System.out.println("WORLD_CHECK in world "+mc.player.gameMode()+" "+anchor);
                    var server=mc.getSingleplayerServer();
                    var levelKey=mc.level.dimension();
                    java.util.concurrent.CompletableFuture.runAsync(()->{
                        var world=server.getLevel(levelKey);
                        if(!world.isLoaded(anchor) || !world.getBlockState(anchor).isAir()) throw new IllegalStateException("Test origin unavailable");
                        world.setBlock(anchor,Blocks.DIRT.defaultBlockState(),2);
                    },server).thenRunAsync(()->{phase=8;ticks=0;},mc).exceptionally(e->{failed(e);return null;});
                } else if(phase==8 && ++ticks>15) {
                    click(mc,"Hızlı kur [K]");
                    phase=9;ticks=0;
                } else if(phase==9 && ++ticks>18) {
                    click(mc,"Alanı temizle…");
                    click(mc,"Vazgeç");
                    phase=10;ticks=0;
                } else if(phase==10 && ++ticks>18) {
                    if(!mc.level.getBlockState(tracker.origin).is(Blocks.DIRT)) throw new AssertionError("Unexpected clean");
                    click(mc,"Alanı temizle…");
                    click(mc,"Temizle ve kur");
                    phase=3;ticks=0;
                } else if(phase==3 && ++ticks>50) {
                    phase=4;
                    tracker.scan(p->mc.level.getBlockState(p));
                    int sources=0;
                    for(int x=2;x<=12;x++) for(int z=14;z<=17;z++) {
                        var state=mc.level.getBlockState(tracker.position(x,1,z));
                        if(state.is(Blocks.WATER) || state.is(Blocks.ICE)) sources++;
                    }
                    if(!tracker.complete() || sources!=44)
                        throw new IllegalStateException("Client missing targets: "+tracker.done);
                    System.out.println("WORLD_CHECK "+tracker.done+" blocks verified, water verified");
                    phase=11;ticks=0;
                    var server=mc.getSingleplayerServer();
                    var key=mc.level.dimension();
                    java.util.concurrent.CompletableFuture.runAsync(()->server.getLevel(key).setBlock(tracker.position(5,1,14),Blocks.ICE.defaultBlockState(),2),server)
                        .thenRunAsync(()->{phase=12;ticks=0;},mc);
                } else if(phase==12 && ++ticks>8) {
                    if(!mc.level.getBlockState(tracker.position(5,1,14)).is(Blocks.ICE)) throw new AssertionError("Test ice expected");
                    click(mc,"Son işlemi geri al");
                    click(mc,"Geri almayı onayla");
                    phase=5;ticks=0;
                } else if(phase==5 && ++ticks>40) {
                    var screen=(BuildScreen)mc.gui.screen();
                    if(ticks%20==1) System.out.println("WORLD_CHECK "+screen.status()+" "+mc.level.getBlockState(tracker.origin)+" "+mc.level.getBlockState(tracker.position(3,1,15)));
                    if(ticks<200 && (builder.undoName()!=null || !mc.level.getBlockState(tracker.origin).is(Blocks.DIRT) || !mc.level.getBlockState(tracker.position(3,1,15)).isAir())) return;
                    phase=6;
                    if(!mc.level.getBlockState(tracker.origin).is(Blocks.DIRT) || !mc.level.getBlockState(tracker.position(3,1,15)).isAir())
                        throw new IllegalStateException("Undo not synced: "+screen.status());
                    if(!mc.level.getBlockState(tracker.position(5,1,14)).isAir()) throw new AssertionError("Frozen pool undo");
                    var id=mc.player.getUUID();
                    var server=mc.getSingleplayerServer();
                    java.util.concurrent.CompletableFuture.runAsync(()->{
                        var player=server.getPlayerList().getPlayer(id);
                        var inv=player.getInventory();
                        for(int i=0;i<36;i++) inv.setItem(i,Items.DIAMOND.getDefaultInstance());
                        inv.setItem(4,Items.STONE.getDefaultInstance().copyWithCount(3));
                        inv.setItem(27,Items.GLASS.getDefaultInstance().copyWithCount(17));
                        inv.setItem(Inventory.SLOT_OFFHAND,Items.OAK_LOG.getDefaultInstance().copyWithCount(7));
                        player.inventoryMenu.broadcastChanges();
                    },server).thenRunAsync(()->{mc.gui.setScreen(null);ticks=0;phase=13;},mc);
                } else if(phase==13 && ++ticks>15) {
                    Inventory inv=mc.player.getInventory();
                    if(inv.getItem(27).getItem()!=Items.GLASS) throw new AssertionError("No inventory");
                    inv.setSelectedSlot(0);
                    hand.update(mc,stone,Tracker.State.EMPTY);
                    if(inv.getSelectedSlot()!=4) throw new AssertionError("Hotbar: "+hand.status());
                    inv.setSelectedSlot(2);
                    hand.update(mc,stone,Tracker.State.EMPTY);
                    if(inv.getSelectedSlot()!=2) throw new AssertionError("Manual override");
                    hand.update(mc,glass,Tracker.State.EMPTY);
                    if(inv.getSelectedItem().getCount()!=17 || inv.getItem(27).getItem()!=Items.DIAMOND)
                        throw new AssertionError("Local swap: "+hand.status());
                    phase=14;ticks=0;
                } else if(phase==14 && ++ticks>16) {
                    var server=mc.getSingleplayerServer();
                    var id=mc.player.getUUID();
                    phase=15;
                    java.util.concurrent.CompletableFuture.runAsync(()->{
                        var inv=server.getPlayerList().getPlayer(id).getInventory();
                        if(inv.getSelectedSlot()!=2 || inv.getSelectedItem().getItem()!=Items.GLASS || inv.getSelectedItem().getCount()!=17 ||
                           inv.getItem(27).getItem()!=Items.DIAMOND || inv.countItem(Items.DIAMOND)!=34)
                            throw new AssertionError("Server inventory swap");
                    },server).thenRunAsync(()->{
                        System.out.println("WORLD_CHECK full inventory swap and manual choice passed");
                        hand.update(mc,log,Tracker.State.EMPTY);
                        ticks=0;phase=16;
                    },mc).exceptionally(e->{failed(e);return null;});
                } else if(phase==16 && ++ticks>15) {
                    var server=mc.getSingleplayerServer();
                    var id=mc.player.getUUID();
                    phase=17;
                    java.util.concurrent.CompletableFuture.runAsync(()->{
                        var inv=server.getPlayerList().getPlayer(id).getInventory();
                        if(inv.getSelectedItem().getItem()!=Items.OAK_LOG || inv.getSelectedItem().getCount()!=7 ||
                           inv.getItem(Inventory.SLOT_OFFHAND).getItem()!=Items.GLASS || inv.countItem(Items.DIAMOND)!=34)
                            throw new AssertionError("Offhand swap");
                    },server).thenRunAsync(()->{
                        System.out.println("WORLD_CHECK offhand swap passed");
                        System.out.println("WORLD_CHECK PASSED");
                        mc.stop();
                    },mc).exceptionally(e->{failed(e);return null;});
                }
            } catch(Throwable t) {failed(t);}
        });
    }
    void click(Minecraft mc,String label) {
        var b=mc.gui.screen().children().stream().filter(c->c instanceof Button button && button.getMessage().getString().equals(label))
            .findFirst().orElseThrow(()->new AssertionError("Missing button "+label));
        System.out.println("WORLD_CHECK action "+label);
        ((Button)b).onPress(null);
    }
    void failed(Throwable error) {
        phase=7;error.printStackTrace();System.out.println("WORLD_CHECK FAILED");
        Minecraft.getInstance().stop();
    }
}
