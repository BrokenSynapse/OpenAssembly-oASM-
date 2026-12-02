package dev.industrialoc;

import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Collection;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class IndependentGuestTest {
    private static String text(Object value) {
        return value instanceof byte[] ? new String((byte[]) value, StandardCharsets.US_ASCII) : (String) value;
    }

    private static CaseWasm boot(ItemStack disk, String prompt, int memoryKiB) throws Exception {
        CaseWasm vm = new CaseWasm();
        vm.hardware = new PeripheralConsoleTest.Fixture() {
            public Map<String, PeripheralCalls.Endpoint> discover() {
                Map<String, PeripheralCalls.Endpoint> endpoints = new HashMap<>(super.discover());
                endpoints.put("test-internet", internet);
                return endpoints;
            }

            private final PeripheralCalls.Endpoint internet = new PeripheralCalls.Endpoint() {
                    private boolean sent;

                    public String type() { return "internet"; }
                    public Collection<String> methods() { return Arrays.asList("request", "iocStream"); }
                    public Object[] call(String method, Object[] args) {
                        if (method.equals("request")) {
                            if (!"https://pastebin.com/raw/Fixture9".equals(text(args[0])))
                                throw new AssertionError("Unexpected URL " + args[0]);
                            sent = false;
                            return new Object[]{"stream-token"};
                        }
                        if (!"stream-token".equals(text(args[0]))) throw new AssertionError("Unexpected stream");
                        switch (text(args[1])) {
                            case "finishConnect": return new Object[]{true};
                            case "response": return new Object[]{200L};
                            case "read":
                                if (sent) return new Object[0];
                                sent = true;
                                return new Object[]{"pastebin fixture payload"};
                            case "close": return new Object[0];
                            default: throw new AssertionError(args[1]);
                        }
                    }
            };

            public IocClock clock(long tick) {
                IocClock clock = new IocClock(tick, tick, 4, 4, 2, memoryKiB);
                clock.videoBytes = 4 << 20;
                return clock;
            }
        };
        vm.coldBootDisk(BootDrive.read(disk, 0), 1);
        vm.bindDrive(disk);
        vm.power();
        BurmeseStitchTest.waitFor(vm, prompt);
        return vm;
    }

    private static void awaitOutput(CaseWasm vm, String output, String prompt) throws Exception {
        long end = System.nanoTime() + 30_000_000_000L;
        while (vm.active() && System.nanoTime() < end) {
            vm.tick();
            String terminal = vm.terminal();
            if (terminal.contains(output) && terminal.trim().endsWith(prompt)) return;
            Thread.sleep(3);
        }
        throw new AssertionError("Missing output: " + output + "\n" + vm.terminal());
    }

    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        String os = args[0];
        String prompt = os.equals("selene") ? "selene>" : "/home #";
        int memoryKiB = args.length > 1 ? Integer.parseInt(args[1]) : 16 * 1024;
        String color = os.equals("selene") ? "9dbaff" : os.equals("cerberus") ? "ef6c76" : "f0ab59";
        InstallationCD disc = new InstallationCD("ioc-" + os);
        InstallationCD.Reply result = disc.run("install", 1, 0, new byte[0], false);
        if (result.code != 0 || result.writes == null) throw new AssertionError(result.output);
        if (disc.run("install", 1, 0, result.writes, true).writes != null)
            throw new AssertionError("Installer overwrote an occupied disk");
        ItemStack disk = new ItemStack(new BootDrive());
        BootDrive.commit(disk, result.writes);
        long start = System.nanoTime();
        CaseWasm vm = boot(disk, prompt, memoryKiB);
        try {
            System.out.println(os + " booted in " + (System.nanoTime() - start) / 1_000_000 + " ms in fixture");
            NBTTagCompound state = new NBTTagCompound();
            vm.save(state);
            int ram = state.getCompoundTag("DiskCheckpoint").getInteger("RamBytes");
            if (ram <= 0) throw new AssertionError("Missing guest linear memory accounting");
            System.out.println(os + " idle linear memory " + ram + " bytes");
            BurmeseStitchTest.expectColor(vm, Integer.parseInt(color, 16));
            vm.paste("fastf");
            BurmeseStitchTest.waitFor(vm, "fastfetch");
            PeripheralConsoleTest.press(vm, 15, 9);
            PeripheralConsoleTest.press(vm, 28, 13);
            BurmeseStitchTest.waitFor(vm, prompt);
            if (!vm.terminal().contains(os.equals("selene") ? "KiB Lua heap in use" : "wasm32"))
                throw new AssertionError(vm.terminal());
            if (os.equals("selene")) {
                vm.paste("write proof.lua print('native Lua executed')\nrun proof.lua\n");
                BurmeseStitchTest.waitFor(vm, "native Lua executed\n" + prompt);
            } else {
                vm.paste("/bin/false.wasm\n");
                BurmeseStitchTest.waitFor(vm, "Exit 1\n" + prompt);
            }
            vm.paste("pastebin get Fixture9 downloaded\ncat downloaded\n");
            awaitOutput(vm, "pastebin fixture payload", prompt);
            vm.paste(os.equals("burmese") ? "echo persisted > proof\n" : "write proof persisted\n");
            BurmeseStitchTest.waitFor(vm, prompt);
            vm.paste("cat proof\n");
            BurmeseStitchTest.waitFor(vm, "persisted\n" + prompt);
        } finally {
            vm.detach();
        }
        vm = boot(disk, prompt, memoryKiB);
        try {
            vm.paste("cat proof\n");
            BurmeseStitchTest.waitFor(vm, "persisted\n" + prompt);
        } finally {
            vm.detach();
        }
        System.out.println(os + " passed");
    }
}
