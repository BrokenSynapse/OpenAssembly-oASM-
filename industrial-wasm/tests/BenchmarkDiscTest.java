package dev.industrialoc;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Boots the ISO's standard system executable on a diskless T4. */
public final class BenchmarkDiscTest {
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD disc = new InstallationCD("ioc-benchmark");
        for (int percent : new int[]{100, 150}) {
            CaseWasm vm = new CaseWasm();
            vm.hardware = new PeripheralConsoleTest.Fixture() {
                public IocClock clock(long tick) {
                    IocClock c = super.clock(tick);
                    c.videoBytes = 4 << 20;
                    c.graphicsBandwidth = 5 << 20;
                    c.rasterSamples = 1310720;
                    c.linkedCards = 1;
                    c.linkLimit = 2;
                    c.gpuPercent = percent;
                    return c;
                }
            };
            try {
                vm.coldBootOptical(disc.system(), 1);
                vm.bindDrive(ItemStack.EMPTY);
                vm.power();
                BurmeseStitchTest.waitFor(vm, "Press Enter to close RedBench and boot the selected HDD.");
                String result = vm.terminal();
                if (!result.contains("GPU clock: " + percent + "%") ||
                        !result.contains("CPU + RAM + GPU:") || !result.contains("CPU iterations/s"))
                    throw new AssertionError(result);
                if(!vm.active())throw new AssertionError("Report must wait for Enter");
                PeripheralConsoleTest.press(vm,28,13);
                long until=System.nanoTime()+10_000_000_000L;
                while(vm.active() && System.nanoTime()<until){vm.tick();Thread.sleep(3);}
                if(!vm.takeDiskBootRequest() || vm.takeDiskBootRequest())throw new AssertionError("Missing or repeated boot request");
                System.out.println(result);
            } finally { vm.detach(); }
        }
    }
}
