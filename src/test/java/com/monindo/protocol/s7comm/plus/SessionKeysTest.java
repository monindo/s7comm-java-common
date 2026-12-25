package com.monindo.protocol.s7comm.plus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.SessionSecurity;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import com.monindo.protocol.s7comm.kb.Kb;
import com.monindo.protocol.s7comm.kb.MiniJson;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPrivateKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The session key against vectors that another implementation computed, and against a server of our own. */
class SessionKeysTest {

    private static final Map<String, Object> VECTORS = Kb.object("regression/session-key.json");

    private static List<Map<String, Object>> cases(String name) {
        List<Map<String, Object>> l = Kb.array(VECTORS, name).stream().map(MiniJson::object).toList();
        assertThat(l).isNotEmpty();
        return l;
    }

    private static S7Data octets(Map<String, Object> c, String key) {
        return S7Data.ofHex((String) c.get(key));
    }

    private static BigInteger number(Map<String, Object> c, String key) {
        return new BigInteger(((String) c.get(key)).substring(2), 16);
    }

    private static CpuKey key(Map<String, Object> c) {
        CpuKey k = CpuKey.find((String) c.get("key"), List.of());
        assertThat(k).isNotNull();
        return k;
    }

    @Test
    void publicKeysHaveTheirNames() {
        List<Map<String, Object>> keys = cases("public_keys");
        for (Map<String, Object> c : keys) {
            CpuKey k = CpuKey.find((String) c.get("id"), List.of());
            assertThat(k.octets()).isEqualTo(octets(c, "octets"));
            assertThat(CpuKey.parse(k.text())).isEqualTo(k);
        }
        assertThat(CpuKey.candidates(0, List.of()).size() + CpuKey.candidates(1, List.of()).size()
                + CpuKey.candidates(3, List.of()).size()).isEqualTo(keys.size());
        assertThat(CpuKey.find("00:0000000000000000", List.of())).isNull();
    }

    @Test
    @Requirement("REQ-PLUS-027")
    void theOrderNumberTellsTheFamily() {
        assertThat(CpuKey.family("1;6ES7 512-1DK01-0AB0 ;V1.8")).isEqualTo(CpuKey.S7_1500);
        assertThat(CpuKey.family("1;6ES7 215-1HG40-0XB0 ;V4.0")).isEqualTo(CpuKey.S7_1200);
        assertThat(CpuKey.family("")).isEqualTo(-1);
        assertThat(CpuKey.family("1;6ES7 412-1XJ05-0AB0;V5.3")).isEqualTo(-1);
        assertThat(CpuKey.candidates(0, List.of()).get(0).name()).isEqualTo("00:181B7B0847D11694");
        CpuKey own = CpuKeyPair.generate(1).key();
        assertThat(CpuKey.candidates(1, List.of(own))).startsWith(own).element(1)
                .satisfies(k -> assertThat(k.name()).isEqualTo("01:BD426B091F08731A"));
        assertThat(CpuKey.find(own.name(), List.of(own))).isEqualTo(own);
    }

