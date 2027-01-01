package tr.yapi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.*;
import java.util.*;

// Only immutable snapshots cross from the game tick to the render thread.
final class Blueprint {
    record Shape(Item item,Form form) {}
    record Ghost(Tracker.Target target,Tracker.State state,List<AABB> parts,int rgb) {}
    record Frame(List<Ghost> ghosts,List<Gizmo> geometry,List<Tracker.Flash> flashes,long reveal,Tracker.Target next) {}
    private final Map<Shape,List<AABB>> shapes=new HashMap<>();
    private static final int[] TINT={0x60dfd2,0x95bfff,0xe8af85,0xb49cff,0x94e695,0xe7b6dc};

    static int swatch(int i){return 0xff000000|TINT[i%TINT.length];}

    Frame capture(Tracker tracker,Vec3 eye) {return capture(tracker,eye,160);}
    Frame capture(Tracker tracker,Vec3 eye,int limit) {return capture(tracker,eye,limit,18);}
    Frame capture(Tracker tracker,Vec3 eye,int limit,int opacity) {
        // Unfiltered fixture/benchmark preview. The live guide uses captureLocal.
        var active=tracker.pending.isEmpty()?null:tracker.pending.getFirst();
        return build(tracker,eye,limit,opacity,tracker.pending,active,false);
    }
    private static final int WRONG_COLOR=0xff4e59,TURN_COLOR=0xffa34b,ACTIVE_COLOR=0xffcc59;
    private static final double PREVIEW_RANGE=24,ERROR_RANGE=32;

    Frame captureLocal(Tracker tracker,Vec3 eye,double reach,int limit,int opacity){
        var active=tracker.selection.active();
        var ordered=new LinkedHashSet<Tracker.Target>();
        // The action is still strict and reachable. Visual feedback is not.
        if(active!=null)ordered.add(active);
        ordered.addAll(tracker.selection.ready());
        // Restore a useful overview of the current step, even when no click is possible.
        var context=new ArrayList<Tracker.Target>();
        for(var target:tracker.pending){
            if(ordered.contains(target)||tracker.states.get(target.pos())!=Tracker.State.EMPTY)continue;
            if(SmartOrder.distance(target.pos(),eye)<=PREVIEW_RANGE)context.add(target);
        }
        context.sort(Comparator.comparingDouble(t->SmartOrder.distance(t.pos(),eye)));
        // Errors have their own small render budget; a minimal hologram must still
        // tell the player what is wrong.
        var errors=new ArrayList<Tracker.Target>();
        for(var target:tracker.issues.values())
            if(SmartOrder.distance(target.pos(),eye)<=ERROR_RANGE)errors.add(target);
        errors.sort(Comparator.comparingDouble(t->SmartOrder.distance(t.pos(),eye)));
        ordered.addAll(errors);
        ordered.addAll(context);
        return build(tracker,eye,limit,opacity,new ArrayList<>(ordered),active,true);
    }
    private Frame build(Tracker tracker,Vec3 eye,int limit,int opacity,List<Tracker.Target> ordered,Tracker.Target active,boolean local){
        var visible=new ArrayList<Ghost>();var geometry=new ArrayList<Gizmo>();
        int normalLimit=Math.max(1,Math.min(160,limit));
        int errorLimit=local?Math.min(16,Math.max(4,normalLimit/2)):normalLimit;
        int normals=0,errors=0;
        double alpha=Math.max(6,Math.min(45,opacity))/100.0;
        for(var t:ordered){
            if(t.pos().distToCenterSqr(eye)>48*48)continue;
            var state=tracker.states.get(t.pos());
            if(!SmartOrder.missing(state))continue;
            boolean error=Tracker.isError(state),current=t.equals(active);
            if(local){
                if(error&&!current&&errors>=errorLimit)continue;
                if(!error&&!current&&normals>=normalLimit)continue;
            }else if(visible.size()>=normalLimit)break;
            boolean helper=local&&tracker.selection.ready().contains(t)&&!current;
            if(error){
                errors++;
                int color=state==Tracker.State.WRONG?WRONG_COLOR:TURN_COLOR;
                // Do not put the error INSIDE the opaque wrong block, where depth
                // testing would hide it. A subpixel surface offset avoids z-fighting.
                var cell=new AABB(t.pos()).inflate(.004);
                var style=GizmoStyle.strokeAndFill(tint(color,.98),current?2.3f:1.8f,tint(color,Math.max(.16,alpha)));
                visible.add(new Ghost(t,state,List.of(new AABB(BlockPos.ZERO)),color));
                geometry.add(new CuboidGizmo(cell,style,false));
                continue;
            }
            normals++;
            var key=new Shape(t.item(),t.form());
            var boxes=shapes.computeIfAbsent(key,k->k.form.boxes((BlockItem)k.item));
            int index=0;
            for(var item:tracker.book.layers().get(t.layer()).counts().keySet()){if(item==t.item())break;index++;}
            int color=current?ACTIVE_COLOR:helper?0x93ded0:local?0x80b7e6:TINT[index%TINT.length];
            visible.add(new Ghost(t,state,boxes,color));
            double fill=current?Math.max(.28,Math.min(.42,alpha*1.7)):local&&!helper?alpha*.45:alpha;
            var style=GizmoStyle.fill(tint(color,fill));
            for(var shape:boxes){
                double gap=Math.min(.012,Math.min(shape.getYsize(),Math.min(shape.maxX-shape.minX,shape.maxZ-shape.minZ))*.08);
                geometry.add(new CuboidGizmo(shape.deflate(gap).move(t.pos()),style,false));
            }
            if(current)geometry.add(new CuboidGizmo(new AABB(t.pos()).deflate(.016),
                GizmoStyle.stroke(tint(color,1),2.6f),false));
        }
        if(local&&active!=null&&tracker.selection.click()!=null&&!tracker.selection.click().repair()){
            var p=tracker.selection.click().point();
            var b=active.pos();
            double r=.083;
            double x=Math.clamp(p.x(),b.getX()+r+.001,b.getX()+1-r-.001);
            double y=Math.clamp(p.y(),b.getY()+r+.001,b.getY()+1-r-.001);
            double z=Math.clamp(p.z(),b.getZ()+r+.001,b.getZ()+1-r-.001);
            geometry.add(new CuboidGizmo(new AABB(x-r,y-r,z-r,x+r,y+r,z+r),GizmoStyle.fill(0xffffde52),false));
        }
        return new Frame(List.copyOf(visible),List.copyOf(geometry),List.copyOf(tracker.flashes),tracker.revealed,active);
    }

    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
    private static int tint(int rgb,double opacity){return (int)(255*clamp(opacity))<<24|rgb;}
    static void draw(Frame scene,long now) {
        // The tick precomputes immutable shapes and styles. No per-frame box movement,
        // material lookup, reveal animation, or hundreds of secondary outlines.
        for(var gizmo:scene.geometry)Gizmos.addGizmo(gizmo);
        // Restore unmistakable green confirmation on the actual placed surface.
        // At most four recent placements, one cheap cuboid each, no floating arrows.
        for(int i=Math.max(0,scene.flashes.size()-4);i<scene.flashes.size();i++){
            var f=scene.flashes.get(i);
            double age=clamp((now-f.start())/550000000.0);
            if(age<1)Gizmos.cuboid(new AABB(f.pos()).inflate(.005),
                GizmoStyle.strokeAndFill(tint(0x75ffba,.9*(1-age)),1.5f,tint(0x75ffba,.18*(1-age))));
        }
    }
}
