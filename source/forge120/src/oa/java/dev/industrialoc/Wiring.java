package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.Event.Result;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;

final class Wiring {
   static final int SOCKET = -6;
   static final int MACHINE = -7;
   static final int SPEAKER = -8;
   static final int DAC = -9;
   static final int PLATE = -10;
   static final String KEY = "OasmLead";
   static final Wiring.Jack NONE = new Wiring.Jack("", 0, false);
   static final Map<PatchLinks.Link, Wiring.Window> traffic = Collections.synchronizedMap(new WeakHashMap<>());

   static Media media(Item var0) {
      return Media.find(HardwareItems.spec(var0, "Media"));
   }

   static Item equivalent(Item var0) {
      Media var1 = media(var0);
      if (var1 == null) {
         return var0;
      } else {
         return var1.mbps > 0 ? ServerRack.PATCH : (var1 != Media.SVIDEO && var1 != Media.COMPOSITE ? var0 : ServerRack.VGA);
      }
   }

   static Item module(Item var0) {
      return HardwareItems.spec(var0, "Module").isEmpty() ? var0 : ServerRack.SWITCH;
   }

   static Item drop(Item var0, PatchLinks.Link var1) {
      if (var1.lead != null && !var1.lead.isEmpty()) {
         for (Item var3 : HardwareItems.items()) {
            if (var1.lead.equals(HardwareItems.spec(var3, "Media"))) {
               return var3;
            }
         }
      }

      return var0;
   }

   static void save(CompoundTag var0, PatchLinks.Link var1) {
      if (var1.lead != null) {
         var0.putString("OasmLead", var1.lead);
      }
   }

   static void load(PatchLinks.Link var0, CompoundTag var1) {
      var0.lead = var1.getString("OasmLead");
   }

   static void mark(PatchLinks.Link var0, Player var1) {
      Media var2 = media(var1.getMainHandItem().getItem());
      var0.lead = var2 == null ? "" : var2.name();
   }

   static Wiring.Jack breakout(int var0, Media var1) {
      if (var0 == 0) {
         return new Wiring.Jack("DA15", 0, false);
      } else {
         return var0 >= 1 && var0 <= 7 ? new Wiring.Jack(var1.plug, 0, true) : NONE;
      }
   }

   static String channelLabel(Wiring.Jack var0, int var1) {
      return var0.source && var1 >= 1 && var1 <= 7 && (var0.kind.equals("TRS") || var0.kind.equals("RCA"))
         ? " (" + var0.kind + " " + var1 + " - " + GameAudio.channel[var1] + ")"
         : "";
   }

   static boolean machine(Block var0) {
      return var0 == IndustrialOC.CASE || var0 == IndustrialOC.GPU_SERVER || var0 == IndustrialOC.MONITOR || var0 == IndustrialOC.CRT;
   }

