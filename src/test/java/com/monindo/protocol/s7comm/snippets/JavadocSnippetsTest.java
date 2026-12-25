package com.monindo.protocol.s7comm.snippets;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.s7comm.ConnectionType;
import com.monindo.protocol.s7comm.S7Address;
import com.monindo.protocol.s7comm.S7Area;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.S7Value;
import com.monindo.protocol.s7comm.Tsap;
import com.monindo.protocol.s7comm.diagnostics.DiagnosticEvent;
import com.monindo.protocol.s7comm.diagnostics.DiagnosticListener;
import com.monindo.protocol.s7comm.diagnostics.Statistics;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The code examples of the Javadoc. */
class JavadocSnippetsTest {

    @Test
    void data() {
        // @start region=data
        S7Data octets = S7Data.ofHex("0102ff");
        long number = octets.unsigned(0, 2); // 0x0102: the first octet is the most significant one
        // @end
        assertThat(number).isEqualTo(0x0102);
    }

    @Test
    void addresses() {
        // @start region=addresses
        S7Address speed = S7Address.parse("DB1.DBD4:REAL");
        S7Address running = S7Address.parse("DB1.DBX0.3");
        S7Address names = S7Address.parse("DB1.DBB10:STRING[20][3]");
        S7Address same = S7Address.db(1, 4, S7Type.REAL);
        // @end
        assertThat(same).isEqualTo(speed);
        assertThat(running.bit()).isEqualTo(3);
        assertThat(names.count()).isEqualTo(3);
    }

    @Test
    void addressBuilder() {
        // @start region=address-builder
        S7Address speed = S7Address.builder(S7Area.DATA_BLOCK).dataBlock(1).offset(4).type(S7Type.REAL).build();
        // @end
        assertThat(speed).hasToString("DB1.DBD4:REAL");
    }

    @Test
    void decimals() {
        // @start region=decimals
        S7Address speed = S7Address.parse("DB1.DBD4:REAL");
        S7Value value = S7Value.of(speed, new BigDecimal("0.1"));
        BigDecimal number = value.asDecimal(); // 0.1
        // @end
        assertThat(number).isEqualByComparingTo("0.1");
    }

    @Test
    void values() {
        // @start region=values
        S7Value speed = S7Value.real(12.5f);
        double revolutions = speed.asDouble();

        S7Value limits = S7Value.of(S7Type.INT, 10, 20, 30);
        for (Object limit : limits.elements()) {
            long value = (Long) limit;
            assertThat(value).isPositive(); // @replace substring="assertThat(value).isPositive()" replacement="use(value)"
        }
        // @end
        assertThat(revolutions).isEqualTo(12.5);
    }

    @Test
    void tsap() {
        // @start region=tsap
        Tsap s7300 = Tsap.of(ConnectionType.PG, 0, 2); // rack 0, slot 2
        Tsap logo = Tsap.parse("02.00"); // as the configuration of the device shows it
        // @end
        assertThat(s7300.value()).isEqualTo(0x0102);
        assertThat(logo.value()).isEqualTo(0x0200);
    }

    @Test
    void diagnostics() {
        StringBuilder log = new StringBuilder();
        // @start region=listener
        DiagnosticListener listener = event -> {
            if (event.type().name().startsWith("SECURITY_")) {
                log.append(event.type()).append(' ').append(event.peer()).append(' ').append(event.detail());
            }
        };
        // @end
        listener.onEvent(new DiagnosticEvent(DiagnosticEvent.Type.SECURITY_MALFORMED, "p", "d"));
        listener.onEvent(new DiagnosticEvent(DiagnosticEvent.Type.REQUEST, "p", "d"));
        assertThat(log).hasToString("SECURITY_MALFORMED p d");
        Statistics statistics = new Statistics(Map.of(DiagnosticEvent.Type.TIMEOUT, 2L));
        // @start region=statistics
        long timeouts = statistics.count(DiagnosticEvent.Type.TIMEOUT);
        long refused = statistics.count(DiagnosticEvent.Type.SECURITY_REFUSED);
        // @end
        assertThat(timeouts).isEqualTo(2);
        assertThat(refused).isZero();
    }
}
