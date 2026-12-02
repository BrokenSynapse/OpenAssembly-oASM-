package dev.industrialoc;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

/** Read-only ISO-9660 root directory with 2048-byte logical sectors. */
final class InstallationCD {
    private static final int SECTOR = 2048;
    private final byte[] bytes;
    private final int directory, limit;
    private String stockMedia = "";

    InstallationCD() throws IOException { this(""); }
    InstallationCD(String media) throws IOException { this(openMedia(media)); stockMedia=media; }
    static Path mediaFolder() {
        return net.minecraftforge.fml.common.Loader.instance().getConfigDir().toPath().resolve("industrialoc/media");
    }
    static int mediaSize(String media) throws IOException {
        if (media.equals("ioc-openos-lts")) media = "ioc-selene";
        if (!media.isEmpty() && !media.equals("ioc-lua551") && !media.equals("ioc-cerberus") && !media.equals("ioc-benchmark") && !media.equals("ioc-python") && !media.equals("ioc-burmese") && !media.equals("ioc-devkit") && !media.equals("ioc-selene")) {
            Path file=mediaPath(media.equals("ioc-openos")?"openos":media);
            long size=Files.size(file);
            if(size>MDisc.BD_CAPACITY) throw new IOException("Oversized optical media");
            return (int)size;
        }
        return imageBytes(media).length;
    }
    static byte[] imageBytes(String media) throws IOException { return readImage(openMedia(media)); }
    private static Path mediaPath(String media) throws IOException {
        if (media.matches("burn-[0-9a-f]{64}")) return mediaFolder().resolve("recordings").resolve(media+".iso");
        if (!media.matches("[a-zA-Z0-9_-]{1,48}")) throw new IOException("Invalid media identifier");
        return mediaFolder().resolve(media+".iso");
    }
    private static InputStream openMedia(String media) throws IOException {
        if (media.equals("ioc-openos-lts")) media = "ioc-selene";
        if (media.equals("ioc-stitch")) throw new IOException("This installation disc has been retired");
        if (media.equals("ioc-openos")) media = "openos"; // Existing internal trays.
        InputStream source;
        if (media.isEmpty()) source = InstallationCD.class.getResourceAsStream("/assets/industrialoc/wasm/install.iso");
        else if (media.equals("ioc-lua551") || media.equals("ioc-cerberus") || media.equals("ioc-benchmark") || media.equals("ioc-python") || media.equals("ioc-burmese") || media.equals("ioc-devkit") || media.equals("ioc-selene"))
            source=InstallationCD.class.getResourceAsStream("/assets/industrialoc/wasm/"+media.substring(4)+".iso");
        else {
            Path iso=mediaPath(media);
            if (!Files.isRegularFile(iso) || Files.size(iso)>MDisc.BD_CAPACITY) throw new IOException("Unknown or oversized optical media");
            source = Files.newInputStream(iso);
        }
        return source;
    }
    private static byte[] readImage(InputStream source) throws IOException {
        try (InputStream in = source) {
            if (in == null) throw new IOException("Installation CD image missing");
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (n>MDisc.BD_CAPACITY-data.size()) throw new IOException("Oversized optical media");
                data.write(buffer,0,n);
            }
            return data.toByteArray();
        }
    }
    InstallationCD(InputStream source) throws IOException {
        bytes=readImage(source);
        int pvd = 16 * SECTOR;
        if (bytes.length < pvd + SECTOR || bytes[pvd] != 1 ||
                !"CD001".equals(new String(bytes,pvd+1,5,StandardCharsets.US_ASCII))) throw new IOException("Invalid CD volume");
        int root = pvd + 156;
        directory = extent(root);
        limit = directory + size(root);
    }
    private int u32(int i) {
        return (bytes[i]&255) | (bytes[i+1]&255)<<8 | (bytes[i+2]&255)<<16 | bytes[i+3]<<24;
    }
    private int extent(int record) throws IOException {
        long offset = Integer.toUnsignedLong(u32(record+2))*SECTOR;
        if (offset > bytes.length) throw new IOException("Invalid CD sector");
        return (int)offset;
    }
    private int size(int record) throws IOException {
        int n = u32(record+10);
        if (n < 0 || n > bytes.length-extent(record)) throw new IOException("Invalid CD extent");
        return n;
    }
    byte[] read(String name) throws IOException {
        for (int p = directory; p < limit;) {
            int length = bytes[p]&255;
            if (length == 0) { p += SECTOR - p%SECTOR; continue; }
            if (length < 34 || p+length > limit) throw new IOException("Invalid CD directory");
            int chars = bytes[p+32]&255;
            if (chars > length-33) throw new IOException("Invalid CD filename");
            if (name.equals(new String(bytes,p+33,chars,StandardCharsets.US_ASCII))) {
                int at = extent(p);
                return Arrays.copyOfRange(bytes, at, at+size(p));
            }
            p += length;
        }
        throw new FileNotFoundException("File missing from CD: " + name);
    }

    byte[] system() throws IOException {
        try{return read("SYSTEM.WAS;1");}catch(FileNotFoundException legacy){return null;}
    }
    byte[] upgrade(byte[] base, int recorded, int capacity) throws IOException, InterruptedException {
        Reply release = run("install", 1, 0, new byte[0], false, recorded, Math.max(capacity, BootDrive.CAPACITY));
        if (release.code != 0 || release.writes == null) throw new IOException("Could not read OS from upgrade disc.");
        return StockOsUpgrade.apply(stockMedia, base, release.writes, capacity);
    }

    static final class Reply {
        final int code;
        final int target;
        final String output;
        final byte[] writes;
        Reply(int code,int target,String output,byte[] writes) {
            this.code=code; this.target=target; this.output=output; this.writes=writes;
        }
    }
    Reply run(String command, int bays, int selected, byte[] base, boolean occupied) throws IOException, InterruptedException {
        return run(command,bays,selected,base,occupied,-1);
    }
    Reply run(String command,int bays,int selected,byte[] base,boolean occupied,int recorded) throws IOException, InterruptedException {
        return run(command,bays,selected,base,occupied,recorded,BootDrive.CAPACITY);
    }
    Reply run(String command,int bays,int selected,byte[] base,boolean occupied,int recorded,int capacity) throws IOException, InterruptedException {
        if ("upgrade".equals(command) && StockOsUpgrade.supported(stockMedia)) {
            if (selected<0 || selected>=31 || (bays & (1<<selected))==0 || !occupied)
                return new Reply(0, selected, "Select the HDD with the installed OS.", null);
            try {
                byte[] updated = upgrade(base, recorded, capacity);
                return new Reply(0, selected, "OS upgraded in place. Boot the same HDD.", Arrays.equals(base,updated)?null:updated);
            } catch (IOException error) {
                return new Reply(0, selected, error.getMessage(), null);
            }
        }
        MDisc state=new MDisc(bytes.length,recorded==-1 ? bytes.length : recorded,Math.max(bytes.length,recorded)>MDisc.CAPACITY?MDisc.BD_CAPACITY:MDisc.CAPACITY);
        Path shell = Files.createTempFile("industrialoc-cd", ".wasm");
        Process proc = null;
        java.util.concurrent.ScheduledFuture<?> timeout=null;
        try {
            Files.write(shell, read("BOOT.BIN;1"));
            proc = new ProcessBuilder(CaseWasm.assets().resolve("industrial-worker.exe").toString(),
                    shell.toString(), "0", shell.toString()).redirectErrorStream(true).start();
            timeout=CaseWasm.deadline(proc,90);
            final int initialSelection = selected;
            byte[] staged = null;
            int used = base.length;
            StringBuilder output = new StringBuilder();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.US_ASCII));
                 PrintWriter out = new PrintWriter(proc.getOutputStream(), true)) {
                int reply = 0;
                for (int tick = 0; tick < 131072; tick++) {
                    out.println("STEP " + tick + " 1 " + reply);
                    String line = in.readLine();
                    if (line != null && line.startsWith("DONE ")) {
                        int code = Integer.parseInt(line.substring(5));
                        return new Reply(code,selected,output.toString(),code == 0 && staged != null ? Arrays.copyOf(staged,used) : null);
                    }
                    if (line != null && line.startsWith("PAUSED 0 ")) continue; // Metered computation between device calls.
                    if (line == null || !line.startsWith("PAUSED 1 7 ")) throw new IOException("CD shell failed: " + line);
                    String[] args = line.split(" ");
                    int op = Integer.parseInt(args[3]), index = Integer.parseUnsignedInt(args[4]);
                    if (op == 0 && index >= 0) reply = index < command.length() ? command.charAt(index) : 0;
                    else if (op == 2) reply = bays;
                    else if (op == 3) reply = selected;
                    else if (op == 12) reply = state.logicalFree();
                    else if (op == 13) reply = state.recordable();
                    else if(op==17) {
                        int cd=Integer.parseUnsignedInt(args[5]);
                        if(index<0 || index>capacity-512 || cd<0 || cd>bytes.length-512)
                            throw new IOException("Sector comparison bounds");
                        byte[] disk=staged==null?base:staged;
                        reply=1;
                        for(int j=0;j<512;j++) if((index+j<used?disk[index+j]:0)!=bytes[cd+j]) {reply=0;break;}
                    } else if (op == 15) reply=used;
                    else if (op == 18) reply=capacity;
                    else if (op == 14) reply = state.capacity;
                    else if (op == 4 && index >= 0 && index <= bytes.length-4) reply = u32(index);
                    else if (op == 8 && staged == null) {
                        reply = index >= 0 && index < 4 && (bays & (1<<index)) != 0 ? 1 : 0;
                        // A new selection applies to the next command's disk snapshot.
                        if (reply == 1) selected=index;
                    } else if (op == 9) {
                        if (output.length() < 240 && (index == 10 || index >= 32 && index < 127)) output.append((char)index);
                        reply=1;
                    } else if (op == 10) reply=occupied ? 1 : 0;
                    else if (op == 11 && index>=0 && index<=capacity-4) {
                        byte[] disk=staged==null?base:staged;
                        reply=0;
                        for(int j=0;j<4 && index+j<used;j++)reply|=(disk[index+j]&255)<<(8*j);
                    } else if ((op==5 || op==6 || op==16) && selected==initialSelection && selected>=0 && selected<4 && (bays & (1<<selected))!=0) {
                        int arg=Integer.parseUnsignedInt(args[5]);
                        int dest=op==5?index:arg, length=op==5?4:512;
                        if(dest<0 || dest>capacity-length) throw new IOException("HDD bounds");
                        if(staged==null)staged=Arrays.copyOf(base,Math.max(4096,base.length));
                        if(dest+length>staged.length) staged=Arrays.copyOf(staged,Math.min(capacity,Math.max(dest+length,2*staged.length)));
                        if(op==5) for(int j=0;j<4;j++)staged[dest+j]=(byte)(arg>>>(8*j));
                        else if(op==16) {
                            if(index<0 || index>capacity-length) throw new IOException("HDD source bounds");
                            int count=Math.max(0,Math.min(length,used-index));
                            if(count>0) System.arraycopy(staged,index,staged,dest,count);
                            Arrays.fill(staged,dest+count,dest+length,(byte)0);
                        } else {
                            if(index<0 || index>bytes.length-length)throw new IOException("CD bounds");
                            System.arraycopy(bytes,index,staged,dest,length);
                        }
                        used=Math.max(used,dest+length);
                        reply=1;
                    } else throw new IOException("Unsupported optical operation");
                }
                throw new IOException("CD shell exceeded its instruction slices");
            }
        } finally {
            if(timeout!=null)timeout.cancel(false);
            if (proc != null) { proc.destroyForcibly(); proc.waitFor(); }
            Files.deleteIfExists(shell);
        }
    }
}
