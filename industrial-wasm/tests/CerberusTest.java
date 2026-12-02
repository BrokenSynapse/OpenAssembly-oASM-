package dev.industrialoc;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Install the packaged Cerberus disc and boot its native shell from disk. */
public final class CerberusTest {
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD disc = new InstallationCD("ioc-cerberus");
        ItemStack disk = new ItemStack(new BootDrive());
        BootDrive.commit(disk, disc.run("install", 1, 0, new byte[0], false).writes);
        CaseWasm vm = BurmeseStitchTest.boot(disk, MediaView.NONE);
        try {
            vm.paste("cat readme\n");
            BurmeseStitchTest.waitFor(vm, "Cerberus native WASM shell. Type help.\n/home #");
            vm.paste("write probe persistent\n");
            BurmeseStitchTest.waitFor(vm, "write probe persistent\n/home #");
        } finally { vm.detach(); }
        byte[] optical=InstallationCD.imageBytes("ioc-stitch");
        vm = BurmeseStitchTest.boot(disk, new MediaView(true,false,new MDisc(optical.length,optical.length),optical));
        try {
            vm.paste("cat probe\n");
            BurmeseStitchTest.waitFor(vm, "persistent\n/home #");
            vm.paste("cp probe copied\n");
            BurmeseStitchTest.waitFor(vm, "cp probe copied\n/home #");
            vm.paste("head -n 1 copied\n");
            BurmeseStitchTest.waitFor(vm, "persistent\n/home #");
            vm.paste("/bin/false.wasm\n");
            BurmeseStitchTest.waitFor(vm, "Exit 1\n/home #");
            vm.paste("mv copied renamed\n");
            BurmeseStitchTest.waitFor(vm, "mv copied renamed\n/home #");
            vm.paste("cat renamed\n");
            BurmeseStitchTest.waitFor(vm, "persistent\n/home #");
            vm.paste("rm renamed\n");
            BurmeseStitchTest.waitFor(vm, "rm renamed\n/home #");
            vm.paste("cat renamed\n");
            BurmeseStitchTest.waitFor(vm, "Path unavailable\n/home #");
            vm.paste("echo pipeline | grep pipe > result\n");
            BurmeseStitchTest.waitFor(vm,"grep pipe > result\n/home #");
            vm.paste("cat result\n");
            BurmeseStitchTest.waitFor(vm,"pipeline\n/home #");
            vm.paste("install d stitch\n");
            BurmeseStitchTest.waitFor(vm,"Installed.\n/home #");
            BurmeseStitchTest.expectColor(vm,0xf0ab59);
            vm.paste("comp");
            BurmeseStitchTest.waitFor(vm,"/home # components");
            PeripheralConsoleTest.press(vm,15,9);
            PeripheralConsoleTest.press(vm,28,13);
            BurmeseStitchTest.waitFor(vm,"/home #");
            System.out.println("Verified native disk boot and persistent file.");
        } finally { vm.detach(); }
    }
}
