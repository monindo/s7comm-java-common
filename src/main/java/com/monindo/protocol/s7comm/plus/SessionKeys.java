package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Writer;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * The session key of a CPU without TLS. The client draws it and seals it with the public key of the CPU.
 *
 * <p>The protocol fixes every algorithm here. The private keys of the CPUs are no longer secret, so this protects against
 * errors and not against an attacker.
 */
public final class SessionKeys {

    /** The octets of a session key. */
    public static final int KEY = 24;
    /** The first octets of a challenge are not used. */
    private static final int SKIPPED = 2;
    private static final int BLOCK = 16;
    private static final int SEED = 60;
    private static final int HEADER = 48;
    private static final int BOX = 180;
    private static final int SIMULATOR_BOX = 216;
    private static final int PASSWORD_BOX = 248;
    private static final int PASSWORD_HEADER = 64;
    private static final int PART_HEADER = 12;
    /** The octets of a hash of a password and a challenge. */
    private static final int PROOF = 40;
    private static final int PROOF_FIRST = 32;
    private static final long BOX_MAGIC = 0xFEE1_DEADL;
    private static final long PART_MAGIC = 0xDEAD_BEEFL;
    private static final int IN_STRUCTURE = 0x1_0000;
    private static final BigInteger SEED_KEY = new BigInteger("a98de7c5164ad032538f", 16);
    private static final long[] KEY_BLOCKS = {0xEFFCB975BC8864FDL, 0x20B6407AF0433F14L, 0x610806EFE0358644L,
            0xFF78C6D5C660CEDCL, 0xC5E88FDB01AF4AE1L, 0x2AE2BA517C0D93F6L};
    private static final long[] MASK_BLOCKS = {0xF5EA1E69CBDF8EF1L, 0xF4C52FEBC1C01D1AL, 0xADF3602156A724DEL};
    private static final int HALF_BITS = 80;
    private static final BigInteger SEED_LIMIT = BigInteger.ONE.shiftLeft(2 * HALF_BITS);
    /** x^128 + x^32 + x^15 + x^2 + 1. */
    private static final BigInteger FIELD = BigInteger.ONE.shiftLeft(128).or(BigInteger.valueOf(0x1_0000_8005L));
    private static final BigInteger CARRY = BigInteger.valueOf(0xE1).shiftLeft(120);
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * A sealed session key.
     *
     * @param box the octets for the CPU
     * @param key the session key
     */
    public record Sealed(S7Data box, S7Data key) {
    }

    /**
     * The random numbers of a box.
     *
     * @param first    key 1
     * @param second   key 2
     * @param iv       the start of the counter
     * @param blinding octets that nobody reads
     * @param scalar   the ephemeral private key
     * @param point    the ephemeral key for a simulator
     */
    record Chance(S7Data first, S7Data second, S7Data iv, S7Data blinding, BigInteger scalar, SimulatorBox.Ephemeral point) {

        static Chance draw(int family) {
            boolean simulator = family == CpuKey.SIMULATOR;
            return new Chance(random(KEY), random(KEY), random(BLOCK), random(CpuKey.COORDINATE),
                    simulator ? BigInteger.ZERO : SessionKeys.scalar(RANDOM), simulator ? SimulatorBox.draw() : null);
        }
    }

    private SessionKeys() {
    }

    private static S7Data random(int octets) {
        byte[] b = new byte[octets];
        RANDOM.nextBytes(b);
        return S7Data.of(b);
    }

    static BigInteger scalar(SecureRandom random) {
        BigInteger d;
        do {
            d = new BigInteger(KeyCurve.ORDER.bitLength(), random);
        } while (d.signum() == 0 || d.compareTo(KeyCurve.ORDER) >= 0);
        return d;
    }

    static S7Data little(BigInteger value, int octets) {
        byte[] b = new byte[octets];
        for (int i = 0; i < octets; i++) {
            b[i] = value.shiftRight(8 * i).byteValue();
        }
        return S7Data.of(b);
    }

    static BigInteger number(S7Data little) {
        byte[] b = little.bytes();
        byte[] r = new byte[b.length];
        for (int i = 0; i < b.length; i++) {
            r[i] = b[b.length - 1 - i];
        }
        return new BigInteger(1, r);
    }

    private static Writer u32(Writer w, long v) {
        return w.octets(little(BigInteger.valueOf(v), Integer.BYTES));
    }

    // The seed and what comes from it.

