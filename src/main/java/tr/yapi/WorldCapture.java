package tr.yapi;

import com.google.gson.Gson;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import java.util.*;
import java.util.function.Function;

/** Read-only snapshot of a bounded selection. No entities or block-entity data are copied. */
final class WorldCapture {
    record Result(String json,int blocks,int skipped){}
    private record Material(String id,String facing,String half,String axis){}
    private static Material material(BlockState state){
        var block=state.getBlock();var item=block.asItem();
        if(!(item instanceof BlockItem)||item instanceof DoubleHighBlockItem||state.hasBlockEntity()||block instanceof DoorBlock||block instanceof BedBlock)return null;
        var key=BuiltInRegistries.ITEM.getKey(item);
        if(!key.getNamespace().equals("minecraft"))return null;
        String facing=null,half=null,axis=null;
        if(block instanceof StairBlock){
            facing=state.getValue(StairBlock.FACING).getSerializedName();
            half=state.getValue(StairBlock.HALF)==Half.TOP?"top":"bottom";
        }else if(block instanceof SlabBlock){
            var slab=state.getValue(SlabBlock.TYPE);
            if(slab==SlabType.DOUBLE)return null;
            half=slab==SlabType.TOP?"top":"bottom";
        }
        String id=key.getPath();
        if(state.hasProperty(RotatedPillarBlock.AXIS)&&!Set.of("mushroom_stem","smooth_basalt").contains(id)&&
            (id.matches(".*_(log|wood|stem|hyphae|pillar|basalt|bamboo_block)$")||id.equals("basalt")||id.equals("bamboo_block")))
            axis=state.getValue(RotatedPillarBlock.AXIS).getSerializedName();
        return new Material(key.toString(),facing,half,axis);
    }
    static Result capture(BlockPos a,BlockPos b,Function<BlockPos,BlockState> read){
        int minX=Math.min(a.getX(),b.getX()),minY=Math.min(a.getY(),b.getY()),minZ=Math.min(a.getZ(),b.getZ());
        int w=Math.abs(a.getX()-b.getX())+1,h=Math.abs(a.getY()-b.getY())+1,d=Math.abs(a.getZ()-b.getZ())+1;
        if(w>64||h>64||d>64||(long)w*h*d>131072)throw new IllegalArgumentException("Seçim en fazla 64×64×64 ve 131072 hücre olabilir.");
        int count=0,skipped=0;var steps=new ArrayList<Plan.Step>();
        var pos=new BlockPos.MutableBlockPos();
        for(int y=0;y<h;y++){
            var mats=new Material[d][w];
            for(int z=0;z<d;z++)for(int x=0;x<w;x++){
                var state=read.apply(pos.set(minX+x,minY+y,minZ+z));
                if(state==null)throw new IllegalArgumentException("Seçimde yüklenmemiş blok var. Alana yaklaş.");
                if(state.isAir())continue;
                if(!state.getFluidState().isEmpty()){skipped++;continue;}
                Material m=material(state);
                if(m==null){skipped++;continue;}
                mats[z][x]=m;count++;
            }
            var areas=new LinkedHashMap<Material,List<Plan.Area>>();
            for(int z=0;z<d;z++)for(int x=0;x<w;x++){
                Material m=mats[z][x];if(m==null)continue;
                int x2=x,z2=z;
                while(x2+1<w&&m.equals(mats[z][x2+1]))x2++;
                outer:while(z2+1<d){
                    for(int xx=x;xx<=x2;xx++)if(!m.equals(mats[z2+1][xx]))break outer;
                    z2++;
                }
                for(int zz=z;zz<=z2;zz++)for(int xx=x;xx<=x2;xx++)mats[zz][xx]=null;
                areas.computeIfAbsent(m,k->new ArrayList<>()).add(new Plan.Area(m.id(),x,z,x2==x?null:x2,z2==z?null:z2,m.facing(),m.half(),m.axis()));
            }
            var batch=new ArrayList<Plan.Area>();var types=new HashSet<String>();int part=1;
            for(var e:areas.entrySet())for(var area:e.getValue()){
                if(batch.size()>=256||(!types.contains(area.block())&&types.size()>=6)){
                    steps.add(step(y,part++,batch));batch=new ArrayList<>();types.clear();
                }
                batch.add(area);types.add(area.block());
            }
            if(!batch.isEmpty())steps.add(step(y,part,batch));
            if(steps.size()>512||count>131072)throw new IllegalArgumentException("Yapı planı sınırını aşıyor.");
        }
        if(count==0)throw new IllegalArgumentException("Seçimde desteklenen yapı bloğu yok.");
        String json=new Gson().toJson(new Plan("Kopyalanan yapı",steps,null));
        Plan.read(json);
        return new Result(json,count,skipped);
    }
    private static Plan.Step step(int y,int part,List<Plan.Area> areas){
        return new Plan.Step("Kat "+(y+1)+" · "+part,"Seçilen alandaki blokları rehbere göre yerleştir.",y,List.copyOf(areas));
    }
}
