package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.S7Address;
import com.monindo.protocol.s7comm.S7Area;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7Type;
import java.util.ArrayList;
import java.util.List;

/**
 * An address item of a read or of a write.
 *
 * @param size    the code of the element size; 0 when the syntax of the item is not known
 * @param count   the number of elements
 * @param db      the data block, or 0
 * @param area    the code of the area
 * @param address the octet address times 8 plus the bit, or the number of a timer or counter
 * @param ranges  the ranges of the short form; empty in the usual form, and then the other numbers count
 */
public record Item(int size, int count, int db, int area, int address, List<Range> ranges) {

    /** Octets of an encoded item. */
    public static final int OCTETS = 12;
    /** The element size of a bit. */
    public static final int BIT = 1;
    /** The element size of an octet. */
    public static final int BYTE = 2;

    private static final int SHORT_FORM = 0xB0;

    /** Copies the ranges. */
    public Item {
        ranges = List.copyOf(ranges);
    }

    /**
     * An item of the usual form.
     *
     * @param size    the code of the element size
     * @param count   the number of elements
     * @param db      the data block, or 0
     * @param area    the code of the area
     * @param address the octet address times 8 plus the bit, or the number of a timer or counter
     */
    public Item(int size, int count, int db, int area, int address) {
        this(size, count, db, area, address, List.of());
    }

    /**
     * An item of the short form: ranges of data blocks, only to read.
     *
     * @param ranges 1 to 50 ranges
     * @return the item
     */
    public static Item ranges(List<Range> ranges) {
        return new Item(BYTE, 0, 0, S7Area.DATA_BLOCK.code(), 0, ranges);
    }

    /** {@return the number of octets of the encoded item} */
    public int octets() {
        return ranges.isEmpty() ? OCTETS : 4 + Range.LENGTH * ranges.size();
    }

    /**
     * The item of a variable. Octets carry every type, except a single bit, a timer and a counter.
     *
     * @param a the address
     * @return the item
     */
    public static Item of(S7Address a) {
        if (a.area().numbered()) {
            return new Item(a.area().code(), a.count(), 0, a.area().code(), a.start());
        }
        if (a.type() == S7Type.BOOL && a.count() == 1) {
            return new Item(BIT, 1, a.dataBlock(), a.area().code(), a.start() * 8 + a.bit());
        }
        return octets(a.area(), a.dataBlock(), a.start(), a.octets());
    }

    /**
     * The item of a run of octets.
     *
     * @param area  the area; not the timers nor the counters
     * @param db    the data block, or 0
     * @param start the first octet
     * @param count the number of octets
     * @return the item
     */
    public static Item octets(S7Area area, int db, int start, int count) {
        return new Item(BYTE, count, db, area.code(), start * 8);
    }

    /**
     * {@return the number of octets of the values, or -1 when the element size is not known; in the short form, with the
     * return codes, when every range succeeds}
     */
    public int valueOctets() {
        if (!ranges.isEmpty()) {
            return ranges.stream().mapToInt(r -> 1 + r.octets()).sum();
        }
        int one = switch (size) {
            case BIT, BYTE, 3 -> 1;
            case 4, 5, 12, 0x1C, 0x1D -> 2;
            case 6, 7, 8, 10, 11 -> 4;
            case 15 -> 8;
            default -> -1;
        };
        return one < 0 ? -1 : one * count;
    }

    /**
     * Writes the item.
     *
     * @param w the target
     */
    public void encode(Writer w) {
        if (!ranges.isEmpty()) {
            w.u8(0x12).u8(2 + Range.LENGTH * ranges.size()).u8(SHORT_FORM).u8(ranges.size());
            ranges.forEach(r -> w.u8(r.octets()).u16(r.db()).u16(r.start()));
            return;
        }
        w.u8(0x12).u8(10).u8(0x10).u8(size).u16(count).u16(db).u8(area).u8(address >> 16).u16(address);
    }

    /**
     * Reads one item. An item of another syntax has the size 0, so that a server can refuse only this item.
     *
     * @param r the source
     * @return the item
     */
    static Item decode(Reader r) {
        int spec = r.u8();
        S7Data body = r.octets(r.u8());
        if (spec == 0x12 && body.length() > 2 && body.unsigned(0, 1) == SHORT_FORM) {
            return shortForm(body);
        }
        if (spec != 0x12 || body.length() != 10 || body.unsigned(0, 1) != 0x10) {
            return new Item(0, 0, 0, 0, 0);
        }
        return new Item((int) body.unsigned(1, 1), (int) body.unsigned(2, 2), (int) body.unsigned(4, 2),
                (int) body.unsigned(6, 1), (int) body.unsigned(7, 3));
    }

    private static Item shortForm(S7Data body) {
        Reader r = new Reader(body);
        r.skip(1);
        int count = r.u8();
        if (count == 0 || r.remaining() != count * Range.LENGTH) {
            return new Item(0, 0, 0, 0, 0);
        }
        List<Range> ranges = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ranges.add(new Range(r.u8(), r.u16(), r.u16()));
        }
        return ranges(ranges);
    }
}
