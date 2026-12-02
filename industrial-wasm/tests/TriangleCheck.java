package dev.industrialoc;
import net.minecraft.nbt.NBTTagCompound;
public final class TriangleCheck {
    static int xy(int x,int y){return x<<16 | (y&65535);}
    static void check(boolean result){if(!result)throw new AssertionError();}
    static long edge(int a,int b,int x,int y){
        int ax=a>>16,ay=(short)a,dx=(b>>16)-ax,dy=(short)b-ay;
        long value=(long)dx*(2*(y-ay)+1)-(long)dy*(2*(x-ax)+1);
        return value-((dy>0 || (dy==0 && dx<0))?1:0);
    }
    static void compareReference(){
        java.util.Random random=new java.util.Random(680);
        for(int format=1;format<=4;format++){
            PixelGpu gpu=new PixelGpu(new NBTTagCompound(),4<<20);
            check(gpu.request(1,xy(16,16),format)==1);
            for(int trial=0;trial<200;trial++){
                int a=xy(random.nextInt(50)-17,random.nextInt(50)-17);
                int b=xy(random.nextInt(50)-17,random.nextInt(50)-17);
                int c=xy(random.nextInt(50)-17,random.nextInt(50)-17);
                int area=((b>>16)-(a>>16))*((short)c-(short)a)-((short)b-(short)a)*((c>>16)-(a>>16));
                java.util.Arrays.fill(gpu.back,(byte)0);
                gpu.request(22,a,b);check(gpu.request(23,c,0x45372918)==1);
                if(area<0){int swap=b;b=c;c=swap;}
                for(int y=0;y<16;y++)for(int x=0;x<16;x++){
                    boolean inside=area!=0 && edge(a,b,x,y)>=0 && edge(b,c,x,y)>=0 && edge(c,a,x,y)>=0;
                    for(int k=0;k<format;k++)
                        check(gpu.back[(y*16+x)*format+k]==(inside?(byte)(0x45372918>>>(8*k)):0));
                }
            }
        }
    }
    public static void main(String[] args){
        compareReference();
        PixelGpu g=new PixelGpu(new NBTTagCompound(),4<<20);
        check(g.request(1,xy(8,8),1)==1);
        g.request(22,xy(-2,-2),xy(6,-2));check(g.request(23,xy(6,6),5)==1);
        byte[] first=g.back.clone();
        g.request(22,xy(-2,-2),xy(-2,6));check(g.request(23,xy(6,6),7)==1);
        for(int y=0;y<8;y++)for(int x=0;x<8;x++){
            int i=y*8+x;
            check((g.back[i]!=0)==(x<6 && y<6));
            check(first[i]==0 || g.back[i]==first[i]);
        }
        System.out.println("Clipping, opposite winding and shared edge coverage passed.");
    }
}
