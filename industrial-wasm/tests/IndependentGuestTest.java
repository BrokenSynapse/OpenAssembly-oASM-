package dev.industrialoc;

import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Collection;
import java.util.Base64;
import java.util.HexFormat;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class IndependentGuestTest {
    private static String text(Object value) {
        return value instanceof byte[] ? new String((byte[]) value, StandardCharsets.US_ASCII) : (String) value;
    }

    private static CaseWasm boot(ItemStack disk, String prompt, int memoryKiB, String os) throws Exception {
        CaseWasm vm = new CaseWasm();
        vm.hardware = new PeripheralConsoleTest.Fixture() {
            public Map<String, PeripheralCalls.Endpoint> discover() {
                Map<String, PeripheralCalls.Endpoint> endpoints = new HashMap<>(super.discover());
                endpoints.put("test-internet", internet);
                return endpoints;
            }

            private final PeripheralCalls.Endpoint internet = new PeripheralCalls.Endpoint() {
                    private Object payload;

                    public String type() { return "internet"; }
                    public Collection<String> methods() { return Arrays.asList("request", "repoIndex", "apcIndex", "iocStream"); }
                    public Object[] call(String method, Object[] args) {
                        if (method.equals("apcIndex")) {
                            payload = "demo\t1.0\thttps://raw.githubusercontent.com/test/test/main/demo.apc\n";
                            return new Object[]{"stream-token"};
                        }
                        if (method.equals("repoIndex")) {
                            if (!os.equals(text(args[0]))) throw new AssertionError("Unexpected guest");
                            payload = "demo\t1.0\tFixturePkg\n";
                            return new Object[]{"stream-token"};
                        }
                        if (method.equals("request")) {
                            String url = text(args[0]);
                            if (url.endsWith("/Fixture9")) payload = "pastebin fixture payload";
                            else if (url.endsWith("/demo.apc")) {
                                byte[] header = "APC1\ndemo\n1.0\nhome/demo.wasm\n\nhome/demo.cfg\n".getBytes(StandardCharsets.US_ASCII);
                                byte[] code = HexFormat.of().parseHex("0061736d010000000105016000017f030201000713010f696e647573747269616c5f6d61696e00000a0601040041000b");
                                byte[] bundle = Arrays.copyOf(header, header.length + code.length);
                                System.arraycopy(code, 0, bundle, header.length, code.length);
                                payload = bundle;
                            }
                            else if (url.endsWith("/FixturePkg"))
                                payload = os.equals("cerberus")
                                        ? Base64.getEncoder().encodeToString(HexFormat.of().parseHex(
                                            "0061736d010000000105016000017f030201000713010f696e647573747269616c5f6d61696e00000a0601040041000b"))
                                        : "print('package fixture ran')";
                            else throw new AssertionError("Unexpected URL " + url);
                            return new Object[]{"stream-token"};
                        }
                        if (!"stream-token".equals(text(args[0]))) throw new AssertionError("Unexpected stream");
                        switch (text(args[1])) {
                            case "finishConnect": return new Object[]{true};
                            case "response": return new Object[]{200L};
                            case "read":
                                if (payload == null) return new Object[0];
                                Object current = payload;
                                payload = null;
                                return new Object[]{current};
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

    private static void packageCommands(CaseWasm vm, String os, String prompt) throws Exception {
        String manager = os.equals("cerberus") ? "apc" : os.equals("selene") ? "spi" : "pip";
        String subHelp = manager.equals("pip") ? "pip refresh" : manager + (manager.equals("apc") ? " -rm" : " -r");
        vm.paste("help\n");
        awaitOutput(vm, manager, prompt);
        vm.paste("help " + manager + "\n");
        awaitOutput(vm, subHelp + " ", prompt);
        vm.paste(manager + " --help\n");
        awaitOutput(vm, manager + " --help", prompt);
        if (os.equals("cerberus")) {
            vm.paste("apc -dk demo@1.0\n");
            awaitOutput(vm, "Cached /home/.apc-cache-demo@1.0.apc", prompt);
            vm.paste("apc -iv \"demo@1.0\"\n");
            awaitOutput(vm, "Installed demo@1.0", prompt);
            vm.paste("apc -q demo\n");
            awaitOutput(vm, "demo@1.0 /home/demo.wasm", prompt);
            vm.paste("hexdump -C demo.wasm\n");
            awaitOutput(vm, "00 61 73 6d 01 00", prompt);
            vm.paste("lscpu -v\n");
            awaitOutput(vm, "Guest architecture: wasm32", prompt);
            vm.paste("lspci -t\n");
            awaitOutput(vm, "Guest peripheral bus", prompt);
            vm.paste("lsmem -c\n");
            awaitOutput(vm, "Memory channel topology", prompt);
            vm.paste("lsblk -a\n");
            awaitOutput(vm, "Optical  0 bytes", prompt);
            vm.paste("ip link show\n");
            awaitOutput(vm, "sir0: UP  test-internet", prompt);
            vm.paste("apc -ifv ./.apc-cache-demo@1.0.apc\n");
            awaitOutput(vm, "Writing /home/demo.wasm\nInstalled demo@1.0", prompt);
            vm.paste("apc -rma demo\n");
            awaitOutput(vm, "Package removed.", prompt);
            vm.paste("apc -c\n");
            awaitOutput(vm, "Download cache cleared.", prompt);
        } else {
            vm.paste(manager + (os.equals("selene") ? " -a" : " install") + " \"demo\"\n");
            awaitOutput(vm, "package fixture ran", prompt);
        }
        System.out.println(os + " package help and quoted install passed");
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
        CaseWasm vm = boot(disk, prompt, memoryKiB, os);
        try {
            packageCommands(vm, os, prompt);
            if (args.length > 2 && args[2].equals("packages")) return;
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
        vm = boot(disk, prompt, memoryKiB, os);
        try {
            vm.paste("cat proof\n");
            BurmeseStitchTest.waitFor(vm, "persisted\n" + prompt);
        } finally {
            vm.detach();
        }
        System.out.println(os + " passed");
    }
}
