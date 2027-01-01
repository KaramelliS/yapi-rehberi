package tr.yapi;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
import java.util.function.Function;

final class Tracker {
    enum State { EMPTY, CORRECT, WRONG, TURN, UNKNOWN }
    record Target(BlockPos pos, Item item, int layer, Form form) {}
    record Flash(BlockPos pos,long start) {}
    final Deque<Flash> flashes=new ArrayDeque<>();
    long revealed=System.nanoTime();
    final Plan.Book book;
    final BlockPos origin;
    final int rotation;
    final List<Target> targets=new ArrayList<>();
    final Map<Item,Integer> placed=new HashMap<>();
    final List<Target> pending=new ArrayList<>();
    final Map<BlockPos,State> states=new HashMap<>();
    // Diagnostics are independent of the selected placement and current layer.
    final Map<BlockPos,Target> issues=new HashMap<>();
    Target lastCorrect;
    int materialErrors,formErrors;
    static boolean isError(State state){return state==State.WRONG||state==State.TURN;}
    private record Region(int x,int y,int z){}
    private final Map<Region,List<Target>> spatial=new HashMap<>();
    SmartOrder.Selection selection=SmartOrder.Selection.NONE;
    private static Region region(BlockPos p){return new Region(p.getX()>>3,p.getY()>>3,p.getZ()>>3);}
    List<Target> localTargets(Vec3 eye,double radius){
        var result=new ArrayList<Target>();
        int minX=(int)Math.floor(eye.x()-radius)>>3,maxX=(int)Math.floor(eye.x()+radius)>>3;
        int minY=(int)Math.floor(eye.y()-radius)>>3,maxY=(int)Math.floor(eye.y()+radius)>>3;
        int minZ=(int)Math.floor(eye.z()-radius)>>3,maxZ=(int)Math.floor(eye.z()+radius)>>3;
        for(int x=minX;x<=maxX;x++)for(int y=minY;y<=maxY;y++)for(int z=minZ;z<=maxZ;z++){
            var cells=spatial.get(new Region(x,y,z));
            if(cells==null)continue;
            for(var cell:cells)if(SmartOrder.distance(cell.pos(),eye)<=radius)result.add(cell);
        }
        return result;
    }
    String navigation(Vec3 eye,double reach){
        if(complete())return "Yapı tamamlandı!";
        var a=selection.approach();
        if(a==null)return "Yapı alanı taranıyor";
        double d=SmartOrder.distance(a.pos(),eye);
        if(d<=reach)return "Yakında uygun yüz yok · Konumunu değiştir";
        return "Yaklaş: "+a.pos().toShortString()+" · "+(int)Math.ceil(d)+" m";
    }
    final int[] layerTotals,starts;
    private int cursor,activeCursor,activeFocus=-1;
    int focus,done,unknown,wrong;
    boolean hidden;

    Tracker(Plan.Book book,BlockPos origin,int rotation) {
        this.book=book;
        layerTotals=new int[book.layers().size()];
        starts=new int[layerTotals.length+1];
        this.origin=origin;
        this.rotation=rotation%4;
        for(int i=0;i<book.layers().size();i++) {
            starts[i]=targets.size();
            var layer=book.layers().get(i);
            for(var cell:layer.cells()) targets.add(new Target(position(cell,layer.step().y()),cell.item(),i,cell.form().rotate(this.rotation)));
        }
        starts[layerTotals.length]=targets.size();
        for(var t:targets)spatial.computeIfAbsent(region(t.pos()),k->new ArrayList<>()).add(t);
    }

    BlockPos position(Plan.Cell c,int y) {
        return position(c.x(),y,c.z());
    }

    BlockPos position(int x,int y,int z) {
        return switch(rotation) {
            case 1 -> origin.offset(-z,y,x);
            case 2 -> origin.offset(-x,y,-z);
            case 3 -> origin.offset(z,y,-x);
            default -> origin.offset(x,y,z);
        };
    }

    void sample(Target t,Function<BlockPos,BlockState> read) {
        BlockState block=read.apply(t.pos);
        State state=block==null?State.UNKNOWN:block.getBlock().asItem()==t.item?(t.form.matches(block)?State.CORRECT:State.TURN):
            block.canBeReplaced()?State.EMPTY:State.WRONG;
        State old=states.put(t.pos,state);
        if(old==state) return;
        if(t.equals(lastCorrect))lastCorrect=null;
        if(old==State.WRONG)materialErrors--;
        if(old==State.TURN)formErrors--;
        if(state==State.WRONG)materialErrors++;
        if(state==State.TURN)formErrors++;
        if(isError(state))issues.put(t.pos,t);
        else if(isError(old))issues.remove(t.pos);
        if(state==State.CORRECT && old!=null && old!=State.UNKNOWN && !hidden) {
            lastCorrect=t;
            if(flashes.size()>=10) flashes.removeFirst();
            flashes.addLast(new Flash(t.pos,System.nanoTime()));
        }
        if(old==State.UNKNOWN) unknown--;
        if(state==State.UNKNOWN) unknown++;
        int delta=(state==State.CORRECT?1:0)-(old==State.CORRECT?1:0);
        if(delta!=0) {
            done+=delta;
            layerTotals[t.layer]+=delta;
            if(placed.merge(t.item,delta,Integer::sum)==0) placed.remove(t.item);
        }
    }

    void scan(Function<BlockPos,BlockState> read) {
        for(var target:targets) sample(target,read);
        selectLayer();
    }

    // Refresh active cells first. Bound the work on all other floors.
    void refresh(Function<BlockPos,BlockState> read) {
        if(targets.size()<=1024) {scan(read);return;}
        int start=starts[focus], end=focus==layerTotals.length?start:starts[focus+1];
        int activeSize=end-start;
        if(activeFocus!=focus){activeFocus=focus;activeCursor=0;}
        // Large initial scans and giant floors are amortized across refreshes.
        if(activeSize>0){
            for(int i=0;i<Math.min(4096,activeSize);i++){
                sample(targets.get(start+activeCursor),read);
                activeCursor=(activeCursor+1)%activeSize;
            }
        }
        for(int n=0;n<1024;n++) {
            if(cursor<start || cursor>=end) sample(targets.get(cursor),read);
            cursor=(cursor+1)%targets.size();
        }
        selectLayer();
    }

    void selectLayer() {
        long now=System.nanoTime();
        while(!flashes.isEmpty() && now-flashes.getFirst().start()>550_000_000L) flashes.removeFirst();
        int previous=focus;
        pending.clear();
        wrong=0;
        focus=0;
        while(focus<layerTotals.length && layerTotals[focus]==starts[focus+1]-starts[focus]) focus++;
        if(previous!=focus) revealed=now;
        if(complete()) return;
        for(int i=starts[focus];i<starts[focus+1];i++) {
            Target t=targets.get(i);
            State state=states.get(t.pos);
            if(state==null || state==State.CORRECT || state==State.UNKNOWN) continue;
            pending.add(t);
            if(state==State.WRONG || state==State.TURN) wrong++;
        }
    }

    boolean complete(){return done==targets.size();}
    String direction(){return List.of("Kuzey","Doğu","Güney","Batı").get(rotation);}
}
