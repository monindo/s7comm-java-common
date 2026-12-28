package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.BlockEntry;
import com.monindo.protocol.s7comm.BlockInfo;
import com.monindo.protocol.s7comm.BlockType;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The lists of blocks, the information on a block, and the upload. */
public final class Blocks {

    /** Subfunction: count the blocks. */
    public static final int COUNT = 1;
    /** Subfunction: list the blocks of a type. */
    public static final int LIST = 2;
    /** Subfunction: information on a block. */
    public static final int INFO = 3;
    /** Error: the block does not exist. */
    public static final int NOT_FOUND = 0xD209;

    private static final LocalDate EPOCH = LocalDate.of(1984, 1, 1);
    private static final long DAY_MILLIS = 86_400_000;

    private Blocks() {
    }

    private static void name(Writer w, BlockType type, int number) {
        w.u8('0').u8(type.code()).text(String.format("%05d", number)).u8('A');
    }

    /**
     * Decodes the counts.
     *
     * @param d the data
     * @return the number of blocks of each type that the CPU lists; a type without a {@link BlockType} is left out
     * @throws MalformedMessageException if the data does not fit
     */
    public static Map<BlockType, Integer> counts(S7Data d) {
        Map<BlockType, Integer> m = new EnumMap<>(BlockType.class);
        Reader r = new Reader(d);
        while (r.remaining() > 0) {
            r.skip(1);
            int code = r.u8();
            int count = r.u16();
            for (BlockType t : BlockType.values()) {
                if (t.code() == code) {
                    m.put(t, count);
                }
            }
        }
        return m;
    }

    /**
     * Encodes the counts.
     *
     * @param counts the number of blocks of each type
     * @return the data
     */
    public static S7Data counts(Map<BlockType, Integer> counts) {
        Writer w = new Writer();
        for (BlockType t : BlockType.values()) {
            w.u8('0').u8(t.code()).u16(counts.getOrDefault(t, 0));
        }
        return w.data();
    }

    /**
     * The data of a list request.
     *
     * @param type the type
     * @return the data
     */
    public static S7Data listRequest(BlockType type) {
        return new Writer().u8('0').u8(type.code()).data();
    }

    /**
     * The type that a list request asks for.
     *
     * @param d the data
     * @return the type
     * @throws MalformedMessageException if the data does not fit
     */
    public static BlockType listRequest(S7Data d) {
        if (d.length() != 2) {
            throw new MalformedMessageException("block list request of a wrong length");
        }
        return BlockType.ofCode((int) d.unsigned(1, 1));
    }

    /**
     * Decodes a list.
     *
     * @param type the type that was asked for
     * @param d    the joined data
     * @return the blocks
     * @throws MalformedMessageException if the data does not fit
     */
    public static List<BlockEntry> list(BlockType type, S7Data d) {
        List<BlockEntry> l = new ArrayList<>(d.length() / 4);
        Reader r = new Reader(d);
        while (r.remaining() > 0) {
            l.add(new BlockEntry(type, r.u16(), r.u8(), r.u8()));
        }
        return l;
    }

    /**
     * Encodes a list.
     *
     * @param entries the blocks
     * @return the data
     */
    public static S7Data list(List<BlockEntry> entries) {
        Writer w = new Writer();
        entries.forEach(e -> w.u16(e.number()).u8(e.flags()).u8(e.language()));
        return w.data();
    }

    /**
     * The data of an information request.
     *
     * @param type   the type
     * @param number the number
     * @return the data
     */
    public static S7Data infoRequest(BlockType type, int number) {
        Writer w = new Writer();
        name(w, type, number);
        return w.data();
    }

    /**
     * The block that an information request names.
     *
     * @param d the data
     * @return the type and the number; the flags and the language are 0
     * @throws MalformedMessageException if the data does not fit
     */
    public static BlockEntry infoRequest(S7Data d) {
        if (d.length() != 8) {
            throw new MalformedMessageException("block name of a wrong length");
        }
        return new BlockEntry(BlockType.ofCode((int) d.unsigned(1, 1)), digits(d.slice(2, 5)), 0, 0);
    }

    private static int digits(S7Data d) {
        String s = new String(d.bytes(), StandardCharsets.ISO_8859_1);
        if (!s.matches("[0-9]{1,9}")) {
            throw new MalformedMessageException("wrong decimal number");
        }
        int v = Integer.parseInt(s);
        if (d.length() == 5 && v > 0xFFFF) {
            throw new MalformedMessageException("wrong block number");
        }
        return v;
    }

    private static LocalDateTime time(Reader r) {
        long millis = r.u32();
        int days = r.u16();
        if (millis >= DAY_MILLIS) {
            throw new MalformedMessageException("wrong block time");
        }
        return EPOCH.plusDays(days).atStartOfDay().plusNanos(millis * 1_000_000);
    }

