package dev.industrialoc;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.NBTTagCompound;

/** Run with assertions enabled against the named build. No commercial data needed. */
public final class MediaRegression {
    static CheckpointWire wire(ByteArrayOutputStream bytes) {
        return new CheckpointWire(new ByteArrayInputStream(bytes.toByteArray()));
    }

    static void indexedFrame() throws IOException {
        // A single vertical span writes the last byte of the 320x200 frame.
        byte[] commands = new byte[44 + 128 + 256];
        ByteBuffer.wrap(commands).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(8192).putInt(1).putInt(commands.length).putInt(63999).putInt(-1).putInt(44).putInt(172);
        commands[44] = 1;
        commands[173] = 42;
        byte[] frame = new byte[64000];
        new Random(1).nextBytes(frame);
        var replies = new ByteArrayOutputStream();
        var worker = new DataOutputStream(replies);
        worker.writeBytes("BYTES\n");
        worker.write(commands);
        worker.writeBytes("BYTES\n");
        worker.write(frame);
        worker.writeBytes("OK\n".repeat(4));
        PixelGpu gpu = new PixelGpu(new NBTTagCompound(), 1048576);
        gpu.format = 1;
        gpu.back = new byte[frame.length];
        var out = new StringWriter();
        int result = IndexedShader.submit(gpu, 0, commands.length, wire(replies), new PrintWriter(out));
        assert result == 1;
        frame[63999] = 42;
        var lines = out.toString().lines().skip(2).toList();
        assert lines.size() == 4;
        int offset = 0;
        for (String line : lines) {
            String[] fields = line.split(" ");
            assert fields[0].equals("DATA") && Integer.parseInt(fields[1]) == 8192 + offset;
            byte[] part = HexFormat.of().parseHex(fields[2]);
            assert Arrays.equals(frame, offset, offset + part.length, part, 0, part.length);
            offset += part.length;
        }
        assert offset == frame.length;
    }

    static void removableWrite() throws IOException {
        byte[] data = new byte[1048684];
        new Random(2).nextBytes(data);
        var replies = new ByteArrayOutputStream();
        var worker = new DataOutputStream(replies);
        for (int offset = 0; offset < data.length; offset += 16384) {
            worker.writeBytes("BYTES\n");
            worker.write(data, offset, Math.min(16384, data.length - offset));
        }
        var state = new NBTTagCompound();
        boolean accepted = AppDrive.request(9, 26, 0, data.length, state, wire(replies), new PrintWriter(Writer.nullWriter()));
        assert accepted && Arrays.equals(data, state.func_74770_j("RmOp"));
    }

    static void writeCues() {
        var cd = new DriveSounds.Voice();
        assert "spin".equals(cd.burst(DriveSounds.CD, DriveSounds.SEEK, 0));
        assert cd.write(1, -1, 32768);
        assert !cd.write(2, -1, 32768);
        assert !cd.nextWrite(18, -1);
        assert cd.nextWrite(19, -1);
        assert !cd.nextWrite(60, -1);
        for (int format = 0; format < 3; format++) {
            var drive = new DriveSounds.Voice();
            assert "seek".equals(drive.burst(DriveSounds.FLOPPY, DriveSounds.SEEK, 0));
            assert drive.write(2, format, 70000);
            assert drive.burst(DriveSounds.FLOPPY, DriveSounds.READ, 5) == null;
            assert !drive.nextWrite(14, format);
            assert drive.nextWrite(15, format);
            assert drive.nextWrite(28, format);
            assert !drive.nextWrite(41, format);
            assert drive.write(42, format, 85000);
            drive.reset();
            assert !drive.nextWrite(55, format);
        }
    }

    static void discSlots() throws IOException {
        var data = new byte[55000];
        var random = new Random(3);
        for (int capacity : new int[]{MDisc.RW_CAPACITY, MDisc.CAPACITY, MDisc.BD_CAPACITY}) {
            var disc = new MDisc(0, 0, capacity);
            var files = new DiscFiles(new byte[0]);
            for (String game : List.of("doom", "quake")) {
                boolean doom = game.equals("doom");
                int slots = doom ? 6 : 21;
                assert Arrays.equals(Removable.opticalIndex(files, game), new byte[slots*64]);
                String path = doom ? "doomsav5.dsg" : "quake20.sav";
                for (int i = 0; i < 2; i++) {
                    random.nextBytes(data);
                    var session = files.edit(disc, path, data);
                    disc = session.state();
                    files = new DiscFiles(session.image());
                    var headers = Removable.opticalIndex(files, game);
                    assert Arrays.equals(headers, (slots-1)*64, slots*64, data, 0, 64);
                    var entry = files.find(path);
                    assert Arrays.equals(files.data, entry.start(), entry.start()+entry.size(), data, 0, data.length);
                }
            }
            assert files.find("doomsav5.dsg") != null && files.find("quake20.sav") != null;
            assert (disc.recorded == disc.visible) == (capacity == MDisc.RW_CAPACITY);
        }
    }

