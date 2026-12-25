package com.monindo.protocol.s7comm.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.CpuState;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ModeTransitionsTest {

    private static Pdu message(String parameters) {
        return new Pdu(Pdu.USER_DATA, 0, 0, S7Data.ofHex(parameters), S7Data.empty());
    }

    @ParameterizedTest
    @CsvSource({"00, STOP", "01, STARTUP", "02, RUN", "03, STARTUP", "04, HOLD", "06, STARTUP", "09, RUN", "0b, UNKNOWN",
            "0c, UNKNOWN", "05, UNKNOWN", "ff, UNKNOWN"})
    void eachCode(String code, CpuState state) {
        Pdu pdu = message("010010100000" + code + "00");
        assertThat(UserData.isModeTransition(pdu)).isTrue();
        assertThat(ModeTransitions.decode(pdu)).isEqualTo(state);
    }

    @ParameterizedTest
    @EnumSource(names = {"RUN", "STOP", "STARTUP", "HOLD"})
    void thereAndBack(CpuState state) {
        Pdu pdu = Pdu.decode(ModeTransitions.encode(state).encode());
        assertThat(UserData.isModeTransition(pdu)).isTrue();
        assertThat(ModeTransitions.decode(pdu)).isEqualTo(state);
    }

    @Test
    void refusals() {
        assertThat(ModeTransitions.encode(CpuState.RUN).parameters().hex()).isEqualTo("0100101000000200");
        assertThatIllegalArgumentException().isThrownBy(() -> ModeTransitions.encode(CpuState.DEFECTIVE));
        assertThatIllegalArgumentException().isThrownBy(() -> ModeTransitions.encode(CpuState.UNKNOWN));
        assertThatThrownBy(() -> ModeTransitions.decode(message("01001010")))
                .isInstanceOf(MalformedMessageException.class);
    }
}
