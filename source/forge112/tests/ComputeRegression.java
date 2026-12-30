package dev.industrialoc;
import java.nio.*;
import java.util.*;
import net.minecraft.nbt.NBTTagCompound;

public final class ComputeRegression {
    static TriangleShader frame(byte[] p){
        var r=new TriangleShader(p);
        new TriangleShader.Pending(r,0);
        if(!r.render())throw new AssertionError("render");
        return r;
    }
    public static void main(String[] args) throws Exception {
        var random=new Random(727);
        byte[] p=new byte[TriangleShader.HEADER+500*64+4096*3];
        random.nextBytes(p);
        ByteBuffer b=ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(500).putInt(3);p[8]=p[88]=0;b.position(TriangleShader.HEADER);
        for(int i=0;i<500;i++){
            b.putInt(i%3|((i%64)<<8)|(i%23==0?65536:0));
            for(int j=0;j<3;j++)b.putFloat(random.nextFloat()*8-4).putFloat(random.nextFloat()*6-3)
                .putFloat(random.nextFloat()*10).putFloat(random.nextFloat()*256-128).putFloat(random.nextFloat()*256-128);
        }
        TriangleShader base=frame(p);
        var runs=ByteBuffer.allocate(8+39*250+4096+256).order(ByteOrder.LITTLE_ENDIAN);
        random.nextBytes(runs.array());
        runs.putInt(0).putInt(250);
        for(int i=0;i<250;i++){
            runs.position(8+39*i);
            runs.putInt(8+39*(i+1)).putInt(i%2==0?320*i%64000:i).putInt(i%2==0?320:-200);
            runs.putInt(8+39*250).putInt(8+39*250+4096);
        }
        byte[] expected=new byte[64000];random.nextBytes(expected);
        byte[] actual=expected.clone();
        var gpu=new PixelGpu(new NBTTagCompound(),1048576);
        if(IndexedShader.shade(gpu,runs,expected)!=1)throw new AssertionError();
        try(var host=new GameCompute(true)){
            host.enter();
            try {
                System.out.println("Device "+host.device().name);
                MediaRegression.indexedFrame();
                assert GameCompute.indexed(runs,actual);
                assert Arrays.equals(actual,expected);
                var accelerated=frame(p);
                int diff=0;
                for(int i=0;i<base.color.length;i++)if(base.color[i]!=accelerated.color[i])diff++;
                System.out.printf("Spans %d, triangle frames %d, tests %d/%d, shaded %d/%d, mismatches %d%n",
                   host.indexedBatches,host.triangleBatches,base.tests,accelerated.tests,base.shaded,accelerated.shaded,diff);
                assert host.triangleBatches==1 && host.indexedBatches==2 && base.tests==accelerated.tests &&
                    base.shaded==accelerated.shaded && diff==0;
            }finally{host.leave();}
        }
    }
}
