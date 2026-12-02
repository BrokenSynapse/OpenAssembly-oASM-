package dev.industrialoc;

import java.io.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Exercise the BIOS reader, optical installer and metered disk execution together. */
public final class OpenOSBootTest {
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD cd;
        try (InputStream in = new FileInputStream(args[0])) { cd = new InstallationCD(in); }
        if (!cd.run("boot", 2, -1, new byte[0], false).output.contains("B"))
            throw new AssertionError("Guest did not enumerate bay B");
        int target = cd.run("b", 2, -1, new byte[0], false).target;
        if (target != 1) throw new AssertionError("Wrong install target");
        InstallationCD.Reply installed = cd.run("install", 2, target, new byte[0], false);
        if (installed.code != 0 || installed.writes == null) throw new AssertionError(installed.output);
        ItemStack disk = new ItemStack(new BootDrive());
        BootDrive.commit(disk, installed.writes);
        CaseWasm vm = new CaseWasm();
        vm.coldBootDisk(BootDrive.read(disk, 0), 2);
        vm.bindDrive(disk);
        vm.power();
        boolean sent = false;
        long deadline = System.nanoTime() + 120000000000L;
        while (vm.active() && System.nanoTime() < deadline) {
            vm.tick();
            String terminal = vm.terminal();
            if (!sent && terminal.contains("/home #")) {
                for (char key : "echo IOC_OK\n".toCharArray()) vm.input(key);
                sent = true;
            }
            if (sent && terminal.contains("\nIOC_OK\n")) {
                System.out.println("Installed to bay B, booted OpenOS from HDD, shell returned IOC_OK");
                vm.detach();
                return;
            }
            Thread.sleep(1);
        }
        throw new AssertionError(vm.status()+" "+vm.terminal());
    }
}
