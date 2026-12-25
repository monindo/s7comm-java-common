package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.CpuIdentity;
import com.monindo.protocol.s7comm.CpuState;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.Protection;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.SystemStatusList;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The system status lists: their transfer, and the records that the libraries read or give. */
public final class StatusLists {

    /** Module identification. */
    public static final int MODULE = 0x0011;
    /** Component identification. */
    public static final int COMPONENT = 0x001C;
    /** Communication limits. */
    public static final int COMMUNICATION = 0x0131;
    /** Protection, index 4. */
    public static final int PROTECTION = 0x0232;
    /** Protection on CPUs without {@link #PROTECTION}, index 4. */
    public static final int PROTECTION_OLD = 0x0132;
    /** Operating state. */
    public static final int STATE = 0x0424;

    private static final int ORDER_NUMBER = 20;
    private static final int NAME = 32;

    private StatusLists() {
    }

    /**
     * The data of a request.
     *
     * @param id    the list
     * @param index the index
     * @return the data
     */
    public static S7Data request(int id, int index) {
        return new Writer().u16(id).u16(index).data();
    }

    /**
     * Decodes a list from its joined parts.
     *
     * @param data the data
     * @return the list
     * @throws MalformedMessageException if the records do not fit
     */
    public static SystemStatusList decode(S7Data data) {
        Reader r = new Reader(data);
        int id = r.u16();
        int index = r.u16();
        int length = r.u16();
        int count = r.u16();
        if (count > 0 && length == 0) {
            throw new MalformedMessageException("status list with empty records");
        }
        List<S7Data> records = new ArrayList<>();
        // Octets after the last record are not part of the list.
        for (int i = 0; i < count; i++) {
            records.add(r.octets(length));
        }
        return new SystemStatusList(id, index, records);
    }

    /**
     * Encodes a list. All records have the length of the first one.
     *
     * @param list the list
     * @return the data
     */
    public static S7Data encode(SystemStatusList list) {
        int length = list.records().isEmpty() ? 0 : list.records().get(0).length();
        Writer w = new Writer().u16(list.id()).u16(list.index()).u16(length).u16(list.records().size());
        list.records().forEach(w::octets);
        return w.data();
    }

    private static String text(S7Data record, int offset, int length) {
        String s = new String(record.slice(offset, length).bytes(), StandardCharsets.ISO_8859_1);
        int end = s.indexOf('\0');
        return (end < 0 ? s : s.substring(0, end)).strip();
    }

    /**
     * The identity that the two identification lists give.
     *
     * @param module    the list {@link #MODULE}
     * @param component the list {@link #COMPONENT}, or a list without records
     * @return the identity
     * @throws MalformedMessageException if a record is too short
     */
    public static CpuIdentity identity(SystemStatusList module, SystemStatusList component) {
        String order = "";
        String firmware = "";
        for (S7Data record : module.records()) {
            int index = (int) record.unsigned(0, 2);
            if (index == 1) {
                order = text(record, 2, ORDER_NUMBER);
            } else if (index == 7 && record.unsigned(24, 1) == 'V') {
                firmware = record.unsigned(25, 1) + "." + record.unsigned(26, 1) + "." + record.unsigned(27, 1);
            }
        }
        String[] names = new String[9];
        java.util.Arrays.fill(names, "");
        for (S7Data record : component.records()) {
            int index = (int) record.unsigned(0, 2);
            if (index < names.length) {
                names[index] = text(record, 2, Math.min(NAME, record.length() - 2));
            }
        }
        return new CpuIdentity(order, firmware, names[1], names[2], names[7], names[5], names[4]);
    }

    /**
     * The list {@link #MODULE} of an identity.
     *
     * @param identity the identity; its firmware is three numbers of 0 to 255 with points
     * @return the list
     */
    public static SystemStatusList module(CpuIdentity identity) {
        S7Data order = new Writer().text(identity.orderNumber(), ORDER_NUMBER, ' ').u16(0xC0).u16(1).u16(1).data();
        Writer firmware = new Writer().u16(7).text("", ORDER_NUMBER, ' ').u16(0xC0).u8('V');
        String[] numbers = identity.firmware().split("\\.");
        for (int i = 0; i < 3; i++) {
            firmware.u8(i < numbers.length && numbers[i].matches("[0-9]{1,3}") ? Integer.parseInt(numbers[i]) : 0);
        }
        return new SystemStatusList(MODULE, 0, List.of(new Writer().u16(1).octets(order).data(),
                new Writer().u16(6).octets(order).data(), firmware.data()));
    }

    /**
     * The list {@link #COMPONENT} of an identity.
     *
     * @param identity the identity
     * @return the list
     */
    public static SystemStatusList component(CpuIdentity identity) {
        List<S7Data> records = new ArrayList<>();
        // Record 3, the plant name, stays empty: common clients find the next texts by their position.
        for (var e : List.of(Map.entry(1, identity.stationName()), Map.entry(2, identity.moduleName()), Map.entry(3, ""),
                Map.entry(4, identity.copyright()), Map.entry(5, identity.serialNumber()),
                Map.entry(7, identity.moduleType()))) {
            records.add(new Writer().u16(e.getKey()).text(e.getValue(), NAME, 0).data());
        }
        return new SystemStatusList(COMPONENT, 0, records);
    }

    /**
     * The operating state that a list gives.
     *
     * @param list the list {@link #STATE}
     * @return the state
     * @throws MalformedMessageException if the list has no record
     */
    public static CpuState state(SystemStatusList list) {
        return CpuState.ofCode((int) first(list).unsigned(3, 1) & 0xF);
    }

    /**
     * The list {@link #STATE} of an operating state.
     *
     * @param state the state
     * @return the list
     */
    public static SystemStatusList state(CpuState state) {
        int code = switch (state) {
            case RUN -> 8;
            case STARTUP -> 5;
            case HOLD -> 0xA;
            case DEFECTIVE -> 0xD;
            case STOP, UNKNOWN -> 4;
        };
        return new SystemStatusList(STATE, 0, List.of(new Writer().u16(0x5144).u8(0xFF).u8(code).zeros(16).data()));
    }

    /**
     * The protection that a list gives.
     *
     * @param list the list {@link #PROTECTION} or {@link #PROTECTION_OLD}, index 4
     * @return the protection
     * @throws MalformedMessageException if the list has no record, or the record is too short
     */
    public static Protection protection(SystemStatusList list) {
        S7Data r = first(list);
        return new Protection((int) r.unsigned(2, 2), (int) r.unsigned(4, 2), (int) r.unsigned(6, 2),
                (int) r.unsigned(8, 2), (int) r.unsigned(10, 2));
    }

    private static S7Data first(SystemStatusList list) {
        if (list.records().isEmpty()) {
            throw new MalformedMessageException("status list without a record");
        }
        return list.records().get(0);
    }
}
