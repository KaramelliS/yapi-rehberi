package tr.yapi;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.Function;
import java.util.concurrent.CompletableFuture;

// The integrated server owns the world and performs validation and writes in one task.
final class Builder {
    private record History(WeakReference<ServerLevel> level,List<Construction.Edit> inverse,String name) {}
    private record Context(ServerLevel level,ServerPlayer player) {
        BlockState read(BlockPos p) {
            if(!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p))
                throw new IllegalStateException("Dünya sınırı dışında: "+p.toShortString());
            if(!level.isLoaded(p)) throw new IllegalStateException("Alan yüklenmedi. Yapıya yaklaş ve tekrar dene.");
            return level.getBlockState(p);
        }
        void write(BlockPos p,BlockState state) {
            level.setBlock(p,state,Block.UPDATE_CLIENTS|Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        }
        List<Construction.Edit> commit(List<Construction.Edit> changes) {
            if(changes.isEmpty()) throw new IllegalStateException("Değişiklik gerekmiyor.");
            var bounds=new AABB(changes.getFirst().pos());
            for(var e:changes) {
                if(!level.mayInteract(player,e.pos()) || !e.after().getBlock().isEnabled(level.enabledFeatures()))
                    throw new IllegalStateException("Bu noktaya inşa edilemiyor: "+e.pos().toShortString());
                bounds=bounds.minmax(new AABB(e.pos()));
            }
            var occupants=level.getEntitiesOfClass(LivingEntity.class,bounds,e->!e.isSpectator());
            for(var e:changes) {
                if(e.after().isAir()) continue;
                for(var mob:occupants) if(mob.getBoundingBox().intersects(e.pos()))
                    throw new IllegalStateException(mob==player?"Blok yerinde duruyorsun. Alanın dışına çık.":"Bir canlı blok yerinde: "+e.pos().toShortString());
            }
            return Construction.apply(changes,this::read,this::write);
        }
    }

    private volatile History history;
    String undoName(){var h=history;return h==null?null:h.name;}
    void reset(){history=null;}

    private <T> CompletableFuture<T> run(Minecraft mc,Function<Context,T> action) {
        var server=mc.getSingleplayerServer();
        if(server==null || mc.player==null || mc.level==null)
            return CompletableFuture.failedFuture(new IllegalStateException("Hızlı kurulum kendi tek oyunculu dünyanda çalışır."));
        UUID id=mc.player.getUUID();
        var dimension=mc.level.dimension();
        return CompletableFuture.supplyAsync(()->{
            var player=server.getPlayerList().getPlayer(id);
            if(player==null || player.level().dimension()!=dimension || server.isPublished())
                throw new IllegalStateException("Yalnızca LAN’a kapalı kendi dünyanda kullanabilirsin.");
            if(player.isSpectator() || (!player.isCreative() && !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)))
                throw new IllegalStateException("Yaratıcı mod veya komut yetkisi gerekli.");
            return action.apply(new Context(player.level(),player));
        },server);
    }

    CompletableFuture<Construction.Survey> scan(Minecraft mc,Tracker tracker) {
        return run(mc,c->{
            if(tracker.book.pool()!=null && c.level.dimension()==Level.NETHER)
                throw new IllegalStateException("Su havuzu Nether’da kurulamaz.");
            return Construction.inspect(tracker,c::read);
        });
    }
    CompletableFuture<String> install(Minecraft mc,Tracker tracker,Construction.Survey approved,boolean clear) {
        return run(mc,c->{
            var current=Construction.inspect(tracker,c::read);
            if(!approved.equals(current)) throw new IllegalStateException("Alan değişti. Kurulumdan önce yeniden tara.");
            var inverse=c.commit(current.approved(clear));
            history=new History(new WeakReference<>(c.level),inverse,tracker.book.title());
            return "Kuruldu. "+current.build().size()+" yerleşim, "+(clear?current.removalCount():0)+" kaldırılan blok.";
        });
    }
    CompletableFuture<String> undo(Minecraft mc) {
        var h=history;
        return run(mc,c->{
            if(h==null || h!=history || h.level.get()!=c.level) throw new IllegalStateException("Bu dünyada geri alınacak işlem yok.");
            int restored=c.commit(Construction.forUndo(h.inverse,c::read)).size();
            history=null;
            return "Geri alındı. "+restored+" konum eski haline döndü.";
        });
    }
}