    static void screen(String name, int width, int height) throws IOException {
        String[] entries = {"PLAYPAL","COLORMAP","PNAMES","TEXTURE1","S_START","S_END","F_START","F_END",
            "E1M1","THINGS","LINEDEFS","SIDEDEFS","VERTEXES","SEGS","SSECTORS","NODES","SECTORS","REJECT","BLOCKMAP",name};
        int patch = 12 + 16 * entries.length;
        int length = 8 + 5 * width;
        var wad = ByteBuffer.allocate(patch + length).order(ByteOrder.LITTLE_ENDIAN);
        wad.putInt(0x44415749).putInt(entries.length).putInt(12);
        for (String entry : entries) {
            int next = wad.position() + 16;
            wad.putInt(patch).putInt(entry.equals(name) ? length : 0).put(entry.getBytes(StandardCharsets.US_ASCII)).position(next);
        }
        wad.putShort((short)width).putShort((short)height).putInt(0);
        for (int x = 0; x < width; x++) wad.putInt(8 + width * 4 + x);
        Arrays.fill(wad.array(), wad.position(), wad.capacity(), (byte)255);
        Path file = Files.createTempFile("oasm-screen-", ".wad");
        try {
            Files.write(file, wad.array());
            var input = new DoomWad.Input(file, Files.size(file), Files.getLastModifiedTime(file));
            var image = DoomWad.load(List.of(input), DoomLaunch.DEFAULT);
            var view = ByteBuffer.wrap(image.data()).order(ByteOrder.LITTLE_ENDIAN);
            assert view.getShort(patch) == 320 && view.getShort(patch + 2) == height;
            for (int x = 0; x < 320; x++) {
                assert view.getInt(patch + 8 + 4 * x) == 8 + width * 4 + (width - 320) / 2 + x;
            }
            assert Arrays.equals(Files.readAllBytes(file), wad.array());
            if (width == 320) assert Arrays.equals(image.data(), wad.array());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    static void motors(boolean rex, String[] args) throws IOException {
        var mixer = new MotorMixer();
        var voice = mixer.add(rex, 0, false);
        voice.left = voice.right = 1;
        assert voice.speed == 1.0;
        var pcm = new ByteArrayOutputStream();
        for (int i = 0; i < 135; i++) pcm.writeBytes(mixer.render());
        mixer.stop(voice, true);
        for (int i = 0; i < 100 && !mixer.empty(); i++) pcm.writeBytes(mixer.render());
        assert mixer.empty() && voice.down > 64000;
        if (args.length != 0) {
            var fmt = new javax.sound.sampled.AudioFormat(32000, 16, 2, true, false);
            try (var stream = new javax.sound.sampled.AudioInputStream(
                    new ByteArrayInputStream(pcm.toByteArray()), fmt, pcm.size()/4)) {
                javax.sound.sampled.AudioSystem.write(stream, javax.sound.sampled.AudioFileFormat.Type.WAVE,
                    Path.of(args[0], rex ? "Velocirex.wav" : "Brown.wav").toFile());
            }
        }
        var first = mixer.add(rex, 0, false);
        var second = mixer.add(rex, 1, false);
        assert second.start - first.start == 8000 && Math.abs(second.speed - first.speed) < .00151;
    }

    static void raidRows() {
        char[][] screen = new char[3][80];
        for (char[] row : screen) Arrays.fill(row, ' ');
        RaidMenu.drawRow(screen, 0, "> [x] 1", "Magtech X30K", "Blank");
        RaidMenu.drawRow(screen, 1, "  [C] 10", "Simtongue 8MiB SSD", "Cache abcdef");
        RaidMenu.drawRow(screen, 2, "  [ ] 32", "Custom drive " + "x".repeat(50), "RAID abcdef  16/16   Missing head");
        assert new String(screen[0]).startsWith("> [x] 1   Magtech X30K");
        assert new String(screen[0]).indexOf("Blank") == 42;
        assert new String(screen[1]).startsWith("  [C] 10  Simtongue 8MiB SSD");
        assert new String(screen[1]).indexOf("Cache abcdef") == 42;
        assert new String(screen[2]).stripTrailing().endsWith("...  RAID abcdef  16/16   Missing head");
    }

    static void workingDirectory() {
        NBTTagCompound state = new NBTTagCompound();
        state.func_74768_a("TextColumns", 120);
        for (String line : List.of("/1/home # help", "/2 # ls", "/12/files #", "/ # ls", "text /4 #", "/97 #")) {
            state.func_74778_a("TextCells", " ".repeat(120)+line+" ");
            state.func_74768_a("ScreenCaret", 121+line.length());
            int expected = line.startsWith("/1/") ? 1 : line.startsWith("/2 ") ? 2 : line.startsWith("/12/") ? 12 : 0;
            assert AppDrive.promptVolume(state) == expected;
        }
    }

    public static void main(String[] args) throws IOException {
        if (!MediaRegression.class.desiredAssertionStatus()) throw new IllegalStateException("Run with -ea");
        indexedFrame();
        removableWrite();
        writeCues();
        discSlots();
        assert DriveSounds.playbackGain(DriveSounds.BROWN) == .5F;
        assert DriveSounds.playbackGain(DriveSounds.REX) == .5F;
        assert DriveSounds.playbackGain(DriveSounds.CD) == 1F;
        assert DriveSounds.playbackGain(DriveSounds.FLOPPY) == 1F;
        motors(false, args);
        motors(true, args);
        raidRows();
        workingDirectory();
        screen("TITLEPIC", 320, 200);
        screen("TITLEPIC", 560, 200);
        screen("STBAR", 576, 32);
        System.out.println("Indexed readback, removable media, motors, RAID rows, prompt and WAD screen tests passed.");
    }
}
