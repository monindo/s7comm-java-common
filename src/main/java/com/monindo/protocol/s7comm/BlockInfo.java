package com.monindo.protocol.s7comm;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * What a CPU tells about one block. The texts come from the device: escape them before you put them in a log.
 *
 * @param block           the type, the number, the flags and the language
 * @param loadMemory      the size in the load memory, in octets
 * @param workMemory      the size of the code or of the data (MC7), in octets
 * @param localData       the size of the local data, in octets
 * @param knowHow         {@code true} if the block has the know-how protection
 * @param codeChanged     when the code changed last
 * @param interfaceChanged when the interface changed last
 * @param author          the author
 * @param family          the family
 * @param name            the name in the header of the block
 * @param version         the version, for example {@code 1.0}
 * @param checksum        the checksum
 */
public record BlockInfo(BlockEntry block, long loadMemory, int workMemory, int localData, boolean knowHow,
        LocalDateTime codeChanged, LocalDateTime interfaceChanged, String author, String family, String name,
        String version, int checksum) {

    /**
     * Checks the fields.
     *
     * @throws NullPointerException if a field is {@code null}
     */
    public BlockInfo {
        Objects.requireNonNull(block, "block");
        Objects.requireNonNull(codeChanged, "codeChanged");
        Objects.requireNonNull(interfaceChanged, "interfaceChanged");
        Objects.requireNonNull(author, "author");
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(version, "version");
    }
}
