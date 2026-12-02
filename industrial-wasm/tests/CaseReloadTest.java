package dev.industrialoc;
import net.minecraft.nbt.*;
import java.io.*;
public class CaseReloadTest {
    public static void main(String[] args) throws Exception {
        File file = new File(args[1]);
        CaseWasm machine = new CaseWasm();
        boolean smp = args.length > 2 && args[2].equals("smp");
        String imageKey = smp ? "MnemosyneSMP1" : "MnemosyneV1";
        String countKey = smp ? "Completed" : "Count";
        int before = 0;
        if ("resume".equals(args[0])) {
            NBTTagCompound saved;
            try (InputStream in = new FileInputStream(file)) { saved = CompressedStreamTools.readCompressed(in); }
            before = saved.getCompoundTag(imageKey).getInteger(countKey);
            if (before <= 0) throw new AssertionError();
            machine.load(saved);
        } else { machine.select(); if (smp) machine.select(); machine.power(); }
        for (int i = 0; i < 400; i++) {
            machine.tick();
            Thread.sleep(10);
            if (!machine.active()) throw new AssertionError(machine.status());
            NBTTagCompound saved = new NBTTagCompound();
            machine.save(saved);
            if (saved.getCompoundTag(imageKey).getInteger(countKey) > before) {
                machine.detach();
                try (OutputStream out = new FileOutputStream(file)) { CompressedStreamTools.writeCompressed(saved, out); }
                System.out.println(machine.status());
                return;
            }
        }
        throw new AssertionError("No committed progress");
    }
}
