package com.monindo.protocol.s7comm.plus;

import java.math.BigInteger;

/** The block cipher PRESENT-80 (Bogdanov et al., 2007) with the key schedule of the CPUs. */
final class Present {

    private static final BigInteger KEY_OFFSET = new BigInteger("87ca995217ba31853dce", 16);
    private static final long FIRST_KEY_OFFSET = 0x0000081000000000L;
    private static final int[] S_BOX = {0xC, 5, 6, 0xB, 9, 0, 0xA, 0xD, 3, 0xE, 0xF, 8, 4, 7, 1, 2};
    private static final int ROUNDS = 31;
    private static final int KEY_BITS = 80;
    private static final BigInteger KEY_MASK = BigInteger.ONE.shiftLeft(KEY_BITS).subtract(BigInteger.ONE);
    private static final BigInteger TOP_MASK = BigInteger.ONE.shiftLeft(KEY_BITS - 4).subtract(BigInteger.ONE);

    private Present() {
    }

    private static BigInteger update(BigInteger register, int counter) {
        BigInteger r = register.shiftLeft(61).or(register.shiftRight(19)).and(KEY_MASK);
        long top = S_BOX[r.shiftRight(KEY_BITS - 4).intValue()];
        return r.and(TOP_MASK).or(BigInteger.valueOf(top).shiftLeft(KEY_BITS - 4))
                .xor(BigInteger.valueOf((long) counter << 15));
    }

    private static long[] schedule(BigInteger key) {
        long[] keys = new long[ROUNDS + 1];
        keys[0] = key.shiftRight(16).longValue() ^ FIRST_KEY_OFFSET;
        BigInteger r = update(key.xor(KEY_OFFSET), 1);
        for (int i = 1; i <= ROUNDS; i++) {
            keys[i] = r.shiftRight(16).longValue();
            r = update(r, i + 1);
            if (i == 1) {
                r = r.flipBit(6);
            }
        }
        return keys;
    }

    private static long layers(long state) {
        long out = 0;
        for (int i = 0; i < 16; i++) {
            long half = S_BOX[(int) (state >>> 4 * i) & 0xF];
            for (int b = 0; b < 4; b++) {
                int from = 4 * i + b;
                out |= (half >>> b & 1) << (from == 63 ? 63 : 16 * from % 63);
            }
        }
        return out;
    }

    /**
     * Encrypts a block.
     *
     * @param block the block, a little-endian number
     * @param key   the key, 80 bits
     * @return the result, a little-endian number
     */
    static long encrypt(long block, BigInteger key) {
        long[] keys = schedule(key);
        long state = Long.reverseBytes(block);
        for (int i = 0; i < ROUNDS; i++) {
            state = layers(state ^ keys[i]);
        }
        return Long.reverseBytes(state ^ keys[ROUNDS]);
    }
}
