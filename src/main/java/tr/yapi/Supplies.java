package tr.yapi;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.*;

// Requests originate only from the supply button. Survival waits for server confirmation.
final class Supplies {
    record Load(int slot,Item item,int count) {
        int menuSlot(){return Inventory.isHotbarSlot(slot)?InventoryMenu.USE_ROW_SLOT_START+slot:slot;}
    }
    static List<Load> pack(Map<Item,Integer> needs,List<ItemStack> bag) {
        var result=new ArrayList<Load>();
        int slot=0;
        for(var entry:needs.entrySet()) {
            int count=entry.getValue();
            Item item=entry.getKey();
            while(count>0) {
                while(slot<bag.size() && !bag.get(slot).isEmpty()) slot++;
                if(slot==bag.size()) return result;
                int amount=Math.min(count,item.getDefaultMaxStackSize());
                result.add(new Load(slot++,item,amount));
                count-=amount;
            }
        }
        return result;
    }

    static Map<Item,Integer> missing(Map<Item,Integer> requested,java.util.function.ToIntFunction<Item> held) {
        var needs=new LinkedHashMap<Item,Integer>();
        requested.forEach((item,count)->{
            int amount=count-held.applyAsInt(item);
            if(amount>0) needs.put(item,amount);
        });
        return needs;
    }

    private Map<Item,Integer> requested;
    private Item waiting;
    private int expected,timeout,delay;
    String message="";
    boolean busy(){return requested!=null;}

    static boolean allowed(Minecraft mc) {
        return mc.player!=null && mc.gameMode!=null && mc.getConnection()!=null &&
            (mc.player.isCreative() || mc.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
    }

    void start(Minecraft mc,Map<Item,Integer> desired) {
        if(busy()) return;
        if(!allowed(mc)) {message="Yaratıcı mod veya /give yetkisi gerekli.";return;}
        requested=new LinkedHashMap<>(desired);
        delay=0;
        tick(mc);
    }

    private void end(String text) {
        message=text;
        requested=null;
        waiting=null;
    }

    void tick(Minecraft mc) {
        if(!busy()) return;
        if(!allowed(mc)) {end("Yetki yok. İşlem durdu.");return;}
        Inventory inv=mc.player.getInventory();
        if(waiting!=null) {
            if(inv.countItem(waiting)<expected) {
                if(--timeout<=0) end("Sunucu onaylamadı. Çantanı kontrol et.");
                return;
            }
            waiting=null;
        }
        if(delay-->0) return;
        var needs=missing(requested,inv::countItem);
        if(needs.isEmpty()) {end("Malzemeler hazır.");return;}
        var loads=pack(needs,inv.getNonEquipmentItems());
        if(loads.isEmpty()) {end("Çanta dolu. Boş yuva açıp tekrar dene.");return;}
        if(mc.player.isCreative()) {
            for(var load:loads) {
                if(!inv.getItem(load.slot()).isEmpty()) continue;
                ItemStack stack=load.item().getDefaultInstance().copyWithCount(load.count());
                if(!mc.getConnection().isFeatureEnabled(load.item().requiredFeatures())) continue;
                mc.gameMode.handleCreativeModeItemAdd(stack,load.menuSlot());
                inv.setItem(load.slot(),stack);
            }
            int rest=requested.entrySet().stream().mapToInt(e->Math.max(0,e.getValue()-inv.countItem(e.getKey()))).sum();
            end(rest==0?"Malzemeler hazır.":rest+" eksik kaldı. Boş yuvaları kontrol et.");
        } else {
            waiting=loads.getFirst().item();
            int amount=loads.stream().filter(e->e.item()==waiting).mapToInt(Load::count).sum();
            expected=inv.countItem(waiting)+amount;
            timeout=100;
            delay=12;
            message="Sunucudan malzemeler alınıyor…";
            mc.getConnection().sendCommand("give @s "+BuiltInRegistries.ITEM.getKey(waiting)+" "+amount);
        }
    }
}
