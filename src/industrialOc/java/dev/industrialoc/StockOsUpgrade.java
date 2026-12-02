package dev.industrialoc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Builds a new disk image from trusted optical media and an immutable HDD snapshot. */
final class StockOsUpgrade {
    private static final int SECTOR = 512;
    private static final int BOOT_ENTRY = 446;
    private static final int DATA_ENTRY = 462;
    private static final List<String> BURMESE_FILES = List.of(
        "boot/init.py", "lib/download.py", "lib/line_editor.py", "lib/package_repo.py", "lib/shell_tools.py");

    private record Layout(int dataStart, int dataEnd, String owner) {}
    private record Member(String name, int start, int end, boolean deleted) {}

    private StockOsUpgrade() {}

    static boolean supported(String media) {
        return "ioc-cerberus".equals(media) || "ioc-selene".equals(media) || "ioc-burmese".equals(media);
    }

    static byte[] apply(String media, byte[] existing, byte[] fresh, int capacity) throws IOException {
        Layout old = layout(existing, capacity);
        Layout release = layout(fresh, Math.max(capacity, BootDrive.CAPACITY));
        if (!matches(media, old.owner) || !matches(media, release.owner))
            throw new IOException("This disc does not match the installed OS. Drive unchanged.");

        boolean selene = media.equals("ioc-selene");
        byte[] data;
        if (selene) {
            if (old.dataEnd != capacity) throw invalid();
            // Selene's journal is relative to its data partition, including unused room.
            data = existing.length <= old.dataStart ? new byte[0] :
                Arrays.copyOfRange(existing, old.dataStart, existing.length);
        } else {
            if (existing.length > old.dataEnd) throw invalid();
            data = media.equals("ioc-burmese")
                ? burmeseArchive(existing, old, fresh, release)
                : Arrays.copyOfRange(existing, old.dataStart, existing.length);
        }
        int partitionBytes = selene ? capacity - release.dataStart :
            media.equals("ioc-cerberus") ? old.dataEnd - old.dataStart : data.length;
        if (partitionBytes < SECTOR || partitionBytes > capacity - release.dataStart || data.length > partitionBytes)
            throw new IOException("Not enough free space for the OS upgrade. Drive unchanged.");

        byte[] next = Arrays.copyOf(existing, release.dataStart + data.length);
        System.arraycopy(fresh, SECTOR, next, SECTOR, Math.min(fresh.length, release.dataStart) - SECTOR);
        if (fresh.length < release.dataStart) Arrays.fill(next, fresh.length, release.dataStart, (byte) 0);
        System.arraycopy(data, 0, next, release.dataStart, data.length);
        putInt(next, BOOT_ENTRY + 12, release.dataStart / SECTOR - 1);
        putInt(next, DATA_ENTRY + 8, release.dataStart / SECTOR);
        putInt(next, DATA_ENTRY + 12, partitionBytes / SECTOR);
        return next;
    }

    private static boolean matches(String media, String owner) {
        return switch (media) {
            case "ioc-cerberus" -> owner.equals("Cerberus");
            case "ioc-selene" -> owner.startsWith("Selene ");
            case "ioc-burmese" -> owner.equals("Burmese") || owner.equals("Python 3.15.2");
            default -> false;
        };
    }

