package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** The answers to the challenge of a password. */
public final class Legitimation {

    /** The octets of the challenge. */
    public static final int CHALLENGE = 20;
    /** The label of the TLS exporter. */
    public static final String LABEL = "EXPERIMENTAL_OMS";
    /** The octets that the TLS exporter gives. */
    public static final int SECRET = 32;
    private static final int IV = 16;
    private static final long NAME = 40_402;
    private static final long PROOF = 40_403;
    private static final Pattern DEVICE = Pattern.compile("[^;]{0,16};([^;]{1,40});[VvSs](\\d{1,2})\\.(\\d{1,4})");
    private static final Pattern SERIES = Pattern.compile("[17]\\s*([25])\\d{2}");
    private static final Pattern RAIL = Pattern.compile("6AG2\\s*([25])\\d{2}.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern SINUMERIK = Pattern.compile("6FC5\\s*(?:5\\d\\d|317).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern G2 = Pattern.compile("6(?:ES7|AG\\d)\\s*21\\d-\\d[A-Z]{2}5\\d-.*", Pattern.CASE_INSENSITIVE);

    /** The form of the answer. */
    public enum Form {
        /** The hash of the password, combined with the challenge. */
        LEGACY,
        /** An encrypted structure. */
        NEW,
        /** The firmware has no form that is known here. */
        NONE
    }

    private Legitimation() {
    }

    /**
     * Selects the form for a CPU.
     *
     * @param device the device text of the CPU
     * @return the form
     */
    public static Form form(String device) {
        Matcher m = DEVICE.matcher(device);
        if (!m.matches()) {
            return Form.NONE;
        }
        String order = m.group(1).strip();
        int firmware = Integer.parseInt(m.group(2)) * 100 + Integer.parseInt(m.group(3));
        String series = series(order);
        if ("5".equals(series)) {
            return firmware >= 301 ? Form.NEW : firmware >= 209 ? Form.LEGACY : Form.NONE;
        }
        if (G2.matcher(order).matches()) {
            return Form.NEW;
        }
        if ("2".equals(series)) {
            return firmware >= 407 ? Form.NEW : firmware >= 403 ? Form.LEGACY : Form.NONE;
        }
        return Form.NONE;
    }

    static String series(String order) {
        if (SINUMERIK.matcher(order).matches()) {
            return "5";
        }
        Matcher rail = RAIL.matcher(order);
        if (rail.matches()) {
            return rail.group(1);
        }
        // The last number counts: PLCSIM Advanced sends "6ES7 SIM-01500-APLC".
        String found = "";
        Matcher m = SERIES.matcher(order);
        for (int at = 0; m.find(at); at = m.start() + 1) {
            found = m.group(1);
        }
        return found;
    }

    private static byte[] utf8(char[] text) {
        var b = StandardCharsets.UTF_8.encode(CharBuffer.wrap(text));
        byte[] a = new byte[b.remaining()];
        b.get(a);
        Arrays.fill(b.array(), (byte) 0);
        return a;
    }

    private static byte[] digest(String algorithm, byte[] octets) {
        try {
            return MessageDigest.getInstance(algorithm).digest(octets);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The hash that the CPU stores. The protocol fixes the algorithm. */
    private static byte[] hash(char[] password) {
        byte[] clear = utf8(password);
        try {
            return digest("SHA-1", clear);
        } finally {
            Arrays.fill(clear, (byte) 0);
        }
    }

    /**
     * The legacy answer.
     *
     * @param password  the password
     * @param challenge the challenge, of {@link #CHALLENGE} octets
     * @return the answer
     */
    public static S7Data legacy(char[] password, S7Data challenge) {
        byte[] a = hash(password);
        byte[] c = challenge.bytes();
        for (int i = 0; i < a.length; i++) {
            a[i] ^= c[i];
        }
        return S7Data.of(a);
    }

    /** The hash of a password and a challenge, for a session with a session key. */
    static S7Data proof(char[] password, S7Data challenge) {
        return new com.monindo.protocol.s7comm.codec.Writer().octets(S7Data.of(hash(password))).octets(challenge).data();
    }

    /**
     * The new answer.
     *
     * @param user      the user name, or an empty text for the password of an access level
     * @param password  the password
     * @param challenge the challenge, of 16 octets or more
     * @param secret    the secret of the session
     * @return the answer
     */
    public static S7Data encrypted(String user, char[] password, S7Data challenge, S7Data secret) {
        byte[] proof = user.isEmpty() ? hash(password) : utf8(password);
        Map<Long, PlusValue> m = new LinkedHashMap<>();
        m.put(40401L, PlusValue.number(PlusValue.UDINT, user.isEmpty() ? 1 : 2));
        m.put(NAME, PlusValue.blob(S7Data.of(user.getBytes(StandardCharsets.UTF_8))));
        m.put(PROOF, PlusValue.blob(S7Data.of(proof)));
        Arrays.fill(proof, (byte) 0);
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(next(secret).bytes(), "AES"),
                    new IvParameterSpec(challenge.slice(0, IV).bytes()));
            return S7Data.of(cipher.doFinal(PlusValue.struct(40400, m).encoded().bytes()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Checks an answer in the encrypted form.
     *
     * @param user      the user name, or an empty text
     * @param password  the password
     * @param challenge the challenge that was sent
     * @param secret    the secret of the TLS session, as {@link #encrypted} takes it
     * @param answer    the answer
     * @return {@code true} if it has this user and this password
     */
    public static boolean proves(String user, char[] password, S7Data challenge, S7Data secret, S7Data answer) {
        byte[] proof = user.isEmpty() ? hash(password) : utf8(password);
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(next(secret).bytes(), "AES"),
                    new IvParameterSpec(challenge.slice(0, IV).bytes()));
            Map<Long, PlusValue> m = PlusValue.decode(new com.monindo.protocol.s7comm.codec.Reader(
                    S7Data.of(cipher.doFinal(answer.bytes())))).asStruct().members();
            if (!m.containsKey(NAME) || !m.containsKey(PROOF)) {
                return false;
            }
            return MessageDigest.isEqual(m.get(NAME).asOctets().bytes(), user.getBytes(StandardCharsets.UTF_8))
                    & MessageDigest.isEqual(m.get(PROOF).asOctets().bytes(), proof);
        } catch (GeneralSecurityException | MalformedMessageException e) {
            return false; // Another key, or not an answer: the caller tells the client the same in every case.
        } finally {
            Arrays.fill(proof, (byte) 0);
        }
    }

    /**
     * The secret after an attempt. The key of an attempt is the same value.
     *
     * @param secret the secret before it
     * @return the next secret
     */
    public static S7Data next(S7Data secret) {
        return S7Data.of(digest("SHA-256", secret.bytes()));
    }

    /**
     * Compares two answers in a time that does not depend on them.
     *
     * @param a an answer
     * @param b an answer
     * @return {@code true} if they are the same
     */
    public static boolean same(S7Data a, S7Data b) {
        return MessageDigest.isEqual(a.bytes(), b.bytes());
    }
}
