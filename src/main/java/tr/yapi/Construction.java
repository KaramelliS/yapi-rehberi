package tr.yapi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
import java.util.function.*;

final class Construction {
    record Edit(BlockPos pos,BlockState before,BlockState after) {
        Edit reversed(){return new Edit(pos,after,before);}
    }
    record Survey(BlockPos min,BlockPos max,List<Edit> build,List<Edit> extra,
                  int matching,int collisions,int water,BlockPos protectedAt) {
        int removalCount(){return collisions+extra.size();}
        List<Edit> approved(boolean clear) {
            if(protectedAt!=null) throw new IllegalStateException("Korunan blok var: "+protectedAt.toShortString());
            if(!clear && collisions!=0) throw new IllegalStateException("Hedeflerde engel var. Temizlik onayı gerekli.");
            if(!clear) return build;
            var changes=new ArrayList<>(extra);
            changes.addAll(build);
            return List.copyOf(changes);
        }
    }

    static boolean protectedBlock(BlockState s) {
        return s.hasBlockEntity() || s.getDestroySpeed(EmptyBlockGetter.INSTANCE,BlockPos.ZERO)<0 ||
            s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.TNT) || s.is(Blocks.DIAMOND_BLOCK)
            || s.is(Blocks.NETHERITE_BLOCK) || s.is(Blocks.EMERALD_BLOCK) || s.is(Blocks.GOLD_BLOCK);
    }

    private static void addPool(Tracker t,Map<BlockPos,BlockState> goal) {
        var q=t.book.pool();
        if(q==null) return;
        var water=new LinkedHashSet<BlockPos>();
        for(int x=q.x();x<=q.x2();x++) for(int z=q.z();z<=q.z2();z++) {
            var pos=t.position(x,q.y(),z);
            if(goal.containsKey(pos)) throw new IllegalStateException("Havuzda plan çakışması var.");
            water.add(pos);
        }
        for(var pos:water) for(var dir:Direction.values()) {
            if(dir==Direction.UP) continue;
            var neighbour=pos.relative(dir);
            if(water.contains(neighbour)) continue;
            var wall=goal.get(neighbour);
            if(wall==null || !wall.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,neighbour))
                throw new IllegalStateException("Havuzun tabanı veya kenarı açık.");
        }
        for(var p:water) goal.put(p,Blocks.WATER.defaultBlockState());
    }

    static Survey inspect(Tracker t,Function<BlockPos,BlockState> read) {
        var goal=new LinkedHashMap<BlockPos,BlockState>();
        for(var target:t.targets) {
            var block=((BlockItem)target.item()).getBlock();
            var state=target.form().apply(block.defaultBlockState());
            if(protectedBlock(state)) throw new IllegalStateException("Hızlı kurulum desteklemiyor: "+target.pos().toShortString());
            goal.put(target.pos(),state);
        }
        addPool(t,goal);
        int ceiling=goal.keySet().stream().mapToInt(BlockPos::getY).max().orElseThrow();
        var other=t.position(t.book.width()-1,0,t.book.depth()-1);
        var min=new BlockPos(Math.min(other.getX(),t.origin.getX()),t.origin.getY(),Math.min(other.getZ(),t.origin.getZ()));
        var max=new BlockPos(Math.max(other.getX(),t.origin.getX()),ceiling,Math.max(other.getZ(),t.origin.getZ()));
        int matches=0,blocked=0,water=0;
        var build=new ArrayList<Edit>();
        var extra=new ArrayList<Edit>();
        BlockPos guard=null;
        for(var entry:goal.entrySet()) {
            var p=entry.getKey();
            var old=read.apply(p);
            var want=entry.getValue();
            if(old==want) {matches++;continue;}
            if(!old.isAir()) blocked++;
            if(want.is(Blocks.WATER)) water++;
            if(guard==null && protectedBlock(old)) guard=p;
            build.add(new Edit(p,old,want));
        }
        // Include the empty interior, but never the ground below the chosen origin.
        for(int y=max.getY();y>=min.getY();y--) for(int x=min.getX();x<=max.getX();x++)
            for(int z=min.getZ();z<=max.getZ();z++) {
                var p=new BlockPos(x,y,z);
                if(goal.containsKey(p)) continue;
                var old=read.apply(p);
                if(old.isAir()) continue;
                if(guard==null && protectedBlock(old)) guard=p;
                extra.add(new Edit(p,old,Blocks.AIR.defaultBlockState()));
            }
        return new Survey(min,max,List.copyOf(build),List.copyOf(extra),matches,blocked,water,guard);
    }

    // Only automatic source-water edits can produce this reversal. Keep every
    // other change guarded and snapshot the ice so a failed undo restores it.
    static List<Edit> forUndo(List<Edit> inverse,Function<BlockPos,BlockState> read) {
        var edits=new ArrayList<Edit>(inverse.size());
        for(var e:inverse) {
            if(e.before==Blocks.WATER.defaultBlockState() && read.apply(e.pos).is(Blocks.ICE))
                edits.add(new Edit(e.pos,Blocks.ICE.defaultBlockState(),e.after));
            else edits.add(e);
        }
        return edits;
    }

    // Re-check every old state before the first write, including on undo.
    static List<Edit> apply(List<Edit> edits,Function<BlockPos,BlockState> read,BiConsumer<BlockPos,BlockState> set) {
        for(var e:edits) if(read.apply(e.pos)!=e.before)
            throw new IllegalStateException("Alan değişti. Yeniden tara: "+e.pos.toShortString());
        var reverse=new ArrayList<Edit>(edits.size());
        try {
            for(var e:edits) {
                reverse.add(e.reversed());
                set.accept(e.pos,e.after);
                if(read.apply(e.pos)!=e.after) throw new IllegalStateException("Blok değişmedi: "+e.pos.toShortString());
            }
        } catch(RuntimeException ex) {
            boolean failed=false;
            for(var e:reverse.reversed()) {
                try {
                    if(read.apply(e.pos)!=e.after) set.accept(e.pos,e.after);
                    if(read.apply(e.pos)!=e.after) failed=true;
                } catch(RuntimeException ignored){failed=true;}
            }
            throw new IllegalStateException(failed?"Geri yükleme eksik. Alanı kontrol et.":"İşlem iptal edildi. Alan geri yüklendi.",ex);
        }
        return List.copyOf(reverse.reversed());
    }
}
