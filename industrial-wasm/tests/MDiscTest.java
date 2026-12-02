package dev.industrialoc;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public final class MDiscTest {
    public static void main(String[] args) throws Exception {
        MDisc blank = new MDisc(0,0);
        MDisc first = blank.append(3000000);
        try { first.append(1); throw new AssertionError("overwrote a live session"); } catch(IOException expected) {}
        MDisc cleared = first.clear();
        if(cleared.logicalFree()!=4700000 || cleared.recordable()!=1700000) throw new AssertionError("clear refunded bytes");
        try { cleared.append(1700001); throw new AssertionError("overburn"); } catch(IOException expected) {}
        MDisc full=cleared.append(1700000);
        if(full.logicalFree()!=3000000 || full.recordable()!=0) throw new AssertionError("full");
        byte[] image=Files.readAllBytes(Paths.get(args[0]));
        Path folder=Files.createTempDirectory("ioc-optical-test");
        String id=MDisc.archive(image,folder);
        Path file=folder.resolve(id+".iso");
        if(!id.equals(MDisc.archive(image,folder)) || !Arrays.equals(image,Files.readAllBytes(file))) throw new AssertionError("image changed");
        Files.delete(file); Files.delete(folder);
        try { new InstallationCD(new ByteArrayInputStream(new byte[4700001])); throw new AssertionError("oversized image"); }
        catch(IOException expected) { if(!expected.getMessage().contains("Oversized")) throw expected; }
        System.out.println("Verified write-once sessions, exact capacity boundary, image archive and ISO size enforcement.");
    }
}