    private static Layout layout(byte[] disk, int capacity) throws IOException {
        if (disk.length < 3 * SECTOR || disk.length > capacity || disk[510] != 0x55 || disk[511] != (byte) 0xaa ||
            disk[BOOT_ENTRY + 4] != (byte) 0xda || disk[DATA_ENTRY + 4] != (byte) 0xdb ||
            BootDrive.word(disk, BOOT_ENTRY + 8) != 1) throw invalid();
        for (int i = DATA_ENTRY + 16; i < 510; i++) if (disk[i] != 0) throw invalid();
        long start = Integer.toUnsignedLong(BootDrive.word(disk, DATA_ENTRY + 8)) * SECTOR;
        long size = Integer.toUnsignedLong(BootDrive.word(disk, DATA_ENTRY + 12)) * SECTOR;
        if (start < 3L * SECTOR || start + size > capacity || size == 0 ||
            start / SECTOR != Integer.toUnsignedLong(BootDrive.word(disk, BOOT_ENTRY + 12)) + 1) throw invalid();
        Member boot = member(disk, SECTOR, (int) Math.min(start, disk.length));
        if (!boot.name.equals("boot.wasm") || boot.deleted || BootDrive.word(disk, 2 * SECTOR) != 0x6d736100 ||
            BootDrive.word(disk, 2 * SECTOR + 4) != 1) throw invalid();
        if (boot.end > start - 2L * SECTOR) throw invalid();
        for (int i = boot.end; i < Math.min(start, disk.length); i++) if (disk[i] != 0) throw invalid();
        return new Layout((int) start, (int) (start + size), text(disk, SECTOR + 265, 32));
    }

    private static byte[] burmeseArchive(byte[] existing, Layout old, byte[] fresh, Layout release) throws IOException {
        Map<String, Member> stock = new HashMap<>();
        for (int at = release.dataStart; at < fresh.length && fresh[at] != 0;) {
            Member entry = member(fresh, at, Math.min(fresh.length, release.dataEnd));
            if (BURMESE_FILES.contains(entry.name) && !entry.deleted) stock.put(entry.name, entry);
            at = entry.end;
        }
        if (stock.size() != BURMESE_FILES.size()) throw new IOException("Upgrade disc is missing package-manager files.");
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        boolean hasInit = false;
        int members = 0;
        int boundary = Math.min(existing.length, old.dataEnd);
        int at = old.dataStart;
        while (at < boundary && existing[at] != 0) {
            Member entry = member(existing, at, boundary);
            if (entry.name.equals("boot/init.py") && !entry.deleted) hasInit = true;
            if (!BURMESE_FILES.contains(entry.name) || entry.deleted) {
                result.write(existing, at, entry.end - at);
                members++;
            }
            at = entry.end;
        }
        if (!hasInit || boundary - at < 2 * SECTOR || members + BURMESE_FILES.size() > 1024) throw invalid();
        // Refuse layouts with more data after the archive terminator.
        for (int i = at; i < existing.length; i++) if (existing[i] != 0) throw invalid();
        for (String name : BURMESE_FILES) {
            Member entry = stock.get(name);
            result.write(fresh, entry.start, entry.end - entry.start);
        }
        result.writeBytes(new byte[2 * SECTOR]);
        return result.toByteArray();
    }

    private static Member member(byte[] disk, int at, int boundary) throws IOException {
        if (at > boundary - SECTOR || !text(disk, at + 257, 6).equals("ustar")) throw invalid();
        int sum = 0;
        for (int i = 0; i < SECTOR; i++) sum += i >= 148 && i < 156 ? 32 : disk[at + i] & 255;
        if (sum != octal(disk, at + 148, 8)) throw invalid();
        long size = octal(disk, at + 124, 12);
        long end = at + SECTOR + (size + SECTOR - 1) / SECTOR * SECTOR;
        if (size < 0 || end > boundary) throw invalid();
        return new Member(text(disk, at, 100), at, (int) end, disk[at + 156] == 'D');
    }

    private static long octal(byte[] bytes, int offset, int length) throws IOException {
        try { return Long.parseLong(text(bytes, offset, length).trim(), 8); }
        catch (NumberFormatException error) { throw invalid(); }
    }

    private static String text(byte[] bytes, int offset, int length) {
        int end = offset;
        while (end < offset + length && bytes[end] != 0) end++;
        return new String(bytes, offset, end - offset, StandardCharsets.US_ASCII);
    }

    private static void putInt(byte[] disk, int offset, int value) {
        for (int i = 0; i < 4; i++) disk[offset + i] = (byte) (value >>> (8 * i));
    }

    private static IOException invalid() {
        return new IOException("Unrecognized OS disk layout. Drive unchanged.");
    }
}