    private static void time(Writer w, LocalDateTime t) {
        w.u32(t.toLocalTime().toNanoOfDay() / 1_000_000)
                .u16((int) (t.toLocalDate().toEpochDay() - EPOCH.toEpochDay()));
    }

    private static String text(Reader r) {
        String s = new String(r.octets(8).bytes(), StandardCharsets.ISO_8859_1);
        int end = s.indexOf('\0');
        return (end < 0 ? s : s.substring(0, end)).strip();
    }

    /**
     * Decodes the information on a block.
     *
     * @param type the type that was asked for
     * @param d    the data
     * @return the information
     * @throws MalformedMessageException if the data does not fit
     */
    public static BlockInfo info(BlockType type, S7Data d) {
        Reader r = new Reader(d);
        r.skip(9);
        int flags = r.u8();
        int language = r.u8();
        r.skip(1);
        int number = r.u16();
        long loadMemory = r.u32();
        boolean knowHow = r.u32() != 0;
        LocalDateTime code = time(r);
        LocalDateTime iface = time(r);
        r.skip(4);
        int localData = r.u16();
        int workMemory = r.u16();
        String author = text(r);
        String family = text(r);
        String name = text(r);
        int version = r.u8();
        r.skip(1);
        int checksum = r.u16();
        return new BlockInfo(new BlockEntry(type, number, flags, language), loadMemory, workMemory, localData, knowHow,
                code, iface, author, family, name, (version >> 4) + "." + (version & 0xF), checksum);
    }

    /**
     * Encodes the information on a block.
     *
     * @param i the information; its version is two numbers of 0 to 15 with a point
     * @return the data
     */
    public static S7Data info(BlockInfo i) {
        String[] version = i.version().split("\\.");
        Writer w = new Writer().u8(1).u8(i.block().type().code()).u16(74).u16(0x2200).text("pp").u8(1)
                .u8(i.block().flags()).u8(i.block().language()).u8(subType(i.block().type())).u16(i.block().number())
                .u32(i.loadMemory()).u32(i.knowHow() ? 3 : 0);
        time(w, i.codeChanged());
        time(w, i.interfaceChanged());
        return w.u16(0).u16(0).u16(i.localData()).u16(i.workMemory()).text(i.author(), 8, 0).text(i.family(), 8, 0)
                .text(i.name(), 8, 0).u8(Integer.parseInt(version[0]) << 4 | Integer.parseInt(version[1])).u8(0)
                .u16(i.checksum()).zeros(8).data();
    }

    private static int subType(BlockType t) {
        return Character.digit(t.code(), 16);
    }

    /**
     * Starts an upload.
     *
     * @param type   the type
     * @param number the number
     * @return the job
     */
    public static Pdu startUpload(BlockType type, int number) {
        Writer w = new Writer().u8(Pdu.START_UPLOAD).zeros(7).u8(9).u8('_');
        name(w, type, number);
        return Pdu.job(w.data(), S7Data.empty());
    }

    /**
     * An upload that the CPU accepted.
     *
     * @param id     the identifier that the next jobs repeat
     * @param octets the size of the block that the CPU announces, or -1 if it announces none that can be read
     */
    public record Started(long id, int octets) {
    }

    /**
     * Decodes the answer to {@link #startUpload}.
     *
     * @param answer the answer
     * @return the identifier and the size
     * @throws MalformedMessageException if the answer does not fit
     */
    public static Started started(Pdu answer) {
        Reader r = new Reader(answer.parameters());
        r.skip(4);
        long id = r.u32();
        // The size is only informative: a server that writes it another way still gives its block.
        int length = r.remaining() > 0 ? r.u8() : 0;
        String size = length <= r.remaining() ? new String(r.octets(length).bytes(), StandardCharsets.ISO_8859_1) : "";
        return new Started(id, size.matches("[0-9]{1,9}") ? Integer.parseInt(size) : -1);
    }

    /**
     * A job on a running upload.
     *
     * @param function {@link Pdu#UPLOAD} or {@link Pdu#END_UPLOAD}
     * @param id       the identifier
     * @return the job
     */
    public static Pdu upload(int function, long id) {
        return Pdu.job(new Writer().u8(function).zeros(3).u32(id).data(), S7Data.empty());
    }

    /**
     * A part of a block.
     *
     * @param data the octets
     * @param more {@code true} if more parts follow
     */
    public record Part(S7Data data, boolean more) {
    }

    /**
     * Decodes the answer to an upload job.
     *
     * @param answer the answer
     * @return the part
     * @throws MalformedMessageException if the answer does not fit
     */
    public static Part part(Pdu answer) {
        Reader p = new Reader(answer.parameters());
        p.skip(1);
        boolean more = (p.u8() & 1) != 0;
        Reader d = new Reader(answer.data());
        int length = d.u16();
        d.skip(2);
        return new Part(d.octets(length), more);
    }
}
