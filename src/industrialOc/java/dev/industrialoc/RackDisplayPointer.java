package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.*;

public final class RackDisplayPointer implements IMessage {
    private BlockPos panel;
    private int kind,x,y,button;

    public RackDisplayPointer(){}
    RackDisplayPointer(BlockPos panel,int kind,int x,int y,int button){
        this.panel=panel;
        this.kind=kind;
        this.x=x;
        this.y=y;
        this.button=button;
    }

    public void toBytes(ByteBuf data){
        WorldPosition.write(data,panel);
        data.writeByte(kind).writeByte(x).writeByte(y).writeByte(button);
    }

    public void fromBytes(ByteBuf data){
        panel=WorldPosition.read(data);
        kind=data.readUnsignedByte();
        x=data.readUnsignedByte();
        y=data.readUnsignedByte();
        button=data.readUnsignedByte();
    }

    public static final class Handler implements IMessageHandler<RackDisplayPointer,IMessage>{
        public IMessage onMessage(RackDisplayPointer msg,MessageContext ctx){
            if(msg.kind>3 || msg.x<1 || msg.x>120 || msg.y<1 || msg.y>36 || msg.button>1)return null;
            EntityPlayerMP player=ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(player.getDistanceSqToCenter(msg.panel)>64 || !player.world.isBlockLoaded(msg.panel) ||
                    player.world.getBlockState(msg.panel).getBlock()!=IndustrialOC.MONITOR)return;
                RackBlade blade=VgaCable.source(player.world,msg.panel);
                if(blade!=null && !blade.bios.open && blade.vm.active()){
                    blade.vm.pointer(msg.kind,msg.x,msg.y,msg.button);
                    RackVideo.requestInputFlush(player.world,msg.panel);
                }
            });
            return null;
        }
    }
}
