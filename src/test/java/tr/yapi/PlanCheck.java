package tr.yapi;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import java.nio.file.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.gizmos.*;
import java.util.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;

public class PlanCheck {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(net.minecraft.data.registries.VanillaRegistries.createWorldLookup()).forEach(c->c.apply());
        var estate=Plan.read(Files.readString(Path.of("plans/kuzgun.json")));
        for(int rotation=0;rotation<4;rotation++){
            var guide=new Tracker(estate,new BlockPos(0,64,0),rotation);
            var survey=Construction.inspect(guide,pos->Blocks.AIR.defaultBlockState());
            var work=survey.approved(false);
            if(survey.water()!=105||work.size()!=guide.targets.size()+105)throw new AssertionError("Estate pool");
            var placed=new HashMap<BlockPos,BlockState>();
            for(var edit:work)placed.put(edit.pos(),edit.after());
            guide.scan(placed::get);
            if(!guide.complete())throw new AssertionError("Estate rotation "+rotation);
        }
        System.out.println("KUZGUN four orientations and pool passed");
        var book=Plan.read(Files.readString(Path.of("src/main/resources/demo.json")));
        if(book.width()!=7 || book.depth()!=5 || book.layers().size()!=7 ||
            book.counts().values().stream().mapToInt(i->i).sum()!=82) throw new AssertionError();
        var start=new BlockPos(15,64,-10);
        var tracker=new Tracker(book,start,0);
        var world=new HashMap<BlockPos,BlockState>();
        var air=Blocks.AIR.defaultBlockState();
        tracker.scan(world::get);
        if(tracker.complete() || tracker.unknown!=82 || !tracker.pending.isEmpty()) throw new AssertionError("Unknown");
        world.put(start,Blocks.GLASS.defaultBlockState());
        tracker.scan(p->world.getOrDefault(p,air));
        if(tracker.focus!=0 || tracker.pending.size()!=35 || tracker.wrong!=1) throw new AssertionError("Conflict");
        var collector=new SimpleGizmoCollector();
        try(var scope=Gizmos.withCollector(collector)) {
            Blueprint.draw(new Blueprint().capture(tracker,Vec3.atCenterOf(start)),System.nanoTime());
        }
        if(collector.drainGizmos().size()!=35) throw new AssertionError("Hologram: 34 translucent cells and one outlined error");
        for(var t:tracker.targets) {
            if(t.layer()==1 && world.size()==35) {
                tracker.scan(p->world.getOrDefault(p,air));
                if(tracker.done!=35 || tracker.focus!=1 || tracker.pending.size()!=4) throw new AssertionError("Next");
            }
            world.put(t.pos(),((BlockItem)t.item()).getBlock().defaultBlockState());
        }
        tracker.scan(world::get);
        if(!tracker.complete() || !tracker.placed.equals(book.counts())) throw new AssertionError("Completion");
        world.remove(start);
        tracker.scan(p->world.getOrDefault(p,air));
        if(tracker.focus!=0 || tracker.done!=81 || tracker.pending.size()!=1) throw new AssertionError("Repair");
        var corner=book.layers().getFirst().cells().getLast();
        int[][] offsets={{6,4},{-4,6},{-6,-4},{4,-6},{6,4}};
        for(int i=0;i<offsets.length;i++) {
            var rot=new Tracker(book,start,i);
            if(!rot.position(corner,3).equals(start.offset(offsets[i][0],3,offsets[i][1])))
                throw new AssertionError("Rotation "+i);
        }
        System.out.println("Passed hologram, rotation, progress, repair and conflict checks.");
        WorkshopCheck.run(book);
        ReachCheck.run(book);
        var villa=Plan.read(Files.readString(Path.of("plans/villa.json")));
        ConstructionCheck.run(villa);
        var compass=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
        for(int i=0;i<4;i++) {
            var v=new Tracker(villa,start,i);
            var stairs=v.targets.stream().filter(t->t.item()==Items.OAK_STAIRS).toList();
            if(stairs.size()!=18 || v.targets.size()!=1459) throw new AssertionError("Villa quantities");
            var expected=compass.get(i);
            for(var t:stairs) {
                var form=t.form();
                if(form.facing()!=expected || !"bottom".equals(form.half())) throw new AssertionError("Stairs direction");
                var boxes=form.boxes((BlockItem)t.item());
                if(boxes.size()!=2) throw new AssertionError("Shape "+boxes);
                var uphill=new Vec3(0.5+expected.getStepX()*0.25,0.75,0.5+expected.getStepZ()*0.25);
                if(boxes.stream().noneMatch(b->b.contains(uphill))) throw new AssertionError("Raised side");
            }
            var target=stairs.getFirst();
            var good=Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,expected);
            v.scan(p->p.equals(target.pos())?good.setValue(StairBlock.FACING,expected.getOpposite()):air);
            if(v.states.get(target.pos())!=Tracker.State.TURN || v.done!=0) throw new AssertionError("Wrong direction");
            v.scan(p->p.equals(target.pos())?good.setValue(StairBlock.HALF,Half.TOP):air);
            if(v.states.get(target.pos())!=Tracker.State.TURN) throw new AssertionError("Wrong half");
            v.scan(p->p.equals(target.pos())?good:air);
            if(v.done!=1 || v.flashes.size()!=1) throw new AssertionError("Confirmation");
            var frame=new Blueprint().capture(v,Vec3.atCenterOf(start));
            try(var scope=Gizmos.withCollector(collector)) {
                Blueprint.draw(frame,v.flashes.getFirst().start());
                int active=collector.drainGizmos().size();
                Blueprint.draw(frame,v.flashes.getFirst().start()+600000000L);
                if(active-collector.drainGizmos().size()!=1) throw new AssertionError("Flash expiry");
            }
        }
        var axis=new Form(null,null,Direction.Axis.X);
        if(axis.rotate(1).axis()!=Direction.Axis.Z || axis.rotate(2).axis()!=Direction.Axis.X) throw new AssertionError("Axis");
        var slab=new Form(null,"top",null);
        if(slab.boxes((BlockItem)Items.OAK_SLAB).getFirst().minY!=0.5 || slab.matches(Blocks.OAK_SLAB.defaultBlockState()))
            throw new AssertionError("Slab");
        System.out.println("Villa: 72 rotated stairs, half checks, geometry, axis and effect lifetime passed.");
        var slots=new ArrayList<>(Collections.nCopies(36,ItemStack.EMPTY));
        for(int i=0;i<8;i++) slots.set(i,Items.DIAMOND.getDefaultInstance());
        var choices=new ArrayList<>(Collections.nCopies(36,ItemStack.EMPTY));
        var stone=Items.STONE.getDefaultInstance();
        var glass=Items.GLASS.getDefaultInstance();
        choices.set(2,glass);
        choices.set(30,stone);
        if(!AutoHand.choose(choices,ItemStack.EMPTY,2,Items.STONE).equals(new AutoHand.Choice(30,0))) throw new AssertionError("Empty hotbar");
        if(AutoHand.choose(choices,ItemStack.EMPTY,2,Items.OAK_LOG)!=null) throw new AssertionError("Missing item");
        choices.set(5,stone);
        choices.set(6,stone);
        if(AutoHand.choose(choices,ItemStack.EMPTY,2,Items.STONE).bar()!=5 || AutoHand.choose(choices,ItemStack.EMPTY,6,Items.STONE).bar()!=6)
            throw new AssertionError("Hand and hotbar priority");
        if(AutoHand.choose(choices,glass,1,Items.GLASS).bar()!=2) throw new AssertionError("Hotbar before offhand");
        System.out.println("AutoHand: current item, hotbar priority, blank slot and missing item passed.");
        var missing=Supplies.missing(Map.of(Items.COBBLESTONE,83,Items.OAK_LOG,2),i->i==Items.OAK_LOG?9:15);
        var loads=Supplies.pack(missing,slots);
        if(loads.size()!=2 || loads.getFirst().slot()!=8 || loads.getFirst().menuSlot()!=44 ||
            loads.getFirst().count()!=64 || loads.getLast().menuSlot()!=9 || loads.getLast().count()!=4)
            throw new AssertionError("Partial inventory and slot mapping");
        if(!Supplies.missing(missing,i->68).isEmpty()) throw new AssertionError("Repeated request");
        Collections.fill(slots,Items.DIAMOND.getDefaultInstance());
        if(!Supplies.pack(missing,slots).isEmpty()) throw new AssertionError("Full bag");
        slots.set(35,ItemStack.EMPTY);
        if(Supplies.pack(missing,slots).size()!=1) throw new AssertionError("Overflow");
        if(Supplies.pack(book.counts(),Collections.nCopies(36,ItemStack.EMPTY)).stream()
            .mapToInt(Supplies.Load::count).sum()!=82) throw new AssertionError("Demo supplies");
        var layers=new ArrayList<Plan.Layer>();
        for(int y=0;y<8;y++) {
            var cells=new ArrayList<Plan.Cell>();
            for(int x=0;x<64;x++) for(int z=0;z<64;z++) cells.add(new Plan.Cell(x,z,Items.STONE));
            layers.add(new Plan.Layer(new Plan.Step("Kat","Test",y,List.of()),cells,Map.of(Items.STONE,4096)));
        }
        var large=new Tracker(new Plan.Book("Test",layers,Map.of(Items.STONE,32768),64,64),start,0);
        final int[] reads={0};
        large.refresh(p->{reads[0]++;return air;});
        if(reads[0]>5120||large.states.size()>=large.targets.size())throw new AssertionError("Initial refresh must be incremental");
        reads[0]=0;
        large.refresh(p->{reads[0]++;return Blocks.STONE.defaultBlockState();});
        if(reads[0]>5120 || large.focus!=1) throw new AssertionError("Large refresh budget");
        large.scan(p->Blocks.STONE.defaultBlockState());
        var first=large.targets.getFirst();
        large.sample(first,p->air);
        large.refresh(p->p.equals(first.pos())?air:Blocks.STONE.defaultBlockState());
        if(large.focus!=0)throw new AssertionError("Reopen completed plan");
        large.sample(first,p->Blocks.STONE.defaultBlockState());
        large.scan(p->Blocks.STONE.defaultBlockState());
        if(large.lastCorrect!=first)throw new AssertionError("Persistent placement");
        large.sample(first,p->air);
        if(large.lastCorrect!=null)throw new AssertionError("Removed placement");
        for(int i=0;i<32;i++) large.refresh(p->p.equals(start)?air:Blocks.STONE.defaultBlockState());
        if(large.done!=32767 || large.focus!=0) throw new AssertionError("Large repair");
        var atlas=javax.imageio.ImageIO.read(Path.of("src/main/resources/assets/yapirehberi/textures/gui/tools.png").toFile());
        if(atlas.getWidth()!=80 || atlas.getHeight()!=16) throw new AssertionError("Sprites");
        System.out.println("Passed inventory, atlas, and 32768-block tracking tests. Sampled "+reads[0]+" blocks on update.");
        var blocks=BuiltInRegistries.ITEM.stream()
            .filter(i->i instanceof BlockItem && !(i instanceof DoubleHighBlockItem))
            .map(i->BuiltInRegistries.ITEM.getKey(i).toString()).filter(id->!id.endsWith("_bed") && !id.endsWith("_door")).sorted().toList();
        var path=Path.of("mcp/blocks.txt");
        if(args.length>0) Files.write(path,blocks);
        else if(!blocks.equals(Files.readAllLines(path))) throw new AssertionError("Blok listesi farklı");
        System.out.println("Verified "+blocks.size()+" block items and 82 demo cells.");
    }
}
