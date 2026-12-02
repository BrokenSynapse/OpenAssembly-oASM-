package dev.industrialoc;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.*;

public final class RackDisplayKey implements IMessage {
    BlockPos panel;char c;int key;boolean setup;
    public RackDisplayKey(){}
    RackDisplayKey(BlockPos p,char c,int k,boolean s){panel=p;this.c=c;key=k;setup=s;}
    public void fromBytes(ByteBuf b){panel=WorldPosition.read(b);c=b.readChar();key=b.readUnsignedByte();setup=b.readBoolean();}
    public void toBytes(ByteBuf b){WorldPosition.write(b,panel);b.writeChar(c);b.writeByte(key);b.writeBoolean(setup);}
    public static final class Handler implements IMessageHandler<RackDisplayKey,IMessage>{
        public IMessage onMessage(RackDisplayKey m,MessageContext ctx){EntityPlayerMP p=ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(()->{
                if(p.getDistanceSqToCenter(m.panel)>64 || !p.world.isBlockLoaded(m.panel) || p.world.getBlockState(m.panel).getBlock()!=IndustrialOC.MONITOR)return;
                RackBlade b=VgaCable.source(p.world,m.panel);if(b==null)return;
                if(m.setup && m.key==2){if(b.vm.active())b.power();if(!b.bios.open)b.power(true);return;}
                if(b.bios.open){
                    if(b.bios.optical){
                        if(m.key==28||m.key==156){b.bios.submit(b.bios.line);b.bios.line="";}
                        else if(m.key==14&&!b.bios.line.isEmpty())b.bios.line=b.bios.line.substring(0,b.bios.line.length()-1);
                        else if(m.c>=32&&m.c<127&&b.bios.line.length()<80)b.bios.line+=m.c;
                    }else b.bios.menu.key(m.key,b.bios);
                    b.markChanged();
                }else if(b.vm.active()){if(m.setup && b.vm.taskControl(CaseWasm.chord(m.key))){b.markChanged();return;}char c=m.setup && m.key==33?(char)6:m.c;b.vm.key(c,m.key,true);b.vm.key(c,m.key,false);RackVideo.requestInputFlush(p.world,m.panel);}
            });return null;
        }
    }
}
