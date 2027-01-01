package tr.yapi;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class WorkshopCheck {
    static void run(Plan.Book demo)throws Exception{
        Path temp=Files.createTempDirectory("yapi-workshop-check-");
        try{
            var ready=new TemplateStore(temp.resolve("ready"));
            ready.seed();ready.seed();
            if(ready.list().size()!=5)throw new AssertionError("Starter plans");
            ready.delete(ready.list().getFirst());ready.seed();
            if(ready.list().size()!=4)throw new AssertionError("Restored deleted starter");
            String original=Files.readString(Path.of("src/main/resources/demo.json"));
            String villa=Files.readString(Path.of("plans/villa.json"));
            TemplateStore store=new TemplateStore(temp.resolve("templates"));
            var a=store.save(original,"Çardak","orman, ev");
            var b=store.save(villa,"Villa","modern");
            if(store.list().size()!=2||a.meta().blocks()!=82||!TemplateStore.read(a.plan()).equals(original))throw new AssertionError("Save and load");
            a=store.edit(a,"Orman evi","doğa",true);
            if(!store.list().getFirst().meta().id().equals(a.meta().id())||!store.list().getFirst().meta().favorite())throw new AssertionError("Favorite and rename");
            var duplicate=store.save(TemplateStore.read(a.plan()),"Kopya",a.meta().tags());
            if(duplicate.meta().id().equals(a.meta().id())||store.list().size()!=3)throw new AssertionError("Copy");
            store.touch(b);store.delete(duplicate);
            if(store.list().size()!=2||!Files.exists(a.plan()))throw new AssertionError("Delete isolation");
            Path active=temp.resolve("active");
            TemplateStore.publish(active,original);TemplateStore.publish(active,villa);
            if(!Files.readString(active.resolve("active.json")).equals(villa))throw new AssertionError("Activate");
            try(var archive=Files.list(active.resolve("plans"))){
                Path saved=archive.findFirst().orElseThrow();
                if(!Files.readString(saved).equals(original))throw new AssertionError("Previous plan archive");
            }
            try{store.save("{}","bad","");throw new AssertionError("Invalid accepted");}catch(RuntimeException expected){}
            if(store.list().size()!=2)throw new AssertionError("Invalid changed library");
            if(TemplatePreview.make(demo).size()<10||TemplatePreview.make(Plan.read(villa)).size()<10)throw new AssertionError("Preview");
            var image=javax.imageio.ImageIO.read(Path.of("src/main/resources/assets/yapirehberi/textures/gui/workshop.png").toFile());
            if(image.getWidth()!=224||image.getHeight()!=16)throw new AssertionError("Workshop assets");
            for(int i=0;i<14;i++){
                boolean drawn=false;
                for(int x=i*16;x<i*16+16;x++)for(int y=0;y<16;y++)if((image.getRGB(x,y)>>>24)>0)drawn=true;
                if(!drawn)throw new AssertionError("Empty icon "+i);
            }
        } finally {
            try(var walk=Files.walk(temp)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
        BlockPos origin=new BlockPos(0,64,0);
        var layers=List.of(new Plan.Layer(new Plan.Step("Base","",0,List.of()),
            List.of(new Plan.Cell(10,0,Items.STONE)),Map.of(Items.STONE,1)),
            new Plan.Layer(new Plan.Step("Wall","",1,List.of()),
            List.of(new Plan.Cell(0,0,Items.STONE)),Map.of(Items.STONE,1)));
        var tracker=new Tracker(new Plan.Book("Regional",layers,Map.of(Items.STONE,2),11,1),origin,0);
        var blocks=new HashMap<BlockPos,BlockState>();
        blocks.put(origin,Blocks.STONE.defaultBlockState());
        var air=Blocks.AIR.defaultBlockState();
        java.util.function.Function<BlockPos,BlockState> read=p->blocks.getOrDefault(p,air);
        tracker.scan(read);
        Vec3 eye=Vec3.atCenterOf(origin.offset(-2,1,0));
        SmartOrder.extend(tracker,eye,4.5,read);
        if(tracker.pending.size()!=2)throw new AssertionError("Regional support");
        var next=SmartOrder.prioritize(tracker.pending,tracker.states,eye,new Vec3(1,0,0),Items.STONE,4.5,null,read,tracker.focus,t->true);
        if(next.layer()!=1||!next.pos().equals(origin.above()))throw new AssertionError("Nearest local supported target");
        if(new Blueprint().capture(tracker,eye,1).ghosts().size()!=1)throw new AssertionError("Minimal hologram");
        var ghostFrame=new Blueprint().capture(tracker,eye,40,18);
        for(var gizmo:ghostFrame.geometry()){
            if(!(gizmo instanceof net.minecraft.gizmos.CuboidGizmo cuboid))throw new AssertionError("Cached geometry");
            int alpha=cuboid.style().fill()>>>24;
            if(cuboid.style().hasFill()&&(alpha<=0||alpha>=128))throw new AssertionError("Translucent fill");
            if(!cuboid.style().hasFill()&&!cuboid.style().hasStroke())throw new AssertionError("Empty outline");
        }
        var cfg=new WorkshopSettings();
        if(cfg.ghostBudget(30)!=12||cfg.ghostBudget(120)!=40)throw new AssertionError("Adaptive budget");
        cfg.adaptive=false;if(cfg.ghostBudget(25)!=40)throw new AssertionError("Fixed budget");

        var a=new Tracker.Target(origin.offset(1,0,0),Items.STONE,0,Form.ANY);
        var b=new Tracker.Target(origin.offset(2,0,0),Items.STONE,0,Form.ANY);
        var states=Map.of(a.pos(),Tracker.State.EMPTY,b.pos(),Tracker.State.EMPTY);
        blocks.put(a.pos().below(),Blocks.STONE.defaultBlockState());
        blocks.put(b.pos().below(),Blocks.STONE.defaultBlockState());
        var pending=new ArrayList<>(List.of(a,b));
        next=SmartOrder.prioritize(pending,states,Vec3.atCenterOf(origin),new Vec3(1,0,0),Items.STONE,4.5,a,read,0,t->t==b);
        if(next!=b)throw new AssertionError("Visible target should win");
        var captureBlocks=new HashMap<BlockPos,BlockState>();
        captureBlocks.put(origin,Blocks.STONE.defaultBlockState());
        captureBlocks.put(origin.east(),Blocks.STONE.defaultBlockState());
        captureBlocks.put(origin.above(),Blocks.OAK_STAIRS.defaultBlockState()
            .setValue(net.minecraft.world.level.block.StairBlock.FACING,net.minecraft.core.Direction.WEST)
            .setValue(net.minecraft.world.level.block.StairBlock.HALF,net.minecraft.world.level.block.state.properties.Half.TOP));
        captureBlocks.put(origin.east().above(),Blocks.CHEST.defaultBlockState());
        var captured=WorldCapture.capture(origin.east().above(),origin,p->captureBlocks.getOrDefault(p,air));
        var capturedBook=Plan.read(captured.json());
        if(captured.blocks()!=3||captured.skipped()!=1||capturedBook.layers().size()!=2||
            capturedBook.layers().getFirst().step().areas().size()!=1||
            !"west".equals(capturedBook.layers().getLast().step().areas().getFirst().facing())||
            !"top".equals(capturedBook.layers().getLast().step().areas().getFirst().half()))
            throw new AssertionError("World capture orientation, compression, bounds, skipping");
        try{WorldCapture.capture(origin,origin.offset(64,0,0),p->air);throw new AssertionError("Capture size limit");}catch(IllegalArgumentException expected){}
        try{WorldCapture.capture(origin,origin,p->null);throw new AssertionError("Unloaded cells");}catch(IllegalArgumentException expected){}
        System.out.println("WORKSHOP_CHECK PASSED: save, rename, favorite, duplicate, delete, archive, previews, 14 sprites, regional targeting, visibility, ghost limit, bounded world capture");
    }
}
