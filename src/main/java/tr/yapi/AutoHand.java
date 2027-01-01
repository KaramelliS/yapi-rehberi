package tr.yapi;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** Selects already owned stacks. An explicit choice takes priority until the next target. */
final class AutoHand {
    record Choice(int source,int bar) {}
    private Tracker.Target target;
    private int selected=-1, retry;
    private boolean manual, enabled=true;
    private String status="";

    boolean toggle() {
        enabled=!enabled;
        reset();
        return enabled;
    }

    void reset() {
        target=null;
        selected=-1;
        retry=0;
        manual=false;
        status="";
    }

    String status(){return enabled?status:"Kapalı";}

    private static boolean matches(ItemStack stack,Item item) {
        return !stack.isEmpty() && stack.getItem()==item;
    }

    static Choice choose(List<ItemStack> bag,ItemStack offhand,int current,Item item) {
        if(matches(bag.get(current),item)) return new Choice(current,current);
        int destination=bag.get(current).isEmpty()?current:-1;
        for(int i=0;i<Inventory.SELECTION_SIZE;i++) {
            if(matches(bag.get(i),item)) return new Choice(i,i);
            if(destination<0 && bag.get(i).isEmpty()) destination=i;
        }
        if(destination<0) destination=current;
        for(int i=Inventory.SELECTION_SIZE;i<Inventory.INVENTORY_SIZE;i++)
            if(matches(bag.get(i),item)) return new Choice(i,destination);
        return matches(offhand,item)?new Choice(InventoryMenu.SHIELD_SLOT,destination):null;
    }

    void update(Minecraft mc,Tracker.Target next,Tracker.State state) {
        if(!enabled || next==null || state!=Tracker.State.EMPTY) {reset();return;}
        var player=mc.player;
        if(player==null || !player.isAlive() || player.isSpectator() || mc.gameMode==null ||
            mc.gui.screen()!=null || player.containerMenu!=player.inventoryMenu ||
            !player.inventoryMenu.getCarried().isEmpty() || player.isUsingItem() ||
            mc.gameMode.isDestroying() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) return;

        var inv=player.getInventory();
        int current=inv.getSelectedSlot();
        if(next!=target) {reset();target=next;}
        if(matches(inv.getSelectedItem(),next.item())) {
            selected=current;
            manual=false;
            status="Elde";
            return;
        }
        if(selected>=0 && (selected!=current || !inv.getSelectedItem().isEmpty())) manual=true;
        if(manual) {status="Elle seçim";return;}
        if(retry>0){retry--;return;}
        var choice=choose(inv.getNonEquipmentItems(),player.getOffhandItem(),current,next.item());
        if(choice==null) {status="Çantada yok";retry=4;return;}
        if(choice.source()!=choice.bar()) {
            // In InventoryMenu, 9–35 are backpack slots, 45 is the offhand.
            // SWAP is the same operation as pressing a number over a stack.
            var source=player.inventoryMenu.getSlot(choice.source());
            if(!matches(source.getItem(),next.item()) || !source.mayPickup(player) ||
                    (!inv.getItem(choice.bar()).isEmpty() && !source.mayPlace(inv.getItem(choice.bar())))) {
                status="Taşınamadı";manual=true;return;
            }
            mc.gameMode.handleContainerInput(player.inventoryMenu.containerId,choice.source(),
                choice.bar(),ContainerInput.SWAP,player);
            if(!matches(inv.getItem(choice.bar()),next.item())) {
                status="Taşınamadı";manual=true;return;
            }
        }
        inv.setSelectedSlot(choice.bar());
        selected=choice.bar();
        status="Elde";
        retry=5;
    }
}
