package com.monindo.protocol.s7comm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.kb.Requirement;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AddressTest {

    @ParameterizedTest
    @Requirement("REQ-ADDR-001")
    @CsvSource(delimiter = '|', value = {
            "DB1.DBX0.3 | DB1.DBX0.3 | 1", "db1.dbb7 | DB1.DBB7 | 1", "DB1.DBW2 | DB1.DBW2 | 2",
            "DB1.DBD4:REAL | DB1.DBD4:REAL | 4", "DB1.DBB4:REAL | DB1.DBD4:REAL | 4",
            "DB1.DBD4:REAL[10] | DB1.DBD4:REAL[10] | 40", "DB65535.DBB0:BYTE[100] | DB65535.DBB0:BYTE[100] | 100",
            "DB1.DBB10:STRING[20] | DB1.DBB10:STRING[20] | 22", "DB1.DBB10:STRING | DB1.DBB10:STRING[254] | 256",
            "DB1.DBB10:STRING[21][3] | DB1.DBB10:STRING[21][3] | 71", "DB1.DBB0:WSTRING[10] | DB1.DBB0:WSTRING[10] | 24",
            "DB1.DBX1.6:BOOL[4] | DB1.DBX1.6:BOOL[4] | 2", "DB1.DBB0:LREAL | DB1.DBB0:LREAL | 8",
            "DB1.DBB0:DTL | DB1.DBB0:DTL | 12", "DB1.DBB0:dt | DB1.DBB0:DATE_AND_TIME | 8",
            "M10.2 | M10.2 | 1", "MX10.2 | M10.2 | 1", "MW10:INT | MW10:INT | 2", "E0.0 | I0.0 | 1", "AB4 | QB4 | 1",
            "ID0 | ID0 | 4", "PIW256 | PW256 | 2", "PW256:INT | PW256:INT | 2", "T5 | T5 | 2", "Z5 | C5 | 2",
            "C5:COUNTER[3] | C5:COUNTER[3] | 6", "' MB0 ' | MB0 | 1"})
    void theNotationOfStep7(String text, String canonical, int octets) {
        S7Address a = S7Address.parse(text);
        assertThat(a).hasToString(canonical);
        assertThat(a.octets()).isEqualTo(octets);
        assertThat(S7Address.parse(a.toString())).isEqualTo(a);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "DB1", "DB0.DBB0", "DB70000.DBB0", "DB1.DBX0", "DB1.DBX0.8", "DB1.DBW0.1", "DB1.DBW0:REAL",
            "DB1.DBD0:INT", "DB1.DBB0:BOOL", "DB1.DBB0:NOPE", "DB1.DBB0:STRING[255]", "DB1.DBB0:STRING[0]",
            "DB1.DBB0:BYTE[0]", "DB1.DBB0:BYTE[2][2]", "DB1.DBB0:TIMER", "M10", "MB9999999", "MB2097151:WORD", "T5.1",
            "T70000", "T5:COUNTER", "X1", "DB1.DBB0; DROP", "DB1.DBW0:TIMER"})
    void anythingElseIsRefused(String text) {
        assertThatIllegalArgumentException().isThrownBy(() -> S7Address.parse(text));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"X1 | AREA | 0", "'' | AREA | 0", "DB0.DBB0 | DATA_BLOCK | 2",
            "DBx.DBB0 | DATA_BLOCK | 2", "DB1 | SIZE | 3", "DB1.DBQ0 | SIZE | 6", "DB1.DBW0:REAL | SIZE | 3",
            "MB2097151:WORD | OFFSET | 2", "MBx | OFFSET | 2", "DB1.DBX0 | BIT | 8", "DB1.DBX0.8 | BIT | 8",
            "DB1.DBW0.1 | BIT | 8", "DB1.DBB0:NOPE | TYPE | 9", "DB1.DBB0: | TYPE | 9",
            "DB1.DBB0:STRING[255] | LENGTH | 15", "DB1.DBB0:STRING[ | LENGTH | 16", "DB1.DBB0:BYTE[0] | COUNT | 13",
            "DB1.DBB0:STRING[4][0] | COUNT | 18", "DB1.DBB0; | COUNT | 8", "T5.1 | BIT | 2", "P0.0 | SIZE | 1", "PI0.0 | SIZE | 2",
            "PX0 | BIT | 3",
            "'  MBx' | OFFSET | 4"})
    void aMistakeHasAPartAndAPosition(String text, S7AddressException.Part part, int position) {
        assertThatThrownBy(() -> S7Address.parse(text)).isInstanceOfSatisfying(S7AddressException.class, e -> {
            assertThat(e.part()).isEqualTo(part);
            assertThat(e.position()).hasValue(position);
        });
    }

    @Test
    void theTextOfAnAddressReadsBack() {
        for (S7Area area : S7Area.values()) {
            int db = area == S7Area.DATA_BLOCK ? 1 : 0;
            S7Type numbered = area == S7Area.TIMERS ? S7Type.TIMER : S7Type.COUNTER;
            List<S7Type> types = Arrays.stream(S7Type.values()).filter(t -> area.numbered() ? t == numbered
                    : t != S7Type.TIMER && t != S7Type.COUNTER).toList();
            for (S7Type type : types) {
                for (int count : new int[] {1, 8}) {
                    S7Address a = new S7Address(area, db, 3, type == S7Type.BOOL ? 5 : 0, type, type.hasLength() ? 9 : 0,
                            count);
                    assertThat(S7Address.parse(a.toString())).as(a.toString()).isEqualTo(a);
                }
            }
        }
        // A bit of the periphery keeps its letter. The letter of the direction is not kept.
        S7Address bit = new S7Address(S7Area.PERIPHERY, 0, 4, 7, S7Type.BOOL, 0, 1);
        assertThat(bit).hasToString("PX4.7");
        assertThat(S7Address.parse("pix4.7")).isEqualTo(bit);
        assertThat(S7Address.parse("PQX4.7")).isEqualTo(bit);
        assertThat(S7Address.parse("PAX4.7")).isEqualTo(bit);
    }

    @Test
    void separateFields() {
        assertThat(S7Address.builder(S7Area.DATA_BLOCK).dataBlock(1).offset(4).type(S7Type.REAL).count(2).build())
                .hasToString("DB1.DBD4:REAL[2]");
        assertThat(S7Address.builder(S7Area.MARKERS).offset(1).bit(3).type(S7Type.BOOL).build()).hasToString("M1.3");
        assertThat(S7Address.builder(S7Area.DATA_BLOCK).dataBlock(1).type(S7Type.STRING).length(9).build())
                .hasToString("DB1.DBB0:STRING[9]");
        assertThat(S7Address.builder(S7Area.COUNTERS).offset(5).build()).hasToString("C5");
        fault(S7Address.builder(S7Area.MARKERS), S7AddressException.Part.TYPE);
        fault(S7Address.builder(S7Area.MARKERS).type(S7Type.TIMER), S7AddressException.Part.TYPE);
        fault(S7Address.builder(S7Area.DATA_BLOCK).type(S7Type.INT), S7AddressException.Part.DATA_BLOCK);
        fault(S7Address.builder(S7Area.MARKERS).type(S7Type.INT).offset(-1), S7AddressException.Part.OFFSET);
        fault(S7Address.builder(S7Area.MARKERS).type(S7Type.INT).bit(1), S7AddressException.Part.BIT);
        fault(S7Address.builder(S7Area.MARKERS).type(S7Type.STRING), S7AddressException.Part.LENGTH);
        fault(S7Address.builder(S7Area.MARKERS).type(S7Type.INT).count(0), S7AddressException.Part.COUNT);
    }

    private static void fault(S7Address.Builder b, S7AddressException.Part part) {
        assertThatThrownBy(b::build).isInstanceOfSatisfying(S7AddressException.class, e -> {
            assertThat(e.part()).isEqualTo(part);
            assertThat(e.position()).isEmpty();
        });
    }

    @Test
    void whatAClientCanWrite() {
        assertThat(S7Address.parse("T5").notWritable()).contains(S7Address.NotWritable.TIMER);
        assertThat(S7Address.parse("C5").notWritable()).contains(S7Address.NotWritable.COUNTER);
        assertThat(S7Address.parse("M0.1:BOOL[8]").notWritable()).contains(S7Address.NotWritable.PARTIAL_OCTETS);
        assertThat(S7Address.parse("M0.0:BOOL[4]").notWritable()).contains(S7Address.NotWritable.PARTIAL_OCTETS);
        for (String ok : new String[] {"M0.0:BOOL[8]", "M0.1", "DB1.DBD4:REAL"}) {
            assertThat(S7Address.parse(ok).notWritable()).as(ok).isEmpty();
        }
    }

    @Test
    void factoriesAndChecks() {
        assertThat(S7Address.db(1, 4, S7Type.REAL)).hasToString("DB1.DBD4:REAL");
        assertThat(S7Address.octets(S7Area.MARKERS, 0, 4, 8)).hasToString("MB4:BYTE[8]");
        assertThat(S7Address.octets(S7Area.PERIPHERY, 0, 4, 1)).hasToString("PB4");
        assertThat(S7Address.parse("M0.0").elementOctets()).isZero();
        assertThat(S7Address.parse("DB1.DBB0:WSTRING[3]").elementOctets()).isEqualTo(10);
        assertThatIllegalArgumentException().isThrownBy(() -> S7Address.octets(S7Area.MARKERS, 1, 0, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> S7Address.octets(S7Area.MARKERS, 0, -1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> S7Address.octets(S7Area.TIMERS, 0, 1, 1));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new S7Address(S7Area.MARKERS, 0, 0, 1, S7Type.BYTE, 0, 1));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new S7Address(S7Area.MARKERS, 0, 0, 0, S7Type.BYTE, 0, Integer.MAX_VALUE));
        assertThat(S7Area.DATA_BLOCK.code()).isEqualTo(0x84);
    }

    @Test
    @Requirement({"REQ-COTP-009", "REQ-COTP-010"})
    void tsaps() {
        assertThat(Tsap.of(ConnectionType.PG, 0, 2).value()).isEqualTo(0x0102);
        assertThat(Tsap.of(ConnectionType.OP, 1, 3)).hasToString("02.23");
        assertThat(Tsap.parse("10.01").value()).isEqualTo(0x1001);
        assertThat(Tsap.parse("0x200").value()).isEqualTo(0x0200);
        assertThatIllegalArgumentException().isThrownBy(() -> Tsap.parse("1001"));
        assertThatIllegalArgumentException().isThrownBy(() -> Tsap.of(ConnectionType.BASIC, 8, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> Tsap.of(ConnectionType.BASIC, 0, 32));
        assertThatIllegalArgumentException().isThrownBy(() -> new Tsap(0x10000));
    }
}