    /** Encrypts each block under its key, and joins the results. */
    private static BigInteger joined(long[] blocks, BigInteger... keys) {
        ByteBuffer b = ByteBuffer.allocate(Long.BYTES * blocks.length).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < blocks.length; i++) {
            b.putLong(Present.encrypt(blocks[i], keys[i]));
        }
        return number(S7Data.of(b.array()));
    }

    /** A half of a number of 160 bits, as a key. */
    private static BigInteger half(BigInteger value, boolean high) {
        return new BigInteger(1, little(high ? value.shiftRight(HALF_BITS) : value, HALF_BITS / Byte.SIZE).bytes());
    }

    static BigInteger seed(S7Data key) {
        long[] words = new long[KEY / Long.BYTES];
        ByteBuffer.wrap(key.bytes()).order(ByteOrder.LITTLE_ENDIAN).asLongBuffer().get(words);
        return joined(words, SEED_KEY, SEED_KEY, SEED_KEY).mod(SEED_LIMIT);
    }

    static BigInteger mask(BigInteger shared) {
        BigInteger low = half(shared, false);
        return joined(MASK_BLOCKS, low, low, half(shared, true)).mod(SEED_LIMIT);
    }

    /** The key of the cipher, the key of the tag and the factor of the tag. */
    static S7Data boxKeys(BigInteger seed) {
        BigInteger low = half(seed, false);
        BigInteger high = half(seed, true);
        return little(joined(KEY_BLOCKS, low, low, low, high, high, high), 3 * BLOCK);
    }

    private static S7Data sealedSeed(CpuKey key, BigInteger seed, Chance chance) {
        BigInteger shared = KeyCurve.multiply(chance.scalar, number(key.octets().slice(0, CpuKey.COORDINATE)));
        return new Writer().octets(little(seed.xor(mask(shared)), CpuKey.COORDINATE))
                .octets(little(KeyCurve.multiply(chance.scalar, KeyCurve.GENERATOR), CpuKey.COORDINATE))
                .octets(chance.blinding).data();
    }

    private static BigInteger openedSeed(CpuKeyPair pair, S7Data sealed) {
        BigInteger ephemeral = number(sealed.slice(CpuKey.COORDINATE, CpuKey.COORDINATE));
        return number(sealed.slice(0, CpuKey.COORDINATE)).xor(mask(pair.shared(ephemeral)));
    }

    // The cipher of the boxes for real CPUs.

    private static byte[] block(S7Data key, S7Data block) {
        try {
            Cipher c = Cipher.getInstance("AES/ECB/NoPadding"); // One block: the protocol has a mode of its own.
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key.bytes(), "AES"));
            return c.doFinal(block.bytes());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BigInteger product(BigInteger a, BigInteger b) {
        BigInteger sum = BigInteger.ZERO;
        BigInteger x = a;
        for (int i = 0; i < b.bitLength(); i++) {
            sum = b.testBit(i) ? sum.xor(x) : sum;
            x = x.shiftLeft(1);
            x = x.testBit(Byte.SIZE * BLOCK) ? x.xor(FIELD) : x;
        }
        return sum;
    }

    /** Encrypts or decrypts: both are the same. */
    private static S7Data crypt(S7Data keys, S7Data iv, S7Data text) {
        byte[] out = text.bytes();
        BigInteger counter = number(iv);
        for (int at = 0; at < out.length; at += BLOCK) {
            byte[] stream = block(keys.slice(0, BLOCK), little(counter, BLOCK));
            for (int i = at; i < Math.min(at + BLOCK, out.length); i++) {
                out[i] ^= stream[i - at];
            }
            counter = counter.testBit(0) ? counter.shiftRight(1).xor(CARRY) : counter.shiftRight(1);
        }
        return S7Data.of(out);
    }

    private static S7Data tag(S7Data keys, S7Data iv, S7Data encrypted) {
        BigInteger factor = number(keys.slice(2 * BLOCK, BLOCK));
        BigInteger sum = product(number(iv), factor);
        for (int at = 0; at < encrypted.length(); at += BLOCK) {
            BigInteger next = number(encrypted.slice(at, Math.min(BLOCK, encrypted.length() - at)));
            sum = product(sum.xor(next), factor);
        }
        sum = product(sum.xor(BigInteger.valueOf(encrypted.length()).shiftLeft(96)), factor);
        return S7Data.of(block(keys.slice(BLOCK, BLOCK), little(sum, BLOCK)));
    }

    // The session key.

    private static int publicFlags(int family) {
        return family << Byte.SIZE | 0x10;
    }

    private static int keyFlags(int family) {
        return family << Byte.SIZE | 1;
    }

    private static S7Data used(S7Data challenge) {
        return challenge.slice(SKIPPED, BLOCK);
    }

    private static S7Data sessionKey(S7Data drawn, S7Data challenge) {
        return FrameTags.hmac(drawn, new Writer().octets(ChallengeCode.of(challenge)).octets(used(challenge)).data())
                .slice(0, KEY);
    }

    /**
     * Draws a session key and seals it.
     *
     * @param cpu       the public key of the CPU
     * @param challenge the challenge of the CPU, of {@link Legitimation#CHALLENGE} octets
     * @param direct    {@code true} if the CPU takes the key in the box as the session key
     * @return the sealed key
     */
    public static Sealed seal(CpuKey cpu, S7Data challenge, boolean direct) {
        return seal(cpu, challenge, direct, Chance.draw(cpu.family()));
    }

    static Sealed seal(CpuKey cpu, S7Data challenge, boolean direct, Chance chance) {
        boolean simulator = cpu.family() == CpuKey.SIMULATOR;
        S7Data drawn = simulator ? chance.first : chance.second;
        Writer w = new Writer();
        u32(u32(u32(u32(w, BOX_MAGIC), simulator ? SIMULATOR_BOX : BOX), 1), 1);
        u32(u32(w.octets(CpuKey.id(drawn)), keyFlags(cpu.family())), 0);
        u32(u32(w.octets(CpuKey.id(cpu.octets())), publicFlags(cpu.family())), 0);
        S7Data text = new Writer().octets(used(challenge)).octets(drawn).data();
        if (simulator) {
            S7Data key = SimulatorBox.key(chance.second);
            w.octets(SimulatorBox.seed(cpu, key, chance.point)).octets(chance.iv)
                    .octets(SimulatorBox.encrypted(key, chance.iv, text));
        } else {
            BigInteger seed = seed(chance.first);
            S7Data keys = boxKeys(seed);
            S7Data encrypted = crypt(keys, chance.iv, text);
            w.octets(sealedSeed(cpu, seed, chance)).octets(chance.iv).octets(encrypted).octets(tag(keys, chance.iv, encrypted));
        }
        return new Sealed(w.data(), direct ? drawn : sessionKey(drawn, challenge));
    }

    /**
     * Opens a box, for a server.
     *
     * @param pair      the key pair of the server
     * @param challenge the challenge that the server sent
     * @param box       the box
     * @return the session key, or {@code null} if the box is wrong
     */
    public static S7Data open(CpuKeyPair pair, S7Data challenge, S7Data box) {
        if (box.length() != BOX || !box.slice(HEADER - BLOCK, Long.BYTES).equals(CpuKey.id(pair.key().octets()))) {
            return null;
        }
        S7Data keys = boxKeys(openedSeed(pair, box.slice(HEADER, SEED)));
        S7Data iv = box.slice(HEADER + SEED, BLOCK);
        S7Data encrypted = box.slice(HEADER + SEED + BLOCK, BLOCK + KEY);
        S7Data clear = crypt(keys, iv, encrypted);
        if (!Legitimation.same(tag(keys, iv, encrypted), box.slice(BOX - BLOCK, BLOCK))
                || !Legitimation.same(clear.slice(0, BLOCK), used(challenge))) {
            return null;
        }
        return sessionKey(clear.slice(BLOCK, KEY), challenge);
    }

    private static PlusValue descriptor(S7Data key, int flags) {
        Map<Long, PlusValue> m = new LinkedHashMap<>();
        m.put(1826L, PlusValue.number(PlusValue.ULINT, number(CpuKey.id(key)).longValue()));
        m.put(1827L, PlusValue.number(PlusValue.UDINT, flags));
        m.put(1828L, PlusValue.number(PlusValue.UDINT, 0));
        return PlusValue.struct(1825, m);
    }

    /**
     * The value that carries a sealed key to the CPU.
     *
     * @param cpu    the public key of the CPU
     * @param sealed the sealed key
     * @return the structure
     */
    public static PlusValue structure(CpuKey cpu, Sealed sealed) {
        Map<Long, PlusValue> m = new LinkedHashMap<>();
        m.put(1801L, PlusValue.number(PlusValue.UDINT, 0));
        m.put(1802L, PlusValue.number(PlusValue.USINT, 0));
        m.put(1803L, descriptor(cpu.octets(), publicFlags(cpu.family())));
        m.put(1804L, descriptor(sealed.key, keyFlags(cpu.family()) | IN_STRUCTURE));
        m.put(Ids.SECURITY_BOX, PlusValue.blob(sealed.box));
        return PlusValue.struct(1800, m);
    }

    // The password.

    private static S7Data passwordKey(S7Data sessionKey) {
        return Legitimation.next(new Writer().octets(sessionKey).text("MISTRUST").data()).slice(4, KEY);
    }

    private static Writer part(Writer w, int number, int length) {
        return u32(u32(u32(w, PART_MAGIC), number), length);
    }

    private static S7Data passwordHeader(CpuKey cpu, S7Data key, int seed) {
        Writer w = new Writer();
        part(w, PASSWORD_HEADER + seed, 1);
        u32(w, 2).zeros(5).u8(4).zeros(6).octets(CpuKey.id(cpu.octets()));
        u32(u32(w, publicFlags(cpu.family())), 0).octets(CpuKey.id(key));
        return u32(u32(u32(w, cpu.family() == CpuKey.SIMULATOR ? keyFlags(cpu.family()) : 1), 0), seed).data();
    }

    /**
     * Seals a password.
     *
     * @param cpu        the public key of the CPU
     * @param password   the password
     * @param challenge  a new challenge, of {@link Legitimation#CHALLENGE} octets
     * @param sessionKey the session key
     * @return the box
     */
    public static S7Data password(CpuKey cpu, char[] password, S7Data challenge, S7Data sessionKey) {
        return password(cpu, password, challenge, sessionKey, Chance.draw(cpu.family()));
    }

    static S7Data password(CpuKey cpu, char[] password, S7Data challenge, S7Data sessionKey, Chance chance) {
        S7Data key = passwordKey(sessionKey);
        S7Data text = new Writer().zeros(BLOCK).octets(Legitimation.proof(password, challenge)).data();
        S7Data seed;
        S7Data encrypted; // And the tag.
        if (cpu.family() == CpuKey.SIMULATOR) {
            S7Data k = SimulatorBox.key(key);
            seed = SimulatorBox.seed(cpu, k, chance.point);
            encrypted = SimulatorBox.encrypted(k, chance.iv, text);
        } else {
            BigInteger s = seed(key);
            S7Data keys = boxKeys(s);
            seed = sealedSeed(cpu, s, chance);
            S7Data e = crypt(keys, chance.iv, text);
            encrypted = new Writer().octets(e).octets(tag(keys, chance.iv, e)).data();
        }
        int first = BLOCK + PROOF_FIRST;
        Writer w = new Writer().octets(passwordHeader(cpu, key, seed.length())).octets(seed);
        part(w, 0, BLOCK + first).octets(chance.iv).octets(encrypted.slice(0, first));
        part(w, 1, encrypted.length() - first).octets(encrypted.slice(first, encrypted.length() - first));
        return part(w, 2, 0).data();
    }

    /**
     * Checks a sealed password, for a server.
     *
     * @param pair       the key pair of the server
     * @param password   the right password
     * @param challenge  the challenge that the server sent
     * @param sessionKey the session key
     * @param box        the box
     * @return {@code true} if it holds this password
     */
    public static boolean proves(CpuKeyPair pair, char[] password, S7Data challenge, S7Data sessionKey, S7Data box) {
        if (box.length() != PASSWORD_BOX) {
            return false;
        }
        S7Data keys = boxKeys(openedSeed(pair, box.slice(PASSWORD_HEADER, SEED)));
        int at = PASSWORD_HEADER + SEED + PART_HEADER;
        S7Data iv = box.slice(at, BLOCK);
        int first = BLOCK + PROOF_FIRST;
        int second = at + BLOCK + first + PART_HEADER;
        S7Data encrypted = new Writer().octets(box.slice(at + BLOCK, first)).octets(box.slice(second, PROOF - PROOF_FIRST))
                .data();
        S7Data expected = new Writer().zeros(BLOCK).octets(Legitimation.proof(password, challenge)).data();
        // One comparison of everything: its time does not tell which part was wrong.
        S7Data found = new Writer().octets(box.slice(second + PROOF - PROOF_FIRST, BLOCK)).octets(crypt(keys, iv, encrypted))
                .octets(keys).data();
        return Legitimation.same(found, new Writer().octets(tag(keys, iv, encrypted)).octets(expected)
                .octets(boxKeys(seed(passwordKey(sessionKey)))).data());
    }
}
