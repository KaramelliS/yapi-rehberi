package tr.yapi;

import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;

public final class ReachWorldCheck implements ClientModInitializer {
    volatile int phase;
    int ticks;
    BlockPos base;
    volatile Blueprint.Frame preview;
    public void onInitializeClient(){
        var cwd=Path.of("").toAbsolutePath();
        if(!cwd.toString().startsWith("/tmp/prizma-test-")||!Path.of(System.getProperty("user.home")).equals(cwd)||!Files.exists(cwd.resolve("reach-world-test")))return;
        LevelRenderEvents.BEFORE_GIZMOS.register(ctx->{
            var f=preview;if(f==null)return;
            try(var scope=ctx.levelRenderer().collectPerFrameRenderThreadGizmos()){Blueprint.draw(f,System.nanoTime());}
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            try{
                if(phase==99||!mc.isGameLoadFinished()||mc.gui.overlay()!=null)return;
                if(phase==0&&++ticks>20){
                    phase=1;ticks=0;
                    var settings=new LevelSettings("Reach QA",GameType.CREATIVE,LevelSettings.DifficultySettings.DEFAULT,true,WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("ReachQA",settings,new WorldOptions(1402L,false,false),WorldPresets::createNormalWorldDimensions,mc.gui.screen());
                }else if(phase==1&&mc.player!=null&&mc.level!=null&&++ticks>90){
                    phase=2;ticks=0;mc.gui.setScreen(null);
                    base=mc.player.blockPosition().above(20);
                    var server=mc.getSingleplayerServer();
                    var dim=mc.level.dimension();var uid=mc.player.getUUID();
                    java.util.concurrent.CompletableFuture.runAsync(()->{
                        var w=server.getLevel(dim);var p=server.getPlayerList().getPlayer(uid);
                        for(int x=-7;x<=12;x++)for(int z=-6;z<=6;z++){
                            w.setBlock(base.offset(x,-1,z),Blocks.STONE.defaultBlockState(),3);
                            for(int y=0;y<=5;y++)w.setBlock(base.offset(x,y,z),Blocks.AIR.defaultBlockState(),3);
                        }
                        for(int z=-2;z<=2;z++)for(int y=0;y<=3;y++)w.setBlock(base.offset(3,y,z),Blocks.STONE.defaultBlockState(),3);
                        w.setBlock(base.offset(1,0,4),Blocks.STONE.defaultBlockState(),3);
                        w.setBlock(base.offset(-3,0,3),Blocks.STONE.defaultBlockState(),3);
                        w.setBlock(base.offset(0,0,-3),Blocks.DIRT.defaultBlockState(),3);
                        w.setBlock(base.offset(2,0,-1),Blocks.DIRT.defaultBlockState(),3);
                        w.setBlock(base.offset(2,0,1),Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING,Direction.SOUTH),3);
                        p.teleportTo(base.getX()+.5,base.getY(),base.getZ()+.5);
                    },server).thenRunAsync(()->{phase=3;ticks=0;},mc).exceptionally(e->{fail(mc,e);return null;});
                }else if(phase==3&&++ticks>55){
                    if(mc.player.position().distanceToSqr(Vec3.atBottomCenterOf(base))>1)throw new AssertionError("Test player not positioned: "+mc.player.position()+" "+base);
                    var stone=target(2,0,0,Items.STONE,Form.ANY);
                    var lower=target(1,0,-2,Items.OAK_SLAB,new Form(null,"bottom",null));
                    var upper=target(1,0,3,Items.OAK_SLAB,new Form(null,"top",null));
                    var stairs=target(-2,0,0,Items.OAK_STAIRS,new Form(Direction.WEST,"bottom",null));
                    var log=target(-2,0,3,Items.OAK_LOG,new Form(null,null,Direction.Axis.X));
                    require(mc,stone,Direction.UP);
                    require(mc,lower,Direction.UP);
                    require(mc,upper,Direction.NORTH);
                    require(mc,stairs,Direction.UP);
                    require(mc,log,Direction.EAST);
                    reject(mc,target(4,0,0,Items.STONE,Form.ANY),"wall");
                    reject(mc,target(0,3,-2,Items.STONE,Form.ANY),"floating");
                    reject(mc,target(10,0,0,Items.STONE,Form.ANY),"far");
                    reject(mc,target(0,0,0,Items.STONE,Form.ANY),"player collision");
                    reject(mc,target(-2,0,0,Items.OAK_STAIRS,new Form(Direction.EAST,"bottom",null)),"wrong stair facing");
                    var repair=SmartOrder.probe(mc.level,mc.player,target(0,0,-3,Items.STONE,Form.ANY),Tracker.State.WRONG);
                    if(repair==null||!repair.repair())throw new AssertionError("Repair probe");
                    var cells=List.of(new Plan.Cell(2,0,Items.STONE),new Plan.Cell(4,0,Items.STONE),new Plan.Cell(10,0,Items.STONE));
                    var plan=new Plan.Book("Reach QA",List.of(new Plan.Layer(new Plan.Step("Floor","",0,List.of()),cells,Map.of(Items.STONE,3))),Map.of(Items.STONE,3),11,1);
                    var tracker=new Tracker(plan,base,0);
                    tracker.scan(p->mc.level.isLoaded(p)?mc.level.getBlockState(p):null);
                    tracker.selection=SmartOrder.choose(tracker.pending,tracker.states,mc.player.getEyePosition(),new Vec3(1,0,0),Items.STONE,mc.player.blockInteractionRange(),null,0,true,t->SmartOrder.probe(mc.level,mc.player,t,tracker.states.get(t.pos())));
                    if(tracker.selection.active()==null||!tracker.selection.active().pos().equals(stone.pos())||tracker.selection.ready().size()!=1)throw new AssertionError("Real selection");
                    var feedbackCells=List.of(new Plan.Cell(2,1,Items.STONE),new Plan.Cell(2,0,Items.STONE),
                        new Plan.Cell(2,2,Items.OAK_STAIRS,new Form(Direction.NORTH,"bottom",null)),new Plan.Cell(4,1,Items.STONE));
                    // z offset -1 keeps all local coordinates nonnegative.
                    var feedback=new Tracker(new Plan.Book("Feedback QA",List.of(new Plan.Layer(new Plan.Step("Floor","",0,List.of()),feedbackCells,Map.of(Items.STONE,3,Items.OAK_STAIRS,1))),Map.of(Items.STONE,3,Items.OAK_STAIRS,1),5,3),base.north(),0);
                    feedback.scan(p->mc.level.isLoaded(p)?mc.level.getBlockState(p):null);
                    feedback.selection=SmartOrder.Selection.NONE;
                    if(feedback.materialErrors!=1||feedback.formErrors!=1)throw new AssertionError("Real diagnostics "+feedback.materialErrors+"/"+feedback.formErrors);
                    var passive=new Blueprint().captureLocal(feedback,mc.player.getEyePosition(),mc.player.blockInteractionRange(),1,18);
                    if(passive.next()!=null||passive.ghosts().stream().filter(g->Tracker.isError(g.state())).count()!=2)throw new AssertionError("Real no-target diagnostics");
                    var active=feedback.targets.stream().filter(t->t.pos().equals(stone.pos())).findFirst().orElseThrow();
                    feedback.selection=new SmartOrder.Selection(active,List.of(active),active,SmartOrder.probe(mc.level,mc.player,active,Tracker.State.EMPTY));
                    preview=new Blueprint().captureLocal(feedback,mc.player.getEyePosition(),mc.player.blockInteractionRange(),40,18);
                    System.out.println("FEEDBACK_WORLD red/orange diagnostics and passive preview passed");
                    mc.player.setYRot(-90);mc.player.setXRot(24);
                    phase=4;ticks=0;
                    System.out.println("REACH_WORLD placement faces, slabs, stairs, log, obstructed, floating, distant, collision and repair passed");
                }else if(phase==4&&++ticks>40){
                    Screenshot.grab(Path.of("").toAbsolutePath().toFile(),"feedback-target.png",mc.gameRenderer.mainRenderTarget(),1,c->System.out.println("REACH_WORLD screenshot "+c.getString()));
                    phase=5;ticks=0;
                }else if(phase==5&&++ticks>20){
                    System.out.println("REACH_WORLD PASSED");phase=99;mc.stop();
                }
            }catch(Throwable e){fail(mc,e);}
        });
    }
    private static void fail(Minecraft mc,Throwable e){e.printStackTrace();System.out.println("REACH_WORLD FAILED");mc.stop();}
    private Tracker.Target target(int x,int y,int z,net.minecraft.world.item.Item item,Form form){return new Tracker.Target(base.offset(x,y,z),item,0,form);}
    private static void require(Minecraft mc,Tracker.Target t,Direction face){
        var result=SmartOrder.probe(mc.level,mc.player,t,Tracker.State.EMPTY);
        if(result==null||result.face()!=face||!result.block().relative(result.face()).equals(t.pos()))
            throw new AssertionError("Placement "+t+" expected "+face+" got "+result);
        if(!mc.level.getBlockState(t.pos()).isAir())throw new AssertionError("Probe mutated world");
    }
    private static void reject(Minecraft mc,Tracker.Target t,String reason){
        if(SmartOrder.probe(mc.level,mc.player,t,Tracker.State.EMPTY)!=null)throw new AssertionError("Accepted "+reason+" "+t);
    }
}
