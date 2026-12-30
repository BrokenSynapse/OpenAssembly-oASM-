package dev.industrialoc;



import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.lang.reflect.Array;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;

final class PeripheralCalls {
   static final int LIMIT = 32768;

   private static void bytes(ByteBuf out, byte[] data) throws IOException {
      if (data.length > 32764) {
         throw new IOException("Peripheral string too large");
      } else {
         out.writeShort(data.length).writeBytes(data);
      }
   }

   private static byte[] bytes(ByteBuf in) throws IOException {
      int n = in.readUnsignedShort();
      if (n > in.readableBytes()) {
         throw new IOException("Invalid peripheral string");
      } else {
         byte[] result = new byte[n];
         in.readBytes(result);
         return result;
      }
   }

   private static Object read(ByteBuf in, int depth) throws IOException {
      if (depth > 8) {
         throw new IOException("Peripheral argument nesting limit");
      } else {
         switch (in.readUnsignedByte()) {
            case 0:
               return null;
            case 1:
               return false;
            case 2:
               return true;
            case 3:
               return in.readLong();
            case 4:
               double value = in.readDouble();
               if (!Double.isFinite(value)) {
                  throw new IOException("Non-finite number");
               }

               return value;
            case 5:
               return bytes(in);
            case 6:
               int n = in.readUnsignedShort();
               if (n > 1024) {
                  throw new IOException("Peripheral table too large");
               } else {
                  Map<Object, Object> map = new LinkedHashMap<>();

                  while (n-- > 0) {
                     Object key = read(in, depth + 1);
                     if (key instanceof byte[]) {
                        key = new String((byte[])key, StandardCharsets.UTF_8);
                     }

                     if (key == null || key instanceof Map || map.containsKey(key)) {
                        throw new IOException("Invalid peripheral table key");
                     }

                     map.put(key, read(in, depth + 1));
                  }

                  return map;
               }
            default:
               throw new IOException("Invalid peripheral argument type");
         }
      }
   }

   private static void write(ByteBuf out, Object v, int depth) throws IOException {
      if (depth > 8) {
         throw new IOException("Peripheral result nesting limit");
      } else {
         if (v == null) {
            out.writeByte(0);
         } else if (v instanceof Boolean) {
            out.writeByte((Boolean)v ? 2 : 1);
         } else if (v instanceof Byte || v instanceof Short || v instanceof Integer || v instanceof Long) {
            out.writeByte(3).writeLong(((Number)v).longValue());
         } else if (v instanceof Number) {
            out.writeByte(4).writeDouble(((Number)v).doubleValue());
         } else if (v instanceof String || v instanceof byte[]) {
            out.writeByte(5);
            bytes(out, v instanceof String ? ((String)v).getBytes(StandardCharsets.UTF_8) : (byte[])v);
         } else if (v instanceof Map<?, ?> map) {
            if (map.size() > 1024) {
               throw new IOException("Peripheral table too large");
            }

            out.writeByte(6).writeShort(map.size());

            for (Entry<?, ?> e : map.entrySet()) {
               write(out, e.getKey(), depth + 1);
               write(out, e.getValue(), depth + 1);
            }
         } else {
            if (!v.getClass().isArray() && !(v instanceof Collection)) {
               throw new IOException("Unsupported peripheral result type");
            }

            if (v instanceof Collection && ((Collection)v).size() > 1024) {
               throw new IOException("Peripheral array too large");
            }

            Object sequence = v instanceof Collection ? ((Collection)v).toArray() : v;
            int n = Array.getLength(sequence);
            if (n > 1024) {
               throw new IOException("Peripheral array too large");
            }

            out.writeByte(6).writeShort(n);

            for (int i = 0; i < n; i++) {
               write(out, i + 1, depth + 1);
               write(out, Array.get(sequence, i), depth + 1);
            }
         }
      }
   }

   static byte[] pack(Object[] values) {
      ByteBuf out = Unpooled.buffer(128, 32768);

      byte[] encoded;
      try {
         int count = values == null ? 0 : values.length;
         if (count > 255) {
            throw new IOException("Too many result values");
         }

         out.writeByte(1).writeByte(count);

         for (int i = 0; i < count; i++) {
            write(out, values[i], 0);
         }

         encoded = new byte[out.readableBytes()];
         out.readBytes(encoded);
         return encoded;
      } catch (Exception var8) {
         encoded = oversizedResult();
      } finally {
         out.release();
      }

      return encoded;
   }

   private static byte[] oversizedResult() {
      byte[] message = "Result exceeds wire format limits after invocation".getBytes(StandardCharsets.UTF_8);
      byte[] error = new byte[message.length + 3];
      error[2] = (byte)message.length;
      System.arraycopy(message, 0, error, 3, message.length);
      return error;
   }

   static boolean reactorPhase(byte[] packet) {
      if (packet.length == 0) {
         return false;
      } else {
         ByteBuf in = Unpooled.wrappedBuffer(packet);

         try {
            int op = in.readUnsignedByte();
            if (op == 4) {
               int count = in.readUnsignedByte();
               if (count > 4) {
                  return false;
               } else {
                  for (int i = 0; i < count; i++) {
                     byte[] request = bytes(in);
                     if (request.length > 0 && request[0] == 2 && reactorPhase(request)) {
                        return true;
                     }
                  }

                  return false;
               }
            } else if (op != 2) {
               return false;
            } else {
               bytes(in);
               String var13 = new String(bytes(in), StandardCharsets.UTF_8);

               return switch (var13) {
                  case "getControlInfo", "getReactorInfo", "getReactorInfoLong", "setPhaseCompression", "setDraconicExportLimit", "setDraconicFieldTopUp", "setFlowOverride", "setOverrideEnabled" -> true;
                  default -> false;
               };
            }
         } catch (IndexOutOfBoundsException | IOException var10) {
            return false;
         } finally {
            in.release();
         }
      }
   }

