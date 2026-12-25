package com.monindo.protocol.s7comm;

import com.monindo.protocol.s7comm.registry.CodeNames;
import java.util.Objects;

/**
 * One block in the list of the blocks of a CPU.
 *
 * @param type     the kind of block
 * @param number   the number, 0 to 65535
 * @param flags    the flags of the CPU, 0 to 255
 * @param language the code of the language, 0 to 255
 */
public record BlockEntry(BlockType type, int number, int flags, int language) {

    /**
     * Checks the fields.
     *
     * @throws IllegalArgumentException if a value is out of its range
     */
    public BlockEntry {
        Objects.requireNonNull(type, "type");
        if (number < 0 || number > 0xFFFF || flags < 0 || flags > 0xFF || language < 0 || language > 0xFF) {
            throw new IllegalArgumentException("a field of the block is out of its range");
        }
    }

    /**
     * Returns the name of the language.
     *
     * @return the name, for example {@code SCL}
     */
    public String languageName() {
        return CodeNames.language(language);
    }
}