   static Wiring.Jack jack(Level var0, PatchLinks.End var1) {
      if (!var0.hasChunkAt(var1.pos)) {
         return NONE;
      } else if (var1.bay == -11) {
         return DeskInput.present(var0, var1) ? new Wiring.Jack("PS/2", 0, true) : NONE;
      } else if (var1.bay == -12) {
         return var1.port >= 0 && var1.port <= 1 && var0.getBlockState(var1.pos).getBlock() == IndustrialOC.CASE
            ? new Wiring.Jack("PS/2", 0, false)
            : NONE;
      } else if (var1.bay == -10) {
         return var0.getBlockState(var1.pos).getBlock() instanceof Outlet var8 && var8 != Outlet.INSTANCE && var1.port >= 0 && var1.port <= 1
            ? new Wiring.Jack(var8.plug, 100000, false)
            : NONE;
      } else if (var1.bay == -6 || var1.bay == -7) {
         BlockEntity var7 = var0.getBlockEntity(var1.pos);
         return (var1.bay == -6 ? var7 instanceof Outlet.Socket : var7 instanceof RackTile || machine(var0.getBlockState(var1.pos).getBlock()))
            ? new Wiring.Jack("IEC", 0, var1.bay == -6)
            : NONE;
      } else if (var1.bay == -9 && DriveStack.dac(var0.getBlockState(var1.pos))) {
         return breakout(var1.port, Media.TRS);
      } else if (var1.bay == -8) {
         Block var6 = var0.getBlockState(var1.pos).getBlock();
         if (var6 instanceof DeskAudio var11) {
            return var11 != DeskAudio.DAC && var1.port == 0 ? new Wiring.Jack(var11.input.plug, 0, false) : NONE;
         } else if (var6 == IndustrialOC.CRT) {
            int var10 = CrtDesk.type(CrtDesk.pair(var0, var1.pos), var1.port);
            return var10 == 0 ? NONE : new Wiring.Jack(DeskAudio.SPEAKERS.get(var10 - 1).input.plug, 0, false);
         } else {
            return var6 == IndustrialOC.SPEAKER ? new Wiring.Jack("*", 0, false) : NONE;
         }
      } else if (var1.bay < 0) {
         return PatchLinks.valid(var0, var1) ? (var1.bay == -5 ? new Wiring.Jack("F", 1000, true) : new Wiring.Jack("RJ45", 100, false)) : NONE;
      } else {
         RackBlade var2 = var1.blade(var0);
         if (var2 == null) {
            return NONE;
         } else if (var2.isSwitch()) {
            String var9 = HardwareItems.spec(var2.module.getItem(), "Module");

            return switch (var9) {
               case "router", "gateway" -> var1.port == 0
                  ? new Wiring.Jack("F", var9.equals("router") ? 100 : 1000, false)
                  : (var9.equals("router") ? new Wiring.Jack("RJ45", 1000, false) : new Wiring.Jack("QSFP", 100000, false));
               case "fabric" -> var1.port < 4 ? new Wiring.Jack("QSFP", 100000, false) : new Wiring.Jack("RJ45", 40000, false);
               case "trs_box", "rca_box" -> breakout(var1.port, var9.equals("trs_box") ? Media.TRS : Media.RCA);
               default -> new Wiring.Jack("RJ45", 1000, false);
            };
         } else if (var1.port != 60 && var1.port != 61) {
            Integer var3 = Backplane.of(var2).slots.get(var1.port);
            if (var3 == null) {
               return NONE;
            } else {
               Item var4 = var3 == 0 ? var2.board() : var2.parts.getStackInSlot(var3).getItem();
               String var5 = HardwareItems.spec(var4, "Jack");
               if (var5.isEmpty() && var1.port < 0) {
                  var5 = "VGA";
               }

               return new Wiring.Jack(var5, (int)HardwareItems.number(var4, "Mbps", 0.0), var1.port >= 40 || var1.port < 0);
            }
         } else {
            return Backplane.of(var2).jack(var1.port) == null ? NONE : new Wiring.Jack("PS/2", 0, false);
         }
      }
   }

   static int rate(Level var0, PatchLinks.Link var1) {
      return var1 == null ? 0 : rate(var1, jack(var0, var1.a), jack(var0, var1.b));
   }

   static int rate(PatchLinks.Link var0, Wiring.Jack var1, Wiring.Jack var2) {
      if (var0.lead != null && !var0.lead.isEmpty()) {
         Media var3 = Media.find(var0.lead);
         return var3 == null ? 0 : var3.rate(var1.kind, var1.speed, var2.kind, var2.speed, var0.a.point.distanceTo(var0.b.point));
      } else if (var1.speed == 0 || var2.speed == 0) {
         return 0;
      } else {
         return var0.a.bay != -5 && var0.b.bay != -5
            ? Media.CAT5E.rate(var1.kind, var1.speed, var2.kind, var2.speed, var0.a.point.distanceTo(var0.b.point))
            : 10;
      }
   }

   static PatchLinks.Link through(PatchLinks var0, PatchLinks.End var1, Level var2, int var3) {
      return through(var0, var1, var2, var3, var1x -> jack(var2, var1x));
   }

   static PatchLinks.Link through(PatchLinks var0, PatchLinks.End var1, Level var2, int var3, Function<PatchLinks.End, Wiring.Jack> var4) {
      return through(var0, var1, var2, var3, var4, null);
   }

