package com.monindo.protocol.s7comm.plus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.CpuIdentity;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7PlusErrorException;
import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.S7Value;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The messages of S7comm-plus against octets written by hand from the reference page, and the way there and back. */
class PlusCodecTest {

    @FunctionalInterface
    private interface Encoding {
        void to(Writer w);
    }

    private static String hex(Encoding e) {
        Writer w = new Writer();
        e.to(w);
        return w.data().hex();
    }

    private static Reader reader(String hex) {
        return new Reader(S7Data.ofHex(hex.replace(" ", "")));
    }

    @ParameterizedTest
    @CsvSource({"127,7f", "128,8100", "4294967295,8fffffff7f", "0,00"})
    void unsignedNumbers(long n, String octets) {
        assertThat(hex(w -> Vlq.u32(w, n))).isEqualTo(octets);
        assertThat(Vlq.u32(reader(octets))).isEqualTo(n);
        assertThat(Vlq.u64(reader(octets))).isEqualTo(n);
    }

    @ParameterizedTest
    @CsvSource({"-1,7f", "-65,ff3f", "63,3f", "-64,40", "64,8040"})
    void signedNumbers(int n, String octets) {
        assertThat(hex(w -> Vlq.i64(w, n))).isEqualTo(octets);
        assertThat(Vlq.i32(reader(octets))).isEqualTo(n);
        assertThat(Vlq.i64(reader(octets))).isEqualTo(n);
    }

    @Test
    @Requirement({"REQ-PLUS-009"})
    void longNumbersAtTheLimitsOfTheShortForm() {
        for (int bit = 0; bit < 64; bit++) {
            for (long d = -2; d <= 2; d++) {
                long n = (1L << bit) + d;
                assertThat(Vlq.u64(reader(hex(w -> Vlq.u64(w, n))))).isEqualTo(n);
                assertThat(Vlq.i64(reader(hex(w -> Vlq.i64(w, n))))).isEqualTo(n);
                assertThat(Vlq.i64(reader(hex(w -> Vlq.i64(w, -n))))).isEqualTo(-n);
            }
        }
        assertThatThrownBy(() -> Vlq.u32(reader("ffffffffff"))).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> Vlq.u32(reader("9fffffff7f"))).isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void requestsHaveTheOctetsOfTheReference() {
        assertThat(PlusRequests.initSsl().with(-1).hex()).isEqualTo("00000000");
        assertThat(PlusRequests.read(List.of(ItemAddress.of(Ids.DATA_BLOCK + 1, List.of(9L)))).with(5).hex())
                .isEqualTo("00000000" + "01" + "05" + "00" + "88d0b88001" + "02" + "9376" + "09"
                        + "000004e8" + "896900120000000089" + "6a001300" + "896b000400" + "00" + "05" + "00000000");
        assertThat(PlusRequests.explore(3, List.of(233L)).with(1).hex())
                .isEqualTo("00000003" + "00" + "01010000" + "01" + "8169" + "01" + "0000000000");
        assertThat(PlusRequests.delete(0).with(-1).hex()).isEqualTo("00000000");
        assertThat(new PlusMessage(PlusMessage.REQUEST, Ids.INIT_SSL, 1, 0, 0x30, S7Data.empty()).encode().hex())
                .isEqualTo("31" + "0000" + "05b3" + "0000" + "0001" + "00000000" + "30");
        assertThat(PlusFrames.encode(1, S7Data.ofHex("0102")).hex()).isEqualTo("72010002" + "0102" + "72010000");
    }

