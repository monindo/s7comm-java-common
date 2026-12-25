package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.codec.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The checksums of variables. A CPU gives one for each member of a type, and checks another one in a request: so it can
 * refuse an address of an earlier program.
 */
public final class SymbolChecksum {

    private static final int POLYNOMIAL = 0xF4ACFB13;
    private static final int ARRAY = 0x10;

    private SymbolChecksum() {
    }

    /**
     * The checksum of octets.
     *
     * @param octets the octets
     * @return the 32 bits
     */
    static long of(byte[] octets) {
        int crc = 0;
        for (byte b : octets) {
            crc ^= b << 24;
            for (int i = 0; i < 8; i++) {
                crc = crc < 0 ? crc << 1 ^ POLYNOMIAL : crc << 1;
            }
        }
        return crc & 0xFFFF_FFFFL;
    }

    private static void little(Writer w, long value) {
        w.u32(Integer.reverseBytes((int) value) & 0xFFFF_FFFFL);
    }

    /**
     * The checksum of a member, as a CPU gives it in the list of the types.
     *
     * @param name       the name
     * @param dataType   the code of the data type
     * @param dimensions the dimensions of an array, the last index of the name first; empty for another member
     * @return the checksum
     */
    public static long member(String name, int dataType, List<TypeMember.Dimension> dimensions) {
        S7Type type = PlusTypes.of(dataType);
        Writer w = new Writer();
        for (byte b : name.getBytes(StandardCharsets.UTF_8)) {
            w.u8(b & 0xFF);
        }
        if (!dimensions.isEmpty()) {
            w.u8(ARRAY);
        }
        // A type of the system counts as the type that holds it.
        w.u8(type == null ? dataType : type == S7Type.BOOL ? PlusTypes.BOOL : PlusTypes.code(type));
        for (int i = 0; i < dimensions.size(); i++) {
            TypeMember.Dimension d = dimensions.get(i);
            little(w, d.lower());
            if (i < dimensions.size() - 1) {
                little(w, d.lower() + d.count() - 1);
            }
        }
        return of(w.data().bytes());
    }

    /**
     * The checksum of a direct member of a data block, as a request needs it. It is not the one of the list of the types.
     *
     * @param member the checksum in the list of the types, or 0 if there is none
     * @return the checksum, or 0 if the CPU cannot check the member
     */
    public static long item(long member) {
        if (member == 0) {
            return 0;
        }
        Writer w = new Writer();
        little(w, member);
        return of(w.data().bytes());
    }
}