   static PatchLinks.Link through(PatchLinks var0, PatchLinks.End var1, Level var2, int var3, Function<PatchLinks.End, Wiring.Jack> var4, int[] var5) {
      PatchLinks.End var6 = var1;
      ArrayList<PatchLinks.Link> var7 = new ArrayList<>();
      int var8 = Integer.MAX_VALUE;

      while (true) {
         PatchLinks.Link var9 = var0.occupied(var6);
         if (var9 == null || var7.contains(var9)) {
            return null;
         }

         int var10 = rate(var9, (Wiring.Jack)var4.apply(var9.a), (Wiring.Jack)var4.apply(var9.b));
         if (var10 <= 0) {
            return null;
         }

         var8 = Math.min(var8, var10);
         var7.add(var9);
         PatchLinks.End var11 = var9.a.same(var6) ? var9.b : var9.a;
         if (var11.bay != -10) {
            if (var1.id.equals(var11.id)) {
               return null;
            }

            if (var7.size() > 1) {
               Wiring.Jack var12 = (Wiring.Jack)var4.apply(var1);
               Wiring.Jack var13 = (Wiring.Jack)var4.apply(var11);
               if (!var12.kind.equals(var13.kind) || var12.kind.equals("F") && var12.source == var13.source) {
                  return null;
               }
            }

            if (var3 > 0) {
               long var17 = var2.getGameTime();

               for (PatchLinks.Link var15 : var7) {
                  Wiring.Window var16 = traffic.computeIfAbsent(var15, var0x -> new Wiring.Window());
                  if ((var16.tick == var17 ? var16.bytes : 0L) + var3 > var8 * 6250L) {
                     return null;
                  }
               }

               for (PatchLinks.Link var19 : var7) {
                  traffic.get(var19).send(var17, var8, var3);
               }
            }

            if (var5 != null) {
               var5[0] = var8;
            }

            return var7.size() == 1 ? var9 : new PatchLinks.Link(var1, var11);
         }

         var6 = fixed(var11.pos, -10, 1 - var11.port, Direction.NORTH);
      }
   }

   static boolean accepts(Wiring.Jack var0, Media var1) {
      return var1 == null
         ? var0.kind.equals("RJ45")
         : var0.kind.equals(var1.plug) || var0.kind.equals("*") && (var1 == Media.TRS || var1 == Media.RCA || var1 == Media.OPTICAL);
   }

   static boolean pair(Level var0, PatchLinks.Link var1, Media var2) {
      Wiring.Jack var3 = jack(var0, var1.a);
      Wiring.Jack var4 = jack(var0, var1.b);
      if (accepts(var3, var2) && accepts(var4, var2)) {
         if (var2 == Media.PS2 && var1.a.port % 60 != var1.b.port % 60) {
            return false;
         } else if (var1.a.point.distanceTo(var1.b.point) > (var2 == null ? 16 : var2.length)) {
            return false;
         } else {
            return var2 != null && var2.mbps <= 0
               ? var3.source != var4.source
               : rate(var0, var1) > 0 && (var2 != Media.RG11 || var1.a.bay == -10 || var1.b.bay == -10 || var3.source != var4.source);
         }
      } else {
         return false;
      }
   }

   static double video(double var0, Player var2, PatchLinks.End var3) {
      Media var4 = media(var2.getMainHandItem().getItem());
      String var5 = jack(var2.level(), var3).kind;
      return (var4 == null ? !var5.equals("VGA") || !(var0 <= 16.0) : !var5.equals(var4.plug) || !(var0 <= var4.length)) ? 100.0 : 0.0;
   }

