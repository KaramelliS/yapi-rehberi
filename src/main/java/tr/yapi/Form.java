package tr.yapi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.AABB;
import java.util.List;

// Only compare properties specified by the plan. Stairs can join into corners automatically.
record Form(Direction facing, String half, Direction.Axis axis) {
    static final Form ANY=new Form(null,null,null);

    static Form read(Plan.Area area,BlockItem item) {
        Block block=item.getBlock();
        Direction f=area.facing()==null?null:Direction.byName(area.facing());
        if(area.facing()!=null && (!(block instanceof StairBlock) || f==null || f.getAxis()==Direction.Axis.Y))
            throw new IllegalArgumentException("Merdiven yönü geçersiz");
        if(area.half()!=null && (!(block instanceof StairBlock || block instanceof SlabBlock)
            || !List.of("bottom","top").contains(area.half())))
            throw new IllegalArgumentException("Blok yarısı geçersiz");
        Direction.Axis axis=null;
        if(area.axis()!=null) {
            if(!block.defaultBlockState().hasProperty(RotatedPillarBlock.AXIS)) throw new IllegalArgumentException("Eksen geçersiz");
            axis=Direction.Axis.valueOf(area.axis().toUpperCase(java.util.Locale.ROOT));
        }
        return new Form(f,area.half(),axis);
    }

    Form rotate(int turns) {
        if(turns==0 || (facing==null && (axis==null || axis==Direction.Axis.Y))) return this;
        Direction f=facing;
        Direction.Axis a=axis;
        for(int i=0;i<turns;i++) {
            if(f!=null) f=f.getClockWise();
            if(a==Direction.Axis.X) a=Direction.Axis.Z;
            else if(a==Direction.Axis.Z) a=Direction.Axis.X;
        }
        return new Form(f,half,a);
    }

    private Half side(){return "top".equals(half)?Half.TOP:Half.BOTTOM;}
    private SlabType slab(){return "top".equals(half)?SlabType.TOP:SlabType.BOTTOM;}

    BlockState apply(BlockState state) {
        if(facing!=null) state=state.setValue(StairBlock.FACING,facing);
        if(half!=null) state=state.getBlock() instanceof SlabBlock?
            state.setValue(SlabBlock.TYPE,slab()):state.setValue(StairBlock.HALF,side());
        if(axis!=null) state=state.setValue(RotatedPillarBlock.AXIS,axis);
        return state;
    }

    boolean matches(BlockState state) {
        if(facing!=null && (!state.hasProperty(StairBlock.FACING) || state.getValue(StairBlock.FACING)!=facing)) return false;
        if(axis!=null && (!state.hasProperty(RotatedPillarBlock.AXIS) || state.getValue(RotatedPillarBlock.AXIS)!=axis)) return false;
        if(half==null) return true;
        if(state.hasProperty(SlabBlock.TYPE)) return state.getValue(SlabBlock.TYPE)==slab();
        return state.hasProperty(StairBlock.HALF) && state.getValue(StairBlock.HALF)==side();
    }

    List<AABB> boxes(BlockItem item) {
        BlockState state=apply(item.getBlock().defaultBlockState());
        var shape=state.getShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO);
        var parts=shape.toAabbs();
        // Fence/wall outlines can extend to 1.5 blocks; never show a ghost
        // outside the actual plan cell.
        if(parts.isEmpty()||parts.size()>12)return List.of(new AABB(BlockPos.ZERO));
        var bounded=new java.util.ArrayList<AABB>();
        for(var b:parts){
            double x1=Math.max(0,b.minX),y1=Math.max(0,b.minY),z1=Math.max(0,b.minZ);
            double x2=Math.min(1,b.maxX),y2=Math.min(1,b.maxY),z2=Math.min(1,b.maxZ);
            if(x2>x1&&y2>y1&&z2>z1)bounded.add(new AABB(x1,y1,z1,x2,y2,z2));
        }
        return bounded.isEmpty()?List.of(new AABB(BlockPos.ZERO)):List.copyOf(bounded);
    }

    String label() {
        String name=facing==null?"":switch(facing) {
            case NORTH -> "Kuzey";
            case EAST -> "Doğu";
            case SOUTH -> "Güney";
            case WEST -> "Batı";
            default -> "";
        };
        if(axis!=null) return switch(axis){case X->"Doğu–batı";case Y->"Dikey";case Z->"Kuzey–güney";};
        if(half==null) return name;
        return name+(name.isEmpty()?"":" · ")+("top".equals(half)?"Üst yarı":"Alt yarı");
    }
}
