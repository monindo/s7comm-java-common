package com.monindo.protocol.s7comm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.S7ValueException.Reason;
import com.monindo.protocol.s7comm.codec.Values;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.time.LocalDate;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DecimalTest {

    private static final Charset WINDOWS = Charset.forName("windows-1252");

    private static S7Address address(String type) {
        S7Type t = S7Type.parse(type);
        return t == S7Type.TIMER ? S7Address.parse("T1") : t == S7Type.COUNTER ? S7Address.parse("C1")
                : S7Address.db(1, 0, t);
    }

    private static void refused(Reason reason, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(S7ValueException.class,
                e -> assertThat(e.reason()).as(e.getMessage()).isEqualTo(reason));
    }

    @ParameterizedTest
    @CsvSource({"BOOL,0", "BOOL,1", "BYTE,255", "SINT,-128", "INT,-32768", "UINT,65535", "DINT,-2147483648",
            "UDINT,4294967295", "LINT,-9223372036854775808", "ULINT,18446744073709551615", "LWORD,9223372036854775808",
            "REAL,0.1", "REAL,-3.4028235E+38", "REAL,1.4E-45", "LREAL,0.1", "LREAL,1.7976931348623157E+308",
            "TIME,-2147483648", "TIME,250", "LTIME,0.000001", "LTIME,-9223372036854.775808", "S5TIME,9990000",
            "TIMER,10", "COUNTER,999"})
    void aNumberGoesThereAndBack(String type, BigDecimal number) {
        S7Address a = address(type);
        S7Value v = S7Value.of(a, number);
        assertThat(v.asDecimal()).isEqualByComparingTo(number);
        assertThat(Values.decode(a, Values.encode(a, v))).isEqualTo(v);
    }

    @ParameterizedTest
    @CsvSource({"BOOL,2,OUT_OF_RANGE", "BOOL,0.5,NOT_EXACT", "BYTE,256,OUT_OF_RANGE", "BYTE,-1,OUT_OF_RANGE",
            "INT,32768,OUT_OF_RANGE", "INT,1.5,NOT_EXACT", "INT,1E+1000000000,OUT_OF_RANGE",
            "INT,1E-1000000000,NOT_EXACT", "ULINT,18446744073709551616,OUT_OF_RANGE", "ULINT,-1,OUT_OF_RANGE",
            "LINT,9223372036854775808,OUT_OF_RANGE", "COUNTER,1000,OUT_OF_RANGE", "REAL,1E+39,OUT_OF_RANGE",
            "LREAL,1E+309,OUT_OF_RANGE", "TIME,0.5,NOT_EXACT", "TIME,2147483648,OUT_OF_RANGE",
            "LTIME,0.0000001,NOT_EXACT", "LTIME,1E+30,OUT_OF_RANGE", "S5TIME,15,NOT_EXACT", "S5TIME,-10,OUT_OF_RANGE",
            "S5TIME,10000000,OUT_OF_RANGE", "S5TIME,12340,NOT_EXACT", "CHAR,1,WRONG_KIND", "DATE,1,WRONG_KIND"})
    void aNumberThatDoesNotFitIsRefused(String type, BigDecimal number, Reason reason) {
        refused(reason, () -> S7Value.of(address(type), number));
    }

    @Test
    void theReasonsOfTheOtherRefusals() {
        refused(Reason.WRONG_KIND, () -> S7Value.of(S7Address.parse("DB1.DBW0:INT[2]"), BigDecimal.ONE));
        refused(Reason.WRONG_KIND, () -> S7Value.of(S7Type.INT, "1"));
        refused(Reason.OUT_OF_RANGE, () -> S7Value.of(S7Type.INT, 40_000));
        refused(Reason.OUT_OF_RANGE, () -> S7Value.of(S7Type.DATE, LocalDate.of(1980, 1, 1)));
        refused(Reason.WRONG_KIND, () -> S7Value.string("x").asDecimal());
        refused(Reason.WRONG_KIND, () -> Values.encode(S7Address.parse("DB1.DBW0:INT"), S7Value.real(1)));
        refused(Reason.TEXT_TOO_LONG, () -> Values.encode(S7Address.parse("DB1.DBB0:STRING[2]"), S7Value.string("abc")));
        refused(Reason.NOT_FINITE, () -> S7Value.real(Float.NaN).asDecimal());
        refused(Reason.NOT_FINITE, () -> S7Value.of(S7Type.LREAL, Double.NEGATIVE_INFINITY).asDecimal());
        assertThat(S7Value.real(Float.NaN).isFinite()).isFalse();
        assertThat(S7Value.real(1).isFinite()).isTrue();
        assertThat(S7Value.string("x").isFinite()).isTrue();
    }

    @Test
    void theLargestUnsignedNumbers() {
        for (S7Type t : new S7Type[] {S7Type.ULINT, S7Type.LWORD}) {
            S7Value v = S7Value.of(t, -1L);
            assertThat(v.asDecimal()).isEqualByComparingTo("18446744073709551615");
            assertThat(v.asDouble()).isEqualTo(0x1p64);
            refused(Reason.OUT_OF_RANGE, v::asLong);
            assertThat(v.elements()).containsExactly(-1L);
            assertThat(S7Value.of(t, 5L).asLong()).isEqualTo(5);
            assertThat(S7Value.of(t, 5L).asDouble()).isEqualTo(5);
        }
        assertThat(S7Value.of(S7Type.LINT, -1L).asLong()).isEqualTo(-1);
    }

    @Test
    void theCharacterSet() {
        S7Address a = S7Address.parse("DB1.DBB0:STRING[3]");
        S7Value euro = S7Value.string("5\u20AC");
        assertThat(Values.parts(a, euro, WINDOWS).get(0).data().hex()).isEqualTo("023580");
        assertThat(Values.decode(a, S7Data.ofHex("0302358000"), WINDOWS)).isEqualTo(euro);
        refused(Reason.TEXT_NOT_ENCODABLE, () -> Values.parts(a, euro));
        refused(Reason.TEXT_NOT_ENCODABLE, () -> Values.parts(S7Address.parse("DB1.DBB0:CHAR"), S7Value.of(S7Type.CHAR,
                "\u20AC")));
        assertThatThrownBy(() -> Values.decode(a, S7Data.ofHex("0302358100"), WINDOWS))
                .isInstanceOf(MalformedMessageException.class).hasMessageContaining("textCharset");
        // Half of a character that needs two: kept, never replaced.
        S7Address w = S7Address.parse("DB1.DBB0:WSTRING[1]");
        S7Data half = S7Data.ofHex("00010001D83D");
        assertThat(Values.encode(w, Values.decode(w, half))).isEqualTo(half);
    }
}