   static void click(PatchLinks var0, Player var1, PatchLinks.End var2) {
      Level var3 = var1.level();
      if (var3.mayInteract(var1, var2.pos)) {
         CompoundTag var4 = var1.getPersistentData();
         PatchLinks.Link var5 = var0.occupied(var2);
         if (var5 != null) {
            if (var3.mayInteract(var1, var5.a.pos) && var3.mayInteract(var1, var5.b.pos)) {
               var0.remove(var3, var5);
               ServerRack.give(var1, new ItemStack(var5.cable()));
               var4.remove("OasmLead");
            }
         } else {
            Item var6 = var1.getMainHandItem().getItem();
            Media var7 = media(var6);
            if (var6 == ServerRack.PATCH || var7 != null) {
               String var8 = var7 == null ? "patch" : var7.name();
               int var9 = var3.dimension().location().toString().hashCode();
               Wiring.Jack var10 = jack(var3, var2);
               if (!accepts(var10, var7)) {
                  ServerRack.say(var1, "Wrong connector for this port");
               } else if (var4.contains("OasmLead") && var8.equals(var4.getString("OasmLeadType")) && var4.getInt("OasmLeadDim") == var9) {
                  PatchLinks.End var11 = new PatchLinks.End(var4.getCompound("OasmLead"));
                  var4.remove("OasmLead");
                  if (var7 == Media.PS2 && var11.bay == -11 && var2.bay == -11) {
                     var4.put("OasmLead", var2.save());
                     ServerRack.say(var1, var2.port == 0 ? "Keyboard selected. Click the purple PS/2 port." : "Mouse selected. Click the green PS/2 port.");
                  } else if (var7 == Media.PS2 && var11.bay == -11 && var2.bay != -11 && var11.port != var2.port % 60 && DeskInput.present(var3, var11)) {
                     var4.put("OasmLead", var11.save());
                     ServerRack.say(var1, var11.port == 0 ? "Use the purple PS/2 keyboard port." : "Use the green PS/2 mouse port.");
                  } else {
                     PatchLinks.Link var12 = new PatchLinks.Link(var11, var2);
                     mark(var12, var1);
                     if (!var11.id.equals(var2.id) && var0.occupied(var11) == null && var3.mayInteract(var1, var11.pos) && pair(var3, var12, var7)) {
                        var0.wires.add(var12);
                        var0.setDirty();
                        var12.sync(var3);
                        var1.getMainHandItem().shrink(1);
                        int var13 = rate(var3, var12);
                        String var14 = var10.source ? channelLabel(var10, var2.port) : channelLabel(jack(var3, var11), var11.port);
                        ServerRack.say(
                           var1,
                           var7 == Media.PS2
                              ? (var2.port % 60 == 0 ? "PS/2 keyboard connected" : "PS/2 mouse connected")
                              : (var13 > 0 ? "Link up at " + var13 + " Mbps" : "Cable connected" + var14)
                        );
                     } else {
                        ServerRack.say(var1, "Check cable length, port direction and hardware");
                     }
                  }
               } else {
                  var4.put("OasmLead", var2.save());
                  var4.putString("OasmLeadType", var8);
                  var4.putInt("OasmLeadDim", var9);
                  ServerRack.say(var1, "First port selected" + channelLabel(var10, var2.port));
               }
            }
         }
      }
   }

   static UUID fixedId(BlockPos pos, int bay) {
      // FireWire addresses its peripheral sockets by position and port.
      if (bay == -3) return new UUID(0L, 0L);
      return UUID.nameUUIDFromBytes((WorldPosition.key(pos) + "/" + bay).getBytes(StandardCharsets.UTF_8));
   }

   static PatchLinks.End fixed(BlockPos var0, int var1, int var2, Direction var3) {
      double var4 = var1 == -6 ? (var2 == 0 ? 0.59 : 0.41) : (var1 == -7 ? 0.84 : 0.5);
      return new PatchLinks.End(
         var0,
         var1,
         var2,
         fixedId(var0, var1),
         new Vec3(
            var0.getX() + 0.5 + var3.getStepX() * 0.535, var0.getY() + var4, var0.getZ() + 0.5 + var3.getStepZ() * 0.535
         )
      );
   }

   static float screenY(float var0, Level var1, BlockPos var2) {
      return var1.getBlockState(var2).getBlock() == IndustrialOC.CRT ? (float)(var0 / 0.625) : var0;
   }

   static int speakerOrientation(PatchLinks.End var0, Level var1) {
      if (var0.bay == -11 && var1 != null && var1.hasChunkAt(var0.pos)) {
         Direction var5 = ((Direction)var1.getBlockState(var0.pos).getValue(FacingHardwareBlock.FACING)).getOpposite();

         return 8 | switch (var5) {
            case EAST -> 1;
            case WEST -> 2;
            case SOUTH -> 3;
            default -> 4;
         };
      } else if (var0.bay == -8 && var0.port >= 0 && var0.port <= 1 && var1 != null && var1.hasChunkAt(var0.pos)) {
         BlockState var2 = var1.getBlockState(var0.pos);
         if (var2.getBlock() != IndustrialOC.CRT) {
            return 0;
         } else {
            Direction var3 = ((Direction)var2.getValue(FacingHardwareBlock.FACING)).getOpposite();

            byte var4 = switch (var3) {
               case EAST -> 1;
               case WEST -> 2;
               case SOUTH -> 3;
               case NORTH -> 4;
               default -> 0;
            };
            return var4 | var0.port + 1 << 4;
         }
      } else {
         return 0;
      }
   }

