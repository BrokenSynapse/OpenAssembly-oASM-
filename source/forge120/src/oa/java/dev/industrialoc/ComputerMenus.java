package dev.industrialoc;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.network.NetworkHooks;

abstract class ComputerMenus extends AbstractContainerMenu {
    static final MenuType<ComputerMenus> TYPE=IForgeMenuType.create((id,inventory,buf)->
        create(id,inventory.player,buf.readInt(),buf.readBlockPos()));
    final Player owner;
    ComputerMenus(int id,Player owner){super(TYPE,id);this.owner=owner;}
    private static ComputerMenus create(int window,Player player,int action,BlockPos pos){
        Level level=player.level();
        if(IndustrialOC.HAS_OC)return new HardwareMenu.Handler().getServerGuiElement(window,action,player,level,pos.getX(),pos.getY(),pos.getZ());
        return new NativeMenu.Handler().getServerGuiElement(window,action,player,level,pos.getX(),pos.getY(),pos.getZ());
    }
    static void open(Player player,int action,Level level,int x,int y,int z){
        if(player instanceof ServerPlayer target && target.level()==level){
            var pos=new BlockPos(x,y,z);
            NetworkHooks.openScreen(target,new SimpleMenuProvider((id,inv,p)->create(id,p,action,pos),Component.literal("OpenAssembly")),
                buf->{buf.writeInt(action);buf.writeBlockPos(pos);});
        }
    }
    void updateSlot(int field,int value){
        if(owner instanceof ServerPlayer p)p.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket(containerId,field,value));
    }
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
}
