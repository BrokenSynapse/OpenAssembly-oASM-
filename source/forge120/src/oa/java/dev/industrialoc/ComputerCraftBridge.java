package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicLong;

final class ComputerCraftBridge {
   private static final String ROOT = "dan200.computercraft.";
   private static final ComputerCraftBridge.Api API = load();
   private static final AtomicLong TASK_IDS = new AtomicLong();

   private static ComputerCraftBridge.Api load() {
      try {
         return new ComputerCraftBridge.Api();
      } catch (ClassNotFoundException var1) {
         return null;
      } catch (ReflectiveOperationException var2) {
         throw new IllegalStateException("Incompatible ComputerCraft peripheral API", var2);
      }
   }

   static PeripheralCalls.Endpoint find(Level world, BlockPos pos, Direction side, BlockPos host) throws Exception {
      if (API == null) {
         return null;
      } else {
         Object p = invoke(API.find, null, world, pos, side);
         return p == null ? null : endpoint(p, Objects.hash(world.dimension().location().toString().hashCode(), host) & 2147483647, pos.toString());
      }
   }

   static PeripheralCalls.Endpoint endpoint(final Object p, final int id, final String attachment) throws Exception {
      final String type = (String)invoke(API.type, p);
      final List<String> methods = Arrays.asList((String[])invoke(API.names, p));
      return new PeripheralAsync.Endpoint() {
         @Override
         public String type() {
            return type;
         }

         @Override
         public Collection<String> methods() {
            return methods;
         }

         @Override
         public void begin(String name, Object[] args, String event, PeripheralAsync.Ticket ticket) throws Exception {
            ComputerCraftBridge.Completion completion = new ComputerCraftBridge.Completion(event, ticket);
            Object access = ComputerCraftBridge.proxy(ComputerCraftBridge.API.computer, id, attachment, completion);
            Object context = ComputerCraftBridge.proxy(ComputerCraftBridge.API.context, id, attachment, completion);
            ComputerCraftBridge.invoke(ComputerCraftBridge.API.attach, p, access);
            ticket.onClose(() -> {
               try {
                  ComputerCraftBridge.invoke(ComputerCraftBridge.API.detach, p, access);
               } catch (Exception var3x) {
                  throw new IllegalStateException(var3x);
               }
            });
            Object[] result = this.dispatch(name, args, access, context);
            completion.bind(result);
         }

         @Override
         public Object[] call(String name, Object[] args) throws Exception {
            Object access = ComputerCraftBridge.proxy(ComputerCraftBridge.API.computer, id, attachment, null);
            Object context = ComputerCraftBridge.proxy(ComputerCraftBridge.API.context, id, attachment, null);
            ComputerCraftBridge.invoke(ComputerCraftBridge.API.attach, p, access);

            Object[] var5;
            try {
               var5 = this.dispatch(name, args, access, context);
            } finally {
               ComputerCraftBridge.invoke(ComputerCraftBridge.API.detach, p, access);
            }

            return var5;
         }

         private Object[] dispatch(String name, Object[] args, Object access, Object context) throws Exception {
            int index = methods.indexOf(name);
            if (index < 0) {
               throw new IllegalArgumentException("Unknown peripheral method " + name);
            } else {
               Object[] converted = new Object[args.length];

               for (int i = 0; i < args.length; i++) {
                  converted[i] = ComputerCraftBridge.argument(args[i]);
               }

               return (Object[])ComputerCraftBridge.invoke(ComputerCraftBridge.API.call, p, access, context, index, converted);
            }
         }
      };
   }

   private static Object proxy(Class<?> contract, int id, String attachment, ComputerCraftBridge.Completion completion) {
      return Proxy.newProxyInstance(contract.getClassLoader(), new Class[]{contract}, (self, method, args) -> {
         String s0$ = method.getName();
         switch (s0$) {
            case "getID":
               return id;
            case "getAttachmentName":
               return attachment;
            case "hashCode":
               return System.identityHashCode(self);
            case "equals":
               return self == args[0];
            case "toString":
               return "OpenAssembly peripheral attachment " + attachment;
            case "queueEvent":
               if (completion == null) {
                  throw new UnsupportedOperationException("Use an asynchronous peripheral call for events");
               }

               completion.receive((String)args[0], (Object[])args[1]);
               return null;
            case "issueMainThreadTask":
               long taskId = TASK_IDS.incrementAndGet();
               if (completion == null) {
                  invoke(API.execute, args[0]);
                  return taskId;
               } else {
                  if (completion.taskId != null) {
                     throw new UnsupportedOperationException("Multiple task completions in one call");
                  }

                  completion.taskId = taskId;

                  try {
                     Object[] result = (Object[])invoke(API.execute, args[0]);
                     Object[] event = new Object[2 + (result == null ? 0 : result.length)];
                     event[0] = taskId;
                     event[1] = true;
                     if (result != null) {
                        System.arraycopy(result, 0, event, 2, result.length);
                     }

                     completion.receive("task_complete", event);
                  } catch (Exception var12) {
                     completion.receive("task_complete", new Object[]{taskId, false, var12.getMessage()});
                  }

                  return taskId;
               }
            case "executeMainThreadTask":
               return invoke(API.execute, args[0]);
            default:
               throw new UnsupportedOperationException("oASM synchronous bridge cannot service " + method.getName());
         }
      });
   }

