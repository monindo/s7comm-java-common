package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Writer;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** The boxes for PLCSIM Advanced, whose keys are points of P-256. */
final class SimulatorBox {

    private static final int BLOCK = 16;
    private static final int COORDINATE = 32;
    private static final int TAG_BITS = 128;

    /**
     * An ephemeral key.
     *
     * @param secret the private key
     * @param point  the public key, x and y
     */
    record Ephemeral(PrivateKey secret, S7Data point) {
    }

    private SimulatorBox() {
    }

    private static S7Data coordinate(BigInteger v) {
        byte[] b = v.toByteArray();
        byte[] out = new byte[COORDINATE];
        int n = Math.min(b.length, COORDINATE);
        System.arraycopy(b, b.length - n, out, COORDINATE - n, n);
        return S7Data.of(out);
    }

    static Ephemeral draw() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair = g.generateKeyPair();
            ECPoint p = ((ECPublicKey) pair.getPublic()).getW();
            return new Ephemeral(pair.getPrivate(),
                    new Writer().octets(coordinate(p.getAffineX())).octets(coordinate(p.getAffineY())).data());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * AES-GCM. The CPU counts with 24 bits and Java with 32. The results differ less than once in a million boxes; the CPU
     * refuses the session then.
     */
    static S7Data encrypted(S7Data key, S7Data iv, S7Data text) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key.bytes(), "AES"), new GCMParameterSpec(TAG_BITS, iv.bytes()));
            return S7Data.of(c.doFinal(text.bytes()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The key of the cipher, from the key that the client drew. */
    static S7Data key(S7Data drawn) {
        Writer w = new Writer().octets(drawn.slice(0, SessionKeys.KEY));
        for (int i = 1; i < BLOCK; i++) {
            w.u8(i);
        }
        return Legitimation.next(w.u8(0).data()).slice(0, BLOCK);
    }

    private static S7Data shared(CpuKey cpu, Ephemeral own) throws GeneralSecurityException {
        byte[] p = cpu.octets().bytes();
        ECPoint point = new ECPoint(new BigInteger(1, Arrays.copyOf(p, COORDINATE)),
                new BigInteger(1, Arrays.copyOfRange(p, COORDINATE, 2 * COORDINATE)));
        KeyAgreement a = KeyAgreement.getInstance("ECDH");
        a.init(own.secret);
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        a.doPhase(KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point,
                ((ECPublicKey) g.generateKeyPair().getPublic()).getParams())), true);
        return S7Data.of(a.generateSecret());
    }

    /**
     * Seals the key of the cipher.
     *
     * @param cpu    the public key of the CPU
     * @param secret what to seal
     * @param own    the ephemeral key
     * @return the point, the encrypted key and the tag
     * @throws IllegalArgumentException if the public key is not a point of the curve
     */
    static S7Data seed(CpuKey cpu, S7Data secret, Ephemeral own) {
        try {
            S7Data z = shared(cpu, own);
            S7Data key = Legitimation.next(new Writer().octets(z).octets(own.point).u8(0).data()).slice(0, BLOCK);
            S7Data iv = Legitimation.next(new Writer().octets(z).octets(own.point).u8(COORDINATE).data()).slice(0, BLOCK);
            return new Writer().octets(own.point).octets(encrypted(key, iv, secret)).data();
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("the public key of the CPU is not usable", e);
        }
    }
}
