package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Writer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A public key of CPUs without TLS.
 *
 * @param family {@link #S7_1500}, {@link #S7_1200} or {@link #SIMULATOR}
 * @param octets the key
 */
public record CpuKey(int family, S7Data octets) {

    /** Family of the S7-1500. */
    public static final int S7_1500 = 0;
    /** Family of the S7-1200. */
    public static final int S7_1200 = 1;
    /** Family of PLCSIM Advanced. */
    public static final int SIMULATOR = 3;
    static final int COORDINATE = 20;
    static final int HASHED = 24;
    private static final int ID = 8;
    private static final Pattern TEXT = Pattern.compile("([0-9A-Fa-f]{2}):([0-9A-Fa-f]+)");
    /** The keys that CPUs without a name for their key take. */
    private static final Set<String> USUAL = Set.of("00:181B7B0847D11694", "01:BD426B091F08731A");

    /** The keys that are known. See the NOTICE file. */
    private static final List<CpuKey> KNOWN = List.of(
            of("00", "9808369442d4f3b63f9aa40856ddf798579966bc2a9c382c3fbf13a4d00aaa98ffefc9ab38da5537"),
            of("00", "8456a26996122216c921c571ff11e0befafdb1d70b5d4bc8390f5b0cc273ec142a03f2a04e6f1593"),
            of("00", "d1c451071e18c526a423a9cd21349f01b6ccd9f2dda9e4dc2ff11356c9116b6dba611dc02995c097"),
            of("00", "7de32536eac89a3558b82ee98f963bda6e7c179fddb3eeed2e30e446686eced971bb5478d112a3da"),
            of("00", "6ca1bbad4697ed515424db6b897e9d0c33e2ead0bce5566f257c1bd1dc714bad41f14ed9536cfda2"),
            of("00", "a21639ced1531ae99d8229a2d5b44c3c5243d73ea4a07099db98ef82c0fd7f5a21ffdce5adc77a3b"),
            of("00", "c249c5135787859bc1e0f475798f134dec36a3df81cdc47d07d1f03060ab0311547f4ba090d7a487"),
            of("00", "576516d41c3254e9bb392215cad08f23b3ffb6bc1c588edbb424c44397b068af316f34ad26bf13fc"),
            of("00", "3078a83781ca537d29476e26dccd3ab8fb707348c5af98054b4432c89f3601e4be66be574c875967"),
            of("00", "4c7546b7f80fa1938f22db3e90df57a3cad9369afdbd7f51464b95cf62b8e7ce0aeb0cef1681110f"),
            of("00", "67afc52ad2b7e8d81fd5d56b603ff64cb7973904775f5b0f1a8baa6e3b632274809e51a35e67aba0"),
            of("00", "cea2b01f2ec599f21bd602edfd168291df355e1b127c4b1313c2d601ab0c0f4f0e65119996643084"),
            of("00", "f0ee32aa65f7169c09df3f75cea9bcdb8e1b0f0c90fac0ab19c3dfc1c08bb85ec60773cdef8f524e"),
            of("01", "dead01d78404e753f0804d1038ebd16cef9788ccc3c78a972c978ce7efd3baf5002cb03e4fce1128"),
            of("01", "6c71ed8fcc1ae94172040a14b8b1af7501b81e4cb99937491691075109300866557136c8ae848cad"),
            of("01", "e0e1f04a5ca3f90148178689bd0c930ab9db867b4f0ab109623959aa32316b7880ed1b4f9a9b189f"),
            of("03", "2b5d9a1aec74c6cefa5fab75edd0ea202d5bff1341de87c1b6f066d291ba0871"
                    + "4d6689ab229e147556eeac59a8a157f7b1e7c1d5c12e4eb03cb11a810757f644"),
            of("03", "5ede4c30e9bd71c9c416bc43aeda7ad4e8e64a19a061847e7f6f74524fe9aaf9"
                    + "17a8c4476085dc0af4ac2f291cd83ce422f1409ee8c23a95524e3ec344caf0b6"),
            of("03", "eca6d799ddf03eaadd16b5d7245331e426c9e6ba8997877a7394f3286532a6b0"
                    + "53e4229818085223432483fba4d5c43bd6c354c10febc903908ed271697f39e9"),
            of("03", "50f39e36c958ea5ec4982a62337c7f7319eb5c0ef501ac18a28416de86882e21"
                    + "640faf05304dc3b99016f2bc98fa732c2e48e7d3be380d11bf292cdf1691bc93"),
            of("03", "ab7f65871080201263d7925c34a8224136ee01164efd5b79f3ca8e12b1a881c1"
                    + "7e3264728c49c11b82a62e03b9f309f6ba054048fe9d5d33e2201b59dbefcc5a"),
            of("03", "4700db8fa25d791c2a77eec9795d66e3b5f2ba9a59508add510ca9fe8762aa08"
                    + "1dff80ea8f730ad4caa0bca7ba92892c691984338eec2047681d958dc5c5086a"),
            of("03", "d2a736be8e86ad4d22a43a43fbc531cb1f30f8e35dbe4d934c8cbaeb66db96db"
                    + "2f1a52c59b81ff2845228e1487f02687da14229c0840b1d611cbce698eb5ece3"),
            of("03", "166f0ae5b303d53bbadbb2a6268ecb1a4fcdec74f9a05f6596a6add71256b108"
                    + "67aee0214f05ea714f73c06ec0b71445b3eb39c8306f233756cf53653a12e924"),
            of("03", "0fb15661f5953df692f3ce717f3a5b6cb70ff7da11ecdd8a27ff389586012927"
                    + "38f24a30c7381cf392ef2492863ee0b383ca816bd46b18e0e82a30b47a414d19"));

    /**
     * Checks the length.
     *
     * @throws IllegalArgumentException if the family is unknown, or the key has another length than its family
     */
    public CpuKey {
        int length = switch (family) {
            case S7_1500, S7_1200 -> 2 * COORDINATE;
            case SIMULATOR -> 64;
            default -> throw new IllegalArgumentException("unknown family of keys; 00, 01 and 03 are possible");
        };
        if (octets.length() != length) {
            throw new IllegalArgumentException("a key of this family has " + 2 * length + " hexadecimal digits");
        }
    }

    private static CpuKey of(String family, String hex) {
        return new CpuKey(Integer.parseInt(family, 16), S7Data.ofHex(hex));
    }

    /**
     * Reads a key.
     *
     * @param text two digits of the family, a colon, and the octets in hexadecimal
     * @return the key
     * @throws IllegalArgumentException if the text has another form
     */
    public static CpuKey parse(String text) {
        Matcher m = TEXT.matcher(text.strip());
        if (!m.matches() || m.group(2).length() % 2 != 0) {
            throw new IllegalArgumentException("a key has the form 00:HEXADECIMAL");
        }
        return of(m.group(1), m.group(2).toLowerCase(Locale.ROOT));
    }

    /** {@return the key in the form that {@link #parse} reads} */
    public String text() {
        return "%02X:%s".formatted(family, octets.hex());
    }

    /**
     * The id of a key.
     *
     * @param key the key, 24 octets or more
     * @return the id, 8 octets
     */
    static S7Data id(S7Data key) {
        return Legitimation.next(new Writer().octets(key.slice(0, HASHED)).text("DERIVE").data()).slice(0, ID);
    }

    /** {@return the name of the key, as a CPU tells it} */
    public String name() {
        byte[] id = id(octets).bytes();
        StringBuilder b = new StringBuilder("%02X:".formatted(family));
        for (int i = ID - 1; i >= 0; i--) {
            b.append(HexFormat.of().withUpperCase().toHexDigits(id[i]));
        }
        return b.toString();
    }

    /**
     * Finds a key by its name.
     *
     * @param name the name that a CPU tells
     * @param more keys to look at first
     * @return the key, or {@code null}
     */
    public static CpuKey find(String name, List<CpuKey> more) {
        List<CpuKey> all = new ArrayList<>(more);
        all.addAll(KNOWN);
        return all.stream().filter(k -> k.name().equals(name)).findFirst().orElse(null);
    }

    /**
     * Lists the keys of a family.
     *
     * @param family the family
     * @param more   keys to put first
     * @return the keys, the most usual ones first
     */
    public static List<CpuKey> candidates(int family, List<CpuKey> more) {
        List<CpuKey> all = new ArrayList<>(more);
        all.addAll(KNOWN.stream().sorted(Comparator.comparing((CpuKey k) -> !USUAL.contains(k.name()))).toList());
        return all.stream().filter(k -> k.family == family).distinct().toList();
    }

    /**
     * Tells the family of a CPU.
     *
     * @param device the device text of the CPU
     * @return the family, or -1 if the text does not tell it
     */
    public static int family(String device) {
        String[] parts = device.split(";");
        return switch (parts.length < 2 ? "" : Legitimation.series(parts[1].strip())) {
            case "5" -> S7_1500;
            case "2" -> S7_1200;
            default -> -1;
        };
    }
}
