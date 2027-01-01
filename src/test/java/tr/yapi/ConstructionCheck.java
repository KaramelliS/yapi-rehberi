package tr.yapi;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
import java.util.function.Function;

final class ConstructionCheck {
    static void rejected(Runnable r) {
        try {r.run();} catch(IllegalStateException expected) {return;}
        throw new AssertionError("Expected rejection");
    }
    static void run(Plan.Book villa) {
        var air=Blocks.AIR.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();
        for(int rot=0;rot<4;rot++) {
            var t=new Tracker(villa,new BlockPos(-6,65,9),rot);
            Map<BlockPos,BlockState> world=new HashMap<>();
            Function<BlockPos,BlockState> read=p->world.getOrDefault(p,air);
            var empty=Construction.inspect(t,read);
            if(empty.water()!=44 || empty.build().size()!=1503 || empty.removalCount()!=0) throw new AssertionError("Pool");
            var interior=t.position(8,3,6);
            var outside=t.position(-1,1,1);
            var ground=t.origin.below();
            world.put(outside,dirt);world.put(ground,dirt);
            world.put(interior,Blocks.CHEST.defaultBlockState());
            var protectedSurvey=Construction.inspect(t,read);
            rejected(()->protectedSurvey.approved(true));
            world.put(interior,dirt);
            var retain=Construction.inspect(t,read);
            if(retain.approved(false).size()!=1503 || retain.approved(true).size()!=1504) throw new AssertionError("Optional cleanup");
            world.put(t.origin,dirt);
            var site=Construction.inspect(t,read);
            rejected(()->site.approved(false));
            if(site.collisions()!=1 || site.removalCount()!=2) throw new AssertionError("Counts");
            var original=new HashMap<>(world);
            var edits=site.approved(true);
            world.put(t.origin,Blocks.OAK_LOG.defaultBlockState());
            rejected(()->Construction.apply(edits,read,world::put));
            if(world.size()!=4 || read.apply(interior)!=dirt) throw new AssertionError("Stale writes");
            world.put(t.origin,dirt);
            int[] n={0};
            rejected(()->Construction.apply(edits,read,(p,s)->{
                if(++n[0]==110) throw new IllegalStateException();
                world.put(p,s);
            }));
            for(var e:edits) if(read.apply(e.pos())!=e.before()) throw new AssertionError("Rollback");
            var inverse=Construction.apply(edits,read,world::put);
            t.scan(read);
            if(!t.complete() || !read.apply(interior).isAir() || read.apply(ground)!=dirt || read.apply(outside)!=dirt)
                throw new AssertionError("Build boundaries");
            if(!Construction.inspect(t,read).build().isEmpty()) throw new AssertionError("Repeat build");
            world.put(t.origin,dirt);
            rejected(()->Construction.apply(inverse,read,world::put));
            world.put(t.origin,site.build().getFirst().after());
            var pool=t.position(5,1,14);
            world.put(pool,Blocks.PACKED_ICE.defaultBlockState());
            rejected(()->Construction.apply(Construction.forUndo(inverse,read),read,world::put));
            world.put(pool,Blocks.ICE.defaultBlockState());
            Construction.apply(Construction.forUndo(inverse,read),read,world::put);
            world.values().removeIf(BlockState::isAir);
            if(!world.equals(original)) throw new AssertionError("Undo");
        }
        System.out.println("4 rotations: 1503 placements, protected blocks, optional cleaning, stale changes, rollback and undo passed.");
    }
}
