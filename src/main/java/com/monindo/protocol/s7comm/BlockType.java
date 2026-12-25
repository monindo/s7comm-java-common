package com.monindo.protocol.s7comm;

/** A kind of block of a CPU. */
public enum BlockType {
    /** Organization block. */
    OB('8'),
    /** Data block. */
    DB('A'),
    /** System data block. */
    SDB('B'),
    /** Function. */
    FC('C'),
    /** System function. */
    SFC('D'),
    /** Function block. */
    FB('E'),
    /** System function block. */
    SFB('F');

    private final char code;

    BlockType(char code) {
        this.code = code;
    }

    /**
     * Returns the character of the type in a message.
     *
     * @return the character
     */
    public char code() {
        return code;
    }

    /**
     * Returns the type of a character.
     *
     * @param code the character
     * @return the type
     * @throws MalformedMessageException if no type has this character
     */
    public static BlockType ofCode(int code) {
        for (BlockType t : values()) {
            if (t.code == code) {
                return t;
            }
        }
        throw new MalformedMessageException("unknown block type");
    }
}
