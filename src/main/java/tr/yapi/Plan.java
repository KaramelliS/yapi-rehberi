package tr.yapi;

import com.google.gson.Gson;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import java.util.*;

record Plan(String title, List<Step> steps,Pool pool) {
    record Pool(int x,int z,int x2,int z2,int y) {}
    record Area(String block, int x, int z, Integer x2, Integer z2, String facing, String half, String axis) {}
    record Step(String title, String instruction, int y, List<Area> areas) {}
    record Cell(int x, int z, Item item, Form form) {
        Cell(int x,int z,Item item){this(x,z,item,Form.ANY);}
    }
    record Layer(Step step, List<Cell> cells, Map<Item,Integer> counts) {}
    record Book(String title, List<Layer> layers, Map<Item,Integer> counts, int width, int depth, Pool pool) {
        Book(String title,List<Layer> layers,Map<Item,Integer> counts,int width,int depth) {
            this(title,layers,counts,width,depth,null);
        }
    }

    static Book read(String json) {
        Plan p = new Gson().fromJson(json, Plan.class);
        if (p.title == null || p.steps.isEmpty() || p.steps.size()>512) throw new IllegalArgumentException();
        var occupied = new HashSet<Integer>();
        var layers = new ArrayList<Layer>();
        var totals = new LinkedHashMap<Item,Integer>();
        int width=0, depth=0;
        for (Step s : p.steps) {
            if (s.y<0 || s.y>223 || s.title==null || s.instruction==null || s.areas.isEmpty())
                throw new IllegalArgumentException();
            var cells = new ArrayList<Cell>();
            var counts = new LinkedHashMap<Item,Integer>();
            for (Area a : s.areas) {
                Item item=BuiltInRegistries.ITEM.getValue(Identifier.parse(a.block));
                if (!(item instanceof BlockItem)) throw new IllegalArgumentException("Blok bulunamadı: "+a.block);
                var form=Form.read(a,(BlockItem)item);
                int endX=a.x2==null?a.x:a.x2, endZ=a.z2==null?a.z:a.z2;
                if (a.x<0 || a.z<0 || endX<a.x || endZ<a.z || endX>111 || endZ>111)
                    throw new IllegalArgumentException();
                width=Math.max(width,endX+1);
                depth=Math.max(depth,endZ+1);
                for (int x=a.x;x<=endX;x++) for(int z=a.z;z<=endZ;z++) {
                    if (!occupied.add((s.y*112+z)*112+x) || occupied.size()>131072)
                        throw new IllegalArgumentException("Çakışma veya blok sınırı");
                    cells.add(new Cell(x,z,item,form));
                    totals.merge(item,1,Integer::sum);
                    counts.merge(item,1,Integer::sum);
                }
            }
            layers.add(new Layer(s,cells,counts));
        }
        Pool q=p.pool;
        if(q!=null && (q.x<1 || q.z<1 || q.x2<q.x || q.z2<q.z || q.x2>=width-1 || q.z2>=depth-1 || q.y<1 || q.y>223))
            throw new IllegalArgumentException("Havuz sınırı geçersiz");
        return new Book(p.title,layers,totals,width,depth,q);
    }
}
