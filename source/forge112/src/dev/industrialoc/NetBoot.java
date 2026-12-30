package dev.industrialoc;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

final class NetBoot {
   static final String EXPORT = "OasmPool";
   static final String BOOT = "OasmNetworkBoot";
   private static final Map<RackBlade, NetBoot.Mount> clients = new WeakHashMap<>();
   private static final Map<ItemStack, NetBoot.Handle> handles = Collections.synchronizedMap(new WeakHashMap<>());

   static boolean provider(RackBlade var0) {
      return !var0.isSwitch() && (var0.height() == 2 || StorageLayout.large(var0));
   }

   static int partitionCount(ItemStack var0) {
      return !var0.func_190926_b() && var0.func_77978_p() != null ? var0.func_77978_p().func_74762_e("OasmPool") : 0;
   }

   static ItemStack local(RackBlade var0, int var1) {
      return Ports.local(var0.raid, var1, var0);
   }

   static String volume(RackBlade var0, int var1) {
      NBTTagCompound var2 = StripedDrive.member(StorageLayout.disk(var0, var1));
      return var2 == null ? "Disk " + (var1 + 1) : "RAID 0 " + var2.func_186857_a("Array").toString().substring(0, 6) + "  bay " + (var1 + 1);
   }

   static int head(RackBlade var0, int var1) {
      if (var1 >= 0 && var1 < var0.slots(19)) {
         NBTTagCompound var2 = StripedDrive.member(StorageLayout.disk(var0, var1));
         if (var2 == null) {
            return var1;
         } else {
            for (int var3 = 0; var3 < var0.slots(19); var3++) {
               NBTTagCompound var4 = StripedDrive.member(StorageLayout.disk(var0, var3));
               if (var4 != null && var4.func_74762_e("Index") == 0 && var4.func_186857_a("Array").equals(var2.func_186857_a("Array"))) {
                  return var3;
               }
            }

            return -1;
         }
      } else {
         return -1;
      }
   }

   static String linkHint(RackBlade var0) {
      boolean var1 = false;
      World var2 = var0.rack.func_145831_w();
      if (var2 == null) {
         return "No network connection.";
      } else {
         PatchLinks var3 = PatchLinks.get(var2);

         for (int var4 = 0; var4 < Ports.nics(var0); var4++) {
            PatchLinks.End var5 = var0.rack.port(var0, var4);
            if ("QSFP".equals(Wiring.jack(var2, var5).kind())) {
               var1 = true;
               if (var3.occupied(var5) != null) {
                  return "";
               }
            }
         }

         return var1 ? "Connect QSFP directly or through a powered QSFP switch." : "Install a QSFP card in an enabled expansion slot.";
      }
   }

   private static NBTTagCompound settings(RackBlade var0) {
      return var0.parts.getStackInSlot(0).func_179543_a("OasmNetworkBoot");
   }

   static boolean selected(RackBlade var0) {
      NBTTagCompound var1 = settings(var0);
      return var1 != null && var1.func_186855_b("Disk");
   }

   static boolean chosen(RackBlade var0, NetBoot.Target var1) {
      return var1 == null ? !selected(var0) : selected(var0) && settings(var0).func_186857_a("Disk").equals(var1.id);
   }

   static String label(RackBlade var0) {
      return selected(var0) ? settings(var0).func_74779_i("Name") : "Local HDD " + (var0.boot + 1);
   }

   static void select(RackBlade var0, NetBoot.Target var1) {
      if (!chosen(var0, var1)) {
         var0.bios.entry = 0;
      }

      clients.remove(var0);
      NBTTagCompound var2 = new NBTTagCompound();
      if (var1 != null) {
         var2.func_186854_a("Disk", var1.id);
         var2.func_74778_a("Name", var1.name());
      }

      var0.parts.getStackInSlot(0).func_77983_a("OasmNetworkBoot", var2);
      var0.markChanged();
   }

   static void share(RackBlade var0, int var1, int var2) throws IOException {
      var1 = head(var0, var1);
      if (var1 < 0) {
         throw new IOException("Array head missing");
      } else {
         ItemStack var3 = local(var0, var1);
         ItemStack var4 = StorageLayout.disk(var0, var1);
         if (provider(var0) && !var0.vm.active() && var3.func_77973_b() instanceof BootDrive) {
            int var5 = partitionCount(var4);
            if (var5 > 0) {
               for (Entry var7 : clients.entrySet()) {
                  if (((NetBoot.Mount)var7.getValue()).parent == var3 && live((RackBlade)var7.getKey())) {
                     throw new IOException("Disk in use. Shut down its clients first.");
                  }
               }

               var2 = var5 == 1 ? 0 : -var5;
            } else {
               if (var5 < 0) {
                  var2 = -var5;
               }

               if (PoolImage.size(BootDrive.capacity(var3), var2) < 1048576) {
                  throw new IOException("Partition too small");
               }

               if (var2 > 1 && var5 == 0 && BootDrive.occupied(var3)) {
                  throw new IOException("Split only a blank volume");
               }

               for (int var9 = 0; var9 < 4; var9++) {
                  if (var3.func_77978_p() != null && var3.func_77978_p().func_74764_b("IndustrialSystemPartition" + var9)) {
                     throw new IOException("Legacy system image cannot be shared");
                  }
               }

               BootDrive.identity(var3);
            }

            var4.func_77978_p().func_74768_a("OasmPool", var2);
            var0.markChanged();
         } else {
            throw new IOException("No local volume");
         }
      }
   }