   private static Object argument(Object value) {
      if (value instanceof byte[]) {
         return new String((byte[])value, StandardCharsets.ISO_8859_1);
      } else if (value instanceof Number) {
         return ((Number)value).doubleValue();
      } else if (!(value instanceof Map)) {
         return value;
      } else {
         Map<Object, Object> out = new LinkedHashMap<>();

         for (Entry<?, ?> entry : ((Map<?,?>)value).entrySet()) {
            out.put(argument(entry.getKey()), argument(entry.getValue()));
         }

         return out;
      }
   }

   private static Object invoke(Method m, Object receiver, Object... args) throws Exception {
      try {
         return m.invoke(receiver, args);
      } catch (InvocationTargetException var5) {
         Throwable cause = var5.getCause();
         if (cause instanceof Exception) {
            throw (Exception)cause;
         } else if (cause instanceof Error) {
            throw (Error)cause;
         } else {
            throw var5;
         }
      }
   }

   private static final class Api {
      final Class<?> peripheral = Class.forName("dan200.computercraft.api.peripheral.IPeripheral");
      final Class<?> computer = Class.forName("dan200.computercraft.api.peripheral.IComputerAccess");
      final Class<?> context = Class.forName("dan200.computercraft.api.lua.ILuaContext");
      final Class<?> task = Class.forName("dan200.computercraft.api.lua.ILuaTask");
      final Method find = Class.forName("dan200.computercraft.ComputerCraft", false, this.peripheral.getClassLoader())
         .getMethod("getPeripheralAt", Level.class, BlockPos.class, Direction.class);
      final Method type = this.peripheral.getMethod("getType");
      final Method names = this.peripheral.getMethod("getMethodNames");
      final Method call = this.peripheral.getMethod("callMethod", this.computer, this.context, int.class, Object[].class);
      final Method attach = this.peripheral.getMethod("attach", this.computer);
      final Method detach = this.peripheral.getMethod("detach", this.computer);
      final Method execute = this.task.getMethod("execute");

      Api() throws ReflectiveOperationException {
      }
   }

   private static final class Completion {
      final String event;
      final PeripheralAsync.Ticket ticket;
      final Map<Object, byte[]> early = new HashMap<>();
      Object expected;
      Long taskId;

      Completion(String event, PeripheralAsync.Ticket ticket) {
         this.event = event;
         this.ticket = ticket;
      }

      private Object key(Object value) {
         return value instanceof Number ? ((Number)value).doubleValue() : value;
      }

      synchronized void receive(String name, Object[] args) {
         if (this.event.equals(name) && args != null && args.length != 0) {
            Object id = this.key(args[0]);
            if (id instanceof Number || id instanceof String) {
               if (this.expected == null || this.expected.equals(id)) {
                  if (this.expected != null || this.early.size() < 4) {
                     byte[] result = PeripheralCalls.pack(args);
                     if (this.expected == null) {
                        this.early.put(id, result);
                     } else {
                        this.ticket.encoded(result);
                     }
                  }
               }
            }
         }
      }

      synchronized void bind(Object[] reply) {
         Object id = this.event.equals("task_complete") && this.taskId != null ? this.taskId : (reply != null && reply.length > 0 ? reply[0] : null);
         if (!(id instanceof Number) && !(id instanceof String)) {
            throw new IllegalArgumentException("No completion correlation ID");
         } else {
            this.expected = this.key(id);
            byte[] result = this.early.get(this.expected);
            if (result != null) {
               this.ticket.encoded(result);
            }

            this.early.clear();
         }
      }
   }
}
