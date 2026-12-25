package com.monindo.protocol.s7comm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.kb.Requirement;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class DomainTypesTest {

    @Test
    void dataIsImmutableAndHidden() {
        byte[] b = {1, 2, (byte) 0xFF};
        S7Data d = S7Data.of(b);
        b[0] = 9;
        d.bytes()[1] = 9;
        assertThat(d.hex()).isEqualTo("0102ff");
        assertThat(d.unsigned(1, 2)).isEqualTo(0x02FF);
        assertThat(d.slice(1, 1)).isEqualTo(S7Data.ofHex("02")).hasSameHashCodeAs(S7Data.ofHex("02"));
        assertThat(d.slice(3, 0)).isSameAs(S7Data.empty());
        assertThat(d).hasToString("S7Data[3 octets]").isNotEqualTo("x");
        for (int[] bad : new int[][] {{2, 2}, {-1, 1}, {0, 0}, {0, 5}}) {
            assertThatThrownBy(() -> d.unsigned(bad[0], bad[1])).isInstanceOf(MalformedMessageException.class);
        }
        assertThatThrownBy(() -> d.slice(1, 3)).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> d.slice(-1, 1)).isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void valuesHaveOneJavaType() {
        assertThat(S7Value.bool(true).asBoolean()).isTrue();
        assertThat(S7Value.int16(-5).asLong()).isEqualTo(-5);
        assertThat(S7Value.dint(70_000).asDouble()).isEqualTo(70_000);
        assertThat(S7Value.real(1.5f).asDouble()).isEqualTo(1.5);
        assertThat(S7Value.string("é").asText()).isEqualTo("é");
        assertThat(S7Value.of(S7Type.CHAR, "a", "b").asText()).isEqualTo("ab");
        assertThat(S7Value.of(S7Type.TIME, Duration.ofMillis(5)).asDuration()).hasMillis(5);
        LocalDateTime t = LocalDateTime.of(2026, 12, 23, 1, 2, 3);
        assertThat(S7Value.of(S7Type.DTL, t).asDateTime()).isEqualTo(t);
        S7Data d = S7Data.ofHex("00ff");
        assertThat(S7Value.bytes(d).asData()).isEqualTo(d);
        assertThat(S7Value.bytes(d)).hasToString("S7Value[BYTE, 2 values]").isNotEqualTo("x")
                .isNotEqualTo(S7Value.int16(1)).hasSameHashCodeAs(S7Value.of(S7Type.BYTE, 0, 255));
        assertThat(S7Value.int16(1)).hasToString("S7Value[INT, 1 value]").isNotEqualTo(S7Value.int16(2));
        assertThatIllegalStateException().isThrownBy(() -> S7Value.bytes(d).asLong());
        assertThatIllegalStateException().isThrownBy(() -> S7Value.int16(1).asText());
        assertThatIllegalStateException().isThrownBy(() -> S7Value.int16(1).asData());
    }

    @Test
    void aValueThatTheTypeCannotHoldIsRefused() {
        Object[][] bad = {
            {S7Type.INT, 40_000}, {S7Type.INT, -40_000}, {S7Type.SINT, 128}, {S7Type.SINT, -129}, {S7Type.BYTE, -1},
            {S7Type.BYTE, 256}, {S7Type.UDINT, 1L << 32}, {S7Type.DINT, 1L << 31}, {S7Type.DINT, -(1L << 31) - 1},
            {S7Type.COUNTER, 1000}, {S7Type.COUNTER, -1}, {S7Type.INT, 1.5}, {S7Type.REAL, 1}, {S7Type.REAL, 1e300},
            {S7Type.BOOL, 1}, {S7Type.CHAR, "ab"},
            {S7Type.STRING, "x".repeat(255)}, {S7Type.WSTRING, "x".repeat(16_383)},
            {S7Type.S5TIME, Duration.ofMillis(5)}, {S7Type.S5TIME, Duration.ofMillis(12_340)},
            {S7Type.S5TIME, Duration.ofSeconds(10_000)}, {S7Type.S5TIME, Duration.ofSeconds(-1)},
            {S7Type.TIME, Duration.ofNanos(1)}, {S7Type.TIME, Duration.ofDays(25)}, {S7Type.TIME, Duration.ofDays(-25)},
            {S7Type.LTIME, Duration.ofDays(200_000)}, {S7Type.LTIME, Duration.ofDays(-200_000)},
            {S7Type.DATE, LocalDate.of(1989, 12, 31)}, {S7Type.DATE, LocalDate.of(2200, 1, 1)},
            {S7Type.TIME_OF_DAY, LocalTime.of(1, 1, 1, 1)}, {S7Type.DATE_AND_TIME, LocalDateTime.of(2090, 1, 1, 0, 0)},
            {S7Type.DATE_AND_TIME, LocalDateTime.of(1989, 1, 1, 0, 0)},
            {S7Type.DATE_AND_TIME, LocalDateTime.of(2000, 1, 1, 0, 0, 0, 1)},
            {S7Type.LDT, LocalDateTime.of(1969, 1, 1, 0, 0)}, {S7Type.DTL, LocalDateTime.of(2300, 1, 1, 0, 0)},
        };
        for (Object[] b : bad) {
            assertThatIllegalArgumentException().as("%s %s", b).isThrownBy(() -> S7Value.of((S7Type) b[0], b[1]));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> S7Value.of(S7Type.INT, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> S7Type.parse("NOPE"));
        assertThat(S7Type.parse("tod")).isEqualTo(S7Type.TIME_OF_DAY);
        assertThat(S7Value.of(S7Type.REAL, Double.POSITIVE_INFINITY).asDouble()).isInfinite();
    }

    @Test
    void cpuTypes() {
        assertThat(CpuState.ofCode(8)).isEqualTo(CpuState.RUN);
        assertThat(CpuState.ofCode(4)).isEqualTo(CpuState.STOP);
        assertThat(CpuState.ofCode(5)).isEqualTo(CpuState.STARTUP);
        assertThat(CpuState.ofCode(0)).isEqualTo(CpuState.UNKNOWN);
        assertThat(CpuState.ofCode(0xA)).isEqualTo(CpuState.HOLD);
        assertThat(CpuState.ofCode(0xD)).isEqualTo(CpuState.DEFECTIVE);
        assertThat(BlockType.ofCode('A')).isEqualTo(BlockType.DB);
        assertThatThrownBy(() -> BlockType.ofCode('x')).isInstanceOf(MalformedMessageException.class);
        assertThat(new BlockEntry(BlockType.FC, 1, 0, 4).languageName()).isEqualTo("SCL");
        assertThatIllegalArgumentException().isThrownBy(() -> new BlockEntry(BlockType.FC, 65_536, 0, 4));
        assertThatIllegalArgumentException().isThrownBy(() -> new SystemStatusList(-1, 0, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new ReturnCode(256));
        assertThat(ReturnCode.SUCCESS.success()).isTrue();
        assertThat(ReturnCode.INVALID_ADDRESS).hasToString("0x05 (invalid address)");
    }

    @Test
    @Requirement({"REQ-ERR-002", "REQ-COTP-008", "SEC-ERR-001"})
    void theExceptionsKeepTheCodesAndSayWhatToChange() {
        S7ErrorException e = new S7ErrorException("the read", 0x8104);
        assertThat(e.error()).isEqualTo(0x8104);
        assertThat(e).hasMessageContaining("0x8104").hasMessageContaining("PUT/GET");
        assertThat(new S7ErrorException("the read", 0x8500)).hasMessageNotContaining("PUT/GET");
        assertThat(new S7ItemException("DB1.DBB0", ReturnCode.NOT_FOUND).returnCode()).isEqualTo(ReturnCode.NOT_FOUND);
        ConnectionRefusedException r = new ConnectionRefusedException(3);
        assertThat(r.reason()).isEqualTo(3);
        assertThat(r).hasMessageContaining("rack").hasMessageContaining("address unknown");
        assertThat(new ConnectionRefusedException(-1)).hasMessageContaining("without a reason");
        assertThat(new S7Exception("m", new IOException("c"))).hasRootCauseMessage("c");
        assertThat(new S7TimeoutException("t")).isInstanceOf(S7Exception.class);
        assertThat(new ConnectionClosedException("t")).isInstanceOf(S7Exception.class);
        assertThat(new OverloadException("t")).isInstanceOf(S7Exception.class);
    }
}
