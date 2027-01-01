package tr.yapi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.*;
import java.util.*;

// Only immutable snapshots cross from the game tick to the render thread.
final class LegacyBlueprint {
    record Shape(Item item,Form form) {}
    record Ghost(Tracker.Target target,Tracker.State state,List<AABB> parts,int rgb) {}
    record Frame(List<Ghost> ghosts,List<Tracker.Flash> flashes,long reveal,Tracker.Target next) {}
    private final Map<Shape,List<AABB>> shapes=new HashMap<>();
    private static final int[] TINT={0x60dfd2,0x95bfff,0xe8af85,0xb49cff,0x94e695,0xe7b6dc};

    static int swatch(int i){return 0xff000000|TINT[i%TINT.length];}

    Frame capture(Tracker tracker,Vec3 eye) {return capture(tracker,eye,160);}
    Frame capture(Tracker tracker,Vec3 eye,int limit) {
        var visible=new ArrayList<Ghost>();
        for(var t:tracker.pending) {
            if(t.pos().distToCenterSqr(eye)>48*48) continue;
            var key=new Shape(t.item(),t.form());
            var boxes=shapes.computeIfAbsent(key,k->k.form.boxes((BlockItem)k.item));
            int index=0;
            for(var item:tracker.book.layers().get(t.layer()).counts().keySet()) {
                if(item==t.item()) break;
                index++;
            }
            var state=tracker.states.get(t.pos());
            int color=switch(state) {
                case WRONG -> 0xff6369;
                case TURN -> 0xff9257;
                default -> t==tracker.pending.getFirst()?0xffcc59:TINT[index%TINT.length];
            };
            visible.add(new Ghost(t,state,boxes,color));
            if(visible.size()>=Math.max(1,Math.min(160,limit))) break;
        }
        return new Frame(List.copyOf(visible),List.copyOf(tracker.flashes),tracker.revealed,tracker.pending.isEmpty()?null:tracker.pending.getFirst());
    }

    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
    private static int tint(int rgb,double opacity){return (int)(255*clamp(opacity))<<24|rgb;}
    static void draw(Frame scene,long now) {
        double time=(now-scene.reveal)*1e-9;
        double pulse=0.5+0.5*Math.sin(time*4.3);
        int index=0;
        for(var ghost:scene.ghosts) {
            var t=ghost.target;
            boolean current=t==scene.next;
            boolean bad=ghost.state==Tracker.State.TURN || ghost.state==Tracker.State.WRONG;
            double rise=clamp((time-Math.min(index++,36)*0.008)/0.30);
            double fade=current?1:0.16+0.84*rise;
            double lift=current || bad?0:0.12*Math.pow(1-rise,3);
            int rgb=ghost.rgb;
            var style=GizmoStyle.strokeAndFill(tint(rgb,current?1:bad?0.98:0.70*fade),current?2.6f:bad?2f:1.1f,
                tint(rgb,current?0.20+pulse*0.14:bad?0.24:0.105*fade));
            for(var shape:ghost.parts) {
                double gap=bad?-0.008:Math.min(0.019,Math.min(shape.getYsize(),Math.min(shape.maxX-shape.minX,shape.maxZ-shape.minZ))*0.12);
                var box=shape.deflate(gap).move(t.pos()).move(0,lift,0);
                Gizmos.cuboid(box,style);
            }
            var dir=t.form().facing();
            if(dir!=null && (current || bad || index<=20)) {
                double dy="top".equals(t.form().half())?0:0.40;
                var mid=Vec3.atBottomCenterOf(t.pos());
                double dx=dir.getStepX()*0.4,dz=dir.getStepZ()*0.4;
                Gizmos.arrow(mid.add(-dx,1.09-dy, -dz),mid.add(dx,1.09,dz),bad?0xffffa23e:0xfffff3c4,current?3f:1.6f);
            }
            if(t.form().axis()!=null && (current || bad || index<=12)) {
                // Concentric end-grain marks distinguish the ends from the sides.
                var base=Vec3.atCenterOf(t.pos());
                var axis=t.form().axis();
                for(int sign=-1;sign<=1;sign+=2) {
                    double d=sign*0.515;
                    Vec3 cap=switch(axis) {
                        case X -> base.add(d,0,0);
                        case Y -> base.add(0,d,0);
                        case Z -> base.add(0,0,d);
                    };
                    var plane=switch(axis) {
                        case X -> CircleGizmo.Plane.YZ;
                        case Y -> CircleGizmo.Plane.XZ;
                        case Z -> CircleGizmo.Plane.XY;
                    };
                    Gizmos.circle(cap,0.21f,plane,GizmoStyle.stroke(tint(rgb,0.82),1.5f));
                    if(current) Gizmos.circle(cap,0.11f,plane,GizmoStyle.stroke(tint(rgb,0.95),1.5f));
                }
            }
            if(current) indicator(t.pos(),dir,rgb,pulse);
        }
        for(var flash:scene.flashes) {
            double age=clamp((now-flash.start())/550000000.0);
            if(age>=1) continue;
            double ease=1-Math.pow(1-age,3);
            Gizmos.cuboid(new AABB(flash.pos()).inflate(0.012+ease*0.055),
                GizmoStyle.strokeAndFill(tint(0x75ffba,1-age),2f,tint(0x68ffc5,0.26*(1-age))));
            Gizmos.circle(Vec3.atBottomCenterOf(flash.pos()).add(0,1.01+0.33*ease,0),
                (float)(0.12+0.48*ease),CircleGizmo.Plane.XZ,GizmoStyle.stroke(tint(0xbaffd5,1-age),2f));
        }
    }

    private static void indicator(BlockPos pos,Direction dir,int rgb,double pulse) {
        Vec3 c=Vec3.atBottomCenterOf(pos).add(0,dir==null?1.03:1.16,0);
        Gizmos.circle(c,(float)(0.30+pulse*0.085),CircleGizmo.Plane.XZ,GizmoStyle.stroke(tint(rgb,0.72+0.25*pulse),2f));
        double offset=0.08+0.14*pulse;
        Gizmos.arrow(c.add(0,offset+0.57,0),c.add(0,offset,0),tint(rgb,1),3.2f);
    }
}
