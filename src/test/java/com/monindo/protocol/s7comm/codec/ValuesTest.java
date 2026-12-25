package com.monindo.protocol.s7comm.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.Delivery;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Address;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.S7Value;
import com.monindo.protocol.s7comm.TextLengthException;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class ValuesTest {

    private static void both(String address, String hex, Object... values) {
        S7Address a = S7Address.parse(address);
        S7Value v = S7Value.of(a.type(), values);
        assertThat(Values.encode(a, v).hex()).as(address).isEqualTo(hex);
        assertThat(Values.decode(a, S7Data.ofHex(hex))).as(address).isEqualTo(v);
    }

    @Test
    @Requirement({"REQ-DT-001", "REQ-DT-002", "REQ-DT-003", "REQ-DT-004", "REQ-DT-005", "REQ-DT-006", "REQ-DT-007",
            "REQ-DT-008"})
    void everyTypeHasItsOctets() {
        both("DB1.DBB0", "fe", 254);
        both("DB1.DBB0:SINT[2]", "fe01", -2, 1);
        both("DB1.DBB0:USINT", "fe", 254);
        both("DB1.DBW0:INT", "fffe", -2);
        both("DB1.DBW0:UINT", "fffe", 65_534);
        both("DB1.DBD0:DINT", "fffffffe", -2);
        both("DB1.DBD0:UDINT", "fffffffe", 0xFFFF_FFFEL);
        both("DB1.DBB0:LINT", "fffffffffffffffe", -2);
        both("DB1.DBB0:LWORD", "0102030405060708", 0x0102030405060708L);
        both("DB1.DBD0:REAL", "42f6e979", (double) 123.456f);
        both("DB1.DBB0:LREAL", "3ff8000000000000", 1.5);
        both("DB1.DBB0:CHAR[2]", "41e9", "A", "é");
        both("DB1.DBW0:WCHAR", "20ac", "€");
        both("DB1.DBB0:STRING[4]", "0402" + "4142" + "0000", "AB");
        both("DB1.DBB0:STRING[1][2]", "010141" + "00" + "010142", "A", "B");
        both("DB1.DBB0:WSTRING[2]", "00020001" + "20ac" + "0000", "€");
        both("DB1.DBW0:S5TIME", "0123", Duration.ofMillis(1_230));
        both("DB1.DBW0:S5TIME", "1123", Duration.ofMillis(12_300));
        both("DB1.DBW0:S5TIME", "2999", Duration.ofSeconds(999));
        both("DB1.DBW0:S5TIME", "3999", Duration.ofSeconds(9_990));
        both("T1", "0000", Duration.ZERO);
        both("C1", "0123", 123);
        both("DB1.DBD0:TIME", "ffffffff", Duration.ofMillis(-1));
        both("DB1.DBB0:LTIME", "0000000000000001", Duration.ofNanos(1));
        both("DB1.DBW0:DATE", "0001", LocalDate.of(1990, 1, 2));
        both("DB1.DBD0:TOD", "05265bff", LocalTime.of(23, 59, 59, 999_000_000));
        both("DB1.DBB0:LTOD", "0000000000000001", LocalTime.ofNanoOfDay(1));
        both("DB1.DBB0:DT", "2612231504051234", LocalDateTime.of(2026, 12, 23, 15, 4, 5, 123_000_000));
        both("DB1.DBB0:DT", "9001010000000002", LocalDateTime.of(1990, 1, 1, 0, 0));
        both("DB1.DBB0:LDT", "000000003b9aca01", LocalDateTime.of(1970, 1, 1, 0, 0, 1, 1));
        both("DB1.DBB0:DTL", "07ea0c17040f04050000007b", LocalDateTime.of(2026, 12, 23, 15, 4, 5, 123));
    }

    @Test
    @Requirement("REQ-DT-009")
    void octetsThatAreNotAValueAreRefused() {
        String[][] bad = {{"DB1.DBW0:S5TIME", "0abc"}, {"C1", "0fff"}, {"DB1.DBD0:TOD", "05265c00"},
            {"DB1.DBB0:LTOD", "ffffffffffffffff"}, {"DB1.DBB0:DT", "2613231504051234"}, {"DB1.DBB0:DT", "0000000000000000"},
            {"DB1.DBB0:DTL", "07ea0d17040f04050000007b"}, {"DB1.DBB0:DTL", "07ea0c17040f0405ffffffff"},
            {"DB1.DBB0:DTL", "00000000000000000000007b"}, {"DB1.DBB0:LDT", "8000000000000000"},
            {"DB1.DBB0:STRING[2]", "02034142"}, {"DB1.DBB0:STRING[2]", "ff034142"},
            {"DB1.DBB0:WSTRING[1]", "000100020041"}, {"DB1.DBW0", "00"}};
        for (String[] b : bad) {
            assertThatThrownBy(() -> Values.decode(S7Address.parse(b[0]), S7Data.ofHex(b[1]))).as(b[0] + " " + b[1])
                    .isInstanceOf(MalformedMessageException.class);
        }
    }

    @Test
    void bits() {
        S7Address four = S7Address.parse("DB1.DBX0.6:BOOL[4]");
        assertThat(Values.decode(four, S7Data.ofHex("4002")).elements()).containsExactly(true, false, false, true);
        assertThat(Values.bit(S7Data.ofHex("01")).asBoolean()).isTrue();
        S7Address one = S7Address.parse("DB1.DBX0.6");
        assertThat(Values.encode(one, S7Value.bool(true)).hex()).isEqualTo("01");
        assertThatIllegalArgumentException().isThrownBy(
                () -> Values.encode(four, S7Value.of(S7Type.BOOL, true, true, true, true)));
        both("DB1.DBX0.0:BOOL[8]", "81", true, false, false, false, false, false, false, true);
    }

    @Test
    void valuesMustGoWithTheAddress() {
        assertThatIllegalArgumentException().isThrownBy(
                () -> Values.encode(S7Address.parse("DB1.DBW0:INT"), S7Value.dint(1)));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Values.encode(S7Address.parse("DB1.DBW0:INT[2]"), S7Value.int16(1)));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Values.encode(S7Address.parse("DB1.DBB0:STRING[2]"), S7Value.string("abc")));
    }

    @Test
    void aWriteOfATextLeavesTheLargestLengthAndTheUnusedOctets() {
        S7Address a = S7Address.parse("DB1.DBB4:STRING[3][2]");
        assertThat(Values.parts(a, S7Value.of(S7Type.STRING, "ab", ""))).containsExactly(
                new Values.Part(S7Address.parse("DB1.DBB5:BYTE[3]"), S7Data.ofHex("026162")),
                new Values.Part(S7Address.parse("DB1.DBB11"), S7Data.ofHex("00")));
        assertThat(Values.headers(a)).containsExactly(S7Address.parse("DB1.DBB4:BYTE[2]"),
                S7Address.parse("DB1.DBB10:BYTE[2]"));
        S7Address w = S7Address.parse("DB1.DBB4:WSTRING[3]");
        assertThat(Values.parts(w, S7Value.of(S7Type.WSTRING, "a"))).containsExactly(
                new Values.Part(S7Address.parse("DB1.DBB6:BYTE[4]"), S7Data.ofHex("00010061")));
        assertThat(Values.headers(w)).containsExactly(S7Address.parse("DB1.DBB4:BYTE[4]"));
        S7Address word = S7Address.parse("DB1.DBW4");
        assertThat(Values.parts(word, S7Value.of(S7Type.WORD, 1))).containsExactly(
                new Values.Part(word, S7Data.ofHex("0001")));
        assertThat(Values.headers(word)).isEmpty();
    }

    @Test
    void aHeaderMustHaveTheLengthOfTheAddress() {
        S7Address a = S7Address.parse("DB1.DBB4:STRING[10]");
        Values.checkHeader(a, S7Data.ofHex("0a0a"));
        Values.checkHeader(S7Address.parse("DB1.DBB4:WSTRING[300]"), S7Data.ofHex("012c0000"));
        for (String wrong : new String[] {"0b00", "0900", "0000", "0a0b", "ff00"}) {
            assertThatThrownBy(() -> Values.checkHeader(a, S7Data.ofHex(wrong))).as(wrong)
                    .isInstanceOfSatisfying(TextLengthException.class, e -> {
                        assertThat(e.addressLength()).isEqualTo(10);
                        assertThat(e.cpuLength()).isEqualTo(Integer.parseInt(wrong.substring(0, 2), 16));
                        assertThat(e.delivery()).isEqualTo(Delivery.NOT_SENT);
                    });
        }
    }

    /** Octets that decode encode again to octets that decode to the same value. */
    @Property(tries = 3_000)
    void decodingNeverFailsInAnotherWay(@ForAll @Size(12) byte[] octets, @ForAll S7Type type) {
        S7Address a = switch (type) {
            case BOOL -> S7Address.parse("DB1.DBX0.0:BOOL[96]");
            case STRING -> S7Address.parse("DB1.DBB0:STRING[10]");
            case WSTRING -> S7Address.parse("DB1.DBB0:WSTRING[4]");
            case TIMER -> S7Address.parse("T0");
            case COUNTER -> S7Address.parse("C0");
            default -> S7Address.db(1, 0, type);
        };
        S7Value v;
        try {
            v = Values.decode(a, S7Data.of(octets).slice(0, a.octets()));
        } catch (MalformedMessageException e) {
            return;
        }
        assertThat(Values.decode(a, Values.encode(a, v))).isEqualTo(v);
    }
}
