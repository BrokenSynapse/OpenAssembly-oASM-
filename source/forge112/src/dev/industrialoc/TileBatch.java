package dev.industrialoc;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Arrays;

/** Bounded, ordered triangle binning. Keep source references until readback
 * succeeds so a driver failure can replay this frame without restarting WASM. */
final class TileBatch {
    private record Texture(byte[] pixels,int offset,int width,int height) {}
    private record Face(TriangleShader.V a,TriangleShader.V b,TriangleShader.V c,int flags,
                        Texture texture,int atlas,int left,int right,int top,int bottom,float inverse) {}
    private final ArrayList<Face> faces=new ArrayList<>();
    private final HashMap<Texture,Integer> textures=new HashMap<>();
    private int[] bins=new int[0];
    private int width,count,refs,bytes;
    private boolean cpu;

    void begin(int w,int h){
        width=(w+15)/16;
        count=width*((h+15)/16);
        if(bins.length<=count)bins=new int[count+1];
        else Arrays.fill(bins,0);
        refs=bytes=0;
        cpu=false;
        faces.clear();textures.clear();
    }
    boolean append(TriangleShader s,TriangleShader.V a,TriangleShader.V b,TriangleShader.V c,
                   int flags,byte[] src,int offset,int l,int r,int t,int bottom,float inv){
        if(cpu)return false;
        Texture tex=new Texture(src,offset,s.textureWidth,s.textureHeight);
        int size=tex.width*tex.height;
        Integer location=textures.get(tex);
        if(size<=0||offset<0||offset>src.length-size||faces.size()>=16384||
           !Float.isFinite(inv)||!Float.isFinite(a.x()+a.y()+b.x()+b.y()+c.x()+c.y())||
           (location==null && bytes+size>(12<<20)))return replay(s);
        l>>=4;r>>=4;t>>=4;bottom>>=4;
        refs+=(r-l+1)*(bottom-t+1);
        if(refs>300000)return replay(s);
        for(int y=t;y<=bottom;y++)for(int x=l;x<=r;x++)
            if(++bins[y*width+x]>1024)return replay(s);
        if(location==null){location=bytes;textures.put(tex,location);bytes+=size;}
        faces.add(new Face(a,b,c,flags,tex,location,l,r,t,bottom,inv));
        return true;
    }
    private boolean replay(TriangleShader s){
        cpu=true;
        int w=s.textureWidth,h=s.textureHeight,work=s.work;
        for(Face f:faces){
            s.textureWidth=f.texture.width;s.textureHeight=f.texture.height;
            s.triangle(f.a,f.b,f.c,f.flags,f.texture.pixels,f.texture.offset);
        }
        s.textureWidth=w;s.textureHeight=h;s.work=work;
        faces.clear();textures.clear();
        return false;
    }
    private static void vertex(ByteBuffer b,TriangleShader.V v,float x,float y){
        b.putFloat(v.x()-x).putFloat(v.y()-y).putFloat(v.z()).putFloat(v.u()).putFloat(v.v());
    }
    void finish(TriangleShader s){
        if(cpu||faces.isEmpty())return;
        GameCompute host=GameCompute.active();
        if(host==null){replay(s);return;}
        try {
            GameCompute.OpenCL cl=host.device();
            int table=4+20*faces.size(),first=table+count+1,lights=4*(first+refs),atlas=lights+16384;
            ByteBuffer data=cl.buffer(atlas+bytes);
            data.putInt(s.W).putInt(s.H).putInt(table).putInt(lights);
            int cursor=first;
            for(int i=0;i<=count;i++){
                int entries=bins[i];bins[i]=cursor;data.putInt(4*(table+i),cursor);cursor+=entries;
            }
            int id=0;
            for(Face f:faces){
                vertex(data,f.a,0,0);
                vertex(data,f.b,f.a.x(),f.a.y());
                vertex(data,f.c,f.a.x(),f.a.y());
                data.putFloat(f.inverse).putInt(f.flags).putInt(atlas+f.atlas)
                    .putInt(f.texture.width).putInt(f.texture.height);
                for(int y=f.top;y<=f.bottom;y++)for(int x=f.left;x<=f.right;x++)
                    data.putInt(4*bins[y*width+x]++,id);
                id++;
            }
            data.position(lights).put(s.tables,s.tableOffset,16384);
            textures.forEach((tex,at)->data.position(atlas+at).put(tex.pixels,tex.offset,tex.width*tex.height));
            data.position(data.limit());
            cl.run(cl.triangles,count*256,256,s.color.length+8);
            ByteBuffer out=cl.result();
            s.tests+=out.getInt();s.shaded+=out.getInt();
            out.get(s.color);
            host.triangleBatches++;
            faces.clear();textures.clear();
        }catch(RuntimeException|LinkageError e){host.disable(e);replay(s);}
    }
}