   static void realign(PatchLinks.End var0, Level var1) {
      if ((var0.bay == -11 || var0.bay == -12) && var1 != null && var1.hasChunkAt(var0.pos)) {
         BlockState var15 = var1.getBlockState(var0.pos);
         if (var0.bay == -11 ? DeskInput.present(var1, var0) : var15.getBlock() == IndustrialOC.CASE) {
            DeskInput.align(var0, var15, var1);
         }
      } else if ((var0.bay == -2 || var0.bay == -7 || var0.bay == -3 || var0.bay == -8 || var0.bay == -9) && var1.hasChunkAt(var0.pos)) {
         BlockState var2 = var1.getBlockState(var0.pos);
         Block var3 = var2.getBlock();
         if (var0.bay == -8 && var3 == IndustrialOC.CRT) {
            var0.point = CrtDesk.point(var0.pos, ((Direction)var2.getValue(FacingHardwareBlock.FACING)).getOpposite(), var0.port, true);
         } else if (!(var3 instanceof DeskAudio) && (var0.bay != -9 || !DriveStack.raised(var2))) {
            if (var0.bay == -7 && var3 instanceof SizedRack && var1.getBlockEntity(var0.pos) instanceof RackTile var17) {
               Direction var20 = ((Direction)var2.getValue(FacingHardwareBlock.FACING)).getOpposite();
               double var22 = SizedRack.inletX(var17) - 0.5;
               var0.point = new Vec3(
                  var0.pos.getX() + 0.5 + 0.516 * var20.getStepX() + var22 * var20.getStepZ(),
                  var0.pos.getY() + 0.0625,
                  var0.pos.getZ() + 0.5 + 0.516 * var20.getStepZ() - var22 * var20.getStepX()
               );
            } else if (var0.bay != -3) {
               boolean var16 = var3 instanceof DesktopCaseBlock;
               if (var16 || var3 == IndustrialOC.CRT) {
                  Direction var19 = ((Direction)var2.getValue(FacingHardwareBlock.FACING)).getOpposite();
                  boolean var21 = var3 == IndustrialOC.MIDBOX;
                  double var24 = var0.bay == -2 ? 0.0 : (var16 ? (var21 ? 6.4 : 11.1) : 10.5) / 16.0 - 0.5;
                  double var25 = var0.bay == -2 ? 0.5 : (var16 ? (var21 ? 13.44 : 2.35) : 5.55) / 16.0;
                  double var26 = var16 ? 0.516 : 0.515;
                  double var13 = var16 ? 0.0 : 0.17;
                  var0.point = new Vec3(
                     var0.pos.getX() + var13 * var19.getStepX() + Desk.axis(0.5 + var26 * var19.getStepX() + var24 * var19.getStepZ()),
                     var0.pos.getY() + var25 * 0.625,
                     var0.pos.getZ() + var13 * var19.getStepZ() + Desk.axis(0.5 + var26 * var19.getStepZ() - var24 * var19.getStepX())
                  );
               }
            } else if (var3 instanceof DriveBlock) {
               boolean var4 = var3 == IndustrialOC.STACK && var0.port >= 18;
               boolean var18 = var3 == IndustrialOC.FLOPPY || var3 == IndustrialOC.STACK && var4 != (Boolean)var2.getValue(DriveBlock.HIGH);
               Direction var6 = ((Direction)var2.getValue(FacingHardwareBlock.FACING)).getOpposite();
               if (var3 instanceof WideDrive var23) {
                  var23.align(var2, var0, var6);
               } else {
                  double var7 = var18 ? 0.75 : 0.875;
                  double var9 = var7 * (var0.port % 2 == 0 ? -0.27 : -0.13);
                  double var11 = var7 / 2.0 + 0.005;
                  var0.point = new Vec3(
                     var0.pos.getX() + 0.5 + 0.375 * (var6.getStepX() * var11 + var6.getStepZ() * var9),
                     var0.pos.getY() + DriveStack.lift(var2) + 0.375 * (var4 ? 0.375 : 0.125),
                     var0.pos.getZ() + 0.5 + 0.375 * (var6.getStepZ() * var11 - var6.getStepX() * var9)
                  );
               }
            }
         } else {
            DeskAudio.align(var0, ((Direction)var2.getValue(FacingHardwareBlock.FACING)).getOpposite());
            if (var0.bay == -9) {
               var0.point = new Vec3(var0.point.x, var0.point.y + DriveStack.dacY(var2), var0.point.z);
            }
         }
      }
   }

