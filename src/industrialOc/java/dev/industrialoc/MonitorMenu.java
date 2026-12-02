package dev.industrialoc;

import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.network.Node;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.util.text.TextComponentString;
import java.util.*;

final class MonitorMenu extends Container {
    static final int GUI = 5;
    static final int NEXT = 0, FIRMWARE = 1, POWER = 2;
    static final int COUNT = 0, X = 1, Y = 2, Z = 3, MODE = 4, RUNNING = 5,
            ISSUED = 6, COMPLETED = 7, RESULT = 8, RESTORES = 9;
    private final int[] fields = new int[10];
    private final IndustrialMonitor panel;
    private final EntityPlayer viewer;
    private IndustrialCase target;
    private int refresh;

    MonitorMenu(IndustrialMonitor panel, EntityPlayer viewer) {
        this.panel = panel;
        this.viewer = viewer;
    }

    int value(int id) { return fields[id]; }

    private List<IndustrialCase> connected() {
        List<IndustrialCase> cases = new ArrayList<>();
        IndustrialMonitor origin = panel.originMonitor();
        if (origin == null || origin.node() == null || origin.node().network() == null) return cases;
        for (Node node : origin.node().reachableNodes()) {
            if (!(node.host() instanceof Machine)) continue;
            Machine machine = (Machine) node.host();
            if (!(machine.host() instanceof IndustrialCase) || !machine.canInteract(viewer.getName())) continue;
            IndustrialCase computer = (IndustrialCase) machine.host();
            if (computer.getWorld() == panel.getWorld() && !computer.isInvalid()
                    && panel.getWorld().isBlockLoaded(computer.getPos())
                    && panel.getWorld().getTileEntity(computer.getPos()) == computer) cases.add(computer);
        }
        cases.sort(Comparator.comparing(IndustrialCase::getPos));
        return cases;
    }

    @Override public boolean canInteractWith(EntityPlayer player) {
        return player.world == panel.getWorld() && !panel.isInvalid()
                && player.world.getTileEntity(panel.getPos()) == panel
                && player.getDistanceSqToCenter(panel.getPos()) <= 64;
    }

    @Override public boolean enchantItem(EntityPlayer player, int action) {
        if (player != viewer || !canInteractWith(player)) return false;
        List<IndustrialCase> cases = connected();
        int index = cases.indexOf(target);
        if (index < 0) return false;
        if (action == NEXT) target = cases.get((index + 1) % cases.size());
        else if (action == FIRMWARE && !target.running() && target.tier() == 4) {
            target.wasm.select();
            target.markDirty();
        } else if (action == POWER) {
            player.sendStatusMessage(new TextComponentString(target.toggle()), true);
        } else return false;
        refresh = 0;
        detectAndSendChanges();
        return true;
    }

    @Override public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (panel.getWorld().isRemote || refresh-- > 0) return;
        refresh = 4;
        List<IndustrialCase> cases = connected();
        if (!cases.contains(target)) target = cases.size() == 0 ? null : cases.get(0);
        int[] next = new int[fields.length];
        next[COUNT] = cases.size();
        if (target != null) {
            next[X] = target.getPos().getX();
            next[Y] = target.getPos().getY();
            next[Z] = target.getPos().getZ();
            next[MODE] = target.wasm.selected() ? (target.wasm.smp() ? 2 : 1) : 0;
            next[RUNNING] = target.statusBits();
            target.wasm.monitorReadings(next);
        }
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] == next[i]) continue;
            fields[i] = next[i];
            for (IContainerListener listener : listeners) {
                listener.sendWindowProperty(this, i*2, next[i] & 65535);
                listener.sendWindowProperty(this, i*2+1, next[i] >>> 16);
            }
        }
    }

    @Override public void updateProgressBar(int id, int value) {
        int i = id >>> 1;
        if (i >= fields.length) return;
        int shift = (id & 1)*16;
        fields[i] = (fields[i] & ~(65535 << shift)) | ((value & 65535) << shift);
    }
}
