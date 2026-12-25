package com.monindo.protocol.s7comm.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Cotp;
import com.monindo.protocol.s7comm.codec.Pdu;
import com.monindo.protocol.s7comm.codec.UserData;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The messages of the anomaly reports that users sent: one file of {@code src/test/anomalies} for each report. The message must
 * still be decoded, or refused, as the protocol requires. This checks the header of the message; the test of a service is a
 * unit test of the library that has the service.
 */
class AnomalyRegressionTest {

    private static final Path FIXTURES = Path.of("src/test/anomalies");

    /** What the library does with a message: {@code decoded}, {@code refused}, or the exception that must not happen. */
    static String outcome(String layer, S7Data message) {
        try {
            if (layer.equals("cotp")) {
                Cotp.decode(message);
            } else {
                Pdu pdu = Pdu.decode(message);
                if (pdu.type() == Pdu.USER_DATA) {
                    UserData.decode(pdu);
                }
            }
            return "decoded";
        } catch (MalformedMessageException e) {
            return "refused";
        } catch (RuntimeException e) {
            return "unchecked exception " + e;
        }
    }

    private static List<String> problems(Path directory) throws IOException {
        List<String> problems = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return problems; // No report yet.
        }
        try (Stream<Path> files = Files.list(directory)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".properties")).sorted().toList()) {
                Properties p = new Properties();
                p.load(new StringReader(Files.readString(f)));
                String now = outcome(p.getProperty("layer"), S7Data.ofHex(p.getProperty("hex")));
                if (!now.equals(p.getProperty("expected"))) {
                    problems.add(f.getFileName() + ": expected '" + p.getProperty("expected") + "'. The library now gives: " + now);
                }
            }
        }
        return problems;
    }

    @Test
    void theReportedMessagesHaveTheirOutcome() throws IOException {
        assertThat(problems(FIXTURES)).isEmpty();
    }

    @Test
    void aFixtureWithoutAnOutcomeFails(@org.junit.jupiter.api.io.TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("a.properties"), "layer=s7\nhex=3203000000010002000100000401ff\nexpected=\n");
        Files.writeString(dir.resolve("b.properties"), "layer=s7\nhex=3209\nexpected=refused\n");
        Files.writeString(dir.resolve("c.properties"), "layer=cotp\nhex=02f080\nexpected=refused\n");
        assertThat(problems(dir)).containsExactly("a.properties: expected ''. The library now gives: decoded",
                "c.properties: expected 'refused'. The library now gives: decoded");
    }
}
