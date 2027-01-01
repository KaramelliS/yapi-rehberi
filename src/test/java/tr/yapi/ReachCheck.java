package tr.yapi;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.CuboidGizmo;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class ReachCheck {
    static void run(Plan.Book demo){
        BlockPos zero=new BlockPos(0,64,0);
        var eye=Vec3.atCenterOf(zero);
        var look=new Vec3(1,0,0);
        var near=new Tracker.Target(zero.east(2),Items.STONE,0,Form.ANY);
        var blocked=new Tracker.Target(zero.east(),Items.STONE,0,Form.ANY);
        var far=new Tracker.Target(zero.east(20),Items.STONE,0,Form.ANY);
        var options=List.of(blocked,far,near);
        var states=Map.of(near.pos(),Tracker.State.EMPTY,blocked.pos(),Tracker.State.EMPTY,far.pos(),Tracker.State.EMPTY);
        int[] probes={0};
        var selection=SmartOrder.choose(options,states,eye,look,Items.STONE,4.5,far,0,true,t->{
            probes[0]++;
            if(t.equals(far))throw new AssertionError("Out-of-reach cell was probed");
            return t.equals(near)?click(t):null;
        });
        if(selection.active()!=near||selection.ready().size()!=1||probes[0]!=2)throw new AssertionError("Strict nearest viable target");
        for(boolean smart:new boolean[]{true,false}){
            var unreachable=SmartOrder.choose(options,states,eye,look,Items.STONE,4.5,near,0,smart,t->null);
            if(unreachable.active()!=null||unreachable.click()!=null||unreachable.approach()!=blocked)throw new AssertionError("No fallback placement");
        }
        // Distances to the cell surface rather than to its center: exactly within reach.
        if(Math.abs(SmartOrder.distance(zero.east(5),eye)-4.5)>1e-8)throw new AssertionError("Surface reach");
        var tracker=new Tracker(demo,zero,0);
        tracker.scan(p->Blocks.AIR.defaultBlockState());
        var first=tracker.pending.getFirst();
        tracker.selection=SmartOrder.Selection.NONE;
        var preview=new Blueprint();
        var overview=preview.captureLocal(tracker,eye,4.5,80,18);
        if(overview.next()!=null||overview.ghosts().isEmpty()||overview.geometry().stream().anyMatch(g->((CuboidGizmo)g).style().hasStroke()))
            throw new AssertionError("Passive preview without a placement target");
        tracker.selection=new SmartOrder.Selection(first,List.of(first),first,click(first));
        var frame=preview.captureLocal(tracker,eye,4.5,80,18);
        int outlines=0;
        for(var shape:frame.geometry()){
            if(!(shape instanceof CuboidGizmo c))throw new AssertionError("Only local cuboids");
            var b=c.aabb();
            if(Math.floor(b.minX)!=Math.floor(b.maxX)||Math.floor(b.minY)!=Math.floor(b.maxY)||Math.floor(b.minZ)!=Math.floor(b.maxZ))throw new AssertionError("Marker exceeded cell");
            if(c.style().hasStroke())outlines++;
        }
        if(outlines!=1||frame.next()!=first)throw new AssertionError("One actionable marker");
        for(var item:List.of(Items.OAK_FENCE,Items.COBBLESTONE_WALL,Items.OAK_STAIRS,Items.OAK_SLAB,Items.OAK_LOG)){
            for(var b:Form.ANY.boxes((BlockItem)item))
                if(b.minX<0||b.minY<0||b.minZ<0||b.maxX>1||b.maxY>1||b.maxZ>1)throw new AssertionError("Unbounded "+item);
        }
        var direction=new Form(Direction.NORTH,"bottom",null);
        var baseCells=List.of(new Plan.Cell(0,0,Items.STONE),new Plan.Cell(2,0,Items.STONE));
        var upperCells=List.of(new Plan.Cell(1,0,Items.OAK_STAIRS,direction));
        var diagnostic=new Tracker(new Plan.Book("Feedback",List.of(
            new Plan.Layer(new Plan.Step("Base","",0,List.of()),baseCells,Map.of(Items.STONE,2)),
            new Plan.Layer(new Plan.Step("Upper","",2,List.of()),upperCells,Map.of(Items.OAK_STAIRS,1))),
            Map.of(Items.STONE,2,Items.OAK_STAIRS,1),3,1),zero,0);
        var stairsWrong=Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING,Direction.SOUTH);
        var stairsGood=stairsWrong.setValue(net.minecraft.world.level.block.StairBlock.FACING,Direction.NORTH);
        diagnostic.scan(p->p.equals(zero)?Blocks.DIRT.defaultBlockState():p.equals(zero.offset(1,2,0))?stairsWrong:Blocks.AIR.defaultBlockState());
        if(diagnostic.materialErrors!=1||diagnostic.formErrors!=1||diagnostic.issues.size()!=2)throw new AssertionError("All-layer errors");
        var errors=preview.captureLocal(diagnostic,eye,4.5,1,18);
        if(errors.next()!=null||errors.ghosts().stream().filter(g->Tracker.isError(g.state())).count()!=2||
            errors.ghosts().stream().filter(g->g.state()==Tracker.State.EMPTY).count()!=1)throw new AssertionError("Independent error budget");
        for(var g:errors.ghosts())if(Tracker.isError(g.state())){
            int color=g.state()==Tracker.State.WRONG?0xff4e59:0xffa34b;
            var b=new AABB(g.target().pos());
            if(g.rgb()!=color||errors.geometry().stream().map(x->(CuboidGizmo)x).noneMatch(c->c.style().hasStroke()&&(c.style().stroke()&0xffffff)==color&&c.aabb().minX<b.minX&&c.aabb().maxX>b.maxX))
                throw new AssertionError("Visible external error surface");
        }
        diagnostic.scan(p->p.equals(zero.offset(1,2,0))?stairsGood:Blocks.STONE.defaultBlockState());
        if(!diagnostic.complete()||diagnostic.materialErrors!=0||diagnostic.formErrors!=0||!diagnostic.issues.isEmpty()||diagnostic.flashes.size()!=3)
            throw new AssertionError("Errors clear and correct placements flash");
        System.out.println("FEEDBACK_CHECK PASSED: wrong material and orientation across layers, passive preview, error budget, visible outlines and correction");
        // The active floor's far end is outside the initial 4096 cell scan.
        var cells=new ArrayList<Plan.Cell>();
        for(int x=0;x<112;x++)for(int z=0;z<112;z++)cells.add(new Plan.Cell(x,z,Items.STONE));
        var floor=new Plan.Layer(new Plan.Step("floor","",0,List.of()),cells,Map.of(Items.STONE,cells.size()));
        var large=new Tracker(new Plan.Book("wide",List.of(floor),Map.of(Items.STONE,cells.size()),112,112),zero,0);
        large.refresh(p->Blocks.AIR.defaultBlockState());
        var corner=zero.offset(111,0,111);
        if(large.states.containsKey(corner))throw new AssertionError("Fixture already scanned");
        SmartOrder.extend(large,Vec3.atCenterOf(corner),4.5,p->Blocks.AIR.defaultBlockState(),false);
        if(!large.states.containsKey(corner)||large.pending.stream().noneMatch(t->t.pos().equals(corner)))throw new AssertionError("Local end was not sampled");
        System.out.println("REACH_CHECK PASSED: strict reach, occluded candidates, no fallback, one bounded marker, local large-floor sampling");
    }
    private static SmartOrder.Click click(Tracker.Target t){return new SmartOrder.Click(t.pos().below(),Direction.UP,Vec3.atBottomCenterOf(t.pos()),false);}
}