   private static boolean live(RackBlade var0) {
      return var0 != null && var0.rack.powered && (var0.bios.open || var0.vm.active()) && var0.rack.at(var0.bay) == var0;
   }

   static Map<RackBlade, Integer> peers(RackBlade var0) {
      LinkedHashMap var1 = new LinkedHashMap();
      World var2 = var0.rack.func_145831_w();
      if (var2 != null && !var2.field_72995_K) {
         PatchLinks var3 = PatchLinks.get(var2);
         HashSet var4 = new HashSet();
         ArrayDeque var5 = new ArrayDeque();
         int[] var6 = new int[1];

         record Hop(RackBlade blade, int mbps) {
         }

         var5.add(new Hop(var0, Integer.MAX_VALUE));
         var4.add(var0);

         while (!var5.isEmpty()) {
            Hop var7 = (Hop)var5.remove();
            RackBlade var8 = var7.blade;
            int var9 = 0;

            for (int var10 = Ports.nics(var8); var9 < var10; var9++) {
               PatchLinks.End var11 = var8.rack.port(var8, var9);
               if (var3.occupied(var11) != null && Wiring.jack(var2, var11).kind().equals("QSFP")) {
                  PatchLinks.Link var12 = Wiring.through(var3, var11, var2, 0, var1x -> Wiring.jack(var2, var1x), var6);
                  if (var12 != null) {
                     PatchLinks.End var13 = var12.a.same(var11) ? var12.b : var12.a;
                     RackBlade var14 = var13.blade(var2);
                     if (var14 != null && var14.rack.powered && var4.add(var14)) {
                        int var15 = Math.min(var7.mbps, var6[0]);
                        if (var14.isSwitch()) {
                           var5.add(new Hop(var14, var15));
                        } else {
                           var1.put(var14, var15);
                        }
                     }
                  }
               }
            }
         }

         return var1;
      } else {
         return var1;
      }
   }

   static List<NetBoot.Target> targets(RackBlade var0) {
      ArrayList var1 = new ArrayList();

      for (RackBlade var3 : peers(var0).keySet()) {
         if (provider(var3) && live(var3)) {
            for (int var4 = 0; var4 < var3.slots(19); var4++) {
               int var5 = partitionCount(StorageLayout.disk(var3, var4));
               if (var5 == 1 || var5 == 2 || var5 == 4 || var5 == 8) {
                  ItemStack var6 = local(var3, var4);
                  if (var6.func_77973_b() instanceof BootDrive) {
                     String var7 = var3.id + "/" + BootDrive.identity(var6) + "/" + var5 + "/";

                     for (int var8 = 0; var8 < var5; var8++) {
                        var1.add(new NetBoot.Target(var3, var4, var6, var5, var8, UUID.nameUUIDFromBytes((var7 + var8).getBytes(StandardCharsets.UTF_8))));
                     }
                  }
               }
            }
         }
      }

      var1.sort(
         Comparator.<NetBoot.Target, UUID>comparing(var0x -> var0x.server.id).thenComparingInt(NetBoot.Target::bay).thenComparingInt(NetBoot.Target::index)
      );
      return var1;
   }

   static boolean busy(RackBlade var0, NetBoot.Target var1) {
      for (Entry var3 : clients.entrySet()) {
         if (var3.getKey() != var0 && live((RackBlade)var3.getKey()) && ((NetBoot.Mount)var3.getValue()).id.equals(var1.id)) {
            return true;
         }
      }

      return false;
   }

