package com.monindo.protocol.s7comm;

import java.util.List;

/**
 * A system status list of a CPU (SSL, in German SZL): records of one length. The manual of the CPU family describes the
 * lists.
 *
 * @param id      the identifier of the list
 * @param index   the index in the list
 * @param records the records, copied
 */
public record SystemStatusList(int id, int index, List<S7Data> records) {

    /**
     * Copies the records.
     *
     * @throws IllegalArgumentException if the identifier or the index is not 0 to 0xFFFF
     */
    public SystemStatusList {
        if (id < 0 || id > 0xFFFF || index < 0 || index > 0xFFFF) {
            throw new IllegalArgumentException("the identifier and the index must be 0 to 0xFFFF");
        }
        records = List.copyOf(records);
    }
}
