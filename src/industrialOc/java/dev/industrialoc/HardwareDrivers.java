package dev.industrialoc;

import li.cil.oc.api.FileSystem;
import li.cil.oc.api.Machine;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.driver.item.CallBudget;
import li.cil.oc.api.driver.item.Memory;
import li.cil.oc.api.driver.item.Processor;
import li.cil.oc.api.driver.item.Slot;
import li.cil.oc.api.machine.Architecture;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import java.util.UUID;

final class HardwareDrivers {
    static final int CALL_BUDGET = 24;
    static final long DRIVE_SIZE = 16L * 1024 * 1024;

    static class PartDriver implements DriverItem {
        private final Item item;
        private final String slot;
        PartDriver(Item item, String slot) {
            this.item = item;
            this.slot = slot;
        }
        @Override public boolean worksWith(ItemStack stack) { return stack.getItem() == item; }
        @Override public String slot(ItemStack stack) { return slot; }
        @Override public int tier(ItemStack stack) { return 3; }
        @Override public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) { return null; }
        @Override public NBTTagCompound dataTag(ItemStack stack) {
            NBTTagCompound root = stack.getTagCompound();
            if (root == null) {
                root = new NBTTagCompound();
                stack.setTagCompound(root);
            }
            if (!root.hasKey("oc:data", 10)) root.setTag("oc:data", new NBTTagCompound());
            return root.getCompoundTag("oc:data");
        }
    }

    static final class ProcessorDriver extends PartDriver implements li.cil.oc.api.driver.item.MutableProcessor, CallBudget {
        ProcessorDriver(Item item) { super(item, Slot.CPU); }
        @Override public int supportedComponents(ItemStack stack) { return 256; }
        @Override public java.util.Collection<Class<? extends Architecture>> allArchitectures() {
            return Machine.architectures();
        }
        @Override public Class<? extends Architecture> architecture(ItemStack stack) {
            if (stack.hasTagCompound()) {
                String selected = stack.getTagCompound().getString("oc:archClass");
                for (Class<? extends Architecture> candidate : allArchitectures())
                    if (candidate.getName().equals(selected)) return candidate;
            }
            return Machine.LuaArchitecture;
        }
        @Override public void setArchitecture(ItemStack stack, Class<? extends Architecture> selected) {
            if (!worksWith(stack) || !allArchitectures().contains(selected))
                throw new IllegalArgumentException("Unsupported CPU architecture");
            if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound().setString("oc:archClass", selected.getName());
            stack.getTagCompound().setString("oc:archName", Machine.getArchitectureName(selected));
        }
        @Override public double getCallBudget(ItemStack stack) { return CALL_BUDGET; }
    }

    static final class BusDriver extends PartDriver implements Processor {
        BusDriver(Item item) { super(item, Slot.ComponentBus); }
        @Override public int supportedComponents(ItemStack stack) { return 128; }
        @Override public Class<? extends Architecture> architecture(ItemStack stack) { return null; }
    }

    static final class RamDriver extends PartDriver implements Memory {
        private final int kib;
        RamDriver(Item item, int kib) {
            super(item, Slot.Memory);
            this.kib = kib;
        }
        @Override public double amount(ItemStack stack) {
            return kib >= 0 ? kib : stack.hasTagCompound() ? stack.getTagCompound().getInteger("Kib") : 0;
        }
    }

    static final String DRIVE_LABEL = "oc:fs.label";

    private static final class DriveLabel implements li.cil.oc.api.fs.Label {
        private String name;
        @Override public String getLabel() { return name; }
        @Override public void setLabel(String value) {
            name = value == null || value.isEmpty() ? null : value.substring(0, Math.min(16, value.length()));
        }
        @Override public void load(NBTTagCompound tag) { setLabel(tag.getString(DRIVE_LABEL)); }
        @Override public void save(NBTTagCompound tag) {
            if (name == null) tag.removeTag(DRIVE_LABEL);
            else tag.setString(DRIVE_LABEL, name);
        }
    }

    static final class DriveDriver extends PartDriver {
        DriveDriver(Item item) { super(item, Slot.HDD); }
        @Override public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
            NBTTagCompound data = dataTag(stack);
            if (!data.hasUniqueId("IndustrialDrive")) data.setUniqueId("IndustrialDrive", UUID.randomUUID());
            return FileSystem.asManagedEnvironment(FileSystem.fromSaveDirectory(
                    data.getUniqueId("IndustrialDrive").toString(), BootDrive.capacity(stack), true), new DriveLabel(), host, null, 3);
        }
    }
}