   static ItemStack drive(RackBlade var0) {
      if (!selected(var0)) {
         return var0.logicalDrive(var0.boot);
      } else {
         UUID var1 = settings(var0).func_186857_a("Disk");

         for (NetBoot.Target var3 : targets(var0)) {
            if (var1.equals(var3.id) && !busy(var0, var3)) {
               NetBoot.Mount var4 = clients.get(var0);
               if (var4 != null && var4.id.equals(var3.id) && var4.parent == var3.parent) {
                  return var4.disk;
               }

               try {
                  ItemStack var5 = new ItemStack(var3.parent.func_77973_b());
                  NBTTagCompound var6 = new NBTTagCompound();
                  var6.func_186854_a("IocBootId", var3.id);
                  var6.func_74768_a("OasmRemoteCapacity", var3.size());
                  var6.func_74773_a(
                     "IndustrialBlockData", PoolImage.read(BootDrive.blocks(var3.parent), BootDrive.capacity(var3.parent), var3.count, var3.index)
                  );
                  var5.func_77982_d(var6);
                  clients.put(var0, new NetBoot.Mount(var3.id, var3.parent, var5));
                  StripedDrive.ReadCache var7 = StripedDrive.accelerator(var3.parent);
                  if (var7 != null && var3.index > 0) {
                     var7 = new StripedDrive.ReadCache(var7, var3.index * ((var3.size() + 4095) / 4096));
                  }

                  handles.put(
                     var5,
                     new NetBoot.Handle(
                        new WeakReference<>(var0),
                        new WeakReference<>(var3.server),
                        StripedDrive.lanes(var3.parent),
                        var7,
                        var3.parent,
                        var3.index * ((var3.size() + 4095) / 4096)
                     )
                  );
                  return var5;
               } catch (IOException var8) {
                  var0.bios.status = var8.getMessage();
                  break;
               }
            }
         }

         clients.remove(var0);
         return ItemStack.field_190927_a;
      }
   }

   static ItemStack installer(RackBlade var0, int var1) {
      return !selected(var0) ? var0.logicalDrive(var1) : (var1 == 0 ? drive(var0) : ItemStack.field_190927_a);
   }

   static TileEntity soundSource(ItemStack var0, TileEntity var1) {
      NetBoot.Handle var2 = handles.get(var0);
      if (var2 == null) {
         return var1;
      } else {
         RackBlade var3 = var2.server.get();
         return var3 == null ? null : var3.rack;
      }
   }

   static ItemStack soundDisk(ItemStack var0) {
      NetBoot.Handle var1 = handles.get(var0);
      return var1 == null ? var0 : var1.parent;
   }

   static int soundOffset(ItemStack var0) {
      NetBoot.Handle var1 = handles.get(var0);
      return var1 == null ? 0 : var1.pageOffset;
   }

   static int configure(IocClock var0, ItemStack var1) {
      NetBoot.Handle var2 = handles.get(var1);
      var0.magtech = Magtech.mount(var1);
      var0.readCache = var2 == null ? StripedDrive.accelerator(var1) : var2.cache;
      return var2 == null ? StripedDrive.lanes(var1) : var2.lanes;
   }

   static int capacity(int var0, ItemStack var1) {
      return handles.containsKey(var1) ? var1.func_77978_p().func_74762_e("OasmRemoteCapacity") : var0;
   }

   static boolean commit(ItemStack var0, byte[] var1) throws IOException {
      NetBoot.Handle var2 = handles.get(var0);
      if (var2 == null) {
         return false;
      } else {
         RackBlade var3 = var2.client.get();
         if (live(var3) && selected(var3) && drive(var3) == var0) {
            NetBoot.Target var4 = targets(var3)
               .stream()
               .filter(var1x -> var1x.id.equals(clients.get(var3).id) && var1x.parent == clients.get(var3).parent)
               .findFirst()
               .orElseThrow(() -> new IOException("QSFP volume changed"));
            byte[] var5 = PoolImage.edit(BootDrive.blocks(var4.parent), BootDrive.capacity(var4.parent), var4.count, var4.index, var1);
            BootDrive.commit(var4.parent, var5);
            var0.func_77978_p().func_74773_a("IndustrialBlockData", var1);
            var4.server.markChanged();
            return true;
         } else {
            throw new IOException("QSFP disk disconnected");
         }
      }
   }

   static void tick(RackBlade var0) {
      if (live(var0) && selected(var0)) {
         if (var0.vm.active() && drive(var0).func_190926_b()) {
            var0.vm.power();
            var0.bios.status = "QSFP boot disk disconnected";
         }
      } else {
         clients.remove(var0);
      }
   }

   private record Handle(
      WeakReference<RackBlade> client, WeakReference<RackBlade> server, int lanes, StripedDrive.ReadCache cache, ItemStack parent, int pageOffset
   ) {
   }

   record Mount(UUID id, ItemStack parent, ItemStack disk) {
   }

   record Target(RackBlade server, int bay, ItemStack parent, int count, int index, UUID id) {
      int size() {
         return PoolImage.size(BootDrive.capacity(this.parent), this.count);
      }

      String name() {
         return this.server.id.toString().substring(0, 6)
            + "  "
            + NetBoot.volume(this.server, this.bay)
            + (this.count == 1 ? "" : "  " + (this.index + 1) + "/" + this.count)
            + "  "
            + (this.size() >> 20)
            + " MiB";
      }
   }
}
