package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Writer;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** The tags on the frames of a session with a session key. */
public final class FrameTags {

    /** The octets that a tag adds to a frame. */
    public static final int LENGTH = 33;
    private static final int TAG = 32;
    private static final int BLOCK = 64;
    private static final byte INNER_PAD = 0x36;
    /** The constants of SHA-256 (FIPS 180-4). */
    private static final int[] K = {
        0x428A2F98, 0x71374491, 0xB5C0FBCF, 0xE9B5DBA5, 0x3956C25B, 0x59F111F1, 0x923F82A4, 0xAB1C5ED5,
        0xD807AA98, 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE, 0x9BDC06A7, 0xC19BF174,
        0xE49B69C1, 0xEFBE4786, 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA,
        0x983E5152, 0xA831C66D, 0xB00327C8, 0xBF597FC7, 0xC6E00BF3, 0xD5A79147, 0x06CA6351, 0x14292967,
        0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E, 0x92722C85,
        0xA2BFE8A1, 0xA81A664B, 0xC24B8B70, 0xC76C51A3, 0xD192E819, 0xD6990624, 0xF40E3585, 0x106AA070,
        0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3,
        0x748F82EE, 0x78A5636F, 0x84C87814, 0x8CC70208, 0x90BEFFFA, 0xA4506CEB, 0xBEF9A3F7, 0xC67178F2};

    /** How the tags of a message with more than one frame depend on each other. */
    enum Way {
        /** They do not. */
        INDEPENDENT,
        /** The hash functions go on after their final step. */
        RESUMED,
        /** Each tag covers the tag before it. */
        FORWARD
    }

    private FrameTags() {
    }

    static S7Data hmac(S7Data key, S7Data data) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key.bytes(), "HmacSHA256"));
            return S7Data.of(m.doFinal(data.bytes()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void compress(int[] state, ByteBuffer block) {
        int[] w = new int[BLOCK];
        for (int i = 0; i < 16; i++) {
            w[i] = block.getInt();
        }
        for (int i = 16; i < BLOCK; i++) {
            int a = w[i - 15];
            int b = w[i - 2];
            w[i] = w[i - 16] + (Integer.rotateRight(a, 7) ^ Integer.rotateRight(a, 18) ^ a >>> 3) + w[i - 7]
                    + (Integer.rotateRight(b, 17) ^ Integer.rotateRight(b, 19) ^ b >>> 10);
        }
        int[] s = state.clone();
        for (int i = 0; i < BLOCK; i++) {
            int e = s[4];
            int a = s[0];
            int t = s[7] + (Integer.rotateRight(e, 6) ^ Integer.rotateRight(e, 11) ^ Integer.rotateRight(e, 25))
                    + (e & s[5] ^ ~e & s[6]) + K[i] + w[i];
            int u = (Integer.rotateRight(a, 2) ^ Integer.rotateRight(a, 13) ^ Integer.rotateRight(a, 22))
                    + (a & s[1] ^ a & s[2] ^ s[1] & s[2]);
            System.arraycopy(s, 0, s, 1, 7);
            s[4] += t;
            s[0] = t + u;
        }
        for (int i = 0; i < state.length; i++) {
            state[i] += s[i];
        }
    }

    /** A hash function that goes on after its final step. */
    private static final class Resumed {
        private S7Data state;
        private long octets;

        Resumed(S7Data state, long octets) {
            this.state = state;
            this.octets = octets;
        }

        S7Data next(S7Data data) {
            octets += data.length();
            byte[] padded = new Writer().octets(data).u8(0x80).zeros(Math.floorMod(BLOCK - 9 - data.length(), BLOCK))
                    .u64(octets * Byte.SIZE).data().bytes();
            ByteBuffer in = ByteBuffer.wrap(padded);
            int[] s = new int[TAG / Integer.BYTES];
            ByteBuffer.wrap(state.bytes()).asIntBuffer().get(s);
            while (in.hasRemaining()) {
                compress(s, in);
            }
            ByteBuffer out = ByteBuffer.allocate(TAG);
            out.asIntBuffer().put(s);
            state = S7Data.of(out.array());
            return state;
        }
    }

    /** The tags of one message. */
    private static final class Chain {
        private final S7Data key;
        private final Resumed inner;
        private final Resumed outer;
        private S7Data last;

        /** Computes the tag of the first frame. */
        Chain(S7Data key, S7Data data) {
            this.key = key;
            byte[] pad = Arrays.copyOf(key.bytes(), BLOCK);
            for (int i = 0; i < BLOCK; i++) {
                pad[i] ^= INNER_PAD;
            }
            last = hmac(key, data);
            inner = new Resumed(Legitimation.next(new Writer().octets(S7Data.of(pad)).octets(data).data()),
                    (long) BLOCK + data.length());
            outer = new Resumed(last, BLOCK + TAG);
        }

        /** The tag of a later frame. */
        S7Data next(Way way, S7Data data) {
            return switch (way) {
                case INDEPENDENT -> hmac(key, data);
                case FORWARD -> hmac(key, new Writer().octets(last).octets(data).data());
                case RESUMED -> outer.next(inner.next(data));
            };
        }
    }

    /**
     * Writes a message as frames with tags. More than one frame has the tags of a real CPU.
     *
     * @param key  the session key
     * @param data the message
     * @param most the most octets of the message in one frame
     * @return the octets, with the last frame
     */
    public static S7Data encode(S7Data key, S7Data data, int most) {
        return encode(key, data, most, Way.RESUMED);
    }

    static S7Data encode(S7Data key, S7Data data, int most, Way way) {
        Chain chain = null;
        Writer w = new Writer();
        for (int from = 0; from < data.length(); from += most) {
            S7Data part = data.slice(from, Math.min(most, data.length() - from));
            if (chain == null) {
                chain = new Chain(key, part);
            } else {
                chain.last = chain.next(way, part);
            }
            S7Data tag = chain.last;
            w.u8(PlusFrames.PROTOCOL).u8(PlusFrames.V3).u16(LENGTH + part.length()).u8(TAG).octets(tag).octets(part);
        }
        return w.u8(PlusFrames.PROTOCOL).u8(PlusFrames.V3).u16(0).data();
    }

    /**
     * Checks the tags of a message and removes them.
     *
     * @param key    the session key
     * @param frames the data of its frames
     * @return the message
     * @throws MalformedMessageException if a tag is wrong
     */
    public static S7Data open(S7Data key, List<S7Data> frames) {
        Chain chain = null;
        List<Way> ways = List.of(Way.values());
        Writer w = new Writer();
        for (int i = 0; i < frames.size(); i++) {
            S7Data f = frames.get(i);
            if (f.length() < LENGTH || f.unsigned(0, 1) != TAG) {
                throw new MalformedMessageException("frame without a tag");
            }
            S7Data tag = f.slice(1, TAG);
            S7Data part = f.slice(LENGTH, f.length() - LENGTH);
            if (chain == null) {
                chain = new Chain(key, part);
                ways = Legitimation.same(tag, chain.last) ? ways : List.of();
            } else {
                List<Way> right = new ArrayList<>();
                for (Way way : ways) {
                    if (Legitimation.same(tag, chain.next(way, part))) {
                        right.add(way);
                    }
                }
                ways = right;
            }
            if (ways.isEmpty()) {
                throw new MalformedMessageException("the tag of a frame is wrong");
            }
            chain.last = tag;
            w.octets(part);
        }
        return w.data();
    }
}
