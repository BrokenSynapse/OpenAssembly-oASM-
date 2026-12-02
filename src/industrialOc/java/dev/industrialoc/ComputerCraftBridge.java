package dev.industrialoc;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Optional CC:Tweaked 1.12 synchronous peripheral provider. */
final class ComputerCraftBridge {
    private static final String ROOT = "dan200.computercraft.";
    private static final Api API = load();
    private static final java.util.concurrent.atomic.AtomicLong TASK_IDS = new java.util.concurrent.atomic.AtomicLong();

    private static Api load() {
        try {
            return new Api();
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (ReflectiveOperationException incompatible) {
            throw new IllegalStateException("Incompatible ComputerCraft peripheral API", incompatible);
        }
    }

    private static final class Api {
        final Class<?> peripheral, computer, context, task;
        final Method find, type, names, call, attach, detach, execute;
        Api() throws ReflectiveOperationException {
            peripheral = Class.forName(ROOT + "api.peripheral.IPeripheral");
            computer = Class.forName(ROOT + "api.peripheral.IComputerAccess");
            context = Class.forName(ROOT + "api.lua.ILuaContext");
            task = Class.forName(ROOT + "api.lua.ILuaTask");
            find = Class.forName(ROOT + "ComputerCraft", false, peripheral.getClassLoader())
                .getMethod("getPeripheralAt", World.class, BlockPos.class, EnumFacing.class);
            type = peripheral.getMethod("getType");
            names = peripheral.getMethod("getMethodNames");
            call = peripheral.getMethod("callMethod", computer, context, int.class, Object[].class);
            attach = peripheral.getMethod("attach", computer);
            detach = peripheral.getMethod("detach", computer);
            execute = task.getMethod("execute");
        }
    }

    static PeripheralCalls.Endpoint find(World world, BlockPos pos, EnumFacing side, BlockPos host) throws Exception {
        if (API == null) return null;
        Object p = invoke(API.find, null, world, pos, side);
        return p == null ? null : endpoint(p, Objects.hash(world.provider.getDimension(), host) & Integer.MAX_VALUE, pos.toString());
    }

    static PeripheralCalls.Endpoint endpoint(Object p, int id, String attachment) throws Exception {
        final String type = (String) invoke(API.type, p);
        final List<String> methods = Arrays.asList((String[]) invoke(API.names, p));
        return new PeripheralAsync.Endpoint() {
            public String type() { return type; }
            public Collection<String> methods() { return methods; }
            public void begin(String name,Object[] args,String event,PeripheralAsync.Ticket ticket) throws Exception {
                Completion completion=new Completion(event,ticket);
                Object access=proxy(API.computer,id,attachment,completion);
                Object context=proxy(API.context,id,attachment,completion);
                invoke(API.attach,p,access);
                ticket.onClose(()->{
                    try{invoke(API.detach,p,access);}catch(Exception e){throw new IllegalStateException(e);}
                });
                Object[] result=dispatch(name,args,access,context);
                completion.bind(result);
            }
            public Object[] call(String name, Object[] args) throws Exception {
                Object access=proxy(API.computer,id,attachment,null);
                Object context=proxy(API.context,id,attachment,null);
                invoke(API.attach,p,access);
                try{return dispatch(name,args,access,context);}
                finally{invoke(API.detach,p,access);}
            }
            private Object[] dispatch(String name,Object[] args,Object access,Object context)throws Exception{
                int index=methods.indexOf(name);
                if(index<0)throw new IllegalArgumentException("Unknown peripheral method "+name);
                Object[] converted=new Object[args.length];
                for(int i=0;i<args.length;i++)converted[i]=argument(args[i]);
                return (Object[])invoke(API.call,p,access,context,index,converted);
            }
        };
    }

    /** Match events to this attachment and the operation ID returned by the provider. */
    private static final class Completion {
        final String event;
        final PeripheralAsync.Ticket ticket;
        final Map<Object,byte[]> early=new HashMap<>();
        Object expected;
        Long taskId;
        Completion(String event,PeripheralAsync.Ticket ticket){this.event=event;this.ticket=ticket;}
        private Object key(Object value){return value instanceof Number?((Number)value).doubleValue():value;}
        synchronized void receive(String name,Object[] args){
            if(!event.equals(name) || args==null || args.length==0)return;
            Object id=key(args[0]);
            if(!(id instanceof Number || id instanceof String))return;
            if(expected!=null && !expected.equals(id))return;
            if(expected==null && early.size()>=4)return;
            byte[] result=PeripheralCalls.pack(args);
            if(expected==null)early.put(id,result);else ticket.encoded(result);
        }
        synchronized void bind(Object[] reply){
            Object id=event.equals("task_complete") && taskId!=null?taskId:reply!=null && reply.length>0?reply[0]:null;
            if(!(id instanceof Number || id instanceof String))throw new IllegalArgumentException("No completion correlation ID");
            expected=key(id);
            byte[] result=early.get(expected);
            if(result!=null)ticket.encoded(result);
            early.clear();
        }
    }

    private static Object proxy(Class<?> contract,int id,String attachment,Completion completion) {
        return Proxy.newProxyInstance(contract.getClassLoader(), new Class<?>[]{contract}, (self, method, args) -> {
            switch (method.getName()) {
                case "getID": return id;
                case "getAttachmentName": return attachment;
                case "hashCode": return System.identityHashCode(self);
                case "equals": return self == args[0];
                case "toString": return "OpenAssembly peripheral attachment " + attachment;
                case "queueEvent":
                    if(completion==null)throw new UnsupportedOperationException("Use an asynchronous peripheral call for events");
                    completion.receive((String)args[0],(Object[])args[1]);return null;
                case "issueMainThreadTask":
                    long taskId=TASK_IDS.incrementAndGet();
                    if(completion==null){invoke(API.execute,args[0]);return taskId;}
                    if(completion.taskId!=null)throw new UnsupportedOperationException("Multiple task completions in one call");
                    completion.taskId=taskId;
                    try{
                        Object[] result=(Object[])invoke(API.execute,args[0]);
                        Object[] event=new Object[2+(result==null?0:result.length)];
                        event[0]=taskId;event[1]=true;
                        if(result!=null)System.arraycopy(result,0,event,2,result.length);
                        completion.receive("task_complete",event);
                    }catch(Exception failure){completion.receive("task_complete",new Object[]{taskId,false,failure.getMessage()});}
                    return taskId;
                case "executeMainThreadTask": return invoke(API.execute, args[0]);
                default: throw new UnsupportedOperationException("oASM synchronous bridge cannot service " + method.getName());
            }
        });
    }

    private static Object argument(Object value) {
        if (value instanceof byte[]) return new String((byte[]) value, StandardCharsets.ISO_8859_1);
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof Map) {
            Map<Object,Object> out = new LinkedHashMap<>();
            for (Map.Entry<?,?> entry : ((Map<?,?>) value).entrySet())
                out.put(argument(entry.getKey()), argument(entry.getValue()));
            return out;
        }
        return value;
    }

    private static Object invoke(Method m, Object receiver, Object... args) throws Exception {
        try {
            return m.invoke(receiver, args);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw failure;
        }
    }
}
