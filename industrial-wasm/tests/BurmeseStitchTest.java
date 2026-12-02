package dev.industrialoc;

import java.nio.file.Files;
import java.nio.file.Paths;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Boot the packaged guests and exercise the editor using T4 input events. */
public final class BurmeseStitchTest {
    static void waitFor(CaseWasm vm, String suffix) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (vm.active() && System.nanoTime() < end) {
            vm.tick();
            if (vm.terminal().trim().endsWith(suffix)) return;
            Thread.sleep(3);
        }
        throw new AssertionError("Expected " + suffix + "\n" + vm.status() + "\n" + vm.terminal());
    }

    static void expectColor(CaseWasm vm, int color) {
        for (int cell : vm.cellColors(true)) if (cell == color) return;
        throw new AssertionError("Missing terminal color " + Integer.toHexString(color));
    }

    static CaseWasm boot(ItemStack disk, MediaView medium) throws Exception {
        CaseWasm vm = new CaseWasm();
        vm.hardware = new PeripheralConsoleTest.Fixture() {
            public MediaView mountMedia() { return medium; }
            public IocClock clock(long tick) {
                IocClock clock = super.clock(tick);
                clock.a/=10; // Serial boot lane on a stock Psy 7915X.
                clock.videoBytes = 4 << 20;
                return clock;
            }
        };
        vm.coldBootDisk(BootDrive.read(disk, 0), 1);
        vm.bindDrive(disk);
        vm.power();
        waitFor(vm, "/home #");
        return vm;
    }

    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        String root = "src/industrialOc/resources/assets/industrialoc/wasm/";
        InstallationCD runtime = new InstallationCD(Files.newInputStream(Paths.get(root + "python.iso")));
        InstallationCD os = new InstallationCD(Files.newInputStream(Paths.get(root + "burmese.iso")));
        byte[] base = runtime.run("install", 1, 0, new byte[0], false).writes;
        ItemStack disk = new ItemStack(new BootDrive());
        BootDrive.commit(disk, os.run("install", 1, 0, base, true).writes);
        byte[] iso = Files.readAllBytes(Paths.get(root + "stitch.iso"));
        CaseWasm vm = boot(disk, new MediaView(true, false, new MDisc(iso.length, iso.length), iso));
        try {
            vm.paste("ls /");waitFor(vm,"# ls /");
            PeripheralConsoleTest.press(vm,28,13);
            waitFor(vm,"bin  boot  home  lib\n/home #");
            vm.paste("alias say echo\n");
            waitFor(vm,"say echo\n/home #");
            vm.paste("say command-ok\n");
            waitFor(vm,"command-ok\ncommand-ok\n/home #");
            vm.paste("echo pipeline | grep pipe > result\n");
            waitFor(vm, "grep pipe > result\n/home #");
            vm.paste("mv result result2\n");
            waitFor(vm, "mv result result2\n/home #");
            vm.paste("cat result2\n");
            waitFor(vm, "pipeline\n/home #");
            vm.paste("rm result2\n");
            waitFor(vm, "rm result2\n/home #");
            vm.paste("/bin/false.wasm\n");
            waitFor(vm,"Exit 1\n/home #");
            vm.paste("which grep\n");
            waitFor(vm,"grep (shell builtin)\n/home #");
            vm.paste("fastfetch");waitFor(vm,"# fastfetch");
            PeripheralConsoleTest.press(vm,28,13);
            waitFor(vm,"/home #");
            if(!vm.terminal().contains("Logical CPUs") || !vm.terminal().contains("wasm32"))throw new AssertionError(vm.terminal());
            expectColor(vm,0x9dd854);
            vm.paste("missing_probe");
            waitFor(vm, "missing_probe");
            long start = System.nanoTime();
            PeripheralConsoleTest.press(vm,28,13);
            waitFor(vm, "File not found: /bin/missing_probe.py\n/home #");
            System.out.println("Missing command ms " + (System.nanoTime()-start)/1000000);
            vm.paste("install d missing\n");
            waitFor(vm, "Package missing from drive D: missing\n/home #");
            vm.paste("python\n");waitFor(vm,">>>");
            vm.paste("import _ioc; _ioc.install_file('lib/stitch.py', b'old_version=True')\n");
            waitFor(vm,"b'old_version=True')\n>>>");
            PeripheralConsoleTest.press(vm,32,4);waitFor(vm,"/home #");
            start = System.nanoTime();
            vm.paste("install d stitch\n");
            waitFor(vm, "Installed.");
            long activation=System.nanoTime();
            waitFor(vm, "Installed.\n/home #");
            System.out.println("Installed to prompt (fixture ms): "+(System.nanoTime()-activation)/1000000);
            System.out.println("Install ms " + (System.nanoTime()-start)/1000000);
        } finally { vm.detach(); }
        long coldStart=System.nanoTime();
        vm = boot(disk, MediaView.NONE);
        long shellReady=System.nanoTime();
        try {
            vm.paste("pyth");
            waitFor(vm, "/home # python");
            expectColor(vm, 0x60cf79);
            expectColor(vm, 0x707780);
            PeripheralConsoleTest.press(vm, 15, 9);
            PeripheralConsoleTest.press(vm, 28, 13);
            waitFor(vm, ">>>");
            vm.paste("6*7\n");waitFor(vm,"42\n>>>");
            System.out.println("Cold to shell ms "+(shellReady-coldStart)/1000000+"; cold to Python result ms "+(System.nanoTime()-coldStart)/1000000);
            vm.paste("value_demo=41");
            waitFor(vm, ">>> value_demo=41");
            long submitted = System.nanoTime();
            PeripheralConsoleTest.press(vm, 28, 13);
            waitFor(vm, "value_demo=41\n>>>");
            System.out.println("Enter to prompt (fixture ms): "+(System.nanoTime()-submitted)/1_000_000);
            expectColor(vm, 0xf9a45d);
            vm.paste("value_de");
            PeripheralConsoleTest.press(vm, 15, 9);
            vm.paste("+1\n");
            waitFor(vm, "42\n>>>");
            PeripheralConsoleTest.press(vm, 32, 4);
            waitFor(vm, "/home #");
            System.out.println(vm.terminal());
        } finally { vm.detach(); }
    }
}