    @Test
    void wrongKeysAreRefused() {
        assertThatThrownBy(() -> CpuKey.parse("hello")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("form");
        assertThatThrownBy(() -> CpuKey.parse("00:abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CpuKey.parse("00:abcd")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("80");
        assertThatThrownBy(() -> CpuKey.parse("02:abcd")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("family");
        assertThatThrownBy(() -> CpuKeyPair.generate(3)).isInstanceOf(IllegalArgumentException.class);
        CpuKey notOnTheCurve = CpuKey.parse("03:" + "01".repeat(64));
        assertThatThrownBy(() -> SessionKeys.seal(notOnTheCurve, S7Data.of(new byte[20]), false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theParts() {
        for (Map<String, Object> c : cases("code")) {
            assertThat(ChallengeCode.of(octets(c, "challenge"))).isEqualTo(octets(c, "code"));
        }
        for (Map<String, Object> c : cases("pre_seed")) {
            assertThat(SessionKeys.seed(octets(c, "key"))).isEqualTo(number(c, "pre_seed"));
        }
        for (Map<String, Object> c : cases("box_keys")) {
            assertThat(SessionKeys.boxKeys(number(c, "pre_seed"))).isEqualTo(octets(c, "keys"));
        }
        for (Map<String, Object> c : cases("seed_mask")) {
            assertThat(SessionKeys.mask(number(c, "shared"))).isEqualTo(number(c, "mask"));
        }
        for (Map<String, Object> c : cases("ladder")) {
            assertThat(KeyCurve.multiply(number(c, "scalar"), SessionKeys.number(octets(c, "x"))))
                    .isEqualTo(number(c, "result"));
        }
    }

    private static SessionKeys.Chance chance(Map<String, Object> c, String first, String second) {
        S7Data none = S7Data.of(new byte[24]);
        return new SessionKeys.Chance(first == null ? none : octets(c, first), second == null ? none : octets(c, second),
                octets(c, "iv"), octets(c, "blinding"), number(c, "scalar"), null);
    }

    private static SessionKeys.Chance simulatorChance(Map<String, Object> c, S7Data point) throws GeneralSecurityException {
        AlgorithmParameters a = AlgorithmParameters.getInstance("EC");
        a.init(new ECGenParameterSpec("secp256r1"));
        var secret = KeyFactory.getInstance("EC").generatePrivate(
                new ECPrivateKeySpec(number(c, "scalar"), a.getParameterSpec(ECParameterSpec.class)));
        S7Data none = S7Data.of(new byte[24]);
        return new SessionKeys.Chance(c.containsKey("key1") ? octets(c, "key1") : none,
                c.containsKey("key2") ? octets(c, "key2") : none, octets(c, "iv"), none, BigInteger.ZERO,
                new SimulatorBox.Ephemeral(secret, point));
    }

    @Test
    @Requirement({"REQ-PLUS-024", "REQ-PLUS-029"})
    void boxesOfAnotherImplementation() throws GeneralSecurityException {
        for (Map<String, Object> c : cases("session")) {
            SessionKeys.Sealed s = SessionKeys.seal(key(c), octets(c, "challenge"), false, chance(c, "key1", "key2"));
            assertThat(s.box()).isEqualTo(octets(c, "blob"));
            assertThat(s.key()).isEqualTo(octets(c, "session_key"));
            assertThat(SessionKeys.seal(key(c), octets(c, "challenge"), true, chance(c, "key1", "key2")).key())
                    .isEqualTo(octets(c, "key2"));
        }
        for (Map<String, Object> c : cases("password")) {
            assertThat(SessionKeys.password(key(c), ((String) c.get("password")).toCharArray(), octets(c, "challenge"),
                    octets(c, "session_key"), chance(c, null, null))).isEqualTo(octets(c, "blob"));
        }
        for (Map<String, Object> c : cases("sim_session")) {
            S7Data blob = octets(c, "blob");
            SessionKeys.Sealed s = SessionKeys.seal(key(c), octets(c, "challenge"), false,
                    simulatorChance(c, blob.slice(48, 64)));
            assertThat(s.box()).isEqualTo(blob);
            assertThat(s.key()).isEqualTo(octets(c, "session_key"));
        }
        for (Map<String, Object> c : cases("sim_password")) {
            S7Data blob = octets(c, "blob");
            assertThat(SessionKeys.password(key(c), ((String) c.get("password")).toCharArray(), octets(c, "challenge"),
                    octets(c, "session_key"), simulatorChance(c, blob.slice(64, 64)))).isEqualTo(blob);
        }
    }

    @Test
    @Requirement({"REQ-PLUS-024", "REQ-PLUS-029"})
    void aServerOpensTheBoxes() {
        S7Data challenge = S7Data.ofHex("000102030405060708090a0b0c0d0e0f10111213");
        S7Data other = S7Data.ofHex("ff0102030405060708090a0b0c0d0e0f10111214");
        for (int family = 0; family < 2; family++) {
            CpuKeyPair pair = CpuKeyPair.generate(family);
            SessionKeys.Sealed s = SessionKeys.seal(pair.key(), challenge, false);
            assertThat(SessionKeys.open(pair, challenge, s.box())).isEqualTo(s.key());
            assertThat(SessionKeys.open(CpuKeyPair.generate(family), challenge, s.box())).isNull();
            assertThat(SessionKeys.open(pair, S7Data.ofHex("0001" + "ff".repeat(18)), s.box())).isNull();
            assertThat(SessionKeys.open(pair, challenge, s.box().slice(0, 179))).isNull();
            byte[] changed = s.box().bytes();
            changed[179] ^= 1;
            assertThat(SessionKeys.open(pair, challenge, S7Data.of(changed))).isNull();

            S7Data p = SessionKeys.password(pair.key(), "secret".toCharArray(), challenge, s.key());
            assertThat(SessionKeys.proves(pair, "secret".toCharArray(), challenge, s.key(), p)).isTrue();
            assertThat(SessionKeys.proves(pair, "wrong".toCharArray(), challenge, s.key(), p)).isFalse();
            assertThat(SessionKeys.proves(pair, "secret".toCharArray(), other, s.key(), p)).isFalse();
            assertThat(SessionKeys.proves(pair, "secret".toCharArray(), challenge, S7Data.of(new byte[24]), p)).isFalse();
            assertThat(SessionKeys.proves(pair, "secret".toCharArray(), challenge, s.key(), s.box())).isFalse();
        }
    }

    private static List<PlusFrames.Message> join(S7Data octets) {
        return new PlusFrames.Joiner(1 << 16).add(octets);
    }

    @Test
    @Requirement({"REQ-PLUS-025", "REQ-PLUS-026"})
    void tagsOfAnotherImplementation() {
        for (Map<String, Object> c : cases("frames")) {
            S7Data key = octets(c, "key");
            List<S7Data> parts = Kb.array(c, "parts").stream().map(p -> S7Data.ofHex((String) p)).toList();
            Writer whole = new Writer();
            parts.forEach(whole::octets);
            for (String way : List.of("independent", "resumed", "forward")) {
                List<Object> tags = Kb.array(c, way);
                List<S7Data> frames = new ArrayList<>();
                for (int i = 0; i < parts.size(); i++) {
                    frames.add(new Writer().u8(32).octets(S7Data.ofHex((String) tags.get(i))).octets(parts.get(i)).data());
                }
                assertThat(FrameTags.open(key, frames)).isEqualTo(whole.data());
                byte[] last = frames.get(frames.size() - 1).bytes();
                last[5] ^= 1;
                frames.set(frames.size() - 1, S7Data.of(last));
                assertThatThrownBy(() -> FrameTags.open(key, frames)).isInstanceOf(MalformedMessageException.class);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(FrameTags.Way.class)
    @Requirement({"REQ-PLUS-025", "REQ-PLUS-026"})
    void framesWithTags(FrameTags.Way way) {
        S7Data key = S7Data.of(new byte[24]);
        S7Data data = S7Data.of("abcdefgh".repeat(300).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        List<PlusFrames.Message> l = join(FrameTags.encode(key, data, 900, way));
        assertThat(l).hasSize(1);
        assertThat(l.get(0).open(key)).isEqualTo(data);
        assertThatThrownBy(() -> l.get(0).open(null)).isInstanceOf(MalformedMessageException.class);
        PlusFrames.Message clear = join(PlusFrames.encode(PlusFrames.V2, data)).get(0);
        assertThat(clear.open(null)).isEqualTo(data);
        assertThatThrownBy(() -> clear.open(key)).isInstanceOf(MalformedMessageException.class).hasMessageContaining("version");
        assertThatThrownBy(() -> new PlusFrames.Message(PlusFrames.V3, List.of(S7Data.of(new byte[33]))).open(key))
                .isInstanceOf(MalformedMessageException.class).hasMessageContaining("without a tag");
    }

    @Test
    @Requirement({"REQ-PLUS-006", "REQ-PLUS-023"})
    void theOpeningOfARealCpu() {
        Map<String, Object> c = MiniJson.object(VECTORS.get("captured"));
        PlusMessage created = PlusMessage.decode(join(octets(c, "create_object_response")).get(0).open(null));
        PlusRequests.Created answer = PlusRequests.created(created.body(), true);
        Map<Long, PlusValue> attributes = answer.objects().get(0).attributes();
        assertThat(attributes.get(Ids.NAME).asText()).isEqualTo("01:BD426B091F08731A");
        assertThat(attributes.get(Ids.CHALLENGE).asOctets().length()).isEqualTo(Legitimation.CHALLENGE);
        PlusValue version = attributes.get(Ids.SESSION_VERSION);
        assertThat(CpuKey.family(version.asStruct().members().get(Ids.DEVICE_TEXT).asText())).isEqualTo(CpuKey.S7_1200);

        // The request of TIA Portal, with its own session number, its box and its key.
        PlusMessage setup = PlusMessage.decode(join(octets(c, "session_setup_request")).get(0).open(null));
        PlusRequests.Asked asked = PlusRequests.asked(setup.body(), true);
        PlusValue security = asked.values().get(1);
        PlusRequests.Body ours = PlusRequests.setup(setup.session(), version, security, CpuKey.S7_1200);
        assertThat(ours.old().with(-1)).isEqualTo(setup.body());
        CpuKey key = CpuKey.find("01:BD426B091F08731A", List.of());
        S7Data box = security.asStruct().members().get(Ids.SECURITY_BOX).asOctets();
        PlusValue structure = SessionKeys.structure(key, new SessionKeys.Sealed(box, S7Data.of(new byte[24])));
        Map<Long, PlusValue> members = structure.asStruct().members();
        assertThat(members.keySet()).containsExactlyElementsOf(security.asStruct().members().keySet());
        assertThat(members.get(1803L)).isEqualTo(security.asStruct().members().get(1803L));
        S7Data mine = SessionKeys.seal(key, attributes.get(Ids.CHALLENGE).asOctets(), false).box();
        assertThat(mine.slice(0, 16)).isEqualTo(box.slice(0, 16));
        assertThat(mine.slice(24, 24)).isEqualTo(box.slice(24, 24));

        PlusMessage done = PlusMessage.decode(join(octets(c, "session_setup_response")).get(0).open(null));
        assertThat(PlusRequests.items(done.body(), false).result().failed()).isFalse();
    }

    @Test
    @Requirement({"REQ-PLUS-028", "REQ-PLUS-029"})
    void requestsWithoutTls() {
        assertThat(PlusRequests.activate(0x70000001, 4).with(0).hex())
                .isEqualTo("70000001" + "018243" + "000205" + "000004e88969001200000000896a001300896b0004" + "00000004" + "00"
                        + "000000");
        assertThat(PlusRequests.oldChallenge(0x70000001, 5).with(0).hex())
                .isEqualTo("70000001" + "200401" + "822f" + "000004e88969001200000000896a001300896b0004" + "00000005" + "01"
                        + "00" + "000000");
        PlusRequests.Body p = PlusRequests.sealedPassword(0x70000001, S7Data.ofHex("aabbcc"));
        assertThat(p.with(1).hex()).isEqualTo("70000001" + "200401" + "8e36" + "000004e88969001200000000896a001300896b0004"
                + "00000001" + "00140003aabbcc" + "01" + "00000000");
        PlusRequests.Single q = PlusRequests.sealed(p.with(1));
        assertThat(q.attribute()).isEqualTo(Ids.NEW_ANSWER);
        assertThat(q.value().asOctets().hex()).isEqualTo("aabbcc");
        PlusRequests.Body explore = PlusRequests.explore(3, List.of());
        assertThat(explore.old()).isSameAs(explore);
        assertThat(PlusRequests.delete(5).old().with(-1).length()).isEqualTo(PlusRequests.delete(5).with(-1).length() + 2);
        assertThat(PlusRequests.delete(0).old().with(-1).length()).isEqualTo(4);
    }

    @Test
    void theSimulatorGetsTheVersionOfARealCpu() {
        Map<Long, PlusValue> m = new java.util.LinkedHashMap<>();
        for (long id = 315; id <= 318; id++) {
            m.put(id, PlusValue.number(PlusValue.UDINT, 1));
        }
        PlusValue version = PlusValue.struct(Ids.VERSION_STRUCT, m);
        S7Data body = PlusRequests.setup(7, version, PlusValue.number(PlusValue.UDINT, 0), CpuKey.SIMULATOR).with(-1);
        Map<Long, PlusValue> sent = PlusRequests.asked(body, true).values().get(2).asStruct().members();
        assertThat(sent.values().stream().map(PlusValue::asNumber)).containsExactly(512L, 512L, 8405312L, 8405312L);
        assertThat(PlusRequests.setup(7, PlusValue.number(PlusValue.UDINT, 1)).with(-1).length()).isPositive();
    }

    @Test
    void integrityIdsOfRequests() {
        for (long id : new long[] {0, 5, 127, 128, 300_000, 0xFFFF_FFF0L}) {
            for (PlusRequests.Body b : List.of(PlusRequests.explore(3, List.of(233L)), PlusRequests.delete(9),
                    PlusRequests.attribute(1, 303), PlusRequests.subscribe(5, List.of(), 100, 1, 1))) {
                PlusMessage q = new PlusMessage(PlusMessage.REQUEST, b.function(), 40, 1, 0, b.with(id));
                assertThat(PlusRequests.integrity(q)).isEqualTo(id + 40 & 0xFFFF_FFFFL);
            }
        }
        assertThat(PlusRequests.integrity(new PlusMessage(PlusMessage.REQUEST, Ids.DELETE_OBJECT, 3, 1, 0,
                S7Data.of(new byte[4])))).isEqualTo(3);
    }

    @Test
    void answersWithOneValueInBothForms() {
        for (PlusValue v : List.of(PlusValue.number(PlusValue.UDINT, 1), PlusValue.octets(S7Data.of(new byte[20])),
                PlusValue.blob(S7Data.of(new byte[3])), PlusValue.number(PlusValue.TIMESTAMP, 0x1875_0000_0000_0000L))) {
            for (String marker : List.of("", "00")) {
                Writer w = new Writer().octets(S7Data.ofHex("00" + marker));
                v.encode(w);
                assertThat(PlusRequests.attributeAnswer(w.u8(5).zeros(4).data(), "it")).isEqualTo(v);
            }
        }
        assertThatThrownBy(() -> PlusRequests.attributeAnswer(S7Data.ofHex("0000"), "it"))
                .isInstanceOf(MalformedMessageException.class);
        assertThat(new Reader(S7Data.empty()).remaining()).isZero();
    }

    @Test
    @Requirement("REQ-PLUS-005")
    void protectionsHaveAnOrder() {
        assertThat(SessionSecurity.TLS.satisfies(SessionSecurity.SESSION_KEY)).isTrue();
        assertThat(SessionSecurity.SESSION_KEY.satisfies(SessionSecurity.TLS)).isFalse();
        assertThat(SessionSecurity.NONE.satisfies(SessionSecurity.NONE)).isTrue();
    }
}