    @Test
    @Requirement({"REQ-PLUS-007", "REQ-PLUS-011", "REQ-PLUS-012", "REQ-PLUS-016"})
    void requestsComeBack() {
        List<ItemAddress> items = List.of(ItemAddress.of(Ids.MARKERS, List.of(9L)), ItemAddress.octets(Ids.DATA_BLOCK + 7, 2, 4));
        List<PlusValue> values = List.of(PlusValue.number(PlusValue.BOOL, 1), PlusValue.blob(S7Data.ofHex("01020304")));
        PlusRequests.Asked write = PlusRequests.asked(PlusRequests.write(items, values).with(3), true);
        assertThat(write.addresses()).isEqualTo(items);
        assertThat(write.values()).isEqualTo(Map.of(1, values.get(0), 2, values.get(1)));
        assertThat(PlusRequests.asked(PlusRequests.read(items).with(3), false).addresses()).isEqualTo(items);
        assertThat(PlusRequests.single(PlusRequests.attribute(50, 2421).with(1), false))
                .isEqualTo(new PlusRequests.Single(50, 2421, null));
        assertThat(PlusRequests.single(PlusRequests.setAttribute(52, 0x877, values.get(0)).with(1), true))
                .isEqualTo(new PlusRequests.Single(52, 0x877, values.get(0)));
        List<PlusRequests.Reference> references = List.of(new PlusRequests.Reference(1, items.get(0)),
                new PlusRequests.Reference(2, items.get(1)));
        PlusRequests.Creation c = PlusRequests.creation(PlusRequests.subscribe(77, references, 100, 10, 3).with(0xA1), true);
        assertThat(c.parent()).isEqualTo(77);
        assertThat(PlusRequests.references(c.object().attributes().get(Ids.SUBSCRIPTION_ITEMS))).isEqualTo(references);
        assertThat(PlusRequests.creation(PlusRequests.createSession("me").with(-1), false).object().children()).hasSize(1);
        assertThatThrownBy(() -> PlusRequests.references(PlusValue.array(PlusValue.LIST, PlusValue.UDINT, List.of(1L, 0L, 5L))))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    @Requirement({"REQ-PLUS-008", "REQ-PLUS-011", "REQ-PLUS-012"})
    void answersComeBack() {
        Map<Integer, PlusValue> values = Map.of(1, PlusValue.number(PlusValue.INT, -5));
        Map<Integer, ReturnValue> errors = Map.of(2, new ReturnValue(ReturnValue.DENIED));
        PlusRequests.Items i = PlusRequests.items(PlusRequests.itemsAnswer(values, errors), true);
        assertThat(i.values()).isEqualTo(values);
        assertThat(i.errors()).isEqualTo(errors);
        assertThat(i.result().failed()).isFalse();
        assertThat(PlusRequests.items(PlusRequests.resultAnswer(ReturnValue.DENIED), true).result().failed()).isTrue();
        assertThat(PlusRequests.attributeAnswer(PlusRequests.singleAnswer(values.get(1), false), "it")).isEqualTo(values.get(1));
        assertThatThrownBy(() -> PlusRequests.attributeAnswer(PlusRequests.resultAnswer(ReturnValue.NO_OBJECT), "the clock"))
                .isInstanceOf(S7PlusErrorException.class).hasMessageContaining("the clock");
        PlusObject o = PlusObject.of(5, 6, Map.of(Ids.NAME, PlusValue.text("x")));
        // An integrity id whose first octet is that of an object.
        assertThat(PlusRequests.explored(PlusRequests.exploredAnswer(3, 0x21 << 7, List.of(o)), "it")).containsExactly(o);
        assertThat(o.name()).isEqualTo("x");
        // A server that leaves the object and the integrity id out.
        Writer w = new Writer().u8(0);
        o.encode(w);
        assertThat(PlusRequests.explored(w.data(), "it")).containsExactly(o);
        assertThat(PlusRequests.created(PlusRequests.createdAnswer(List.of(8L, 9L), o), true))
                .isEqualTo(new PlusRequests.Created(new ReturnValue(0), List.of(8L, 9L), List.of(o)));
    }

    @Test
    @Requirement({"REQ-PLUS-019"})
    void notificationsComeBack() {
        Notification n = new Notification(4, 300, 7, Map.of(1L, PlusValue.number(PlusValue.INT, 3)), List.of(2L));
        PlusMessage m = PlusMessage.decode(n.encode(99));
        assertThat(m.kind()).isEqualTo(PlusMessage.NOTIFICATION);
        assertThat(m.session()).isEqualTo(99);
        Notification back = Notification.decode(m.body());
        assertThat(back).usingRecursiveComparison().ignoringFields("octets").isEqualTo(n);
        assertThat(back.octets()).containsExactly(Map.entry(1L, S7Data.ofHex("00070003")));
        // A change counter of 0: the time comes first.
        assertThat(Notification.decode(S7Data.ofHex("000000000000" + "01" + "02" + "0011223344556677" + "05" + "9b01000703e8" + "00"))
                .values()).isEqualTo(Map.of(1L, PlusValue.number(PlusValue.INT, 1000)));
        assertThatThrownBy(() -> Notification.decode(S7Data.ofHex("000000000000010205" + "44")))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void systemEvents() {
        String header = "00".repeat(16);
        assertThat(SystemEvent.result(S7Data.ofHex(header))).isNull();
        assertThat(SystemEvent.result(S7Data.ofHex(header + "4c4f474f5554"))).isNull();
        assertThat(SystemEvent.result(S7Data.ofHex(header + "0000001700000001" + "0000000100000003ffff" + "00009d7100000009"
                + "8020ab001992ff9c" + "00000000")).bits()).isEqualTo(ReturnValue.DENIED);
        assertThatThrownBy(() -> SystemEvent.result(S7Data.ofHex(header + "000000170000000100000000")))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> SystemEvent.result(S7Data.ofHex(header + "0000001700000001" + "0000000100100003ffff")))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> SystemEvent.result(S7Data.ofHex(header + "0000001700000001" + "0000000100000015ffff")))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    @Requirement({"REQ-PLUS-001"})
    void framesInAnyPiecesGiveTheSameMessage() {
        byte[] data = new byte[2_500];
        new Random(1).nextBytes(data);
        S7Data stream = PlusFrames.encode(2, S7Data.of(data));
        for (int piece : new int[] {1, 3, 899, 904, 5_000}) {
            PlusFrames.Joiner j = new PlusFrames.Joiner(4_096);
            List<PlusFrames.Message> l = new ArrayList<>();
            for (int at = 0; at < stream.length(); at += piece) {
                l.addAll(j.add(stream.slice(at, Math.min(piece, stream.length() - at))));
            }
            assertThat(l).hasSize(1);
            assertThat(l.get(0).version()).isEqualTo(2);
            assertThat(l.get(0).data()).isEqualTo(S7Data.of(data));
        }
        assertThatThrownBy(() -> new PlusFrames.Joiner(2_000).add(stream)).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> new PlusFrames.Joiner(2_000).add(S7Data.ofHex("32010000")))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    @Requirement({"REQ-PLUS-010"})
    void valuesOfEachTypeComeBack() {
        Map<S7Type, Object> values = Map.ofEntries(Map.entry(S7Type.BOOL, true), Map.entry(S7Type.BYTE, 200L),
                Map.entry(S7Type.WORD, 65_000L), Map.entry(S7Type.DWORD, 4_000_000_000L), Map.entry(S7Type.LWORD, -5L),
                Map.entry(S7Type.SINT, -5L), Map.entry(S7Type.INT, -30_000L), Map.entry(S7Type.DINT, -2_000_000_000L),
                Map.entry(S7Type.LINT, Long.MIN_VALUE), Map.entry(S7Type.USINT, 255L), Map.entry(S7Type.UINT, 65_535L),
                Map.entry(S7Type.UDINT, 4_294_967_295L), Map.entry(S7Type.ULINT, -1L),
                Map.entry(S7Type.CHAR, "A"), Map.entry(S7Type.WCHAR, "\u00e9"),
                Map.entry(S7Type.DATE, LocalDate.of(2026, 12, 24)), Map.entry(S7Type.TIME, Duration.ofMillis(-1_500)),
                Map.entry(S7Type.S5TIME, Duration.ofSeconds(5)), Map.entry(S7Type.TIME_OF_DAY, LocalTime.of(23, 59, 1)),
                Map.entry(S7Type.DATE_AND_TIME, LocalDateTime.of(2026, 12, 24, 1, 2, 3)),
                Map.entry(S7Type.LTIME, Duration.ofNanos(-7)), Map.entry(S7Type.LTIME_OF_DAY, LocalTime.of(1, 2, 3, 4)),
                Map.entry(S7Type.LDT, LocalDateTime.of(2026, 12, 24, 1, 2, 3, 4)));
        values.forEach((type, value) -> {
            S7Value v = S7Value.of(type, value);
            assertThat(PlusTypes.decode(type, PlusTypes.encode(type, 0, v))).as(type.toString()).isEqualTo(v);
            assertThat(PlusTypes.of(PlusTypes.code(type))).isEqualTo(type);
            assertThat(PlusTypes.initial(type, 0).type()).isEqualTo(type);
            assertThat(PlusTypes.octets(type, 0)).isPositive();
        });
        for (S7Type type : List.of(S7Type.STRING, S7Type.WSTRING)) {
            S7Value v = S7Value.of(type, "caf\u00e9");
            assertThat(PlusTypes.decode(type, PlusTypes.encode(type, 10, v))).isEqualTo(v);
            assertThat(PlusTypes.decode(type, PlusTypes.encode(type, 10, PlusTypes.initial(type, 10))))
                    .isEqualTo(S7Value.of(type, ""));
            assertThatThrownBy(() -> PlusTypes.encode(type, 2, v)).isInstanceOf(IllegalArgumentException.class);
        }
        S7Value real = S7Value.real(1.5f);
        assertThat(PlusTypes.decode(S7Type.REAL, PlusTypes.encode(S7Type.REAL, 0, real))).isEqualTo(real);
        assertThatThrownBy(() -> PlusTypes.code(S7Type.TIMER)).isInstanceOf(IllegalArgumentException.class);
        assertThat(PlusTypes.of(150)).isEqualTo(S7Type.WORD);
        assertThat(PlusTypes.of(161)).isEqualTo(S7Type.INT);
        assertThat(PlusTypes.of(255)).isNull();
    }

    @Test
    @Requirement({"REQ-PLUS-010"})
    void sparseArraysOfEachType() {
        PlusValue texts = PlusValue.decode(reader("4015 8809 026162 8807 0163 00"));
        assertThat(texts.shape()).isEqualTo(PlusValue.SPARSE);
        assertThat(texts.keys()).containsExactly(1033L, 1031L);
        assertThat(texts.elements()).containsExactly(S7Data.ofHex("6162"), S7Data.ofHex("63"));
        PlusValue numbers = PlusValue.decode(reader("4004 01 8768 05 00 00"));
        assertThat(numbers.type()).isEqualTo(PlusValue.UDINT);
        assertThat(numbers.keys()).containsExactly(1L, 5L);
        assertThat(numbers.asNumbers()).containsExactly(1_000L, 0L);
        assertThat(PlusValue.decode(reader("4008 02 7f 00")).asNumbers()).containsExactly(-1L);
        assertThat(PlusValue.decode(reader("4003 03 0102 00")).asNumbers()).containsExactly(0x0102L);
        assertThat(PlusValue.decode(reader("4017 01 00000010 00 00")).asStruct().id()).isEqualTo(0x10);
        assertThat(PlusValue.decode(reader("4004 00")).elements()).isEmpty();
        for (String octets : List.of("401588090261628807016300", "4004018768050000", "4008027f00", "400303010200", "400400")) {
            assertThat(hex(PlusValue.decode(reader(octets))::encode)).isEqualTo(octets);
        }
        for (String octets : List.of("4000 00", "4016 01 00 00", "4004 01", "4004 01 8768", "4015 01 05 61 00")) {
            assertThatThrownBy(() -> PlusValue.decode(reader(octets))).as(octets)
                    .isInstanceOf(MalformedMessageException.class);
        }
    }

    @Test
    void identification() {
        CpuIdentity cpu = new CpuIdentity("6ES7 512-1CK01-0AB0", "2.9.4", "", "", "", "S C-1234", "");
        assertThat(Identification.encode(cpu).length()).isEqualTo(4 + 0x38);
        assertThat(Identification.decode(Identification.encode(cpu))).isEqualTo(cpu);
        assertThat(Identification.decode(Identification.encode(new CpuIdentity("", "?", "", "", "", "", ""))).firmware())
                .isEqualTo("0.0.0");
        assertThatThrownBy(() -> Identification.decode(S7Data.ofHex("0021"))).isInstanceOf(MalformedMessageException.class);
    }

    @ParameterizedTest
    @CsvSource({"1;6ES7 512-1CK01-0AB0 ;V2.9,LEGACY", "1;6ES7 512-1CK01-0AB0;V3.1,NEW", "1;6ES7 512-1CK01-0AB0;V2.8,NONE",
            "1;6ES7 214-1AG40-0XB0;V4.3,LEGACY", "1;6ES7 214-1AG40-0XB0;V4.7,NEW", "1;6ES7 214-1AG40-0XB0;V4.2,NONE",
            "1;6ES7 212-1BG50-0XB0;V1.0,NEW", "1;6ES7 SIM-01500-APLC;V5.0,NEW", "1;6ES7 315-2EH14-0AB0;V3.2,NONE",
            "nothing,NONE"})
    void theFirmwareGivesTheFormOfThePassword(String device, Legitimation.Form form) {
        assertThat(Legitimation.form(device)).isEqualTo(form);
    }

    @Test
    @Requirement({"REQ-PLUS-018"})
    void passwords() {
        S7Data challenge = S7Data.ofHex("00".repeat(20));
        // SHA-1 of "abc".
        assertThat(Legitimation.legacy("abc".toCharArray(), challenge).hex())
                .isEqualTo("a9993e364706816aba3e25717850c26c9cd0d89d");
        S7Data secret = S7Data.ofHex("11".repeat(32));
        for (String user : List.of("", "operator")) {
            S7Data answer = Legitimation.encrypted(user, "abc".toCharArray(), challenge, secret);
            assertThat(Legitimation.proves(user, "abc".toCharArray(), challenge, secret, answer)).isTrue();
            assertThat(Legitimation.proves(user, "abd".toCharArray(), challenge, secret, answer)).isFalse();
            assertThat(Legitimation.proves(user + "x", "abc".toCharArray(), challenge, secret, answer)).isFalse();
            assertThat(Legitimation.proves(user, "abc".toCharArray(), challenge, Legitimation.next(secret), answer)).isFalse();
            assertThat(Legitimation.proves(user, "abc".toCharArray(), challenge, secret, S7Data.ofHex("00"))).isFalse();
        }
        assertThat(Legitimation.same(secret, challenge)).isFalse();
    }

    /** Whatever the octets are, a decoder gives a value or refuses them. */
    @Test
    @Requirement({"REQ-PLUS-021"})
    void randomOctetsNeverEndInAnotherException() {
        Random random = new Random(20261224);
        S7Data[] good = {PlusRequests.createSession("a").with(-1),
                PlusRequests.write(List.of(ItemAddress.of(1, List.of(2L))), List.of(PlusValue.text("x"))).with(1),
                PlusRequests.exploredAnswer(3, 4, List.of(new PlusObject(1, 2, Map.of(), SymbolTreeTest.motor(), List.of()))),
                new Notification(1, 2, 3, Map.of(1L, PlusValue.number(PlusValue.INT, 3)), List.of(2L)).encode(1),
                PlusRequests.subscribe(1, List.of(new PlusRequests.Reference(1, ItemAddress.of(1, List.of(2L)))), 1, 1, 1).with(1)};
        for (int i = 0; i < 60_000; i++) {
            byte[] b;
            if (i % 4 == 0) {
                b = new byte[random.nextInt(40)];
                random.nextBytes(b);
            } else {
                b = good[random.nextInt(good.length)].bytes();
                for (int k = random.nextInt(3); k >= 0; k--) {
                    b[random.nextInt(b.length)] = (byte) random.nextInt();
                }
            }
            S7Data d = S7Data.of(b);
            List<Runnable> decoders = List.of(() -> PlusRequests.items(d, true), () -> PlusRequests.asked(d, true),
                    () -> PlusRequests.creation(d, false), () -> PlusRequests.creation(d, true),
                    () -> PlusRequests.created(d, true), () -> PlusRequests.explored(d, "it"),
                    () -> PlusRequests.single(d, true), () -> PlusRequests.attributeAnswer(d, "it"),
                    () -> Notification.decode(d), () -> SystemEvent.result(d), () -> PlusMessage.decode(d),
                    () -> PlusRequests.references(PlusRequests.creation(d, true).object().attributes()
                            .getOrDefault(Ids.SUBSCRIPTION_ITEMS, PlusValue.text(""))),
                    () -> new PlusFrames.Joiner(1_000).add(d), () -> Identification.decode(d));
            for (Runnable decoder : decoders) {
                try {
                    decoder.run();
                } catch (MalformedMessageException | S7PlusErrorException e) {
                    assertThat(e.getMessage()).isNotBlank();
                }
            }
        }
    }
}