   static AABB bounds(BlockState var0, boolean var1, boolean var2) {
      Direction var3 = (Direction)var0.getValue(FacingHardwareBlock.FACING);
      double var4 = Desk.axis(var2 ? 0.015625 : (var1 ? 0.1875 : 0.3125));
      double var6 = Desk.axis(0.0);
      double var8 = 0.625 * (var2 ? 0.96875 : (var1 ? 1.0 : 0.9375));
      if (var3.getStepX() != 0) {
         double var10 = var4;
         var4 = var6;
         var6 = var10;
      }

      return new AABB(var4, 0.0, var6, 1.0 - var4, var8, 1.0 - var6);
   }

   static boolean interact(RightClickBlock var0) {
      if (var0.getHand() == InteractionHand.MAIN_HAND && var0.getFace() != null && var0.getHitVec().getLocation() != null && var0.getUseBlock() != Result.DENY) {
         Player var1 = var0.getEntity();
         Level var2 = var0.getLevel();
         BlockPos var3 = var0.getPos();
         Direction var4 = var0.getFace();
         BlockState var5 = var2.getBlockState(var3);
         Block var6 = var5.getBlock();
         if (var6 == IndustrialOC.CRT && CrtDesk.interact(var0, var5)) {
            var0.setCanceled(true);
            var0.setCancellationResult(InteractionResult.SUCCESS);
            return true;
         } else {
            Media var7 = media(var0.getItemStack().getItem());
            boolean var8 = var7 != null ? var7.mbps > 0 : var0.getItemStack().getItem() == ServerRack.PATCH;
            if (var8 || var7 != null && var7 != Media.SVIDEO && var7 != Media.COMPOSITE) {
               double var9 = var0.getHitVec().getLocation().y - var3.getY();
               PatchLinks.End var11 = null;
               if (var7 != Media.PS2 || var6 != IndustrialOC.CRT && !(var6 instanceof DeskInput)) {
                  if (var8) {
                     if (!(var6 instanceof Outlet) || var6 == Outlet.INSTANCE) {
                        return false;
                     }

                     Direction var17 = (Direction)var5.getValue(FacingHardwareBlock.FACING);
                     if (var4 == var17 || var4 == var17.getOpposite()) {
                        var11 = fixed(var3, -10, var4 == var17 ? 0 : 1, var4);
                     }
                  } else if (var6 == Outlet.INSTANCE && var7 == Media.IEC && var4 == var5.getValue(FacingHardwareBlock.FACING)) {
                     var11 = fixed(var3, -6, var9 > 0.5 ? 0 : 1, var4);
                  } else if (!(var6 instanceof DeskAudio)
                     && (!DriveStack.raised(var5) || !(var9 >= DriveStack.dacY(var5)) || !(var9 <= DriveStack.dacY(var5) + 0.15))) {
                     if (var6 != IndustrialOC.CRT || var7 != Media.TRS && var7 != Media.RCA) {
                        if (var6 == IndustrialOC.SPEAKER && var7 != Media.IEC) {
                           var11 = fixed(var3, -8, 0, var4);
                        } else {
                           if (var6 != IndustrialOC.RACK && !(var6 instanceof DesktopCaseBlock) && !machine(var6)) {
                              return false;
                           }

                           if (var4 != ((Direction)var5.getValue(FacingHardwareBlock.FACING)).getOpposite()) {
                              return false;
                           }

                           if (var2.getBlockEntity(var3) instanceof RackPowerTap) {
                              var3 = var3.below();
                              var9++;
                           }

                           if (var7 == Media.PS2 && var6 == IndustrialOC.CASE) {
                              double var24 = CrtDesk.lateral(var0.getHitVec().getLocation(), var3, var4);
                              if (var24 >= -0.128 && var24 <= -0.017 && Math.abs(var9 - 0.735) < 0.03) {
                                 var11 = fixed(var3, -12, var24 < -0.0725 ? 0 : 1, var4);
                              }
                           } else if (var7 == Media.IEC) {
                              if (var6 instanceof SizedRack && var2.getBlockEntity(var3) instanceof RackTile var21) {
                                 double var28 = 0.5
                                    + var4.getStepZ() * (var0.getHitVec().getLocation().x - var3.getX() - 0.5)
                                    - var4.getStepX() * (var0.getHitVec().getLocation().z - var3.getZ() - 0.5);
                                 if (Math.abs(var28 - SizedRack.inletX(var21)) <= 0.08 && var9 >= 0.0 && var9 < 0.125) {
                                    var11 = fixed(var3, -7, 0, var4);
                                 }
                              } else {
                                 var11 = fixed(var3, -7, 0, var4);
                              }
                           } else if (var2.getBlockEntity(var3) instanceof RackTile var20) {
                              RackBlade var23 = var20.at((int)(var9 * 16.0));
                              if (var23 != null) {
                                 double var29 = 0.5
                                    + var4.getStepZ() * (var0.getHitVec().getLocation().x - var3.getX() - 0.5)
                                    - var4.getStepX() * (var0.getHitVec().getLocation().z - var3.getZ() - 0.5);
                                 int var16 = var23.isSwitch() ? (int)Math.round((var29 - 0.15) * 10.0) : Desk.hit(var23, var29, var9);
                                 if (var7 == Media.PS2
                                    ? !var23.isSwitch() && (var16 == 60 || var16 == 61)
                                    : (var23.isSwitch() ? var16 >= 0 && var16 < 8 : var16 >= 40 && var16 < 60)) {
                                    var11 = var20.port(var23, var16);
                                 }
                              }
                           }
                        }
                     } else {
                        if (var4 != ((Direction)var5.getValue(FacingHardwareBlock.FACING)).getOpposite()) {
                           return false;
                        }

                        double var19 = CrtDesk.lateral(var0.getHitVec().getLocation(), var3, var4);
                        int var26 = var19 >= 0.0 ? 0 : 1;
                        if (Math.abs(var19) > 0.305 && CrtDesk.type(CrtDesk.pair(var2, var3), var26) != 0) {
                           var11 = fixed(var3, -8, var26, var4);
                        }
                     }
                  } else {
                     if (var4 != ((Direction)var5.getValue(FacingHardwareBlock.FACING)).getOpposite()) {
                        return false;
                     }

                     if (!DriveStack.dac(var5)) {
                        var11 = fixed(var3, -8, 0, var4);
                     } else {
                        double var18 = 8.0
                           + 16.0
                              * (
                                 var4.getStepZ() * (var0.getHitVec().getLocation().x - var3.getX() - 0.5)
                                    - var4.getStepX() * (var0.getHitVec().getLocation().z - var3.getZ() - 0.5)
                              );
                        int var25 = Desk.dacHit(var18);
                        if (var25 >= 0) {
                           var11 = fixed(var3, -9, var25, var4);
                        }
                     }
                  }
               } else {
                  Direction var12 = ((Direction)var5.getValue(FacingHardwareBlock.FACING)).getOpposite();
                  int var13 = var6 instanceof DeskInput var14 ? var14.port : DeskInput.hit(var0.getHitVec().getLocation(), var3, var12, CrtDesk.pair(var2, var3));
                  if (var13 >= 0) {
                     var11 = fixed(var3, -11, var13, var12);
                  }
               }

               if (!var2.isClientSide) {
                  if (var11 != null) {
                     realign(var11, var2);
                     click(PatchLinks.get(var2), var1, var11);
                  } else {
                     ServerRack.say(var1, "Aim at the correct rear connector");
                  }
               }

               var0.setCanceled(true);
               var0.setCancellationResult(InteractionResult.SUCCESS);
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   static void cleanup(BlockEntity var0) {
      cleanup(var0.getLevel(), var0.getBlockPos());
   }

   static void cleanup(Level var0, BlockPos var1) {
      if (var0 != null && !var0.isClientSide) {
         PatchLinks var2 = PatchLinks.get(var0);

         for (PatchLinks.Link var4 : new ArrayList<>(var2.wires)) {
            if (var4.a.pos.equals(var1) && var4.a.bay <= -6 || var4.b.pos.equals(var1) && var4.b.bay <= -6) {
               var2.remove(var0, var4);
               Block.popResource(var0, var1, new ItemStack(var4.cable()));
            }
         }
      }
   }

   static boolean nativePower(NativeCase var0) {
      if (!var0.getLevel().isClientSide && var0.rf <= 0) {
         if (var0.vm.active()) {
            var0.vm.power();
         }

         if (!"off".equals(var0.mode)) {
            var0.cancel();
            var0.mode = "off";
            var0.setChanged();
         }

         return false;
      } else {
         return true;
      }
   }

   static int supply(BlockEntity var0, int var1, int var2) {
      Level var3 = var0.getLevel();
      if (var3 != null && !var3.isClientSide) {
         BlockPos var4 = var0.getBlockPos();
         Outlet.Socket var5 = feed(var3, var4);
         if (var5 == null && var0 instanceof RackTile && var3.getBlockState(var4).getBlock() instanceof SizedRack) {
            for (int var9 : new int[]{-1, 1}) {
               BlockPos var10 = var4;

               for (int var11 = 0; var11 < 256 && var5 == null; var11++) {
                  BlockState var12 = var3.getBlockState(var10);
                  if (var9 > 0 && (Integer)var12.getValue(SizedRack.SIZE) == 2) {
                     break;
                  }

                  if (var9 > 0) {
                     var10 = var10.above();
                     if ((Integer)var12.getValue(SizedRack.SIZE) == 0) {
                        var10 = var10.above();
                     }
                  } else {
                     var10 = var10.below();
                  }

                  if (!var3.hasChunkAt(var10)) {
                     break;
                  }

                  var12 = var3.getBlockState(var10);
                  if (!(var12.getBlock() instanceof SizedRack) || var9 < 0 && (Integer)var12.getValue(SizedRack.SIZE) == 2) {
                     break;
                  }

                  if ((Boolean)var12.getValue(ServerRack.TOP)) {
                     var10 = var10.below();
                  }

                  if (!(var3.getBlockEntity(var10) instanceof RackTile)) {
                     break;
                  }

                  var5 = feed(var3, var10);
               }
            }
         }

         if (var5 == null) {
            return 0;
         } else {
            long var13 = var5.stored();
            int var14 = (int)Math.min(var13, (long)(var2 - var1));
            if (var14 > 0) {
               var5.set(var13 - var14);
               var0.setChanged();
            }

            return var1 + var14;
         }
      } else {
         return var1;
      }
   }

   static Outlet.Socket feed(Level var0, BlockPos var1) {
      PatchLinks.End var2 = fixed(var1, -7, 0, Direction.NORTH);
      PatchLinks.Link var3 = PatchLinks.get(var0).occupied(var2);
      if (var3 != null && "IEC".equals(var3.lead)) {
         PatchLinks.End var4 = var3.a.same(var2) ? var3.b : var3.a;
         return var4.bay == -6 && var0.hasChunkAt(var4.pos) && var0.getBlockEntity(var4.pos) instanceof Outlet.Socket var5 ? var5 : null;
      } else {
         return null;
      }
   }

   static List<BlockPos> speakers(List<BlockPos> var0, RackBlade var1) {
      Level var2 = var1.rack.getLevel();
      ArrayList<BlockPos> var3 = new ArrayList<>(var0);
      var3.removeIf(var1x -> var2.getBlockState(var1x).getBlock() == IndustrialOC.SPEAKER);
      PatchLinks var4 = PatchLinks.get(var2);
      ArrayDeque var5 = new ArrayDeque();

      for (Backplane.Jack var7 : Backplane.of(var1).jacks) {
         if (var7.port() >= 40) {
            var5.add(var1.rack.port(var1, var7.port()));
         }
      }

      while (!var5.isEmpty()) {
         PatchLinks.End var12 = (PatchLinks.End)var5.remove();
         PatchLinks.Link var13 = var4.occupied(var12);
         if (var13 != null && var13.lead != null) {
            Media var8 = Media.find(var13.lead);
            if (var8 != null && pair(var2, var13, var8)) {
               PatchLinks.End var9 = var13.a.same(var12) ? var13.b : var13.a;
               if (var9.bay == -8) {
                  var3.add(var9.pos);
               } else if (var8 == Media.DA15) {
                  if (var9.bay == -9) {
                     for (int var14 = 1; var14 <= 7; var14++) {
                        var5.add(fixed(var9.pos, -9, var14, Direction.NORTH));
                     }
                  } else {
                     RackBlade var10 = var9.blade(var2);
                     if (var10 != null && var10.rack.powered) {
                        for (int var11 = 1; var11 <= 7; var11++) {
                           var5.add(var10.rack.port(var10, var11));
                        }
                     }
                  }
               }
            }
         }
      }

      return var3;
   }

   record Jack(String kind, int speed, boolean source) {
   }

   static class Window {
      long tick = -1L;
      long bytes;

      boolean send(long var1, int var3, int var4) {
         if (var1 != this.tick) {
            this.tick = var1;
            this.bytes = 0L;
         }

         if (this.bytes + var4 > var3 * 6250L) {
            return false;
         } else {
            this.bytes += var4;
            return true;
         }
      }
   }
}
