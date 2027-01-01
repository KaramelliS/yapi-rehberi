package tr.yapi;

import java.util.*;
import java.util.function.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Manual-only planning. A target is actionable only after a reachable placement/repair probe. */
final class SmartOrder {
    record Click(BlockPos block,Direction face,Vec3 point,boolean repair) {
        String label(){
            if(repair)return "Bu bloğu düzelt";
            return switch(face){case UP->"Üst yüz";case DOWN->"Alt yüz";case NORTH->"Kuzey yüzü";case SOUTH->"Güney yüzü";case EAST->"Doğu yüzü";case WEST->"Batı yüzü";};
        }
    }
    record Selection(Tracker.Target active,List<Tracker.Target> ready,Tracker.Target approach,Click click) {
        static final Selection NONE=new Selection(null,List.of(),null,null);
    }
    private record Ranked(Tracker.Target target,double cost,double distance,int order){}
    private static final Comparator<Ranked> ORDER=Comparator.comparingDouble(Ranked::cost).thenComparingInt(Ranked::order);
    static final int PROBE_LIMIT=64;
    static boolean missing(Tracker.State s){return s==Tracker.State.EMPTY||s==Tracker.State.WRONG||s==Tracker.State.TURN;}
    private static boolean solid(BlockState b){return b!=null&&!b.canBeReplaced()&&b.getFluidState().isEmpty();}
    private static boolean support(BlockPos pos,Function<BlockPos,BlockState> read){
        for(var d:Direction.values())if(solid(read.apply(pos.relative(d))))return true;
        return false;
    }
    static double distance(BlockPos pos,Vec3 eye){
        double dx=Math.max(0,Math.max(pos.getX()-eye.x(),eye.x()-(pos.getX()+1.0)));
        double dy=Math.max(0,Math.max(pos.getY()-eye.y(),eye.y()-(pos.getY()+1.0)));
        double dz=Math.max(0,Math.max(pos.getZ()-eye.z(),eye.z()-(pos.getZ()+1.0)));
        return Math.sqrt(dx*dx+dy*dy+dz*dz);
    }
    static void extend(Tracker t,Vec3 eye,double reach,Function<BlockPos,BlockState> read){
        extend(t,eye,reach,read,true);
    }
    static void extend(Tracker t,Vec3 eye,double reach,Function<BlockPos,BlockState> read,boolean regional){
        // Diagnose every local plan cell, including earlier or future steps.
        // This restores immediate feedback for blocks placed out of sequence.
        var local=t.localTargets(eye,Math.min(8,reach+1.0));
        for(var cell:local)t.sample(cell,read);
        t.selectLayer();
        if(!regional||t.complete())return;
        int focus=t.focus,y=t.book.layers().get(focus).step().y();
        for(var cell:local){
            if(cell.layer()<=focus||cell.layer()>=focus+5)continue;
            int height=t.book.layers().get(cell.layer()).step().y();
            if(height<y||height>y+1)continue;
            var state=t.states.get(cell.pos());
            if(state==Tracker.State.WRONG||state==Tracker.State.TURN||state==Tracker.State.EMPTY&&support(cell.pos(),read))t.pending.add(cell);
        }
    }
    static Selection choose(List<Tracker.Target> pending,Map<BlockPos,Tracker.State> states,
            Vec3 eye,Vec3 look,Item held,double reach,Tracker.Target previous,int focus,boolean smart,
            Function<Tracker.Target,Click> probe){
        var best=new PriorityQueue<Ranked>(PROBE_LIMIT,ORDER.reversed());
        Tracker.Target approach=null;double nearest=Double.POSITIVE_INFINITY;
        int order=0;
        for(var t:pending){
            int at=order++;
            if(!missing(states.get(t.pos())))continue;
            double d=distance(t.pos(),eye);
            if(d<nearest){approach=t;nearest=d;}
            // Never use an out-of-reach target as a fallback placement.
            if(d>reach+.001)continue;
            double dx=t.pos().getX()+.5-eye.x(),dy=t.pos().getY()+.5-eye.y(),dz=t.pos().getZ()+.5-eye.z();
            double center=Math.sqrt(dx*dx+dy*dy+dz*dz);
            double cost=smart?d+Math.max(0,t.layer()-focus)*.9:at*.0001;
            if(smart){
                if(center>.001)cost+=.55*(1-(look.x()*dx+look.y()*dy+look.z()*dz)/center);
                if(t.item()==held)cost-=.35;
                if(previous!=null&&t.equals(previous))cost-=1.1;
                else if(previous!=null&&t.pos().distSqr(previous.pos())<=4)cost-=.25;
            }
            var rank=new Ranked(t,cost,d,at);
            if(best.size()<PROBE_LIMIT)best.add(rank);
            else if(ORDER.compare(rank,best.peek())<0){best.poll();best.add(rank);}
        }
        var ranked=new ArrayList<>(best);ranked.sort(ORDER);
        var ready=new ArrayList<Tracker.Target>(3);
        Click click=null;
        for(var r:ranked){
            Click hit=probe.apply(r.target());
            if(hit==null)continue;
            if(ready.isEmpty())click=hit;
            // Two alternative blocks must be in the same small working patch.
            if(ready.isEmpty()||ready.getFirst().pos().distSqr(r.target().pos())<=9)ready.add(r.target());
            if(ready.size()==3)break;
        }
        return new Selection(ready.isEmpty()?null:ready.getFirst(),List.copyOf(ready),approach,click);
    }
    // Kept for regression tests and callers which only need the strict target.
    static Tracker.Target prioritize(List<Tracker.Target> pending,Map<BlockPos,Tracker.State> states,
            Vec3 eye,Vec3 look,Item held,double reach,Tracker.Target previous,
            Function<BlockPos,BlockState> read,int focus,Predicate<Tracker.Target> visible){
        var chosen=choose(pending,states,eye,look,held,reach,previous,focus,true,
            t->visible.test(t)?new Click(t.pos(),Direction.UP,Vec3.atCenterOf(t.pos()),false):null);
        if(chosen.active()!=null){pending.remove(chosen.active());pending.addFirst(chosen.active());}
        return chosen.active();
    }
    static boolean visible(ClientLevel world,LocalPlayer player,Tracker.Target target,Tracker.State state){
        return probe(world,player,target,state)!=null;
    }
    /** Raycast to actual shape faces and simulate only vanilla placement state, not placement. */
    static Click probe(ClientLevel world,LocalPlayer player,Tracker.Target t,Tracker.State state){
        if(!missing(state)||!world.isLoaded(t.pos())||player.isSpectator())return null;
        Vec3 eye=player.getEyePosition();double reach=player.blockInteractionRange();
        if(distance(t.pos(),eye)>reach+.001)return null;
        var target=t.pos();var actual=world.getBlockState(target);
        if(state==Tracker.State.WRONG||state==Tracker.State.TURN){
            if(actual.isAir()||actual.getDestroySpeed(world,target)<0)return null;
            for(var part:actual.getShape(world,target).toAabbs()){
                for(var face:Direction.values()){
                    var hit=ray(world,player,eye,facePoint(part,target,face,.5),target,face,reach);
                    if(hit!=null)return new Click(target,face,hit.getLocation(),true);
                }
            }
            return null;
        }
        if(!(t.item() instanceof BlockItem item)||!actual.canBeReplaced())return null;
        var stack=item.getDefaultInstance();
        for(var d:Direction.values()){
            if(t.form().axis()!=null&&d.getAxis()!=t.form().axis())continue;
            // A lower slab/stair cannot be placed via the underside, or an upper
            // one via the top. Horizontal faces are tested at both heights.
            if("top".equals(t.form().half())&&d==Direction.DOWN||"bottom".equals(t.form().half())&&d==Direction.UP)continue;
            var neighbor=target.relative(d);
            if(!world.isLoaded(neighbor))continue;
            var block=world.getBlockState(neighbor);
            if(!solid(block))continue;
            var face=d.getOpposite();
            var parts=block.getShape(world,neighbor).toAabbs();
            for(int i=0;i<Math.min(parts.size(),4);i++){
                var part=parts.get(i);
                double[] heights=t.form().half()==null?new double[]{.5,.25,.75}:
                    "top".equals(t.form().half())?new double[]{.8,.55,.5}:new double[]{.2,.45,.5};
                for(double height:heights){
                    var hit=ray(world,player,eye,facePoint(part,neighbor,face,height),neighbor,face,reach);
                    if(hit==null)continue;
                    var ctx=item.updatePlacementContext(new AimContext(player,stack,hit,eye));
                    if(ctx==null||!ctx.getClickedPos().equals(target)||!ctx.canPlace())continue;
                    var placed=item.getBlock().getStateForPlacement(ctx);
                    if(placed==null||!t.form().matches(placed)||!placed.canSurvive(world,target))continue;
                    if(!world.isUnobstructed(placed,target,CollisionContext.of(player)))continue;
                    var shape=placed.getCollisionShape(world,target);
                    if(shape.toAabbs().stream().anyMatch(box->box.move(target).intersects(player.getBoundingBox())))continue;
                    return new Click(neighbor,face,hit.getLocation(),false);
                }
            }
        }
        return null;
    }
    private static Vec3 facePoint(AABB b,BlockPos pos,Direction f,double height){
        double cx=(b.minX+b.maxX)/2,cy=b.minY+(b.maxY-b.minY)*height,cz=(b.minZ+b.maxZ)/2;
        double eps=.002;
        switch(f){
            case EAST->cx=b.maxX-eps;case WEST->cx=b.minX+eps;
            case UP->cy=b.maxY-eps;case DOWN->cy=b.minY+eps;
            case SOUTH->cz=b.maxZ-eps;case NORTH->cz=b.minZ+eps;
        }
        return new Vec3(pos.getX()+cx,pos.getY()+cy,pos.getZ()+cz);
    }
    private static BlockHitResult ray(ClientLevel world,LocalPlayer player,Vec3 eye,Vec3 end,BlockPos pos,Direction face,double reach){
        if(eye.distanceToSqr(end)>(reach+.003)*(reach+.003))return null;
        var hit=world.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(pos)&&hit.getDirection()==face&&eye.distanceToSqr(hit.getLocation())<=reach*reach?hit:null;
    }
    /** Predict facing from the ray the player will actually aim along, not their
        current unrelated camera yaw. This context never mutates player or world. */
    private static final class AimContext extends BlockPlaceContext {
        final Vec3 aim;final float yaw;
        AimContext(LocalPlayer p,ItemStack stack,BlockHitResult hit,Vec3 eye){
            super(p,InteractionHand.MAIN_HAND,stack,hit);
            aim=hit.getLocation().subtract(eye);
            yaw=(float)Math.toDegrees(Math.atan2(-aim.x(),aim.z()));
        }
        @Override public Direction getHorizontalDirection(){return aim==null?super.getHorizontalDirection():Direction.fromYRot(yaw);}
        @Override public float getRotation(){return aim==null?super.getRotation():yaw;}
        private Direction[] ordered(){
            var dirs=Direction.values().clone();
            Arrays.sort(dirs,Comparator.comparingDouble((Direction d)->-(aim.x()*d.getStepX()+aim.y()*d.getStepY()+aim.z()*d.getStepZ())));
            return dirs;
        }
        @Override public Direction getNearestLookingDirection(){return aim==null?super.getNearestLookingDirection():ordered()[0];}
        @Override public Direction getNearestLookingVerticalDirection(){return aim==null?super.getNearestLookingVerticalDirection():aim.y()>0?Direction.UP:Direction.DOWN;}
        @Override public Direction[] getNearestLookingDirections(){
            if(aim==null)return super.getNearestLookingDirections();
            var dirs=ordered();
            if(!replacingClickedOnBlock()){
                var wanted=getClickedFace().getOpposite();
                for(int i=1;i<dirs.length;i++)if(dirs[i]==wanted){System.arraycopy(dirs,0,dirs,1,i);dirs[0]=wanted;break;}
            }
            return dirs;
        }
    }
}