   static byte[] execute(byte[] packet, PeripheralCalls.Discovery bus) {
      return execute(packet, bus, null);
   }

   static byte[] execute(byte[] packet, PeripheralCalls.Discovery bus, PeripheralAsync async) {
      ByteBuf in = Unpooled.wrappedBuffer(packet);
      ByteBuf out = Unpooled.buffer(128, 32768);

      try {
         int op = in.readUnsignedByte();
         if (op == 6) {
            if (async == null || in.readableBytes() != 8) {
               throw new IOException("Invalid token poll");
            }

            out.writeBytes(pack(async.poll(in.readLong())));
         } else if (op == 4) {
            int count = in.readUnsignedByte();
            if (packet.length > 32768 || count < 1 || count > 4) {
               throw new IOException("Invalid batch size");
            }

            byte[][] requests = new byte[count][];

            for (int i = 0; i < count; i++) {
               requests[i] = bytes(in);
               if (requests[i].length == 0 || requests[i][0] != 2) {
                  throw new IOException("Expected invoke in batch");
               }
            }

            if (in.isReadable()) {
               throw new IOException("Trailing batch bytes");
            }

            Object[] replies = new Object[count];

            for (int ix = 0; ix < count; ix++) {
               byte[] reply = execute(requests[ix], bus);
               replies[ix] = reply.length <= 7900 ? reply : oversizedResult();
            }

            out.writeByte(1).writeByte(count);

            for (Object reply : replies) {
               write(out, reply, 0);
            }
         } else {
            label364: {
               if (packet.length <= 32768 && op <= 5 && (op != 0 || !in.isReadable())) {
                  Map<String, PeripheralCalls.Endpoint> visible = bus.discover();
                  Object[] result;
                  if (op == 0) {
                     Map<String, String> types = new TreeMap<>();

                     for (Entry<String, PeripheralCalls.Endpoint> e : visible.entrySet()) {
                        types.put(e.getKey(), e.getValue().type());
                     }

                     result = new Object[]{types};
                  } else {
                     PeripheralCalls.Endpoint e = visible.get(new String(bytes(in), StandardCharsets.UTF_8));
                     if (e == null) {
                        throw new IOException("Peripheral disconnected");
                     }

                     if (op != 1 && op != 3) {
                        if (op != 2 && op != 5) {
                           throw new IOException("Unknown peripheral request");
                        }

                        String name = new String(bytes(in), StandardCharsets.UTF_8);
                        if (!e.methods().contains(name)) {
                           throw new IOException("Unknown peripheral method");
                        }

                        String event = op == 5 ? new String(bytes(in), StandardCharsets.UTF_8) : "";
                        int timeout = op == 5 ? in.readUnsignedShort() : 0;
                        Object[] args = new Object[in.readUnsignedByte()];

                        for (int ix = 0; ix < args.length; ix++) {
                           args[ix] = read(in, 0);
                        }

                        if (in.isReadable()) {
                           throw new IOException("Trailing argument bytes");
                        }

                        if (op == 5) {
                           if (async == null || !(e instanceof PeripheralAsync.Endpoint)) {
                              throw new IOException("No event completion interface");
                           }

                           result = new Object[]{async.accept((PeripheralAsync.Endpoint)e, name, args, event, timeout)};
                        } else {
                           result = e.call(name, args);
                        }
                     } else {
                        if (in.isReadable()) {
                           throw new IOException("Trailing request bytes");
                        }

                        if (op == 1) {
                           result = new Object[]{e.methods()};
                        } else {
                           Map<String, String> policies = new TreeMap<>();

                           for (String m : e.methods()) {
                              policies.put(m, e.replay(m));
                           }

                           result = new Object[]{policies};
                        }
                     }
                  }

                  int n = result == null ? 0 : result.length;
                  if (n > 255) {
                     throw new IOException("Too many peripheral results");
                  }

                  out.writeByte(1).writeByte(n);
                  int ix = 0;

                  while (true) {
                     if (ix >= n) {
                        break label364;
                     }

                     write(out, result[ix], 0);
                     ix++;
                  }
               }

               throw new IOException("Invalid peripheral request");
            }
         }
      } catch (Exception var17) {
         out.clear();
         out.writeByte(0);
         String reason = var17.getMessage() == null ? var17.getClass().getSimpleName() : var17.getMessage();
         byte[] msg = reason.substring(0, Math.min(256, reason.length())).getBytes(StandardCharsets.UTF_8);
         out.writeShort(msg.length).writeBytes(msg);
      } finally {
         in.release();
      }

      byte[] resultx = new byte[out.readableBytes()];
      out.readBytes(resultx);
      out.release();
      return resultx;
   }

   interface Discovery {
      Map<String, PeripheralCalls.Endpoint> discover() throws Exception;
   }

   interface Endpoint {
      default String replay(String method) {
         return "at-least-once";
      }

      String type();

      Collection<String> methods();

      Object[] call(String var1, Object[] var2) throws Exception;
   }
}
