package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7Data;

/** The code of a challenge, which goes into the session key. */
final class ChallengeCode {

    /** The octets of a code. */
    static final int LENGTH = 8;
    /** The octets of a challenge that nobody uses, before those that count. */
    private static final int SKIPPED = 2;
    /** The inverse S-box of AES (FIPS 197). */
    private static final byte[] S = S7Data.ofHex("52096ad53036a538bf40a39e81f3d7fb7ce339829b2fff87348e4344c4dee9cb547b9432a6c2233dee4c950b"
            + "42fac34e082ea16628d924b2765ba2496d8bd12572f8f66486689816d4a45ccc5d65b6926c704850fdedb9da"
            + "5e154657a78d9d8490d8ab008cbcd30af7e45805b8b34506d02c1e8fca3f0f02c1afbd0301138a6b3a911141"
            + "4f67dcea97f2cfcef0b4e67396ac7422e7ad3585e2f937e81c75df6e47f11a711d29c5896fb7620eaa18be1b"
            + "fc563e4bc6d279209adbc0fe78cd5af41fdda8338807c731b11210592780ec5f60517fa919b54a0d2de57a9f"
            + "93c99cefa0e03b4dae2af5b0c8ebbb3c83539961172b047eba77d626e169146355210c7d").bytes();
    private static final byte[] INPUT_KEY = S7Data.ofHex("84bf37e056af421191579ebc641c9fb3").bytes();
    private static final byte[] ROUND_KEYS = S7Data.ofHex("3be4b25d87bcc3dbad4c460f7324d5cf643ee25f3892b80ed352fe09ba330dea2525c6a827cee55b71f7c262"
            + "b60c090054f7229eba99cbc640a2f2cad7bfe29dbda945cd3d9beef6d2a3717b0ee1b5a4daa465fa78e749e0"
            + "7600329783ca7cfefe5240529c64dfd6").bytes();
    /** For each round and octet: the pair of bits, and the four octets that give it. */
    private static final String[] WIRING = {
        "17654 03210 07654 13210 27654 23210 37654 33210",
        "22103 32103 12103 02103 24567 34567 14567 04567",
        "30415 20415 00415 10415 33726 23726 03726 13726",
        "25140 15140 05140 35140 26273 36273 16273 06273",
        "34053 24053 14053 04053 07261 17261 37261 27261",
        "14352 34352 04352 24352 27160 07160 17160 37160",
        "03417 22506 32506 23417 13417 33417 12506 02506",
        "31325 21325 01325 27064 11325 07064 17064 37064",
        "05264 13170 15264 33170 25264 23170 35264 03170",
        "20721 04563 30721 14563 34563 10721 24563 00721",
        "20624 30624 00624 37153 27153 17153 10624 07153",
        "34031 04031 24031 17256 27256 07256 37256 14031",
        "34260 14260 25137 24260 04260 15137 35137 05137"};
    /** For each half octet of the code: the pair of bits, and two octets. */
    private static final String OUTPUT = "306332315347206232215247106132115147006032015047";
    private static final String[] VALUES = {"39fc6a4710bed285", "d3e086192cb475fa", "4813eb0752dfa9c6", "8f5ac7219d406e3b",
        "16d9f3e4ab25c870", "687c139af052dbe4", "5cb2ad73680e49f1", "d9a42f187b65e03c",
        "1c3e92d587bfa406", "218bd470a3cfe659", "14af6dbe970c5832", "2085fde91ca376b4",
        "f2d5a8961be3c704", "814e0635d9cf7ab2", "3ec4715b2680fad9", "e87d946c2a5b03f1"};

    private ChallengeCode() {
    }

    private static int digit(String s, int at) {
        return Character.digit(s.charAt(at), 16);
    }

    private static int pair(byte value, int bit) {
        return value >> bit & 1 | (value >> bit + 4 & 1) << 1;
    }

    private static byte[] round(byte[] state, String wiring, int keys) {
        byte[] next = new byte[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            int in = 0;
            for (int k = 0; k < 4; k++) {
                in |= pair(state[digit(wiring, 6 * i + 1 + k)], digit(wiring, 6 * i)) << 2 * k;
            }
            next[i] = S[in ^ ROUND_KEYS[keys + i] & 0xFF];
        }
        return next;
    }

    /**
     * Computes the code.
     *
     * @param challenge the challenge, 18 octets or more
     * @return the code
     */
    static S7Data of(S7Data challenge) {
        byte[] c = challenge.bytes();
        byte[] state = new byte[LENGTH];
        for (int i = 0; i < INPUT_KEY.length; i++) {
            state[i % LENGTH] ^= S[(c[SKIPPED + i] ^ INPUT_KEY[i]) & 0xFF];
        }
        for (int r = 0; r < WIRING.length; r++) {
            state = round(state, WIRING[r], LENGTH * r);
        }
        byte[] out = new byte[LENGTH];
        for (int i = 0; i < 2 * LENGTH; i++) {
            int bit = digit(OUTPUT, 3 * i);
            int value = digit(VALUES[i], pair(state[digit(OUTPUT, 3 * i + 1)], bit) | pair(state[digit(OUTPUT, 3 * i + 2)], bit) << 2);
            out[i / 2] = (byte) (out[i / 2] << 4 | value);
        }
        return S7Data.of(out);
    }
}
