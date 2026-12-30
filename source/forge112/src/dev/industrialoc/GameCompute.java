package dev.industrialoc;

import com.sun.jna.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.logging.log4j.LogManager;

/** One in-order GPU queue per private game. No GL context sharing, guest code
 * compilation or GPU access from server-side WASM tasks. */
final class GameCompute implements AutoCloseable {
    static volatile String renderer="";
    private static final ThreadLocal<GameCompute> current=new ThreadLocal<>();
    private static final AtomicBoolean warned=new AtomicBoolean();
    private final boolean enabled;
    private boolean failed,closed,using;
    private OpenCL device;
    int indexedBatches,triangleBatches;
    GameCompute(boolean enable){enabled=enable&&!Boolean.getBoolean("oasm.softwareShaders");}

    synchronized void enter(){
        if(enabled&&!closed){using=true;current.set(this);}
    }
    synchronized void leave(){
        current.remove();using=false;
        if(closed)close();
    }
    @Override public synchronized void close(){
        closed=true;
        if(!using&&device!=null){device.close();device=null;}
    }
    static GameCompute active(){
        GameCompute g=current.get();
        return g==null||g.failed?null:g;
    }
    OpenCL device(){
        if(device==null){
            OpenCL cl=new OpenCL();
            try {cl.open();device=cl;}
            finally {if(device==null)cl.close();}
        }
        return device;
    }
    void disable(Throwable e){
        failed=true;
        if(warned.compareAndSet(false,true))
            LogManager.getLogger("OpenAssembly").warn("Game compute unavailable. Using CPU shaders.",e);
    }
    // Commands and the destination buffer were bounds-checked by IndexedShader.
    // Each span runs in parallel. A monotonically increasing command number
    // picks the last writer when two spans cover the same pixel.
    static boolean indexed(ByteBuffer commands,byte[] image){
        GameCompute g=active();
        if(g==null)return false;
        try {
            OpenCL cl=g.device();
            int n=commands.getInt(4);
            int base=16+4*n;
            ByteBuffer data=cl.buffer(base+commands.limit());
            data.putInt(n).putInt(base).putLong(0);
            int pos=8;
            for(int i=0;i<n;i++){data.putInt(base+pos);pos=commands.getInt(pos);}
            data.put(commands.duplicate().position(0));
            cl.run(cl.runs,32*n,32,IndexedShader.SIZE*4);
            ByteBuffer results=cl.result();
            for(int i=0;i<image.length;i++){
                int pixel=results.getInt(4*i);
                if(pixel!=0)image[i]=(byte)pixel;
            }
            g.indexedBatches++;
            return true;
        }catch(RuntimeException|LinkageError e){g.disable(e);return false;}
    }

