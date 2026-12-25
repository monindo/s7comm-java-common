package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7Data;
import java.math.BigInteger;
import java.security.SecureRandom;

/** A key pair of a server without TLS. */
public final class CpuKeyPair {

    private final CpuKey key;
    private final BigInteger secret;

    private CpuKeyPair(CpuKey key, BigInteger secret) {
        this.key = key;
        this.secret = secret;
    }

    /**
     * Makes a key pair.
     *
     * @param family {@link CpuKey#S7_1500} or {@link CpuKey#S7_1200}
     * @return the key pair
     * @throws IllegalArgumentException if the family is another one
     */
    public static CpuKeyPair generate(int family) {
        if (family != CpuKey.S7_1500 && family != CpuKey.S7_1200) {
            throw new IllegalArgumentException("no key pair for this family");
        }
        BigInteger d = SessionKeys.scalar(new SecureRandom());
        // The second half is the coordinate y, which nobody reads.
        S7Data x = SessionKeys.little(KeyCurve.multiply(d, KeyCurve.GENERATOR), 2 * CpuKey.COORDINATE);
        return new CpuKeyPair(new CpuKey(family, x), d);
    }

    /** {@return the public key} */
    public CpuKey key() {
        return key;
    }

    /** The secret that a client shares with this key pair. */
    BigInteger shared(BigInteger ephemeral) {
        return KeyCurve.multiply(secret, ephemeral);
    }
}
