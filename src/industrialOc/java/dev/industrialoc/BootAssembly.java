package dev.industrialoc;

import java.io.ByteArrayOutputStream;
import java.util.*;

/** IndustrialOC boot ROM version 1. All instructions are two bytes. */
final class BootAssembly {
    static final int CAPACITY = 4096;
    static final String FACTORY = "BOOT DISK";
    private static final int CORES = 1, IF_DUAL = 2, BOOT = 3, HALT = 4, READ = 5, WRITE = 6, WAIT = 7, JUMP = 8;
    static final int DISK = 3, YIELD = 4;
    private static final List<String> SIDES = Arrays.asList("DOWN", "UP", "NORTH", "SOUTH", "WEST", "EAST");
    interface Pins { int read(int side); void write(int side, int level); }
    static final class State { int pc, value; }

    static byte[] assemble(String source) {
        Map<String,Integer> labels = new HashMap<>();
        List<String[]> program = new ArrayList<>();
        for (String raw : source.split("\\r?\\n")) {
            int comment = raw.indexOf(';');
            String line = (comment < 0 ? raw : raw.substring(0, comment)).trim().toUpperCase(Locale.ROOT);
            if (line.isEmpty()) continue;
            if (line.endsWith(":")) {
                String label = line.substring(0, line.length()-1);
                if (!label.matches("[A-Z_][A-Z0-9_]*") || labels.put(label, program.size()) != null)
                    throw new IllegalArgumentException("Invalid or duplicate label: " + label);
            } else program.add(line.split("\\s+"));
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (String[] parts : program) {
            int opcode, operand = 0;
            String op = parts[0];
            if (op.equals("CORES") && parts.length == 1) opcode = CORES;
            else if (op.equals("HALT") && parts.length == 1) opcode = HALT;
            else if (op.equals("WAIT") && parts.length == 1) opcode = WAIT;
            else if ((op.equals("IN") || op.equals("OUT")) && parts.length == 2 && SIDES.contains(parts[1])) {
                opcode = op.equals("IN") ? READ : WRITE;
                operand = SIDES.indexOf(parts[1]);
            } else if ((op.equals("JMP") || op.equals("IF_DUAL")) && parts.length == 2 && labels.containsKey(parts[1])) {
                opcode = op.equals("JMP") ? JUMP : IF_DUAL;
                operand = labels.get(parts[1]) - bytes.size()/2 - 1;
                if (operand < -128 || operand > 127) throw new IllegalArgumentException("Branch out of range");
            } else if (op.equals("BOOT") && parts.length == 2 && (parts[1].equals("LUA") || parts[1].equals("SMP") || parts[1].equals("DISK"))) {
                opcode = BOOT;
                operand = parts[1].equals("DISK") ? DISK : parts[1].equals("SMP") ? 2 : 1;
            } else throw new IllegalArgumentException("Unknown instruction or operand: " + String.join(" ", parts));
            bytes.write(opcode);
            bytes.write(operand);
        }
        if (bytes.size() == 0 || bytes.size() > CAPACITY) throw new IllegalArgumentException("EEPROM program must fit in 4096 bytes");
        return bytes.toByteArray();
    }

    static int boot(byte[] rom, int sockets) {
        return run(rom, sockets, new State(), null);
    }
    static int run(byte[] rom, int sockets, State state, Pins pins) {
        if (rom.length == 0 || rom.length > CAPACITY || (rom.length & 1) != 0)
            throw new IllegalArgumentException("Invalid EEPROM image size");
        int pc = state.pc;
        for (int budget = 0; budget < 2048; budget++) {
            if (pc < 0 || pc + 1 >= rom.length) throw new IllegalArgumentException("EEPROM PC outside image");
            int opcode = rom[pc++], operand = rom[pc++];
            switch (opcode) {
                case CORES: state.value = sockets; break;
                case IF_DUAL: if (state.value >= 2) pc += 2 * operand; break;
                case WAIT: state.pc = pc; return YIELD;
                case JUMP: pc += 2 * operand; break;
                case READ: case WRITE:
                    if (operand < 0 || operand >= 6 || pins == null) throw new IllegalArgumentException("Invalid redstone port");
                    if (opcode == READ) state.value = pins.read(operand);
                    else pins.write(operand, Math.max(0, Math.min(15, state.value)));
                    break;
                case BOOT:
                    if (operand == 1 || operand == 2 || operand == DISK) return operand;
                    throw new IllegalArgumentException("Invalid firmware target");
                case HALT: throw new IllegalArgumentException("EEPROM halted");
                default: throw new IllegalArgumentException("Unknown EEPROM opcode");
            }
        }
        throw new IllegalArgumentException("EEPROM boot budget exceeded");
    }
}