    // The bundled native guest runtime targets Windows x64. size_t and OpenCL
    // bitfields are 64-bit on that platform. Only fixed, local kernels are built.
    interface CL extends Library {
        int clGetPlatformIDs(int max,Pointer[] out,int[] count);
        int clGetDeviceIDs(Pointer platform,long kind,int max,Pointer[] out,int[] count);
        int clGetDeviceInfo(Pointer device,int key,long size,byte[] out,Pointer actual);
        Pointer clCreateContext(Pointer properties,int count,Pointer[] devices,Pointer fn,Pointer data,int[] err);
        Pointer clCreateCommandQueue(Pointer context,Pointer device,long flags,int[] err);
        Pointer clCreateProgramWithSource(Pointer context,int count,String[] source,Pointer sizes,int[] err);
        int clBuildProgram(Pointer program,int n,Pointer[] devices,String options,Pointer fn,Pointer data);
        int clGetProgramBuildInfo(Pointer program,Pointer device,int key,long size,byte[] out,Pointer actual);
        Pointer clCreateKernel(Pointer program,String name,int[] err);
        Pointer clCreateBuffer(Pointer context,long flags,long bytes,Pointer src,int[] err);
        int clSetKernelArg(Pointer kernel,int arg,long size,Pointer data);
        int clEnqueueWriteBuffer(Pointer queue,Pointer mem,int block,long off,long len,Pointer p,int n,Pointer waits,Pointer done);
        int clEnqueueReadBuffer(Pointer queue,Pointer mem,int block,long off,long len,Pointer p,int n,Pointer waits,Pointer done);
        int clEnqueueFillBuffer(Pointer queue,Pointer mem,Pointer pattern,long size,long off,long len,int n,Pointer waits,Pointer done);
        int clEnqueueNDRangeKernel(Pointer queue,Pointer kernel,int dims,Pointer off,long[] global,long[] local,int n,Pointer waits,Pointer done);
        int clReleaseKernel(Pointer kernel);
        int clReleaseProgram(Pointer program);
        int clReleaseMemObject(Pointer mem);
        int clReleaseCommandQueue(Pointer queue);
        int clReleaseContext(Pointer context);
    }
    static final class OpenCL implements AutoCloseable {
        CL api;
        String name;
        Pointer context,queue,program,runs,triangles,input,output;
        Memory staging,arg;
        ByteBuffer bytes;
        static final int OUT=1280*960+8;
        private static void check(int code){
            if(code!=0)throw new IllegalStateException("OpenCL error "+code);
        }
        private static Pointer valid(Pointer handle,int[] error){
            check(error[0]);
            if(handle==null)throw new IllegalStateException("Null OpenCL object");
            return handle;
        }
        void open(){
            if(!Platform.isWindows()||Native.POINTER_SIZE!=8)throw new IllegalStateException("Windows x64 required");
            api=Native.load(System.getenv("SystemRoot")+"\\System32\\OpenCL.dll",CL.class);
            Pointer[] platforms=new Pointer[16];
            int[] count={0},err={0};
            check(api.clGetPlatformIDs(platforms.length,platforms,count));
            Pointer device=null;
            String requested=System.getProperty("oasm.computeDevice","").toLowerCase(Locale.ROOT);
            int best=-1;
            for(Pointer platform:platforms)if(platform!=null){
                Pointer[] devices=new Pointer[16];
                if(api.clGetDeviceIDs(platform,4,devices.length,devices,count)!=0)continue; // GPU only
                for(Pointer d:devices)if(d!=null){
                    byte[] text=new byte[1024];
                    if(api.clGetDeviceInfo(d,0x102b,text.length,text,null)!=0)continue;
                    String label=Native.toString(text),key=label.toLowerCase(Locale.ROOT);
                    if(!key.contains(requested))continue;
                    int score=renderer.toLowerCase(Locale.ROOT).contains(key)?2:key.contains("nvidia")?1:0;
                    if(score>best){best=score;device=d;name=label;}
                }
            }
            if(device==null)throw new IllegalStateException("No matching OpenCL GPU");
            Pointer[] list={device};
            context=valid(api.clCreateContext(null,1,list,null,null,err),err);
            queue=valid(api.clCreateCommandQueue(context,device,0,err),err);
            program=valid(api.clCreateProgramWithSource(context,1,new String[]{GameKernels.SOURCE},null,err),err);
            int status=api.clBuildProgram(program,1,list,"-cl-std=CL1.2 -cl-fp32-correctly-rounded-divide-sqrt",null,null);
            if(status!=0){
                byte[] log=new byte[8192];
                api.clGetProgramBuildInfo(program,device,0x1183,log.length,log,null);
                throw new IllegalStateException("OpenCL build "+status+" "+Native.toString(log));
            }
            runs=valid(api.clCreateKernel(program,"spans",err),err);
            triangles=valid(api.clCreateKernel(program,"raster",err),err);
            output=valid(api.clCreateBuffer(context,1,OUT,null,err),err);
            arg=new Memory(8);
            LogManager.getLogger("OpenAssembly").info("Private game shaders active on {}",name);
        }
        ByteBuffer buffer(int needed){
            if(needed<=0||needed>(16<<20))throw new IllegalArgumentException("Game shader batch too large");
            if(staging==null||staging.size()<needed){
                int size=Math.max(2<<20,Integer.highestOneBit(needed-1)<<1);
                if(staging!=null)staging.close();
                staging=new Memory(size);
                bytes=staging.getByteBuffer(0,size).order(ByteOrder.LITTLE_ENDIAN);
                if(input!=null){api.clReleaseMemObject(input);input=null;}
                int[] err={0};
                input=valid(api.clCreateBuffer(context,4,size,null,err),err);
            }
            return bytes.clear().limit(needed);
        }
        void run(Pointer kernel,int global,int local,int resultBytes){
            if(resultBytes<8||resultBytes>OUT||global<=0||bytes.position()!=bytes.limit())
                throw new IllegalArgumentException("Invalid compute buffer size");
            arg.setPointer(0,input);check(api.clSetKernelArg(kernel,0,8,arg));
            arg.setPointer(0,output);check(api.clSetKernelArg(kernel,1,8,arg));
            check(api.clEnqueueWriteBuffer(queue,input,1,0,bytes.limit(),staging,0,null,null));
            arg.setLong(0,0);
            check(api.clEnqueueFillBuffer(queue,output,arg,4,0,kernel==runs?resultBytes:8,0,null,null));
            check(api.clEnqueueNDRangeKernel(queue,kernel,1,null,new long[]{global},new long[]{local},0,null,null));
            check(api.clEnqueueReadBuffer(queue,output,1,0,resultBytes,staging,0,null,null));
        }
        ByteBuffer result(){return bytes.clear();}
        public void close(){
            if(staging!=null)staging.close();
            if(arg!=null)arg.close();
            if(input!=null)api.clReleaseMemObject(input);
            if(output!=null)api.clReleaseMemObject(output);
            if(triangles!=null)api.clReleaseKernel(triangles);
            if(runs!=null)api.clReleaseKernel(runs);
            if(program!=null)api.clReleaseProgram(program);
            if(queue!=null)api.clReleaseCommandQueue(queue);
            if(context!=null)api.clReleaseContext(context);
        }
    }
}
