package dev.industrialoc;



import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class BootAssembly {
   static final int CAPACITY = 4096;
   static final String FACTORY = "BOOT DISK";
   private static final int CORES = 1;
   private static final int IF_DUAL = 2;
   private static final int BOOT = 3;
   private static final int HALT = 4;
   private static final int READ = 5;
   private static final int WRITE = 6;
   private static final int WAIT = 7;
   private static final int JUMP = 8;
   static final int DISK = 3;
   static final int YIELD = 4;
   private static final List<String> SIDES = Arrays.asList("DOWN", "UP", "NORTH", "SOUTH", "WEST", "EAST");

   static byte[] assemble(String source) {
      Map<String, Integer> labels = new HashMap<>();
      List<String[]> program = new ArrayList<>();

      for (String raw : source.split("\\r?\\n")) {
         int comment = raw.indexOf(59);
         String line = (comment < 0 ? raw : raw.substring(0, comment)).trim().toUpperCase(Locale.ROOT);
         if (!line.isEmpty()) {
            if (line.endsWith(":")) {
               String label = line.substring(0, line.length() - 1);
               if (!label.matches("[A-Z_][A-Z0-9_]*") || labels.put(label, program.size()) != null) {
                  throw new IllegalArgumentException("Invalid or duplicate label: " + label);
               }
            } else {
               program.add(line.split("\\s+"));
            }
         }
      }

      ByteArrayOutputStream bytes = new ByteArrayOutputStream();

      for (String[] parts : program) {
         int operand = 0;
         String op = parts[0];
         int opcode;
         if (op.equals("CORES") && parts.length == 1) {
            opcode = 1;
         } else if (op.equals("HALT") && parts.length == 1) {
            opcode = 4;
         } else if (op.equals("WAIT") && parts.length == 1) {
            opcode = 7;
         } else if ((op.equals("IN") || op.equals("OUT")) && parts.length == 2 && SIDES.contains(parts[1])) {
            opcode = op.equals("IN") ? 5 : 6;
            operand = SIDES.indexOf(parts[1]);
         } else if ((op.equals("JMP") || op.equals("IF_DUAL")) && parts.length == 2 && labels.containsKey(parts[1])) {
            opcode = op.equals("JMP") ? 8 : 2;
            operand = labels.get(parts[1]) - bytes.size() / 2 - 1;
            if (operand < -128 || operand > 127) {
               throw new IllegalArgumentException("Branch out of range");
            }
         } else {
            if (!op.equals("BOOT") || parts.length != 2 || !parts[1].equals("LUA") && !parts[1].equals("SMP") && !parts[1].equals("DISK")) {
               throw new IllegalArgumentException("Unknown instruction or operand: " + String.join(" ", parts));
            }

            opcode = 3;
            operand = parts[1].equals("DISK") ? 3 : (parts[1].equals("SMP") ? 2 : 1);
         }

         bytes.write(opcode);
         bytes.write(operand);
      }

      if (bytes.size() != 0 && bytes.size() <= 4096) {
         return bytes.toByteArray();
      } else {
         throw new IllegalArgumentException("EEPROM program must fit in 4096 bytes");
      }
   }

   static int boot(byte[] rom, int sockets) {
      return run(rom, sockets, new BootAssembly.State(), null);
   }

   static int run(byte[] rom, int sockets, BootAssembly.State state, BootAssembly.Pins pins) {
      if (rom.length != 0 && rom.length <= 4096 && (rom.length & 1) == 0) {
         int pc = state.pc;

         for (int budget = 0; budget < 2048; budget++) {
            if (pc < 0 || pc + 1 >= rom.length) {
               throw new IllegalArgumentException("EEPROM PC outside image");
            }

            int opcode = rom[pc++];
            int operand = rom[pc++];
            switch (opcode) {
               case 1:
                  state.value = sockets;
                  break;
               case 2:
                  if (state.value >= 2) {
                     pc += 2 * operand;
                  }
                  break;
               case 3:
                  if (operand != 1 && operand != 2 && operand != 3) {
                     throw new IllegalArgumentException("Invalid firmware target");
                  }

                  return operand;
               case 4:
                  throw new IllegalArgumentException("EEPROM halted");
               case 5:
               case 6:
                  if (operand < 0 || operand >= 6 || pins == null) {
                     throw new IllegalArgumentException("Invalid redstone port");
                  }

                  if (opcode == 5) {
                     state.value = pins.read(operand);
                  } else {
                     pins.write(operand, Math.max(0, Math.min(15, state.value)));
                  }
                  break;
               case 7:
                  state.pc = pc;
                  return 4;
               case 8:
                  pc += 2 * operand;
                  break;
               default:
                  throw new IllegalArgumentException("Unknown EEPROM opcode");
            }
         }

         throw new IllegalArgumentException("EEPROM boot budget exceeded");
      } else {
         throw new IllegalArgumentException("Invalid EEPROM image size");
      }
   }

   interface Pins {
      int read(int var1);

      void write(int var1, int var2);
   }

   static final class State {
      int pc;
      int value;
   }
}
